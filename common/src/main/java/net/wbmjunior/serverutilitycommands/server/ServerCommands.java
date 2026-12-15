package net.wbmjunior.serverutilitycommands.server;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.wbmjunior.serverutilitycommands.compat.Suggestions;
import net.wbmjunior.serverutilitycommands.config.Config;
import net.wbmjunior.serverutilitycommands.data.MaintenanceState;
import net.wbmjunior.serverutilitycommands.util.Args;
import net.wbmjunior.serverutilitycommands.util.Durations;
import net.wbmjunior.serverutilitycommands.util.Messages;
import net.wbmjunior.serverutilitycommands.util.Perms;

import java.util.List;
import java.util.Locale;
import java.util.OptionalLong;

/** /restart and /maintenance. */
public final class ServerCommands {
    static final long RESTART_NOW_MILLIS = 10_000L;
    private static final long MAX_RESTART_MILLIS = 7L * 24 * 3_600_000L;

    private static final SuggestionProvider<CommandSourceStack> WAITS = Suggestions.of((source, builder) -> {
        for (String wait : List.of("30s", "1m", "5m", "10m", "15m", "30m", "1h")) {
            if (wait.startsWith(builder.getRemaining())) builder.suggest(wait);
        }
        return builder.buildFuture();
    });

    private static final SuggestionProvider<CommandSourceStack> ONLINE = Suggestions.of((source, builder) -> {
        String typed = builder.getRemaining().toLowerCase(Locale.ROOT);
        for (ServerPlayer player : source.getServer().getPlayerList().getPlayers()) {
            String name = player.getName().getString();
            if (name.toLowerCase(Locale.ROOT).startsWith(typed) && !Maintenance.isAllowed(name)) builder.suggest(name);
        }
        return builder.buildFuture();
    });

    private static final SuggestionProvider<CommandSourceStack> ALLOWED = Suggestions.of((source, builder) -> {
        String typed = builder.getRemaining().toLowerCase(Locale.ROOT);
        for (String name : Maintenance.allowed()) {
            if (name.startsWith(typed)) builder.suggest(name);
        }
        return builder.buildFuture();
    });

    private ServerCommands() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        // Only there when something will start the server again; otherwise it would just stop it.
        dispatcher.register(Commands.literal("restart").requires(Perms.require(Perms.RESTART, Restarts::available))
                .executes(ServerCommands::restartStatus)
                .then(Commands.literal("in").then(Commands.argument("wait", Args.word()).suggests(WAITS)
                        .executes(ServerCommands::restartIn)))
                .then(Commands.literal("now").executes(ctx -> restart(ctx, RESTART_NOW_MILLIS)))
                .then(Commands.literal("cancel").executes(ServerCommands::restartCancel)));

