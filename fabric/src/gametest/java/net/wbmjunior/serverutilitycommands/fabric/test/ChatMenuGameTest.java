package net.wbmjunior.serverutilitycommands.fabric.test;

import com.mojang.blaze3d.platform.InputConstants;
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

            // The same through the game's real mouse handling, so button numbers are checked too.
            context.runOnClient(client -> ChatMenuClientTest.allowAll());
            double[] at = context.computeOnClient(client -> ChatMenuClientTest.newestLineInWindow());
            context.getInput().setCursorPos(at[0], at[1]);
            context.waitTick();
            context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
            context.waitTick();
            if (context.computeOnClient(client -> ChatMenuClientTest.menuOpen())) {
                throw new AssertionError("a real left-click on a message opened the menu");
            }
            context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
            context.waitTick();
            if (!context.computeOnClient(client -> ChatMenuClientTest.menuOpen())) {
                throw new AssertionError("a real right-click on a message didn't open the menu");
            }
            context.getInput().pressKey(InputConstants.KEY_ESCAPE);
            context.waitTick();
        }
    }
}
