package net.wbmjunior.serverutilitycommands.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.wbmjunior.serverutilitycommands.compat.Suggestions;
import net.wbmjunior.serverutilitycommands.data.Group;
import net.wbmjunior.serverutilitycommands.group.Groups;
import net.wbmjunior.serverutilitycommands.group.Report;
import net.wbmjunior.serverutilitycommands.group.Targets;
import net.wbmjunior.serverutilitycommands.moderation.PlayerActions;
import net.wbmjunior.serverutilitycommands.util.Args;
import net.wbmjunior.serverutilitycommands.util.Messages;
import net.wbmjunior.serverutilitycommands.util.Perms;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * /group: named lists of players that any player-list argument can use as #name. Groups are saved,
 * keep offline members, and can be changed at any time, so they suit teams that shift during an event.
 */
public final class GroupCommands {
    private static final SuggestionProvider<CommandSourceStack> GROUPS = Suggestions.of((source, builder) -> {
        String typed = builder.getRemaining().toLowerCase(Locale.ROOT);
        for (String name : Groups.all().keySet()) {
            if (name.startsWith(typed)) builder.suggest(name);
        }
        return builder.buildFuture();
    });

    private static final SuggestionProvider<CommandSourceStack> TEAM_COUNTS = numbers("2", "3", "4");
    private static final SuggestionProvider<CommandSourceStack> PICK_COUNTS = numbers("1", "2", "3");

    private static SuggestionProvider<CommandSourceStack> numbers(String... values) {
        return Suggestions.of((source, builder) -> {
            for (String value : values) if (value.startsWith(builder.getRemaining())) builder.suggest(value);
            return builder.buildFuture();
        });
    }

