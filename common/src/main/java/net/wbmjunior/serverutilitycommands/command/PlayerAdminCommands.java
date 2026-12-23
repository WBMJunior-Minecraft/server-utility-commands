package net.wbmjunior.serverutilitycommands.command;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.wbmjunior.serverutilitycommands.compat.NameAndId;
import net.minecraft.stats.Stats;
import net.wbmjunior.serverutilitycommands.data.Mute;
import net.wbmjunior.serverutilitycommands.data.PlayerData;
import net.wbmjunior.serverutilitycommands.data.PlayerDataStore;
import net.wbmjunior.serverutilitycommands.data.ServerDataStore;
import net.wbmjunior.serverutilitycommands.data.Warning;
import net.wbmjunior.serverutilitycommands.group.Report;
import net.wbmjunior.serverutilitycommands.group.Targets;
import net.wbmjunior.serverutilitycommands.moderation.Freeze;
import net.wbmjunior.serverutilitycommands.moderation.Mutes;
import net.wbmjunior.serverutilitycommands.moderation.PlayerActions;
import net.wbmjunior.serverutilitycommands.util.Args;
import net.wbmjunior.serverutilitycommands.util.Durations;
import net.wbmjunior.serverutilitycommands.util.Messages;
import net.wbmjunior.serverutilitycommands.util.Perms;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.OptionalLong;
import java.util.UUID;

/**
 * Player management for operators: /mute, /unmute, /mutelist, /warn, /warnings, /delwarn, /freeze,
 * /unfreeze, /whois and /seen. Players don't need to be online for mutes, warnings and /whois.
 */
public final class PlayerAdminCommands {
    private PlayerAdminCommands() {}

