package net.wbmjunior.serverutilitycommands.mixin;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Lets World Prune find each dimension's folder of region files, and the self-test read the server list entry. */
@Mixin(MinecraftServer.class)
public interface MinecraftServerAccessor {
    @Accessor("storageSource")
    LevelStorageSource.LevelStorageAccess serverutilitycommands$getStorageSource();

    @Invoker("buildServerStatus")
    net.minecraft.network.protocol.status.ServerStatus serverutilitycommands$buildServerStatus();
}
