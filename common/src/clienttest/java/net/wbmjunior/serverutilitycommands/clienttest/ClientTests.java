package net.wbmjunior.serverutilitycommands.clienttest;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.wbmjunior.serverutilitycommands.ServerUtilityCommands;

import java.util.List;

/**
 * Runs the client tests: a real game joins a real dedicated server and the tests work both. Started with
 * scripts/client-test.sh, never in a player's game.
 */
public final class ClientTests {
    private ClientTests() {}

    interface Test {
        void runTest(GameTestContext context, TestServer server);
    }

    /** Called when the game loads. Does nothing unless the test script set the server to join. */
    public static void start() {
        String address = System.getProperty("suc.clienttest.server");
        if (address == null) return;
        Thread thread = new Thread(() -> run(address, Integer.getInteger("suc.clienttest.probes")), "SUC client tests");
        thread.setDaemon(true);
        thread.start();
    }

    private static void run(String address, int probes) {
        int failed = 0;
        TestServer server = new TestServer(probes);
        try {
            while (Minecraft.getInstance() == null) Thread.sleep(100);
            GameTestContext context = new GameTestContext(Minecraft.getInstance());
            context.waitFor("the title screen", 120, c -> c.isRunning() && c.getOverlay() == null && c.screen != null);
            for (Test test : List.of(new DedicatedServerGameTest(), new SucSweepGameTest(), new ChatMenuGameTest())) {
                try {
                    join(context, address);
                    test.runTest(context, server);
                } catch (Throwable t) {
                    failed++;
                    ServerUtilityCommands.LOG.error("SUC CLIENTTESTS {} failed", test.getClass().getSimpleName(), t);
                    context.takeScreenshot("failed-" + test.getClass().getSimpleName());
                }
                leave(context);
            }
        } catch (Throwable t) {
            failed++;
            ServerUtilityCommands.LOG.error("SUC CLIENTTESTS couldn't run", t);
        }
        ServerUtilityCommands.LOG.info(failed == 0 ? "SUC CLIENTTESTS PASSED" : "SUC CLIENTTESTS FAILED ({} tests)", failed);
        try {
            server.call("stop");
        } catch (RuntimeException | AssertionError e) {
            ServerUtilityCommands.LOG.warn("The test server didn't stop", e);
        }
        Minecraft.getInstance().execute(Minecraft.getInstance()::stop);
    }

    private static void join(GameTestContext context, String address) {
        context.runOnClient(c -> {
            Screen title = new TitleScreen();
            c.setScreen(title);
            ConnectScreen.startConnecting(title, c, ServerAddress.parseString(address),
                    new ServerData("SUC test", address, ServerData.Type.OTHER), false, null);
        });
        context.waitFor("the world", 60, c -> c.level != null && c.player != null && c.screen == null);
        context.waitTicks(40);
    }

    private static void leave(GameTestContext context) {
        context.runOnClient(c -> {
            if (c.level == null) return;
            c.level.disconnect();
            c.disconnect();
            c.setScreen(new TitleScreen());
        });
        context.waitTicks(20);
    }
}
