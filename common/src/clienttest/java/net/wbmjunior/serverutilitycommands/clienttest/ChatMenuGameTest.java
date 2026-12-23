package net.wbmjunior.serverutilitycommands.clienttest;

import com.mojang.blaze3d.platform.InputConstants;
import net.wbmjunior.serverutilitycommands.chatmenu.ChatMenuClientTest;

/** Right-clicks chat lines and works the chat menu in a real game window. */
final class ChatMenuGameTest implements ClientTests.Test {
    @Override
    public void runTest(GameTestContext context, TestServer server) {
        context.runOnClient(client -> ChatMenuClientTest.setUp());
        context.waitTicks(10);
        int failures = context.computeOnClient(client -> ChatMenuClientTest.run());
        context.runOnClient(client -> ChatMenuClientTest.openForPicture());
        context.takeScreenshot("chat-menu");
        if (failures > 0) throw new AssertionError(failures + " chat menu checks failed, see the log");

        // The same through the game's real mouse handling, so button numbers are checked too.
        context.runOnClient(client -> ChatMenuClientTest.allowAll());
        double[] at = context.computeOnClient(client -> ChatMenuClientTest.newestLineInWindow());
        context.pressKey(InputConstants.KEY_ESCAPE);
        context.click(at[0], at[1], InputConstants.MOUSE_BUTTON_LEFT);
        if (context.computeOnClient(client -> ChatMenuClientTest.menuOpen())) {
            throw new AssertionError("a real left-click on a message opened the menu");
        }
        context.click(at[0], at[1], InputConstants.MOUSE_BUTTON_RIGHT);
        if (!context.computeOnClient(client -> ChatMenuClientTest.menuOpen())) {
            throw new AssertionError("a real right-click on a message didn't open the menu");
        }
        context.pressKey(InputConstants.KEY_ESCAPE);
        if (context.computeOnClient(client -> ChatMenuClientTest.menuOpen())) {
            throw new AssertionError("Escape didn't close the menu");
        }
    }
}
