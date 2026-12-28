package net.wbmjunior.serverutilitycommands.teleport;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.wbmjunior.serverutilitycommands.data.PlayerDataStore;
import net.wbmjunior.serverutilitycommands.data.StoredLocation;
import net.wbmjunior.serverutilitycommands.util.Messages;

import java.util.Set;

public final class Teleports {
    private Teleports() {}

    /** Teleports the player and remembers where they were, for /back. */
    public static boolean teleport(ServerPlayer player, ServerLevel level, double x, double y, double z, float yaw, float pitch) {
        StoredLocation from = StoredLocation.of(player);
        boolean moved = player.teleportTo(level, x, y, z, Set.of(), yaw, pitch)
                // 1.21.1 says yes even when another mod stopped the change of dimension.
                && player.level() == level;
        if (moved) {
            // The game counts a fall on through a teleport, and /home from a long fall would kill on arrival.
            player.resetFallDistance();
            PlayerDataStore.get(player.getUUID()).setBack(from);
            PlayerDataStore.save(player.getUUID());
        }
        return moved;
    }

    public static boolean teleport(ServerPlayer player, ServerPlayer destination) {
        return teleport(player, destination.serverLevel(), destination.getX(), destination.getY(), destination.getZ(),
                destination.getYRot(), destination.getXRot());
    }

    /**
     * Teleports the player to a saved location and reports failures to the command source.
     * @param what what the location is, for messages, like "Home base" or "Warp shop"
     */
    public static boolean teleport(CommandSourceStack source, ServerPlayer player, StoredLocation location, String what) {
        ServerLevel level = location.level(source.getServer());
        if (level == null) {
            source.sendFailure(Messages.error("%s is in a dimension that no longer exists (%s)", what, location.dimension()));
            return false;
        }
        if (!teleport(player, level, location.x(), location.y(), location.z(), location.yaw(), location.pitch())) {
            source.sendFailure(Messages.error("Couldn't teleport you to %s", what.toLowerCase(java.util.Locale.ROOT)));
            return false;
        }
        return true;
    }
}
