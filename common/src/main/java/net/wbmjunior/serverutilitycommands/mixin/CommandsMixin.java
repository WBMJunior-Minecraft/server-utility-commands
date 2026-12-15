package net.wbmjunior.serverutilitycommands.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.level.ServerPlayer;
import net.wbmjunior.serverutilitycommands.chatmenu.ChatMenu;
import net.wbmjunior.serverutilitycommands.util.Perms;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Notes whose command the game is reading, so this mod's permission nodes can ask a permissions mod
 * about that player. From 26.4 the game reads commands with a context that only holds the op level.
 */
@Mixin(Commands.class)
public abstract class CommandsMixin {
    @WrapMethod(method = "performPrefixedCommand(Lnet/minecraft/commands/CommandSourceStack;Ljava/lang/String;)V")
    private void serverutilitycommands$readAs(CommandSourceStack source, String command, Operation<Void> original) {
        Perms.startReading(source);
        try {
            original.call(source, command);
        } finally {
            Perms.doneReading();
        }
    }

    /**
     * The command list sent to a player's client, which hides the commands they can't use. The chat menu
     * actions go out with it, judged the same way.
     */
    @WrapMethod(method = "sendCommands(Lnet/minecraft/server/level/ServerPlayer;)V")
    private void serverutilitycommands$sendAs(ServerPlayer player, Operation<Void> original) {
        Perms.startReading(player.createCommandSourceStack());
        try {
            original.call(player);
            ChatMenu.send(player);
        } finally {
            Perms.doneReading();
        }
    }
}
