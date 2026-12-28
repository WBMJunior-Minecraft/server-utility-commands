package net.wbmjunior.serverutilitycommands.server;

import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.wbmjunior.serverutilitycommands.compat.NameAndId;
import net.wbmjunior.serverutilitycommands.ServerUtilityCommands;
import net.wbmjunior.serverutilitycommands.config.Config;
import net.wbmjunior.serverutilitycommands.data.MaintenanceState;
import net.wbmjunior.serverutilitycommands.data.ServerDataStore;
import net.wbmjunior.serverutilitycommands.util.Perms;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Maintenance mode: while it's on, only staff (the maintenance.join node, operators by default) and players
 * on its allow list can join, everyone else is told why, and the server list shows a short message.
 */
public final class Maintenance {
    /** Players let through the login check because a permissions mod decides at join, who turned out not to be allowed. */
    private static final Set<UUID> TURNED_AWAY = ConcurrentHashMap.newKeySet();

    private Maintenance() {
    }

    public static MaintenanceState state() {
        return ServerDataStore.get().maintenance();
    }

    public static boolean isOn() {
        return state().on;
    }

    public static String reason() {
        String reason = state().reason;
        return reason == null || reason.isBlank() ? Config.get().maintenance.defaultReason : reason;
    }

    /** Turns maintenance on and sends home everyone online who may not stay. Returns how many were sent home. */
    public static int turnOn(MinecraftServer server, String reason, String by) {
        MaintenanceState state = state();
        state.on = true;
        state.reason = reason == null || reason.isBlank() ? null : reason.strip();
        state.since = System.currentTimeMillis();
        state.by = by;
        ServerDataStore.save();
        showOnServerList(server);
        int kicked = 0;
        Component message = kickMessage();
        for (ServerPlayer player : new ArrayList<>(server.getPlayerList().getPlayers())) {
            if (!mayJoin(player)) {
                player.connection.disconnect(message);
                kicked++;
            }
        }
        ServerUtilityCommands.LOG.info("Maintenance mode on{}", by == null ? "" : ", turned on by " + by);
        return kicked;
    }

    public static void turnOff(MinecraftServer server) {
        MaintenanceState state = state();
        state.on = false;
        state.reason = null;
        state.since = 0;
        state.by = null;
        ServerDataStore.save();
        restoreServerList(server);
        ServerUtilityCommands.LOG.info("Maintenance mode off");
    }

    /** Adds a name to the allow list. Returns false if it was already there. */
    public static boolean allow(String name) {
        boolean added = state().allowed().add(name.toLowerCase(Locale.ROOT));
        if (added) ServerDataStore.save();
        return added;
    }

    /** Takes a name off the allow list. Returns false if it wasn't there. */
    public static boolean disallow(String name) {
        boolean removed = state().allowed().remove(name.toLowerCase(Locale.ROOT));
        if (removed) ServerDataStore.save();
        return removed;
    }

    public static List<String> allowed() {
        return Collections.unmodifiableList(new ArrayList<>(state().allowed()));
    }

    public static boolean isAllowed(String name) {
        return name != null && state().allowed().contains(name.toLowerCase(Locale.ROOT));
    }

    public static boolean mayJoin(ServerPlayer player) {
        return isAllowed(player.getName().getString()) || Perms.has(player, Perms.MAINTENANCE_JOIN);
    }

    public static Component kickMessage() {
        return Component.literal(reason());
    }

    /**
     * The login check, before the player is in the world. Without a permissions mod the op level decides
     * here; with one, the player is let through and checked when they join, because a permissions mod
     * answers for a player, not a name.
     */
    public static Component checkLogin(MinecraftServer server, NameAndId profile) {
        if (!isOn() || isAllowed(profile.name())) return null;
        Perms.Bridge bridge = Perms.bridge();
        if (bridge != null && !bridge.levelsOnly()) return null;
        if (Perms.levelAllows(server.getProfilePermissions(profile.profile()), Perms.MAINTENANCE_JOIN)) return null;
        return kickMessage();
    }

    /** At join, before the join message: marks a player the permissions mod doesn't let in. */
    public static void beforeJoin(ServerPlayer player) {
        if (isOn() && !isAllowed(player.getName().getString()) && !Perms.hasJoining(player, Perms.MAINTENANCE_JOIN)) TURNED_AWAY.add(player.getUUID());
    }

    /** At the end of joining: sends a turned-away player home, with no join or leave message. */
    public static void afterJoin(ServerPlayer player) {
        if (TURNED_AWAY.contains(player.getUUID())) player.connection.disconnect(kickMessage());
    }

    public static boolean isTurnedAway(ServerPlayer player) {
        return TURNED_AWAY.contains(player.getUUID());
    }

    public static void forget(ServerPlayer player) {
        TURNED_AWAY.remove(player.getUUID());
    }

    public static void onServerStarted(MinecraftServer server) {
        String message = Config.get().maintenance.serverListMessage;
        if (message != null && !message.isBlank() && message.equals(server.getMotd())) {
            // SUC 1.1.0 and older wrote the maintenance message into server.properties, and a restart during
            // maintenance then kept it as the server's own message. It can't be told what the old one was.
            ServerUtilityCommands.LOG.warn("server.properties has the maintenance message (\"{}\") as the server's own message (motd). "
                    + "Older versions of Server Utility Commands could leave it there; set motd in server.properties back to your own message.", message);
        }
        if (isOn()) {
            showOnServerList(server);
            ServerUtilityCommands.LOG.info("Maintenance mode is still on from before the restart; only staff can join");
        }
    }

    /**
     * The message for the server list: the maintenance message while maintenance is on, the server's own otherwise.
     * It's only shown there; server.properties is never changed, so a restart or crash can't keep it.
     */
    public static String serverListMessage(String own) {
        if (!isOn()) return own;
        String message = Config.get().maintenance.serverListMessage;
        return message == null || message.isBlank() ? own : message;
    }

    private static void showOnServerList(MinecraftServer server) {
        server.invalidateStatus();
    }

    private static void restoreServerList(MinecraftServer server) {
        server.invalidateStatus();
    }

    public static void clear() {
        TURNED_AWAY.clear();
    }
}
