package net.wbmjunior.serverutilitycommands.compat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.Screen;

/** Client side only. Before 26.2: the GUI holds the chat, and the game holds the open screen. */
public final class ClientChat {
    private ClientChat() {}

    public static ChatComponent get() {
        return Minecraft.getInstance().gui.getChat();
    }

    /** For the in-game test: the screen that is open. */
    public static Screen screen() {
        return Minecraft.getInstance().screen;
    }
}
