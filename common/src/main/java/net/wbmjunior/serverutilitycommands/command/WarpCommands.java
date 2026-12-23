package net.wbmjunior.serverutilitycommands.command;

import com.mojang.brigadier.CommandDispatcher;
import net.wbmjunior.serverutilitycommands.util.Args;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.wbmjunior.serverutilitycommands.compat.Suggestions;
import net.wbmjunior.serverutilitycommands.data.ServerDataStore;
import net.wbmjunior.serverutilitycommands.data.StoredLocation;
import net.wbmjunior.serverutilitycommands.teleport.Teleports;
import net.wbmjunior.serverutilitycommands.util.Messages;
import net.wbmjunior.serverutilitycommands.util.Perms;

import java.util.Locale;
import java.util.Map;

/** /warp <name>, /warps for everyone; /setwarp <name> and /delwarp <name> for operators. */
public final class WarpCommands {
    public static final SuggestionProvider<CommandSourceStack> WARPS = Suggestions.of((source, builder) -> {
        String typed = builder.getRemaining().toLowerCase(Locale.ROOT);
        for (String name : ServerDataStore.get().warps().keySet()) {
            if (name.startsWith(typed)) builder.suggest(name);
        }
        return builder.buildFuture();
    });

    private WarpCommands() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("warp").requires(Perms.require(Perms.WARP))
                .executes(WarpCommands::list)
                .then(Commands.argument("warp", Args.word())
                        .suggests(WARPS)
                        .executes(WarpCommands::warp)));

        dispatcher.register(Commands.literal("warps").requires(Perms.require(Perms.WARP)).executes(WarpCommands::list));

        dispatcher.register(Commands.literal("setwarp").requires(Perms.require(Perms.MANAGE_WARPS))
                .then(Commands.argument("warp", Args.word())
                        .suggests(WARPS)
                        .executes(WarpCommands::setWarp)));

        dispatcher.register(Commands.literal("delwarp").requires(Perms.require(Perms.MANAGE_WARPS))
                .then(Commands.argument("warp", Args.word())
                        .suggests(WARPS)
                        .executes(WarpCommands::delWarp)));
    }

    private static String name(CommandContext<CommandSourceStack> ctx) {
        return Args.getWord(ctx, "warp").toLowerCase(Locale.ROOT);
    }

    private static int warp(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        String name = name(ctx);
        StoredLocation warp = ServerDataStore.get().warps().get(name);
        if (warp == null) {
            ctx.getSource().sendFailure(Messages.error("There's no warp called %s. Use /warps to see them all", name));
            return 0;
        }
        if (!Teleports.teleport(ctx.getSource(), player, warp, "Warp " + name)) return 0;
        ctx.getSource().sendSuccess(() -> Messages.success("Warped to %s", name), false);
        return 1;
    }

    private static int list(CommandContext<CommandSourceStack> ctx) {
        Map<String, StoredLocation> warps = ServerDataStore.get().warps();
        if (warps.isEmpty()) {
            ctx.getSource().sendFailure(Messages.error(Perms.has(ctx.getSource(), Perms.MANAGE_WARPS)
                    ? "There are no warps yet. Create one with /setwarp <name>"
                    : "There are no warps yet"));
            return 0;
        }
        MutableComponent line = Messages.info("Warps (%d): ", warps.size());
        boolean first = true;
        for (String name : warps.keySet()) {
            if (!first) line.append(Component.literal(", ").withStyle(ChatFormatting.GRAY));
            line.append(Messages.button(name, "/warp " + name, ChatFormatting.AQUA));
            first = false;
        }
        ctx.getSource().sendSuccess(() -> line, false);
        return warps.size();
    }

    private static int setWarp(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        String name = name(ctx);
        boolean replaced = ServerDataStore.get().warps().put(name, StoredLocation.of(player)) != null;
        ServerDataStore.save();
        ctx.getSource().sendSuccess(() -> Messages.success(replaced ? "Moved warp %s here" : "Created warp %s", name), true);
        return 1;
    }

    private static int delWarp(CommandContext<CommandSourceStack> ctx) {
        String name = name(ctx);
        if (ServerDataStore.get().warps().remove(name) == null) {
            ctx.getSource().sendFailure(Messages.error("There's no warp called %s", name));
            return 0;
        }
        ServerDataStore.save();
        ctx.getSource().sendSuccess(() -> Messages.success("Deleted warp %s", name), true);
        return 1;
    }
}
