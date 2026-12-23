package net.wbmjunior.serverutilitycommands.prune;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.wbmjunior.serverutilitycommands.util.Messages;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Draws a dry run in the world: red lines on the ground around the chunks a plan would remove, shown
 * only to the admin who made it. It works on any client, with no map mod, and changes nothing.
 */
final class PruneOutline {
    static final int SECONDS = 120;
    /** How far from the admin, in chunks, the lines are drawn. */
    static final int NEAR_CHUNKS = 12;
    private static final int MAX_PARTICLES = 4000;
    private static final DustParticleOptions RED = new DustParticleOptions(Vec3.fromRGB24(0xFF3030).toVector3f(), 1.5f);

    private record Showing(PrunePlan plan, LongSet chunks, long until) {}

    private static final Map<UUID, Showing> SHOWING = new HashMap<>();
    private static int ticks;

    private PruneOutline() {}

    /** Shows a new plan's outline to the player who made it. */
    static void start(CommandSourceStack source, PrunePlan plan) {
        ServerPlayer player = source.getPlayer();
        if (player == null || plan.chunks().length == 0) return;
        show(player, plan);
        if (near(player, plan) > 0) {
            source.sendSystemMessage(Messages.info("Red lines on the ground mark the chunks that would go, for %d minutes. "
                    + "/prune outline turns them off.", SECONDS / 60));
        }
    }

    static void show(ServerPlayer player, PrunePlan plan) {
        SHOWING.put(player.getUUID(), new Showing(plan, new LongOpenHashSet(plan.chunks()),
                System.currentTimeMillis() + SECONDS * 1000L));
    }

    static boolean hide(UUID player) {
        return SHOWING.remove(player) != null;
    }

    static boolean showing(UUID player) {
        return SHOWING.containsKey(player);
    }

    static void clear() {
        SHOWING.clear();
    }

    /** How many of the plan's chunks are close enough to the player to be drawn. */
    static int near(ServerPlayer player, PrunePlan plan) {
        if (!WorldPrune.dimensionId((ServerLevel) player.level()).equals(plan.dimension())) return 0;
        int px = player.blockPosition().getX() >> 4;
        int pz = player.blockPosition().getZ() >> 4;
        int count = 0;
        for (long key : plan.chunks()) {
            if (Math.abs(ChunkKeys.x(key) - px) <= NEAR_CHUNKS && Math.abs(ChunkKeys.z(key) - pz) <= NEAR_CHUNKS) count++;
        }
        return count;
    }

    static void tick(MinecraftServer server) {
        if (SHOWING.isEmpty() || ++ticks % 10 != 0) return;
        long now = System.currentTimeMillis();
        Iterator<Map.Entry<UUID, Showing>> iterator = SHOWING.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<UUID, Showing> entry = iterator.next();
            Showing showing = entry.getValue();
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            // Stop once the plan is confirmed, cancelled or replaced, or its admin has left.
            if (player == null || now > showing.until() || WorldPrune.plan(showing.plan().owner()) != showing.plan()) {
                iterator.remove();
                continue;
            }
            ServerLevel level = (ServerLevel) player.level();
            if (WorldPrune.dimensionId(level).equals(showing.plan().dimension())) draw(level, player, showing.chunks());
        }
    }

    /** Draws the outer edges of the planned chunks near the player, following the ground where it's loaded. */
    static int draw(ServerLevel level, ServerPlayer player, LongSet chunks) {
        int px = player.blockPosition().getX() >> 4;
        int pz = player.blockPosition().getZ() >> 4;
        int[] budget = {MAX_PARTICLES};
        // Nearest rings first, so the closest lines are drawn when there are too many to draw them all.
        for (int ring = 0; ring <= NEAR_CHUNKS && budget[0] > 0; ring++) {
            for (int dx = -ring; dx <= ring; dx++) {
                for (int dz = -ring; dz <= ring; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) continue;
                    int cx = px + dx;
                    int cz = pz + dz;
                    if (!chunks.contains(ChunkKeys.pack(cx, cz))) continue;
                    int x0 = cx << 4;
                    int z0 = cz << 4;
                    if (!chunks.contains(ChunkKeys.pack(cx, cz - 1))) edge(level, player, x0, z0, 1, 0, 0, budget);
                    if (!chunks.contains(ChunkKeys.pack(cx, cz + 1))) edge(level, player, x0, z0 + 16, 1, 0, -1, budget);
                    if (!chunks.contains(ChunkKeys.pack(cx - 1, cz))) edge(level, player, x0, z0, 0, 1, 0, budget);
                    if (!chunks.contains(ChunkKeys.pack(cx + 1, cz))) edge(level, player, x0 + 16, z0, 0, 1, -1, budget);
                }
            }
        }
        return MAX_PARTICLES - budget[0];
    }

    /**
     * One 16-block edge starting at (x, z) and running along (stepX, stepZ). inside is -1 when the planned
     * chunk lies on the low side of the line, so the ground height is read from its own column.
     */
    private static void edge(ServerLevel level, ServerPlayer player, int x, int z, int stepX, int stepZ, int inside, int[] budget) {
        for (int i = 0; i <= 16 && budget[0] > 0; i++) {
            double bx = x + stepX * i;
            double bz = z + stepZ * i;
            int columnX = (int) bx + (stepX == 0 ? inside : 0) - (stepX == 1 && i == 16 ? 1 : 0);
            int columnZ = (int) bz + (stepZ == 0 ? inside : 0) - (stepZ == 1 && i == 16 ? 1 : 0);
            double y = level.hasChunk(columnX >> 4, columnZ >> 4)
                    ? level.getHeight(Heightmap.Types.MOTION_BLOCKING, columnX, columnZ) + 0.3
                    : player.getY() + 0.3;
            level.sendParticles(player, RED, true, bx, y, bz, 1, 0, 0, 0, 0);
            budget[0]--;
        }
    }
}
