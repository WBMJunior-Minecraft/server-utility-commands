package net.wbmjunior.serverutilitycommands.moderation;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.wbmjunior.serverutilitycommands.config.Config;
import net.wbmjunior.serverutilitycommands.data.PlayerData;
import net.wbmjunior.serverutilitycommands.data.PlayerDataStore;
import net.wbmjunior.serverutilitycommands.mixin.ChunkMapAccessor;
import net.wbmjunior.serverutilitycommands.mixin.TrackedEntityInvoker;
import net.wbmjunior.serverutilitycommands.util.Messages;
import net.wbmjunior.serverutilitycommands.util.Perms;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Vanished players are hidden from anyone without serverutilitycommands.command.vanish.see (operators, by
 * default): their body, their tab list entry, and their join and leave messages. With the config's
 * vanish.lastsThroughLogout on, someone who logs out vanished comes back vanished, without a join message.
 */
public final class Vanish {
    private static final Set<UUID> VANISHED = new HashSet<>();
    /**
     * Whether each player online is shown vanished players. A player's game needs the tab list entry before the
     * body, so what they're shown only changes in {@link #tick}, not the moment their permissions do.
     */
    private static final Map<UUID, Boolean> SEES = new HashMap<>();
    /** The vanished player whose death or advancement the game is announcing right now, or null. */
    private static ServerPlayer announced;

    private Vanish() {}

    public static boolean isVanished(ServerPlayer player) {
        return VANISHED.contains(player.getUUID());
    }

    /** True when viewer shouldn't see target. Speak Easy calls this by name, so its name and parameters must stay as they are. */
    public static boolean isHiddenFrom(ServerPlayer target, ServerPlayer viewer) {
        return target != viewer && isVanished(target) && !seesVanished(viewer);
    }

    private static boolean seesVanished(ServerPlayer viewer) {
        Boolean sees = SEES.get(viewer.getUUID());
        return sees != null ? sees : Perms.has(viewer, Perms.SEE_VANISHED);
    }

    /** Shows or hides the vanished players for anyone who was made an operator, or got or lost the permission, since. */
    public static void tick(MinecraftServer server) {
        List<ServerPlayer> players = server.getPlayerList().getPlayers();
        for (ServerPlayer viewer : players) {
            boolean sees = Perms.has(viewer, Perms.SEE_VANISHED);
            Boolean before = SEES.put(viewer.getUUID(), sees);
            if (VANISHED.isEmpty() || before == null || before == sees) continue;
            List<ServerPlayer> vanished = players.stream().filter(p -> p != viewer && isVanished(p)).toList();
            if (vanished.isEmpty()) continue;
            // The tab list entry has to arrive before the body, and leave after it.
            if (sees) viewer.connection.send(ClientboundPlayerInfoUpdatePacket.createPlayerInitializing(vanished));
            for (ServerPlayer player : vanished) refreshTracking(player);
            if (!sees) viewer.connection.send(new ClientboundPlayerInfoRemovePacket(vanished.stream().map(ServerPlayer::getUUID).toList()));
        }
    }

    /**
     * The players a command source may see: everyone for a source that can see vanished players, the rest
     * otherwise. A null source is someone outside the server, like the server list, who sees no vanished player.
     */
    public static List<ServerPlayer> visibleTo(List<ServerPlayer> players, net.minecraft.commands.CommandSourceStack source) {
        if (VANISHED.isEmpty()) return players;
        if (source != null && Perms.has(source, Perms.SEE_VANISHED)) return players;
        ServerPlayer viewer = source == null ? null : source.getPlayer();
        return players.stream().filter(p -> p == viewer || !isVanished(p)).toList();
    }

    public static void setVanished(ServerPlayer player, boolean vanish) {
        if (vanish == isVanished(player)) return;
        player.level().getServer().invalidateStatus(); // the server list's player count
        List<ServerPlayer> others = player.level().getServer().getPlayerList().getPlayers().stream()
                .filter(viewer -> viewer != player && !seesVanished(viewer))
                .toList();
        Component fakeMessage = Component.translatable(vanish ? "multiplayer.player.left" : "multiplayer.player.joined",
                player.getDisplayName()).withStyle(ChatFormatting.YELLOW);

        if (vanish) {
            VANISHED.add(player.getUUID());
            refreshTracking(player); // removes the body first
            for (ServerPlayer viewer : others) {
                viewer.connection.send(new ClientboundPlayerInfoRemovePacket(List.of(player.getUUID())));
                viewer.sendSystemMessage(fakeMessage);
            }
        } else {
            VANISHED.remove(player.getUUID());
            for (ServerPlayer viewer : others) {
                // The tab list entry has to arrive before the body, or clients can't show the player.
                viewer.connection.send(ClientboundPlayerInfoUpdatePacket.createPlayerInitializing(List.of(player)));
                viewer.sendSystemMessage(fakeMessage);
            }
            refreshTracking(player);
        }
        remember(player, vanish);
    }

