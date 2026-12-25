package net.wbmjunior.serverutilitycommands.teleport;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.border.WorldBorder;
import net.wbmjunior.serverutilitycommands.command.PlayerCommands;
import net.wbmjunior.serverutilitycommands.config.Config;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Finds safe spots for /rtp. Most places it looks at were never visited, and making a chunk takes a while,
 * so it asks for one and looks again each tick. Waiting for it on the spot stopped the whole server for seconds.
 */
public final class RandomTeleports {
    private static final int TRIES = 12;
    /** A server too busy to make the chunks in a minute gives up. */
    private static final int GIVE_UP_TICKS = 20 * 60;
    private static final Map<UUID, Search> SEARCHES = new HashMap<>();

    private RandomTeleports() {}

    /** Starts looking. The answer is a dry, solid spot inside the world border, or null after a few tries. */
    public static void look(ServerPlayer player, ServerLevel level, Consumer<BlockPos> answer) {
        Search search = new Search(level, answer);
        SEARCHES.put(player.getUUID(), search);
        step(player.getUUID(), search);
    }

    public static boolean isLooking(ServerPlayer player) {
        return SEARCHES.containsKey(player.getUUID());
    }

    /** The chunk a player's search waits for, or null. */
    public static ChunkPos waitingFor(ServerPlayer player) {
        Search search = SEARCHES.get(player.getUUID());
        return search == null || search.column == null ? null : search.chunk();
    }

    public static void tick(MinecraftServer server) {
        if (SEARCHES.isEmpty()) return;
        List<UUID> players = new ArrayList<>(SEARCHES.keySet());
        for (UUID id : players) {
            if (server.getPlayerList().getPlayer(id) == null) SEARCHES.remove(id);
            else step(id, SEARCHES.get(id));
        }
    }

    public static void clear() {
        SEARCHES.clear();
    }

    private static void step(UUID player, Search search) {
        ServerLevel level = search.level;
        BlockPos spot = null;
        while (spot == null) {
            if (search.column == null && !search.next()) break;
            ChunkPos pos = search.chunk();
            if (level.getChunkSource().getChunkNow(search.column.getX() >> 4, search.column.getZ() >> 4) == null) {
                if (++search.ticks > GIVE_UP_TICKS) break;
                // This ticket lasts a tick, so it's asked for again each time and nothing is left behind.
                level.getChunkSource().addRegionTicket(TicketType.UNKNOWN, pos, 0, pos);
                return;
            }
            spot = PlayerCommands.safeSpot(level, search.column.getX(), search.column.getZ());
            search.column = null;
        }
        SEARCHES.remove(player);
        search.answer.accept(spot);
    }

    private static final class Search {
        final ServerLevel level;
        final Consumer<BlockPos> answer;
        /** The column being looked at, or null when it's time for the next. */
        BlockPos column;
        int tries;
        int ticks;

        Search(ServerLevel level, Consumer<BlockPos> answer) {
            this.level = level;
            this.answer = answer;
        }

        ChunkPos chunk() {
            return new ChunkPos(column.getX() >> 4, column.getZ() >> 4);
        }

        boolean next() {
            WorldBorder border = level.getWorldBorder();
            RandomSource random = level.getRandom();
            int radius = (int) Math.max(16, Math.min(Config.get().randomTeleport.maxRadius, border.getSize() / 2 - 16));
            while (tries++ < TRIES) {
                int x = (int) Math.floor(border.getCenterX()) + random.nextInt(radius * 2 + 1) - radius;
                int z = (int) Math.floor(border.getCenterZ()) + random.nextInt(radius * 2 + 1) - radius;
                column = new BlockPos(x, 0, z);
                if (border.isWithinBounds(column)) return true;
            }
            column = null;
            return false;
        }
    }
}
