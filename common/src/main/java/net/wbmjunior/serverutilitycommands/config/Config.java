package net.wbmjunior.serverutilitycommands.config;

import net.wbmjunior.serverutilitycommands.ServerUtilityCommands;
import net.wbmjunior.serverutilitycommands.util.JsonFiles;
import net.wbmjunior.serverutilitycommands.util.Perms;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The config file, config/serverutilitycommands.json. It's written with every setting and its default the
 * first time the server starts, and again whenever a newer version adds settings, so server owners can see
 * everything there is to change. /suc reload rereads it without a restart.
 */
public final class Config {
    public static final String FILE_NAME = "serverutilitycommands.json";

    private static Path file;
    private static Config current = new Config();

    // The fields below are the file's contents. Gson fills them in and leaves the defaults for missing ones.
    public Homes homes = new Homes();
    public TeleportRequests teleportRequests = new TeleportRequests();
    public RandomTeleport randomTeleport = new RandomTeleport();
    public Afk afk = new Afk();
    public Nicknames nicknames = new Nicknames();
    public Vanish vanish = new Vanish();
    public Messages messages = new Messages();
    public WorldPrune worldPrune = new WorldPrune();
    public Restarts restarts = new Restarts();
    public Maintenance maintenance = new Maintenance();
    /** Node name, like "fly" or "warp.manage", to the op level needed when no permissions mod decides. */
    public Map<String, Integer> permissionLevels = new LinkedHashMap<>();
    /** Node names of commands that are switched off for everyone, like "rtp" or "nick". */
    public List<String> disabledCommands = new ArrayList<>();

    public static final class Homes {
        /** How many homes each player may set. Players with serverutilitycommands.command.home.unlimited may set more. */
        public int max = 5;
    }

    public static final class TeleportRequests {
        public int timeoutSeconds = 60;
    }

    public static final class RandomTeleport {
        public int cooldownSeconds = 300;
        /** The farthest /rtp sends anyone from the world's center. The world border also limits it. */
        public int maxRadius = 10_000;
    }

    public static final class Afk {
        /** Minutes without moving before someone is marked AFK. 0 turns this off; /afk still works. */
        public int autoAfkMinutes = 5;
    }

    public static final class Nicknames {
        public int maxLength = 24;
    }

    public static final class Vanish {
        /** Whether a vanished player is still vanished when they log back in, joining without a message. */
        public boolean lastsThroughLogout = true;
    }

    public static final class Messages {
        public String broadcastPrefix = "[Broadcast] ";
        /**
         * The narrowest screen, in GUI pixels, that /announce and /countdown titles should fit without being
         * cut off. Longer text wraps onto the subtitle and the action bar. 426 fits any 16:9 window at its
         * largest automatic GUI scale; use 320 to also fit 4:3 screens.
         */
        public int titleScreenWidth = 426;
    }

    public static final class WorldPrune {
        /** Chunks where players spent less than this many seconds in total can be pruned. */
        public int maxVisitSeconds = 120;
        /** Chunks this close to spawn, warps, homes, players' last known places and protected places are always kept. */
        public int protectRadiusChunks = 8;
        /** Extra chunks kept around every kept chunk, so the edge between old and new land stays clean. */
        public int bufferChunks = 1;
        /** Keep hardly visited chunks that have signs, or containers holding items that aren't untouched loot. */
        public boolean keepChunksWithPlayerItems = true;
        /** Minutes a /prune scan stays ready for /prune confirm. */
        public int planMinutes = 10;
    }

    public static final class Restarts {
        /** Times of day to restart, like "04:00" or "16:30". Empty for none. */
        public List<String> dailyAt = new ArrayList<>();
        /** Time zone for dailyAt, like "America/Chicago". Empty for the server computer's own clock. */
        public String timeZone = "";
        /** Restart once the server has been up this many hours. 0 for never. */
        public int everyHours = 0;
        /** Minutes before a restart when players are warned in chat. The last 10 seconds also count down on screen. */
        public List<Integer> warnMinutes = new ArrayList<>(List.of(15, 5, 1));
        /**
         * Set to true if your host or service starts the server again whenever it stops. Restarts are only
         * offered when something will bring the server back: this, or the start script from the README.
         */
        public boolean hostStartsServerAgain = false;
        /** What players see when they're disconnected for the restart. */
        public String kickMessage = "The server is restarting. Come back in a minute!";
    }

    public static final class Maintenance {
        /** What players see when they can't join, if /maintenance on was given no reason. */
        public String defaultReason = "The server is down for maintenance. Please check back soon!";
        /** The line in players' server list while maintenance is on. */
        public String serverListMessage = "Down for maintenance";
    }

    public static Config get() {
        return current;
    }

    /** Called once by the loader module, before the server starts. */
    public static void init(Path configDir) {
        file = configDir.resolve(FILE_NAME);
        reload();
    }

    /** Rereads the file, fills in anything missing and writes it back. Returns a problem to report, or null. */
    public static String reload() {
        if (file == null) return "The config folder isn't known yet";
        Config loaded = JsonFiles.read(file, Config.class, Config::new);
        String problem = loaded.fix();
        current = loaded;
        JsonFiles.write(file, loaded);
        return problem;
    }

