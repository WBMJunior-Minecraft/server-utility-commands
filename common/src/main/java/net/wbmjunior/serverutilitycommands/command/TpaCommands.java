package net.wbmjunior.serverutilitycommands.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.wbmjunior.serverutilitycommands.teleport.Teleports;
import net.wbmjunior.serverutilitycommands.teleport.TpaRequests;
import net.wbmjunior.serverutilitycommands.util.Messages;
import net.wbmjunior.serverutilitycommands.util.Perms;

/** /tpa, /tpahere, /tpaccept [player], /tpdeny [player], /tpacancel */
public final class TpaCommands {
    private TpaCommands() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("tpa").requires(Perms.require(Perms.TPA))
                .then(Commands.argument("player", EntityArgument.player())
                        .executes(ctx -> request(ctx, false))));

        dispatcher.register(Commands.literal("tpahere").requires(Perms.require(Perms.TPA))
                .then(Commands.argument("player", EntityArgument.player())
                        .executes(ctx -> request(ctx, true))));

        dispatcher.register(Commands.literal("tpaccept").requires(Perms.require(Perms.TPA))
                .executes(ctx -> respond(ctx, null, true))
                .then(Commands.argument("player", EntityArgument.player())
                        .executes(ctx -> respond(ctx, EntityArgument.getPlayer(ctx, "player"), true))));

        dispatcher.register(Commands.literal("tpdeny").requires(Perms.require(Perms.TPA))
                .executes(ctx -> respond(ctx, null, false))
                .then(Commands.argument("player", EntityArgument.player())
                        .executes(ctx -> respond(ctx, EntityArgument.getPlayer(ctx, "player"), false))));

        dispatcher.register(Commands.literal("tpacancel").requires(Perms.require(Perms.TPA)).executes(TpaCommands::cancel));
    }

    private static int request(CommandContext<CommandSourceStack> ctx, boolean here) throws CommandSyntaxException {
        ServerPlayer requester = ctx.getSource().getPlayerOrException();
        ServerPlayer target = EntityArgument.getPlayer(ctx, "player");

        if (requester.getUUID().equals(target.getUUID())) {
            ctx.getSource().sendFailure(Messages.error("You can't send a teleport request to yourself"));
            return 0;
        }
        TpaRequests.Request existing = TpaRequests.outgoing(requester.getUUID());
        if (existing != null && existing.target().equals(target.getUUID())) {
            ctx.getSource().sendFailure(Messages.error("You already sent %s a request. Use /tpacancel to cancel it", name(target)));
            return 0;
        }

        // A new request replaces any older one this player sent to someone else.
        TpaRequests.add(ctx.getSource().getServer(), requester, target, here);

        String who = name(requester);
        target.sendSystemMessage(Messages.info(here
                        ? "%s wants you to teleport to them. "
                        : "%s wants to teleport to you. ", who)
                .append(Messages.button("Accept", "/tpaccept " + who, ChatFormatting.GREEN))
                .append(Component.literal(" "))
                .append(Messages.button("Deny", "/tpdeny " + who, ChatFormatting.RED)));
        ctx.getSource().sendSuccess(() -> Messages.success("Teleport request sent to %s. It expires in %d seconds",
                name(target), net.wbmjunior.serverutilitycommands.config.Config.get().teleportRequests.timeoutSeconds), false);
        return 1;
    }

    private static int respond(CommandContext<CommandSourceStack> ctx, ServerPlayer from, boolean accept) throws CommandSyntaxException {
        ServerPlayer target = ctx.getSource().getPlayerOrException();
        // Only requests sent to this player count; nobody can accept someone else's request.
        TpaRequests.Request request = TpaRequests.find(target.getUUID(), from == null ? null : from.getUUID());
        if (request == null) {
            ctx.getSource().sendFailure(from == null
                    ? Messages.error("You have no pending teleport requests")
                    : Messages.error("%s hasn't sent you a teleport request", name(from)));
            return 0;
        }
        TpaRequests.remove(request);

        MinecraftServer server = ctx.getSource().getServer();
        ServerPlayer requester = server.getPlayerList().getPlayer(request.requester());
        if (requester == null) {
            ctx.getSource().sendFailure(Messages.error("That player is no longer online"));
            return 0;
        }

        if (!accept) {
            requester.sendSystemMessage(Messages.error("%s denied your teleport request", name(target)));
            ctx.getSource().sendSuccess(() -> Messages.info("Denied the request from %s", name(requester)), false);
            return 1;
        }

        if (!(request.here() ? Teleports.teleport(target, requester) : Teleports.teleport(requester, target))) {
            requester.sendSystemMessage(Messages.error("%s accepted your teleport request, but the teleport didn't work", name(target)));
            ctx.getSource().sendFailure(Messages.error("The teleport didn't work"));
            return 0;
        }
        requester.sendSystemMessage(Messages.success("%s accepted your teleport request", name(target)));
        ctx.getSource().sendSuccess(() -> Messages.success("Accepted the request from %s", name(requester)), false);
        return 1;
    }

    private static int cancel(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer requester = ctx.getSource().getPlayerOrException();
        TpaRequests.Request request = TpaRequests.outgoing(requester.getUUID());
        if (request == null) {
            ctx.getSource().sendFailure(Messages.error("You have no outgoing teleport request"));
            return 0;
        }
        TpaRequests.remove(request);
        ServerPlayer target = ctx.getSource().getServer().getPlayerList().getPlayer(request.target());
        if (target != null) {
            target.sendSystemMessage(Messages.info("%s canceled their teleport request", name(requester)));
        }
        ctx.getSource().sendSuccess(() -> Messages.info("Canceled your teleport request"), false);
        return 1;
    }

    private static String name(ServerPlayer player) {
        return player.getName().getString();
    }
}
