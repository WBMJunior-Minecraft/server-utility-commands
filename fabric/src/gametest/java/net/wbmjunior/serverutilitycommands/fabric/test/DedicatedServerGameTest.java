package net.wbmjunior.serverutilitycommands.fabric.test;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.suggestion.Suggestion;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.tree.CommandNode;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.commands.CommandBox;
import net.minecraft.commands.SuggestionBox;
import net.minecraft.server.MinecraftServer;
import net.wbmjunior.serverutilitycommands.ServerUtilityCommands;
import net.wbmjunior.serverutilitycommands.data.ServerDataStore;
import net.wbmjunior.serverutilitycommands.moderation.Mutes;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.wbmjunior.serverutilitycommands.compat.NameAndId;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;

/**
 * A real dedicated server with a real client on it: what a normal player's game is told it may run,
 * what the server does when they try the rest anyway, groups in tab completion asked of the server,
 * and a mute by every route a player can talk.
 */
public final class DedicatedServerGameTest implements FabricClientGameTest {
    private static final List<String> OP_ONLY = List.of("mute", "unmute", "warn", "freeze", "unfreeze", "heal", "feed", "fly", "god",
            "group", "gm", "prune", "restart", "maintenance", "admin", "invsee", "endersee", "vanish", "socialspy", "bring", "send",
            "each", "notify", "announce", "countdown", "delchat", "broadcast", "whois", "seen", "warnings", "delwarn", "setwarp",
            "delwarp", "setspawn", "setnick", "give", "gamemode", "kick", "ban", "op");
    private final List<String> failures = new ArrayList<>();

