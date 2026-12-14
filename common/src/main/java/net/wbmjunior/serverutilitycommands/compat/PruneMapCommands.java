package net.wbmjunior.serverutilitycommands.compat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

/**
 * The /prune commands that map mods' menus send, shared by every map integration so they all offer the
 * same choices. Each one only previews: the server shows what would go and waits for /prune confirm.
 * Players without the World Prune permission just get the server's usual "no permission" answer.
 * Client side only.
 */
public final class PruneMapCommands {
    /** How far around a clicked spot "near here" looks, in chunks. */
    public static final int NEARBY_RADIUS = 16;

    public static final String NEARBY = "Prune: barely visited chunks near here";
    public static final String THIS_CHUNK = "Prune: this chunk";
    public static final String AREA = "Prune: barely visited chunks in selection";
    public static final String AREA_ALL = "Prune: every chunk in selection";

    private PruneMapCommands() {
    }

    /** The map's dimension, or the player's own when the map doesn't say. Null outside a world. */
    public static String dimension(ResourceKey<Level> shown) {
        if (shown != null) return shown.identifier().toString();
        Minecraft minecraft = Minecraft.getInstance();
        return minecraft.level == null ? null : minecraft.level.dimension().identifier().toString();
    }

    public static String nearby(String dimension, int blockX, int blockZ) {
        int chunkX = Math.floorDiv(blockX, 16);
        int chunkZ = Math.floorDiv(blockZ, 16);
        return area(dimension, chunkX - NEARBY_RADIUS, chunkZ - NEARBY_RADIUS, chunkX + NEARBY_RADIUS, chunkZ + NEARBY_RADIUS, false);
    }

    public static String chunk(String dimension, int blockX, int blockZ) {
        int chunkX = Math.floorDiv(blockX, 16);
        int chunkZ = Math.floorDiv(blockZ, 16);
        return area(dimension, chunkX, chunkZ, chunkX, chunkZ, true);
    }

    /** An area between two corner chunks, in any order. */
    public static String area(String dimension, int chunkX1, int chunkZ1, int chunkX2, int chunkZ2, boolean everything) {
        return "prune area " + dimension + " " + Math.min(chunkX1, chunkX2) + " " + Math.min(chunkZ1, chunkZ2) + " "
                + Math.max(chunkX1, chunkX2) + " " + Math.max(chunkZ1, chunkZ2) + (everything ? " all" : "");
    }

    /** Sends a command to the server. The caller closes the map first, so the preview shows in chat. */
    public static void send(String command) {
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        if (connection != null) connection.sendCommand(command);
    }
}
