package net.wbmjunior.serverutilitycommands.gui.screen;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;
import net.wbmjunior.serverutilitycommands.ServerUtilityCommands;
import net.wbmjunior.serverutilitycommands.data.ServerDataStore;
import net.wbmjunior.serverutilitycommands.gui.Gui;
import net.wbmjunior.serverutilitycommands.gui.Icon;
import net.wbmjunior.serverutilitycommands.moderation.ChatLog;
import net.wbmjunior.serverutilitycommands.prune.WorldPrune;
import net.wbmjunior.serverutilitycommands.server.Maintenance;
import net.wbmjunior.serverutilitycommands.server.Restarts;
import net.wbmjunior.serverutilitycommands.util.Durations;
import net.wbmjunior.serverutilitycommands.util.Perms;

/** The /admin home screen: server health at a glance, and the way into every other screen. */
public final class AdminHome extends Gui {
    public static final int PLAYERS = 10, MUTES = 12, CHAT = 14, WARPS = 16, GROUPS = 20, PRUNE = 22, SERVER = 24;
    public static final int DAY = 28, NIGHT = 29, CLEAR = 31, RAIN = 32, THUNDER = 33, BROADCAST = 35, STATUS = 4, CLOSE = 40;

    public AdminHome(ServerPlayer viewer) {
        super(viewer, 5);
    }

    @Override
    protected Component title() {
        return Component.literal("Server admin");
    }

    @Override
    protected void draw() {
        MinecraftServer server = viewer.level().getServer();

        double mspt = server.getCurrentSmoothedTickTime();
        double tps = Math.min(20.0, 1000.0 / Math.max(mspt, 1e-3));
        ChatFormatting health = tps >= 19 ? ChatFormatting.GREEN : tps >= 15 ? ChatFormatting.YELLOW : ChatFormatting.RED;
        Runtime runtime = Runtime.getRuntime();
        long usedMb = (runtime.totalMemory() - runtime.freeMemory()) / 1_048_576L;
        long maxMb = runtime.maxMemory() / 1_048_576L;
        set(STATUS, Icon.of(Items.CLOCK, Component.literal("Server status").withStyle(ChatFormatting.GOLD))
                .line(Component.literal("%.1f ticks per second".formatted(tps)).withStyle(health))
                .line("%.1f ms per tick".formatted(mspt))
                .line("Memory: %d of %d MB".formatted(usedMb, maxMb))
                .line("Players: %d of %d".formatted(server.getPlayerCount(), server.getPlayerList().getMaxPlayers()))
                .line("Up for " + Durations.format(System.currentTimeMillis() - ServerUtilityCommands.startedAt()))
                .line("Minecraft " + server.getServerVersion()));

        set(PLAYERS, Icon.of(Items.PLAYER_HEAD, "Players")
                .line(server.getPlayerCount() + " online").blank()
                .hint("Click to manage players"), c -> show(new PlayerListGui(viewer, 0)));
        int mutes = ServerDataStore.get().mutes().size();
        set(MUTES, Icon.of(Items.BOOK, "Muted players")
                .line(mutes == 0 ? "Nobody is muted" : mutes + " muted").blank()
                .hint("Click to see and unmute"), c -> show(new MuteListGui(viewer)));
        if (Perms.has(viewer, Perms.DELETE_CHAT)) {
            int recent = ChatLog.recent().size();
            set(CHAT, Icon.of(Items.WRITABLE_BOOK, "Recent chat")
                    .line(recent == 0 ? "Nobody has chatted yet" : recent + " recent messages")
                    .line("Delete a message from").line("everyone's chat").blank()
                    .hint("Click to open"), c -> show(new RecentChatGui(viewer)));
        }
        int warps = ServerDataStore.get().warps().size();
        set(WARPS, Icon.of(Items.ENDER_PEARL, "Warps")
                .line(warps == 0 ? "No warps yet" : warps + " warps").blank()
                .hint("Click to teleport to one"), c -> show(new WarpListGui(viewer)));

        int groups = ServerDataStore.get().groups().size();
        set(GROUPS, Icon.of(Items.CAMPFIRE, "Groups and events")
                .line(groups == 0 ? "No saved groups yet" : groups + " saved groups")
                .line("Bring, freeze, mute, game mode,").line("PvP and countdowns for many players").blank()
                .hint("Click to open"), c -> show(new GroupListGui(viewer)));
        if (Perms.has(viewer, Perms.PRUNE)) {
            WorldPrune.PlanSummary plan = WorldPrune.planSummary(viewer);
            set(PRUNE, Icon.of(Items.FILLED_MAP, "World Prune")
                    .line(plan != null ? "Your plan is waiting: %s chunks".formatted(WorldPrune.count(plan.chunks()))
                            : "Remove barely visited chunks")
                    .line("Dry runs, backups and undo,").line("with no map mod needed").blank()
                    .hint("Click to open"), c -> show(new WorldPruneGui(viewer)));
        }
        if (Perms.has(viewer, Perms.RESTART) || Perms.has(viewer, Perms.MAINTENANCE)) {
            Restarts.Next next = Restarts.next();
            set(SERVER, Icon.of(Items.REPEATER, Restarts.available() ? "Restarts and maintenance" : "Maintenance")
                    .line(!Restarts.available() ? "Restarts are off" : next == null ? "No restart is coming" : next.describe())
                    .line(Maintenance.isOn() ? "Maintenance mode is on" : "Maintenance mode is off",
                            Maintenance.isOn() ? ChatFormatting.RED : ChatFormatting.GRAY).blank()
                    .hint("Click to open"), c -> show(new ServerControlGui(viewer)));
        }

        set(DAY, Icon.of(Items.SUNFLOWER, "Set time to day"), c -> Screens.run(viewer, "time set day"));
        set(NIGHT, Icon.of(Items.COAL, "Set time to night"), c -> Screens.run(viewer, "time set night"));
        set(CLEAR, Icon.of(Items.GLASS_BOTTLE, "Clear weather"), c -> Screens.run(viewer, "weather clear"));
        set(RAIN, Icon.of(Items.WATER_BUCKET, "Make it rain"), c -> Screens.run(viewer, "weather rain"));
        set(THUNDER, Icon.of(Items.TRIDENT, "Start a thunderstorm"), c -> Screens.run(viewer, "weather thunder"));
        set(BROADCAST, Icon.of(Items.BELL, "Broadcast a message").line("Sends a message to every player").blank()
                .hint("Click to write it in chat"), c -> Screens.suggest(viewer, "write your broadcast", "/broadcast "));
        set(CLOSE, Icon.of(Items.BARRIER, "Close"), c -> close());
    }
}
