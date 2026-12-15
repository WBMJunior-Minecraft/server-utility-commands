package net.wbmjunior.serverutilitycommands.fabric.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.wbmjunior.serverutilitycommands.chatmenu.ChatMenuClientTest;

/** Opens a world, then right-clicks chat lines and works the chat menu in a real game window. */
public final class ChatMenuGameTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getConnection().waitForChunksRender();
            context.runOnClient(client -> ChatMenuClientTest.setUp());
            context.waitTicks(10);
            int failures = context.computeOnClient(client -> ChatMenuClientTest.run());
            context.runOnClient(client -> ChatMenuClientTest.openForPicture());
            context.waitTicks(2);
            context.takeScreenshot("chat-menu");
            if (failures > 0) throw new AssertionError(failures + " chat menu checks failed, see the log");
        }
    }
}
