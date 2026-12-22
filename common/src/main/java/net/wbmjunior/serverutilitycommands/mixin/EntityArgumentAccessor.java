package net.wbmjunior.serverutilitycommands.mixin;

import net.minecraft.commands.arguments.EntityArgument;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Whether an entity argument takes only players, for {@link net.wbmjunior.serverutilitycommands.group.PlayerListSuggestions}. */
@Mixin(EntityArgument.class)
public interface EntityArgumentAccessor {
    @Accessor("playersOnly")
    boolean serverutilitycommands$playersOnly();
}
