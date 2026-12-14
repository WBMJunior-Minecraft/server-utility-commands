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
import java.util.HashMap;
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
    interface Task {
        /** Moves the work forward. Returns true once it has finished, successfully or not. */
        boolean tick(MinecraftServer server);

        /** What it's doing, for /prune status. */
        String describe();

        /** The server is stopping; drop the work without touching the world any further. */
        void cancel();
    }

    private static final Map<String, PrunePlan> PLANS = new HashMap<>();
    private static Task task;
    private static ExecutorService executor;

    private WorldPrune() {}

    public static void tick(MinecraftServer server) {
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
        PLANS.put(plan.owner(), plan);
    }

    static PrunePlan takePlan(String owner) {
        return PLANS.remove(owner);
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

    static String count(long n) {
        return String.format(Locale.ROOT, "%,d", n);
    }

    static String size(long bytes) {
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
