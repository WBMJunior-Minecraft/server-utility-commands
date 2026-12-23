package net.wbmjunior.serverutilitycommands.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.ChatListener;
import net.minecraft.client.multiplayer.chat.GuiMessageTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MessageSignature;
import net.minecraft.network.chat.PlayerChatMessage;
import net.wbmjunior.serverutilitycommands.chatmenu.ChatMenuClient;
import net.wbmjunior.serverutilitycommands.moderation.StandInKeys;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.function.BooleanSupplier;

/**
 * Client side only. A player chat message that arrives without a signature gets the same stand-in
 * signature the server works out for it, so a staff member's delete on the server can remove it here
 * too. Messages with a real signature keep it; the game already handles deleting those. Either way the
 * sender is noted for the right-click chat menu. Nothing
 * here is required, so if a future game version moves these calls, players lose only this extra.
 */
@Mixin(ChatListener.class)
public abstract class ChatListenerMixin {
    @WrapOperation(method = "showMessageToPlayer", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/ChatComponent;addPlayerMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/multiplayer/chat/GuiMessageTag;)V"), require = 0)
    private void serverutilitycommands$standInSignature(ChatComponent chat, Component content, MessageSignature signature, GuiMessageTag tag,
                                                       Operation<Void> original, @Local(argsOnly = true) PlayerChatMessage message) {
        original.call(chat, content, standIn(signature, message), tag);
    }

    @WrapOperation(method = "handlePlayerChatMessage", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/chat/ChatListener;handleMessage(Lnet/minecraft/network/chat/MessageSignature;Ljava/util/function/BooleanSupplier;)V"), require = 0)
    private void serverutilitycommands$standInWhileDelayed(ChatListener listener, MessageSignature signature, BooleanSupplier show,
                                                          Operation<Void> original, @Local(argsOnly = true) PlayerChatMessage message) {
        original.call(listener, standIn(signature, message), show);
    }

    private static MessageSignature standIn(MessageSignature signature, PlayerChatMessage message) {
        if (message.isSystem()) return signature;
        MessageSignature key = signature != null ? signature : StandInKeys.keyOf(message);
        // Who sent it, so the chat menu can name them when the message is right-clicked.
        ChatMenuClient.remember(key, message.sender());
        return key;
    }
}
