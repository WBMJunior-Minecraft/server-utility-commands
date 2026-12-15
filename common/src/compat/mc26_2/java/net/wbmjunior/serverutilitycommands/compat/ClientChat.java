package net.wbmjunior.serverutilitycommands.compat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.Screen;

/** Client side only. 26.2 and later: the chat belongs to the HUD, and the GUI holds the open screen. */
public final class ClientChat {
    private ClientChat() {}

    public static ChatComponent get() {
        return Minecraft.getInstance().gui.hud.getChat();
    }

    /** For the in-game test: the screen that is open. */
    public static Screen screen() {
        return Minecraft.getInstance().gui.screen();
    }
}
