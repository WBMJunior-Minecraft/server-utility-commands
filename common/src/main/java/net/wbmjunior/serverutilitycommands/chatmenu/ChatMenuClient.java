package net.wbmjunior.serverutilitycommands.chatmenu;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.GuiMessage;
import net.minecraft.network.chat.MessageSignature;
import net.wbmjunior.serverutilitycommands.compat.ClientChat;
import net.wbmjunior.serverutilitycommands.mixin.ChatComponentAccessor;
import net.wbmjunior.serverutilitycommands.moderation.ChatLog;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The client half of the right-click chat menu. Only loaded in a game, never on a server.
 *
 * <p>The server says which actions this player may use (see {@link ChatMenu}). Right-clicking a
 * player's message in the open chat shows a small menu next to the mouse. Every action runs an ordinary
 * command, so the server checks permission again, and anything the menu does can also be typed.
 */
public final class ChatMenuClient {
    private static final int PAD = 4;
    private static final int ROW = 12;
    private static final int BACKGROUND = 0xF0101010;
    private static final int BORDER = 0xFF5A5A5A;
    private static final int HOVER = 0xFF3A3A3A;
    private static final int TITLE = 0xFFAAAAAA;
    private static final int TEXT = 0xFFFFFFFF;
    private static final int DANGER = 0xFFFF6666;
    private static final int KEEP_SENDERS = 400;

    private record Item(String label, int color, Runnable run) {}

