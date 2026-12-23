package net.wbmjunior.serverutilitycommands.prune;

import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.wbmjunior.serverutilitycommands.ServerUtilityCommands;
import net.wbmjunior.serverutilitycommands.config.Config;
import net.wbmjunior.serverutilitycommands.util.Messages;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * Removes a confirmed plan's chunks, in this order:
 * 1. Reads each chunk's saved terrain, entities and points of interest, and writes them to the backup,
 *    synced to disk. Any chunk the game loads meanwhile is dropped from the plan.
 * 2. Records in the manifest which chunks are about to go.
 * 3. Removes them through the game's own storage, all in one tick, skipping any chunk in use.
 * 4. Waits for the game to finish writing, then marks the backup as ready to undo.
 */
final class RemoveTask implements WorldPrune.Task {
    private static final int BATCH = 128;
    private static final int IN_FLIGHT = 256;

    private enum Phase { READING, WRITING, FLUSHING, DONE }

    private final CommandSourceStack source;
    private final PruneStorage storage;
    private final PruneBackups.Manifest manifest;
    private final Path folder;
    private final long[] queue;
    private final LongSet planned;
    private final LongSet dropped = new LongOpenHashSet();
    private final LongArrayList backedUp = new LongArrayList();
    private final Long2ObjectLinkedOpenHashMap<CompletableFuture<ChunkBackup>> reading = new Long2ObjectLinkedOpenHashMap<>();
    private final List<CompletableFuture<Void>> writes = new ArrayList<>();
    private List<ChunkBackup> batch = new ArrayList<>();
    private int next;
    private int asked;
    private Phase phase = Phase.READING;
    private CompletableFuture<Void> flush;
    private int removed;
    private int ticks;
    private volatile boolean cancelled;

    private RemoveTask(CommandSourceStack source, PruneStorage storage, String id, long[] chunks) {
        this.source = source;
        this.storage = storage;
        this.queue = chunks;
        this.planned = new LongOpenHashSet(chunks);
        this.folder = PruneBackups.root(storage.level.getServer()).resolve(id);
        this.manifest = new PruneBackups.Manifest();
        manifest.id = id;
        manifest.dimension = WorldPrune.dimensionId(storage.level);
        manifest.createdAt = System.currentTimeMillis();
        manifest.createdBy = source.getTextName();
        manifest.state = "backing up";
    }

    /**
     * Starts removing a plan's chunks, leaving out any that became protected since the scan.
     * Returns a reason it can't, or null.
     */
    static String start(CommandSourceStack source, PrunePlan plan) {
        ServerLevel level = WorldPrune.level(source.getServer(), plan.dimension());
        if (level == null) return "The world " + plan.dimension() + " isn't loaded any more";
        // The admin confirming has chosen these chunks, so where they stand doesn't protect anything.
        // Chunks loaded around them are still skipped below.
        LongSet protectedNow = Protection.build(level, Config.get().worldPrune.protectRadiusChunks,
                source.getPlayer() != null ? source.getPlayer().getUUID() : null);
        LongArrayList chunks = new LongArrayList();
        for (long key : plan.chunks()) {
            if (!protectedNow.contains(key)) chunks.add(key);
        }
        RemoveTask task = new RemoveTask(source, PruneStorage.of(level), PruneBackups.newId(source.getServer()), chunks.toLongArray());
        try {
            PruneBackups.writeManifest(task.folder, task.manifest);
        } catch (IOException e) {
            ServerUtilityCommands.LOG.error("World Prune couldn't start a backup", e);
            return "Couldn't create the backup folder (" + e.getMessage() + ")";
        }
        WorldPrune.start(task);
        source.sendSystemMessage(Messages.info("Backing up %s chunks to prune-backups/%s before removing them...",
                WorldPrune.count(chunks.size()), task.manifest.id));
        return null;
    }

    @Override
    public boolean tick(MinecraftServer server) {
        if (cancelled) return true;
        ticks++;
        return switch (phase) {
            case READING -> read();
            case WRITING -> write();
            case FLUSHING -> flush();
            case DONE -> true;
        };
    }

    private boolean read() {
        dropInUse();
        while (next < queue.length && reading.size() < IN_FLIGHT) {
            long key = queue[next++];
            if (dropped.contains(key) || storage.inUse(key)) {
                dropped.add(key);
                continue;
            }
            reading.put(key, storage.read(key));
        }
        var iterator = reading.long2ObjectEntrySet().fastIterator();
        while (iterator.hasNext()) {
            var entry = iterator.next();
            CompletableFuture<ChunkBackup> future = entry.getValue();
            if (!future.isDone()) continue;
            // Read the key before removing: the fast iterator reuses its entry.
            long key = entry.getLongKey();
            iterator.remove();
            ChunkBackup backup;
            try {
                backup = future.join();
            } catch (RuntimeException e) {
                ServerUtilityCommands.LOG.warn("World Prune couldn't read chunk {} for the backup, so it stays", ChunkKeys.describe(key), e);
                dropped.add(key);
                continue;
            }
            if (backup.region() == null) {
                // Already gone from the save.
                dropped.add(key);
                continue;
            }
            batch.add(backup);
            backedUp.add(key);
            if (batch.size() >= BATCH) submitBatch();
        }
        if (ticks % 200 == 0) {
            source.sendSystemMessage(Messages.info("World Prune: backed up %s of %s chunks...",
                    WorldPrune.count(backedUp.size()), WorldPrune.count(queue.length)));
        }
        if (next >= queue.length && reading.isEmpty()) {
            if (!batch.isEmpty()) submitBatch();
            phase = Phase.WRITING;
        }
        return false;
    }

