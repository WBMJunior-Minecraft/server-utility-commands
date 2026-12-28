package net.wbmjunior.serverutilitycommands.fabric.test;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.suggestion.Suggestion;
import com.mojang.brigadier.suggestion.Suggestions;
import io.netty.channel.embedded.EmbeddedChannel;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.commands.SuggestionBox;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.PlayerChatMessage;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.wbmjunior.serverutilitycommands.ServerUtilityCommands;
import net.wbmjunior.serverutilitycommands.chatmenu.ChatMenuClientTest;
import net.wbmjunior.serverutilitycommands.gui.screen.AdminHome;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Goes through SUC the way a staff member's game does on a real dedicated server: every chat button SUC
 * sends is checked the way the game checks a click, menus are clicked with the game's own clicks, the chat
 * menu runs on what the server really sent, and commands complete and fail the way a player sees them.
 */
public final class SucSweepGameTest implements FabricClientGameTest {
    private final List<String> failures = new ArrayList<>();

    @Override
    public void runTest(ClientGameTestContext context) {
        Properties properties = new Properties();
        properties.setProperty("enforce-secure-profile", "false");
        try (TestDedicatedServerContext server = context.worldBuilder().createServer(properties)) {
            try (TestDedicatedServerConnection connection = server.connect()) {
                connection.waitForChunksRender();
                String name = context.computeOnClient(client -> client.player.getName().getString());
                server.runOnServer(s -> net.wbmjunior.serverutilitycommands.config.Config.get().restarts.hostStartsServerAgain = true);
                server.runCommand("op " + name);
                server.runOnServer(s -> joinFake(s, "Bob"));
                server.runCommand("give Bob diamond 10");
                context.waitTicks(20);
                // 1. Every button SUC puts in chat, checked as the game checks a click on it.
                context.runOnClient(SucSweepGameTest::clearChat);
                for (String command : List.of("sethome base", "homes", "setwarp shop", "warps", "warp", "mute Bob 10m sweep", "mutelist",
                        "warn Bob sweep warning", "warnings Bob", "chatlog", "restart in 10m", "restart", "maintenance on sweep",
                        "maintenance", "maintenance off", "group add crew Bob," + name, "group list", "group show crew", "prune here 2",
                        "prune show", "prune backups", "prune protect list", "prune", "whois Bob", "seen Bob", "socialspy", "socialspy",
                        "unmute Bob", "tpahere Bob", "back", "admin Bob")) {
                    send(context, command);
                    context.waitTicks(4);
                    context.runOnClient(client -> { if (client.player.containerMenu != client.player.inventoryMenu) client.player.closeContainer(); });
                }
                server.runOnServer(s -> run(s, "Bob", "tpa " + name));
                context.waitTicks(10);
                send(context, "restart cancel");
                send(context, "prune cancel");
                context.waitTicks(10);
                Map<String, String> buttons = context.computeOnClient(SucSweepGameTest::checkButtons);
                List<String> problems = new ArrayList<>();
                Set<String> everyone = Set.of("home", "warp", "tpaccept", "tpdeny", "tpa", "tpahere", "back", "spawn", "homes", "warps", "rtp");
                List<String> asksStaff = new ArrayList<>();
                buttons.forEach((cmd, result) -> {
                    boolean forEveryone = everyone.contains(cmd.split(" ")[0]);
                    if (forEveryone && !result.equals("NO_ISSUES")) problems.add("/" + cmd + " -> " + result);
                    if (!forEveryone && !result.equals("NO_ISSUES") && !result.equals("PERMISSIONS_REQUIRED")) problems.add("/" + cmd + " -> " + result);
                    if (result.equals("PERMISSIONS_REQUIRED")) asksStaff.add(cmd.split(" ")[0]);
                });
                ServerUtilityCommands.LOG.info("SUC SWEEP staff buttons the game confirms first (its own safety step): {}", new java.util.TreeSet<>(asksStaff));
                ServerUtilityCommands.LOG.info("SUC SWEEP chat buttons seen: {}", buttons);
                check("chat buttons were found to check (" + buttons.size() + ")", buttons.size() >= 10);
                check("every chat button for everyone runs without the game asking first, and none is broken" + (problems.isEmpty() ? "" : ": " + problems),
                        problems.isEmpty());

                // 2. Wrong input gets a plain answer, never "An unexpected error occurred".
                context.runOnClient(SucSweepGameTest::clearChat);
                for (String command : List.of("home nosuch", "delhome nosuch", "warp nosuch", "delwarp nosuch", "mute Bob 5x",
                        "mute nosuchplayer 10m", "unmute nosuchplayer", "warnings nosuchplayer", "delwarn Bob 99", "delwarn Bob 0",
                        "freeze nosuchplayer", "whois nosuchplayer", "seen nosuchplayer", "tpa " + name, "tpaccept", "tpdeny nosuch",
                        "tpacancel", "group show nosuch", "group remove nosuch Bob", "group split #all 0", "group pick #all 0 it",
                        "prune undo nosuch", "prune confirm", "prune area minecraft:overworld 0 0 999999 999999", "prune here 9999",
                        "prune protect remove nosuch", "prune backups delete nosuch", "restart in 0s", "restart in -5m", "restart in abc",
                        "restart cancel", "maintenance allow nosuchplayer", "maintenance disallow nosuchplayer", "delchat nosuch",
                        "delchat Bob -1", "delchat key zz", "chatlog nosuch", "nick " + "x".repeat(300), "setnick nosuch hi",
                        "countdown 0", "countdown 99999", "each #all", "each #nosuchgroup say {player}", "send #all warp nosuch",
                        "gm nosuch", "pvp maybe Bob", "notify #nosuch hi", "announce #all", "invsee nosuch", "admin nosuch",
                        "suc nosuch", "rtp")) {
                    send(context, command);
                    context.waitTicks(3);
                    context.runOnClient(client -> { if (client.player.containerMenu != client.player.inventoryMenu) client.player.closeContainer(); });
                }
                context.waitTicks(10);
                List<String> chat = context.computeOnClient(SucSweepGameTest::chatLines);
                List<String> unexpected = chat.stream().filter(l -> l.contains("unexpected error") || l.contains("Exception")).toList();
                check("wrong input never gives an unexpected error" + (unexpected.isEmpty() ? "" : ": " + unexpected), unexpected.isEmpty());

                // 3. SUC's own commands complete in the game.
                List<String> blank = new ArrayList<>();
                for (String input : List.of("home ", "delhome ", "warp ", "delwarp ", "mute ", "mute Bob ", "unmute ", "warn ", "warnings ",
                        "delwarn ", "freeze ", "unfreeze ", "whois ", "seen ", "heal ", "feed ", "fly ", "god ", "setnick ", "invsee ", "endersee ",
                        "admin ", "group ", "group show ", "group add ", "prune ", "prune here ", "prune protect ", "restart ",
                        "restart in ", "maintenance ", "maintenance allow ", "delchat ", "chatlog ", "bring ", "send ", "send Bob ",
                        "gm ", "pvp ", "notify ", "announce ", "countdown ", "each ", "tpaccept ", "tpdeny ", "suc ")) {
                    if (complete(context, input).isEmpty()) blank.add(input.trim());
                }
                check("every SUC command completes its next argument" + (blank.isEmpty() ? "" : ": nothing for " + blank), blank.isEmpty());
                // An operator is offered warp and home names too (they weren't on 26.4).
                List<String> warps = complete(context, "warp ");
                List<String> homes = complete(context, "home ");
                List<String> delwarps = complete(context, "delwarp ");
                check("an operator is offered warp and home names: warp " + warps + ", home " + homes + ", delwarp " + delwarps,
                        warps.contains("shop") && homes.contains("base") && delwarps.contains("shop"));
                // The same through the chat screen, as a player types it.
                List<String> typedWarp = chatScreenSuggestions(context, "/warp ");
                List<String> typedHome = chatScreenSuggestions(context, "/home ");
                check("typing /warp and /home in chat offers the names to an operator: " + typedWarp + " " + typedHome,
                        typedWarp.contains("shop") && typedHome.contains("base"));

                // 4. The admin menu with the game's own clicks: each page opens, and no click puts an icon in a player's hands.
                List<String> before = server.computeOnServer(s -> inventory(s.getPlayerList().getPlayerByName(name)));
                List<String> pagesThatDidNotOpen = new ArrayList<>();
                for (int page : List.of(AdminHome.PLAYERS, AdminHome.MUTES, AdminHome.CHAT, AdminHome.WARPS, AdminHome.GROUPS, AdminHome.PRUNE, AdminHome.SERVER)) {
                    // The server answers a click a moment later, much later when the computer is busy, so wait for the page itself.
                    send(context, "admin");
                    String home = titleOnceNot(context, null);
                    context.runOnClient(client -> click(client, page, 0, ContainerInput.PICKUP));
                    String after = titleOnceNot(context, home);
                    if (after == null || after.equals(home)) pagesThatDidNotOpen.add(page + " (" + home + " -> " + after + ")");
                    context.runOnClient(client -> client.player.closeContainer());
                    context.waitTicks(2);
                }
                check("every admin page opens from the dashboard" + (pagesThatDidNotOpen.isEmpty() ? "" : ": " + pagesThatDidNotOpen),
                        pagesThatDidNotOpen.isEmpty());
                server.runCommand("gamemode creative " + name);
                send(context, "admin");
                context.waitTicks(5);
                for (ContainerInput input : List.of(ContainerInput.SWAP, ContainerInput.THROW, ContainerInput.CLONE, ContainerInput.QUICK_MOVE,
                        ContainerInput.PICKUP_ALL, ContainerInput.QUICK_CRAFT)) {
                    for (int slot : List.of(AdminHome.STATUS, AdminHome.DAY, AdminHome.BROADCAST)) {
                        context.runOnClient(client -> click(client, slot, 0, input));
                        context.runOnClient(client -> click(client, slot, 1, input));
                        context.waitTicks(2);
                        // Weather and time buttons do their job; that's fine. Only what ends up in hands matters here.
                        if (context.computeOnClient(client -> client.player.containerMenu == client.player.inventoryMenu)) {
                            send(context, "admin");
                            context.waitTicks(4);
                        }
                    }
                }
                // F moves an icon to the other hand on the player's screen. The menu doesn't have that slot, so the server must put it right.
                send(context, "admin");
                context.waitTicks(10);
                context.runOnClient(client -> click(client, AdminHome.STATUS, 40, ContainerInput.SWAP));
                context.waitTicks(20);
                String offhand = context.computeOnClient(client -> client.player.getOffhandItem().getHoverName().getString());
                check("F over an admin menu icon leaves nothing in the player's other hand on their screen: " + offhand, offhand.equals("Air"));
                context.runOnClient(client -> client.player.closeContainer());
                context.waitTicks(5);
                server.runCommand("gamemode survival " + name);
                List<String> after = server.computeOnServer(s -> inventory(s.getPlayerList().getPlayerByName(name)));
                List<String> dropped = server.computeOnServer(s -> {
                    List<String> out = new ArrayList<>();
                    var p = s.getPlayerList().getPlayerByName(name);
                    for (var e : p.level().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, p.getBoundingBox().inflate(16)))
                        out.add(e.getItem().toString());
                    return out;
                });
                check("no admin menu click puts an icon in the player's inventory: " + before + " -> " + after, before.equals(after));
                check("no admin menu click drops an icon on the ground: " + dropped, dropped.isEmpty());

                // 5. /invsee moves real items without making or losing any.
                send(context, "invsee Bob");
                context.waitTicks(5);
                int rows = context.computeOnClient(client -> client.player.containerMenu.slots.size() - 36);
                int bobHotbar = context.computeOnClient(client -> {
                    var slots = client.player.containerMenu.slots;
                    for (int i = 0; i < rows; i++) if (slots.get(i).getItem().is(Items.DIAMOND)) return i;
                    return -1;
                });
                check("/invsee shows Bob's diamonds in the game", bobHotbar >= 0);
                if (bobHotbar >= 0) {
                    context.runOnClient(client -> click(client, bobHotbar, 0, ContainerInput.PICKUP));
                    context.waitTicks(2);
                    context.runOnClient(client -> click(client, rows + 5, 0, ContainerInput.PICKUP));
                    context.waitTicks(5);
                    int[] counts = server.computeOnServer(s -> new int[] {
                            s.getPlayerList().getPlayerByName("Bob").getInventory().countItem(Items.DIAMOND),
                            s.getPlayerList().getPlayerByName(name).getInventory().countItem(Items.DIAMOND)});
                    check("taking Bob's diamonds through /invsee moves all 10 and makes none: Bob " + counts[0] + ", staff " + counts[1],
                            counts[0] == 0 && counts[1] == 10);
                    context.runOnClient(client -> click(client, rows + 5, 0, ContainerInput.QUICK_MOVE));
                    context.waitTicks(5);
                    counts = server.computeOnServer(s -> new int[] {
                            s.getPlayerList().getPlayerByName("Bob").getInventory().countItem(Items.DIAMOND),
                            s.getPlayerList().getPlayerByName(name).getInventory().countItem(Items.DIAMOND)});
                    check("shift-clicking them back keeps the total at 10: Bob " + counts[0] + ", staff " + counts[1],
                            counts[0] + counts[1] == 10 && counts[0] == 10);
                }
                context.runOnClient(client -> client.player.closeContainer());
                context.waitTicks(5);

                // 6. The chat menu with the list of actions the server really sent. The wrong-input batch muted Bob, and a muted
                // player's chat rightly never reaches anyone, so unmute him first.
                send(context, "unmute Bob");
                context.waitTicks(5);
                server.runOnServer(s -> {
                    ServerPlayer bob = s.getPlayerList().getPlayerByName("Bob");
                    s.getPlayerList().broadcastChatMessage(PlayerChatMessage.unsigned(bob.getUUID(), "bob's line for the menu"), bob,
                            ChatType.bind(ChatType.CHAT, bob));
                });
                context.waitTicks(10);
                context.runOnClient(client -> ChatMenuClientTest.openChat());
                context.waitTicks(3);
                List<String> newest = context.computeOnClient(client -> {
                    List<String> lines = chatLines(client);
                    return new ArrayList<>(lines.subList(0, Math.min(3, lines.size())));
                });
                List<String> sentActions = context.computeOnClient(client -> ChatMenuClientTest.serverActions());
                ServerUtilityCommands.LOG.info("SUC SWEEP newest chat lines before right-click: {}", (Object) newest);
                ServerUtilityCommands.LOG.info("SUC SWEEP menu actions from the server: {}", (Object) sentActions);
                List<String> labels = context.computeOnClient(client -> ChatMenuClientTest.rightClickNewest());
                check("right-clicking Bob's message offers the staff actions the server allows: " + labels,
                        labels.containsAll(List.of("Delete message", "Mute...", "Warn...", "Kick", "Open admin page", "Cancel")));
                context.runOnClient(client -> ChatMenuClientTest.clickRow("Delete message"));
                context.waitTicks(80);
                check("the chat menu's Delete takes the message out of the game's chat",
                        context.computeOnClient(SucSweepGameTest::chatLines).stream().noneMatch(l -> l.contains("bob's line for the menu")));
                context.runOnClient(client -> ChatMenuClientTest.closeChat());
                server.runCommand("deop " + name);
                context.waitTicks(10);
                server.runOnServer(s -> {
                    ServerPlayer bob = s.getPlayerList().getPlayerByName("Bob");
                    s.getPlayerList().broadcastChatMessage(PlayerChatMessage.unsigned(bob.getUUID(), "another line"), bob,
                            ChatType.bind(ChatType.CHAT, bob));
                });
                context.waitTicks(10);
                context.runOnClient(client -> ChatMenuClientTest.openChat());
                context.waitTicks(3);
                labels = context.computeOnClient(client -> ChatMenuClientTest.rightClickNewest());
                check("a normal player gets no chat menu: " + labels, labels.isEmpty());
                context.runOnClient(client -> ChatMenuClientTest.closeChat());
                server.runCommand("op " + name);
                context.waitTicks(10);

                // 7. What a player sees: a nickname in the tab list, a restart countdown on screen, maintenance sending others home.
                send(context, "nick &cSweeper");
                context.waitTicks(10);
                String tab = context.computeOnClient(client -> {
                    PlayerInfo info = client.getConnection().getPlayerInfo(client.player.getUUID());
                    return info == null || info.getTabListDisplayName() == null ? null : info.getTabListDisplayName().getString();
                });
                check("a nickname shows in the game's tab list: " + tab, tab != null && tab.contains("Sweeper"));
                send(context, "nick off");
                send(context, "restart in 12s");
                context.waitTicks(60);
                String title = context.computeOnClient(SucSweepGameTest::hudTitle);
                check("a restart counts down on the game's screen: " + title, title != null && !title.isBlank());
                send(context, "restart cancel");
                context.waitTicks(10);
                check("a cancelled restart doesn't stop the server", server.computeOnServer(s -> s.isRunning()));
                send(context, "maintenance on testing maintenance");
                context.waitTicks(10);
                check("maintenance sends a player who isn't staff home, and keeps staff on",
                        server.computeOnServer(s -> {
                            ServerPlayer bob = s.getPlayerList().getPlayerByName("Bob");
                            // The test's Bob has no network listener, so the game never takes him off the list: his connection closing is the kick.
                            return (bob == null || !bob.connection.isAcceptingMessages()) && s.getPlayerList().getPlayerByName(name) != null;
                        }));
                send(context, "maintenance off");
                context.waitTicks(5);

                // 8. World Prune from a player's chat. This test server never finishes unloading chunks (it doesn't, even before
                // any SUC command runs), so confirm and undo are covered by the World Prune self-test on a real server, on every
                // version. Here: the plan from chat, and that confirm leaves chunks alone while the game still has them loaded.
                server.runCommand("forceload add 3200 3200 3247 3247");
                context.waitTicks(60);
                server.runCommand("forceload remove 3200 3200 3247 3247");
                server.runCommand("save-all flush");
                context.waitTicks(40);
                List<String> beforePlan = context.computeOnClient(c -> new ArrayList<>(chatLines(c)));
                send(context, "prune area minecraft:overworld 200 200 202 202 all");
                List<String> planLines = List.of();
                for (int wait = 0; wait < 30; wait++) {
                    context.waitTicks(10);
                    planLines = context.computeOnClient(c -> newLines(c, beforePlan));
                    if (planLines.stream().anyMatch(l -> l.contains("Nothing changes until you confirm") || l.contains("Nothing to prune"))) break;
                }
                check("/prune area from chat plans the far chunks and says they're still loaded: " + planLines,
                        planLines.stream().anyMatch(l -> l.contains("9 of 9 saved chunks can go")) && planLines.stream().anyMatch(l -> l.contains("still loaded")));
                List<String> beforeConfirm = context.computeOnClient(c -> new ArrayList<>(chatLines(c)));
                send(context, "prune confirm");
                context.waitTicks(40);
                List<String> doneLines = context.computeOnClient(c -> newLines(c, beforeConfirm));
                List<String> beforeList = context.computeOnClient(c -> new ArrayList<>(chatLines(c)));
                send(context, "prune backups");
                context.waitTicks(10);
                List<String> listed = context.computeOnClient(c -> newLines(c, beforeList));
                check("/prune confirm leaves loaded chunks alone and offers a way on: " + doneLines + " " + listed,
                        doneLines.stream().anyMatch(l -> l.contains("[Remove the rest]")) && listed.stream().anyMatch(l -> l.contains("No World Prune backups yet")));
                send(context, "prune cancel");
            }
        }
        ServerUtilityCommands.LOG.info(failures.isEmpty() ? "SUC SWEEP PASSED" : "SUC SWEEP FAILED: {}", failures);
        if (!failures.isEmpty()) throw new AssertionError(failures.size() + " sweep checks failed: " + failures);
    }

    private void check(String what, boolean ok) {
        if (!ok) failures.add(what);
        ServerUtilityCommands.LOG.info("SUC SWEEP {} {}", ok ? "ok  " : "FAIL", what);
    }

    private static void send(ClientGameTestContext context, String command) {
        context.runOnClient(client -> client.getConnection().sendCommand(command));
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

    private static List<String> inventory(ServerPlayer player) {
        List<String> out = new ArrayList<>();
        var inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack stack = inv.getItem(i);
            if (!stack.isEmpty()) out.add(i + ":" + stack);
        }
        if (!player.containerMenu.getCarried().isEmpty()) out.add("carried:" + player.containerMenu.getCarried());
        return out;
    }

    private static void click(Minecraft client, int slot, int button, ContainerInput input) {
        AbstractContainerMenu menu = client.player.containerMenu;
        if (menu == client.player.inventoryMenu) return;
        client.gameMode.handleContainerInput(menu.containerId, slot, button, input, client.player);
    }

    /** The open screen's title once it's no longer this one, or what it still is after 10 seconds. */
    private static String titleOnceNot(ClientGameTestContext context, String title) {
        String now = title;
        for (int wait = 0; wait < 100 && java.util.Objects.equals(now, title); wait++) {
            context.waitTicks(2);
            now = context.computeOnClient(SucSweepGameTest::screenTitle);
        }
        return now;
    }

    private static String screenTitle(Minecraft client) {
        var screen = client.gui.screen();
        return screen == null ? null : screen.getTitle().getString();
    }

    private static String hudTitle(Minecraft client) {
        try {
            Field title = net.minecraft.client.gui.Hud.class.getDeclaredField("title");
            Field sub = net.minecraft.client.gui.Hud.class.getDeclaredField("subtitle");
            Field overlay = net.minecraft.client.gui.Hud.class.getDeclaredField("overlayMessageString");
            title.setAccessible(true);
            sub.setAccessible(true);
            overlay.setAccessible(true);
            StringBuilder out = new StringBuilder();
            for (Field f : List.of(title, sub, overlay)) {
                Component c = (Component) f.get(client.gui.hud);
                if (c != null) out.append(c.getString()).append(" | ");
            }
            return out.toString();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Each run_command button in the chat, and what the game says about running it from a click. */
    private static Map<String, String> checkButtons(Minecraft client) {
        Set<String> commands = new LinkedHashSet<>();
        for (GuiMessage m : messages(client)) collect(m.content(), commands);
        Map<String, String> out = new LinkedHashMap<>();
        try {
            ClientPacketListener connection = client.getConnection();
            Field restricted = ClientPacketListener.class.getDeclaredField("restrictedSuggestionsProvider");
            restricted.setAccessible(true);
            for (String command : commands) {
                String bare = command.startsWith("/") ? command.substring(1) : command;
                SuggestionBox.CommandCheckResult result = connection.commandSuggestions().verifyCommand(bare,
                        connection.getSuggestionsProvider(), (SuggestionContext) restricted.get(connection));
                out.put(bare, result.name());
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        return out;
    }

    private static void collect(Component component, Set<String> commands) {
        ClickEvent click = component.getStyle().getClickEvent();
        if (click instanceof ClickEvent.RunCommand(String command)) commands.add(command);
        for (Component sibling : component.getSiblings()) collect(sibling, commands);
        if (component.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents translatable) {
            for (Object arg : translatable.getArgs()) if (arg instanceof Component c) collect(c, commands);
        }
    }

    /** What the chat screen's own suggestion box offers after typing this text. */
    private static List<String> chatScreenSuggestions(ClientGameTestContext context, String text) {
        context.runOnClient(client -> client.setScreenAndShow(new net.minecraft.client.gui.screens.ChatScreen(text, false)));
        context.waitTicks(40);
        List<String> out = context.computeOnClient(client -> {
            try {
                Field box = net.minecraft.client.gui.screens.ChatScreen.class.getDeclaredField("commandSuggestions");
                box.setAccessible(true);
                Object suggestions = box.get(client.gui.screen());
                Field pending = net.minecraft.client.gui.components.CommandSuggestions.class.getDeclaredField("pendingSuggestions");
                pending.setAccessible(true);
                @SuppressWarnings("unchecked")
                CompletableFuture<Suggestions> future = (CompletableFuture<Suggestions>) pending.get(suggestions);
                List<String> got = new ArrayList<>();
                if (future != null && future.isDone() && !future.isCompletedExceptionally()) for (Suggestion s : future.join().getList()) got.add(s.getText());
                else got.add(future == null ? "(no request)" : future.isCancelled() ? "(cancelled)" : "(still waiting)");
                return got;
            } catch (ReflectiveOperationException e) {
                return List.of("(" + e + ")");
            }
        });
        context.runOnClient(client -> client.setScreenAndShow(null));
        context.waitTicks(2);
        return out;
    }

    private static List<String> complete(ClientGameTestContext context, String input) {
        CompletableFuture<Suggestions> future = context.computeOnClient(client ->
                client.getConnection().commandSuggestions().parse(input, client.getConnection().getSuggestionsProvider()).computeSuggestions());
        for (int i = 0; i < 60 && !future.isDone(); i++) context.waitTick();
        List<String> out = new ArrayList<>();
        if (future.isDone() && !future.isCompletedExceptionally()) for (Suggestion s : future.join().getList()) out.add(s.getText());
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

    /** Chat lines added since this snapshot of the chat was taken, oldest first. The chat keeps only its newest lines, so counting doesn't work. */
    private static List<String> newLines(Minecraft client, List<String> before) {
        List<String> lines = chatLines(client);
        int run = Math.min(5, before.size());
        int k = 0;
        while (k <= lines.size() - run && !(run == 0 || lines.subList(k, k + run).equals(before.subList(0, run)))) k++;
        List<String> added = new ArrayList<>(lines.subList(0, Math.min(k, lines.size())));
        java.util.Collections.reverse(added);
        return added;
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
