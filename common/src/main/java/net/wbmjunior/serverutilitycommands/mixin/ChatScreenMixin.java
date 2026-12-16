package net.wbmjunior.serverutilitycommands.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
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

    @Inject(method = "extractRenderState", at = @At("TAIL"), require = 0)
    private void serverutilitycommands$drawMenu(CallbackInfo ci, @Local(argsOnly = true) GuiGraphicsExtractor graphics) {
        ChatMenuClient.draw(graphics);
    }

    // The button numbers changed in 26.3 (right was 1, now 3), and the constant follows the version
    // each jar is built for.
    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true, require = 0)
    private void serverutilitycommands$click(MouseButtonEvent event, boolean doubleClick, CallbackInfoReturnable<Boolean> cir) {
        if (ChatMenuClient.click(event.x(), event.y(), event.button() == InputConstants.MOUSE_BUTTON_RIGHT, input)) cir.setReturnValue(true);
    }

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true, require = 0)
    private void serverutilitycommands$key(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
        if (ChatMenuClient.key(event.key())) cir.setReturnValue(true);
    }

    @Inject(method = "removed", at = @At("HEAD"), require = 0)
    private void serverutilitycommands$closed(CallbackInfo ci) {
        ChatMenuClient.close();
    }
}
