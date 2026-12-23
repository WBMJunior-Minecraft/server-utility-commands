package net.wbmjunior.serverutilitycommands.clienttest;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.PlayerChatMessage;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.wbmjunior.serverutilitycommands.ServerUtilityCommands;
import net.wbmjunior.serverutilitycommands.config.Config;
import net.wbmjunior.serverutilitycommands.data.ServerDataStore;
import net.wbmjunior.serverutilitycommands.moderation.Mutes;
import net.wbmjunior.serverutilitycommands.server.Restarts;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/**
 * The server's half of the client tests: what they do or look up on the dedicated server. The test's game asks
 * for these by name over a local connection that only opens when the test starts the server.
 */
public final class ServerProbes {
    private ServerProbes() {}

    /** Called when any server started. Does nothing unless the test gave it a port. */
    public static void start(MinecraftServer server) {
        Integer port = Integer.getInteger("suc.clienttest.probes");
        if (port == null || !server.isDedicatedServer()) return;
        Thread thread = new Thread(() -> listen(server, port), "SUC test probes");
        thread.setDaemon(true);
        thread.start();
    }

    private static void listen(MinecraftServer server, int port) {
        try (ServerSocket listener = new ServerSocket(port, 5, InetAddress.getLoopbackAddress())) {
            ServerUtilityCommands.LOG.info("SUC test probes ready");
            while (true) {
                try (Socket socket = listener.accept()) {
                    ObjectInputStream in = new ObjectInputStream(socket.getInputStream());
                    String probe = (String) in.readObject();
                    String[] args = (String[]) in.readObject();
                    Object answer = server.submit(() -> call(server, probe, args)).join();
                    ObjectOutputStream out = new ObjectOutputStream(socket.getOutputStream());
                    out.writeObject(answer);
                    out.flush();
                } catch (IOException | ClassNotFoundException | RuntimeException e) {
                    ServerUtilityCommands.LOG.error("SUC test probe failed", e);
                }
            }
        } catch (IOException e) {
            ServerUtilityCommands.LOG.error("SUC test probes couldn't start", e);
        }
    }

    private static Object call(MinecraftServer server, String probe, String[] args) {
        Class<?>[] types = new Class<?>[args.length + 1];
        Arrays.fill(types, String.class);
        types[0] = MinecraftServer.class;
        Object[] values = new Object[args.length + 1];
        values[0] = server;
        System.arraycopy(args, 0, values, 1, args.length);
        try {
            Method method = ServerProbes.class.getMethod(probe, types);
            return method.invoke(null, values);
        } catch (InvocationTargetException e) {
            ServerUtilityCommands.LOG.error("SUC test probe {} threw", probe, e.getCause());
            return new ArrayList<>(List.of("threw", String.valueOf(e.getCause())));
        } catch (ReflectiveOperationException e) {
            return new ArrayList<>(List.of("threw", String.valueOf(e)));
        }
    }

    private static ServerPlayer player(MinecraftServer server, String name) {
        return server.getPlayerList().getPlayerByName(name);
    }

    // ---- the probes

    public static void console(MinecraftServer server, String command) {
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command);
    }

    public static void stop(MinecraftServer server) {
        server.halt(false);
    }

    /** Runs a command as a player. */
    public static void run(MinecraftServer server, String name, String command) {
        server.getCommands().performPrefixedCommand(player(server, name).createCommandSourceStack(), command);
    }

    /** Puts a player on the server that has no game behind it, since a test runs one game. */
    public static UUID joinFake(MinecraftServer server, String name) {
        UUID id = UUID.nameUUIDFromBytes(("OfflinePlayer:" + name).getBytes(StandardCharsets.UTF_8));
        GameProfile profile = new GameProfile(id, name);
        ServerPlayer player = new ServerPlayer(server, server.overworld(), profile, ClientInformation.createDefault());
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        ServerUtilityCommands.selfTestConnection.accept(connection);
        server.getPlayerList().placeNewPlayer(connection, player, CommonListenerCookie.createInitial(profile, false));
        return id;
    }

    public static void removeFake(MinecraftServer server, String name) {
        ServerPlayer player = player(server, name);
        if (player != null) server.getPlayerList().remove(player);
    }

    public static void op(MinecraftServer server, String name) {
        server.getPlayerList().op(player(server, name).getGameProfile());
    }

    public static void deop(MinecraftServer server, String name) {
        server.getPlayerList().deop(player(server, name).getGameProfile());
    }

    /** Whether none of the operator commands a normal player tried did anything. */
    public static boolean refusedEverything(MinecraftServer server, String name) {
        ServerPlayer player = player(server, name);
        return player != null && !player.getAbilities().mayfly && !player.getAbilities().invulnerable
                && ServerDataStore.get().groups().get("crew") == null && !Mutes.isMuted(player.getUUID())
                && !ServerDataStore.get().warps().containsKey("sneaky")
                && !ServerDataStore.get().maintenance().on
                && player.getInventory().countItem(Items.DIAMOND) == 0;
    }

    /** How far apart two players are across the ground: a real player falls, one with no game behind it hangs in the air. */
    public static double distance(MinecraftServer server, String one, String other) {
        ServerPlayer a = player(server, one);
        ServerPlayer b = player(server, other);
        return Math.hypot(a.getX() - b.getX(), a.getZ() - b.getZ());
    }

    /** Lets /restart work here, as on a server whose host starts it again. */
    public static void allowRestarts(MinecraftServer server) {
        Config.get().restarts.hostStartsServerAgain = true;
    }

    public static boolean restartScheduled(MinecraftServer server) {
        return Restarts.next() != null;
    }

    public static List<String> inventory(MinecraftServer server, String name) {
        ServerPlayer player = player(server, name);
        List<String> out = new ArrayList<>();
        var inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack stack = inv.getItem(i);
            if (!stack.isEmpty()) out.add(i + ":" + stack);
        }
        if (!player.containerMenu.getCarried().isEmpty()) out.add("carried:" + player.containerMenu.getCarried());
        return out;
    }

    public static List<String> itemsOnGround(MinecraftServer server, String name) {
        List<String> out = new ArrayList<>();
        ServerPlayer p = player(server, name);
        // Every menu icon has its own name. The land drops items too, like sugar cane with nothing to stand on.
        for (ItemEntity e : p.level().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(16))) {
            if (e.getItem().has(DataComponents.CUSTOM_NAME)) out.add(e.getItem().toString());
        }
        return out;
    }

    public static int[] diamonds(MinecraftServer server, String one, String other) {
        return new int[] {player(server, one).getInventory().countItem(Items.DIAMOND), player(server, other).getInventory().countItem(Items.DIAMOND)};
    }

    /** A chat message from a player with no game behind it. */
    public static void chat(MinecraftServer server, String name, String text) {
        ServerPlayer player = player(server, name);
        server.getPlayerList().broadcastChatMessage(PlayerChatMessage.unsigned(player.getUUID(), text), player,
                ChatType.bind(ChatType.CHAT, player));
    }

    /** Whether a player with no game behind it is gone: its connection closing is the kick. */
    public static boolean sentHome(MinecraftServer server, String name) {
        ServerPlayer player = player(server, name);
        return player == null || !player.connection.isAcceptingMessages();
    }

    public static boolean online(MinecraftServer server, String name) {
        return player(server, name) != null;
    }

    /** What the block at a place is, loading its chunk if needed. */
    public static String block(MinecraftServer server, String x, String y, String z) {
        return server.overworld().getBlockState(new net.minecraft.core.BlockPos(Integer.parseInt(x), Integer.parseInt(y), Integer.parseInt(z))).toString();
    }
}
