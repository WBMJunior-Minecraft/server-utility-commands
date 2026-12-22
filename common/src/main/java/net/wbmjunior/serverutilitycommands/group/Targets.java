package net.wbmjunior.serverutilitycommands.group;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.context.ParsedCommandNode;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.ScoreHolderArgument;
import net.minecraft.commands.arguments.selector.EntitySelector;
import net.minecraft.commands.arguments.selector.EntitySelectorParser;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.entity.Entity;
import net.minecraft.server.players.NameAndId;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.wbmjunior.serverutilitycommands.compat.Suggestions;
import net.wbmjunior.serverutilitycommands.data.Group;
import net.wbmjunior.serverutilitycommands.util.Perms;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Player lists for commands: one word of entries split by commas, like {@code Alice,Bob},
 * {@code #red,#blue}, {@code #all,!#staff} or {@code Carol,@a[distance=..10]}.
 * <ul>
 *   <li>a player's name</li>
 *   <li>{@code #name}, a group made with /group, or a built-in one such as {@code #all} (see {@link Groups#BUILT_IN_HELP})</li>
 *   <li>a vanilla selector such as {@code @a[team=red]}</li>
 *   <li>{@code !} before any of these takes those players out again</li>
 * </ul>
 * The argument is the game's own scoreboard-holder argument, which vanilla clients understand and which
 * reads everything up to the next space, so commas, # and ! reach the server untouched. It also takes every
 * selector the game has, @s included. The game can only read a selector at the very start when nothing
 * follows it, so in a list a selector goes after another entry.
 * <p>The same lists work in vanilla commands like /give and /tp; see {@link GroupSelector}.
 */
public final class Targets {
    /** One player picked by a list. player is null when they're offline. */
    public record Target(UUID id, String name, ServerPlayer player) {
        public boolean online() {
            return player != null;
        }
    }

    /** What a list picked. offline counts group members left out because the command needs them online. */
    public record Picked(List<Target> targets, int offline) {
        public List<ServerPlayer> players() {
            List<ServerPlayer> out = new ArrayList<>();
            for (Target t : targets) if (t.player() != null) out.add(t.player());
            return out;
        }

        public List<String> names() {
            List<String> out = new ArrayList<>();
            for (Target t : targets) out.add(t.name());
            return out;
        }

        public int size() {
            return targets.size();
        }
    }

    private static final SuggestionProvider<CommandSourceStack> SUGGEST = Suggestions.of(Targets::suggest);

    private Targets() {}

    /**
     * A player-list argument with tab completion for names, groups and the built-in lists. It used to be the
     * game's player-name argument, but that one refuses @s, @n and @e[type=player].
     */
    public static RequiredArgumentBuilder<CommandSourceStack, ?> argument(String name) {
        return Commands.argument(name, ScoreHolderArgument.scoreHolders()).suggests(SUGGEST);
    }

    /** Whether a command source may use selectors, which player lists count as. */
    public static boolean canUseSelectors(CommandSourceStack source) {
        return source.permissions().hasPermission(Permissions.COMMANDS_ENTITY_SELECTORS);
    }

    /** The players a list argument picked. Online-only: offline group members are skipped and counted. */
    public static Picked online(CommandContext<CommandSourceStack> ctx, String argument) throws CommandSyntaxException {
        return resolve(ctx.getSource(), raw(ctx, argument), false);
    }

    /** Like {@link #online} but offline players are kept, for things like mutes and warnings. */
    public static Picked anyone(CommandContext<CommandSourceStack> ctx, String argument) throws CommandSyntaxException {
        return resolve(ctx.getSource(), raw(ctx, argument), true);
    }

    /** The text typed for an argument. */
    public static String raw(CommandContext<CommandSourceStack> ctx, String argument) {
        for (CommandContext<CommandSourceStack> c = ctx; c != null; c = c.getChild()) {
            for (ParsedCommandNode<CommandSourceStack> node : c.getNodes()) {
                if (node.getNode().getName().equals(argument)) return node.getRange().get(c.getInput());
            }
        }
        throw new IllegalArgumentException("No argument called " + argument);
    }

    public static CommandSyntaxException error(String text, Object... args) {
        return new SimpleCommandExceptionType(Component.literal(text.formatted(args))).create();
    }

    public static Picked resolve(CommandSourceStack source, String text, boolean keepOffline) throws CommandSyntaxException {
        MinecraftServer server = source.getServer();
        Map<UUID, Target> picked = new LinkedHashMap<>();
        Map<UUID, Target> removed = new LinkedHashMap<>();
        int[] offline = {0};
        int random = -1;
        for (String part : split(text)) {
            if (part.isEmpty()) continue;
            boolean exclude = part.startsWith("!");
            String entry = exclude ? part.substring(1) : part;
            if (entry.isEmpty()) throw error("Put a name, #group or selector after the !");
            if (!exclude && entry.toLowerCase(Locale.ROOT).startsWith("#random")) {
                random = randomCount(entry);
                continue;
            }
            Map<UUID, Target> into = exclude ? removed : picked;
            // Taking someone out of a list doesn't need them online.
            add(source, server, entry, keepOffline || exclude, into, exclude ? new int[1] : offline);
        }
        for (UUID id : removed.keySet()) picked.remove(id);
        List<Target> out = new ArrayList<>(picked.values());
        if (random >= 0) {
            if (text.trim().toLowerCase(Locale.ROOT).startsWith("#random") && split(text).size() == 1) {
                // On its own, #random:3 picks from everyone online.
                for (ServerPlayer p : server.getPlayerList().getPlayers()) out.add(of(p));
            }
            Collections.shuffle(out, ThreadLocalRandom.current());
            if (out.size() > random) out = new ArrayList<>(out.subList(0, random));
        }
        if (out.isEmpty()) {
            throw error(offline[0] > 0 ? "Nobody in %s is online" : "No players matched %s", text);
        }
        return new Picked(List.copyOf(out), offline[0]);
    }

    private static int randomCount(String entry) throws CommandSyntaxException {
        String lower = entry.toLowerCase(Locale.ROOT);
        if (lower.equals("#random")) return 1;
        if (!lower.startsWith("#random:")) throw error("Write #random:3 to pick 3 random players");
        try {
            int n = Integer.parseInt(lower.substring("#random:".length()));
            if (n < 1) throw new NumberFormatException();
            return n;
        } catch (NumberFormatException e) {
            throw error("Write #random:3 to pick 3 random players");
        }
    }

    private static Target of(ServerPlayer player) {
        return new Target(player.getUUID(), player.getName().getString(), player);
    }

    private static void add(CommandSourceStack source, MinecraftServer server, String entry, boolean keepOffline,
                            Map<UUID, Target> into, int[] offline) throws CommandSyntaxException {
        List<ServerPlayer> online = server.getPlayerList().getPlayers();
        if (entry.startsWith("@")) {
            StringReader reader = new StringReader(entry);
            EntitySelector selector = new EntitySelectorParser(reader, true).parse();
            if (reader.canRead()) throw error("Couldn't read %s as a selector", entry);
            // Selectors that can pick mobs, like @s, @n or @e[type=player], keep only the players they find.
            List<? extends Entity> found = selector.includesEntities() ? selector.findEntities(source) : selector.findPlayers(source);
            for (Entity e : found) {
                if (e instanceof ServerPlayer p) into.putIfAbsent(p.getUUID(), of(p));
            }
            return;
        }
        if (entry.startsWith("#")) {
            String spec = entry.substring(1);
            String lower = spec.toLowerCase(Locale.ROOT);
            int colon = lower.indexOf(':');
            String kind = colon < 0 ? lower : lower.substring(0, colon);
            String value = colon < 0 ? "" : spec.substring(colon + 1);
            switch (kind) {
                case "all" -> online.forEach(p -> into.putIfAbsent(p.getUUID(), of(p)));
                case "ops" -> online.stream().filter(Perms::isOp).forEach(p -> into.putIfAbsent(p.getUUID(), of(p)));
                case "nonops" -> online.stream().filter(p -> !Perms.isOp(p)).forEach(p -> into.putIfAbsent(p.getUUID(), of(p)));
                case "near" -> {
                    double blocks;
                    try {
                        blocks = Double.parseDouble(value);
                    } catch (NumberFormatException e) {
                        throw error("Write #near:20 for players within 20 blocks of you");
                    }
                    Vec3 at = source.getPosition();
                    ServerLevel level = source.getLevel();
                    for (ServerPlayer p : online) {
                        if (p.level() == level && p.position().distanceToSqr(at) <= blocks * blocks && p != source.getEntity()) {
                            into.putIfAbsent(p.getUUID(), of(p));
                        }
                    }
                }
                case "world" -> {
                    if (value.isEmpty()) throw error("Write #world:overworld, #world:the_nether or #world:the_end");
                    String wanted = value.contains(":") ? value.toLowerCase(Locale.ROOT) : "minecraft:" + value.toLowerCase(Locale.ROOT);
                    boolean found = false;
                    for (ServerLevel level : server.getAllLevels()) {
                        if (!level.dimension().identifier().toString().equals(wanted)) continue;
                        found = true;
                        for (ServerPlayer p : online) if (p.level() == level) into.putIfAbsent(p.getUUID(), of(p));
                    }
                    if (!found) throw error("There's no world called %s", value);
                }
                case "team" -> {
                    PlayerTeam team = server.getScoreboard().getPlayerTeam(value);
                    if (team == null) throw error("There's no scoreboard team called %s", value);
                    for (String member : team.getPlayers()) {
                        ServerPlayer p = server.getPlayerList().getPlayerByName(member);
                        if (p != null) into.putIfAbsent(p.getUUID(), of(p));
                    }
                }
                default -> {
                    Group group = Groups.get(spec);
                    if (group == null) throw error("There's no group called #%s. /group list shows them", spec);
                    for (Map.Entry<String, String> member : group.members().entrySet()) {
                        UUID id = UUID.fromString(member.getKey());
                        ServerPlayer p = server.getPlayerList().getPlayer(id);
                        if (p != null) into.putIfAbsent(id, of(p));
                        else if (keepOffline) into.putIfAbsent(id, new Target(id, member.getValue(), null));
                        else offline[0]++;
                    }
                }
            }
            return;
        }
        ServerPlayer player = server.getPlayerList().getPlayerByName(entry);
        if (player == null) {
            try {
                ServerPlayer byId = server.getPlayerList().getPlayer(UUID.fromString(entry));
                if (byId != null) player = byId;
            } catch (IllegalArgumentException ignored) {
                // Not a UUID.
            }
        }
        if (player != null) {
            into.putIfAbsent(player.getUUID(), of(player));
            return;
        }
        if (!keepOffline) throw error("%s isn't online", entry);
        Optional<NameAndId> known = server.services().nameToIdCache().get(entry);
        if (known.isEmpty()) throw error("Nobody called %s has played here", entry);
        into.putIfAbsent(known.get().id(), new Target(known.get().id(), known.get().name(), null));
    }

    /** Splits at commas that aren't inside a selector's [ ] or quotes. */
    static List<String> split(String text) {
        List<String> parts = new ArrayList<>();
        int depth = 0;
        boolean quoted = false;
        int start = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '"') quoted = !quoted;
            else if (!quoted && c == '[') depth++;
            else if (!quoted && c == ']') depth = Math.max(0, depth - 1);
            else if (!quoted && depth == 0 && c == ',') {
                parts.add(text.substring(start, i).trim());
                start = i + 1;
            }
        }
        parts.add(text.substring(start).trim());
        return parts;
    }

    /** Where the entry being typed starts: after the last comma outside brackets and quotes. */
    private static int currentEntryStart(String text) {
        int depth = 0;
        boolean quoted = false;
        int start = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '"') quoted = !quoted;
            else if (!quoted && c == '[') depth++;
            else if (!quoted && c == ']') depth = Math.max(0, depth - 1);
            else if (!quoted && depth == 0 && c == ',') start = i + 1;
        }
        return start;
    }

    /** Completion for a player list being typed, for other commands' arguments too. */
    public static java.util.concurrent.CompletableFuture<com.mojang.brigadier.suggestion.Suggestions> suggestList(
            CommandSourceStack source, SuggestionsBuilder builder) {
        return suggest(source, builder);
    }

    /** The groups and built-in lists as they're first offered, like #red, #all or #near: */
    public static List<String> groupOptions() {
        List<String> options = new ArrayList<>();
        for (String group : Groups.all().keySet()) options.add("#" + group);
        for (String[] builtIn : Groups.BUILT_IN_HELP) {
            String name = builtIn[0];
            options.add(name.contains(":") ? name.substring(0, name.indexOf(':') + 1) : name);
        }
        return options;
    }

    private static java.util.concurrent.CompletableFuture<com.mojang.brigadier.suggestion.Suggestions> suggest(
            CommandSourceStack source, SuggestionsBuilder builder) {
        String typed = builder.getRemaining();
        int entryStart = currentEntryStart(typed);
        if (entryStart < typed.length() && typed.charAt(entryStart) == '!') entryStart++;
        int offset = builder.getStart() + entryStart;
        String entry = typed.substring(entryStart);
        if (entry.startsWith("@")) {
            StringReader reader = new StringReader(builder.getInput());
            reader.setCursor(offset);
            EntitySelectorParser parser = new EntitySelectorParser(reader, true);
            try {
                parser.parse();
            } catch (CommandSyntaxException ignored) {
                // Still typing; the parser knows what can come next.
            }
            return parser.fillSuggestions(builder.createOffset(offset), b -> {});
        }
        SuggestionsBuilder here = builder.createOffset(offset);
        String lower = entry.toLowerCase(Locale.ROOT);
        MinecraftServer server = source.getServer();
        List<String> options = new ArrayList<>();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) options.add(p.getName().getString());
        for (String group : Groups.all().keySet()) options.add("#" + group);
        for (String[] builtIn : Groups.BUILT_IN_HELP) {
            String name = builtIn[0];
            options.add(name.contains(":") ? name.substring(0, name.indexOf(':') + 1) : name);
        }
        if (lower.startsWith("#near:")) {
            for (String blocks : List.of("5", "10", "25", "50", "100")) options.add("#near:" + blocks);
        }
        if (lower.startsWith("#random:")) {
            for (String count : List.of("1", "2", "3", "5")) options.add("#random:" + count);
        }
        if (lower.startsWith("#team:")) {
            for (String team : server.getScoreboard().getTeamNames()) options.add("#team:" + team);
        }
        if (lower.startsWith("#world:")) {
            for (ServerLevel level : server.getAllLevels()) {
                var id = level.dimension().identifier();
                options.add("#world:" + (id.getNamespace().equals("minecraft") ? id.getPath() : id.toString()));
            }
        }
        if (entry.isEmpty()) options.add("@a");
        for (String option : options) {
            if (option.toLowerCase(Locale.ROOT).startsWith(lower) && !option.equalsIgnoreCase(entry)) here.suggest(option);
        }
        return here.buildFuture();
    }
}