    @Override
    public void runTest(ClientGameTestContext context) {
        Properties properties = new Properties();
        properties.setProperty("enforce-secure-profile", "false");
        try (TestDedicatedServerContext server = context.worldBuilder().createServer(properties)) {
            try (TestDedicatedServerConnection connection = server.connect()) {
                connection.waitForChunksRender();
                String name = context.computeOnClient(client -> client.player.getName().getString());

                // 1. A normal player's game is only told about the commands they may run.
                Set<String> roots = context.computeOnClient(DedicatedServerGameTest::clientRoots);
                List<String> leaked = new ArrayList<>();
                for (String command : OP_ONLY) if (roots.contains(command)) leaked.add(command);
                check("a normal player's game isn't offered operator commands" + (leaked.isEmpty() ? "" : " (offered: " + leaked + ")"),
                        leaked.isEmpty());
                check("a normal player's game is offered their own commands",
                        roots.containsAll(List.of("home", "sethome", "spawn", "tpa", "tpaccept", "rtp", "afk", "warp", "msg")));

                // 2. Typed anyway, the server still refuses them.
                for (String command : List.of("fly", "god", "heal", "group create crew " + name, "mute " + name + " 10m",
                        "setwarp sneaky", "maintenance on", "give " + name + " diamond")) {
                    context.runOnClient(client -> client.getConnection().sendCommand(command));
                }
                connection.waitForServerboundPackets();
                server.waitFor(s -> true, 5);
                boolean refused = server.computeOnServer(s -> {
                    var player = s.getPlayerList().getPlayerByName(name);
                    return player != null && !player.getAbilities().mayfly && !player.getAbilities().invulnerable
                            && ServerDataStore.get().groups().get("crew") == null && !Mutes.isMuted(player.getUUID())
                            && !ServerDataStore.get().warps().containsKey("sneaky")
                            && !ServerDataStore.get().maintenance().on
                            && player.getInventory().countItem(net.minecraft.world.item.Items.DIAMOND) == 0;
                });
                check("the server refuses operator commands typed by a normal player", refused);

                // 3. As an operator, groups show in a vanilla command's tab completion, asked of the server.
                server.runCommand("op " + name);
                server.runCommand("group create crew " + name);
                context.waitTicks(10);
                Set<String> opRoots = context.computeOnClient(DedicatedServerGameTest::clientRoots);
                check("an operator's game is offered the operator commands", opRoots.contains("mute") && opRoots.contains("give"));
                List<String> offered = complete(context, "give #");
                check("the client is offered groups for /give, from the server: " + offered, offered.contains("#crew"));
                offered = complete(context, "give ");
                check("the client is still offered names and selectors for /give: " + offered,
                        offered.contains(name) && offered.contains("@a") && offered.contains("#crew"));
                offered = complete(context, "tp ");
                check("an operator's game completes /tp with names, selectors and places: " + offered,
                        offered.contains(name) && offered.contains("@a") && offered.contains("~") && offered.contains("#crew"));
                // ("tp <name> " offers nothing in plain 26.4 either, so it's left out.)
                List<String> blank = new ArrayList<>();
                for (String input : List.of("give ", "effect give ", "kill ", "clear ", "tp ", "tp " + name + " P", "teleport ",
                        "gamemode creative ", "xp add ", "msg ", "tell ", "w ", "spectate ", "execute as ", "execute at ",
                        "execute positioned ", "summon minecraft:pig ", "setblock ", "fill ", "spreadplayers ", "damage ",
                        "tag ", "team join crewteam ", "ride ", "rotate ", "particle minecraft:flame ", "playsound minecraft:block.anvil.land master ",
                        "title ", "tellraw ", "enchant ", "item replace entity ", "loot give ", "advancement grant ", "recipe give ",
                        "spawnpoint ", "attribute ", "scoreboard players set ", "bring ", "send ", "heal ", "feed ", "fly ")) {
                    if (complete(context, input).isEmpty()) blank.add(input.trim());
                }
                check("an operator's game completes every vanilla and SUC command that takes players or places" + (blank.isEmpty() ? "" : ": nothing for " + blank),
                        blank.isEmpty());
                offered = complete(context, "tp " + name.substring(0, 2));
                check("an operator's game completes a name started in /tp: " + offered, offered.contains(name));
                server.runCommand("deop " + name);
                context.waitTicks(10);
                offered = complete(context, "msg ");
                check("a normal player's game completes /msg names: " + offered, offered.contains(name));
                List<String> blankNormal = new ArrayList<>();
                for (String input : List.of("msg ", "tell ", "w ", "tpa ", "tpahere ", "tpaccept ", "tpdeny ", "teammsg ", "trigger ", "me ")) {
                    if (complete(context, input).isEmpty() && !input.equals("me ") && !input.equals("teammsg ") && !input.equals("trigger ")) blankNormal.add(input.trim());
                }
                check("a normal player's game completes the player commands it may use" + (blankNormal.isEmpty() ? "" : ": nothing for " + blankNormal),
                        blankNormal.isEmpty());
                offered = complete(context, "tpa ");
                check("a normal player's game completes /tpa names: " + offered, offered.contains(name));
                offered = complete(context, "msg #");
                check("a normal player isn't offered groups: " + offered, offered.stream().noneMatch(s -> s.startsWith("#")));

                // 4. A mute holds by every route a player can talk.
                server.runCommand("team add crewteam");
                server.runCommand("team join crewteam " + name);
                server.runCommand("mute " + name + " 10m testing");
                context.waitTicks(5);
                context.runOnClient(client -> clearChat(client));
                context.runOnClient(client -> client.getConnection().sendChat("muted chat line"));
                context.runOnClient(client -> client.getConnection().sendCommand("me muted emote line"));
                context.runOnClient(client -> client.getConnection().sendCommand("msg " + name + " muted direct line"));
                context.runOnClient(client -> client.getConnection().sendCommand("teammsg muted team line"));
                context.waitTicks(20);
                List<String> chat = context.computeOnClient(DedicatedServerGameTest::chatLines);
                List<String> through = new ArrayList<>();
                for (String line : chat) if (line.contains("muted") && line.contains(" line")) through.add(line);
                check("a mute blocks chat, /me, /msg and /teammsg" + (through.isEmpty() ? "" : " (got through: " + through + ")"),
                        through.isEmpty());
                check("the muted player is told why", chat.stream().anyMatch(l -> l.contains("You're muted")));
                server.runCommand("unmute " + name);
                context.waitTicks(5);
                context.runOnClient(client -> client.getConnection().sendChat("free chat line"));
                context.runOnClient(client -> client.getConnection().sendCommand("teammsg free team line"));
                context.waitTicks(20);
                chat = context.computeOnClient(DedicatedServerGameTest::chatLines);
                check("after unmute, chat and /teammsg arrive", chat.stream().anyMatch(l -> l.contains("free chat line"))
                        && chat.stream().anyMatch(l -> l.contains("free team line")));
                server.runCommand("team remove crewteam");
                server.runCommand("group delete crew");

                // 5. A second player on the server (one the server makes itself, since a test runs one game).
                server.runOnServer(s -> joinFake(s, "Bob"));
                context.waitTicks(10);
                UUID bobId = server.computeOnServer(s -> s.getPlayerList().getPlayerByName("Bob").getUUID());
                check("the game shows the second player in the player list",
                        context.computeOnClient(client -> client.getConnection().getPlayerInfo(bobId) != null));

                // Teleport requests, both ways, answered from the game.
                server.runCommand("execute as Bob run tp Bob ~150 ~ ~");
                server.runOnServer(s -> run(s, "Bob", "tpa " + name));
                context.waitTicks(5);
                context.runOnClient(client -> client.getConnection().sendCommand("tpaccept"));
                context.waitTicks(10);
                check("Bob's /tpa, accepted in the game, brings Bob over", server.computeOnServer(s ->
                        s.getPlayerList().getPlayerByName("Bob").distanceTo(s.getPlayerList().getPlayerByName(name)) < 2));
                server.runCommand("tp Bob ~200 ~ ~");
                context.runOnClient(client -> client.getConnection().sendCommand("tpa Bob"));
                context.waitTicks(5);
                server.runOnServer(s -> run(s, "Bob", "tpaccept"));
                context.waitTicks(20);
                check("the game's /tpa, accepted by Bob, moves the game's player", server.computeOnServer(s ->
                        s.getPlayerList().getPlayerByName("Bob").distanceTo(s.getPlayerList().getPlayerByName(name)) < 2)
                        && context.computeOnClient(client -> {
                            var bob = client.level.getPlayerByUUID(bobId);
                            return bob != null && bob.distanceTo(client.player) < 3;
                        }));

                // Vanish: the game stops showing Bob, and shows him again.
                server.runOnServer(s -> s.getPlayerList().op(new NameAndId(s.getPlayerList().getPlayerByName("Bob").getGameProfile())));
                server.runOnServer(s -> run(s, "Bob", "vanish"));
                context.waitTicks(10);
                check("a vanished player leaves the game's player list and world", context.computeOnClient(client ->
                        client.getConnection().getPlayerInfo(bobId) == null && client.level.getPlayerByUUID(bobId) == null));
                List<String> whileVanished = complete(context, "tpa ");
                check("the game isn't offered a vanished player's name: " + whileVanished, !whileVanished.contains("Bob"));
                server.runOnServer(s -> run(s, "Bob", "vanish"));
                context.waitTicks(10);
                check("after vanish again the game shows Bob", context.computeOnClient(client ->
                        client.getConnection().getPlayerInfo(bobId) != null && client.level.getPlayerByUUID(bobId) != null));
                server.runOnServer(s -> s.getPlayerList().deop(new NameAndId(s.getPlayerList().getPlayerByName("Bob").getGameProfile())));

                // Chat deletion: a message the game showed goes away from the game's chat.
                server.runCommand("op " + name);
                context.waitTicks(5);
                context.runOnClient(client -> client.getConnection().sendChat("please delete me line"));
                context.waitTicks(10);
                check("the game shows the chat line", context.computeOnClient(DedicatedServerGameTest::chatLines)
                        .stream().anyMatch(l -> l.contains("delete me line")));
                context.runOnClient(client -> client.getConnection().sendCommand("delchat " + name));
                context.waitTicks(80); // the game holds a delete until the line is three seconds old
                List<String> afterDelete = context.computeOnClient(DedicatedServerGameTest::chatLines);
                check("/delchat takes the line out of the game's chat, on a server without chat signing: " + afterDelete,
                        afterDelete.stream().noneMatch(l -> l.contains("delete me line")));

                // Scheduled restart: warned in the game, and cancelled.
                server.runOnServer(s -> net.wbmjunior.serverutilitycommands.config.Config.get().restarts.hostStartsServerAgain = true);
                server.runCommand("deop " + name);
                server.runCommand("op " + name);
                context.waitTicks(10);
                context.runOnClient(client -> clearChat(client));
                context.runOnClient(client -> client.getConnection().sendCommand("restart in 10m"));
                context.waitTicks(10);
                List<String> restartLines = context.computeOnClient(DedicatedServerGameTest::chatLines);
                check("the game is told a restart is coming: " + restartLines,
                        restartLines.stream().anyMatch(l -> l.contains("restarts in 10m")));
                context.runOnClient(client -> client.getConnection().sendCommand("restart cancel"));
                context.waitTicks(10);
                restartLines = context.computeOnClient(DedicatedServerGameTest::chatLines);
                check("the game is told the restart was cancelled: " + restartLines,
                        restartLines.stream().anyMatch(l -> l.toLowerCase().contains("cancel")));
                check("a cancelled restart leaves nothing scheduled",
                        server.computeOnServer(s -> net.wbmjunior.serverutilitycommands.server.Restarts.next() == null));
                server.runOnServer(s -> s.getPlayerList().remove(s.getPlayerList().getPlayerByName("Bob")));
            }
        }
        ServerUtilityCommands.LOG.info(failures.isEmpty() ? "SUC SERVERTEST PASSED" : "SUC SERVERTEST FAILED: {}", failures);
        if (!failures.isEmpty()) throw new AssertionError(failures.size() + " dedicated server checks failed: " + failures);
    }

