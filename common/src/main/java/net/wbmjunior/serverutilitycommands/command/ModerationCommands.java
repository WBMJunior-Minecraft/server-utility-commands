package net.wbmjunior.serverutilitycommands.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.level.ServerPlayer;
import net.wbmjunior.serverutilitycommands.config.Config;
import net.wbmjunior.serverutilitycommands.data.PlayerData;
import net.wbmjunior.serverutilitycommands.data.PlayerDataStore;
import net.wbmjunior.serverutilitycommands.moderation.Vanish;
import net.wbmjunior.serverutilitycommands.util.Messages;
import net.wbmjunior.serverutilitycommands.util.Perms;

/** /vanish and /socialspy, for operators. */
public final class ModerationCommands {
    private ModerationCommands() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("vanish").requires(Perms.require(Perms.VANISH)).executes(ModerationCommands::vanish));
        dispatcher.register(Commands.literal("v").requires(Perms.require(Perms.VANISH)).executes(ModerationCommands::vanish));
        dispatcher.register(Commands.literal("socialspy").requires(Perms.require(Perms.SOCIAL_SPY)).executes(ModerationCommands::socialSpy));
    }

    private static int vanish(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        boolean vanish = !Vanish.isVanished(player);
        Vanish.setVanished(player, vanish);
        ctx.getSource().sendSuccess(() -> vanish
                ? Messages.success("You vanished. Players who aren't operators can't see you, and they saw you leave. "
                        + (Config.get().vanish.lastsThroughLogout ? "You stay vanished if you log out and come back" : "Vanish ends when you log out"))
                : Messages.success("You're visible again, and players saw you join"), true);
        return 1;
    }

    private static int socialSpy(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        PlayerData data = PlayerDataStore.get(player.getUUID());
        data.setSocialSpy(!data.socialSpy());
        PlayerDataStore.save(player.getUUID());
        ctx.getSource().sendSuccess(() -> data.socialSpy()
                ? Messages.success("Social spy on: you'll see a copy of every /msg between other players")
                : Messages.success("Social spy off"), true);
        return 1;
    }
}
