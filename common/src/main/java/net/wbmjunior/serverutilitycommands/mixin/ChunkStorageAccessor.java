package net.wbmjunior.serverutilitycommands.mixin;

import net.minecraft.world.level.chunk.storage.ChunkStorage;
import net.minecraft.world.level.chunk.storage.IOWorker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** World Prune waits for the game to finish writing chunks; 1.21.1 only offers that on the worker itself. */
@Mixin(ChunkStorage.class)
public interface ChunkStorageAccessor {
    @Accessor("worker")
    IOWorker serverutilitycommands$getWorker();
}
