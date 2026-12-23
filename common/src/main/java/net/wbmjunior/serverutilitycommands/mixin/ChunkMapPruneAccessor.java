package net.wbmjunior.serverutilitycommands.mixin;

import it.unimi.dsi.fastutil.longs.Long2ByteMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Lets World Prune see which chunks are in memory (or still being unloaded), so it never touches a
 * chunk the game is using, and forget the game's note of whether a pruned chunk was finished.
 */
@Mixin(ChunkMap.class)
public interface ChunkMapPruneAccessor {
    @Accessor("updatingChunkMap")
    Long2ObjectLinkedOpenHashMap<ChunkHolder> serverutilitycommands$getUpdatingChunkMap();

    /**
     * One chunk from that map, or null, through the game's own method. Mods that keep chunks their own way
     * (C2ME) leave the map empty but still answer this.
     */
    @Invoker("getUpdatingChunkIfPresent")
    ChunkHolder serverutilitycommands$getUpdatingChunk(long key);

    @Accessor("pendingUnloads")
    Long2ObjectLinkedOpenHashMap<ChunkHolder> serverutilitycommands$getPendingUnloads();

    @Accessor("chunkTypeCache")
    Long2ByteMap serverutilitycommands$getChunkTypeCache();
}
