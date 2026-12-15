package net.wbmjunior.serverutilitycommands.gui.screen;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;
import net.wbmjunior.serverutilitycommands.gui.Gui;
import net.wbmjunior.serverutilitycommands.gui.Icon;
import net.wbmjunior.serverutilitycommands.moderation.ChatLog;
import net.wbmjunior.serverutilitycommands.util.Durations;
import net.wbmjunior.serverutilitycommands.util.Messages;

import java.util.ArrayList;
import java.util.List;

/**
 * The newest chat messages, newest first. Clicking one deletes it from everyone's chat; shift-clicking
 * deletes everything that player said recently.
 */
public final class RecentChatGui extends Gui {
    public static final int BACK = 45, ABOUT = 49;
    private static final int LINE = 36, LINES = 4;

    public RecentChatGui(ServerPlayer viewer) {
        super(viewer, 6);
    }

    @Override
    protected Component title() {
        return Component.literal("Recent chat");
    }

    @Override
    protected void draw() {
        List<ChatLog.Entry> entries = ChatLog.recent();
        int slot = 0;
        for (ChatLog.Entry entry : entries) {
            if (slot >= 45) break;
            set(slot++, icon(entry), entry.deleted() ? null : c -> {
                List<ChatLog.Entry> picked = c.shift() ? ChatLog.from(entry.senderName()) : List.of(entry);
                int deleted = ChatLog.delete(viewer.level().getServer(), picked, viewer.getScoreboardName());
                viewer.createCommandSourceStack().sendSuccess(() -> Messages.success(deleted == 1
                                ? "Deleted %s's message from everyone's chat"
                                : "Deleted %s's last " + deleted + " messages from everyone's chat", entry.senderName()),
                        true);
            });
        }
        if (slot == 0) set(22, Icon.of(Items.PAPER, "Nobody has chatted yet"));
        set(ABOUT, Icon.of(Items.BOOK, "Deleting chat")
                .line("Deleting removes a message from").line("every online player's chat.")
                .line("Messages without a signature").line("only disappear for players who")
                .line("have Server Utility Commands.").blank()
                .line("Keeps the last " + ChatLog.KEEP + " messages").line("Older ones: /chatlog <player>"));
        set(BACK, Screens.back(), c -> show(new AdminHome(viewer)));
    }

    private Icon icon(ChatLog.Entry entry) {
        ServerPlayer online = viewer.level().getServer().getPlayerList().getPlayer(entry.sender());
        Component name = Component.literal(entry.senderName()).withStyle(entry.deleted() ? ChatFormatting.DARK_GRAY : ChatFormatting.WHITE);
        Icon icon = entry.deleted() ? Icon.of(Items.GUNPOWDER, name)
                : online != null ? Icon.head(online, name) : Icon.of(Items.PAPER, name);
        for (String line : wrap(entry.text())) icon.line(line, entry.deleted() ? ChatFormatting.DARK_GRAY : ChatFormatting.WHITE);
        icon.blank().line(Durations.ago(entry.sentAt()) + ", " + entry.where());
        if (entry.deleted()) return icon.line("Deleted by " + entry.deletedBy(), ChatFormatting.RED);
        if (!entry.signed()) icon.line("Not signed: only removed for players", ChatFormatting.YELLOW)
                .line("who have Server Utility Commands", ChatFormatting.YELLOW);
        return icon.blank().hint("Click to delete it for everyone")
                .hint("Shift-click: delete all of " + entry.senderName() + "'s");
    }

    /** Splits the message into short lines for the item tooltip, cutting it off after a few. */
    static List<String> wrap(String text) {
        List<String> out = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : text.split(" ")) {
            while (word.length() > LINE) {
                if (!line.isEmpty()) {
                    out.add(line.toString());
                    line.setLength(0);
                }
                out.add(word.substring(0, LINE));
                word = word.substring(LINE);
            }
            if (line.length() + word.length() + 1 > LINE && !line.isEmpty()) {
                out.add(line.toString());
                line.setLength(0);
            }
            if (!line.isEmpty()) line.append(' ');
            line.append(word);
        }
        if (!line.isEmpty()) out.add(line.toString());
        if (out.size() > LINES) {
            out = new ArrayList<>(out.subList(0, LINES));
            out.set(LINES - 1, out.get(LINES - 1) + "...");
        }
        return out;
    }
}
