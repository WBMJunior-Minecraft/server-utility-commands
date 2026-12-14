package net.wbmjunior.serverutilitycommands.prune;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.wbmjunior.serverutilitycommands.data.PlayerData;
import net.wbmjunior.serverutilitycommands.data.PlayerDataStore;
import net.wbmjunior.serverutilitycommands.data.PruneArea;
import net.wbmjunior.serverutilitycommands.data.ServerData;
import net.wbmjunior.serverutilitycommands.data.ServerDataStore;
import net.wbmjunior.serverutilitycommands.data.StoredLocation;

import java.util.UUID;

/**
 * The chunks World Prune always keeps in one world: around world spawn, /spawn, warps, every player's
 * homes and last known place, players online now, and the places added with /prune protect.
 * Built on the server thread, then only read.
 * <p>
 * An area plan leaves out the admin who made it: they're often standing in the very place they want gone.
 */
final class Protection {
    private Protection() {}

    static LongSet build(ServerLevel level, int radius, UUID planner) {
        MinecraftServer server = level.getServer();
        String dimension = level.dimension().identifier().toString();
        LongSet keep = new LongOpenHashSet();

        // The server's own command source stands at world spawn.
        CommandSourceStack spawn = server.createCommandSourceStack();
        if (spawn.getLevel() == level) addBlock(keep, spawn.getPosition().x, spawn.getPosition().z, radius);

        ServerData data = ServerDataStore.get();
        add(keep, dimension, data.spawn(), radius);
        for (StoredLocation warp : data.warps().values()) add(keep, dimension, warp, radius);
        for (PruneArea area : data.pruneAreas().values()) {
            if (area.dimension().equals(dimension)) addBlock(keep, area.x(), area.z(), area.radius());
        }
        for (UUID id : PlayerDataStore.knownPlayers()) {
            PlayerData player = PlayerDataStore.get(id);
            for (StoredLocation home : player.homes().values()) add(keep, dimension, home, radius);
            add(keep, dimension, player.lastLocation(), radius);
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (player.level() == level && !player.getUUID().equals(planner)) addBlock(keep, player.getX(), player.getZ(), radius);
        }
        return keep;
    }

    private static void add(LongSet keep, String dimension, StoredLocation location, int radius) {
        if (location != null && dimension.equals(location.dimension())) addBlock(keep, location.x(), location.z(), radius);
    }

    private static void addBlock(LongSet keep, double x, double z, int radius) {
        int cx = (int) Math.floor(x) >> 4;
        int cz = (int) Math.floor(z) >> 4;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                keep.add(ChunkKeys.pack(cx + dx, cz + dz));
            }
        }
    }
}