    /** Who sent each recent message, by the key the chat keeps it under. */
    private static final Map<MessageSignature, UUID> SENDERS = Collections.synchronizedMap(
            new LinkedHashMap<>(64, 0.75f, false) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<MessageSignature, UUID> eldest) {
                    return size() > KEEP_SENDERS;
                }
            });

    private static volatile List<String> actions = List.of();
    /** The connection the actions came on, so they don't carry over to another server. */
    private static volatile ClientPacketListener actionsFrom;
    /** Set once the menu has been drawn, so a click never opens a menu that can't be seen. */
    private static boolean canDraw;

    /** Only the in-game test sets this: actions count without a server connection. */
    static boolean testing;

    private static boolean open;
    private static int menuX;
    private static int menuY;
    private static String title;
    private static List<Item> items = List.of();
    private static String keyHex;
    private static String name;
    private static boolean online;
    private static boolean self;
    private static EditBox input;

    private ChatMenuClient() {}

    /** The server's list of actions this player may use. An empty list turns the menu off. */
    public static void receive(List<String> allowed) {
        actions = List.copyOf(allowed);
        actionsFrom = Minecraft.getInstance().getConnection();
    }

    /** Notes who sent a player chat message as it arrives. */
    public static void remember(MessageSignature key, UUID sender) {
        if (key != null && sender != null && !sender.equals(new UUID(0, 0))) SENDERS.put(key, sender);
    }

    private static List<String> allowed() {
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        if (!testing && (connection == null || connection != actionsFrom)) return List.of();
        return actions;
    }

    /** For the in-game test: what the server allows on this connection. */
    static List<String> allowedForTest() {
        return allowed();
    }

    /** For the in-game test. */
    static boolean isOpen() {
        return open;
    }

    /** For the in-game test: the menu's rows, top to bottom. */
    static List<String> labels() {
        List<String> out = new ArrayList<>();
        for (Item item : items) out.add(item.label());
        return out;
    }

    /** For the in-game test: where a row of the open menu is on screen. */
    static double[] rowCenter(int row) {
        Minecraft mc = Minecraft.getInstance();
        Window window = mc.getWindow();
        int width = width(mc.font);
        int height = height();
        return new double[] {left(window, width) + width / 2.0, top(window, height) + PAD + ROW + row * ROW + ROW / 2.0};
    }

    /** For the in-game test: where the newest chat line sits on screen while the chat is open. */
    static double[] newestLine() {
        Minecraft mc = Minecraft.getInstance();
        ChatComponentAccessor access = (ChatComponentAccessor) ClientChat.get();
        double scale = access.serverutilitycommands$scale();
        int bottom = (int) Math.floor((mc.getWindow().getGuiScaledHeight() - 40) / scale);
        return new double[] {14 * scale, (bottom - access.serverutilitycommands$lineHeight() / 2.0) * scale};
    }

    static boolean drawn() {
        return canDraw;
    }

    public static void close() {
        open = false;
        input = null;
    }

    /** Escape closes the menu before it closes the chat. */
    public static boolean key(int key) {
        if (!open) return false;
        if (key == InputConstants.KEY_ESCAPE) close();
        return true;
    }

    /**
     * A click while the chat is open. Returns true when the menu used it, so the chat ignores it.
     */
    public static boolean click(double x, double y, boolean right, EditBox chatInput) {
        if (open) {
            int row = rowAt(x, y);
            if (row >= 0 && items.get(row).run() != null) {
                items.get(row).run().run();
            } else if (row == -1) {
                close();
                // A right-click on another message opens the menu there instead.
                if (right) openAt(x, y, chatInput);
            }
            return true;
        }
        return right && openAt(x, y, chatInput);
    }

    private static boolean openAt(double x, double y, EditBox chatInput) {
        List<String> allowed = allowed();
        if (allowed.isEmpty() || !canDraw) return false;
        Minecraft mc = Minecraft.getInstance();
        GuiMessage line = messageAt(ClientChat.get(), x, y, mc.getWindow().getGuiScaledHeight());
        if (line == null) return false;
        MessageSignature key = line.signature();
        // System messages and the game's own lines have no signature and get no menu.
        if (key == null) return false;
        UUID sender = SENDERS.get(key);
        keyHex = ChatLog.keyHex(key);
        name = null;
        online = false;
        self = mc.player != null && mc.player.getUUID().equals(sender);
        if (sender != null && mc.getConnection() != null) {
            PlayerInfo info = mc.getConnection().getPlayerInfo(sender);
            if (info != null) {
                name = info.getProfile().getName();
                online = true;
            }
        }
        input = chatInput;
        menuX = (int) x;
        menuY = (int) y;
        showMain(allowed);
        if (items.stream().noneMatch(item -> item.run() != null)) {
            close();
            return false;
        }
        open = true;
        return true;
    }

    private static void showMain(List<String> allowed) {
        List<Item> out = new ArrayList<>();
        title = name != null ? name + "'s message" : "Message";
        if (allowed.contains(ChatMenu.DELETE)) {
            out.add(new Item("Delete message", TEXT, () -> run("delchat key " + keyHex)));
        }
        if (name != null && !self) {
            if (allowed.contains(ChatMenu.DELETE_RECENT)) {
                out.add(new Item("Delete their recent messages", TEXT, () -> confirm(
                        "Delete all of " + name + "'s recent messages?", "Delete them", "delchat " + name + " all")));
            }
            if (allowed.contains(ChatMenu.MUTE)) out.add(new Item("Mute...", TEXT, ChatMenuClient::showMute));
            if (allowed.contains(ChatMenu.WARN)) out.add(new Item("Warn...", TEXT, ChatMenuClient::startWarning));
            if (allowed.contains(ChatMenu.KICK) && online) {
                out.add(new Item("Kick", TEXT, () -> confirm("Kick " + name + " from the server?", "Kick", "kick " + name)));
            }
            if (allowed.contains(ChatMenu.ADMIN) && online) {
                out.add(new Item("Open admin page", TEXT, () -> run("admin " + name)));
            }
        }
        out.add(new Item("Cancel", TITLE, ChatMenuClient::close));
        items = out;
    }

    private static void showMute() {
        title = "Mute " + name + " for";
        List<Item> out = new ArrayList<>();
        String[][] lengths = {{"5 minutes", "5m"}, {"30 minutes", "30m"}, {"1 hour", "1h"}, {"1 day", "1d"},
                {"Until unmuted", "permanent"}};
        for (String[] length : lengths) {
            String label = length[0];
            String arg = length[1];
            String question = arg.equals("permanent")
                    ? "Mute " + name + " until someone unmutes them?"
                    : "Mute " + name + " for " + label + "?";
            out.add(new Item(label, TEXT, () -> confirm(question, "Mute", "mute " + name + " " + arg)));
        }
        out.add(new Item("Back", TITLE, () -> showMain(allowed())));
        items = out;
    }

    private static void confirm(String question, String yes, String command) {
        title = question;
        items = List.of(new Item(yes, DANGER, () -> run(command)), new Item("Cancel", TITLE, ChatMenuClient::close));
    }

    /** A warning needs a reason, so the chat box is filled in for the admin to finish and send. */
    private static void startWarning() {
        EditBox box = input;
        close();
        if (box != null) {
            box.setValue("/warn " + name + " ");
            box.moveCursorToEnd(false);
        }
    }

    private static void run(String command) {
        close();
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        if (connection != null) connection.sendCommand(command);
    }

    /** Draws the menu over the open chat. */
    public static void draw(GuiGraphics graphics) {
        canDraw = true;
        if (!open) return;
        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        Window window = mc.getWindow();
        int width = width(font);
        int height = height();
        int x = left(window, width);
        int y = top(window, height);
        // Above the chat and its suggestions.
        graphics.pose().pushPose();
        graphics.pose().translate(0.0F, 0.0F, 500.0F);
        graphics.fill(x, y, x + width, y + height, BACKGROUND);
        graphics.renderOutline(x, y, width, height, BORDER);
        graphics.drawString(font, title, x + PAD, y + PAD + 2, TITLE);
        int hovered = rowAt(mc.mouseHandler.xpos() * window.getGuiScaledWidth() / window.getScreenWidth(),
                mc.mouseHandler.ypos() * window.getGuiScaledHeight() / window.getScreenHeight());
        for (int i = 0; i < items.size(); i++) {
            int rowTop = y + PAD + ROW + i * ROW;
            if (i == hovered) graphics.fill(x + 1, rowTop, x + width - 1, rowTop + ROW, HOVER);
            graphics.drawString(font, items.get(i).label(), x + PAD + 4, rowTop + 2, items.get(i).color());
        }
        graphics.pose().popPose();
    }

    private static int width(Font font) {
        int widest = font.width(title);
        for (Item item : items) widest = Math.max(widest, font.width(item.label()) + 4);
        return widest + PAD * 2;
    }

    private static int height() {
        return PAD * 2 + ROW * (items.size() + 1);
    }

    private static int left(Window window, int width) {
        return Math.max(0, Math.min(menuX + 2, window.getGuiScaledWidth() - width));
    }

    private static int top(Window window, int height) {
        // Chat sits at the bottom, so the menu opens upward when there's no room below.
        int below = menuY + 2;
        if (below + height <= window.getGuiScaledHeight()) return below;
        return Math.max(0, menuY - height - 2);
    }

    private static int rowAt(double x, double y) {
        if (!open) return -1;
        Minecraft mc = Minecraft.getInstance();
        Window window = mc.getWindow();
        int width = width(mc.font);
        int height = height();
        int left = left(window, width);
        int top = top(window, height);
        if (x < left || x >= left + width || y < top || y >= top + height) return -1;
        int row = (int) Math.floor((y - top - PAD - ROW) / ROW);
        // Clicking the title or the margin is inside the menu but does nothing.
        return row >= 0 && row < items.size() ? row : -2;
    }

    /** The chat message under the mouse while the chat is open, worked out the way the game lays it out. */
    private static GuiMessage messageAt(ChatComponent chat, double mouseX, double mouseY, int guiHeight) {
        ChatComponentAccessor access = (ChatComponentAccessor) chat;
        double scale = access.serverutilitycommands$scale();
        if (scale <= 0) return null;
        int width = (int) Math.ceil(access.serverutilitycommands$width() / scale);
        int bottom = (int) Math.floor((guiHeight - 40) / scale);
        int lineHeight = Math.max(1, access.serverutilitycommands$lineHeight());
        double x = mouseX / scale - 4;
        double y = mouseY / scale;
        if (x < -4 || x > width + 8) return null;
        int fromBottom = (int) Math.floor((bottom - y) / lineHeight);
        List<GuiMessage.Line> lines = access.serverutilitycommands$lines();
        int scroll = access.serverutilitycommands$scroll();
        int shown = Math.min(lines.size() - scroll, chat.getLinesPerPage());
        if (fromBottom < 0 || fromBottom >= shown) return null;
        return ClientChat.messageOf(chat, fromBottom + scroll);
    }
}
