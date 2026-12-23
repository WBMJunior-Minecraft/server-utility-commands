package net.wbmjunior.serverutilitycommands.compat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.GuiMessage;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.Screen;
import net.wbmjunior.serverutilitycommands.mixin.ChatComponentAccessor;

import java.util.List;

/** Client side only. Chat and screen access that differs between game versions. */
public final class ClientChat {
    private ClientChat() {}

    public static ChatComponent get() {
        return Minecraft.getInstance().gui.getChat();
    }

    /** For the in-game test: the screen that is open. */
    public static Screen screen() {
        return Minecraft.getInstance().screen;
    }

    /**
     * The whole message a chat line is part of. A line doesn't know its message on 1.21.1, but both lists run
     * from newest to oldest and the last line of each message is marked, so counting the marks finds it.
     * Null when they don't match up, as when another mod keeps the chat its own way.
     */
    public static GuiMessage messageOf(ChatComponent chat, int lineIndex) {
        ChatComponentAccessor access = (ChatComponentAccessor) chat;
        List<GuiMessage.Line> lines = access.serverutilitycommands$lines();
        List<GuiMessage> messages = access.serverutilitycommands$messages();
        int message = -1;
        for (int i = 0; i <= lineIndex; i++) if (lines.get(i).endOfEntry()) message++;
        if (message < 0 || message >= messages.size()) return null;
        GuiMessage found = messages.get(message);
        return found.addedTime() == lines.get(lineIndex).addedTime() ? found : null;
    }
}
