package net.wbmjunior.serverutilitycommands.compat;

/** Newer versions of the game hand screens a click as one event. On 1.21.1 it comes as three numbers, gathered here. */
public record MouseButtonEvent(double x, double y, MouseButtonInfo buttonInfo) {
    public int button() {
        return buttonInfo.button();
    }
}
