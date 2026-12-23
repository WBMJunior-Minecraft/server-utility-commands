package net.wbmjunior.serverutilitycommands.prune;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.wbmjunior.serverutilitycommands.ServerUtilityCommands;
import net.wbmjunior.serverutilitycommands.config.Config;
import net.wbmjunior.serverutilitycommands.mixin.MinecraftServerAccessor;
import net.wbmjunior.serverutilitycommands.util.Messages;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * World Prune: finds chunks players barely visited and removes them, so they generate fresh next time.
 * A scan is always a dry run. Removing needs /prune confirm, makes a backup first and can be undone.
 * Only one scan, removal or undo runs at a time; each moves forward a little every server tick.
 */
public final class WorldPrune {
    /** A scan, removal or undo in progress. */
    public interface Task {
        /** Moves the work forward. Returns true once it has finished, successfully or not. */
        boolean tick(MinecraftServer server);

        /** What it's doing, for /prune status. */
        String describe();

        /** The server is stopping; drop the work without touching the world any further. */
        void cancel();
    }

    /**
     * Told when a plan appears and when it goes away (confirmed, cancelled, replaced or run out), so a web
     * map can show it. Called on the server thread.
     */
    public interface PlanListener {
        void planShown(ServerLevel level, String owner, String ownerName, long[] chunks);

        void planGone(String owner);
    }

    private static final Map<String, PrunePlan> PLANS = new HashMap<>();
    private static final List<PlanListener> LISTENERS = new ArrayList<>();
    /** Plans the listeners were told about and not yet told are gone. */
    private static final Set<String> ANNOUNCED = new HashSet<>();
    private static int expiryCheck;
    private static Task task;
    private static ExecutorService executor;

    private WorldPrune() {}

    public static void addListener(PlanListener listener) {
        LISTENERS.add(listener);
    }

    public static void tick(MinecraftServer server) {
        PruneOutline.tick(server);
        if (++expiryCheck >= 20) {
            expiryCheck = 0;
            ANNOUNCED.removeIf(owner -> {
                PrunePlan plan = PLANS.get(owner);
                if (plan != null && !expired(plan)) return false;
                tellGone(owner);
                return true;
            });
        }
        if (task == null) return;
        try {
            if (task.tick(server)) task = null;
        } catch (RuntimeException e) {
            ServerUtilityCommands.LOG.error("World Prune stopped with an error", e);
            task = null;
        }
    }

    public static void stop() {
        if (task != null) task.cancel();
        task = null;
        PLANS.clear();
        ANNOUNCED.forEach(WorldPrune::tellGone);
        ANNOUNCED.clear();
        PruneOutline.clear();
        if (executor != null) executor.shutdownNow();
        executor = null;
    }

    static synchronized ExecutorService executor() {
        if (executor == null) {
            executor = Executors.newSingleThreadExecutor(runnable -> {
                Thread thread = new Thread(runnable, "SUC World Prune");
                thread.setDaemon(true);
                return thread;
            });
        }
        return executor;
    }

    public static Task running() {
        return task;
    }

    /** What a waiting plan holds, for the /admin page. */
    public record PlanSummary(String dimension, int chunks, int existing, long bytes, int minutesLeft) {}

    /** The player's own plan, or null if they have none or it has run out. */
    public static PlanSummary planSummary(ServerPlayer player) {
        PrunePlan plan = PLANS.get(player.getUUID().toString());
        if (plan == null) return null;
        long left = plan.createdAt() + Config.get().worldPrune.planMinutes * 60_000L - System.currentTimeMillis();
        if (left <= 0) return null;
        return new PlanSummary(plan.dimension(), plan.chunks().length, plan.existing(), plan.bytes(),
                (int) Math.max(1, (left + 59_999) / 60_000));
    }

