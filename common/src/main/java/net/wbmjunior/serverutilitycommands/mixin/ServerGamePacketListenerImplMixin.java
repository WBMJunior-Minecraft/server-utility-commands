package net.wbmjunior.serverutilitycommands.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.PlayerChatMessage;
import net.wbmjunior.serverutilitycommands.moderation.ChatLog;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.server.players.PlayerList;
import net.wbmjunior.serverutilitycommands.moderation.Vanish;
import net.wbmjunior.serverutilitycommands.server.Maintenance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A vanished player already "left" when they vanished, so their real leave message is skipped. Every
 * player chat message sent to this player is noted in the chat log, so staff can delete it later.
 */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ServerGamePacketListenerImplMixin {
    @Shadow
    public ServerPlayer player;

    @WrapWithCondition(method = "removePlayerFromWorld", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/players/PlayerList;broadcastSystemMessage(Lnet/minecraft/network/chat/Component;Z)V"))
    private boolean serverutilitycommands$hideLeaveMessage(PlayerList playerList, Component message, boolean overlay) {
        return !Vanish.isVanished(player) && !Maintenance.isTurnedAway(player);
    }

    @Inject(method = "removePlayerFromWorld", at = @At("TAIL"))
    private void serverutilitycommands$endVanish(CallbackInfo ci) {
        Vanish.forget(player);
        Maintenance.forget(player);
    }

    @Inject(method = "sendPlayerChatMessage", at = @At("HEAD"))
    private void serverutilitycommands$logChat(PlayerChatMessage message, ChatType.Bound type, CallbackInfo ci) {
        ChatLog.record(player, message, type);
    }
}
