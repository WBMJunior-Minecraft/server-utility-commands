package net.wbmjunior.serverutilitycommands.mixin;

import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.world.level.chunk.storage.EntityStorage;
import net.minecraft.world.level.chunk.storage.SimpleRegionStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * World Prune reads, removes and restores a chunk's saved entities through the game's own storage.
 * The game remembers chunks it knows have no entities; a restored chunk has to leave that list.
 */
@Mixin(EntityStorage.class)
public interface EntityStorageAccessor {
    @Accessor("simpleRegionStorage")
    SimpleRegionStorage serverutilitycommands$getSimpleRegionStorage();

    @Accessor("emptyChunks")
    LongSet serverutilitycommands$getEmptyChunks();
}
