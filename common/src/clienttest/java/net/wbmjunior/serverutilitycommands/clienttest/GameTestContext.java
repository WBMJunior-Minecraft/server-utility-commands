package net.wbmjunior.serverutilitycommands.clienttest;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.Screenshot;

import java.io.File;
import java.lang.reflect.Method;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Drives a real game window from the test's own thread. Fabric has a game test API for this from 1.21.4; this
 * is the small part of it SUC's tests use, with the same names, so the tests stay close to master's and run
 * on NeoForge too.
 */
public final class GameTestContext {
    private final Minecraft client;

    GameTestContext(Minecraft client) {
        this.client = client;
    }

    public void runOnClient(Consumer<Minecraft> action) {
        client.submit(() -> action.accept(client)).join();
    }

    public <T> T computeOnClient(Function<Minecraft, T> action) {
        return client.submit(() -> action.apply(client)).join();
    }

    public void waitTick() {
        waitTicks(1);
    }

    public void waitTicks(int ticks) {
        try {
            Thread.sleep(50L * ticks);
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
        // Let the game catch up when it draws slowly.
        runOnClient(c -> {});
        runOnClient(c -> {});
    }

    /** Waits up to a number of seconds for something to be true in the game. */
    public void waitFor(String what, int seconds, Function<Minecraft, Boolean> condition) {
        long end = System.currentTimeMillis() + seconds * 1000L;
        while (!computeOnClient(condition)) {
            if (System.currentTimeMillis() > end) throw new AssertionError("Waited " + seconds + " s for " + what);
            waitTicks(4);
        }
    }

    public void takeScreenshot(String name) {
        waitTicks(4);
        runOnClient(c -> {
            try (NativeImage image = Screenshot.takeScreenshot(c.getMainRenderTarget())) {
                image.writeToFile(new File(c.gameDirectory, name + ".png"));
            } catch (java.io.IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        });
    }

    /** Moves the mouse and presses a button through the game's own mouse handling, as the window system would. */
    public void click(double x, double y, int button) {
        runOnClient(c -> {
            try {
                Method move = MouseHandler.class.getDeclaredMethod("onMove", long.class, double.class, double.class);
                Method press = MouseHandler.class.getDeclaredMethod("onPress", long.class, int.class, int.class, int.class);
                move.setAccessible(true);
                press.setAccessible(true);
                long window = c.getWindow().getWindow();
                move.invoke(c.mouseHandler, window, x, y);
                press.invoke(c.mouseHandler, window, button, 1, 0);
                press.invoke(c.mouseHandler, window, button, 0, 0);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        });
        waitTick();
    }

    public void pressKey(int key) {
        runOnClient(c -> {
            c.keyboardHandler.keyPress(c.getWindow().getWindow(), key, 0, 1, 0);
            c.keyboardHandler.keyPress(c.getWindow().getWindow(), key, 0, 0, 0);
        });
        waitTick();
    }
}
