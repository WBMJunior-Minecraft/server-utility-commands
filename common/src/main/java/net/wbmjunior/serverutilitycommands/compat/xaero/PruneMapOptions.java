package net.wbmjunior.serverutilitycommands.compat.xaero;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import xaero.map.gui.IRightClickableElement;
import xaero.map.gui.dropdown.rightclick.RightClickOption;

import java.util.List;

/**
 * The World Prune entries in Xaero's World Map's right-click menu. Each one sends a /prune area command,
 * which only previews: the server shows what would go and waits for /prune confirm. Players without the
 * World Prune permission just get the server's usual "no permission" answer.
 */
public final class PruneMapOptions {
    /** How far around a right-clicked spot "barely visited chunks near here" looks, in chunks. */
    static final int NEARBY_RADIUS = 16;

    private PruneMapOptions() {
    }

    public static void add(List<RightClickOption> options, IRightClickableElement target, ResourceKey<Level> clickedDimension,
                           int[] selection, int blockX, int blockZ) {
        String dimension = dimension(clickedDimension);
        if (dimension == null) return;
        if (selection != null) {
            int left = Math.min(selection[0], selection[2]);
            int right = Math.max(selection[0], selection[2]);
            int top = Math.min(selection[1], selection[3]);
            int bottom = Math.max(selection[1], selection[3]);
            String area = "prune area " + dimension + " " + left + " " + top + " " + right + " " + bottom;
            options.add(option("Prune: barely visited chunks in selection", options.size(), target, area));
            options.add(option("Prune: every chunk in selection", options.size(), target, area + " all"));
        } else {
            int chunkX = Math.floorDiv(blockX, 16);
            int chunkZ = Math.floorDiv(blockZ, 16);
            options.add(option("Prune: barely visited chunks near here", options.size(), target,
                    "prune area " + dimension + " " + (chunkX - NEARBY_RADIUS) + " " + (chunkZ - NEARBY_RADIUS) + " "
                            + (chunkX + NEARBY_RADIUS) + " " + (chunkZ + NEARBY_RADIUS)));
            options.add(option("Prune: this chunk", options.size(), target,
                    "prune area " + dimension + " " + chunkX + " " + chunkZ + " " + chunkX + " " + chunkZ + " all"));
        }
    }

    private static String dimension(ResourceKey<Level> clicked) {
        if (clicked != null) return clicked.identifier().toString();
        Minecraft minecraft = Minecraft.getInstance();
        return minecraft.level == null ? null : minecraft.level.dimension().identifier().toString();
    }

    private static RightClickOption option(String name, int index, IRightClickableElement target, String command) {
        return new RightClickOption(name, index, target) {
            @Override
            public void onAction(Screen screen) {
                ClientPacketListener connection = Minecraft.getInstance().getConnection();
                if (connection == null) return;
                // Close the map so the preview and its Confirm button show in chat.
                if (screen != null) screen.onClose();
                connection.sendCommand(command);
            }
        };
    }
}
