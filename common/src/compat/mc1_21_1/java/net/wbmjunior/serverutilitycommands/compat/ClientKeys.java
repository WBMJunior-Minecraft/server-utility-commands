package net.wbmjunior.serverutilitycommands.compat;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.screens.Screen;

/** Client side only. Passes clicks and key presses to a screen the way 1.21.1 takes them, for the in-game test. */
public final class ClientKeys {
    private ClientKeys() {}

    /** A press of Escape. */
    public static KeyEvent escape() {
        return new KeyEvent(InputConstants.KEY_ESCAPE, 0, 0);
    }

    public static boolean press(Screen screen, KeyEvent event) {
        return screen.keyPressed(event.key(), event.scancode(), event.modifiers());
    }

    public static boolean click(Screen screen, MouseButtonEvent event) {
        return screen.mouseClicked(event.x(), event.y(), event.button());
    }
}
