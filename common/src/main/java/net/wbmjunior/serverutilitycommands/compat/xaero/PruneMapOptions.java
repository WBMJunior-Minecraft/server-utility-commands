package net.wbmjunior.serverutilitycommands.compat.xaero;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.wbmjunior.serverutilitycommands.compat.PruneMapCommands;
import xaero.map.gui.IRightClickableElement;
import xaero.map.gui.dropdown.rightclick.RightClickOption;

import java.util.List;

/** The World Prune entries in Xaero's World Map's right-click menu. */
public final class PruneMapOptions {
    private PruneMapOptions() {
    }

    public static void add(List<RightClickOption> options, IRightClickableElement target, ResourceKey<Level> clickedDimension,
                           int[] selection, int blockX, int blockZ) {
        String dimension = PruneMapCommands.dimension(clickedDimension);
        if (dimension == null) return;
        if (selection != null) {
            // Xaero's selection is in chunks: left, top, right, bottom.
            options.add(option(PruneMapCommands.AREA, options.size(), target,
                    PruneMapCommands.area(dimension, selection[0], selection[1], selection[2], selection[3], false)));
            options.add(option(PruneMapCommands.AREA_ALL, options.size(), target,
                    PruneMapCommands.area(dimension, selection[0], selection[1], selection[2], selection[3], true)));
        } else {
            options.add(option(PruneMapCommands.NEARBY, options.size(), target, PruneMapCommands.nearby(dimension, blockX, blockZ)));
            options.add(option(PruneMapCommands.THIS_CHUNK, options.size(), target, PruneMapCommands.chunk(dimension, blockX, blockZ)));
        }
    }

    private static RightClickOption option(String name, int index, IRightClickableElement target, String command) {
        return new RightClickOption(name, index, target) {
            @Override
            public void onAction(Screen screen) {
                if (screen != null) screen.onClose();
                PruneMapCommands.send(command);
            }
        };
    }
}
