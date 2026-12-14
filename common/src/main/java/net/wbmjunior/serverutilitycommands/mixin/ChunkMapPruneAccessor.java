package net.wbmjunior.serverutilitycommands.mixin;

import it.unimi.dsi.fastutil.longs.Long2ByteMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Lets World Prune see which chunks are in memory (or still being unloaded), so it never touches a
 * chunk the game is using, and forget the game's note of whether a pruned chunk was finished.
 */
@Mixin(ChunkMap.class)
public interface ChunkMapPruneAccessor {
    @Accessor("updatingChunkMap")
    Long2ObjectLinkedOpenHashMap<ChunkHolder> serverutilitycommands$getUpdatingChunkMap();

    @Accessor("pendingUnloads")
    Long2ObjectLinkedOpenHashMap<ChunkHolder> serverutilitycommands$getPendingUnloads();

    @Accessor("chunkTypeCache")
    Long2ByteMap serverutilitycommands$getChunkTypeCache();
}
