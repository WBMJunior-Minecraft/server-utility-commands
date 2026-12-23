package net.wbmjunior.serverutilitycommands.data;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/** A saved position. Stored as plain JSON, so it survives Minecraft updates. */
public record StoredLocation(String dimension, double x, double y, double z, float yaw, float pitch) {

    public static StoredLocation of(ServerPlayer player) {
        return new StoredLocation(
                player.level().dimension().location().toString(),
                player.getX(), player.getY(), player.getZ(),
                player.getYRot(), player.getXRot());
    }

    /** The level this location is in, or null if that dimension no longer exists. */
    public ServerLevel level(MinecraftServer server) {
        ResourceLocation id = ResourceLocation.tryParse(dimension);
        return id == null ? null : server.getLevel(ResourceKey.create(Registries.DIMENSION, id));
    }

    public String describe() {
        return "%d, %d, %d in %s".formatted((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z), dimension);
    }
}
