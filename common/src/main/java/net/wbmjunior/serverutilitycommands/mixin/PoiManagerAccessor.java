package net.wbmjunior.serverutilitycommands.mixin;

import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The point-of-interest manager's own note of chunks it has checked; pruned chunks leave it. */
@Mixin(PoiManager.class)
public interface PoiManagerAccessor {
    @Accessor("loadedChunks")
    LongSet serverutilitycommands$getCheckedChunks();
}
