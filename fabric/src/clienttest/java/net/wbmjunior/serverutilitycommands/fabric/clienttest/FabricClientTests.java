package net.wbmjunior.serverutilitycommands.fabric.clienttest;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.wbmjunior.serverutilitycommands.clienttest.ClientTests;
import net.wbmjunior.serverutilitycommands.clienttest.ServerProbes;

/** Hands the client tests to Fabric: one half on the test server, the other in the test's game. */
public final class FabricClientTests implements ModInitializer, ClientModInitializer {
    @Override
    public void onInitialize() {
        ServerLifecycleEvents.SERVER_STARTED.register(ServerProbes::start);
    }

    @Override
    public void onInitializeClient() {
        ClientTests.start();
    }
}
