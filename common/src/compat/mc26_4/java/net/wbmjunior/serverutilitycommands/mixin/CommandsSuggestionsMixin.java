package net.wbmjunior.serverutilitycommands.mixin;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.wbmjunior.serverutilitycommands.group.PlayerListSuggestions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * 26.4 and later: the command tree sent to clients is copied once, when every command is registered,
 * so player arguments are marked to ask the server for completion just before that copy.
 */
@Mixin(Commands.class)
public abstract class CommandsSuggestionsMixin {
    @ModifyArg(method = "<init>", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/commands/SuggestionBox;fromFullTree(Lcom/mojang/brigadier/CommandDispatcher;)Lnet/minecraft/commands/SuggestionBox;"))
    private CommandDispatcher<CommandSourceStack> serverutilitycommands$groupCompletion(CommandDispatcher<CommandSourceStack> dispatcher) {
        PlayerListSuggestions.install(dispatcher);
        return dispatcher;
    }
}