    /**
     * Runs as a player is being added to the server, before anyone is told they joined. Someone who left
     * vanished, and may still vanish, is vanished again here, so the join message and tab list entry skip
     * those who can't see them.
     */
    public static void beforeJoin(ServerPlayer player) {
        if (!Config.get().vanish.lastsThroughLogout) return;
        PlayerData data = PlayerDataStore.get(player.getUUID());
        if (!data.vanished()) return;
        if (Perms.hasJoining(player, Perms.VANISH)) {
            VANISHED.add(player.getUUID());
        } else {
            // They lost the right to vanish while they were away.
            remember(player, false);
        }
    }

    /**
     * Hides vanished players from the tab list of someone who just joined, and tells someone who joined
     * vanished that nobody saw them come in.
     */
    public static void onJoin(ServerPlayer joined) {
        SEES.put(joined.getUUID(), Perms.has(joined, Perms.SEE_VANISHED));
        if (isVanished(joined)) {
            joined.sendSystemMessage(Messages.info("You joined vanished, so other players didn't see a join message. Use /vanish to appear"));
            Component note = Component.empty().withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC)
                    .append(joined.getDisplayName()).append(" joined vanished");
            for (ServerPlayer viewer : joined.level().getServer().getPlayerList().getPlayers()) {
                if (viewer != joined && Perms.has(viewer, Perms.SEE_VANISHED)) viewer.sendSystemMessage(note);
            }
        }
        if (VANISHED.isEmpty() || seesVanished(joined)) return;
        List<UUID> hidden = joined.level().getServer().getPlayerList().getPlayers().stream()
                .filter(other -> other != joined && isVanished(other))
                .map(ServerPlayer::getUUID)
                .toList();
        if (!hidden.isEmpty()) joined.connection.send(new ClientboundPlayerInfoRemovePacket(hidden));
    }

    /**
     * Runs something the game announces about a player, a death or an advancement. While they're vanished, the
     * announcement only goes to those who can see them.
     */
    public static <T> T announcing(ServerPlayer player, Supplier<T> action) {
        ServerPlayer before = announced;
        announced = isVanished(player) ? player : null;
        try {
            return action.get();
        } finally {
            announced = before;
        }
    }

    /** What each player is sent of a message to everyone: nothing, when it's about someone they can't see. */
    public static Function<ServerPlayer, Component> onlyForThoseWhoSee(Function<ServerPlayer, Component> messages) {
        ServerPlayer about = announced;
        if (about == null) return messages;
        return viewer -> isHiddenFrom(about, viewer) ? null : messages.apply(viewer);
    }

    /** Runs when a player leaves. What they'll come back as was already saved by {@link #setVanished}. */
    public static void forget(ServerPlayer player) {
        VANISHED.remove(player.getUUID());
        SEES.remove(player.getUUID());
    }

    public static void clear() {
        VANISHED.clear();
        SEES.clear();
    }

    private static void remember(ServerPlayer player, boolean vanished) {
        PlayerData data = PlayerDataStore.get(player.getUUID());
        boolean keep = vanished && Config.get().vanish.lastsThroughLogout;
        if (data.vanished() == keep) return;
        data.setVanished(keep);
        PlayerDataStore.save(player.getUUID());
    }

    /** Makes the server re-check, for everyone nearby, whether they should see this player. */
    private static void refreshTracking(ServerPlayer player) {
        Object tracked = ((ChunkMapAccessor) player.serverLevel().getChunkSource().chunkMap)
                .serverutilitycommands$getEntityMap().get(player.getId());
        if (!(tracked instanceof TrackedEntityInvoker invoker)) return;
        for (ServerPlayer viewer : player.serverLevel().players()) {
            if (viewer != player) invoker.serverutilitycommands$updatePlayer(viewer);
        }
    }
}
