package net.wbmjunior.serverutilitycommands.server;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.wbmjunior.serverutilitycommands.ServerUtilityCommands;
import net.wbmjunior.serverutilitycommands.config.Config;
import net.wbmjunior.serverutilitycommands.config.TimeOfDay;
import net.wbmjunior.serverutilitycommands.moderation.Announcements;
import net.wbmjunior.serverutilitycommands.prune.WorldPrune;
import net.wbmjunior.serverutilitycommands.util.Durations;
import net.wbmjunior.serverutilitycommands.util.Messages;

import java.io.IOException;
import java.nio.file.Files;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.LongSupplier;

/**
 * Restarts at set times, after so many hours up, or when an admin asks, with warnings in chat and a
 * countdown on screen. A restart saves the world and stops the server; the start script from the README,
 * or a host that starts the server again whenever it stops, brings it back up.
 *
 * <p>A mod can't start a new server by itself once it has stopped, so restarts are only offered when
 * something else will: the start script sets {@link #SCRIPT_VARIABLE}, or the admin sets
 * {@code restarts.hostStartsServerAgain} in the config. Without either, /restart isn't there and
 * scheduled restarts don't run, so nothing that says "restart" can leave the server off.
 */
public final class Restarts {
    /** The start script in the README sets this, so the server knows it will be started again. */
    public static final String SCRIPT_VARIABLE = "SUC_RESTART_SCRIPT";
    /** Left in the server folder by a restart, so the start script can tell it from a /stop. */
    public static final String MARKER = ".suc-restarting";

    /** Whether something will start the server again once it stops. Only the self-test changes it. */
    public static BooleanSupplier startsAgain = Restarts::detectStartsAgain;

    /** The clock. Only the self-test changes it. */
    public static LongSupplier clock = System::currentTimeMillis;
    /** What happens at zero. Only the self-test changes it, so the test server keeps running. */
    public static Consumer<MinecraftServer> stopper = Restarts::stopServer;

    /** How long a restart waits for World Prune to finish before going ahead anyway. */
    static final long PRUNE_WAIT_MILLIS = 10 * 60_000L;

    private static long manualAt = -1;
    private static String manualBy;
    /** A scheduled restart that was called off, so the next one is used instead. */
    /** Scheduled restart times an admin called off. Kept until the server restarts. */
    private static final java.util.Set<Long> SKIPPED = new java.util.HashSet<>();
    /** The restart the warnings below were for. */
    private static long warnedFor = -1;
    private static final Set<Integer> WARNED = new HashSet<>();
    private static long lastSecondShown = -1;
    private static long pruneWaitStarted = -1;
    private static int ticks;

    private Restarts() {
    }

    /** Why the next restart happens. */
    public enum Reason { ASKED, DAILY, UPTIME }

    public record Next(long at, Reason reason, String by) {
        public long millisLeft() {
            return at - clock.getAsLong();
        }

        public String describe() {
            String when = "in " + Durations.format(Math.max(0, millisLeft()));
            return switch (reason) {
                case ASKED -> "Restart " + when + (by == null ? "" : ", started by " + by);
                case DAILY -> "Daily restart " + when;
                case UPTIME -> "Restart " + when + ", after " + Config.get().restarts.everyHours + " hours up";
            };
        }
    }

    /** Whether restarts are offered: something will start the server again after it stops. */
    public static boolean available() {
        return startsAgain.getAsBoolean();
    }

    /** How the server will come back, for the log and the admin page, or null if nothing will start it again. */
    public static String howItComesBack() {
        if (!available()) return null;
        String variable = System.getenv(SCRIPT_VARIABLE);
        if (variable != null && !variable.isBlank()) return "the start script";
        if (Config.get().restarts.hostStartsServerAgain) return "the host (restarts.hostStartsServerAgain)";
        return "the self-test";
    }

    private static boolean detectStartsAgain() {
        String variable = System.getenv(SCRIPT_VARIABLE);
        return variable != null && !variable.isBlank() || Config.get().restarts.hostStartsServerAgain;
    }

