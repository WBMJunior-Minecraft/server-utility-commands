package net.wbmjunior.serverutilitycommands.util;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerPlayer;
import net.wbmjunior.serverutilitycommands.config.Config;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

/**
 * Permission nodes. Every command has a node such as {@code serverutilitycommands.command.fly}.
 * When a permissions mod like LuckPerms is installed, it decides; otherwise the node's level from the
 * config file does (0 = everyone, 2 = operators, the level of /gamemode and /tp).
 */
public final class Perms {
    private Perms() {}

    /** Asks a permissions mod about a node. Set by the Fabric or NeoForge module when one is present. */
    public interface Bridge {
        /** The permissions mod's answer, or {@code fallback} when it has no setting for this node. */
        boolean check(ServerPlayer player, Node node, boolean fallback);

        /**
         * The same for a player who is only just joining. Permissions mods such as LuckPerms tie their settings to
         * the player partway through that, and until then {@link #check} gets no answer from them.
         */
        default boolean checkJoining(ServerPlayer player, Node node, boolean fallback) {
            return check(player, node, fallback);
        }

        /** True when no permissions mod is answering, so every answer is just the op level from the config. */
        default boolean levelsOnly() {
            return false;
        }
    }

    private static final List<Node> NODES = new ArrayList<>();
    private static Bridge bridge;

    // Everyone
    public static final Node HOME = node("home", 0, "/home, /sethome, /delhome and /homes");
    public static final Node TPA = node("tpa", 0, "/tpa, /tpahere, /tpaccept, /tpdeny and /tpacancel");
    public static final Node BACK = node("back", 0, "/back");
    public static final Node SPAWN = node("spawn", 0, "/spawn");
    public static final Node WARP = node("warp", 0, "/warp and /warps");
    public static final Node AFK = node("afk", 0, "/afk");
    public static final Node RTP = node("rtp", 0, "/rtp and /wild");
    // Operators
    public static final Node SET_SPAWN = node("setspawn", 2, "/setspawn");
    public static final Node MANAGE_WARPS = node("warp.manage", 2, "/setwarp and /delwarp");
    public static final Node INVSEE = node("invsee", 2, "/invsee");
    public static final Node ENDERSEE = node("endersee", 2, "/endersee");
    public static final Node CURIOSEE = node("curiosee", 2, "/curiosee (NeoForge, with Curios installed)");
    public static final Node VANISH = node("vanish", 2, "/vanish and /v");
    public static final Node SOCIAL_SPY = node("socialspy", 2, "/socialspy");
    public static final Node MUTE = node("mute", 2, "/mute, /unmute and /mutelist");
    public static final Node DELETE_CHAT = node("delchat", 2, "/delchat and /chatlog, to delete chat messages after they're sent");
    public static final Node WARN = node("warn", 2, "/warn, /warnings and /delwarn");
    public static final Node FREEZE = node("freeze", 2, "/freeze and /unfreeze");
    public static final Node WHOIS = node("whois", 2, "/whois");
    public static final Node SEEN = node("seen", 2, "/seen");
    public static final Node HEAL = node("heal", 2, "/heal");
    public static final Node FEED = node("feed", 2, "/feed");
    public static final Node FLY = node("fly", 2, "/fly");
    public static final Node GOD = node("god", 2, "/god");
    public static final Node NICK = node("nick", 2, "/nick, for your own nickname");
    public static final Node NICK_OTHERS = node("setnick", 2, "/setnick, for other players' nicknames");
    public static final Node BROADCAST = node("broadcast", 2, "/broadcast");
    public static final Node ADMIN = node("admin", 2, "/admin, the dashboard");
    public static final Node GROUP = node("group", 2, "/group, to make and change player groups");
    public static final Node BRING = node("bring", 2, "/bring and /send, to teleport several players at once");
    public static final Node GAME_MODE = node("gm", 2, "/gm, game mode for several players at once");
    public static final Node PVP = node("pvp", 2, "/pvp, to turn fighting other players on or off for players");
    public static final Node ANNOUNCE = node("announce", 2, "/notify, /announce and /countdown");
    public static final Node EACH = node("each", 2, "/each, which runs a command once for every player in a list");
    public static final Node PRUNE = node("prune", 4, "/prune, World Prune: remove barely visited chunks, with a backup and undo");
    public static final Node RESTART = node("restart", 4, "/restart, to restart the server with a countdown or cancel a restart");
    public static final Node MAINTENANCE = node("maintenance", 3, "/maintenance, to let only staff join for a while");
    public static final Node RELOAD = node("reload", 3, "/suc reload, which rereads the config file");
    // Abilities that aren't commands
    public static final Node SEE_VANISHED = node("vanish.see", 2, "See vanished players");
    public static final Node RTP_NO_COOLDOWN = node("rtp.nocooldown", 2, "Use /rtp without waiting");
    public static final Node HOMES_UNLIMITED = node("home.unlimited", 3, "Set more homes than the config's limit");
    public static final Node MAINTENANCE_JOIN = node("maintenance.join", 2, "Join while maintenance mode is on");

