package net.wbmjunior.serverutilitycommands.prune;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import net.wbmjunior.serverutilitycommands.ServerUtilityCommands;
import net.wbmjunior.serverutilitycommands.util.JsonFiles;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.channels.Channels;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.LongPredicate;

/**
 * World Prune's backups, one folder each in world/serverutilitycommands/prune-backups/. A folder holds
 * manifest.json and the removed chunks' saved data in chunks-0000.nbt, chunks-0001.nbt and so on, written
 * and synced to disk before anything is removed.
 */
final class PruneBackups {
    private static final DateTimeFormatter ID = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    /** What a backup holds and how far its prune got. Saved as manifest.json. */
    static final class Manifest {
        String id;
        String dimension;
        long createdAt;
        String createdBy;
        /** "backing up", "removing", "done" (can be undone), "undone" or "failed". */
        String state;
        int files;
        long[] removed = new long[0];
        int restored;
    }

    private PruneBackups() {}

    static Path root(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve(ServerUtilityCommands.MOD_ID).resolve("prune-backups");
    }

    static String newId(MinecraftServer server) {
        String id = LocalDateTime.now().format(ID);
        String unique = id;
        for (int i = 2; Files.exists(root(server).resolve(unique)); i++) unique = id + "-" + i;
        return unique;
    }

    static Path chunkFile(Path folder, int index) {
        return folder.resolve("chunks-%04d.nbt".formatted(index));
    }

    /** Writes one batch of chunks and makes sure it reached the disk. */
    static void writeChunks(Path folder, int index, List<ChunkBackup> chunks) throws IOException {
        ListTag list = new ListTag();
        for (ChunkBackup chunk : chunks) list.add(chunk.toTag());
        CompoundTag root = new CompoundTag();
        root.put("chunks", list);
        Files.createDirectories(folder);
        Path file = chunkFile(folder, index);
        Path temp = file.resolveSibling(file.getFileName() + ".tmp");
        // The game writes this file with every byte synced to disk.
        NbtIo.writeCompressed(root, temp);
        Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }

    /** Reads one batch back, keeping only the chunks the filter accepts. */
    static List<ChunkBackup> readChunks(Path folder, int index, LongPredicate keep) throws IOException {
        CompoundTag root = NbtIo.readCompressed(chunkFile(folder, index), NbtAccounter.unlimitedHeap());
        List<ChunkBackup> chunks = new ArrayList<>();
        for (Tag entry : root.getList("chunks", Tag.TAG_COMPOUND)) {
            if (!(entry instanceof CompoundTag tag)) continue;
            ChunkBackup chunk = ChunkBackup.fromTag(tag);
            if (keep.test(chunk.key())) chunks.add(chunk);
        }
        return chunks;
    }

    /** Saves the manifest and syncs it, throwing if that fails, since removing chunks waits on it. */
    static void writeManifest(Path folder, Manifest manifest) throws IOException {
        Files.createDirectories(folder);
        Path file = folder.resolve("manifest.json");
        Path temp = folder.resolve("manifest.json.tmp");
        try (FileChannel channel = FileChannel.open(temp, StandardOpenOption.CREATE, StandardOpenOption.WRITE,
                StandardOpenOption.TRUNCATE_EXISTING)) {
            Writer writer = Channels.newWriter(channel, StandardCharsets.UTF_8);
            JsonFiles.GSON.toJson(manifest, writer);
            writer.flush();
            channel.force(true);
        }
        Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }

    static Manifest readManifest(Path folder) {
        Path file = folder.resolve("manifest.json");
        if (!Files.exists(file)) return null;
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            Manifest manifest = JsonFiles.GSON.fromJson(reader, Manifest.class);
            if (manifest == null || manifest.id == null) return null;
            if (manifest.removed == null) manifest.removed = new long[0];
            return manifest;
        } catch (Exception e) {
            ServerUtilityCommands.LOG.warn("Couldn't read World Prune backup {}", file, e);
            return null;
        }
    }

    /** Every backup, newest first. */
    static List<Manifest> list(MinecraftServer server) {
        List<Manifest> manifests = new ArrayList<>();
        Path root = root(server);
        if (!Files.isDirectory(root)) return manifests;
        try (var folders = Files.list(root)) {
            folders.filter(Files::isDirectory).forEach(folder -> {
                Manifest manifest = readManifest(folder);
                if (manifest != null) manifests.add(manifest);
            });
        } catch (IOException e) {
            ServerUtilityCommands.LOG.warn("Couldn't list World Prune backups", e);
        }
        manifests.sort(Comparator.comparingLong((Manifest m) -> m.createdAt).reversed());
        return manifests;
    }

    static long size(Path folder) {
        try (var files = Files.walk(folder)) {
            return files.filter(Files::isRegularFile).mapToLong(file -> {
                try {
                    return Files.size(file);
                } catch (IOException e) {
                    return 0;
                }
            }).sum();
        } catch (IOException e) {
            return 0;
        }
    }

    static void delete(Path folder) throws IOException {
        try (var files = Files.walk(folder)) {
            for (Path file : files.sorted(Comparator.reverseOrder()).toList()) Files.delete(file);
        }
    }
}