    /** Clears an old restart marker and says in the log whether restarts are on. */
    public static void onServerStarted(MinecraftServer server) {
        try {
            Files.deleteIfExists(server.getServerDirectory().resolve(MARKER));
        } catch (IOException e) {
            ServerUtilityCommands.LOG.warn("Couldn't remove {}", MARKER, e);
        }
        Config.Restarts settings = Config.get().restarts;
        boolean scheduled = !settings.dailyAt.isEmpty() || settings.everyHours > 0;
        if (available()) {
            ServerUtilityCommands.LOG.info("Restarts are on: {} starts the server again", howItComesBack());
        } else if (scheduled) {
            ServerUtilityCommands.LOG.warn("Scheduled restarts are set in the config but won't run: nothing would start the server "
                    + "again. Use the start script from the README, or set restarts.hostStartsServerAgain if your host restarts it.");
        } else {
            ServerUtilityCommands.LOG.info("Restarts are off, so /restart isn't offered: {} isn't set and restarts.hostStartsServerAgain "
                    + "is false. Use the start script from the README to turn them on.", SCRIPT_VARIABLE);
        }
    }

    /** The next restart, or null if none is coming. */
    public static Next next() {
        if (!available()) return null;
        long now = clock.getAsLong();
        Next scheduled = scheduled(now, Config.get().restarts, ServerUtilityCommands.startedAt(), SKIPPED);
        if (manualAt > 0 && (scheduled == null || manualAt <= scheduled.at())) return new Next(manualAt, Reason.ASKED, manualBy);
        return scheduled;
    }

    /** The next restart from the config alone, leaving out a time that was called off. */
    public static Next scheduled(long now, Config.Restarts settings, long startedAt, long skippedAt) {
        return scheduled(now, settings, startedAt, skippedAt < 0 ? java.util.Set.of() : java.util.Set.of(skippedAt));
    }

    /** The next restart from the config alone, leaving out times that were called off. */
    public static Next scheduled(long now, Config.Restarts settings, long startedAt, java.util.Set<Long> skipped) {
        Next best = null;
        if (!settings.dailyAt.isEmpty()) {
            ZoneId zone = TimeOfDay.zoneOrDefault(settings.timeZone);
            ZonedDateTime today = Instant.ofEpochMilli(now).atZone(zone);
            for (String text : settings.dailyAt) {
                LocalTime time = TimeOfDay.parse(text);
                if (time == null) continue;
                for (int day = 0; day <= 2; day++) {
                    long at = today.toLocalDate().plusDays(day).atTime(time).atZone(zone).toInstant().toEpochMilli();
                    if (at <= now || skipped.contains(at)) continue;
                    if (best == null || at < best.at()) best = new Next(at, Reason.DAILY, null);
                    break;
                }
            }
        }
        if (settings.everyHours > 0) {
            long period = settings.everyHours * 3_600_000L;
            long at = startedAt + period;
            // A called-off uptime restart comes again one period later. Once a time that wasn't called off
            // has passed, it fires on the next check.
            while (skipped.contains(at)) at += period;
            if (best == null || at < best.at()) best = new Next(at, Reason.UPTIME, null);
        }
        return best;
    }

    /** Starts a restart in so many milliseconds, replacing any earlier one an admin asked for. */
    public static void restartIn(MinecraftServer server, long millis, String by) {
        if (!available()) return;
        manualAt = clock.getAsLong() + millis;
        manualBy = by;
        pruneWaitStarted = -1;
        announceNew(server);
    }

    /**
     * Calls off the next restart. One an admin asked for is dropped; a scheduled one is skipped this time.
     * Returns what was called off, or null if nothing was coming.
     */
    public static Next cancel(MinecraftServer server) {
        Next next = next();
        if (next == null) return null;
        if (next.reason() == Reason.ASKED) {
            manualAt = -1;
            manualBy = null;
        } else {
            SKIPPED.add(next.at());
        }
        boolean playersKnew = warnedFor == next.at() && !WARNED.isEmpty() || lastSecondShown >= 0;
        warnedFor = -1;
        WARNED.clear();
        lastSecondShown = -1;
        pruneWaitStarted = -1;
        if (playersKnew) broadcast(server, Messages.success("The restart was called off."));
        return next;
    }

