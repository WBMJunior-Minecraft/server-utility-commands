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

    @FunctionalInterface
    public interface Source {
        CompletableFuture<com.mojang.brigadier.suggestion.Suggestions> suggest(
                CommandSourceStack source, com.mojang.brigadier.suggestion.SuggestionsBuilder builder);
    }
}