    /** For the self-test: draws the outline of a 3 by 3 block of chunks around the player once. */
    public static int selfTestOutline(ServerPlayer player) {
        int cx = player.blockPosition().getX() >> 4;
        int cz = player.blockPosition().getZ() >> 4;
        LongSet chunks = new LongOpenHashSet();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) chunks.add(ChunkKeys.pack(cx + dx, cz + dz));
        }
        return PruneOutline.draw((ServerLevel) player.level(), player, chunks);
    }

    /** Whether the player is seeing a plan's outline right now. */
    public static boolean outlineShowing(ServerPlayer player) {
        return PruneOutline.showing(player.getUUID());
    }

    static void start(Task next) {
        task = next;
    }

    /** Whose plan a command works on: a player's own, or the console's. */
    static String owner(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        return player == null ? "server" : player.getUUID().toString();
    }

    static PrunePlan plan(String owner) {
        return PLANS.get(owner);
    }

    static void putPlan(PrunePlan plan) {
        if (ANNOUNCED.remove(plan.owner())) tellGone(plan.owner());
        PLANS.put(plan.owner(), plan);
    }

    /** Tells the listeners about a plan that was just made. */
    static void announce(MinecraftServer server, PrunePlan plan, String ownerName) {
        if (LISTENERS.isEmpty()) return;
        ServerLevel level = null;
        for (ServerLevel each : server.getAllLevels()) {
            if (dimensionId(each).equals(plan.dimension())) level = each;
        }
        if (level == null) return;
        ANNOUNCED.add(plan.owner());
        for (PlanListener listener : LISTENERS) {
            try {
                listener.planShown(level, plan.owner(), ownerName, plan.chunks());
            } catch (RuntimeException | LinkageError e) {
                ServerUtilityCommands.LOG.warn("Couldn't show the World Prune plan on a map", e);
            }
        }
    }

    static PrunePlan takePlan(String owner) {
        if (ANNOUNCED.remove(owner)) tellGone(owner);
        return PLANS.remove(owner);
    }

    static boolean expired(PrunePlan plan) {
        return System.currentTimeMillis() - plan.createdAt() > Config.get().worldPrune.planMinutes * 60_000L;
    }

    private static void tellGone(String owner) {
        for (PlanListener listener : LISTENERS) {
            try {
                listener.planGone(owner);
            } catch (RuntimeException | LinkageError e) {
                ServerUtilityCommands.LOG.warn("Couldn't take the World Prune plan off a map", e);
            }
        }
    }

    static Path dimensionFolder(ServerLevel level) {
        return ((MinecraftServerAccessor) level.getServer()).serverutilitycommands$getStorageSource()
                .getDimensionPath(level.dimension());
    }

    static String dimensionId(ServerLevel level) {
        return level.dimension().identifier().toString();
    }

    static ServerLevel level(MinecraftServer server, String dimension) {
        for (ServerLevel level : server.getAllLevels()) {
            if (dimensionId(level).equals(dimension)) return level;
        }
        return null;
    }

    static long maxInhabitedTicks(Integer maxSeconds) {
        int seconds = maxSeconds != null ? maxSeconds : Config.get().worldPrune.maxVisitSeconds;
        return seconds * 20L;
    }

    /** Chunks in use right now, as a set the scan can read from another thread. */
    static LongSet inUseSnapshot(PruneStorage storage) {
        LongSet inUse = new LongOpenHashSet();
        storage.forEachInUse(inUse::add);
        return inUse;
    }

    /** How many of a plan's chunks are loaded right now, so would be skipped if it were confirmed now. */
    static int loadedNow(MinecraftServer server, PrunePlan plan) {
        ServerLevel level = level(server, plan.dimension());
        if (level == null) return 0;
        PruneStorage storage = PruneStorage.of(level);
        int loaded = 0;
        for (long key : plan.chunks()) {
            if (storage.inUse(key)) loaded++;
        }
        return loaded;
    }

    public static String count(long n) {
        return String.format(Locale.ROOT, "%,d", n);
    }

    public static String size(long bytes) {
        if (bytes >= 1L << 30) return String.format(Locale.ROOT, "%.1f GB", bytes / (double) (1L << 30));
        if (bytes >= 1L << 20) return String.format(Locale.ROOT, "%.1f MB", bytes / (double) (1L << 20));
        return String.format(Locale.ROOT, "%d KB", Math.max(1, bytes >> 10));
    }

    /** The dry run's result, with Confirm and Cancel buttons when there's something to remove. */
    static void showPlan(CommandSourceStack source, PrunePlan plan) {
        int minutes = Config.get().worldPrune.planMinutes;
        if (plan.chunks().length == 0) {
            source.sendSystemMessage(Messages.success("Nothing to prune in %s: all %s saved chunks %s staying.",
                    plan.dimension(), count(plan.existing()), plan.existing() == 1 ? "is" : "are"));
        } else {
            source.sendSystemMessage(Messages.success("Prune plan for %s: %s of %s saved chunks can go (about %s on disk).",
                    plan.dimension(), count(plan.chunks().length), count(plan.existing()), size(plan.bytes())));
        }
        StringBuilder kept = new StringBuilder();
        appendReason(kept, plan.keptVisited(), "visited longer than the limit");
        appendReason(kept, plan.keptItems(), "with signs or players' items");
        appendReason(kept, plan.keptProtected(), "near spawn, warps, homes or protected places");
        appendReason(kept, plan.keptBuffer(), "next to kept chunks");
        appendReason(kept, plan.keptLoaded(), "in use right now");
        appendReason(kept, plan.keptOld(), "saved by an older game version or unreadable");
        if (!kept.isEmpty()) source.sendSystemMessage(Messages.info("Staying: %s.", kept));
        if (plan.unfinished() > 0) {
            source.sendSystemMessage(Messages.info("%s of the chunks that can go never finished generating.", count(plan.unfinished())));
        }
        if (plan.chunks().length == 0) return;
        int loaded = loadedNow(source.getServer(), plan);
        if (loaded > 0) {
            source.sendSystemMessage(Messages.info("%s of them %s still loaded, because a player is near or left in the last minute, and %s skipped if %s still loaded when you confirm. "
                    + "If you're the one near, move away first, for example with /spawn, and wait a minute.", count(loaded), loaded == 1 ? "is" : "are", loaded == 1 ? "it's" : "they're", loaded == 1 ? "it's" : "they're"));
        }
        MutableComponent buttons = Component.empty()
                .append(Messages.button("Confirm", "/prune confirm", ChatFormatting.GREEN))
                .append(Component.literal(" "))
                .append(Messages.button("Cancel", "/prune cancel", ChatFormatting.RED))
                .append(Messages.info(" Nothing changes until you confirm, within %d minutes. A backup comes first, and /prune undo puts the chunks back.", minutes));
        source.sendSystemMessage(buttons);
    }

    private static void appendReason(StringBuilder text, int amount, String reason) {
        if (amount <= 0) return;
        if (!text.isEmpty()) text.append(", ");
        text.append(count(amount)).append(' ').append(reason);
    }
}
