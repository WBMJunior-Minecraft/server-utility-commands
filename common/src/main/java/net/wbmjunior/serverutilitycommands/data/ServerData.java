package net.wbmjunior.serverutilitycommands.data;

import java.util.Map;
import java.util.TreeMap;

/** Server-wide data: the /spawn point, warps, mutes, player groups and World Prune's protected places and maintenance mode. Saved in world/serverutilitycommands/server.json. */
public final class ServerData {
    private StoredLocation spawn;
    private TreeMap<String, StoredLocation> warps = new TreeMap<>();
    /** Keyed by player UUID. */
    private TreeMap<String, Mute> mutes = new TreeMap<>();
    /** Keyed by group name, always lower case. */
    private TreeMap<String, Group> groups = new TreeMap<>();
    /** Places World Prune always keeps, keyed by name, always lower case. */
    private TreeMap<String, PruneArea> pruneAreas = new TreeMap<>();
    private MaintenanceState maintenance = new MaintenanceState();

    public StoredLocation spawn() {
        return spawn;
    }

    public void setSpawn(StoredLocation spawn) {
        this.spawn = spawn;
    }

    public Map<String, StoredLocation> warps() {
        if (warps == null) warps = new TreeMap<>();
        return warps;
    }

    public Map<String, Mute> mutes() {
        if (mutes == null) mutes = new TreeMap<>();
        return mutes;
    }

    public Map<String, PruneArea> pruneAreas() {
        if (pruneAreas == null) pruneAreas = new TreeMap<>();
        return pruneAreas;
    }

    public MaintenanceState maintenance() {
        if (maintenance == null) maintenance = new MaintenanceState();
        return maintenance;
    }

    public Map<String, Group> groups() {
        if (groups == null) groups = new TreeMap<>();
        return groups;
    }
}
