package net.wbmjunior.serverutilitycommands.config;

import java.time.DateTimeException;
import java.time.LocalTime;
import java.time.ZoneId;

/** Reads the config's times of day, like "04:00", and time zones. */
public final class TimeOfDay {
    private TimeOfDay() {
    }

    /** The time, or null if it isn't one. Takes "4:00", "04:00" and "16:30". */
    public static LocalTime parse(String text) {
        String[] parts = text.trim().split(":");
        if (parts.length != 2) return null;
        try {
            int hour = Integer.parseInt(parts[0]);
            int minute = Integer.parseInt(parts[1]);
            if (hour < 0 || hour > 23 || minute < 0 || minute > 59 || parts[1].length() != 2) return null;
            return LocalTime.of(hour, minute);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** The zone, or null if the name isn't one. */
    public static ZoneId zone(String name) {
        try {
            return ZoneId.of(name.trim());
        } catch (DateTimeException e) {
            return null;
        }
    }

    /** The configured zone, or the server computer's own. */
    public static ZoneId zoneOrDefault(String name) {
        ZoneId zone = name == null || name.isBlank() ? null : zone(name);
        return zone != null ? zone : ZoneId.systemDefault();
    }
}
