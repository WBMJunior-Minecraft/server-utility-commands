package net.wbmjunior.serverutilitycommands.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.chat.PlayerChatMessage;
import net.minecraft.network.chat.SignedMessageValidator;
import net.wbmjunior.serverutilitycommands.moderation.StandInKeys;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Client side only. The game's check on a chat message from a player without chat signing rebuilds
 * the message with the time it arrived, so this notes the key of the message as the server sent it,
 * the one a staff member's delete names. Not required: without it, only that delete misses.
 */
@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerChatMixin {
    @WrapOperation(method = "handlePlayerChat", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/network/chat/SignedMessageValidator;updateAndValidate(Lnet/minecraft/network/chat/PlayerChatMessage;)Lnet/minecraft/network/chat/PlayerChatMessage;"),
            require = 0)
    private PlayerChatMessage serverutilitycommands$keepArrivedKey(SignedMessageValidator validator, PlayerChatMessage message,
                                                                   Operation<PlayerChatMessage> original) {
        PlayerChatMessage checked = original.call(validator, message);
        StandInKeys.checked(message, checked);
        return checked;
    }
}
