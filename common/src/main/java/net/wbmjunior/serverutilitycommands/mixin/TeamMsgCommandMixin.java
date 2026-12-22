package net.wbmjunior.serverutilitycommands.mixin;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.PlayerChatMessage;
import net.minecraft.server.commands.TeamMsgCommand;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.scores.PlayerTeam;
import net.wbmjunior.serverutilitycommands.moderation.Mutes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/** Blocks /teammsg and /tm from muted players. The game sends team messages straight to each member. */
@Mixin(TeamMsgCommand.class)
public abstract class TeamMsgCommandMixin {
    @Inject(method = "sendMessage", at = @At("HEAD"), cancellable = true)
    private static void serverutilitycommands$mute(CommandSourceStack source, Entity entity, PlayerTeam team,
                                                   List<ServerPlayer> receivers, PlayerChatMessage message, CallbackInfo ci) {
        ServerPlayer sender = source.getPlayer();
        if (sender != null && Mutes.blockIfMuted(sender)) ci.cancel();
    }
}