    private GroupCommands() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("group").requires(Perms.require(Perms.GROUP))
                .executes(GroupCommands::help)
                .then(Commands.literal("help").executes(GroupCommands::help))
                .then(Commands.literal("list").executes(GroupCommands::list))
                .then(Commands.literal("show").then(Commands.argument("group", Args.word()).suggests(GROUPS)
                        .executes(GroupCommands::show)))
                .then(Commands.literal("create").then(Commands.argument("group", Args.word())
                        .executes(ctx -> create(ctx, false))
                        .then(Targets.argument("players").executes(ctx -> create(ctx, true)))))
                .then(Commands.literal("add").then(Commands.argument("group", Args.word()).suggests(GROUPS)
                        .then(Targets.argument("players").executes(ctx -> add(ctx, false)))))
                .then(Commands.literal("set").then(Commands.argument("group", Args.word()).suggests(GROUPS)
                        .then(Targets.argument("players").executes(ctx -> add(ctx, true)))))
                .then(Commands.literal("remove").then(Commands.argument("group", Args.word()).suggests(GROUPS)
                        .then(Targets.argument("players").executes(GroupCommands::remove))))
                .then(Commands.literal("clear").then(Commands.argument("group", Args.word()).suggests(GROUPS)
                        .executes(GroupCommands::clear)))
                .then(Commands.literal("delete").then(Commands.argument("group", Args.word()).suggests(GROUPS)
                        .executes(GroupCommands::delete)))
                .then(Commands.literal("rename").then(Commands.argument("group", Args.word()).suggests(GROUPS)
                        .then(Commands.argument("new name", Args.word()).executes(GroupCommands::rename))))
                .then(Commands.literal("split").then(Targets.argument("players")
                        .then(Commands.argument("count", Args.word()).suggests(TEAM_COUNTS)
                                .executes(ctx -> split(ctx, "team"))
                                .then(Commands.argument("prefix", Args.word())
                                        .executes(ctx -> split(ctx, Args.getWord(ctx, "prefix")))))))
                .then(Commands.literal("pick").then(Targets.argument("players")
                        .then(Commands.argument("count", Args.word()).suggests(PICK_COUNTS)
                                .then(Commands.argument("group", Args.word()).suggests(GROUPS)
                                        .executes(GroupCommands::pick))))));
    }

    private static int help(CommandContext<CommandSourceStack> ctx) {
        MutableComponent out = Component.literal("Player groups").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD);
        line(out, "/group list", "every group");
        line(out, "/group show <group>", "who's in a group");
        line(out, "/group add <group> <players>", "adds players, making the group if needed");
        line(out, "/group remove <group> <players>", "takes players out");
        line(out, "/group set <group> <players>", "replaces who's in it");
        line(out, "/group clear | delete | rename <group>", "empties, deletes or renames a group");
        line(out, "/group split <players> <count> [prefix]", "shuffles players into even teams: team1, team2...");
        line(out, "/group pick <players> <count> <group>", "puts random players into a group");
        out.append("\n").append(Messages.info("Anywhere a command takes players, list them with commas: "))
                .append(Component.literal("Alice,Bob,#red,!Carol").withStyle(ChatFormatting.WHITE))
                .append(Messages.info(". ! takes players out. Built in:"));
        for (String[] builtIn : Groups.BUILT_IN_HELP) {
            out.append("\n ").append(Component.literal(builtIn[0]).withStyle(ChatFormatting.AQUA))
                    .append(Messages.info(" " + builtIn[1]));
        }
        out.append("\n").append(Messages.info("Group commands: /bring, /send, /gm, /pvp, /freeze, /mute, /heal, /notify, /announce, /countdown, /each"));
        ctx.getSource().sendSuccess(() -> out, false);
        return 1;
    }

    private static void line(MutableComponent out, String command, String what) {
        String[] words = command.split(" ");
        String fill = words[0] + " " + words[1] + " ";
        out.append("\n ").append(Component.literal(command).withStyle(style -> style.withColor(ChatFormatting.YELLOW)
                        .withClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, fill))
                        .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal("Click to start typing it")))))
                .append(Messages.info(" " + what));
    }

    private static int list(CommandContext<CommandSourceStack> ctx) {
        Map<String, Group> groups = Groups.all();
        if (groups.isEmpty()) {
            ctx.getSource().sendSuccess(() -> Messages.info("No groups yet. /group add <group> <players> makes one"), false);
            return 0;
        }
        MinecraftServer server = ctx.getSource().getServer();
        MutableComponent out = Messages.info("Groups (%d):", groups.size());
        for (Map.Entry<String, Group> e : groups.entrySet()) {
            int online = 0;
            for (String id : e.getValue().members().keySet()) {
                if (server.getPlayerList().getPlayer(UUID.fromString(id)) != null) online++;
            }
            out.append("\n").append(Component.literal("#" + e.getKey()).withStyle(ChatFormatting.AQUA))
                    .append(Messages.info(" %d member%s, %d online ", e.getValue().members().size(),
                            e.getValue().members().size() == 1 ? "" : "s", online))
                    .append(Messages.button("Show", "/group show " + e.getKey(), ChatFormatting.GREEN));
        }
        ctx.getSource().sendSuccess(() -> out, false);
        return groups.size();
    }

    private static Group existing(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        String name = Args.getWord(ctx, "group");
        Group group = Groups.get(name);
        if (group == null) throw Targets.error("There's no group called %s. /group list shows them", name);
        return group;
    }

    private static int show(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        String name = Groups.normalize(Args.getWord(ctx, "group"));
        Group group = existing(ctx);
        MinecraftServer server = ctx.getSource().getServer();
        MutableComponent out = Component.literal("#" + name).withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD)
                .append(Messages.info(" (%d)", group.members().size()));
        if (group.members().isEmpty()) out.append(Messages.info("\nNobody yet"));
        List<Map.Entry<String, String>> members = new ArrayList<>(group.members().entrySet());
        members.sort(Map.Entry.comparingByValue(String.CASE_INSENSITIVE_ORDER));
        for (Map.Entry<String, String> m : members) {
            boolean online = server.getPlayerList().getPlayer(UUID.fromString(m.getKey())) != null;
            out.append("\n ").append(Component.literal(m.getValue()).withStyle(online ? ChatFormatting.WHITE : ChatFormatting.DARK_GRAY))
                    .append(Messages.info(online ? " online " : " offline "))
                    .append(Messages.button("Remove", "/group remove " + name + " " + m.getValue(), ChatFormatting.RED));
        }
        out.append("\n").append(Messages.button("Bring here", "/bring #" + name, ChatFormatting.GREEN))
                .append(" ").append(Messages.button("Freeze", "/freeze #" + name, ChatFormatting.AQUA))
                .append(" ").append(Messages.button("Unfreeze", "/unfreeze #" + name, ChatFormatting.AQUA))
                .append(" ").append(Messages.button("Heal", "/heal #" + name, ChatFormatting.GREEN));
        ctx.getSource().sendSuccess(() -> out, false);
        return group.members().size();
    }

    private static Group createIfMissing(CommandContext<CommandSourceStack> ctx, String name, boolean[] created) throws CommandSyntaxException {
        Group group = Groups.get(name);
        if (group != null) return group;
        String problem = Groups.problemWith(name);
        if (problem != null) throw Targets.error(problem);
        group = new Group(System.currentTimeMillis(), PlayerActions.actor(ctx.getSource()));
        Groups.all().put(Groups.normalize(name), group);
        created[0] = true;
        return group;
    }

    private static int create(CommandContext<CommandSourceStack> ctx, boolean withPlayers) throws CommandSyntaxException {
        String name = Args.getWord(ctx, "group");
        if (Groups.get(name) != null) throw Targets.error("#%s already exists. /group add %s <players> adds to it", Groups.normalize(name), Groups.normalize(name));
        Targets.Picked picked = withPlayers ? Targets.anyone(ctx, "players") : null;
        boolean[] created = {false};
        Group group = createIfMissing(ctx, name, created);
        if (picked != null) for (Targets.Target t : picked.targets()) group.members().put(t.id().toString(), t.name());
        Groups.save();
        String n = Groups.normalize(name);
        ctx.getSource().sendSuccess(() -> picked == null
                ? Messages.success("Made #%s. /group add %s <players> fills it", n, n)
                : Messages.success("Made #%s with %s", n, Report.names(picked.names())), true);
        return 1;
    }

    private static int add(CommandContext<CommandSourceStack> ctx, boolean replace) throws CommandSyntaxException {
        String name = Args.getWord(ctx, "group");
        String n = Groups.normalize(name);
        // A group can list itself, as in /group set red #red,!Bob, so read the players before changing it.
        Targets.Picked picked = Targets.anyone(ctx, "players");
        boolean[] created = {false};
        Group group = createIfMissing(ctx, name, created);
        if (replace) group.members().clear();
        List<String> added = new ArrayList<>();
        for (Targets.Target t : picked.targets()) {
            if (group.members().put(t.id().toString(), t.name()) == null || replace) added.add(t.name());
        }
        Groups.save();
        int size = group.members().size();
        String what = replace ? "#%s is now %s".formatted(n, Report.names(added))
                : added.isEmpty() ? "Everyone listed was already in #" + n
                : "Added %s to #%s%s".formatted(Report.names(added), n, created[0] ? " (new group)" : "");
        ctx.getSource().sendSuccess(() -> Messages.success("%s. It has %d member%s", what, size, size == 1 ? "" : "s"), true);
        return added.size();
    }

    private static int remove(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Group group = existing(ctx);
        String n = Groups.normalize(Args.getWord(ctx, "group"));
        Targets.Picked picked = Targets.anyone(ctx, "players");
        List<String> removed = new ArrayList<>();
        for (Targets.Target t : picked.targets()) {
            if (group.members().remove(t.id().toString()) != null) removed.add(t.name());
        }
        if (removed.isEmpty()) throw Targets.error("None of them are in #%s", n);
        Groups.save();
        int size = group.members().size();
        ctx.getSource().sendSuccess(() -> Messages.success("Took %s out of #%s. It has %d member%s",
                Report.names(removed), n, size, size == 1 ? "" : "s"), true);
        return removed.size();
    }

    private static int clear(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Group group = existing(ctx);
        String n = Groups.normalize(Args.getWord(ctx, "group"));
        int was = group.members().size();
        group.members().clear();
        Groups.save();
        ctx.getSource().sendSuccess(() -> Messages.success("Emptied #%s (it had %d)", n, was), true);
        return was;
    }

    private static int delete(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        existing(ctx);
        String n = Groups.normalize(Args.getWord(ctx, "group"));
        Groups.all().remove(n);
        Groups.save();
        ctx.getSource().sendSuccess(() -> Messages.success("Deleted #%s", n), true);
        return 1;
    }

    private static int rename(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Group group = existing(ctx);
        String from = Groups.normalize(Args.getWord(ctx, "group"));
        String to = Args.getWord(ctx, "new name");
        String problem = Groups.problemWith(to);
        if (problem != null) throw Targets.error(problem);
        String t = Groups.normalize(to);
        if (Groups.get(t) != null) throw Targets.error("#%s already exists", t);
        Groups.all().remove(from);
        Groups.all().put(t, group);
        Groups.save();
        ctx.getSource().sendSuccess(() -> Messages.success("Renamed #%s to #%s", from, t), true);
        return 1;
    }

    private static int count(CommandContext<CommandSourceStack> ctx, int max) throws CommandSyntaxException {
        String text = Args.getWord(ctx, "count");
        try {
            int n = Integer.parseInt(text);
            if (n >= 1 && n <= max) return n;
        } catch (NumberFormatException ignored) {
            // Falls through to the message.
        }
        throw Targets.error("Pick a number from 1 to %d", max);
    }

    private static int split(CommandContext<CommandSourceStack> ctx, String prefix) throws CommandSyntaxException {
        Targets.Picked picked = Targets.online(ctx, "players");
        int teams = count(ctx, Math.max(1, Math.min(16, picked.size())));
        String p = Groups.normalize(prefix);
        List<String> names = new ArrayList<>();
        for (int i = 1; i <= teams; i++) {
            String problem = Groups.problemWith(p + i);
            if (problem != null) throw Targets.error(problem);
            names.add(p + i);
        }
        List<Targets.Target> shuffled = new ArrayList<>(picked.targets());
        Collections.shuffle(shuffled, ThreadLocalRandom.current());
        // Fill the teams first, so each team only has the players dealt to it.
        List<Group> groups = new ArrayList<>();
        boolean[] ignored = {false};
        for (String name : names) {
            Group group = createIfMissing(ctx, name, ignored);
            group.members().clear();
            groups.add(group);
        }
        for (int i = 0; i < shuffled.size(); i++) {
            Targets.Target t = shuffled.get(i);
            groups.get(i % teams).members().put(t.id().toString(), t.name());
        }
        Groups.save();
        MutableComponent out = Messages.success("Split %d players into %d teams%s:", shuffled.size(), teams, Report.offline(picked));
        for (int i = 0; i < teams; i++) {
            out.append("\n ").append(Component.literal("#" + names.get(i)).withStyle(ChatFormatting.AQUA))
                    .append(Messages.info(" " + Report.names(new ArrayList<>(groups.get(i).members().values()))));
        }
        ctx.getSource().sendSuccess(() -> out, true);
        return teams;
    }

    private static int pick(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Targets.Picked picked = Targets.online(ctx, "players");
        int n = count(ctx, picked.size());
        String name = Args.getWord(ctx, "group");
        List<Targets.Target> shuffled = new ArrayList<>(picked.targets());
        Collections.shuffle(shuffled, ThreadLocalRandom.current());
        List<Targets.Target> chosen = shuffled.subList(0, n);
        boolean[] created = {false};
        Group group = createIfMissing(ctx, name, created);
        group.members().clear();
        List<String> names = new ArrayList<>();
        for (Targets.Target t : chosen) {
            group.members().put(t.id().toString(), t.name());
            names.add(t.name());
        }
        Groups.save();
        String g = Groups.normalize(name);
        ctx.getSource().sendSuccess(() -> Messages.success("Picked %s for #%s", Report.names(names), g), true);
        return n;
    }
}
