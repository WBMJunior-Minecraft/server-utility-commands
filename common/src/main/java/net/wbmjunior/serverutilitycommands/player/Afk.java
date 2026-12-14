package net.wbmjunior.serverutilitycommands.player;

import net.minecraft.ChatFormatting;
import net.minecraft.util.Util;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.wbmjunior.serverutilitycommands.moderation.Vanish;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * AFK status. Players can set it with /afk, and anyone idle for the config's autoAfkMinutes is marked AFK
 * by themselves. Moving, chatting or using items clears it. AFK players show [AFK] in the tab list.
 */
public final class Afk {
    /** Player -> the last action time the game had recorded when they went AFK. */
    private static final Map<UUID, Long> AFK = new HashMap<>();

    private Afk() {}

    public static boolean isAfk(ServerPlayer player) {
        return AFK.containsKey(player.getUUID());
    }

    public static void setAfk(ServerPlayer player, boolean afk) {
        if (afk == isAfk(player)) return;
        if (afk) {
            AFK.put(player.getUUID(), player.getLastActionTime());
        } else {
            AFK.remove(player.getUUID());
        }
        announce(player, afk);
        DisplayNames.refresh(player);
    }

    public static void forget(ServerPlayer player) {
        AFK.remove(player.getUUID());
    }

    public static void clear() {
        AFK.clear();
    }

    /** Runs once a second. */
    public static void tick(MinecraftServer server) {
        // Compare on the game's own clock. A world opened from the game client uses the client's clock,
        // which isn't System.nanoTime, so mixing the two marked every active player AFK each second.
        long now = Util.getMillis();
        long autoAfk = net.wbmjunior.serverutilitycommands.config.Config.get().autoAfkMillis();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            Long since = AFK.get(player.getUUID());
            if (since != null) {
                if (player.getLastActionTime() != since) setAfk(player, false);
            } else if (autoAfk > 0 && now - player.getLastActionTime() >= autoAfk) {
                setAfk(player, true);
            }
        }
    }

    private static void announce(ServerPlayer player, boolean afk) {
        if (Vanish.isVanished(player)) return;
        Component message = Component.empty().withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC)
                .append(player.getDisplayName())
                .append(afk ? " is now AFK" : " is no longer AFK");
        player.level().getServer().getPlayerList().broadcastSystemMessage(message, false);
    }
}
