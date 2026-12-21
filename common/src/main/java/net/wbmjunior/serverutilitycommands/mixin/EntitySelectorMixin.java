package net.wbmjunior.serverutilitycommands.mixin;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.selector.EntitySelector;
import net.minecraft.server.level.ServerPlayer;
import net.wbmjunior.serverutilitycommands.group.GroupSelector;
import net.wbmjunior.serverutilitycommands.group.Targets;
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
}
