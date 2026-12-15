package net.wbmjunior.serverutilitycommands.moderation;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetActionBarTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.wbmjunior.serverutilitycommands.config.Config;
import net.wbmjunior.serverutilitycommands.util.TitleFit;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

/** On-screen titles, a short ping, and /countdown's running countdowns. */
public final class Announcements {
    private static final List<Countdown> COUNTDOWNS = new ArrayList<>();

    private Announcements() {}

    /** A big title with a smaller line under it. Times are in ticks. */
    public static void title(ServerPlayer player, Component title, Component subtitle, int fadeIn, int stay, int fadeOut) {
        player.connection.send(new ClientboundSetTitlesAnimationPacket(fadeIn, stay, fadeOut));
        player.connection.send(new ClientboundSetSubtitleTextPacket(subtitle == null ? Component.empty() : subtitle));
        player.connection.send(new ClientboundSetTitleTextPacket(title));
    }

    /**
     * A title made from plain text that's wrapped so nothing is cut off on a narrow screen. What doesn't fit
     * on the title moves to the subtitle, and from there to the action bar; see {@link TitleFit}.
     */
    public static void fittedTitle(ServerPlayer player, String title, ChatFormatting titleColor, boolean bold,
                                   String subtitle, ChatFormatting subtitleColor, int fadeIn, int stay, int fadeOut) {
        TitleFit.Lines lines = TitleFit.fit(title, subtitle, bold, Config.get().messages.titleScreenWidth);
        Component top = Component.literal(lines.title()).withStyle(titleColor);
        if (bold) top = top.copy().withStyle(ChatFormatting.BOLD);
        Component bottom = lines.subtitle().isEmpty() ? null : Component.literal(lines.subtitle()).withStyle(subtitleColor);
        title(player, top, bottom, fadeIn, stay, fadeOut);
        if (!lines.actionBar().isEmpty()) {
            player.connection.send(new ClientboundSetActionBarTextPacket(Component.literal(lines.actionBar()).withStyle(subtitleColor)));
        }
    }

    /** A note-block ping that only this player hears. Higher pitch is a higher note. */
    public static void ping(ServerPlayer player, float pitch) {
        player.connection.send(new ClientboundSoundPacket(SoundEvents.NOTE_BLOCK_PLING, SoundSource.MASTER,
                player.getX(), player.getY(), player.getZ(), 1.0f, pitch, player.getRandom().nextLong()));
    }

    /** One running countdown: who sees it, how many seconds are left and what shows at zero. */
    private static final class Countdown {
        final List<UUID> players;
        final String end;
        int seconds;
        int ticks;

        Countdown(List<UUID> players, int seconds, String end) {
            this.players = players;
            this.seconds = seconds;
            this.end = end;
        }
    }

    public static void startCountdown(List<ServerPlayer> players, int seconds, String end) {
        List<UUID> ids = new ArrayList<>();
        for (ServerPlayer p : players) ids.add(p.getUUID());
        Countdown countdown = new Countdown(ids, seconds, end == null || end.isBlank() ? "Go!" : end);
        COUNTDOWNS.add(countdown);
        show(playersOf(players.getFirst().level().getServer(), countdown), countdown);
    }

    /** @return how many countdowns were stopped */
    public static int cancelAll(MinecraftServer server) {
        int count = COUNTDOWNS.size();
        for (Countdown c : COUNTDOWNS) {
            for (ServerPlayer p : playersOf(server, c)) title(p, Component.literal(""), Component.literal("Countdown stopped").withStyle(ChatFormatting.GRAY), 0, 30, 10);
        }
        COUNTDOWNS.clear();
        return count;
    }

    public static int running() {
        return COUNTDOWNS.size();
    }

    private static List<ServerPlayer> playersOf(MinecraftServer server, Countdown countdown) {
        List<ServerPlayer> out = new ArrayList<>();
        for (UUID id : countdown.players) {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p != null) out.add(p);
        }
        return out;
    }

    private static void show(List<ServerPlayer> players, Countdown countdown) {
        for (ServerPlayer p : players) {
            if (countdown.seconds > 0) {
                ChatFormatting color = countdown.seconds <= 3 ? ChatFormatting.RED : ChatFormatting.YELLOW;
                title(p, Component.literal(String.valueOf(countdown.seconds)).withStyle(color, ChatFormatting.BOLD), null, 0, 25, 0);
                ping(p, 1.0f);
            } else {
                fittedTitle(p, countdown.end, ChatFormatting.GREEN, true, null, ChatFormatting.GREEN, 0, 40, 10);
                ping(p, 2.0f);
            }
        }
    }

    /** Runs every tick: each countdown moves on one number a second. */
    public static void tick(MinecraftServer server) {
        Iterator<Countdown> it = COUNTDOWNS.iterator();
        while (it.hasNext()) {
            Countdown c = it.next();
            if (++c.ticks < 20) continue;
            c.ticks = 0;
            c.seconds--;
            show(playersOf(server, c), c);
            if (c.seconds <= 0) it.remove();
        }
    }

    public static void clear() {
        COUNTDOWNS.clear();
    }
}