    /** A few lengths for the first word; the reason after it is free text. */
    private static final com.mojang.brigadier.suggestion.SuggestionProvider<CommandSourceStack> MUTE_LENGTHS =
            net.wbmjunior.serverutilitycommands.compat.Suggestions.of((source, builder) -> {
                String typed = builder.getRemaining().toLowerCase(java.util.Locale.ROOT);
                if (!typed.contains(" ")) {
                    for (String length : List.of("10m", "30m", "1h", "1d", "7d", "perm")) {
                        if (length.startsWith(typed)) builder.suggest(length);
                    }
                }
                return builder.buildFuture();
            });

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("mute").requires(Perms.require(Perms.MUTE))
                .then(Targets.argument("players")
                        .executes(ctx -> mute(ctx, ""))
                        .then(Commands.argument("length and reason", Args.greedy())
                                .suggests(MUTE_LENGTHS)
                                .executes(ctx -> mute(ctx, Args.getWord(ctx, "length and reason"))))));
        dispatcher.register(Commands.literal("unmute").requires(Perms.require(Perms.MUTE))
                .then(Targets.argument("players")
                        .executes(PlayerAdminCommands::unmute)));
        dispatcher.register(Commands.literal("mutelist").requires(Perms.require(Perms.MUTE)).executes(PlayerAdminCommands::muteList));

        dispatcher.register(Commands.literal("warn").requires(Perms.require(Perms.WARN))
                .then(Targets.argument("players")
                        .then(Commands.argument("reason", Args.greedy())
                                .executes(PlayerAdminCommands::warn))));
        dispatcher.register(Commands.literal("warnings").requires(Perms.require(Perms.WARN))
                .then(Targets.argument("player")
                        .executes(PlayerAdminCommands::warnings)));
        dispatcher.register(Commands.literal("delwarn").requires(Perms.require(Perms.WARN))
                .then(Targets.argument("player")
                        .then(Commands.argument("number", Args.word())
                                .executes(PlayerAdminCommands::delWarn))));

        dispatcher.register(Commands.literal("freeze").requires(Perms.require(Perms.FREEZE))
                .then(Targets.argument("players")
                        .executes(ctx -> freeze(ctx, true))));
        dispatcher.register(Commands.literal("unfreeze").requires(Perms.require(Perms.FREEZE))
                .then(Targets.argument("players")
                        .executes(ctx -> freeze(ctx, false))));

        dispatcher.register(Commands.literal("whois").requires(Perms.require(Perms.WHOIS))
                .then(Targets.argument("player")
                        .executes(PlayerAdminCommands::whois)));
        dispatcher.register(Commands.literal("seen").requires(Perms.require(Perms.SEEN))
                .then(Targets.argument("player")
                        .executes(PlayerAdminCommands::seen)));
    }

    private static ServerPlayer online(MinecraftServer server, UUID id) {
        return server.getPlayerList().getPlayer(id);
    }

    /** "/mute Bob", "/mute Bob 10m", "/mute Bob 1h spamming" or "/mute Bob spamming" (no end). */
    private static int mute(CommandContext<CommandSourceStack> ctx, String rest) throws CommandSyntaxException {
        Targets.Picked players = Targets.anyone(ctx, "players");
        String text = rest.trim();
        long millis = 0;
        String reason = text;
        if (!text.isEmpty()) {
            int space = text.indexOf(' ');
            String first = space < 0 ? text : text.substring(0, space);
            String after = space < 0 ? "" : text.substring(space + 1).trim();
            OptionalLong length = Durations.parseMillis(first);
            if (length.isPresent()) {
                millis = length.getAsLong();
                reason = after;
            } else if (Durations.isPermanent(first)) {
                reason = after;
            }
        }
        CommandSourceStack source = ctx.getSource();
        boolean one = players.size() == 1;
        Mute last = null;
        for (Targets.Target player : players.targets()) {
            last = PlayerActions.mute(source, player.id(), player.name(), millis, reason, player.player(), one);
        }
        if (!one && last != null) {
            String why = last.reason().isBlank() ? "" : " (" + last.reason() + ")";
            Report.done(source, "Muted", players.names(), " " + Mutes.describeLength(last) + why, players);
        }
        return players.size();
    }

    private static int unmute(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        CommandSourceStack source = ctx.getSource();
        Targets.Picked players = Targets.anyone(ctx, "players");
        boolean one = players.size() == 1;
        List<String> unmuted = new ArrayList<>();
        for (Targets.Target player : players.targets()) {
            if (PlayerActions.unmute(source, player.id(), player.name(), player.player(), one)) unmuted.add(player.name());
        }
        if (!one) {
            if (unmuted.isEmpty()) throw Targets.error("None of them are muted");
            Report.done(source, "Unmuted", unmuted, "", players);
        }
        return unmuted.size();
    }

    private static int muteList(CommandContext<CommandSourceStack> ctx) {
        // Reading each mute through Mutes.get drops the ones that ran out.
        List<String> ids = List.copyOf(ServerDataStore.get().mutes().keySet());
        int shown = 0;
        MutableComponent out = Component.empty();
        for (String id : ids) {
            Mute mute = Mutes.get(UUID.fromString(id));
            if (mute == null) continue;
            shown++;
            out.append("\n").append(Component.literal(mute.name()).withStyle(ChatFormatting.WHITE))
                    .append(Messages.info(" %s, by %s%s ", Mutes.describeLength(mute), mute.by(),
                            mute.reason().isBlank() ? "" : ": " + mute.reason()))
                    .append(Messages.button("Unmute", "/unmute " + mute.name(), ChatFormatting.GREEN));
        }
        if (shown == 0) {
            ctx.getSource().sendSuccess(() -> Messages.info("Nobody is muted"), false);
            return 0;
        }
        MutableComponent message = Messages.info("Muted players (%d):", shown).append(out);
        ctx.getSource().sendSuccess(() -> message, false);
        return shown;
    }

    private static int warn(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Targets.Picked players = Targets.anyone(ctx, "players");
        String reason = Args.getWord(ctx, "reason").trim();
        CommandSourceStack source = ctx.getSource();
        boolean one = players.size() == 1;
        for (Targets.Target player : players.targets()) {
            PlayerActions.warn(source, player.id(), player.name(), reason, player.player(), one);
        }
        if (!one) Report.done(source, "Warned", players.names(), ": " + reason, players);
        return players.size();
    }

    private static NameAndId onePlayer(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Targets.Picked players = Targets.anyone(ctx, "player");
        if (players.size() != 1) {
            ctx.getSource().sendFailure(Messages.error("Name one player"));
            return null;
        }
        Targets.Target player = players.targets().getFirst();
        return new NameAndId(player.id(), player.name());
    }

    private static int warnings(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        NameAndId player = onePlayer(ctx);
        if (player == null) return 0;
        List<Warning> warnings = PlayerDataStore.get(player.id()).warnings();
        if (warnings.isEmpty()) {
            ctx.getSource().sendSuccess(() -> Messages.info("%s has no warnings", player.name()), false);
            return 0;
        }
        MutableComponent message = Messages.info("%s's warnings (%d):", player.name(), warnings.size());
        for (int i = 0; i < warnings.size(); i++) {
            Warning w = warnings.get(i);
            message.append("\n").append(Component.literal((i + 1) + ". " + w.reason()).withStyle(ChatFormatting.WHITE))
                    .append(Messages.info(" (%s, by %s) ", Durations.ago(w.at()), w.by()))
                    .append(Messages.button("Delete", "/delwarn " + player.name() + " " + (i + 1), ChatFormatting.RED));
        }
        ctx.getSource().sendSuccess(() -> message, false);
        return warnings.size();
    }

    private static int delWarn(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        NameAndId player = onePlayer(ctx);
        if (player == null) return 0;
        PlayerData data = PlayerDataStore.get(player.id());
        int number;
        try {
            number = Integer.parseInt(Args.getWord(ctx, "number"));
        } catch (NumberFormatException e) {
            number = -1;
        }
        if (number < 1 || number > data.warnings().size()) {
            ctx.getSource().sendFailure(data.warnings().isEmpty()
                    ? Messages.error("%s has no warnings", player.name())
                    : Messages.error("Pick a number from 1 to %d. /warnings %s lists them", data.warnings().size(), player.name()));
            return 0;
        }
        Warning removed = data.warnings().remove(number - 1);
        PlayerDataStore.save(player.id());
        ctx.getSource().sendSuccess(() -> Messages.success("Deleted %s's warning: %s", player.name(), removed.reason()), true);
        return 1;
    }

    private static int freeze(CommandContext<CommandSourceStack> ctx, boolean frozen) throws CommandSyntaxException {
        Targets.Picked players = Targets.online(ctx, "players");
        boolean one = players.size() == 1;
        List<String> changed = new ArrayList<>();
        for (ServerPlayer player : players.players()) {
            if (Freeze.isFrozen(player) == frozen) {
                if (one) ctx.getSource().sendFailure(Messages.error(frozen ? "%s is already frozen" : "%s isn't frozen",
                        player.getName().getString()));
                continue;
            }
            PlayerActions.setFrozen(ctx.getSource(), player, frozen, one);
            changed.add(player.getName().getString());
        }
        if (!one) {
            if (changed.isEmpty()) throw Targets.error(frozen ? "They're all frozen already" : "None of them are frozen");
            Report.done(ctx.getSource(), frozen ? "Froze" : "Unfroze", changed, "", players);
        }
        return changed.size();
    }

    private static int whois(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        NameAndId player = onePlayer(ctx);
        if (player == null) return 0;
        Component info = describe(ctx.getSource().getServer(), player.id(), player.name());
        ctx.getSource().sendSuccess(() -> info, false);
        return 1;
    }

    /** Everything an operator might want to know about a player, online or not. Also used by /admin. */
    public static Component describe(MinecraftServer server, UUID id, String name) {
        PlayerData data = PlayerDataStore.get(id);
        ServerPlayer player = online(server, id);
        MutableComponent out = Component.literal(name).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD);
        out.append(Messages.info(player != null ? "  online" : "  offline"));
        line(out, "UUID", id.toString());
        if (player != null) {
            line(out, "Health", "%.1f / %.1f, food %d".formatted(player.getHealth(), player.getMaxHealth(),
                    player.getFoodData().getFoodLevel()));
            line(out, "Game mode", player.gameMode.getGameModeForPlayer().getName());
            line(out, "Location", "%s %d, %d, %d".formatted(player.level().dimension().location(),
                    player.getBlockX(), player.getBlockY(), player.getBlockZ()));
            line(out, "Ping", player.connection.latency() + " ms");
            line(out, "Address", player.getIpAddress());
            line(out, "Play time", Durations.format(player.getStats().getValue(Stats.CUSTOM.get(Stats.PLAY_TIME)) * 50L));
            String flags = PlayerActions.flags(player);
            if (!flags.isEmpty()) line(out, "Status", flags);
        } else {
            if (data.lastSeen() > 0) line(out, "Last seen", Durations.ago(data.lastSeen()));
            if (data.lastLocation() != null) line(out, "Last location", data.lastLocation().describe());
        }
        if (data.firstJoined() > 0) line(out, "First joined", Durations.ago(data.firstJoined()));
        if (data.nick() != null && !data.nick().isBlank()) {
            out.append("\n").append(Messages.info("Nickname: ")).append(net.wbmjunior.serverutilitycommands.player.Colors.parse(data.nick()));
        }
        line(out, "Chat", PlayerActions.muteStatus(id));
        line(out, "Warnings", String.valueOf(data.warnings().size()));
        line(out, "Operator", server.getPlayerList().isOp(new GameProfile(id, name)) ? "yes" : "no");
        if (server.getPlayerList().getBans().isBanned(new GameProfile(id, name))) line(out, "Banned", "yes");
        return out;
    }

    private static void line(MutableComponent out, String label, String value) {
        out.append("\n").append(Messages.info(label + ": ")).append(Component.literal(value).withStyle(ChatFormatting.WHITE));
    }

    private static int seen(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        NameAndId player = onePlayer(ctx);
        if (player == null) return 0;
        MinecraftServer server = ctx.getSource().getServer();
        if (online(server, player.id()) != null) {
            ctx.getSource().sendSuccess(() -> Messages.info("%s is online now", player.name()), false);
            return 1;
        }
        long lastSeen = PlayerDataStore.get(player.id()).lastSeen();
        ctx.getSource().sendSuccess(() -> lastSeen > 0
                ? Messages.info("%s was last online %s", player.name(), Durations.ago(lastSeen))
                : Messages.info("%s hasn't played since Server Utility Commands was installed", player.name()), false);
        return 1;
    }
}