    private static void joinFake(MinecraftServer server, String name) {
        UUID id = UUID.nameUUIDFromBytes(("OfflinePlayer:" + name).getBytes(StandardCharsets.UTF_8));
        GameProfile profile = new GameProfile(id, name);
        ServerPlayer player = new ServerPlayer(server, server.overworld(), profile, ClientInformation.createDefault());
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        server.getPlayerList().placeNewPlayer(connection, player, CommonListenerCookie.createInitial(profile, false));
    }

    private static void run(MinecraftServer server, String player, String command) {
        server.getCommands().performPrefixedCommand(server.getPlayerList().getPlayerByName(player).createCommandSourceStack(), command);
    }

    private void check(String what, boolean ok) {
        if (!ok) failures.add(what);
        ServerUtilityCommands.LOG.info("SUC SERVERTEST {} {}", ok ? "ok  " : "FAIL", what);
    }

    private static SuggestionBox box(Minecraft client) throws ReflectiveOperationException {
        return client.getConnection().commandSuggestions();
    }

    @SuppressWarnings("unchecked")
    private static Set<String> clientRoots(Minecraft client) {
        Set<String> out = new TreeSet<>();
        try {
            Field field = CommandBox.class.getDeclaredField("dispatcher");
            field.setAccessible(true);
            CommandDispatcher<?> dispatcher = (CommandDispatcher<?>) field.get(box(client));
            for (CommandNode<?> node : dispatcher.getRoot().getChildren()) out.add(node.getName());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        return out;
    }

    /** What the client's own completion offers, the way its chat box asks for it. */
    private static List<String> complete(ClientGameTestContext context, String input) {
        CompletableFuture<Suggestions> future = context.computeOnClient(client -> {
            try {
                return box(client).parse(input, client.getConnection().getSuggestionsProvider()).computeSuggestions();
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        });
        for (int i = 0; i < 60 && !future.isDone(); i++) context.waitTick();
        List<String> out = new ArrayList<>();
        if (future.isDone()) for (Suggestion s : future.join().getList()) out.add(s.getText());
        return out;
    }

    @SuppressWarnings("unchecked")
    private static List<GuiMessage> messages(Minecraft client) {
        try {
            Field field = net.minecraft.client.gui.components.ChatComponent.class.getDeclaredField("allMessages");
            field.setAccessible(true);
            return (List<GuiMessage>) field.get(net.wbmjunior.serverutilitycommands.compat.ClientChat.get());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static List<String> chatLines(Minecraft client) {
        List<String> out = new ArrayList<>();
        for (GuiMessage m : messages(client)) out.add(m.content().getString());
        return out;
    }

    private static void clearChat(Minecraft client) {
        messages(client).clear();
    }
}
