package net.wbmjunior.serverutilitycommands.prune;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.wbmjunior.serverutilitycommands.ServerUtilityCommands;
import net.wbmjunior.serverutilitycommands.util.Messages;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

/**
 * Puts a prune's chunks back from its backup, one backup file at a time: the file is read off the
 * server thread, then its chunks are written back through the game's storage in one tick. A chunk the
 * game has in memory right now is skipped, since writing under it would be lost or clash. So is a chunk
 * that came back after the prune and that players have spent time in since, since they may have built
 * there; {@code /prune undo <backup> anyway} puts the old land back over those too.
 */
final class UndoTask implements WorldPrune.Task {
    private final CommandSourceStack source;
    private final PruneStorage storage;
    private final PruneBackups.Manifest manifest;
    private final Path folder;
    private final LongSet removed;
    private final boolean anyway;
    private int file;
    private CompletableFuture<List<ChunkBackup>> loading;
    private List<ChunkBackup> checking;
    private List<CompletableFuture<Optional<CompoundTag>>> now;
    private CompletableFuture<Void> flush;
    private int restored;
    private final LongSet skipped = new LongOpenHashSet();
    private final LongSet changed = new LongOpenHashSet();
    private volatile boolean cancelled;

    private UndoTask(CommandSourceStack source, PruneStorage storage, PruneBackups.Manifest manifest, Path folder, boolean anyway) {
        this.source = source;
        this.anyway = anyway;
        this.storage = storage;
        this.manifest = manifest;
        this.folder = folder;
        this.removed = new LongOpenHashSet(manifest.removed);
    }

    /** Starts undoing a backup. Returns a reason it can't, or null. */
    static String start(CommandSourceStack source, PruneBackups.Manifest manifest) {
        return start(source, manifest, false);
    }

    /** Starts undoing a backup. With anyway, chunks players were in since the prune are put back too. */
    static String start(CommandSourceStack source, PruneBackups.Manifest manifest, boolean anyway) {
        if ("undone".equals(manifest.state)) return "Backup " + manifest.id + " was already put back";
        if (!"done".equals(manifest.state) && !"removing".equals(manifest.state)) {
            return "Backup " + manifest.id + " never removed anything, so there's nothing to put back";
        }
        ServerLevel level = WorldPrune.level(source.getServer(), manifest.dimension);
        if (level == null) return "The world " + manifest.dimension + " isn't loaded";
        Path folder = PruneBackups.root(source.getServer()).resolve(manifest.id);
        UndoTask task = new UndoTask(source, PruneStorage.of(level), manifest, folder, anyway);
        WorldPrune.start(task);
        source.sendSystemMessage(Messages.info("Putting back %s chunks from backup %s...",
                WorldPrune.count(manifest.removed.length), manifest.id));
        return null;
    }

    @Override
    public boolean tick(MinecraftServer server) {
        if (cancelled) return true;
        if (flush != null) {
            if (!flush.isDone()) return false;
            return finish();
        }
        if (checking != null) return putBack();
        if (loading == null) {
            if (file >= manifest.files) {
                flush = storage.flush();
                return false;
            }
            int index = file;
            loading = CompletableFuture.supplyAsync(() -> {
                try {
                    return PruneBackups.readChunks(folder, index, removed::contains);
                } catch (IOException e) {
                    throw new CompletionException(e);
                }
            }, WorldPrune.executor());
            return false;
        }
        if (!loading.isDone()) return false;
        List<ChunkBackup> chunks;
        try {
            chunks = loading.join();
        } catch (RuntimeException e) {
            Throwable cause = e.getCause() != null ? e.getCause() : e;
            ServerUtilityCommands.LOG.error("World Prune couldn't read backup file {} of {}", file, manifest.id, cause);
            source.sendSystemMessage(Messages.error("Couldn't read part of backup %s (%s). Its other parts are still being put back.",
                    manifest.id, cause.getMessage()));
            chunks = List.of();
        }
        // Reads asked for now come before the writes below in the game's queue, so they see the land
        // as it is before anything is put back.
        checking = new ArrayList<>(chunks.size());
        now = new ArrayList<>(chunks.size());
        for (ChunkBackup chunk : chunks) {
            if (storage.inUse(chunk.key())) {
                skipped.add(chunk.key());
            } else {
                checking.add(chunk);
                now.add(anyway ? CompletableFuture.completedFuture(Optional.empty()) : storage.readTerrain(chunk.key()));
            }
        }
        loading = null;
        return false;
    }

