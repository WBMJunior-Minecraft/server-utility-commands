package net.wbmjunior.serverutilitycommands.mixin;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.wbmjunior.serverutilitycommands.moderation.PlayerActions;
import net.wbmjunior.serverutilitycommands.moderation.Vanish;
import net.wbmjunior.serverutilitycommands.player.DisplayNames;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerPlayer.class)
public abstract class ServerPlayerMixin {
    /** Vanished players aren't sent to players who shouldn't see them. */
    @Inject(method = "broadcastToPlayer", at = @At("HEAD"), cancellable = true)
    private void serverutilitycommands$hideVanished(ServerPlayer viewer, CallbackInfoReturnable<Boolean> cir) {
        if (Vanish.isHiddenFrom((ServerPlayer) (Object) this, viewer)) cir.setReturnValue(false);
    }

    /** Nicknames and the [AFK] tag in the tab list. */
    @Inject(method = "getTabListDisplayName", at = @At("HEAD"), cancellable = true)
    private void serverutilitycommands$tabName(CallbackInfoReturnable<Component> cir) {
        Component name = DisplayNames.tabName((ServerPlayer) (Object) this);
        if (name != null) cir.setReturnValue(name);
    }

    /** Respawning (and coming back from the End) makes a new player that only keeps what the game mode gives. */
    @Inject(method = "restoreFrom", at = @At("TAIL"))
    private void serverutilitycommands$keepTogglesOnRespawn(ServerPlayer old, boolean keepEverything, CallbackInfo ci) {
        PlayerActions.restoreToggles((ServerPlayer) (Object) this);
    }

    /** Changing game mode resets flight and god mode to what the new mode gives. */
    @Inject(method = "setGameMode", at = @At("RETURN"))
    private void serverutilitycommands$keepTogglesOnModeChange(GameType mode, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ()) PlayerActions.restoreToggles((ServerPlayer) (Object) this);
    }
}
