package net.wbmjunior.serverutilitycommands.compat.journeymap;

import journeymap.api.v2.client.IClientAPI;
import journeymap.api.v2.client.IClientPlugin;
import journeymap.api.v2.client.event.PopupMenuEvent;
import journeymap.api.v2.client.fullscreen.IFullscreen;
import journeymap.api.v2.client.fullscreen.ModPopupMenu;
import journeymap.api.v2.common.JourneyMapPlugin;
import journeymap.api.v2.common.event.FullscreenEventRegistry;
import net.wbmjunior.serverutilitycommands.compat.PruneMapCommands;

/**
 * Adds World Prune to JourneyMap's full-screen map: right-click a spot and pick a World Prune entry.
 * JourneyMap finds this class itself (through the "journeymap" entrypoint on Fabric, and this annotation
 * on NeoForge), so it's only ever loaded when JourneyMap is installed.
 */
@JourneyMapPlugin(apiVersion = IClientAPI.API_VERSION)
public final class PruneJourneyMapPlugin implements IClientPlugin {
    @Override
    public String getModId() {
        return "serverutilitycommands";
    }

    @Override
    public void initialize(IClientAPI api) {
        FullscreenEventRegistry.FULLSCREEN_POPUP_MENU_EVENT.subscribe(getModId(), PruneJourneyMapPlugin::addOptions);
    }

    private static void addOptions(PopupMenuEvent.FullscreenPopupMenuEvent event) {
        IFullscreen fullscreen = event.getFullscreen();
        String dimension = PruneMapCommands.dimension(fullscreen.getUiState().dimension);
        if (dimension == null) return;
        ModPopupMenu menu = event.getPopupMenu();
        menu.addMenuItem(PruneMapCommands.NEARBY, pos -> run(fullscreen, PruneMapCommands.nearby(dimension, pos.getX(), pos.getZ())));
        menu.addMenuItem(PruneMapCommands.THIS_CHUNK, pos -> run(fullscreen, PruneMapCommands.chunk(dimension, pos.getX(), pos.getZ())));
    }

    private static void run(IFullscreen fullscreen, String command) {
        fullscreen.close();
        PruneMapCommands.send(command);
    }
}