    /** Puts back the chunks of the current file once their land as it is now has been read. */
    private boolean putBack() {
        for (CompletableFuture<Optional<CompoundTag>> read : now) {
            if (!read.isDone()) return false;
        }
        for (int i = 0; i < checking.size(); i++) {
            ChunkBackup chunk = checking.get(i);
            Optional<CompoundTag> current;
            try {
                current = now.get(i).join();
            } catch (RuntimeException e) {
                // If the chunk as it is now can't be read, leave it alone rather than guess.
                ServerUtilityCommands.LOG.warn("World Prune couldn't read chunk {}, {} as it is now, so it was left as it is",
                        ChunkKeys.x(chunk.key()), ChunkKeys.z(chunk.key()), e);
                changed.add(chunk.key());
                continue;
            }
            if (storage.inUse(chunk.key())) {
                skipped.add(chunk.key());
            } else if (current.isPresent() && current.get().getLongOr("InhabitedTime", 0L) > 0L) {
                changed.add(chunk.key());
            } else {
                storage.restore(chunk);
                restored++;
            }
        }
        checking = null;
        now = null;
        file++;
        return false;
    }

    private boolean finish() {
        manifest.state = "undone";
        manifest.restored += restored;
        try {
            PruneBackups.writeManifest(folder, manifest);
        } catch (IOException e) {
            ServerUtilityCommands.LOG.warn("World Prune couldn't mark backup {} as put back", manifest.id, e);
        }
        ServerUtilityCommands.LOG.info("World Prune put back {} chunks in {} from backup {}", restored, manifest.dimension, manifest.id);
        source.sendSystemMessage(Messages.success("Put back %s chunks in %s from backup %s.",
                WorldPrune.count(restored), manifest.dimension, manifest.id));
        if (!changed.isEmpty()) {
            long[] keys = changed.toLongArray();
            java.util.Arrays.sort(keys);
            StringBuilder where = new StringBuilder();
            for (int i = 0; i < Math.min(keys.length, 8); i++) {
                if (i > 0) where.append("; ");
                where.append(ChunkKeys.x(keys[i]) * 16 + 8).append(", ").append(ChunkKeys.z(keys[i]) * 16 + 8);
            }
            if (keys.length > 8) where.append("; and ").append(keys.length - 8).append(" more in the server log");
            StringBuilder all = new StringBuilder();
            for (long key : keys) all.append(" [").append(ChunkKeys.x(key) * 16 + 8).append(", ").append(ChunkKeys.z(key) * 16 + 8).append(']');
            ServerUtilityCommands.LOG.info("World Prune left {} chunks from backup {} as they are now, since players were in them after the prune:{}",
                    keys.length, manifest.id, all);
            source.sendSystemMessage(Messages.info("%s chunks were left as they are now, because players were in them after the prune and may have built there (around x, z: %s). /prune undo %s anyway puts the old land back over them too, losing anything new there.",
                    WorldPrune.count(keys.length), where, manifest.id));
        }
        if (!skipped.isEmpty()) {
            source.sendSystemMessage(Messages.info("%s chunks were in use, so they kept their new land. Move everyone away from them and run /prune undo %s again to finish.",
                    WorldPrune.count(skipped.size()), manifest.id));
        }
        if (!skipped.isEmpty() || !changed.isEmpty()) {
            LongSet left = new LongOpenHashSet(skipped);
            left.addAll(changed);
            manifest.state = "done";
            manifest.removed = left.toLongArray();
            try {
                PruneBackups.writeManifest(folder, manifest);
            } catch (IOException ignored) {
                // Reported above as a warning already, if the disk is the problem.
            }
        }
        return true;
    }

    @Override
    public String describe() {
        return "Putting back backup %s: file %d of %d".formatted(manifest.id, Math.min(file + 1, manifest.files), manifest.files);
    }

    @Override
    public void cancel() {
        cancelled = true;
    }
}