        dispatcher.register(Commands.literal("maintenance").requires(Perms.require(Perms.MAINTENANCE))
                .executes(ServerCommands::maintenanceStatus)
                .then(Commands.literal("on")
                        .executes(ctx -> maintenanceOn(ctx, null))
                        .then(Commands.argument("reason", Args.greedy())
                                .executes(ctx -> maintenanceOn(ctx, Args.getWord(ctx, "reason")))))
                .then(Commands.literal("off").executes(ServerCommands::maintenanceOff))
                .then(Commands.literal("allow").then(Commands.argument("player", Args.word()).suggests(ONLINE)
                        .executes(ServerCommands::allow)))
                .then(Commands.literal("disallow").then(Commands.argument("player", Args.word()).suggests(ALLOWED)
                        .executes(ServerCommands::disallow)))
                .then(Commands.literal("allowed").executes(ServerCommands::listAllowed)));
    }

    // ---- /restart

    private static int restartStatus(CommandContext<CommandSourceStack> ctx) {
        Restarts.Next next = Restarts.next();
        if (next == null) {
            ctx.getSource().sendSuccess(() -> Messages.info("No restart is coming. Start one with /restart in 10m, or set times in the config's restarts section."), false);
            return 1;
        }
        MutableComponent line = Messages.info("%s. ", next.describe()).append(Messages.button("Cancel", "/restart cancel", ChatFormatting.RED));
        ctx.getSource().sendSuccess(() -> line, false);
        return 1;
    }

    private static int restartIn(CommandContext<CommandSourceStack> ctx) {
        String text = Args.getWord(ctx, "wait");
        OptionalLong millis = Durations.parseMillis(text);
        if (millis.isEmpty() || millis.getAsLong() <= 0) {
            ctx.getSource().sendFailure(Messages.error("\"%s\" isn't a wait I understand. Try 30s, 10m or 1h.", text));
            return 0;
        }
        if (millis.getAsLong() > MAX_RESTART_MILLIS) {
            ctx.getSource().sendFailure(Messages.error("That's more than a week away. For regular restarts, use the config's restarts section."));
            return 0;
        }
        return restart(ctx, millis.getAsLong());
    }

    private static int restart(CommandContext<CommandSourceStack> ctx, long millis) {
        CommandSourceStack source = ctx.getSource();
        Restarts.restartIn(source.getServer(), millis, source.getTextName());
        Restarts.Next next = Restarts.next();
        if (next != null && next.reason() != Restarts.Reason.ASKED) {
            source.sendSuccess(() -> Messages.info("A scheduled restart comes first: %s.", next.describe()), false);
        } else {
            source.sendSuccess(() -> Messages.success("The server restarts in %s. ", Durations.format(millis))
                    .append(Messages.button("Cancel", "/restart cancel", ChatFormatting.RED)), true);
        }
        return 1;
    }

    private static int restartCancel(CommandContext<CommandSourceStack> ctx) {
        Restarts.Next cancelled = Restarts.cancel(ctx.getSource().getServer());
        if (cancelled == null) {
            ctx.getSource().sendFailure(Messages.error("No restart is coming."));
            return 0;
        }
        String what = cancelled.reason() == Restarts.Reason.ASKED ? "The restart is cancelled." : "This scheduled restart is skipped; the next one still happens.";
        Restarts.Next next = Restarts.next();
        ctx.getSource().sendSuccess(() -> {
            MutableComponent line = Messages.success(what);
            if (next != null) line.append(Component.literal(" Next: " + next.describe() + ".").withStyle(ChatFormatting.GRAY));
            return line;
        }, true);
        return 1;
    }

    // ---- /maintenance

    private static int maintenanceStatus(CommandContext<CommandSourceStack> ctx) {
        MaintenanceState state = Maintenance.state();
        if (!state.on) {
            ctx.getSource().sendSuccess(() -> Messages.info("Maintenance mode is off. ")
                    .append(Messages.button("Turn on", "/maintenance on", ChatFormatting.GOLD)), false);
            return 1;
        }
        String since = state.since > 0 ? " for " + Durations.format(System.currentTimeMillis() - state.since) : "";
        String by = state.by == null ? "" : ", turned on by " + state.by;
        int allowed = state.allowed().size();
        ctx.getSource().sendSuccess(() -> Messages.info("Maintenance mode has been on%s%s. Players see: \"%s\". %s on the allow list. ",
                        since, by, Maintenance.reason(), allowed == 1 ? "1 player is" : allowed + " players are")
                .append(Messages.button("Turn off", "/maintenance off", ChatFormatting.GREEN)), false);
        return 1;
    }

    private static int maintenanceOn(CommandContext<CommandSourceStack> ctx, String reason) {
        CommandSourceStack source = ctx.getSource();
        boolean already = Maintenance.isOn();
        int kicked = Maintenance.turnOn(source.getServer(), reason, source.getTextName());
        String kickedText = kicked == 0 ? "" : kicked == 1 ? " 1 player was sent home." : " " + kicked + " players were sent home.";
        source.sendSuccess(() -> Messages.success("%s Only staff and the allow list can join. Players see: \"%s\".%s ",
                        already ? "Maintenance mode is still on, with the new message." : "Maintenance mode is on.", Maintenance.reason(), kickedText)
                .append(Messages.button("Turn off", "/maintenance off", ChatFormatting.GREEN)), true);
        return 1;
    }

    private static int maintenanceOff(CommandContext<CommandSourceStack> ctx) {
        if (!Maintenance.isOn()) {
            ctx.getSource().sendFailure(Messages.error("Maintenance mode is already off."));
            return 0;
        }
        Maintenance.turnOff(ctx.getSource().getServer());
        ctx.getSource().sendSuccess(() -> Messages.success("Maintenance mode is off. Everyone can join again."), true);
        return 1;
    }

    private static int allow(CommandContext<CommandSourceStack> ctx) {
        String name = Args.getWord(ctx, "player");
        if (!Maintenance.allow(name)) {
            ctx.getSource().sendFailure(Messages.error("%s is already on the maintenance allow list.", name));
            return 0;
        }
        ctx.getSource().sendSuccess(() -> Messages.success("%s can join during maintenance.", name), true);
        return 1;
    }

    private static int disallow(CommandContext<CommandSourceStack> ctx) {
        String name = Args.getWord(ctx, "player");
        if (!Maintenance.disallow(name)) {
            ctx.getSource().sendFailure(Messages.error("%s isn't on the maintenance allow list.", name));
            return 0;
        }
        ctx.getSource().sendSuccess(() -> Messages.success("%s is off the maintenance allow list.", name), true);
        return 1;
    }

    private static int listAllowed(CommandContext<CommandSourceStack> ctx) {
        List<String> names = Maintenance.allowed();
        if (names.isEmpty()) {
            ctx.getSource().sendSuccess(() -> Messages.info("Nobody is on the maintenance allow list. Staff can always join. Add someone with /maintenance allow <player>."), false);
        } else {
            ctx.getSource().sendSuccess(() -> Messages.info("Can join during maintenance, besides staff: %s.", String.join(", ", names)), false);
        }
        return 1;
    }

    /** Used by the admin page. */
    static String describeRestart() {
        Restarts.Next next = Restarts.next();
        return next == null ? "No restart is coming" : next.describe();
    }

    static boolean dailyConfigured() {
        return !Config.get().restarts.dailyAt.isEmpty() || Config.get().restarts.everyHours > 0;
    }
}
