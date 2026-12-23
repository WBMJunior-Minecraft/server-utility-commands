package net.wbmjunior.serverutilitycommands.mixin;

import net.minecraft.commands.Commands;
import net.minecraft.server.level.ServerPlayer;
import net.wbmjunior.serverutilitycommands.chatmenu.ChatMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The command list sent to a player's client hides the commands they can't use. The chat menu actions go
 * out with it, judged the same way.
 */
@Mixin(Commands.class)
public abstract class CommandsMixin {
    @Inject(method = "sendCommands(Lnet/minecraft/server/level/ServerPlayer;)V", at = @At("TAIL"))
    private void serverutilitycommands$sendChatMenu(ServerPlayer player, CallbackInfo ci) {
        ChatMenu.send(player);
    }
}
