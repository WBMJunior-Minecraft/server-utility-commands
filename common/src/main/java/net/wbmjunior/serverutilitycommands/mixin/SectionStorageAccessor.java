package net.wbmjunior.serverutilitycommands.mixin;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.world.level.chunk.storage.SectionStorage;
import net.minecraft.world.level.chunk.storage.SimpleRegionStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Optional;

/**
 * Points of interest (beds, workstations, portals) are kept in memory once read. When World Prune
 * removes or restores a chunk, it drops that chunk's copy so the game reads the new state.
 */
@Mixin(SectionStorage.class)
public interface SectionStorageAccessor {
    @Accessor("simpleRegionStorage")
    SimpleRegionStorage serverutilitycommands$getSimpleRegionStorage();

    @Accessor("storage")
    Long2ObjectMap<Optional<?>> serverutilitycommands$getStorage();

    @Accessor("dirtyChunks")
    LongLinkedOpenHashSet serverutilitycommands$getDirtyChunks();

    @Accessor("loadedChunks")
    LongSet serverutilitycommands$getLoadedChunks();

    @Accessor("pendingLoads")
    Long2ObjectMap<?> serverutilitycommands$getPendingLoads();

    @Accessor("loadLock")
    Object serverutilitycommands$getLoadLock();
}
