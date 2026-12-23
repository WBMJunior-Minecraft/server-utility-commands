package net.wbmjunior.serverutilitycommands.data;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import net.wbmjunior.serverutilitycommands.ServerUtilityCommands;
import net.wbmjunior.serverutilitycommands.util.JsonFiles;

import java.nio.file.Path;

public final class ServerDataStore {
    private static ServerData data = new ServerData();
    private static Path file;

    private ServerDataStore() {}

    public static void open(MinecraftServer server) {
        file = server.getWorldPath(LevelResource.ROOT).resolve(ServerUtilityCommands.MOD_ID).resolve("server.json");
        data = JsonFiles.read(file, ServerData.class, ServerData::new);
        int dropped = data.repair();
        if (dropped > 0) {
            ServerUtilityCommands.LOG.warn("Left out {} damaged entries in {} (a group member, mute, warp or protected area"
                    + " that wasn't readable). The rest loaded normally", dropped, file);
        }
    }

    public static void close() {
        data = new ServerData();
        file = null;
    }

    public static ServerData get() {
        return data;
    }

    public static void save() {
        JsonFiles.write(file, data);
    }
}
