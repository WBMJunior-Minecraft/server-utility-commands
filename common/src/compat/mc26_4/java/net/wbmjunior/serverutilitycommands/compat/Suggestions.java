package net.wbmjunior.serverutilitycommands.compat;

import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.ServerPlayerSuggestionContext;
import net.minecraft.commands.suggestions.ServerOnlyCustomSuggestion;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.concurrent.CompletableFuture;

/**
 * 26.4 and later: the game only accepts its own suggestion types, so ours is a server-only
 * suggestion (the client asks the server, as with vanilla's own dynamic suggestions).
 * The game completes a player's typing with a suggestion context rather than a command source,
 * so the player's own command source is made from it.
 */
public final class Suggestions {
    private Suggestions() {}

    public static SuggestionProvider<CommandSourceStack> of(Source source) {
        ServerOnlyCustomSuggestion custom = (server, context, builder) ->
                source.suggest(sourceFor(server, context.getSource()), builder);
        return custom.<CommandSourceStack>toBrigadier();
    }

    private static CommandSourceStack sourceFor(MinecraftServer server, Object from) {
        if (from instanceof CommandSourceStack stack) return stack;
        if (from instanceof SuggestionContext context && context.entity() instanceof ServerPlayer player) {
            return player.createCommandSourceStack();
        }
        return server.createCommandSourceStack();
    }

    /** What the game offers a player for the given text (without the slash), as their client would see it. */
    public static CompletableFuture<com.mojang.brigadier.suggestion.Suggestions> complete(CommandSourceStack source, String input) {
        ServerPlayer player = source.getPlayer();
        if (player == null) return com.mojang.brigadier.suggestion.Suggestions.empty();
        return source.getServer().getCommands().suggestionBox()
                .parse(input, new ServerPlayerSuggestionContext(player))
                .computeSuggestions();
    }

    /** Whether the game reads the whole text (without the slash) as a command this source could run. */
    public static boolean parses(CommandSourceStack source, String input) {
        try {
            source.getServer().getCommands().parseBox().parse(input, net.minecraft.commands.ParseContext.of(source)).unpack();
            return true;
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
            return false;
        }
    }

    /** The game's own argument behind a command argument, which 26.4 wraps. */
    public static Object argument(com.mojang.brigadier.arguments.ArgumentType<?> type) {
        return type instanceof net.minecraft.commands.arguments.SerializableArgument.BrigadierWrapper<?> wrapper ? wrapper.argument() : type;
    }


    /**
     * Arguments in the command list a player's client gets that look the same to the game (same name, type,
     * children and runnability) while only some of them complete. Some clients keep one node per look and
     * so lose the completion of the others.
     */
    public static java.util.List<String> lookAlikeArguments(ServerPlayer player) {
        java.util.Map<String, java.util.Set<Boolean>> completes = new java.util.HashMap<>();
        java.util.Map<String, java.util.List<String>> where = new java.util.HashMap<>();
        walk(treeRoot(player), "", new ServerPlayerSuggestionContext(player), completes, where);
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
        try {
            java.lang.reflect.Field field = net.minecraft.commands.CommandBox.class.getDeclaredField("dispatcher");
            field.setAccessible(true);
            return ((com.mojang.brigadier.CommandDispatcher<?>) field.get(player.level().getServer().getCommands().suggestionBox())).getRoot();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    @FunctionalInterface
    public interface Source {
        CompletableFuture<com.mojang.brigadier.suggestion.Suggestions> suggest(
                CommandSourceStack source, com.mojang.brigadier.suggestion.SuggestionsBuilder builder);
    }
}
