package net.wbmjunior.serverutilitycommands.group;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import com.mojang.brigadier.tree.ArgumentCommandNode;
import com.mojang.brigadier.tree.CommandNode;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.selector.EntitySelectorParser;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.wbmjunior.serverutilitycommands.ServerUtilityCommands;
import net.wbmjunior.serverutilitycommands.mixin.EntityArgumentAccessor;

import net.wbmjunior.serverutilitycommands.moderation.Vanish;
import java.lang.reflect.Field;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

/**
 * Tab completion for SUC lists in vanilla commands (and other mods' commands) that take players or entities.
 * <p>A vanilla client completes those arguments by itself, from the names it knows, so it can't know the
 * server's groups. So the server marks those arguments as "ask the server", which every client understands,
 * and answers with what the game would have offered plus the groups and lists. Only arguments that have no
 * completion of their own are changed, and only players allowed to use selectors are offered groups.
 */
public final class PlayerListSuggestions {
    private static final Field CUSTOM_SUGGESTIONS = field();
    private static final SuggestionProvider<CommandSourceStack> PLAYERS =
            net.wbmjunior.serverutilitycommands.compat.Suggestions.of((source, builder) -> suggest(source, builder, true));
    private static final SuggestionProvider<CommandSourceStack> ENTITIES =
            net.wbmjunior.serverutilitycommands.compat.Suggestions.of((source, builder) -> suggest(source, builder, false));
    private static final Set<String> COVERED = Collections.synchronizedSet(new java.util.HashSet<>());

    private PlayerListSuggestions() {}

    private static Field field() {
        try {
            Field f = ArgumentCommandNode.class.getDeclaredField("customSuggestions");
            f.setAccessible(true);
            return f;
        } catch (ReflectiveOperationException | RuntimeException e) {
            ServerUtilityCommands.LOG.warn("Groups won't show in vanilla commands' tab completion: {}", e.toString());
            return null;
        }
    }

    /** Marks every player and entity argument in the tree that has no completion of its own. */
    public static void install(CommandDispatcher<CommandSourceStack> dispatcher) {
        if (CUSTOM_SUGGESTIONS == null) return;
        walk(dispatcher.getRoot(), "", Collections.newSetFromMap(new IdentityHashMap<>()));
    }

    private static void walk(CommandNode<CommandSourceStack> node, String path, Set<CommandNode<CommandSourceStack>> seen) {
        if (!seen.add(node)) return;
        for (CommandNode<CommandSourceStack> child : node.getChildren()) {
            String childPath = path.isEmpty() ? child.getName() : path + " " + child.getName();
            if (child instanceof ArgumentCommandNode<CommandSourceStack, ?> argument
                    && net.wbmjunior.serverutilitycommands.compat.Suggestions.argument(argument.getType()) instanceof EntityArgument type
                    && argument.getCustomSuggestions() == null) {
                try {
                    CUSTOM_SUGGESTIONS.set(argument, ((EntityArgumentAccessor) type).serverutilitycommands$playersOnly() ? PLAYERS : ENTITIES);
                    COVERED.add(childPath);
                } catch (IllegalAccessException | RuntimeException e) {
                    ServerUtilityCommands.LOG.warn("Couldn't add groups to the completion of /{}: {}", childPath, e.toString());
                }
            }
            walk(child, childPath, seen);
        }
    }

    /** Whether the argument at this path, like "give targets", completes groups. For the self-test. */
    public static boolean covers(String path) {
        return COVERED.contains(path);
    }

    private static CompletableFuture<Suggestions> suggest(CommandSourceStack source, SuggestionsBuilder builder, boolean playersOnly) {
        boolean lists = Targets.canUseSelectors(source);
        String typed = builder.getRemaining();
        if (lists && GroupSelector.isList(typed)) return Targets.suggestList(source, builder);
        StringReader reader = new StringReader(builder.getInput());
        reader.setCursor(builder.getStart());
        EntitySelectorParser parser = new EntitySelectorParser(reader, lists);
        try {
            parser.parse();
        } catch (CommandSyntaxException ignored) {
            // Still typing; the parser knows what can come next.
        }
        return parser.fillSuggestions(builder, names -> {
            String lower = names.getRemaining().toLowerCase(Locale.ROOT);
            ServerPlayer viewer = source.getPlayer();
            for (ServerPlayer p : source.getServer().getPlayerList().getPlayers()) {
                if (viewer != null && Vanish.isHiddenFrom(p, viewer)) continue;
                String name = p.getName().getString();
                if (name.toLowerCase(Locale.ROOT).startsWith(lower)) names.suggest(name);
            }
            // The game offers the id of the mob you're looking at, as the client would have.
            if (!playersOnly && lower.isEmpty()) {
                Entity looked = lookedAt(source.getPlayer());
                if (looked != null) names.suggest(looked.getStringUUID());
            }
            if (lists) {
                for (String option : Targets.groupOptions()) {
                    if (option.toLowerCase(Locale.ROOT).startsWith(lower)) names.suggest(option);
                }
            }
        });
    }

    private static Entity lookedAt(ServerPlayer player) {
        if (player == null) return null;
        double range = player.entityInteractionRange();
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getViewVector(1.0F).scale(range));
        AABB box = player.getBoundingBox().expandTowards(player.getViewVector(1.0F).scale(range)).inflate(1.0);
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(player, eye, end, box, e -> !e.isSpectator() && e.isPickable(), range * range);
        return hit == null ? null : hit.getEntity();
    }
}
