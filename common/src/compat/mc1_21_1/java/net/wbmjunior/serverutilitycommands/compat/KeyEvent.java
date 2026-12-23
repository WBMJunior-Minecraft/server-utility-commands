package net.wbmjunior.serverutilitycommands.compat;

/** Newer versions of the game hand screens a key press as one event. On 1.21.1 it comes as three numbers, gathered here. */
public record KeyEvent(int key, int scancode, int modifiers) {}
