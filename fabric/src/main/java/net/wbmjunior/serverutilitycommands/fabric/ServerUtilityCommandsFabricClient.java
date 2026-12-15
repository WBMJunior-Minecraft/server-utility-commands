package net.wbmjunior.serverutilitycommands.fabric;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.wbmjunior.serverutilitycommands.chatmenu.ChatMenuClient;
import net.wbmjunior.serverutilitycommands.chatmenu.ChatMenuPayload;

/** Fabric's game-side entry point: listens for the server's chat menu actions. */
public final class ServerUtilityCommandsFabricClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ClientPlayNetworking.registerGlobalReceiver(ChatMenuPayload.TYPE,
                (payload, context) -> ChatMenuClient.receive(payload.actions()));
    }
}
