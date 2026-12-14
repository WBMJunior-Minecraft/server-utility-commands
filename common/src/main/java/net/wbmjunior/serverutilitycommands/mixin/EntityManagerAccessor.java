package net.wbmjunior.serverutilitycommands.mixin;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import net.minecraft.world.level.entity.EntityPersistentStorage;
import net.minecraft.world.level.entity.PersistentEntitySectionManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Gives World Prune the world's entity storage and which chunks have entities in memory. */
@Mixin(PersistentEntitySectionManager.class)
public interface EntityManagerAccessor {
    @Accessor("permanentStorage")
    EntityPersistentStorage<?> serverutilitycommands$getPermanentStorage();

    @Accessor("chunkLoadStatuses")
    Long2ObjectMap<?> serverutilitycommands$getChunkLoadStatuses();
}