    /** A new restart was asked for: tell everyone when, and skip the warnings that are already past. */
    private static void announceNew(MinecraftServer server) {
        Next next = next();
        if (next == null) return;
        warnedFor = next.at();
        WARNED.clear();
        lastSecondShown = -1;
        long left = next.millisLeft();
        for (int minutes : Config.get().restarts.warnMinutes) {
            if (left <= minutes * 60_000L) WARNED.add(minutes);
        }
        broadcast(server, warning(left));
    }

    private static MutableComponent warning(long left) {
        return Component.literal("The server restarts in " + Durations.format(left) + ".").withStyle(ChatFormatting.YELLOW);
    }

    public static void tick(MinecraftServer server) {
        if (++ticks % 5 == 0) update(server);
    }

    /** Sends any warnings that are due and restarts at zero. Called four times a second, and by the self-test. */
    public static void update(MinecraftServer server) {
        Next next = next();
        if (next == null) return;
        long left = next.millisLeft();
        if (next.at() != warnedFor) {
            // A scheduled restart came into view, or the config changed: start its warnings fresh.
            warnedFor = next.at();
            WARNED.clear();
            lastSecondShown = -1;
            for (int minutes : Config.get().restarts.warnMinutes) {
                // Warnings that would already be late are skipped, except the nearest one.
                if (left <= (minutes - 1) * 60_000L) WARNED.add(minutes);
            }
        }

        List<Integer> due = new ArrayList<>();
        for (int minutes : Config.get().restarts.warnMinutes) {
            if (!WARNED.contains(minutes) && left <= minutes * 60_000L) due.add(minutes);
        }
        if (!due.isEmpty()) {
            WARNED.addAll(due);
            if (left > 10_000L) {
                broadcast(server, warning(left));
                if (left <= 60_000L) {
                    for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                        Announcements.title(player, Component.empty(), warning(left), 5, 60, 10);
                        Announcements.ping(player, 0.8f);
                    }
                }
            }
        }

        if (left > 0 && left <= 10_000L) {
            long second = (left + 999) / 1000;
            if (second != lastSecondShown) {
                lastSecondShown = second;
                for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                    Announcements.title(player, Component.literal(String.valueOf(second)).withStyle(ChatFormatting.RED, ChatFormatting.BOLD),
                            Component.literal("Server restarting").withStyle(ChatFormatting.GRAY), 0, 25, 0);
                    Announcements.ping(player, 1.0f);
                }
            }
            return;
        }
        if (left > 0) return;

        if (WorldPrune.running() != null) {
            long now = clock.getAsLong();
            if (pruneWaitStarted < 0) {
                pruneWaitStarted = now;
                broadcast(server, Messages.info("The restart is waiting for World Prune to finish."));
            }
            if (now - pruneWaitStarted < PRUNE_WAIT_MILLIS) return;
        }
        restartNow(server, next);
    }

    private static void restartNow(MinecraftServer server, Next next) {
        ServerUtilityCommands.LOG.info("Restarting: {}", next.reason() == Reason.ASKED && next.by() != null
                ? "asked for by " + next.by() : next.reason() == Reason.DAILY ? "daily restart" : "uptime limit");
        manualAt = -1;
        manualBy = null;
        SKIPPED.clear();
        warnedFor = -1;
        WARNED.clear();
        lastSecondShown = -1;
        pruneWaitStarted = -1;
        stopper.accept(server);
    }

    private static void stopServer(MinecraftServer server) {
        leaveMarker(server);
        Component message = Component.literal(Config.get().restarts.kickMessage);
        for (ServerPlayer player : new ArrayList<>(server.getPlayerList().getPlayers())) {
            player.connection.disconnect(message);
        }
        server.halt(false);
    }

    /** Tells the start script that this stop is a restart, so it starts the server again. */
    public static void leaveMarker(MinecraftServer server) {
        try {
            Files.writeString(server.getServerDirectory().resolve(MARKER), "restart\n");
        } catch (IOException e) {
            ServerUtilityCommands.LOG.warn("Couldn't leave {} for the start script", MARKER, e);
        }
    }

    private static void broadcast(MinecraftServer server, Component message) {
        server.getPlayerList().broadcastSystemMessage(message, false);
    }

    public static void clear() {
        manualAt = -1;
        manualBy = null;
        SKIPPED.clear();
        warnedFor = -1;
        WARNED.clear();
        lastSecondShown = -1;
        pruneWaitStarted = -1;
        ticks = 0;
    }
}
