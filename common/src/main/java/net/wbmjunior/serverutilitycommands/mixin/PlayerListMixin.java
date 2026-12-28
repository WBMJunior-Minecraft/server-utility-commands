package net.wbmjunior.serverutilitycommands.mixin;

import com.mojang.authlib.GameProfile;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.network.CommonListenerCookie;
import net.wbmjunior.serverutilitycommands.moderation.Vanish;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.PlayerChatMessage;
import net.minecraft.server.level.ServerPlayer;
import net.wbmjunior.serverutilitycommands.compat.NameAndId;
import net.minecraft.server.players.PlayerList;
import net.wbmjunior.serverutilitycommands.server.Maintenance;
import net.wbmjunior.serverutilitycommands.moderation.PlayerActions;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import java.net.SocketAddress;
import java.util.function.Function;
import net.wbmjunior.serverutilitycommands.moderation.Mutes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Stops muted players' chat messages, and their /me and /say, from reaching anyone. Also lets a player who
 * logged out vanished come back in vanished, with no join message and no tab list entry for those who
 * can't see vanished players. Maintenance mode's login check is here too.
 */
@Mixin(PlayerList.class)
public abstract class PlayerListMixin {
    @Shadow
    public abstract net.minecraft.server.MinecraftServer getServer();

    /** Maintenance mode turns away players who aren't staff or on its allow list, after the game's own checks. */
    @Inject(method = "canPlayerLogin", at = @At("RETURN"), cancellable = true)
    private void serverutilitycommands$maintenance(SocketAddress address, GameProfile profile, CallbackInfoReturnable<Component> cir) {
        if (cir.getReturnValue() != null) return;
        Component refused = Maintenance.checkLogin(getServer(), new NameAndId(profile));
        if (refused != null) cir.setReturnValue(refused);
    }

    @Inject(method = "broadcastChatMessage(Lnet/minecraft/network/chat/PlayerChatMessage;Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/network/chat/ChatType$Bound;)V",
            at = @At("HEAD"), cancellable = true)
    private void serverutilitycommands$muteChat(PlayerChatMessage message, ServerPlayer sender, ChatType.Bound type, CallbackInfo ci) {
        if (sender != null && Mutes.blockIfMuted(sender)) ci.cancel();
    }

    @Inject(method = "broadcastChatMessage(Lnet/minecraft/network/chat/PlayerChatMessage;Lnet/minecraft/commands/CommandSourceStack;Lnet/minecraft/network/chat/ChatType$Bound;)V",
            at = @At("HEAD"), cancellable = true)
    private void serverutilitycommands$muteCommandChat(PlayerChatMessage message, CommandSourceStack source, ChatType.Bound type, CallbackInfo ci) {
        ServerPlayer sender = source.getPlayer();
        if (sender != null && Mutes.blockIfMuted(sender)) ci.cancel();
    }

    @Inject(method = "placeNewPlayer", at = @At("HEAD"))
    private void serverutilitycommands$restoreVanish(Connection connection, ServerPlayer player, CommonListenerCookie cookie, CallbackInfo ci) {
        Maintenance.beforeJoin(player);
        Vanish.beforeJoin(player);
    }

    @Inject(method = "placeNewPlayer", at = @At("TAIL"))
    private void serverutilitycommands$afterJoin(Connection connection, ServerPlayer player, CommonListenerCookie cookie, CallbackInfo ci) {
        Vanish.onJoin(player);
        Maintenance.afterJoin(player);
    }

    @WrapWithCondition(method = "placeNewPlayer", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/players/PlayerList;broadcastSystemMessage(Lnet/minecraft/network/chat/Component;Z)V"))
    private boolean serverutilitycommands$hideJoinMessage(PlayerList playerList, Component message, boolean overlay,
                                                         @Local(argsOnly = true) ServerPlayer player) {
        return !Vanish.isVanished(player) && !Maintenance.isTurnedAway(player);
    }

    @WrapOperation(method = "placeNewPlayer", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/players/PlayerList;broadcastAll(Lnet/minecraft/network/protocol/Packet;)V"))
    private void serverutilitycommands$hideJoinTabEntry(PlayerList playerList, Packet<?> packet, Operation<Void> original,
                                                       @Local(argsOnly = true) ServerPlayer player) {
        if (Maintenance.isTurnedAway(player)) {
            // Sent home in a moment, so nobody else needs to see them in the tab list.
            player.connection.send(packet);
            return;
        }
        if (!Vanish.isVanished(player)) {
            original.call(playerList, packet);
            return;
        }
        for (ServerPlayer viewer : playerList.getPlayers()) {
            if (!Vanish.isHiddenFrom(player, viewer)) viewer.connection.send(packet);
        }
    }

    /** A vanished player's death or advancement is only announced to those who can see them. */
    @ModifyVariable(method = "broadcastSystemMessage(Lnet/minecraft/network/chat/Component;Ljava/util/function/Function;Z)V",
            at = @At("HEAD"), argsOnly = true)
    private Function<ServerPlayer, Component> serverutilitycommands$quietAboutVanished(Function<ServerPlayer, Component> messages) {
        return Vanish.onlyForThoseWhoSee(messages);
    }

    /**
     * The game tells the client about the new player's abilities before it sends the respawn itself, and the
     * client starts the new player with only what the game mode gives. So flight and god mode from /fly and
     * /god are sent again once the respawn has gone out, or the client would think it can't fly.
     */
    @Inject(method = "respawn", at = @At("RETURN"))
    private void serverutilitycommands$resendToggles(ServerPlayer old, boolean keepAll, Entity.RemovalReason reason,
                                                     CallbackInfoReturnable<ServerPlayer> cir) {
        PlayerActions.resendToggles(cir.getReturnValue());
    }
}
