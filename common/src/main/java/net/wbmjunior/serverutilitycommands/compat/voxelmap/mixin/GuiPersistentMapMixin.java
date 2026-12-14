package net.wbmjunior.serverutilitycommands.compat.voxelmap.mixin;

import com.mamiyaotaru.voxelmap.gui.overridden.Popup;
import net.minecraft.client.gui.screens.Screen;
import net.wbmjunior.serverutilitycommands.compat.PruneMapCommands;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;

/**
 * Adds World Prune to VoxelMap's full-screen map, which has no API for it: right-click a spot for
 * "near here" and "this chunk". While VoxelMap's measuring tool is running, the area from the measuring
 * start to the clicked spot can be pruned too. Only applied when VoxelMap is installed.
 */
@Pseudo
@Mixin(targets = "com.mamiyaotaru.voxelmap.persistent.GuiPersistentMap")
public abstract class GuiPersistentMapMixin {
    // Well clear of VoxelMap's own menu actions, which are numbered from 0.
    private static final int NEARBY = 7401, THIS_CHUNK = 7402, MEASURED = 7403, MEASURED_ALL = 7404;

    @Shadow(remap = false)
    private float[] measureStart;

    @Shadow(remap = false)
    private float[] cursorWorld(double x, double y) {
        throw new AssertionError();
    }

    @ModifyArg(method = "createPopup(IIII)V", remap = false, require = 0,
            at = @At(value = "INVOKE", remap = false,
                    target = "Lcom/mamiyaotaru/voxelmap/persistent/GuiPersistentMap;createPopup(IIIIILjava/util/ArrayList;)V"))
    private ArrayList<Popup.PopupEntry> serverutilitycommands$addPruneEntries(ArrayList<Popup.PopupEntry> entries) {
        entries.add(new Popup.PopupEntry(PruneMapCommands.NEARBY, NEARBY, true, true));
        entries.add(new Popup.PopupEntry(PruneMapCommands.THIS_CHUNK, THIS_CHUNK, true, true));
        if (measureStart != null) {
            entries.add(new Popup.PopupEntry("Prune: barely visited chunks in measured area", MEASURED, true, true));
            entries.add(new Popup.PopupEntry("Prune: every chunk in measured area", MEASURED_ALL, true, true));
        }
        return entries;
    }

    @Inject(method = "popupAction", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void serverutilitycommands$runPruneEntry(Popup popup, int action, CallbackInfo ci) {
        if (action < NEARBY || action > MEASURED_ALL) return;
        ci.cancel();
        String dimension = PruneMapCommands.dimension(null);
        float[] clicked = cursorWorld(popup.getClickedDirectX(), popup.getClickedDirectY());
        if (dimension == null || clicked == null) return;
        int x = (int) Math.floor(clicked[0]);
        int z = (int) Math.floor(clicked[1]);
        String command;
        if (action == NEARBY) {
            command = PruneMapCommands.nearby(dimension, x, z);
        } else if (action == THIS_CHUNK) {
            command = PruneMapCommands.chunk(dimension, x, z);
        } else {
            if (measureStart == null) return;
            int startX = (int) Math.floor(measureStart[0]);
            int startZ = (int) Math.floor(measureStart[1]);
            command = PruneMapCommands.area(dimension, Math.floorDiv(startX, 16), Math.floorDiv(startZ, 16),
                    Math.floorDiv(x, 16), Math.floorDiv(z, 16), action == MEASURED_ALL);
        }
        ((Screen) (Object) this).onClose();
        PruneMapCommands.send(command);
    }
}
