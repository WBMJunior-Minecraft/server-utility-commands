package net.wbmjunior.serverutilitycommands.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.StringRange;
import com.mojang.brigadier.suggestion.Suggestion;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.wbmjunior.serverutilitycommands.compat.Suggestions;
import net.wbmjunior.serverutilitycommands.data.ServerDataStore;
import net.wbmjunior.serverutilitycommands.data.StoredLocation;
import net.wbmjunior.serverutilitycommands.group.Report;
import net.wbmjunior.serverutilitycommands.group.Targets;
import net.wbmjunior.serverutilitycommands.moderation.Announcements;
import net.wbmjunior.serverutilitycommands.moderation.Freeze;
import net.wbmjunior.serverutilitycommands.moderation.Pvp;
import net.wbmjunior.serverutilitycommands.teleport.Teleports;
import net.wbmjunior.serverutilitycommands.util.Args;
import net.wbmjunior.serverutilitycommands.util.Messages;
import net.wbmjunior.serverutilitycommands.util.Perms;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Commands for running an event with many players: /bring, /send, /gm, /pvp, /notify, /announce,
 * /countdown and /each. Every one takes a player list, so a whole team or a saved group is one command.
 */
public final class GroupActionCommands {
    /** The most players /each runs a command for at once, so a typo can't flood the server. */
    private static final int EACH_LIMIT = 100;
    private static final int COUNTDOWN_LIMIT = 300;

    private static final SuggestionProvider<CommandSourceStack> MODES = Suggestions.of((source, builder) -> {
        String typed = builder.getRemaining().toLowerCase(Locale.ROOT);
        for (String mode : List.of("survival", "creative", "adventure", "spectator")) {
            if (mode.startsWith(typed)) builder.suggest(mode);
        }
        return builder.buildFuture();
    });

    private static final SuggestionProvider<CommandSourceStack> SECONDS = Suggestions.of((source, builder) -> {
        for (String seconds : List.of("3", "5", "10", "30", "60")) {
            if (seconds.startsWith(builder.getRemaining())) builder.suggest(seconds);
        }
        return builder.buildFuture();
    });

    private static final String PLAYER = "{player}";

    /**
     * Completes the command /each runs as if it were typed on its own, and offers {player} where a word starts.
     * {player} isn't a name the game knows, so it's read as @s while working out what can come next.
     */
    private static final SuggestionProvider<CommandSourceStack> EACH_COMMAND = Suggestions.of((source, builder) -> {
        String typed = builder.getRemaining();
        int slash = typed.startsWith("/") ? 1 : 0;
        String inner = typed.substring(slash);
        int base = builder.getStart() + slash;
        StringBuilder forParse = new StringBuilder();
        int lastSwap = 0;
        int from = 0;
        for (int at = inner.indexOf(PLAYER); at >= 0; at = inner.indexOf(PLAYER, from)) {
            forParse.append(inner, from, at).append("@s");
            from = at + PLAYER.length();
            lastSwap = forParse.length();
        }
        forParse.append(inner.substring(from));
        int shift = inner.length() - forParse.length();
        int swapEnd = lastSwap;
        int wordStart = inner.lastIndexOf(' ') + 1;
        String word = inner.substring(wordStart);
        return Suggestions.complete(source, forParse.toString()).thenApply(found -> {
            List<Suggestion> out = new ArrayList<>();
            for (Suggestion s : found.getList()) {
                if (s.getRange().getStart() < swapEnd) continue;
                StringRange range = StringRange.between(base + s.getRange().getStart() + shift, base + s.getRange().getEnd() + shift);
                out.add(new Suggestion(range, s.getText(), s.getTooltip()));
            }
            if (wordStart > 0 && PLAYER.startsWith(word) && !word.equals(PLAYER)) {
                out.add(new Suggestion(StringRange.between(base + wordStart, base + inner.length()), PLAYER,
                        Component.literal("Each player's name")));
            }
            return com.mojang.brigadier.suggestion.Suggestions.create(builder.getInput(), out);
        });
    });

