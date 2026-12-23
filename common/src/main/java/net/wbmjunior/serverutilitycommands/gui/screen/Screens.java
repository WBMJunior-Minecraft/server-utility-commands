package net.wbmjunior.serverutilitycommands.gui.screen;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;
import net.wbmjunior.serverutilitycommands.gui.Icon;

/** Small pieces the /admin menus share. */
final class Screens {
    private Screens() {}

    static Icon back() {
        return Icon.of(Items.ARROW, "Back");
    }

    /** Runs a command as the viewer, so the game checks their permission and reports the result. */
    static void run(ServerPlayer viewer, String command) {
        viewer.level().getServer().getCommands().performPrefixedCommand(viewer.createCommandSourceStack(), command);
    }

    /**
     * For actions that need typing, like a reason: closes the menu and puts a clickable line in chat
     * that fills in the command, ready to finish.
     */
    static void suggest(ServerPlayer viewer, String what, String command) {
        viewer.closeContainer();
        viewer.sendSystemMessage(Component.literal("[Click to " + what + "]").withStyle(style -> style
                .withColor(ChatFormatting.YELLOW)
                .withClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, command))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal(command)))));
    }
}
