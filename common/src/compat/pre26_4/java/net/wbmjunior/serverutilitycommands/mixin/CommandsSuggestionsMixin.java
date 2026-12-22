package net.wbmjunior.serverutilitycommands.mixin;

import net.minecraft.commands.Commands;
import net.minecraft.server.level.ServerPlayer;
import net.wbmjunior.serverutilitycommands.group.PlayerListSuggestions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 26.1 to 26.3: the command tree is sent from the live command list, after every mod has registered its
 * commands, so player arguments are marked to ask the server for completion just before it goes out.
 * Arguments already marked are skipped, so this is cheap after the first time.
 */
@Mixin(Commands.class)
public abstract class CommandsSuggestionsMixin {
    @Inject(method = "sendCommands", at = @At("HEAD"))
    private void serverutilitycommands$groupCompletion(ServerPlayer player, CallbackInfo ci) {
        PlayerListSuggestions.install(((Commands) (Object) this).getDispatcher());
    }
}
