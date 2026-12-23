package net.wbmjunior.serverutilitycommands.prune;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.visitors.CollectFields;
import net.minecraft.nbt.visitors.FieldSelector;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.storage.ChunkScanAccess;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.LongPredicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The dry run. Runs off the server thread: lists the chunks saved in a world's region files, reads only
 * the few fields it needs from each (time players spent there, whether it finished generating, its block
 * entities) through the game's own reader, and decides what can go. It never writes anything.
 */
final class PruneScanner {
    private static final Pattern REGION = Pattern.compile("r\\.(-?\\d+)\\.(-?\\d+)\\.mca");
    private static final int IN_FLIGHT = 64;

    /** Chunk bounds of an area scan, inclusive, or null for the whole world. */
    record Area(int minX, int minZ, int maxX, int maxZ, boolean everything) {
        boolean contains(int x, int z) {
            return x >= minX && x <= maxX && z >= minZ && z <= maxZ;
        }
    }

    record Settings(long maxInhabitedTicks, int buffer, boolean keepItems) {}

    final AtomicInteger scanned = new AtomicInteger();
    final AtomicInteger total = new AtomicInteger();
    final AtomicBoolean cancelled = new AtomicBoolean();

    private final String owner;
    private final String dimension;
    private final Path regionDir;
    private final ChunkScanAccess reader;
    private final LongSet protectedChunks;
    private final LongSet inUse;
    private final Area area;
    private final Settings settings;
    /** Bytes each saved chunk takes. Filled in by run. */
    private final Long2IntOpenHashMap sizes = new Long2IntOpenHashMap();
    private final LongSet unfinished = new LongOpenHashSet();

    PruneScanner(String owner, String dimension, Path regionDir, ChunkScanAccess reader, LongSet protectedChunks,
                 LongSet inUse, Area area, Settings settings) {
        this.owner = owner;
        this.dimension = dimension;
        this.regionDir = regionDir;
        this.reader = reader;
        this.protectedChunks = protectedChunks;
        this.inUse = inUse;
        this.area = area;
        this.settings = settings;
    }

    PrunePlan run() throws IOException {
        // Chunks saved in the scanned part of the world, and a margin around it for the buffer check.
        listSavedChunks(sizes);

        LongSet kept = new LongOpenHashSet();
        LongArrayList toRead = new LongArrayList();
        int existing = 0;
        int keptProtected = 0;
        int keptLoaded = 0;
        for (long key : sizes.keySet()) {
            // Outside a picked area: not read, and not treated as kept, so the area's own edge can go.
            // The admin picked that edge; the buffer only guards what's kept inside it.
            if (area != null && !area.contains(ChunkKeys.x(key), ChunkKeys.z(key))) continue;
            existing++;
            if (protectedChunks.contains(key)) {
                kept.add(key);
                keptProtected++;
            } else if (inUse.contains(key)) {
                kept.add(key);
                keptLoaded++;
            } else {
                toRead.add(key);
            }
        }
        total.set(toRead.size());

        LongArrayList candidates = new LongArrayList();
        int keptVisited = 0;
        int keptItems = 0;
        int keptOld = 0;
        for (int start = 0; start < toRead.size(); start += IN_FLIGHT) {
            if (cancelled.get()) return null;
            int end = Math.min(toRead.size(), start + IN_FLIGHT);
            List<CollectFields> visitors = new ArrayList<>();
            List<CompletableFuture<Void>> reads = new ArrayList<>();
            for (int i = start; i < end; i++) {
                long key = toRead.getLong(i);
                CollectFields visitor = new CollectFields(
                        new FieldSelector(LongTag.TYPE, "InhabitedTime"),
                        new FieldSelector(StringTag.TYPE, "status"),
                        new FieldSelector(StringTag.TYPE, "Status"),
                        new FieldSelector(ListTag.TYPE, "block_entities"));
                visitors.add(visitor);
                reads.add(reader.scanChunk(new ChunkPos(ChunkKeys.x(key), ChunkKeys.z(key)), visitor));
            }
            for (int i = start; i < end; i++) {
                long key = toRead.getLong(i);
                CompoundTag tag;
                try {
                    reads.get(i - start).join();
                    tag = visitors.get(i - start).getResult() instanceof CompoundTag compound ? compound : null;
                } catch (RuntimeException e) {
                    // A chunk the game can't read is left alone.
                    kept.add(key);
                    keptOld++;
                    continue;
                }
                scanned.incrementAndGet();
                if (tag == null || tag.isEmpty()) {
                    kept.add(key);
                    keptOld++;
                    continue;
                }
                // 1.21.1 calls it "Status"; newer versions of the game "status".
                String status = tag.contains("status", Tag.TAG_STRING) ? tag.getString("status") : tag.getString("Status");
                if (status.isEmpty()) {
                    // Saved by an old version of the game; it gets updated when next loaded. Keep it.
                    kept.add(key);
                    keptOld++;
                } else if (!status.equals("minecraft:full") && !status.equals("full")) {
                    // Never finished generating, so nobody has been there. It will generate the same way.
                    candidates.add(key);
                    unfinished.add(key);
                } else if (area != null && area.everything()) {
                    candidates.add(key);
                } else if (tag.getLong("InhabitedTime") > settings.maxInhabitedTicks()) {
                    kept.add(key);
                    keptVisited++;
                } else if (settings.keepItems() && hasPlayerItems(tag)) {
                    kept.add(key);
                    keptItems++;
                } else {
                    candidates.add(key);
                }
            }
        }

        // Keep a ring of chunks around everything kept, so new land never meets old land mid-feature.
        LongArrayList chunks = new LongArrayList();
        int keptBuffer = 0;
        long bytes = 0;
        int buffer = settings.buffer();
        for (long key : candidates) {
            if (nearKept(key, kept, buffer)) {
                keptBuffer++;
            } else {
                chunks.add(key);
                bytes += sizes.get(key);
            }
        }
        if (cancelled.get()) return null;
        return new PrunePlan(owner, dimension, System.currentTimeMillis(), chunks.toLongArray(),
                area != null && area.everything(), existing, unfinished.size(), keptProtected, keptLoaded, keptVisited,
                keptItems, keptBuffer, keptOld, bytes);
    }

