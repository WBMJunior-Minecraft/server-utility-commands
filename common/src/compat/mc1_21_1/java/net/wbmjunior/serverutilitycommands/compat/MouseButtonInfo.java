package net.wbmjunior.serverutilitycommands.compat;

/** The button of a click. Newer versions of the game have this record; 1.21.1 passes the number alone. */
public record MouseButtonInfo(int button, int modifiers) {}
