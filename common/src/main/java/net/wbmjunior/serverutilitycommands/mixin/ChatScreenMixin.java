package net.wbmjunior.serverutilitycommands.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.wbmjunior.serverutilitycommands.chatmenu.ChatMenuClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Client side only. Right-clicking a player's message in the open chat shows the chat menu, for admins
 * on a server that also runs this mod. Nothing here is required: if a game version moves these, the
 * menu just doesn't appear.
 */
@Mixin(ChatScreen.class)
public abstract class ChatScreenMixin {
    @Shadow
    protected EditBox input;

    @Inject(method = "render", at = @At("TAIL"), require = 0)
    private void serverutilitycommands$drawMenu(CallbackInfo ci, @Local(argsOnly = true) GuiGraphics graphics) {
        ChatMenuClient.draw(graphics);
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true, require = 0)
    private void serverutilitycommands$click(double x, double y, int button, CallbackInfoReturnable<Boolean> cir) {
        if (ChatMenuClient.click(x, y, button == InputConstants.MOUSE_BUTTON_RIGHT, input)) cir.setReturnValue(true);
    }

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true, require = 0)
    private void serverutilitycommands$key(int key, int scancode, int modifiers, CallbackInfoReturnable<Boolean> cir) {
        if (ChatMenuClient.key(key)) cir.setReturnValue(true);
    }

    @Inject(method = "removed", at = @At("HEAD"), require = 0)
    private void serverutilitycommands$closed(CallbackInfo ci) {
        ChatMenuClient.close();
    }
}
