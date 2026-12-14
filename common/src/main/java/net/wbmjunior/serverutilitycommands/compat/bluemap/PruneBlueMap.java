package net.wbmjunior.serverutilitycommands.compat.bluemap;

import de.bluecolored.bluemap.api.BlueMapAPI;
import de.bluecolored.bluemap.api.BlueMapMap;
import de.bluecolored.bluemap.api.BlueMapWorld;
import de.bluecolored.bluemap.api.markers.MarkerSet;
import de.bluecolored.bluemap.api.markers.ShapeMarker;
import de.bluecolored.bluemap.api.math.Color;
import de.bluecolored.bluemap.api.math.Shape;
import net.minecraft.server.level.ServerLevel;
import net.wbmjunior.serverutilitycommands.ServerUtilityCommands;
import net.wbmjunior.serverutilitycommands.prune.ChunkRects;
import net.wbmjunior.serverutilitycommands.prune.WorldPrune;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Shows a World Prune dry run on BlueMap's web map: the chunks that would go are drawn in red on every map
 * of that world, and taken off again once the plan is confirmed, cancelled, replaced or runs out.
 * Only loaded when BlueMap is installed.
 */
public final class PruneBlueMap implements WorldPrune.PlanListener {
    /** More markers than this slow the web map down; the rest of a huge plan is left off. */
    static final int MAX_MARKERS = 2000;
    private static final Color LINE = new Color(0xFF3030, 1f);
    private static final Color FILL = new Color(0xFF3030, 0.3f);

    /** The maps each owner's plan is drawn on. */
    private final Map<String, List<BlueMapMap>> drawn = new HashMap<>();

    private PruneBlueMap() {
    }

    /** Hooks World Prune up to BlueMap. Call only when BlueMap is loaded. */
    public static void register() {
        WorldPrune.addListener(new PruneBlueMap());
    }

    static String setId(String owner) {
        return "serverutilitycommands-prune-" + owner;
    }

    @Override
    public void planShown(ServerLevel level, String owner, String ownerName, long[] chunks) {
        planGone(owner);
        Optional<BlueMapAPI> api = BlueMapAPI.getInstance();
        if (api.isEmpty()) return;
        Optional<BlueMapWorld> world = api.get().getWorld(level);
        if (world.isEmpty() || world.get().getMaps().isEmpty()) return;

        List<ChunkRects.Rect> rects = ChunkRects.merge(chunks);
        MarkerSet set = new MarkerSet("World Prune plan (" + ownerName + ")", true, false);
        int count = Math.min(rects.size(), MAX_MARKERS);
        float y = level.getSeaLevel();
        for (int i = 0; i < count; i++) {
            ChunkRects.Rect rect = rects.get(i);
            set.put("rect-" + i, ShapeMarker.builder()
                    .label(rect.chunks() == 1 ? "Would be removed: 1 chunk" : "Would be removed: " + rect.chunks() + " chunks")
                    .shape(Shape.createRect(rect.minX() * 16.0, rect.minZ() * 16.0, (rect.maxX() + 1) * 16.0, (rect.maxZ() + 1) * 16.0), y)
                    .lineColor(LINE)
                    .fillColor(FILL)
                    .lineWidth(1)
                    .depthTestEnabled(false)
                    .build());
        }
        if (count < rects.size()) {
            ServerUtilityCommands.LOG.info("World Prune: BlueMap shows {} of the plan's {} areas", count, rects.size());
        }

        List<BlueMapMap> maps = new ArrayList<>(world.get().getMaps());
        for (BlueMapMap map : maps) map.getMarkerSets().put(setId(owner), set);
        drawn.put(owner, maps);
    }

    @Override
    public void planGone(String owner) {
        List<BlueMapMap> maps = drawn.remove(owner);
        if (maps == null) return;
        for (BlueMapMap map : maps) map.getMarkerSets().remove(setId(owner));
    }
}
