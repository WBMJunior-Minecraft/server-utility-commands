package net.wbmjunior.serverutilitycommands.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.network.protocol.game.ServerboundCommandSuggestionPacket;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.PlayerChatMessage;
import net.wbmjunior.serverutilitycommands.moderation.ChatLog;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.server.players.PlayerList;
import net.wbmjunior.serverutilitycommands.moderation.Vanish;
import net.wbmjunior.serverutilitycommands.server.Maintenance;
import net.wbmjunior.serverutilitycommands.util.Perms;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A vanished player already "left" when they vanished, so their real leave message is skipped. Commands a
 * player types are read as that player, so this mod's permission nodes can ask a permissions mod. Every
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

    // parseCommand returns ParseResults before 26.4 and ParseBox.Result from 26.4, so it can't be wrapped
    // with one handler; it doesn't throw, so marking its start and end is enough.
    @Inject(method = "parseCommand", at = @At("HEAD"))
    private void serverutilitycommands$startReading(String command, CallbackInfoReturnable<?> cir) {
        Perms.startReading(player.createCommandSourceStack());
    }

    @Inject(method = "parseCommand", at = @At("RETURN"))
    private void serverutilitycommands$doneReading(String command, CallbackInfoReturnable<?> cir) {
        Perms.doneReading();
    }

    @WrapMethod(method = "handleCustomCommandSuggestions")
    private void serverutilitycommands$suggestAs(ServerboundCommandSuggestionPacket packet, Operation<Void> original) {
        Perms.startReading(player.createCommandSourceStack());
        try {
            original.call(packet);
        } finally {
            Perms.doneReading();
        }
    }

    @Inject(method = "sendPlayerChatMessage", at = @At("HEAD"))
    private void serverutilitycommands$logChat(PlayerChatMessage message, ChatType.Bound type, CallbackInfo ci) {
        ChatLog.record(player, message, type);
    }
}
