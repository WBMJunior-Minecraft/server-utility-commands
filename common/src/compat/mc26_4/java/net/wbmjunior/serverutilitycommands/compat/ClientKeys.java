package net.wbmjunior.serverutilitycommands.compat;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.input.KeyEvent;

/** Client side only. 26.4 added a field to key presses. */
public final class ClientKeys {
    private ClientKeys() {}

    /** For the in-game test: a press of Escape. */
    public static KeyEvent escape() {
        return new KeyEvent(InputConstants.KEY_ESCAPE, 0, 0, false);
    }
}
