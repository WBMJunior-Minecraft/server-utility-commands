package net.wbmjunior.serverutilitycommands.prune;

import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.SectionPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.storage.EntityStorage;
import net.minecraft.world.level.chunk.storage.IOWorker;
import net.minecraft.world.level.chunk.storage.SimpleRegionStorage;
import net.wbmjunior.serverutilitycommands.mixin.ChunkMapPruneAccessor;
import net.wbmjunior.serverutilitycommands.mixin.EntityManagerAccessor;
import net.wbmjunior.serverutilitycommands.mixin.EntityStorageAccessor;
import net.wbmjunior.serverutilitycommands.mixin.PoiManagerAccessor;
import net.wbmjunior.serverutilitycommands.mixin.SectionStorageAccessor;
import net.wbmjunior.serverutilitycommands.mixin.ServerLevelPruneAccessor;

import java.util.Optional;
import java.util.concurrent.CompletableFuture;

/**
 * Everything World Prune does to a world's saved chunks goes through here, and through the game's own
 * storage. The game reads and writes each kind of chunk file in one queue, so a read asked for before a
 * write always sees the old data, and nothing here ever edits a region file directly.
 * Every method but the reads must run on the server thread.
 */
final class PruneStorage {
    final ServerLevel level;
    private final ChunkMap chunkMap;
    private final ChunkMapPruneAccessor chunkMapAccess;
    private final EntityManagerAccessor entityManager;
    private final SimpleRegionStorage entities;
    private final LongSet emptyEntityChunks;
    private final PoiManager poiManager;
    private final SectionStorageAccessor poiAccess;
    private final SimpleRegionStorage poi;

    private PruneStorage(ServerLevel level) {
        this.level = level;
        this.chunkMap = level.getChunkSource().chunkMap;
        this.chunkMapAccess = (ChunkMapPruneAccessor) chunkMap;
        this.entityManager = (EntityManagerAccessor) (Object) ((ServerLevelPruneAccessor) level).serverutilitycommands$getEntityManager();
        if (!(entityManager.serverutilitycommands$getPermanentStorage() instanceof EntityStorage entityStorage)) {
            throw new IllegalStateException("Another mod replaced how this world saves entities, so World Prune can't work safely here");
        }
        EntityStorageAccessor entityAccess = (EntityStorageAccessor) entityStorage;
        this.entities = entityAccess.serverutilitycommands$getSimpleRegionStorage();
        this.emptyEntityChunks = entityAccess.serverutilitycommands$getEmptyChunks();
        this.poiManager = level.getPoiManager();
        this.poiAccess = (SectionStorageAccessor) poiManager;
        this.poi = poiAccess.serverutilitycommands$getSimpleRegionStorage();
    }

    static PruneStorage of(ServerLevel level) {
        return new PruneStorage(level);
    }

    /** Reads chunks' summaries without loading them. Safe from any thread. */
    net.minecraft.world.level.chunk.storage.ChunkScanAccess scanner() {
        return chunkMap.chunkScanner();
    }

    /**
     * Whether the game has this chunk in memory, is still saving it, keeps it loaded on purpose, or has its
     * entities in memory. World Prune never reads for a backup, removes or restores such a chunk.
     */
    boolean inUse(long key) {
        return chunkMapAccess.serverutilitycommands$getUpdatingChunk(key) != null
                || chunkMapAccess.serverutilitycommands$getPendingUnloads().containsKey(key)
                || level.getForceLoadedChunks().contains(key)
                || entityManager.serverutilitycommands$getChunkLoadStatuses().containsKey(key);
    }

    /**
     * Every chunk in use right now that the game can list, for dropping chunks it touched while a backup was
     * being read. Mods that keep chunks their own way (C2ME) leave partly loaded ones out of the game's list,
     * so anything about to be removed or restored has to pass inUse too.
     */
    void forEachInUse(java.util.function.LongConsumer action) {
        chunkMapAccess.serverutilitycommands$getUpdatingChunkMap().keySet().forEach(action);
        chunkMapAccess.serverutilitycommands$getPendingUnloads().keySet().forEach(action);
        level.getForceLoadedChunks().forEach(action);
        entityManager.serverutilitycommands$getChunkLoadStatuses().keySet().forEach(action);
    }

    /** Reads a chunk's terrain, entities and points of interest as they are saved now. */
    CompletableFuture<ChunkBackup> read(long key) {
        ChunkPos pos = new ChunkPos(ChunkKeys.x(key), ChunkKeys.z(key));
        CompletableFuture<Optional<CompoundTag>> region = chunkMap.read(pos);
        CompletableFuture<Optional<CompoundTag>> entityTag = entities.read(pos);
        CompletableFuture<Optional<CompoundTag>> poiTag = poi.read(pos);
        return CompletableFuture.allOf(region, entityTag, poiTag).thenApply(ignored -> new ChunkBackup(key,
                region.join().orElse(null), entityTag.join().orElse(null), poiTag.join().orElse(null)));
    }

    /** Reads only a chunk's terrain as it is saved now. Empty if it isn't saved. */
    CompletableFuture<Optional<CompoundTag>> readTerrain(long key) {
        return chunkMap.read(new ChunkPos(ChunkKeys.x(key), ChunkKeys.z(key)));
    }

    /** Removes a chunk from the saved world. The next visit generates it fresh. */
    void delete(long key) {
        ChunkPos pos = new ChunkPos(ChunkKeys.x(key), ChunkKeys.z(key));
        chunkMap.write(pos, IOWorker.STORE_EMPTY);
        entities.write(pos, IOWorker.STORE_EMPTY);
        emptyEntityChunks.add(key);
        poi.write(pos, IOWorker.STORE_EMPTY);
        forget(key);
    }

    /** Puts a backed-up chunk back exactly as it was saved. */
    void restore(ChunkBackup backup) {
        long key = backup.key();
        ChunkPos pos = new ChunkPos(ChunkKeys.x(key), ChunkKeys.z(key));
        chunkMap.write(pos, backup.region() == null ? IOWorker.STORE_EMPTY : () -> backup.region().copy());
        if (backup.entities() == null) {
            entities.write(pos, IOWorker.STORE_EMPTY);
            emptyEntityChunks.add(key);
        } else {
            entities.write(pos, backup.entities().copy());
            emptyEntityChunks.remove(key);
        }
        poi.write(pos, backup.poi() == null ? IOWorker.STORE_EMPTY : () -> backup.poi().copy());
        forget(key);
    }

    /** Drops what the game remembers about a chunk's saved state, so its next read comes from the files. */
    private void forget(long key) {
        chunkMapAccess.serverutilitycommands$getChunkTypeCache().remove(key);
        int x = ChunkKeys.x(key);
        int z = ChunkKeys.z(key);
        for (int y = level.getMinSectionY(); y <= level.getMaxSectionY(); y++) {
            poiAccess.serverutilitycommands$getStorage().remove(SectionPos.asLong(x, y, z));
        }
        poiAccess.serverutilitycommands$getDirtyChunks().remove(key);
        ((PoiManagerAccessor) poiManager).serverutilitycommands$getCheckedChunks().remove(key);
        synchronized (poiAccess.serverutilitycommands$getLoadLock()) {
            poiAccess.serverutilitycommands$getLoadedChunks().remove(key);
            poiAccess.serverutilitycommands$getPendingLoads().remove(key);
        }
    }

    /** Finishes every queued write to disk. */
    CompletableFuture<Void> flush() {
        return CompletableFuture.allOf(chunkMap.synchronize(true), entities.synchronize(true), poi.synchronize(true));
    }
}
