package net.wbmjunior.serverutilitycommands.data;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import net.wbmjunior.serverutilitycommands.ServerUtilityCommands;
import net.wbmjunior.serverutilitycommands.util.JsonFiles;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Stores one small JSON file per player in world/serverutilitycommands/players/.
 * Files are written right away, which keeps data safe without hooking into world saving on either loader.
 */
public final class PlayerDataStore {
    private static final Map<UUID, PlayerData> CACHE = new HashMap<>();
    private static Path directory;

    private PlayerDataStore() {}

    public static void open(MinecraftServer server) {
        CACHE.clear();
        directory = server.getWorldPath(LevelResource.ROOT).resolve(ServerUtilityCommands.MOD_ID).resolve("players");
    }

    public static void close() {
        CACHE.clear();
        directory = null;
    }

    /** Whether a world is loaded, so there's somewhere to read player files from. */
    public static boolean isOpen() {
        return directory != null;
    }

    public static PlayerData get(UUID player) {
        return CACHE.computeIfAbsent(player,
                id -> JsonFiles.read(directory == null ? null : file(id), PlayerData.class, PlayerData::new));
    }

    public static void save(UUID player) {
        PlayerData data = CACHE.get(player);
        if (data != null && directory != null) JsonFiles.write(file(player), data);
    }

    /** Every player with a saved file, whether or not they're online. */
    public static List<UUID> knownPlayers() {
        List<UUID> players = new ArrayList<>(CACHE.keySet());
        if (directory == null || !Files.isDirectory(directory)) return players;
        try (var files = Files.list(directory)) {
            files.forEach(file -> {
                String name = file.getFileName().toString();
                if (!name.endsWith(".json")) return;
                try {
                    UUID id = UUID.fromString(name.substring(0, name.length() - 5));
                    if (!players.contains(id)) players.add(id);
                } catch (IllegalArgumentException ignored) {
                    // Not a player's file.
                }
            });
        } catch (IOException e) {
            ServerUtilityCommands.LOG.warn("Couldn't list saved players", e);
        }
        return players;
    }

    private static Path file(UUID player) {
        return directory.resolve(player + ".json");
    }
}