    /** The finished plan without the chunks that turned out to be in use, counted as loaded instead. */
    PrunePlan without(PrunePlan plan, LongPredicate inUse) {
        LongArrayList chunks = new LongArrayList(plan.chunks().length);
        long bytes = plan.bytes();
        int stillUnfinished = plan.unfinished();
        for (long key : plan.chunks()) {
            if (inUse.test(key)) {
                bytes -= sizes.get(key);
                if (unfinished.contains(key)) stillUnfinished--;
            } else {
                chunks.add(key);
            }
        }
        int loaded = plan.chunks().length - chunks.size();
        if (loaded == 0) return plan;
        return new PrunePlan(plan.owner(), plan.dimension(), plan.createdAt(), chunks.toLongArray(), plan.everything(),
                plan.existing(), stillUnfinished, plan.keptProtected(), plan.keptLoaded() + loaded, plan.keptVisited(),
                plan.keptItems(), plan.keptBuffer(), plan.keptOld(), bytes);
    }

    private static boolean nearKept(long key, LongSet kept, int buffer) {
        int x = ChunkKeys.x(key);
        int z = ChunkKeys.z(key);
        for (int dx = -buffer; dx <= buffer; dx++) {
            for (int dz = -buffer; dz <= buffer; dz++) {
                if ((dx != 0 || dz != 0) && kept.contains(ChunkKeys.pack(x + dx, z + dz))) return true;
            }
        }
        return false;
    }

    /** Signs, or containers holding items that aren't untouched loot, mean someone was here. */
    static boolean hasPlayerItems(CompoundTag chunk) {
        ListTag blockEntities = chunk.getList("block_entities", Tag.TAG_COMPOUND);
        for (Tag entry : blockEntities) {
            if (!(entry instanceof CompoundTag blockEntity)) continue;
            String id = blockEntity.getString("id");
            if (id.endsWith("sign")) return true;
            if (!blockEntity.getList("Items", Tag.TAG_COMPOUND).isEmpty() && !blockEntity.contains("LootTable")) return true;
        }
        return false;
    }

    /**
     * Reads each region file's table of contents (its first 4 KiB), which says which of its 1,024 chunks are
     * saved and how much room each takes. Reading it while the game writes can at worst miss a brand new
     * chunk, which is then simply kept.
     */
    private void listSavedChunks(Long2IntOpenHashMap sizes) throws IOException {
        if (!Files.isDirectory(regionDir)) return;
        int margin = settings.buffer();
        List<Path> files;
        try (var stream = Files.list(regionDir)) {
            files = stream.toList();
        }
        byte[] header = new byte[4096];
        for (Path file : files) {
            if (cancelled.get()) return;
            Matcher matcher = REGION.matcher(file.getFileName().toString());
            if (!matcher.matches()) continue;
            int regionX = Integer.parseInt(matcher.group(1));
            int regionZ = Integer.parseInt(matcher.group(2));
            if (area != null && (regionX * 32 + 31 < area.minX() - margin || regionX * 32 > area.maxX() + margin
                    || regionZ * 32 + 31 < area.minZ() - margin || regionZ * 32 > area.maxZ() + margin)) {
                continue;
            }
            int read;
            try (InputStream in = Files.newInputStream(file)) {
                read = in.readNBytes(header, 0, header.length);
            }
            if (read < header.length) continue;
            ByteBuffer offsets = ByteBuffer.wrap(header);
            for (int i = 0; i < 1024; i++) {
                int entry = offsets.getInt(i * 4);
                if (entry == 0) continue;
                int x = regionX * 32 + (i & 31);
                int z = regionZ * 32 + (i >> 5);
                if (area != null && (x < area.minX() - margin || x > area.maxX() + margin
                        || z < area.minZ() - margin || z > area.maxZ() + margin)) {
                    continue;
                }
                sizes.put(ChunkKeys.pack(x, z), (entry & 0xFF) * 4096);
            }
        }
    }

    String dimension() {
        return dimension;
    }
}
