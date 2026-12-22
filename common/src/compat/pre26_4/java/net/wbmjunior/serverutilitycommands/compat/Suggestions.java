package net.wbmjunior.serverutilitycommands.compat;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.commands.CommandSourceStack;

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
}
