package net.wbmjunior.serverutilitycommands.data;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Everything the mod remembers about one player. */
public final class PlayerData {
    private LinkedHashMap<String, StoredLocation> homes = new LinkedHashMap<>();
    private StoredLocation back;
    private boolean socialSpy;
    private String name;
    private long firstJoined;
    private long lastSeen;
    private StoredLocation lastLocation;
    private ArrayList<Warning> warnings = new ArrayList<>();
    private String nick;
    /** Where a frozen player is held, or null when they aren't frozen. */
    private StoredLocation frozenAt;
    /** Whether they were vanished when they last left, so they can come back vanished. */
    private boolean vanished;
    /** Set with /pvp off: this player can't hurt other players or be hurt by them. */
    private boolean pvpOff;
    /** Given flight with /fly. It stays through deaths, relogs and game mode changes until /fly turns it off. */
    private boolean flight;
    /** Given god mode with /god. It stays until /god turns it off, like flight. */
    private boolean god;

    public Map<String, StoredLocation> homes() {
        if (homes == null) homes = new LinkedHashMap<>();
        return homes;
    }

    public StoredLocation back() {
        return back;
    }

    public void setBack(StoredLocation back) {
        this.back = back;
    }

    public boolean socialSpy() {
        return socialSpy;
    }

    public void setSocialSpy(boolean socialSpy) {
        this.socialSpy = socialSpy;
    }

    public String name() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public long firstJoined() {
        return firstJoined;
    }

    public void setFirstJoined(long firstJoined) {
        this.firstJoined = firstJoined;
    }

    public long lastSeen() {
        return lastSeen;
    }

    public void setLastSeen(long lastSeen) {
        this.lastSeen = lastSeen;
    }

    public StoredLocation lastLocation() {
        return lastLocation;
    }

    public void setLastLocation(StoredLocation lastLocation) {
        this.lastLocation = lastLocation;
    }

    public List<Warning> warnings() {
        if (warnings == null) warnings = new ArrayList<>();
        return warnings;
    }

    public String nick() {
        return nick;
    }

    public void setNick(String nick) {
        this.nick = nick;
    }

    public StoredLocation frozenAt() {
        return frozenAt;
    }

    public void setFrozenAt(StoredLocation frozenAt) {
        this.frozenAt = frozenAt;
    }

    public boolean vanished() {
        return vanished;
    }

    public void setVanished(boolean vanished) {
        this.vanished = vanished;
    }

    public boolean pvpOff() {
        return pvpOff;
    }

    public void setPvpOff(boolean pvpOff) {
        this.pvpOff = pvpOff;
    }

    public boolean flight() {
        return flight;
    }

    public void setFlight(boolean flight) {
        this.flight = flight;
    }

    public boolean god() {
        return god;
    }

    public void setGod(boolean god) {
        this.god = god;
    }
}
