package net.wbmjunior.serverutilitycommands.chatmenu;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.multiplayer.chat.GuiMessageTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MessageSignature;
import net.wbmjunior.serverutilitycommands.ServerUtilityCommands;
import net.wbmjunior.serverutilitycommands.compat.ClientChat;
import net.wbmjunior.serverutilitycommands.compat.ClientKeys;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/**
 * A check of the right-click chat menu in a real game window, for development only. Fabric's client
 * game test runs it in a fresh world: it opens the chat, right-clicks messages and works the menu.
 * Players never run it.
 */
public final class ChatMenuClientTest {
    private static int failures;
    private static ChatScreen screen;

    private ChatMenuClientTest() {}

    /** Step one, in a world: adds two chat lines and opens the chat. */
    public static void setUp() {
        Minecraft mc = Minecraft.getInstance();
        ChatMenuClient.testing = true;
        ChatMenuClient.receive(List.of(ChatMenu.DELETE, ChatMenu.DELETE_RECENT, ChatMenu.MUTE, ChatMenu.WARN,
                ChatMenu.KICK, ChatMenu.ADMIN));
        ClientChat.get().addPlayerMessage(Component.literal("<Bob> a message to act on"), signature((byte) 9),
                GuiMessageTag.chatNotSecure());
        ClientChat.get().addClientSystemMessage(Component.literal("a system line"));
        screen = new ChatScreen("", false);
        mc.setScreenAndShow(screen);
    }

    /** Step two, a few frames later: right-clicks lines and works the menu. Returns the number of failed checks. */
    public static int run() {
        failures = 0;
        check("the menu is drawn with the chat", ChatMenuClient.drawn());
        double[] system = ChatMenuClient.newestLine();
        check("right-clicking a system line opens no menu", !screen.mouseClicked(rightClick(system), false)
                && !ChatMenuClient.isOpen());
        ClientChat.get().addPlayerMessage(Component.literal("<Bob> the newest message"), signature((byte) 5),
                GuiMessageTag.chatNotSecure());
        double[] at = ChatMenuClient.newestLine();
        check("right-clicking a player's message opens the menu", screen.mouseClicked(rightClick(at), false)
                && ChatMenuClient.isOpen());
        List<String> labels = ChatMenuClient.labels();
        check("a message from someone not online offers delete only: " + labels,
                labels.equals(List.of("Delete message", "Cancel")));
        check("Escape closes the menu but not the chat", screen.keyPressed(ClientKeys.escape())
                && !ChatMenuClient.isOpen() && ClientChat.screen() == screen);
        screen.mouseClicked(rightClick(at), false);
        double[] cancel = ChatMenuClient.rowCenter(1);
        screen.mouseClicked(new MouseButtonEvent(cancel[0], cancel[1], new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0)), false);
        check("Cancel closes the menu", !ChatMenuClient.isOpen());
        screen.mouseClicked(rightClick(at), false);
        screen.mouseClicked(new MouseButtonEvent(2, 2, new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0)), false);
        check("clicking away closes the menu", !ChatMenuClient.isOpen());
        ChatMenuClient.receive(List.of());
        check("no menu once the server allows no actions", !screen.mouseClicked(rightClick(at), false)
                && !ChatMenuClient.isOpen());
        mapMixin("Xaero's World Map", "xaero.map.gui.GuiMap");
        mapMixin("VoxelMap", "com.mamiyaotaru.voxelmap.persistent.GuiPersistentMap");
        ChatMenuClient.testing = false;
        ServerUtilityCommands.LOG.info(failures == 0 ? "SUC CLIENTTEST PASSED" : "SUC CLIENTTEST FAILED ({} checks)", failures);
        return failures;
    }

    /** For real mouse presses: where the newest chat line is, in window pixels. */
    public static double[] newestLineInWindow() {
        double[] at = ChatMenuClient.newestLine();
        double scale = Minecraft.getInstance().getWindow().getGuiScale();
        return new double[] {at[0] * scale, at[1] * scale};
    }

    public static boolean menuOpen() {
        return ChatMenuClient.isOpen();
    }

    /** Lets the menu open again after run() switched the actions off. */
    public static void allowAll() {
        ChatMenuClient.testing = true;
        ChatMenuClient.receive(List.of(ChatMenu.DELETE, ChatMenu.MUTE));
    }

    /** Step three: opens the menu on the newest line again, for a screenshot. */
    public static boolean openForPicture() {
        ChatMenuClient.testing = true;
        ChatMenuClient.receive(List.of(ChatMenu.DELETE, ChatMenu.MUTE));
        return screen.mouseClicked(rightClick(ChatMenuClient.newestLine()), false) && ChatMenuClient.isOpen();
    }

    private static MessageSignature signature(byte fill) {
        byte[] bytes = new byte[MessageSignature.BYTES];
        Arrays.fill(bytes, fill);
        MessageSignature key = new MessageSignature(bytes);
        // A sender who isn't on the player list, as when they've left.
        ChatMenuClient.remember(key, UUID.randomUUID());
        return key;
    }

    private static MouseButtonEvent rightClick(double[] at) {
        return new MouseButtonEvent(at[0], at[1], new MouseButtonInfo(InputConstants.MOUSE_BUTTON_RIGHT, 0));
    }

    /** With the map mod installed, its World Prune menu mixin is in its map screen. Without it, nothing is looked up. */
    private static void mapMixin(String mod, String className) {
        if (!net.wbmjunior.serverutilitycommands.compat.OptionalMixins.present(className.replace('.', '/') + ".class")) {
            ServerUtilityCommands.LOG.info("SUC CLIENTTEST skipping the {} menu: it isn't installed", mod);
            return;
        }
        boolean mixed = false;
        try {
            for (java.lang.reflect.Method m : Class.forName(className).getDeclaredMethods()) {
                if (m.getName().contains("serverutilitycommands$")) mixed = true;
            }
        } catch (ClassNotFoundException e) {
            // Reported by the check below.
        }
        check("the World Prune entries are added to " + mod + "'s map menu", mixed);
    }

    private static void check(String what, boolean ok) {
        if (!ok) failures++;
        ServerUtilityCommands.LOG.info("SUC CLIENTTEST {} {}", ok ? "ok  " : "FAIL", what);
    }

    // ---- For the dedicated server test: the menu as a real server set it up, with no stand-ins.

    /** Opens the chat screen. */
    public static void openChat() {
        ChatMenuClient.testing = false;
        screen = new ChatScreen("", false);
        Minecraft.getInstance().setScreenAndShow(screen);
    }

    /** Right-clicks the newest chat line and returns the menu's rows, or an empty list if none opened. */
    public static List<String> rightClickNewest() {
        if (screen == null) return List.of();
        screen.mouseClicked(rightClick(ChatMenuClient.newestLine()), false);
        return ChatMenuClient.isOpen() ? ChatMenuClient.labels() : List.of();
    }

    /** Clicks the open menu's row with this label. Returns false if there is none. */
    public static boolean clickRow(String label) {
        int row = ChatMenuClient.labels().indexOf(label);
        if (row < 0 || !ChatMenuClient.isOpen()) return false;
        double[] at = ChatMenuClient.rowCenter(row);
        screen.mouseClicked(new MouseButtonEvent(at[0], at[1], new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0)), false);
        return true;
    }

    /** The actions the server sent for this connection. */
    public static List<String> serverActions() {
        return ChatMenuClient.allowedForTest();
    }

    public static void closeChat() {
        Minecraft.getInstance().setScreenAndShow(null);
        screen = null;
    }
}
