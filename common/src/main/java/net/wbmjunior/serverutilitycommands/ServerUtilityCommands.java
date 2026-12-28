package net.wbmjunior.serverutilitycommands;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.Connection;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.wbmjunior.serverutilitycommands.chatmenu.ChatMenu;
import net.wbmjunior.serverutilitycommands.command.AdminCommand;
import net.wbmjunior.serverutilitycommands.command.BackCommand;
import net.wbmjunior.serverutilitycommands.command.GroupActionCommands;
import net.wbmjunior.serverutilitycommands.command.GroupCommands;
import net.wbmjunior.serverutilitycommands.command.HomeCommands;
import net.wbmjunior.serverutilitycommands.command.InventoryCommands;
import net.wbmjunior.serverutilitycommands.command.ChatCommands;
import net.wbmjunior.serverutilitycommands.command.ModerationCommands;
import net.wbmjunior.serverutilitycommands.command.PlayerAdminCommands;
import net.wbmjunior.serverutilitycommands.command.PlayerCommands;
import net.wbmjunior.serverutilitycommands.command.SpawnCommands;
import net.wbmjunior.serverutilitycommands.command.SucCommand;
import net.wbmjunior.serverutilitycommands.command.TpaCommands;
import net.wbmjunior.serverutilitycommands.command.WarpCommands;
import net.wbmjunior.serverutilitycommands.config.Config;
import net.wbmjunior.serverutilitycommands.data.PlayerData;
import net.wbmjunior.serverutilitycommands.data.PlayerDataStore;
import net.wbmjunior.serverutilitycommands.data.ServerDataStore;
import net.wbmjunior.serverutilitycommands.gui.GuiMenu;
import net.wbmjunior.serverutilitycommands.moderation.Announcements;
import net.wbmjunior.serverutilitycommands.moderation.Freeze;
import net.wbmjunior.serverutilitycommands.moderation.Mutes;
import net.wbmjunior.serverutilitycommands.moderation.Vanish;
import net.wbmjunior.serverutilitycommands.player.Afk;
import net.wbmjunior.serverutilitycommands.prune.PruneCommands;
import net.wbmjunior.serverutilitycommands.prune.WorldPrune;
import net.wbmjunior.serverutilitycommands.player.DisplayNames;
import net.wbmjunior.serverutilitycommands.data.StoredLocation;
import net.wbmjunior.serverutilitycommands.teleport.TpaRequests;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;
import java.util.function.Consumer;

/**
 * Loader-independent entry points. The Fabric and NeoForge modules only forward
 * their events here, so every command lives in common code.
 */
public final class ServerUtilityCommands {
    public static final String MOD_ID = "serverutilitycommands";
    public static final Logger LOG = LoggerFactory.getLogger("Server Utility Commands");

    /**
     * Prepares a test player's fake connection. NeoForge sets this so the self-test's players accept every
     * mod's network messages, as a real client with the same mods would. Only the self-test uses it.
     */
    public static Consumer<Connection> selfTestConnection = connection -> {};

    private static long startedAt = System.currentTimeMillis();
    private static int ticks;

    private ServerUtilityCommands() {}

    /** When the server finished starting, in milliseconds since 1970. */
    public static long startedAt() {
        return startedAt;
    }

    /** Called once by the loader module when the mod loads, with the server's config folder. */
    public static void init(Path configDir) {
        Config.init(configDir);
    }

    public static void registerCommands(CommandDispatcher<CommandSourceStack> dispatcher) {
        ChatMenu.setDispatcher(dispatcher);
        HomeCommands.register(dispatcher);
        TpaCommands.register(dispatcher);
        BackCommand.register(dispatcher);
        SpawnCommands.register(dispatcher);
        WarpCommands.register(dispatcher);
        InventoryCommands.register(dispatcher);
        ModerationCommands.register(dispatcher);
        ChatCommands.register(dispatcher);
        PlayerAdminCommands.register(dispatcher);
        PlayerCommands.register(dispatcher);
        GroupCommands.register(dispatcher);
        GroupActionCommands.register(dispatcher);
        AdminCommand.register(dispatcher);
        PruneCommands.register(dispatcher);
        net.wbmjunior.serverutilitycommands.server.ServerCommands.register(dispatcher);
        SucCommand.register(dispatcher);
    }

    public static void onServerStarted(MinecraftServer server) {
        startedAt = System.currentTimeMillis();
        ticks = 0;
        PlayerDataStore.open(server);
        ServerDataStore.open(server);
        net.wbmjunior.serverutilitycommands.server.Maintenance.onServerStarted(server);
        net.wbmjunior.serverutilitycommands.server.Restarts.onServerStarted(server);
        if (SelfTest.enabled()) SelfTest.run(server);
    }

    public static void onServerStopped(MinecraftServer server) {
        TpaRequests.clear();
        Vanish.clear();
        Afk.clear();
        Announcements.clear();
        PlayerCommands.clear();
        WorldPrune.stop();
        net.wbmjunior.serverutilitycommands.server.Restarts.clear();
        net.wbmjunior.serverutilitycommands.server.Maintenance.clear();
        PlayerDataStore.close();
        ServerDataStore.close();
    }

    /**
     * Records when a player was first and last seen, shows their nickname and reminds them if they're muted.
     * Vanish has its own hooks in PlayerListMixin, so it runs the same way on every loader.
     */
    public static void onPlayerJoin(ServerPlayer player) {
        PlayerData data = PlayerDataStore.get(player.getUUID());
        long now = System.currentTimeMillis();
        data.setName(player.getName().getString());
        if (data.firstJoined() <= 0) data.setFirstJoined(now);
        data.setLastSeen(now);
        PlayerDataStore.save(player.getUUID());
        if (data.nick() != null && !data.nick().isBlank()) DisplayNames.refresh(player);
        net.wbmjunior.serverutilitycommands.moderation.PlayerActions.restoreToggles(player);
        if (data.flight()) net.wbmjunior.serverutilitycommands.moderation.PlayerActions.keepInTheAir(player);
        var mute = Mutes.get(player.getUUID());
        if (mute != null) player.sendSystemMessage(net.wbmjunior.serverutilitycommands.util.Messages.error(Mutes.describeForPlayer(mute)));
    }

    /** Records where and when a player left, for /whois and /seen. */
    public static void onPlayerLeave(ServerPlayer player) {
        PlayerData data = PlayerDataStore.get(player.getUUID());
        data.setLastSeen(System.currentTimeMillis());
        data.setLastLocation(StoredLocation.of(player));
        PlayerDataStore.save(player.getUUID());
        Afk.forget(player);
    }

    public static void onServerTick(MinecraftServer server) {
        TpaRequests.tick(server);
        net.wbmjunior.serverutilitycommands.teleport.RandomTeleports.tick(server);
        Freeze.tick(server);
        Announcements.tick(server);
        WorldPrune.tick(server);
        net.wbmjunior.serverutilitycommands.server.Restarts.tick(server);
        if (SelfTest.enabled()) SelfTest.tick(server);
        if (++ticks % 20 == 0) {
            Afk.tick(server);
            net.wbmjunior.serverutilitycommands.moderation.Vanish.tick(server);
            // Keep open /admin menus current, like health and the server's tick speed.
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                if (player.containerMenu instanceof GuiMenu menu) {
                    menu.gui().redraw();
                    menu.broadcastChanges();
                }
            }
        }
    }

    /** Lets /back return a player to where they died. */
    public static void onPlayerDeath(ServerPlayer player) {
        PlayerDataStore.get(player.getUUID()).setBack(StoredLocation.of(player));
        PlayerDataStore.save(player.getUUID());
    }
}