    public static Path file() {
        return file;
    }

    /** Replaces the settings without touching the file. Only the self-test uses this. */
    public static void setForTest(Config config) {
        config.fix();
        current = config;
    }

    /** Puts back defaults for missing sections, clamps numbers and lists every permission node. */
    private String fix() {
        Config defaults = new Config();
        if (homes == null) homes = defaults.homes;
        if (teleportRequests == null) teleportRequests = defaults.teleportRequests;
        if (randomTeleport == null) randomTeleport = defaults.randomTeleport;
        if (afk == null) afk = defaults.afk;
        if (nicknames == null) nicknames = defaults.nicknames;
        if (vanish == null) vanish = defaults.vanish;
        if (messages == null) messages = defaults.messages;
        if (worldPrune == null) worldPrune = defaults.worldPrune;
        if (restarts == null) restarts = defaults.restarts;
        if (maintenance == null) maintenance = defaults.maintenance;
        List<String> problems = new ArrayList<>();
        if (restarts.dailyAt == null) restarts.dailyAt = new ArrayList<>();
        restarts.dailyAt.removeIf(time -> {
            if (time != null && TimeOfDay.parse(time) != null) return false;
            problems.add("restarts.dailyAt has \"" + time + "\", which isn't a time like 04:00");
            return true;
        });
        if (restarts.timeZone == null) restarts.timeZone = "";
        if (!restarts.timeZone.isBlank() && TimeOfDay.zone(restarts.timeZone) == null) {
            problems.add("restarts.timeZone \"" + restarts.timeZone + "\" isn't a time zone, so the server's own clock is used");
        }
        restarts.everyHours = Math.max(0, Math.min(24 * 30, restarts.everyHours));
        if (restarts.warnMinutes == null) restarts.warnMinutes = new ArrayList<>(defaults.restarts.warnMinutes);
        restarts.warnMinutes.removeIf(m -> m == null || m <= 0 || m > 24 * 60);
        if (restarts.kickMessage == null || restarts.kickMessage.isBlank()) restarts.kickMessage = defaults.restarts.kickMessage;
        if (maintenance.defaultReason == null || maintenance.defaultReason.isBlank()) maintenance.defaultReason = defaults.maintenance.defaultReason;
        if (maintenance.serverListMessage == null) maintenance.serverListMessage = defaults.maintenance.serverListMessage;
        worldPrune.maxVisitSeconds = Math.max(0, worldPrune.maxVisitSeconds);
        worldPrune.protectRadiusChunks = Math.max(0, Math.min(64, worldPrune.protectRadiusChunks));
        worldPrune.bufferChunks = Math.max(0, Math.min(8, worldPrune.bufferChunks));
        worldPrune.planMinutes = Math.max(1, Math.min(120, worldPrune.planMinutes));
        if (messages.broadcastPrefix == null) messages.broadcastPrefix = defaults.messages.broadcastPrefix;
        homes.max = Math.max(0, homes.max);
        teleportRequests.timeoutSeconds = Math.max(5, teleportRequests.timeoutSeconds);
        randomTeleport.cooldownSeconds = Math.max(0, randomTeleport.cooldownSeconds);
        randomTeleport.maxRadius = Math.max(16, randomTeleport.maxRadius);
        afk.autoAfkMinutes = Math.max(0, afk.autoAfkMinutes);
        nicknames.maxLength = Math.max(1, Math.min(64, nicknames.maxLength));

        if (permissionLevels == null) permissionLevels = new LinkedHashMap<>();
        if (disabledCommands == null) disabledCommands = new ArrayList<>();
        List<String> unknown = new ArrayList<>();
        Map<String, Integer> ordered = new LinkedHashMap<>();
        for (Perms.Node node : Perms.all()) {
            Integer level = permissionLevels.get(node.name());
            ordered.put(node.name(), level == null ? node.defaultLevel() : Math.max(0, Math.min(4, level)));
        }
        for (String name : permissionLevels.keySet()) {
            if (!ordered.containsKey(name)) unknown.add(name);
        }
        permissionLevels = ordered;
        disabledCommands.replaceAll(name -> name == null ? "" : name.trim().toLowerCase(Locale.ROOT));
        for (String name : disabledCommands) {
            if (!name.isEmpty() && !ordered.containsKey(name)) unknown.add(name);
        }
        if (!unknown.isEmpty()) problems.add("Unknown command names in " + FILE_NAME + ": " + String.join(", ", unknown));
        if (problems.isEmpty()) return null;
        String problem = String.join(". ", problems);
        ServerUtilityCommands.LOG.warn(problem);
        return problem;
    }

    public int level(Perms.Node node) {
        Integer level = permissionLevels.get(node.name());
        return level == null ? node.defaultLevel() : level;
    }

    public boolean enabled(Perms.Node node) {
        return !disabledCommands.contains(node.name());
    }

    public long tpaTimeoutTicks() {
        return teleportRequests.timeoutSeconds * 20L;
    }

    public long rtpCooldownMillis() {
        return randomTeleport.cooldownSeconds * 1000L;
    }

    public long autoAfkMillis() {
        return afk.autoAfkMinutes * 60_000L;
    }
}
