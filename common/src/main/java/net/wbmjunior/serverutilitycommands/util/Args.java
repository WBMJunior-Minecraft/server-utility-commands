package net.wbmjunior.serverutilitycommands.util;

import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;

/**
 * Command argument types that work on every 26.x release. From 26.4 the game rejects Brigadier's
 * own types and wants its wrappers in net.minecraft.commands.arguments.StringArgument instead.
 */
public final class Args {
    private static ArgumentType<String> word;
    private static ArgumentType<String> greedy;

    private Args() {}

    /** One word, letters, digits and _-.+ only. */
    public static synchronized ArgumentType<String> word() {
        if (word == null) word = create("word", StringArgumentType.word());
        return word;
    }

    /** Everything to the end of the command, spaces included. */
    public static synchronized ArgumentType<String> greedy() {
        if (greedy == null) greedy = create("greedyString", StringArgumentType.greedyString());
        return greedy;
    }

    /** A whole number from min to max. */
    @SuppressWarnings("unchecked")
    public static ArgumentType<Integer> integer(int min, int max) {
        try {
            Class<?> wrapper = Class.forName("net.minecraft.commands.arguments.IntegerArgument");
            return (ArgumentType<Integer>) wrapper.getMethod("integer", int.class, int.class).invoke(null, min, max);
        } catch (ClassNotFoundException e) {
            return IntegerArgumentType.integer(min, max);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Couldn't create a number argument", e);
        }
    }

    public static int getInteger(CommandContext<?> ctx, String name) {
        return ctx.getArgument(name, Integer.class);
    }

    @SuppressWarnings("unchecked")
    private static ArgumentType<String> create(String factory, ArgumentType<String> before26_4) {
        try {
            Class<?> wrapper = Class.forName("net.minecraft.commands.arguments.StringArgument");
            return (ArgumentType<String>) wrapper.getMethod(factory).invoke(null);
        } catch (ClassNotFoundException e) {
            return before26_4;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Couldn't create a " + factory + " argument", e);
        }
    }

    public static String getWord(CommandContext<?> ctx, String name) {
        return ctx.getArgument(name, String.class);
    }
}
