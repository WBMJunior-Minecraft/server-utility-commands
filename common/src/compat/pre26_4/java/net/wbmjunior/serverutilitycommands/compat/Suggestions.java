package net.wbmjunior.serverutilitycommands.compat;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerPlayer;

import java.util.concurrent.CompletableFuture;

/** 26.1 to 26.3: any Brigadier suggestion provider is accepted. */
public final class Suggestions {
    private Suggestions() {}

    public static SuggestionProvider<CommandSourceStack> of(Source source) {
        return (context, builder) -> source.suggest(context.getSource(), builder);
    }

    /** What the game offers a player for the given text (without the slash), as their client would see it. */
    public static CompletableFuture<com.mojang.brigadier.suggestion.Suggestions> complete(CommandSourceStack source, String input) {
        CommandDispatcher<CommandSourceStack> dispatcher = source.getServer().getCommands().getDispatcher();
        return dispatcher.getCompletionSuggestions(dispatcher.parse(input, source));
    }

    /** Whether the game reads the whole text (without the slash) as a command this source could run. */
    public static boolean parses(CommandSourceStack source, String input) {
        var parse = source.getServer().getCommands().getDispatcher().parse(input, source);
        return !parse.getReader().canRead() && parse.getExceptions().isEmpty()
                && com.mojang.brigadier.context.ContextChain.tryFlatten(parse.getContext().build(input)).isPresent();
    }

    /** The game's own argument behind a command argument; before 26.4 it isn't wrapped. */
    public static Object argument(com.mojang.brigadier.arguments.ArgumentType<?> type) {
        return type;
    }

    @FunctionalInterface
    public interface Source {
        CompletableFuture<com.mojang.brigadier.suggestion.Suggestions> suggest(
                CommandSourceStack source, com.mojang.brigadier.suggestion.SuggestionsBuilder builder);
    }

    /**
     * Arguments in the command list a player's client gets that look the same to the game (same name, type,
     * children and runnability) while only some of them complete. Some clients keep one node per look and
     * so lose the completion of the others.
     */
    public static java.util.List<String> lookAlikeArguments(ServerPlayer player) {
        java.util.Map<String, java.util.Set<Boolean>> completes = new java.util.HashMap<>();
        java.util.Map<String, java.util.List<String>> where = new java.util.HashMap<>();
        walk(treeRoot(player), "", player.createCommandSourceStack(), completes, where);
        java.util.List<String> out = new java.util.ArrayList<>();
        completes.forEach((look, kinds) -> { if (kinds.size() > 1) out.add(String.join(", ", where.get(look))); });
        java.util.Collections.sort(out);
        return out;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static String walk(com.mojang.brigadier.tree.CommandNode node, String path, Object filter,
                               java.util.Map<String, java.util.Set<Boolean>> completes, java.util.Map<String, java.util.List<String>> where) {
        StringBuilder look = new StringBuilder(node.getName()).append(node.getCommand() != null ? "!" : "");
        if (node instanceof com.mojang.brigadier.tree.ArgumentCommandNode arg) look.append(':').append(argument(arg.getType()));
        look.append('(');
        for (Object child : node.getChildren()) {
            com.mojang.brigadier.tree.CommandNode c = (com.mojang.brigadier.tree.CommandNode) child;
            if (!c.canUse(filter)) continue;
            look.append(walk(c, path + " " + c.getName(), filter, completes, where)).append(',');
        }
        look.append(')');
        String key = look.toString();
        if (node instanceof com.mojang.brigadier.tree.ArgumentCommandNode arg && node.getRedirect() == null) {
            completes.computeIfAbsent(key, k -> new java.util.HashSet<>()).add(arg.getCustomSuggestions() != null);
            where.computeIfAbsent(key, k -> new java.util.ArrayList<>()).add(path.trim());
        }
        return key;
    }

    private static com.mojang.brigadier.tree.RootCommandNode<?> treeRoot(ServerPlayer player) {
        return player.level().getServer().getCommands().getDispatcher().getRoot();
    }
}
