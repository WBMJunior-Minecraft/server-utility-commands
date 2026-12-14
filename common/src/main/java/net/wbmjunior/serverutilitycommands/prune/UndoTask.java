package net.wbmjunior.serverutilitycommands.prune;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.wbmjunior.serverutilitycommands.ServerUtilityCommands;
import net.wbmjunior.serverutilitycommands.util.Messages;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

/**
 * Puts a prune's chunks back from its backup, one backup file at a time: the file is read off the
 * server thread, then its chunks are written back through the game's storage in one tick. A chunk the
 * game has in memory right now is skipped, since writing under it would be lost or clash.
 */
final class UndoTask implements WorldPrune.Task {
    private final CommandSourceStack source;
    private final PruneStorage storage;
    private final PruneBackups.Manifest manifest;
    private final Path folder;
    private final LongSet removed;
    private int file;
    private CompletableFuture<List<ChunkBackup>> loading;
    private CompletableFuture<Void> flush;
    private int restored;
    private final LongSet skipped = new LongOpenHashSet();
    private volatile boolean cancelled;

    private UndoTask(CommandSourceStack source, PruneStorage storage, PruneBackups.Manifest manifest, Path folder) {
        this.source = source;
        this.storage = storage;
        this.manifest = manifest;
        this.folder = folder;
        this.removed = new LongOpenHashSet(manifest.removed);
    }

    /** Starts undoing a backup. Returns a reason it can't, or null. */
    static String start(CommandSourceStack source, PruneBackups.Manifest manifest) {
        if ("undone".equals(manifest.state)) return "Backup " + manifest.id + " was already put back";
        if (!"done".equals(manifest.state) && !"removing".equals(manifest.state)) {
            return "Backup " + manifest.id + " never removed anything, so there's nothing to put back";
        }
        ServerLevel level = WorldPrune.level(source.getServer(), manifest.dimension);
        if (level == null) return "The world " + manifest.dimension + " isn't loaded";
        Path folder = PruneBackups.root(source.getServer()).resolve(manifest.id);
        UndoTask task = new UndoTask(source, PruneStorage.of(level), manifest, folder);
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
        for (ChunkBackup chunk : chunks) {
            if (storage.inUse(chunk.key())) {
                skipped.add(chunk.key());
            } else {
                storage.restore(chunk);
                restored++;
            }
        }
        loading = null;
        file++;
        return false;
    }

    private boolean finish() {
        manifest.state = "undone";
        manifest.restored = restored;
        try {
            PruneBackups.writeManifest(folder, manifest);
        } catch (IOException e) {
            ServerUtilityCommands.LOG.warn("World Prune couldn't mark backup {} as put back", manifest.id, e);
        }
        ServerUtilityCommands.LOG.info("World Prune put back {} chunks in {} from backup {}", restored, manifest.dimension, manifest.id);
        source.sendSystemMessage(Messages.success("Put back %s chunks in %s from backup %s.",
                WorldPrune.count(restored), manifest.dimension, manifest.id));
        if (!skipped.isEmpty()) {
            source.sendSystemMessage(Messages.info("%s chunks were in use, so they kept their new land. Move everyone away from them and run /prune undo %s again to finish.",
                    WorldPrune.count(skipped.size()), manifest.id));
            manifest.state = "done";
            manifest.removed = skipped.toLongArray();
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
