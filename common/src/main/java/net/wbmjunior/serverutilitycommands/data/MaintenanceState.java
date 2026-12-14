package net.wbmjunior.serverutilitycommands.data;

import java.util.Set;
import java.util.TreeSet;

/** Whether maintenance mode is on, why, since when, who turned it on, and who may still join. */
public final class MaintenanceState {
    public boolean on;
    public String reason;
    public long since;
    public String by;
    /** Player names, always lower case, who may join while maintenance is on. */
    private TreeSet<String> allowed = new TreeSet<>();

    public Set<String> allowed() {
        if (allowed == null) allowed = new TreeSet<>();
        return allowed;
    }
}
