package net.wbmjunior.serverutilitycommands.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.wbmjunior.serverutilitycommands.compat.Suggestions;
import net.wbmjunior.serverutilitycommands.moderation.ChatLog;
import net.wbmjunior.serverutilitycommands.util.Args;
import net.wbmjunior.serverutilitycommands.util.Durations;
import net.wbmjunior.serverutilitycommands.util.Messages;
import net.wbmjunior.serverutilitycommands.util.Perms;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * /chatlog shows recent chat with a Delete button on each message, and /delchat removes a player's
 * messages from everyone's chat after they were sent.
 */
public final class ChatCommands {
    private static final int SHOWN = 15;
    private static final SuggestionProvider<CommandSourceStack> SENDERS = Suggestions.of((source, builder) -> {
        String typed = builder.getRemaining().toLowerCase(Locale.ROOT);
        for (String name : ChatLog.senders()) {
            if (name.toLowerCase(Locale.ROOT).startsWith(typed)) builder.suggest(name);
        }
        return builder.buildFuture();
    });

    private ChatCommands() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("chatlog").requires(Perms.require(Perms.DELETE_CHAT))
                .executes(ctx -> list(ctx, null))
                .then(Commands.argument("player", Args.word()).suggests(SENDERS)
                        .executes(ctx -> list(ctx, Args.getWord(ctx, "player")))));
        dispatcher.register(Commands.literal("delchat").requires(Perms.require(Perms.DELETE_CHAT))
                .then(Commands.literal("id").then(Commands.argument("id", Args.integer(1, Integer.MAX_VALUE))
                        .executes(ChatCommands::deleteOne)))
                // What the right-click chat menu runs: the message named by the start of its key.
                .then(Commands.literal("key").then(Commands.argument("key", Args.word())
                        .executes(ChatCommands::deleteByKey)))
                .then(Commands.argument("player", Args.word()).suggests(SENDERS)
                        .executes(ctx -> deleteFrom(ctx, 1))
                        .then(Commands.literal("all").executes(ctx -> deleteFrom(ctx, Integer.MAX_VALUE)))
                        .then(Commands.argument("count", Args.integer(1, ChatLog.KEEP))
                                .executes(ctx -> deleteFrom(ctx, Args.getInteger(ctx, "count"))))));
    }

    private static int list(CommandContext<CommandSourceStack> ctx, String player) {
        List<ChatLog.Entry> entries = player == null ? ChatLog.recent() : ChatLog.from(player);
        if (entries.isEmpty()) {
            ctx.getSource().sendSuccess(() -> Messages.info(player == null
                    ? "No chat to show yet" : "No recent chat from " + player), false);
            return 0;
        }
        List<ChatLog.Entry> shown = new ArrayList<>(entries.subList(0, Math.min(SHOWN, entries.size())));
        java.util.Collections.reverse(shown);
        MutableComponent out = Component.literal(player == null ? "Recent chat" : "Recent chat from " + player)
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
                .append(Messages.info(" (newest at the bottom)"));
        for (ChatLog.Entry entry : shown) out.append("\n").append(line(entry));
        if (player != null) {
            out.append("\n").append(Messages.button("Delete all of " + player + "'s", "/delchat " + player + " all", ChatFormatting.RED));
        } else if (entries.size() > SHOWN) {
            out.append("\n").append(Messages.info("Older messages: /chatlog <player>"));
        }
        ctx.getSource().sendSuccess(() -> out, false);
        return shown.size();
    }

    private static MutableComponent line(ChatLog.Entry entry) {
        MutableComponent details = Component.literal(Durations.ago(entry.sentAt()) + ", " + entry.where());
        if (!entry.signed()) {
            details.append("\nNot signed: only removed for players who have Server Utility Commands");
        }
        MutableComponent out = Component.empty();
        if (entry.deleted()) {
            out.append(Component.literal("[Deleted] ").withStyle(ChatFormatting.DARK_GRAY));
        } else {
            out.append(Messages.button("Delete", "/delchat id " + entry.id(), ChatFormatting.RED)).append(" ");
        }
        MutableComponent said = Component.literal(entry.senderName() + ": ").withStyle(ChatFormatting.WHITE)
                .append(Component.literal(entry.text()).withStyle(ChatFormatting.GRAY));
        if (entry.deleted()) {
            said.withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.STRIKETHROUGH);
            details.append("\nDeleted by " + entry.deletedBy());
        }
        said.withStyle(style -> style.withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, details)));
        return out.append(said);
    }

    private static int deleteOne(CommandContext<CommandSourceStack> ctx) {
        return delete(ctx, ChatLog.byId(Args.getInteger(ctx, "id")));
    }

    private static int deleteByKey(CommandContext<CommandSourceStack> ctx) {
        return delete(ctx, ChatLog.byKey(Args.getWord(ctx, "key")));
    }

    private static int delete(CommandContext<CommandSourceStack> ctx, ChatLog.Entry entry) {
        if (entry == null) {
            ctx.getSource().sendFailure(Messages.error("That message is too old to delete now"));
            return 0;
        }
        if (entry.deleted()) {
            ctx.getSource().sendFailure(Messages.error("%s already deleted that message", entry.deletedBy()));
            return 0;
        }
        ChatLog.delete(ctx.getSource().getServer(), List.of(entry), ctx.getSource().getTextName());
        ctx.getSource().sendSuccess(() -> Messages.success("Deleted %s's message from everyone's chat", entry.senderName())
                .append(unsignedNote(List.of(entry))), true);
        return 1;
    }

    private static int deleteFrom(CommandContext<CommandSourceStack> ctx, int count) {
        String player = Args.getWord(ctx, "player");
        List<ChatLog.Entry> picked = new ArrayList<>();
        for (ChatLog.Entry entry : ChatLog.from(player)) {
            if (picked.size() >= count) break;
            if (!entry.deleted()) picked.add(entry);
        }
        if (picked.isEmpty()) {
            ctx.getSource().sendFailure(Messages.error("%s has no recent chat left to delete", player));
            return 0;
        }
        String name = picked.getFirst().senderName();
        int deleted = ChatLog.delete(ctx.getSource().getServer(), picked, ctx.getSource().getTextName());
        ctx.getSource().sendSuccess(() -> Messages.success(deleted == 1
                        ? "Deleted %s's last message from everyone's chat"
                        : "Deleted %s's last " + deleted + " messages from everyone's chat", name)
                .append(unsignedNote(picked)), true);
        return deleted;
    }

    /** Says so when some of the messages can only be removed for players who have this mod. */
    static MutableComponent unsignedNote(List<ChatLog.Entry> entries) {
        for (ChatLog.Entry entry : entries) {
            if (!entry.signed()) {
                return Component.literal(". Messages without a signature only disappear for players who have Server Utility Commands installed")
                        .withStyle(ChatFormatting.YELLOW);
            }
        }
        return Component.empty();
    }
}