    private GroupActionCommands() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("bring").requires(Perms.require(Perms.BRING))
                .then(Targets.argument("players").executes(GroupActionCommands::bring)));
        dispatcher.register(Commands.literal("send").requires(Perms.require(Perms.BRING))
                .then(Targets.argument("players")
                        .then(Commands.literal("spawn").executes(GroupActionCommands::sendToSpawn))
                        .then(Commands.literal("here").executes(GroupActionCommands::bring))
                        .then(Commands.literal("warp").then(Commands.argument("warp", Args.word()).suggests(WarpCommands.WARPS)
                                .executes(GroupActionCommands::sendToWarp)))
                        .then(Commands.literal("player").then(Targets.argument("destination")
                                .executes(GroupActionCommands::sendToPlayer)))));

        dispatcher.register(Commands.literal("gm").requires(Perms.require(Perms.GAME_MODE))
                .then(Commands.argument("mode", Args.word()).suggests(MODES)
                        .executes(ctx -> gameMode(ctx, null))
                        .then(Targets.argument("players")
                                .executes(ctx -> gameMode(ctx, Targets.online(ctx, "players"))))));

        dispatcher.register(Commands.literal("pvp").requires(Perms.require(Perms.PVP))
                .executes(GroupActionCommands::pvpList)
                .then(Commands.literal("list").executes(GroupActionCommands::pvpList))
                .then(Commands.literal("on").then(Targets.argument("players").executes(ctx -> pvp(ctx, true))))
                .then(Commands.literal("off").then(Targets.argument("players").executes(ctx -> pvp(ctx, false)))));

        dispatcher.register(Commands.literal("notify").requires(Perms.require(Perms.ANNOUNCE))
                .then(Targets.argument("players").then(Commands.argument("message", Args.greedy())
                        .executes(ctx -> notify(ctx, false)))));
        dispatcher.register(Commands.literal("announce").requires(Perms.require(Perms.ANNOUNCE))
                .then(Targets.argument("players").then(Commands.argument("message", Args.greedy())
                        .executes(ctx -> notify(ctx, true)))));
        dispatcher.register(Commands.literal("countdown").requires(Perms.require(Perms.ANNOUNCE))
                .then(Commands.literal("stop").executes(GroupActionCommands::countdownStop))
                .then(Commands.argument("seconds", Args.word()).suggests(SECONDS)
                        .executes(ctx -> countdown(ctx, null, null))
                        .then(Targets.argument("players")
                                .executes(ctx -> countdown(ctx, Targets.online(ctx, "players"), null))
                                .then(Commands.argument("end message", Args.greedy())
                                        .executes(ctx -> countdown(ctx, Targets.online(ctx, "players"),
                                                Args.getWord(ctx, "end message")))))));

        dispatcher.register(Commands.literal("each").requires(Perms.require(Perms.EACH))
                .then(Targets.argument("players").then(Commands.argument("command to run", Args.greedy()).suggests(EACH_COMMAND)
                        .executes(GroupActionCommands::each))));
    }

    private static List<String> names(List<ServerPlayer> players) {
        List<String> names = new ArrayList<>();
        for (ServerPlayer p : players) names.add(p.getName().getString());
        return names;
    }

    private static boolean move(ServerPlayer player, ServerLevel level, double x, double y, double z, float yaw, float pitch) {
        if (!Teleports.teleport(player, level, x, y, z, yaw, pitch)) return false;
        // A frozen player stays frozen, held at the new spot instead of being pulled back.
        if (Freeze.isFrozen(player)) Freeze.setFrozen(player, true);
        return true;
    }

    private static int moveAll(CommandContext<CommandSourceStack> ctx, Targets.Picked picked, ServerLevel level, Vec3 to,
                               String where, String toldPlayer, boolean skipSelf) throws CommandSyntaxException {
        List<String> moved = new ArrayList<>();
        for (ServerPlayer p : picked.players()) {
            if (skipSelf && p == ctx.getSource().getEntity()) continue;
            if (move(p, level, to.x, to.y, to.z, p.getYRot(), p.getXRot())) {
                moved.add(p.getName().getString());
                if (p != ctx.getSource().getEntity()) p.sendSystemMessage(Messages.info(toldPlayer));
            }
        }
        if (moved.isEmpty()) throw Targets.error("Couldn't teleport anyone");
        Report.done(ctx.getSource(), "Sent", moved, " " + where, picked);
        return moved.size();
    }

    private static int bring(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        CommandSourceStack source = ctx.getSource();
        Targets.Picked picked = Targets.online(ctx, "players");
        return moveAll(ctx, picked, source.getLevel(), source.getPosition(), "to " + source.getTextName(),
                "An operator brought you to them", true);
    }

    private static int sendTo(CommandContext<CommandSourceStack> ctx, StoredLocation at, String what) throws CommandSyntaxException {
        ServerLevel level = at.level(ctx.getSource().getServer());
        if (level == null) throw Targets.error("%s is in a dimension that no longer exists", what);
        return moveAll(ctx, Targets.online(ctx, "players"), level, new Vec3(at.x(), at.y(), at.z()),
                "to " + what.toLowerCase(Locale.ROOT), "An operator sent you to " + what.toLowerCase(Locale.ROOT), false);
    }

    private static int sendToSpawn(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        return sendTo(ctx, SpawnCommands.spawnPoint(ctx.getSource().getServer()), "Spawn");
    }

    private static int sendToWarp(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        String name = Args.getWord(ctx, "warp").toLowerCase(Locale.ROOT);
        StoredLocation warp = ServerDataStore.get().warps().get(name);
        if (warp == null) throw Targets.error("There's no warp called %s. /warps lists them", name);
        return sendTo(ctx, warp, "Warp " + name);
    }

    private static int sendToPlayer(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Targets.Picked destination = Targets.online(ctx, "destination");
        if (destination.size() != 1) throw Targets.error("Send them to one player, not %d", destination.size());
        ServerPlayer to = destination.players().getFirst();
        Targets.Picked picked = Targets.online(ctx, "players");
        List<String> moved = new ArrayList<>();
        for (ServerPlayer p : picked.players()) {
            if (p == to) continue;
            if (move(p, to.serverLevel(), to.getX(), to.getY(), to.getZ(), p.getYRot(), p.getXRot())) {
                moved.add(p.getName().getString());
                p.sendSystemMessage(Messages.info("An operator sent you to %s", to.getName().getString()));
            }
        }
        if (moved.isEmpty()) throw Targets.error("Couldn't teleport anyone");
        Report.done(ctx.getSource(), "Sent", moved, " to " + to.getName().getString(), picked);
        return moved.size();
    }

    static GameType parseMode(String text) {
        return switch (text.toLowerCase(Locale.ROOT)) {
            case "s", "0", "survival" -> GameType.SURVIVAL;
            case "c", "1", "creative" -> GameType.CREATIVE;
            case "a", "2", "adventure" -> GameType.ADVENTURE;
            case "sp", "3", "spectator" -> GameType.SPECTATOR;
            default -> null;
        };
    }

    private static int gameMode(CommandContext<CommandSourceStack> ctx, Targets.Picked picked) throws CommandSyntaxException {
        GameType mode = parseMode(Args.getWord(ctx, "mode"));
        if (mode == null) throw Targets.error("Pick survival, creative, adventure or spectator (or s, c, a, sp)");
        List<ServerPlayer> players = picked == null ? List.of(ctx.getSource().getPlayerOrException()) : picked.players();
        String modeName = mode.getName();
        List<String> changed = new ArrayList<>();
        for (ServerPlayer p : players) {
            if (p.setGameMode(mode)) {
                changed.add(p.getName().getString());
                if (p != ctx.getSource().getEntity()) p.sendSystemMessage(Messages.info("Your game mode is now %s", modeName));
            }
        }
        if (changed.isEmpty()) throw Targets.error(players.size() == 1 ? "They're already in %s" : "They're all in %s already", modeName);
        Report.done(ctx.getSource(), "Set", changed, " to " + modeName, picked);
        return changed.size();
    }

    private static int pvp(CommandContext<CommandSourceStack> ctx, boolean on) throws CommandSyntaxException {
        Targets.Picked picked = Targets.online(ctx, "players");
        for (ServerPlayer p : picked.players()) {
            Pvp.set(p, on);
            p.sendSystemMessage(on ? Messages.info("You can fight other players again")
                    : Messages.success("PvP is off for you: you can't hurt other players and they can't hurt you"));
        }
        Report.done(ctx.getSource(), on ? "PvP on for" : "PvP off for", picked.names(), "", picked);
        return picked.size();
    }

    private static int pvpList(CommandContext<CommandSourceStack> ctx) {
        List<String> off = new ArrayList<>();
        for (ServerPlayer p : ctx.getSource().getServer().getPlayerList().getPlayers()) {
            if (Pvp.isOff(p)) off.add(p.getName().getString());
        }
        ctx.getSource().sendSuccess(() -> off.isEmpty()
                ? Messages.info("Everyone online can fight. /pvp off <players> turns it off for some")
                : Messages.info("PvP is off for %s. /pvp on <players> turns it back on", Report.names(off)), false);
        return off.size();
    }

    /**
     * /notify sends a chat line. /announce also shows it as a title; "Title | subtitle" splits it in two.
     */
    private static int notify(CommandContext<CommandSourceStack> ctx, boolean title) throws CommandSyntaxException {
        Targets.Picked picked = Targets.online(ctx, "players");
        String message = Args.getWord(ctx, "message").trim();
        String top = message;
        String bottom = "";
        int bar = message.indexOf('|');
        if (title && bar >= 0) {
            top = message.substring(0, bar).trim();
            bottom = message.substring(bar + 1).trim();
        }
        MutableComponent line = Component.literal("[Notice] ").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
                .append(Component.literal(title && !bottom.isEmpty() ? top + ": " + bottom : message)
                        .withStyle(style -> style.withColor(ChatFormatting.YELLOW).withBold(false)));
        for (ServerPlayer p : picked.players()) {
            p.sendSystemMessage(line);
            if (title) {
                Announcements.fittedTitle(p, top, ChatFormatting.GOLD, false, bottom, ChatFormatting.YELLOW, 10, 60, 20);
                Announcements.ping(p, 1.5f);
            }
        }
        Report.done(ctx.getSource(), title ? "Announced to" : "Told", picked.names(), "", picked);
        return picked.size();
    }

    private static int countdown(CommandContext<CommandSourceStack> ctx, Targets.Picked picked, String end) throws CommandSyntaxException {
        int seconds;
        try {
            seconds = Integer.parseInt(Args.getWord(ctx, "seconds"));
        } catch (NumberFormatException e) {
            seconds = -1;
        }
        if (seconds < 1 || seconds > COUNTDOWN_LIMIT) throw Targets.error("Pick a number of seconds from 1 to %d", COUNTDOWN_LIMIT);
        List<ServerPlayer> players = picked == null
                ? List.copyOf(ctx.getSource().getServer().getPlayerList().getPlayers()) : picked.players();
        if (players.isEmpty()) throw Targets.error("Nobody is online");
        Announcements.startCountdown(players, seconds, end);
        int s = seconds;
        Report.done(ctx.getSource(), "Counting down " + s + " seconds for", names(players),
                end == null ? "" : ", then \"" + end + "\"", picked);
        return seconds;
    }

    private static int countdownStop(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        int stopped = Announcements.cancelAll(ctx.getSource().getServer());
        if (stopped == 0) throw Targets.error("No countdown is running");
        ctx.getSource().sendSuccess(() -> Messages.success("Stopped %d countdown%s", stopped, stopped == 1 ? "" : "s"), true);
        return stopped;
    }

    /** Runs a command once per player, with {player} replaced by each name. Runs with your own permissions. */
    private static int each(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        String command = Args.getWord(ctx, "command to run").trim();
        if (command.startsWith("/")) command = command.substring(1);
        if (!command.contains("{player}")) {
            throw Targets.error("Put {player} where each name goes, like /each #red give {player} bread 4");
        }
        String first = command.split(" ", 2)[0].toLowerCase(Locale.ROOT);
        if (first.equals("each")) throw Targets.error("/each can't run /each");
        Targets.Picked picked = Targets.online(ctx, "players");
        if (picked.size() > EACH_LIMIT) throw Targets.error("That's %d players. /each runs for up to %d at once", picked.size(), EACH_LIMIT);
        CommandSourceStack source = ctx.getSource();
        CommandSourceStack quiet = source.withSuppressedOutput();
        for (ServerPlayer p : picked.players()) {
            source.getServer().getCommands().performPrefixedCommand(quiet, command.replace("{player}", p.getName().getString()));
        }
        String shown = command;
        Report.done(source, "Ran /" + shown + " for", picked.names(), "", picked);
        return picked.size();
    }
}
