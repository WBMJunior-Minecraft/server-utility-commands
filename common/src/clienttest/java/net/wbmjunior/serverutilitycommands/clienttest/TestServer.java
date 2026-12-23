package net.wbmjunior.serverutilitycommands.clienttest;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.InetAddress;
import java.net.Socket;
import java.util.List;

/** The dedicated server the test's game is on. It's a process of its own, so what runs there is a named {@link ServerProbes} method. */
public final class TestServer {
    private final int port;

    TestServer(int port) {
        this.port = port;
    }

    /** Runs a {@link ServerProbes} method on the server's thread and returns what it returned. */
    @SuppressWarnings("unchecked")
    public <T> T call(String probe, String... args) {
        try (Socket socket = new Socket(InetAddress.getLoopbackAddress(), port)) {
            ObjectOutputStream out = new ObjectOutputStream(socket.getOutputStream());
            out.writeObject(probe);
            out.writeObject(args);
            out.flush();
            Object answer = new ObjectInputStream(socket.getInputStream()).readObject();
            if (answer instanceof List<?> list && !list.isEmpty() && "threw".equals(list.getFirst())) {
                throw new AssertionError("The server's " + probe + " threw " + list.getLast());
            }
            return (T) answer;
        } catch (IOException | ClassNotFoundException e) {
            throw new IllegalStateException("The test server didn't answer " + probe, e);
        }
    }

    /** Runs a command from the server console. */
    public void runCommand(String command) {
        call("console", command);
    }
}