    /**
     * Drops chunks the game picked up, since one picked up after its backup was read may have changed. The
     * game's list doesn't always name them all (see forEachInUse), so this also asks about the plan's chunks
     * one by one, getting through the whole plan every second.
     */
    private void dropInUse() {
        storage.forEachInUse(key -> {
            if (planned.contains(key)) dropped.add(key);
        });
        int asks = Math.min(queue.length, Math.max(1024, queue.length / 20));
        for (int i = 0; i < asks; i++) {
            if (asked >= queue.length) asked = 0;
            long key = queue[asked++];
            if (storage.inUse(key)) dropped.add(key);
        }
    }

    private void submitBatch() {
        List<ChunkBackup> chunks = batch;
        int index = manifest.files++;
        batch = new ArrayList<>();
        writes.add(CompletableFuture.runAsync(() -> {
            try {
                PruneBackups.writeChunks(folder, index, chunks);
            } catch (IOException e) {
                throw new java.util.concurrent.CompletionException(e);
            }
        }, WorldPrune.executor()));
    }

    private boolean write() {
        dropInUse();
        for (CompletableFuture<Void> write : writes) {
            if (!write.isDone()) return false;
        }
        for (CompletableFuture<Void> write : writes) {
            if (write.isCompletedExceptionally()) {
                Throwable cause = write.handle((ok, error) -> error).join();
                return fail("Couldn't write the backup (" + (cause.getCause() != null ? cause.getCause().getMessage() : cause.getMessage())
                        + "). Nothing was removed.", cause);
            }
        }

        // The backup is on disk. Record what's about to go, then remove it all in this one tick.
        LongArrayList toRemove = new LongArrayList();
        for (long key : backedUp) {
            // Only ever remove a chunk the plan named, whatever happened above.
            if (planned.contains(key) && !dropped.contains(key) && !storage.inUse(key)) toRemove.add(key);
        }
        manifest.removed = toRemove.toLongArray();
        manifest.state = "removing";
        try {
            PruneBackups.writeManifest(folder, manifest);
        } catch (IOException e) {
            return fail("Couldn't save the backup's list of chunks (" + e.getMessage() + "). Nothing was removed.", e);
        }
        for (long key : toRemove) storage.delete(key);
        removed = toRemove.size();
        flush = storage.flush();
        phase = Phase.FLUSHING;
        return false;
    }

    private boolean flush() {
        if (!flush.isDone()) return false;
        manifest.state = "done";
        try {
            PruneBackups.writeManifest(folder, manifest);
        } catch (IOException e) {
            ServerUtilityCommands.LOG.warn("World Prune couldn't mark backup {} as finished", manifest.id, e);
        }
        phase = Phase.DONE;
        int skipped = queue.length - removed;
        ServerUtilityCommands.LOG.info("World Prune removed {} chunks from {} (backup {})", removed, manifest.dimension, manifest.id);
        source.sendSystemMessage(Messages.success("Pruned %s chunks from %s. Backup: %s (%s).",
                WorldPrune.count(removed), manifest.dimension, manifest.id, WorldPrune.size(PruneBackups.size(folder))));
        if (skipped > 0) {
            source.sendSystemMessage(Messages.info("%s chunks stayed because the game used them during the backup.", WorldPrune.count(skipped)));
        }
        source.sendSystemMessage(Messages.info("Changed your mind? /prune undo %s puts them back.", manifest.id));
        return true;
    }

    private boolean fail(String message, Throwable error) {
        ServerUtilityCommands.LOG.error("World Prune: {}", message, error);
        manifest.state = "failed";
        manifest.removed = new long[0];
        try {
            PruneBackups.writeManifest(folder, manifest);
        } catch (IOException ignored) {
            // Already reporting a disk problem.
        }
        source.sendSystemMessage(Messages.error("%s", message));
        phase = Phase.DONE;
        return true;
    }

    @Override
    public String describe() {
        return switch (phase) {
            case READING -> "Backing up %s: %s of %s chunks".formatted(manifest.dimension,
                    WorldPrune.count(backedUp.size()), WorldPrune.count(queue.length));
            case WRITING -> "Finishing the backup of " + manifest.dimension;
            default -> "Removing chunks from " + manifest.dimension;
        };
    }

    @Override
    public void cancel() {
        cancelled = true;
        if (phase == Phase.READING || phase == Phase.WRITING) {
            manifest.state = "failed";
            manifest.removed = new long[0];
            try {
                PruneBackups.writeManifest(folder, manifest);
            } catch (IOException ignored) {
                // The server is stopping anyway.
            }
        }
    }
}
