package net.wbmjunior.serverutilitycommands.moderation;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.wbmjunior.serverutilitycommands.data.PlayerData;
import net.wbmjunior.serverutilitycommands.data.PlayerDataStore;
import net.wbmjunior.serverutilitycommands.data.StoredLocation;

import java.util.Set;

/**
 * A frozen player is held in place: if they move, they're put back. Freezing is saved, so it lasts
 * through log-outs until an operator unfreezes them.
 */
public final class Freeze {
    private static final double LEEWAY_SQ = 0.5 * 0.5;

    private Freeze() {}

    public static boolean isFrozen(ServerPlayer player) {
        return PlayerDataStore.get(player.getUUID()).frozenAt() != null;
    }

    public static void setFrozen(ServerPlayer player, boolean frozen) {
        PlayerData data = PlayerDataStore.get(player.getUUID());
        data.setFrozenAt(frozen ? StoredLocation.of(player) : null);
        PlayerDataStore.save(player.getUUID());
        if (frozen) {
            player.getAbilities().flying = false;
            player.onUpdateAbilities();
        } else {
            PlayerActions.keepInTheAir(player);
        }
        player.resetFallDistance();
    }

    /** Puts frozen players back where they were frozen. Runs every tick. */
    public static void tick(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            StoredLocation at = PlayerDataStore.get(player.getUUID()).frozenAt();
            if (at == null) continue;
            ServerLevel level = at.level(server);
            if (level == null) continue;
            boolean sameLevel = player.level() == level;
            if (!sameLevel || player.distanceToSqr(at.x(), at.y(), at.z()) > LEEWAY_SQ) {
                // Keep where they're looking, so the freeze doesn't fight their mouse.
                player.teleportTo(level, at.x(), at.y(), at.z(), Set.of(), player.getYRot(), player.getXRot(), false);
                player.setDeltaMovement(0, 0, 0);
                // Being held in the air isn't a fall, or they'd die of it on landing.
                player.resetFallDistance();
            }
        }
    }
}
