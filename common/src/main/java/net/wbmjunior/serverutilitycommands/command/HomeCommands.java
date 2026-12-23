package net.wbmjunior.serverutilitycommands.command;

import com.mojang.brigadier.CommandDispatcher;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.wbmjunior.serverutilitycommands.compat.Suggestions;
import net.wbmjunior.serverutilitycommands.data.PlayerData;
import net.wbmjunior.serverutilitycommands.data.PlayerDataStore;
import net.wbmjunior.serverutilitycommands.data.StoredLocation;
import net.wbmjunior.serverutilitycommands.teleport.Teleports;
import net.wbmjunior.serverutilitycommands.util.Args;
import net.wbmjunior.serverutilitycommands.util.Messages;
import net.wbmjunior.serverutilitycommands.util.Perms;
import net.wbmjunior.serverutilitycommands.config.Config;

import java.util.Map;

/** /sethome [name], /home [name], /delhome <name>, /homes */
public final class HomeCommands {
    public static final String DEFAULT_HOME = "home";
    /** How many homes this player may set, or -1 for no limit. */
    public static int maxHomes(ServerPlayer player) {
        return Perms.has(player, Perms.HOMES_UNLIMITED) ? -1 : Config.get().homes.max;
    }

    private static final SuggestionProvider<CommandSourceStack> OWN_HOMES = Suggestions.of((source, builder) -> {
        ServerPlayer player = source.getPlayer();
        if (player == null) return builder.buildFuture();
        String typed = builder.getRemaining().toLowerCase(java.util.Locale.ROOT);
        for (String name : PlayerDataStore.get(player.getUUID()).homes().keySet()) {
            if (name.startsWith(typed)) builder.suggest(name);
        }
        return builder.buildFuture();
    });

    private HomeCommands() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("sethome").requires(Perms.require(Perms.HOME))
                .executes(ctx -> setHome(ctx, DEFAULT_HOME))
                .then(Commands.argument("home", Args.word())
                        .suggests(OWN_HOMES)
                        .executes(ctx -> setHome(ctx, Args.getWord(ctx, "home")))));

        dispatcher.register(Commands.literal("home").requires(Perms.require(Perms.HOME))
                .executes(ctx -> home(ctx, null))
                .then(Commands.argument("home", Args.word())
                        .suggests(OWN_HOMES)
                        .executes(ctx -> home(ctx, Args.getWord(ctx, "home")))));

        dispatcher.register(Commands.literal("delhome").requires(Perms.require(Perms.HOME))
                .then(Commands.argument("home", Args.word())
                        .suggests(OWN_HOMES)
                        .executes(ctx -> delHome(ctx, Args.getWord(ctx, "home")))));

        dispatcher.register(Commands.literal("homes").requires(Perms.require(Perms.HOME)).executes(HomeCommands::listHomes));
    }

    private static int setHome(CommandContext<CommandSourceStack> ctx, String name) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        PlayerData data = PlayerDataStore.get(player.getUUID());
        String key = name.toLowerCase(java.util.Locale.ROOT);

        int max = maxHomes(player);
        if (!data.homes().containsKey(key) && max >= 0 && data.homes().size() >= max) {
            ctx.getSource().sendFailure(Messages.error(max == 0 ? "Homes are turned off on this server"
                    : "You already have %d homes. Delete one with /delhome first", max));
            return 0;
        }

        StoredLocation here = StoredLocation.of(player);
        data.homes().put(key, here);
        PlayerDataStore.save(player.getUUID());
        ctx.getSource().sendSuccess(() -> Messages.success("Home '%s' set at %s", key, here.describe()), false);
        return 1;
    }

    private static int home(CommandContext<CommandSourceStack> ctx, String name) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        Map<String, StoredLocation> homes = PlayerDataStore.get(player.getUUID()).homes();

        if (homes.isEmpty()) {
            ctx.getSource().sendFailure(Messages.error("You have no homes yet. Set one with /sethome"));
            return 0;
        }

        String key;
        if (name != null) {
            key = name.toLowerCase(java.util.Locale.ROOT);
        } else if (homes.containsKey(DEFAULT_HOME) || homes.size() > 1) {
            key = DEFAULT_HOME;
        } else {
            // With a single home, plain /home goes there whatever its name.
            key = homes.keySet().iterator().next();
        }

        StoredLocation home = homes.get(key);
        if (home == null) {
            ctx.getSource().sendFailure(Messages.error("You have no home called '%s'. Your homes: %s", key, String.join(", ", homes.keySet())));
            return 0;
        }

        ServerLevel level = home.level(ctx.getSource().getServer());
        if (level == null) {
            ctx.getSource().sendFailure(Messages.error("Home '%s' is in a dimension that no longer exists (%s)", key, home.dimension()));
            return 0;
        }

        Teleports.teleport(player, level, home.x(), home.y(), home.z(), home.yaw(), home.pitch());
        ctx.getSource().sendSuccess(() -> Messages.success("Welcome to '%s'", key), false);
        return 1;
    }

    private static int delHome(CommandContext<CommandSourceStack> ctx, String name) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        String key = name.toLowerCase(java.util.Locale.ROOT);
        if (PlayerDataStore.get(player.getUUID()).homes().remove(key) == null) {
            ctx.getSource().sendFailure(Messages.error("You have no home called '%s'", key));
            return 0;
        }
        PlayerDataStore.save(player.getUUID());
        ctx.getSource().sendSuccess(() -> Messages.success("Deleted home '%s'", key), false);
        return 1;
    }

    private static int listHomes(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        Map<String, StoredLocation> homes = PlayerDataStore.get(player.getUUID()).homes();
        if (homes.isEmpty()) {
            ctx.getSource().sendFailure(Messages.error("You have no homes yet. Set one with /sethome"));
            return 0;
        }
        MutableComponent line = (maxHomes(player) < 0 ? Messages.info("Homes (%d): ", homes.size())
                : Messages.info("Homes (%d/%d): ", homes.size(), maxHomes(player)));
        boolean first = true;
        for (String key : homes.keySet()) {
            if (!first) line.append(Component.literal(" "));
            line.append(Messages.button(key, "/home " + key, net.minecraft.ChatFormatting.AQUA));
            first = false;
        }
        ctx.getSource().sendSuccess(() -> line, false);
        return homes.size();
    }
}
