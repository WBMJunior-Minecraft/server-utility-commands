package net.wbmjunior.serverutilitycommands.fabric;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.level.ServerPlayer;
import net.wbmjunior.serverutilitycommands.ServerUtilityCommands;
import net.wbmjunior.serverutilitycommands.chatmenu.ChatMenu;
import net.wbmjunior.serverutilitycommands.chatmenu.ChatMenuPayload;
import net.wbmjunior.serverutilitycommands.compat.bluemap.PruneBlueMap;
import net.wbmjunior.serverutilitycommands.util.Perms;

/** Fabric entry point. It only forwards loader events to the shared code. */
public final class ServerUtilityCommandsFabric implements ModInitializer {
    @Override
    public void onInitialize() {
        ServerUtilityCommands.init(FabricLoader.getInstance().getConfigDir());
        Perms.setBridge(FabricPermissions.find());
        // The chat menu's list of actions only goes to players whose game has this mod.
        PayloadTypeRegistry.clientboundPlay().register(ChatMenuPayload.TYPE, ChatMenuPayload.CODEC);
        ChatMenu.sender = (player, payload) -> {
            if (ServerPlayNetworking.canSend(player, ChatMenuPayload.TYPE)) ServerPlayNetworking.send(player, payload);
        };
        if (FabricLoader.getInstance().isModLoaded("bluemap")) {
            try {
                PruneBlueMap.register();
                ServerUtilityCommands.LOG.info("BlueMap found, World Prune plans will show on its web map");
            } catch (LinkageError e) {
                ServerUtilityCommands.LOG.warn("BlueMap is installed but its API wasn't recognized, so plans won't show on it", e);
            }
        }
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                ServerUtilityCommands.registerCommands(dispatcher));
        ServerLifecycleEvents.SERVER_STARTED.register(ServerUtilityCommands::onServerStarted);
        ServerLifecycleEvents.SERVER_STOPPED.register(ServerUtilityCommands::onServerStopped);
        ServerTickEvents.END_SERVER_TICK.register(ServerUtilityCommands::onServerTick);
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, damageSource) -> {
            if (entity instanceof ServerPlayer player) ServerUtilityCommands.onPlayerDeath(player);
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
                ServerUtilityCommands.onPlayerJoin(handler.player));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
                ServerUtilityCommands.onPlayerLeave(handler.player));
    }
}
