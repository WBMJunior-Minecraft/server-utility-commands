package net.wbmjunior.serverutilitycommands.neoforge;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.server.permission.events.PermissionGatherEvent;
import net.minecraft.network.chat.MutableComponent;
import net.wbmjunior.serverutilitycommands.ServerUtilityCommands;
import net.wbmjunior.serverutilitycommands.compat.bluemap.PruneBlueMap;
import net.wbmjunior.serverutilitycommands.inventory.CuriosAccess;
import net.wbmjunior.serverutilitycommands.player.DisplayNames;
import net.wbmjunior.serverutilitycommands.util.Perms;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.NetworkRegistry;
import net.wbmjunior.serverutilitycommands.chatmenu.ChatMenu;
import net.wbmjunior.serverutilitycommands.chatmenu.ChatMenuClient;
import net.wbmjunior.serverutilitycommands.chatmenu.ChatMenuPayload;

/** NeoForge entry point. It only forwards loader events to the shared code. */
@Mod(ServerUtilityCommands.MOD_ID)
public final class ServerUtilityCommandsNeoForge {
    public ServerUtilityCommandsNeoForge(IEventBus modBus) {
        ServerUtilityCommands.init(FMLPaths.CONFIGDIR.get());
        // Test players accept every mod's messages, as NeoForge's own game tests set up their fake players.
        ServerUtilityCommands.selfTestConnection = NetworkRegistry::configureMockConnection;
        NeoForgePermissions permissions = new NeoForgePermissions();
        Perms.setBridge(permissions);
        // The chat menu's list of actions. It's optional, so players without this mod can still join,
        // and it only goes to players whose game has it. The handler only ever runs in a game.
        modBus.addListener((RegisterPayloadHandlersEvent event) -> event.registrar("1").optional()
                .playToClient(ChatMenuPayload.TYPE, ChatMenuPayload.CODEC,
                        (payload, context) -> ChatMenuClient.receive(payload.actions())));
        ChatMenu.sender = (player, payload) -> {
            if (player.connection.hasChannel(ChatMenuPayload.TYPE)) PacketDistributor.sendToPlayer(player, payload);
        };
        NeoForge.EVENT_BUS.addListener((PermissionGatherEvent.Nodes event) -> permissions.gather(event));
        if (ModList.get().isLoaded("curios")) {
            try {
                CuriosAccess.setProvider(CuriosReflection.create());
                ServerUtilityCommands.LOG.info("Curios found, /curiosee is on");
            } catch (ReflectiveOperationException | LinkageError e) {
                ServerUtilityCommands.LOG.warn("Curios is installed but its API wasn't recognized, so /curiosee is off", e);
            }
        }
        if (ModList.get().isLoaded("bluemap")) {
            try {
                PruneBlueMap.register();
                ServerUtilityCommands.LOG.info("BlueMap found, World Prune plans will show on its web map");
            } catch (LinkageError e) {
                ServerUtilityCommands.LOG.warn("BlueMap is installed but its API wasn't recognized, so plans won't show on it", e);
            }
        }
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent event) ->
                ServerUtilityCommands.registerCommands(event.getDispatcher()));
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) ->
                ServerUtilityCommands.onServerStarted(event.getServer()));
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) ->
                ServerUtilityCommands.onServerStopped(event.getServer()));
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) ->
                ServerUtilityCommands.onServerTick(event.getServer()));
        NeoForge.EVENT_BUS.addListener((LivingDeathEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) ServerUtilityCommands.onPlayerDeath(player);
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) ServerUtilityCommands.onPlayerJoin(player);
        });
        // NeoForge works out chat names through this event and caches them, so nicknames go through it too.
        NeoForge.EVENT_BUS.addListener((PlayerEvent.NameFormat event) -> {
            MutableComponent nick = DisplayNames.nick(event.getEntity());
            if (nick != null) event.setDisplayname(nick);
        });
        DisplayNames.beforeRefresh = ServerPlayer::refreshDisplayName;
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) ServerUtilityCommands.onPlayerLeave(player);
        });
    }
}
