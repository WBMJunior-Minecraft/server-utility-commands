package net.wbmjunior.serverutilitycommands.moderation;

import net.minecraft.server.level.ServerPlayer;
import net.wbmjunior.serverutilitycommands.data.Mute;
import net.wbmjunior.serverutilitycommands.data.ServerDataStore;
import net.wbmjunior.serverutilitycommands.util.Durations;
import net.wbmjunior.serverutilitycommands.util.Messages;

import java.util.Map;
import java.util.UUID;

/**
 * Muted players can't chat, use /me or /msg, or send team messages. Mutes are saved in server.json,
 * so they last through restarts and log-outs, and a timed mute ends by itself.
 */
public final class Mutes {
    private Mutes() {}

    /** The player's current mute, or null. A mute that ran out is removed here. */
    public static Mute get(UUID player) {
        Map<String, Mute> mutes = ServerDataStore.get().mutes();
        Mute mute = mutes.get(player.toString());
        if (mute != null && mute.expired(System.currentTimeMillis())) {
            mutes.remove(player.toString());
            ServerDataStore.save();
            return null;
        }
        return mute;
    }

    /** Speak Easy calls this by name, so its name and parameters must stay as they are. */
    public static boolean isMuted(UUID player) {
        return get(player) != null;
    }

    public static void mute(UUID player, Mute mute) {
        ServerDataStore.get().mutes().put(player.toString(), mute);
        ServerDataStore.save();
    }

    /** @return false if the player wasn't muted */
    public static boolean unmute(UUID player) {
        boolean removed = ServerDataStore.get().mutes().remove(player.toString()) != null;
        if (removed) ServerDataStore.save();
        return removed;
    }

    /**
     * Tells a muted player why their message didn't go through.
     * Speak Easy calls this by name, so its name and parameters must stay as they are.
     *
     * @return true if they're muted
     */
    public static boolean blockIfMuted(ServerPlayer player) {
        Mute mute = get(player.getUUID());
        if (mute == null) return false;
        player.sendSystemMessage(Messages.error(describeForPlayer(mute)));
        return true;
    }

    public static String describeForPlayer(Mute mute) {
        String time = mute.permanent() ? "You're muted" :
                "You're muted for " + Durations.format(mute.until() - System.currentTimeMillis()) + " more";
        return mute.reason() == null || mute.reason().isBlank() ? time : time + ". Reason: " + mute.reason();
    }

    public static String describeLength(Mute mute) {
        return mute.permanent() ? "with no end" : "for " + Durations.format(mute.until() - System.currentTimeMillis());
    }
}