    /** The op level of /gamemode and /tp. */
    private static final int GAMEMASTER = 2;

    private static Node node(String name, int defaultLevel, String description) {
        Node node = new Node(name, defaultLevel, description);
        NODES.add(node);
        return node;
    }

    public static List<Node> all() {
        return Collections.unmodifiableList(NODES);
    }

    public static void setBridge(Bridge bridge) {
        Perms.bridge = bridge;
    }

    public static Bridge bridge() {
        return bridge;
    }

    /** For a command's requires(). On 1.21.1 the game hands it the whole source, so it can ask about the player. */
    public static Predicate<CommandSourceStack> require(Node node) {
        return source -> has(source, node);
    }

    /** Like {@link #require(Node)}, but the command is only there while {@code when} holds. */
    public static Predicate<CommandSourceStack> require(Node node, BooleanSupplier when) {
        return source -> when.getAsBoolean() && has(source, node);
    }

    public static boolean has(CommandSourceStack source, Node node) {
        ServerPlayer player = source.getPlayer();
        if (player != null) return has(player, node);
        // The console, command blocks and functions: only the level counts.
        return Config.get().enabled(node) && source.hasPermission(levelOf(node));
    }

    public static boolean has(ServerPlayer player, Node node) {
        return has(player, node, false);
    }

    /** Like {@link #has(ServerPlayer, Node)}, for a player who is only just joining. */
    public static boolean hasJoining(ServerPlayer player, Node node) {
        return has(player, node, true);
    }

    private static boolean has(ServerPlayer player, Node node, boolean joining) {
        if (!Config.get().enabled(node)) return false;
        boolean byLevel = byLevel(player, node);
        Bridge current = bridge;
        if (current == null) return byLevel;
        try {
            return joining ? current.checkJoining(player, node, byLevel) : current.check(player, node, byLevel);
        } catch (RuntimeException | LinkageError e) {
            return byLevel;
        }
    }

    /** The answer without any permissions mod: the node's op level from the config file. */
    public static boolean byLevel(ServerPlayer player, Node node) {
        return Config.get().enabled(node) && player.hasPermissions(levelOf(node));
    }

    /** Whether an op level reaches the node, for someone who isn't a player yet, as at login. */
    public static boolean levelAllows(int level, Node node) {
        return Config.get().enabled(node) && level >= levelOf(node);
    }

    /** The node's op level from the config file. Level 0 is everyone, as for vanilla commands with no requirement. */
    private static int levelOf(Node node) {
        return Math.max(0, Math.min(4, Config.get().level(node)));
    }

    /** Operators. Only used where a check changes wording, not what someone may do. */
    public static boolean isOp(CommandSourceStack source) {
        return source.hasPermission(GAMEMASTER);
    }

    public static boolean isOp(ServerPlayer player) {
        return player.hasPermissions(GAMEMASTER);
    }

    /** One permission node. Its full name is serverutilitycommands.command.NAME. */
    public record Node(String name, int defaultLevel, String description) {
        public String fullName() {
            return "serverutilitycommands.command." + name;
        }
    }
}
