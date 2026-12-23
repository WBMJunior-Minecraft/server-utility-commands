package net.wbmjunior.serverutilitycommands.mixin;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.wbmjunior.serverutilitycommands.moderation.Vanish;
import net.wbmjunior.serverutilitycommands.server.Maintenance;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.List;

/**
 * The server list entry: vanished players aren't counted or named, and during maintenance it shows the
 * maintenance message. The message is only shown there, never written into server.properties.
 */
@Mixin(MinecraftServer.class)
public abstract class ServerStatusMixin {
    @Redirect(method = "buildPlayerStatus", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/players/PlayerList;getPlayers()Ljava/util/List;"))
    private List<ServerPlayer> serverutilitycommands$hideVanished(PlayerList playerList) {
        return Vanish.visibleTo(playerList.getPlayers(), null);
    }

    @Redirect(method = "buildServerStatus", at = @At(value = "FIELD", opcode = Opcodes.GETFIELD, target = "Lnet/minecraft/server/MinecraftServer;motd:Ljava/lang/String;"))
    private String serverutilitycommands$maintenanceMotd(MinecraftServer server) {
        return Maintenance.serverListMessage(server.getMotd());
    }
}
