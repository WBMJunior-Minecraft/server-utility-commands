package net.wbmjunior.serverutilitycommands.compat.xaero.mixin;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.wbmjunior.serverutilitycommands.compat.xaero.PruneMapOptions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import xaero.map.gui.IRightClickableElement;
import xaero.map.gui.MapTileSelection;
import xaero.map.gui.dropdown.rightclick.RightClickOption;

import java.util.ArrayList;

/**
 * Adds World Prune entries to the right-click menu of Xaero's World Map, so chunks can be picked for
 * pruning straight from the map. The entries only send SUC's own /prune commands, which preview first.
 * It is a client-only, pseudo mixin: without Xaero's World Map its target never loads and nothing happens.
 */
@Pseudo
@Mixin(targets = "xaero.map.gui.GuiMap")
public abstract class GuiMapMixin {
    @Shadow
    private MapTileSelection mapTileSelection;

    @Shadow
    private ResourceKey<Level> rightClickDim;

    @Shadow
    private int rightClickX;

    @Shadow
    private int rightClickZ;

    @Inject(method = "getRightClickOptions", at = @At("RETURN"), require = 0)
    private void serverutilitycommands$addPruneOptions(CallbackInfoReturnable<ArrayList<RightClickOption>> cir) {
        ArrayList<RightClickOption> options = cir.getReturnValue();
        if (options == null) return;
        MapTileSelection selection = mapTileSelection;
        PruneMapOptions.add(options, (IRightClickableElement) (Object) this, rightClickDim,
                selection == null ? null : new int[]{selection.getLeft(), selection.getTop(), selection.getRight(), selection.getBottom()},
                rightClickX, rightClickZ);
    }
}
