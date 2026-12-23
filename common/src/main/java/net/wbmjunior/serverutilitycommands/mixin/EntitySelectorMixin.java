package net.wbmjunior.serverutilitycommands.mixin;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.selector.EntitySelector;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.wbmjunior.serverutilitycommands.group.GroupSelector;
import net.wbmjunior.serverutilitycommands.group.Targets;
import net.wbmjunior.serverutilitycommands.moderation.Vanish;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/** Finds the players of a SUC list read by {@link EntitySelectorParserMixin}. Other selectors are untouched. */
@Mixin(EntitySelector.class)
public abstract class EntitySelectorMixin implements GroupSelector {
    @Unique private String serverutilitycommands$list;

    @Override
    public String serverutilitycommands$list() {
        return serverutilitycommands$list;
    }

    @Override
    public void serverutilitycommands$setList(String list) {
        serverutilitycommands$list = list;
    }

    // findEntities, findSingleEntity and findSinglePlayer all come here for a players-only selector.
    @Inject(method = "findPlayers", at = @At("HEAD"), cancellable = true)
    private void serverutilitycommands$findList(CommandSourceStack source, CallbackInfoReturnable<List<ServerPlayer>> cir)
            throws CommandSyntaxException {
        if (serverutilitycommands$list == null) return;
        if (!((EntitySelector) (Object) this).usesSelector() || !Targets.canUseSelectors(source)) {
            throw Targets.error("Only operators can use player lists here");
        }
        cir.setReturnValue(Targets.resolve(source, serverutilitycommands$list, false).players());
    }

    // A player who can't see vanished players can't find one by typing their name either, so /msg,
    // /tpa and the like answer as if they'd logged out. Selectors are left alone.
    @Inject(method = "findPlayers", at = @At("RETURN"), cancellable = true)
    private void serverutilitycommands$hideVanishedPlayers(CommandSourceStack source, CallbackInfoReturnable<List<ServerPlayer>> cir) {
        List<ServerPlayer> found = cir.getReturnValue();
        if (serverutilitycommands$hidesVanished(source, found)) {
            cir.setReturnValue(found.stream().filter(p -> !Vanish.isHiddenFrom(p, source.getPlayer())).toList());
        }
    }

    @Inject(method = "findEntities", at = @At("RETURN"), cancellable = true)
    private void serverutilitycommands$hideVanishedEntities(CommandSourceStack source, CallbackInfoReturnable<List<? extends Entity>> cir) {
        List<? extends Entity> found = cir.getReturnValue();
        if (serverutilitycommands$hidesVanished(source, found)) {
            cir.setReturnValue(found.stream()
                    .filter(e -> !(e instanceof ServerPlayer p) || !Vanish.isHiddenFrom(p, source.getPlayer())).toList());
        }
    }

    @Unique
    private boolean serverutilitycommands$hidesVanished(CommandSourceStack source, List<? extends Entity> found) {
        if (found == null || found.isEmpty() || ((EntitySelector) (Object) this).usesSelector() || source.getPlayer() == null) return false;
        for (Entity e : found) if (e instanceof ServerPlayer p && Vanish.isHiddenFrom(p, source.getPlayer())) return true;
        return false;
    }
}
