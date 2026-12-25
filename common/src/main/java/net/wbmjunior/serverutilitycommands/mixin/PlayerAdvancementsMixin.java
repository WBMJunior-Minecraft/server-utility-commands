package net.wbmjunior.serverutilitycommands.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.level.ServerPlayer;
import net.wbmjunior.serverutilitycommands.moderation.Vanish;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** Notes whose advancement is being given, so a vanished player's isn't announced to those who can't see them. */
@Mixin(PlayerAdvancements.class)
public abstract class PlayerAdvancementsMixin {
    @Shadow
    private ServerPlayer player;

    @WrapMethod(method = "award")
    private boolean serverutilitycommands$quietWhileVanished(AdvancementHolder advancement, String criterion, Operation<Boolean> original) {
        return Vanish.announcing(player, () -> original.call(advancement, criterion));
    }
}
