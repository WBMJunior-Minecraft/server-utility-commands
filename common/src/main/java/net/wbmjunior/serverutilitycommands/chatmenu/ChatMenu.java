package net.wbmjunior.serverutilitycommands.chatmenu;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.tree.CommandNode;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerPlayer;
import net.wbmjunior.serverutilitycommands.ServerUtilityCommands;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

/**
 * The server half of the right-click chat menu. Admins who have this mod in their own game can
 * right-click a player's chat message to act on it. The server only tells their game which actions
 * they may use; each action is an ordinary command, so the server checks permission again when it runs.
 */
public final class ChatMenu {
    public static final String DELETE = "delete";
    public static final String DELETE_RECENT = "delete_recent";
    public static final String MUTE = "mute";
    public static final String WARN = "warn";
    public static final String KICK = "kick";
    public static final String ADMIN = "admin";

    /**
     * Sends the payload to a player if their game understands it. Each loader sets this; until then
     * nothing is sent.
     */
    public static BiConsumer<ServerPlayer, ChatMenuPayload> sender = (player, payload) -> {};

    /** The server's commands, noted when this mod adds its own, so actions can be checked against them. */
    private static volatile CommandDispatcher<CommandSourceStack> dispatcher;

    private ChatMenu() {}

    public static void setDispatcher(CommandDispatcher<CommandSourceStack> commands) {
        dispatcher = commands;
    }

    /** The menu actions this player may use, judged by whether they may run each action's command. */
    public static List<String> actionsFor(ServerPlayer player) {
        CommandSourceStack source = player.createCommandSourceStack();
        List<String> out = new ArrayList<>();
        if (canUse(source, "delchat")) {
            out.add(DELETE);
            out.add(DELETE_RECENT);
        }
        if (canUse(source, "mute")) out.add(MUTE);
        if (canUse(source, "warn")) out.add(WARN);
        if (canUse(source, "kick")) out.add(KICK);
        if (canUse(source, "admin")) out.add(ADMIN);
        return out;
    }

    /**
     * Tells the player's game which actions it may offer. Called whenever the server sends them their
     * command list, which happens on joining and whenever their permissions change.
     */
    public static void send(ServerPlayer player) {
        try {
            sender.accept(player, new ChatMenuPayload(actionsFor(player)));
        } catch (RuntimeException e) {
            ServerUtilityCommands.LOG.warn("Couldn't send the chat menu actions to {}", player.getScoreboardName(), e);
        }
    }

    private static boolean canUse(CommandSourceStack source, String command) {
        CommandDispatcher<CommandSourceStack> commands = dispatcher;
        if (commands == null) return false;
        CommandNode<CommandSourceStack> node = commands.getRoot().getChild(command);
        return node != null && node.canUse(source);
    }
}
