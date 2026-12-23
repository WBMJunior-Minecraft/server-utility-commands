package net.wbmjunior.serverutilitycommands.neoforge.clienttest;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.wbmjunior.serverutilitycommands.clienttest.ClientTests;
import net.wbmjunior.serverutilitycommands.clienttest.ServerProbes;

/** Hands the client tests to NeoForge: one half on the test server, the other in the test's game. */
@Mod("serverutilitycommands_clienttest")
public final class NeoForgeClientTests {
    public NeoForgeClientTests(Dist dist) {
        if (dist.isDedicatedServer()) {
            NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) -> ServerProbes.start(event.getServer()));
        } else {
            ClientTests.start();
        }
    }
}
