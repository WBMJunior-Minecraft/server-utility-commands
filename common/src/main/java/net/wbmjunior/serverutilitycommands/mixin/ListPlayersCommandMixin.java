package net.wbmjunior.serverutilitycommands.mixin;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.commands.ListPlayersCommand;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.wbmjunior.serverutilitycommands.moderation.Vanish;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.List;
import java.util.function.Function;

/** /list leaves out vanished players for anyone who can't see them. */
@Mixin(ListPlayersCommand.class)
public abstract class ListPlayersCommandMixin {
    @Redirect(method = "format", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/players/PlayerList;getPlayers()Ljava/util/List;"))
    private static List<ServerPlayer> serverutilitycommands$hideVanished(PlayerList playerList, CommandSourceStack source,
                                                                        Function<ServerPlayer, Component> formatter) {
        return Vanish.visibleTo(playerList.getPlayers(), source);
    }
}
