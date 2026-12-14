package net.wbmjunior.serverutilitycommands.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.entity.PersistentEntitySectionManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Lets World Prune see which chunks have their entities in memory, on every 26.x version. */
@Mixin(ServerLevel.class)
public interface ServerLevelPruneAccessor {
    @Accessor("entityManager")
    PersistentEntitySectionManager<Entity> serverutilitycommands$getEntityManager();
}
