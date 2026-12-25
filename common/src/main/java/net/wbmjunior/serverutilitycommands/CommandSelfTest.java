package net.wbmjunior.serverutilitycommands;

import net.minecraft.core.BlockPos;
import net.minecraft.util.TimeSource;
import net.minecraft.util.Util;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.chat.ChatType;
import net.wbmjunior.serverutilitycommands.chatmenu.ChatMenu;
import net.wbmjunior.serverutilitycommands.chatmenu.ChatMenuPayload;
import net.minecraft.network.chat.FilterMask;
import net.minecraft.network.chat.LastSeenMessages;
import net.minecraft.network.chat.MessageSignature;
import net.minecraft.network.chat.PlayerChatMessage;
import net.minecraft.network.chat.SignedMessageBody;
import net.minecraft.network.chat.SignedMessageLink;
import net.minecraft.network.protocol.game.ClientboundDeleteChatPacket;
import net.minecraft.network.protocol.game.ClientboundDisguisedChatPacket;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerChatPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.players.NameAndId;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestion;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.common.ClientboundDisconnectPacket;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.GameType;
import net.wbmjunior.serverutilitycommands.command.SpawnCommands;
import net.wbmjunior.serverutilitycommands.compat.Suggestions;
import net.wbmjunior.serverutilitycommands.config.Config;
import net.wbmjunior.serverutilitycommands.data.Group;
import net.wbmjunior.serverutilitycommands.group.Groups;
import net.wbmjunior.serverutilitycommands.group.Targets;
import net.wbmjunior.serverutilitycommands.moderation.Announcements;
import net.wbmjunior.serverutilitycommands.moderation.Pvp;
import net.wbmjunior.serverutilitycommands.data.Mute;
import net.wbmjunior.serverutilitycommands.data.PlayerDataStore;
import net.wbmjunior.serverutilitycommands.data.ServerDataStore;
import net.wbmjunior.serverutilitycommands.data.StoredLocation;
import net.wbmjunior.serverutilitycommands.group.PlayerListSuggestions;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.scores.ScoreHolder;
import net.wbmjunior.serverutilitycommands.gui.Gui;
import net.wbmjunior.serverutilitycommands.gui.GuiMenu;
import net.wbmjunior.serverutilitycommands.gui.screen.AdminHome;
import net.wbmjunior.serverutilitycommands.gui.screen.ServerControlGui;
import net.wbmjunior.serverutilitycommands.gui.screen.WorldPruneGui;
import net.wbmjunior.serverutilitycommands.server.Maintenance;
import net.wbmjunior.serverutilitycommands.server.Restarts;
import net.wbmjunior.serverutilitycommands.prune.WorldPrune;
import net.wbmjunior.serverutilitycommands.gui.screen.GroupListGui;
import net.wbmjunior.serverutilitycommands.gui.screen.GroupPanel;
import net.wbmjunior.serverutilitycommands.gui.screen.MuteListGui;
import net.wbmjunior.serverutilitycommands.gui.screen.PlayerListGui;
import net.wbmjunior.serverutilitycommands.gui.screen.PlayerPanel;
import net.wbmjunior.serverutilitycommands.inventory.CuriosAccess;
import net.wbmjunior.serverutilitycommands.moderation.ChatLog;
import net.wbmjunior.serverutilitycommands.gui.screen.RecentChatGui;
import net.wbmjunior.serverutilitycommands.moderation.Freeze;
import net.wbmjunior.serverutilitycommands.moderation.Mutes;
import net.wbmjunior.serverutilitycommands.moderation.Vanish;
import net.wbmjunior.serverutilitycommands.player.Afk;
import net.wbmjunior.serverutilitycommands.player.DisplayNames;
import net.wbmjunior.serverutilitycommands.util.Durations;
import net.wbmjunior.serverutilitycommands.util.JsonFiles;
import net.wbmjunior.serverutilitycommands.util.Perms;
import net.wbmjunior.serverutilitycommands.teleport.RandomTeleports;
import net.wbmjunior.serverutilitycommands.teleport.Teleports;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Instant;
import java.util.Arrays;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Build-server only (see {@link SelfTest}): logs in three offline dummy players, runs the mod's
 * commands as them and checks what happened. Alice is an operator, Bob and Carol are not.
 */
final class CommandSelfTest {
    private final MinecraftServer server;
    private final List<String> failures;
    private final ServerLevel level;
    private EmbeddedChannel aliceChannel;
    /** What {@link #join} loads into the player, for one who comes back. */
    private net.minecraft.nbt.CompoundTag saved;
    private final Map<String, EmbeddedChannel> channels = new HashMap<>();

    CommandSelfTest(MinecraftServer server, List<String> failures) {
        this.server = server;
        this.failures = failures;
        this.level = server.overworld();
    }

    void run() {
        ServerPlayer alice = join("Alice", true);
        ServerPlayer bob = join("Bob", false);
        ServerPlayer carol = join("Carol", false);

        // Homes and /back
        command(alice, "sethome base");
        check("sethome saves the home", PlayerDataStore.get(alice.getUUID()).homes().containsKey("base"));
        check("an operator is offered home names: " + completions(alice, "home "), completions(alice, "home ").contains("base"));
        StoredLocation base = PlayerDataStore.get(alice.getUUID()).homes().get("base");
        moveBy(alice, 120, 0);
        StoredLocation away = StoredLocation.of(alice);
        command(alice, "home base");
        check("home teleports to the home", near(alice, base));
        command(alice, "back");
        check("back returns to where you were", near(alice, away));
        command(alice, "delhome base");
        check("delhome removes the home", !PlayerDataStore.get(alice.getUUID()).homes().containsKey("base"));

        // Warps and permissions
        command(bob, "setwarp bobwarp");
        check("a non-operator can't set warps", !ServerDataStore.get().warps().containsKey("bobwarp"));
        command(alice, "setwarp shop");
        check("setwarp saves the warp", ServerDataStore.get().warps().containsKey("shop"));
        // Some clients keep one node per look in the command list, so a completing argument must not look like one that doesn't.
        List<String> lookAlikes = net.wbmjunior.serverutilitycommands.compat.Suggestions.lookAlikeArguments(alice);
        java.util.Set<String> ours = java.util.Set.of("home", "sethome", "delhome", "warp", "setwarp", "delwarp", "prune", "each", "group", "mute", "unmute", "warn",
                "warnings", "delwarn", "send", "bring", "tpa", "tpahere", "tpaccept", "tpdeny", "nick", "setnick", "whois", "seen", "restart",
                "maintenance", "chatlog", "delchat", "admin", "gm", "pvp", "notify", "announce", "countdown", "suc", "heal", "feed", "fly", "god",
                "freeze", "unfreeze", "invsee", "endersee", "rtp", "wild", "spawn", "setspawn", "back", "afk", "vanish", "socialspy", "broadcast");
        List<String> oursAlike = lookAlikes.stream().filter(group -> java.util.Arrays.stream(group.split(", ")).anyMatch(p -> ours.contains(p.split(" ")[0]))).toList();
        check("no completing argument of this mod looks like one that doesn't, for an operator's client" + (oursAlike.isEmpty() ? "" : ": " + oursAlike),
                oursAlike.isEmpty());
        check("an operator and a player are both offered warp names: " + completions(alice, "warp ") + " " + completions(bob, "warp "),
                completions(alice, "warp ").contains("shop") && completions(alice, "delwarp ").contains("shop") && completions(bob, "warp ").contains("shop"));
        moveBy(bob, -90, 40);
        command(bob, "warp shop");
        check("warp teleports to the warp", near(bob, ServerDataStore.get().warps().get("shop")));
        command(alice, "delwarp shop");
        check("delwarp removes the warp", !ServerDataStore.get().warps().containsKey("shop"));

        // Spawn
        moveBy(alice, 0, 70);
        command(alice, "setspawn");
        StoredLocation spawn = ServerDataStore.get().spawn();
        check("setspawn saves the spawn", spawn != null);
        moveBy(bob, 55, -55);
        command(bob, "spawn");
        check("spawn teleports to the set spawn", spawn != null && near(bob, spawn));

        // Teleport requests
        moveBy(bob, 200, 0);
        command(bob, "tpa Alice");
        command(alice, "tpaccept");
        check("tpa then tpaccept brings Bob to Alice", near(bob, StoredLocation.of(alice)));
        moveBy(carol, -150, 0);
        command(alice, "tpahere Carol");
        command(carol, "tpaccept");
        check("tpahere then tpaccept brings Carol to Alice", near(carol, StoredLocation.of(alice)));

        // Vanish
        command(bob, "vanish");
        check("a non-operator can't vanish", !Vanish.isVanished(bob));
        command(alice, "vanish");
        check("vanish hides Alice", Vanish.isVanished(alice));
        check("Bob can't see vanished Alice", !alice.broadcastToPlayer(bob));
        check("Bob isn't offered vanished Alice's name: " + completions(bob, "tpa "), !completions(bob, "tpa ").contains("Alice")
                && !completions(bob, "msg A").contains("Alice") && completions(bob, "tpa ").contains("Carol"));
        clearSeen();
        command(bob, "tpa Alice");
        command(bob, "msg Alice found you while vanished");
        check("Bob can't send vanished Alice a teleport request or a message", !saw("Alice", "Bob") && !saw("Alice", "found you while vanished"));
        check("Bob is told no such player is online", saw("Bob", "No player was found"));
        clearSeen();
        command(bob, "list");
        command(carol, "list");
        check("/list doesn't show vanished Alice to Bob", saw("Bob", "Bob") && !saw("Bob", "Alice"));
        var status = ((net.wbmjunior.serverutilitycommands.mixin.MinecraftServerAccessor) server).serverutilitycommands$buildServerStatus();
        int online = server.getPlayerList().getPlayers().size();
        check("the server list doesn't count or name vanished Alice", status.players().isPresent()
                && status.players().get().online() == online - 1
                && status.players().get().sample().stream().noneMatch(p -> p.name().equals("Alice")));
        command(alice, "vanish");
        check("vanish again shows Alice", !Vanish.isVanished(alice));
        check("Bob sees Alice again", alice.broadcastToPlayer(bob));

        // Social spy
        command(alice, "socialspy");
        check("socialspy turns on", PlayerDataStore.get(alice.getUUID()).socialSpy());
        aliceChannel.outboundMessages().clear();
        command(bob, "msg Carol meet at spawn");
        check("Alice's social spy sees Bob's message to Carol", aliceSaw("meet at spawn"));
        command(alice, "socialspy");
        check("socialspy turns off", !PlayerDataStore.get(alice.getUUID()).socialSpy());

        // Inventory viewing
        bob.getInventory().setItem(0, new ItemStack(Items.DIAMOND, 3));
        command(alice, "invsee Bob");
        check("invsee opens a chest view", alice.containerMenu instanceof ChestMenu);
        check("invsee shows Bob's hotbar in the bottom row",
                alice.containerMenu.slots.get(27).getItem().is(Items.DIAMOND));
        alice.closeContainer();
        command(alice, "endersee Bob");
        check("endersee opens a chest view", alice.containerMenu instanceof ChestMenu);
        alice.closeContainer();
        command(bob, "invsee Alice");
        check("a non-operator can't use invsee", !(bob.containerMenu instanceof ChestMenu));
        curios(alice, bob);

        moderation(alice, bob, carol);
        playerCommands(alice, bob, carol);
        groups(alice, bob, carol);
        selectors(alice, bob, carol);
        bugHunt(alice, bob, carol);
        tabCompletion(alice, bob);
        adminMenus(alice, bob);
        deleteChat(alice, bob, carol);
        chatMenu(alice, bob, carol);
        restarts(alice, bob);
        maintenance(alice, bob, carol);
        configAndPermissions(alice, bob, carol);
        lastingVanish(bob);
        lastingToggles(alice);
        fittedTitles(alice);
        joiningWithPermissionsMod(alice);
        falling(alice, bob);
        quietWhileVanished(alice, bob);
        operatorsChangeDuringVanish(alice, bob);
        checksOtherModsCallByName(alice, bob);
        menuLeavesNoGhosts(alice);

        // The test players leave before the server ticks again. NeoForge expects every player it ticks
        // to have joined through a real connection.
        for (ServerPlayer player : List.of(alice, bob, carol)) server.getPlayerList().remove(player);
    }

    private void configAndPermissions(ServerPlayer alice, ServerPlayer bob, ServerPlayer carol) {
        check("the config file is written with every setting", Config.file() != null && Files.exists(Config.file())
                && readConfigFile().contains("permissionLevels") && readConfigFile().contains("\"warp.manage\""));

        Config original = Config.get();
        Config changed = copy(original);
        changed.permissionLevels.put("fly", 0);
        changed.disabledCommands.add("spawn");
        changed.homes.max = 1;
        changed.messages.broadcastPrefix = "[News] ";
        Config.setForTest(changed);

        command(bob, "fly");
        check("a node set to level 0 lets everyone use it", bob.getAbilities().mayfly);
        command(bob, "fly");
        StoredLocation before = StoredLocation.of(alice);
        ServerDataStore.get().setSpawn(StoredLocation.of(carol));
        moveBy(alice, 33, 33);
        StoredLocation moved = StoredLocation.of(alice);
        command(alice, "spawn");
        check("a switched-off command does nothing, even for operators", near(alice, moved));
        Teleports.teleport(alice, level, before.x(), before.y(), before.z(), 0, 0);
        command(bob, "sethome one");
        command(bob, "sethome two");
        check("the home limit comes from the config", PlayerDataStore.get(bob.getUUID()).homes().size() == 1);
        command(bob, "delhome one");
        clearSeen();
        command(alice, "broadcast Maintenance soon");
        check("the broadcast prefix comes from the config", saw("Carol", "[News] Maintenance soon"));

        Config.setForTest(original);
        Perms.Bridge real = Perms.bridge();
        Perms.setBridge((player, node, fallback) -> {
            if (player == bob && node == Perms.HEAL) return true;
            if (player == alice && node == Perms.VANISH) return false;
            return fallback;
        });
        try {
            bob.setHealth(3f);
            command(bob, "heal");
            check("a permissions mod can let a non-operator use a node", bob.getHealth() == bob.getMaxHealth());
            command(alice, "vanish");
            check("a permissions mod can take a node from an operator", !Vanish.isVanished(alice));
            check("other nodes still follow op levels", Perms.has(alice, Perms.FLY) && !Perms.has(bob, Perms.FLY));
        } finally {
            Perms.setBridge(real);
        }

        clearSeen();
        command(bob, "suc reload");
        check("a non-operator can't reload the config", !saw("Bob", "Reloaded"));
        command(alice, "suc reload");
        check("suc reload rereads the config", saw("Alice", "Reloaded"));
    }

    private void lastingVanish(ServerPlayer bob) {
        ServerPlayer dave = join("Dave", true);
        command(dave, "vanish");
        check("vanish is remembered for the next log in", PlayerDataStore.get(dave.getUUID()).vanished());
        server.getPlayerList().remove(dave);
        Vanish.forget(dave);
        clearSeen();
        ServerPlayer back = join("Dave", true);
        check("someone who left vanished comes back vanished", Vanish.isVanished(back));
        check("nobody who can't see vanished players gets a join message", !saw("Bob", "Dave joined"));
        check("operators are told who joined vanished", saw("Alice", "Dave joined vanished"));
        check("Bob gets no tab list entry for Dave", !sentTabEntry("Bob", back.getUUID()));
        check("Bob can't see Dave come back", !back.broadcastToPlayer(bob));
        command(back, "vanish");
        check("showing again is remembered too", !PlayerDataStore.get(back.getUUID()).vanished());
        check("Bob sees Dave after he appears", back.broadcastToPlayer(bob));
        server.getPlayerList().remove(back);
    }

    /** /fly and /god stay on through respawning, game mode changes and logging back in, until turned off. */
    private void lastingToggles(ServerPlayer alice) {
        ServerPlayer frank = join("Frank", false);
        command(alice, "fly Frank on");
        command(alice, "god Frank on");
        check("fly and god are remembered", PlayerDataStore.get(frank.getUUID()).flight() && PlayerDataStore.get(frank.getUUID()).god());

        clearSeen();
        ServerPlayer respawned = server.getPlayerList().respawn(frank, false, net.minecraft.world.entity.Entity.RemovalReason.KILLED);
        check("flight lasts through death", respawned.getAbilities().mayfly);
        check("the client is told it can fly after the respawn, not before", flightSentAfterRespawn("Frank"));
        check("god mode lasts through death", respawned.getAbilities().invulnerable);

        respawned.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
        respawned.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        check("flight lasts through game mode changes", respawned.getAbilities().mayfly);
        check("god mode lasts through game mode changes", respawned.getAbilities().invulnerable);

        server.getPlayerList().remove(respawned);
        ServerPlayer back = join("Frank", false);
        check("flight lasts through logging out and back in", back.getAbilities().mayfly);
        check("god mode lasts through logging out and back in", back.getAbilities().invulnerable);

        command(alice, "fly Frank off");
        command(alice, "god Frank off");
        ServerPlayer again = server.getPlayerList().respawn(back, false, net.minecraft.world.entity.Entity.RemovalReason.KILLED);
        check("turning flight off is remembered too", !again.getAbilities().mayfly && !PlayerDataStore.get(again.getUUID()).flight());
        check("turning god mode off is remembered too", !again.getAbilities().invulnerable && !PlayerDataStore.get(again.getUUID()).god());

        again.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
        command(alice, "fly Frank off");
        check("fly off leaves the flight creative mode gives", again.getAbilities().mayfly);
        again.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        check("back in survival, Frank can't fly", !again.getAbilities().mayfly);
        server.getPlayerList().remove(again);
    }

    /**
     * A permissions mod loads a player's settings partway through joining, as LuckPerms does. Staff it lets in must
     * get in during maintenance, and staff who left vanished must come back vanished, though they aren't operators.
     */
    private void joiningWithPermissionsMod(ServerPlayer alice) {
        Perms.Bridge real = Perms.bridge();
        Perms.setBridge(new Perms.Bridge() {
            private boolean staff(ServerPlayer player, Perms.Node node, boolean fallback) {
                return fallback || player.getName().getString().equals("Grace") && (node == Perms.MAINTENANCE_JOIN || node == Perms.VANISH);
            }

            @Override
            public boolean check(ServerPlayer player, Perms.Node node, boolean fallback) {
                boolean loaded = server.getPlayerList().getPlayer(player.getUUID()) == player;
                return loaded ? staff(player, node, fallback) : fallback;
            }

            @Override
            public boolean checkJoining(ServerPlayer player, Perms.Node node, boolean fallback) {
                return staff(player, node, fallback);
            }
        });
        try {
            ServerPlayer grace = join("Grace", false);
            // A world an earlier test run used may still have her vanished.
            if (!Vanish.isVanished(grace)) command(grace, "vanish");
            check("a permissions mod lets Grace vanish", Vanish.isVanished(grace));
            server.getPlayerList().remove(grace);
            Vanish.forget(grace);
            for (String name : List.of("Bob", "Carol")) command(alice, "maintenance allow " + name);
            command(alice, "maintenance on");
            clearSeen();
            grace = join("Grace", false);
            check("staff from a permissions mod can join during maintenance", !sent("Grace", ClientboundDisconnectPacket.class));
            check("staff from a permissions mod who left vanished come back vanished", Vanish.isVanished(grace) && !saw("Bob", "Grace joined"));
            server.getPlayerList().remove(grace);
            Vanish.forget(grace);
            ServerPlayer heidi = join("Heidi", false);
            check("others are still sent home during maintenance", sent("Heidi", ClientboundDisconnectPacket.class));
            if (server.getPlayerList().getPlayer(heidi.getUUID()) != null) {
                heidi.connection.onDisconnect(new net.minecraft.network.DisconnectionDetails(Maintenance.kickMessage()));
            }
            command(alice, "maintenance off");
            for (String name : List.of("Bob", "Carol")) command(alice, "maintenance disallow " + name);
        } finally {
            Perms.setBridge(real);
        }
    }

    /** A teleport or a freeze ends a fall, and someone flying with /fly doesn't drop when they come back. */
    private void falling(ServerPlayer alice, ServerPlayer bob) {
        command(bob, "sethome landing");
        bob.fallDistance = 60;
        command(bob, "home landing");
        check("teleporting ends a fall", bob.fallDistance == 0);
        command(bob, "delhome landing");

        command(alice, "freeze Bob");
        StoredLocation held = PlayerDataStore.get(bob.getUUID()).frozenAt();
        bob.fallDistance = 60;
        bob.setPos(held.x(), held.y() - 2, held.z());
        Freeze.tick(server);
        check("holding a frozen player in the air ends their fall", near(bob, held) && bob.fallDistance == 0);
        command(alice, "unfreeze Bob");

        ServerPlayer ivan = join("Ivan", false);
        command(alice, "fly Ivan on");
        ivan.setPos(ivan.getX(), 300, ivan.getZ());
        ivan.setOnGround(false);
        ivan.getAbilities().flying = true;
        command(alice, "freeze Ivan");
        command(alice, "unfreeze Ivan");
        check("unfreezing someone who flew in the air lets them fly on", ivan.getAbilities().flying);
        ivan.getAbilities().flying = true;
        ivan.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
        ivan.getAbilities().flying = true;
        ivan.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        check("someone flying with /fly keeps flying when their game mode changes", ivan.getAbilities().flying);
        server.getPlayerList().remove(ivan);
        ServerPlayer back = joinSaved("Ivan");
        check("someone who logged out flying with /fly comes back flying", back.getAbilities().mayfly && back.getAbilities().flying);
        BlockPos ground = level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, back.blockPosition());
        back.setPos(back.getX(), ground.getY(), back.getZ());
        back.setOnGround(true);
        back.getAbilities().flying = false;
        server.getPlayerList().remove(back);
        back = joinSaved("Ivan");
        check("someone who logged out standing doesn't come back flying", back.getAbilities().mayfly && !back.getAbilities().flying);
        command(alice, "fly Ivan off");
        server.getPlayerList().remove(back);

        // A teleport the game or another mod refuses must not be reported as done.
        ServerPlayer judy = join("Judy", false);
        PlayerDataStore.get(judy.getUUID()).homes().put("far", new StoredLocation("minecraft:the_nether", 0, 100, 0, 0, 0));
        server.getPlayerList().remove(judy);
        clearSeen();
        command(judy, "home far");
        check("/home doesn't say welcome when the teleport didn't happen", !saw("Judy", "Welcome"));
    }

    /** Logs a player in the way the game does for one who has played before, with what was saved of them. */
    private ServerPlayer joinSaved(String name) {
        saved = server.getPlayerList().loadPlayerData(new NameAndId(
                UUID.nameUUIDFromBytes(("OfflinePlayer:" + name).getBytes(StandardCharsets.UTF_8)), name)).orElseThrow();
        try {
            return join(name, false);
        } finally {
            saved = null;
        }
    }

    /** While someone is vanished, nobody who can't see them reads about their deaths and advancements. */
    private void quietWhileVanished(ServerPlayer alice, ServerPlayer bob) {
        clearSeen();
        command(alice, "vanish");
        check("vanish says whether it lasts through logging out", !saw("Alice", "ends when you log out"));
        clearSeen();
        var holder = server.getAdvancements().get(net.minecraft.resources.Identifier.withDefaultNamespace("story/mine_stone"));
        for (String criterion : holder.value().criteria().keySet()) alice.getAdvancements().revoke(holder, criterion);
        for (String criterion : holder.value().criteria().keySet()) alice.getAdvancements().award(holder, criterion);
        check("a vanished player's advancement isn't announced to those who can't see them",
                sawAbout("Alice", "chat.type.advancement") && !sawAbout("Bob", "chat.type.advancement"));
        clearSeen();
        alice.die(alice.damageSources().genericKill());
        check("a vanished player's death isn't announced to those who can't see them",
                sawAbout("Alice", "death.") && !sawAbout("Bob", "death."));
        command(alice, "vanish");
        clearSeen();
        alice.die(alice.damageSources().genericKill());
        check("a visible player's death is announced", sawAbout("Bob", "death."));
        alice.setHealth(alice.getMaxHealth());
    }

    /** Someone who becomes or stops being an operator while a player is vanished sees or loses that player properly. */
    /**
     * Speak Easy looks these three up by name, and does without them when it can't find them. So a changed name or
     * parameter would quietly let muted players talk in its channels and show vanished ones in its lists.
     */
    private void checksOtherModsCallByName(ServerPlayer alice, ServerPlayer bob) {
        check("Speak Easy hears that nobody is muted or vanished",
                !askByName("Mutes", "isMuted", new Class<?>[] {UUID.class}, bob.getUUID())
                        && !askByName("Mutes", "blockIfMuted", new Class<?>[] {ServerPlayer.class}, bob)
                        && !askByName("Vanish", "isHiddenFrom", new Class<?>[] {ServerPlayer.class, ServerPlayer.class}, alice, bob));
        command(alice, "mute Bob");
        command(alice, "vanish");
        check("Speak Easy can ask Mutes.isMuted(UUID)", askByName("Mutes", "isMuted", new Class<?>[] {UUID.class}, bob.getUUID()));
        check("Speak Easy can ask Mutes.blockIfMuted(ServerPlayer)", askByName("Mutes", "blockIfMuted", new Class<?>[] {ServerPlayer.class}, bob));
        check("Speak Easy can ask Vanish.isHiddenFrom(target, viewer)",
                askByName("Vanish", "isHiddenFrom", new Class<?>[] {ServerPlayer.class, ServerPlayer.class}, alice, bob)
                        && !askByName("Vanish", "isHiddenFrom", new Class<?>[] {ServerPlayer.class, ServerPlayer.class}, bob, alice));
        command(alice, "vanish");
        command(alice, "unmute Bob");
    }

    /** Asks the way Speak Easy does. The names are text on purpose, so that a rename doesn't change them here too. */
    private boolean askByName(String type, String name, Class<?>[] parameters, Object... arguments) {
        try {
            return (boolean) Class.forName("net.wbmjunior.serverutilitycommands.moderation." + type).getMethod(name, parameters).invoke(null, arguments);
        } catch (ReflectiveOperationException | RuntimeException e) {
            check("other mods can still call " + type + "." + name + ": " + e, false);
            return false;
        }
    }

    private void operatorsChangeDuringVanish(ServerPlayer alice, ServerPlayer bob) {
        command(alice, "vanish");
        clearSeen();
        command(alice, "op Bob");
        command(alice, "vanish");
        check("someone made an operator during a vanish gets the player back in their tab list", sentTabEntry("Bob", alice.getUUID()));
        command(alice, "deop Bob");
        Vanish.tick(server);

        command(alice, "vanish");
        clearSeen();
        command(alice, "op Bob");
        check("a new operator isn't sent a vanished player's body before their tab list entry", Vanish.isHiddenFrom(alice, bob));
        Vanish.tick(server);
        check("a new operator sees a vanished player within a second",
                sentTabEntry("Bob", alice.getUUID()) && !Vanish.isHiddenFrom(alice, bob));
        clearSeen();
        command(alice, "deop Bob");
        Vanish.tick(server);
        check("someone who's no longer an operator stops seeing a vanished player within a second",
                sentTabRemoval("Bob", alice.getUUID()) && Vanish.isHiddenFrom(alice, bob));
        command(alice, "vanish");
        check("and gets them back when they appear", sentTabEntry("Bob", alice.getUUID()) && !Vanish.isHiddenFrom(alice, bob));
    }

    /** Whether the player was sent a system message made from a translation that starts with the key. */
    private boolean sawAbout(String player, String key) {
        for (Object message : channels.get(player).outboundMessages()) {
            if (message instanceof ClientboundSystemChatPacket chat
                    && chat.content().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents text
                    && text.getKey().startsWith(key)) return true;
        }
        return false;
    }

    /**
     * Pressing F over a menu icon makes the player's game move it to the other hand, a slot the menu doesn't have.
     * So the server has to send the player's own inventory again too, or the icon stays in their hand on their screen.
     */
    private void menuLeavesNoGhosts(ServerPlayer alice) {
        command(alice, "admin");
        clearSeen();
        alice.containerMenu.clicked(AdminHome.STATUS, 40, net.minecraft.world.inventory.ContainerInput.SWAP, alice);
        boolean resent = false;
        for (Object message : channels.get("Alice").outboundMessages()) {
            if (message instanceof net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket content
                    && content.containerId() == alice.inventoryMenu.containerId) resent = true;
        }
        check("a click with F in a menu leaves no icon in the player's hand", resent);
        alice.closeContainer();
    }

    /** Whether the last abilities packet came after the respawn packet and lets the player fly. */
    private boolean flightSentAfterRespawn(String player) {
        boolean respawnSeen = false;
        Boolean canFlyAfter = null;
        for (Object message : channels.get(player).outboundMessages()) {
            if (message instanceof net.minecraft.network.protocol.game.ClientboundRespawnPacket) {
                respawnSeen = true;
                canFlyAfter = null;
            }
            if (respawnSeen && message instanceof net.minecraft.network.protocol.game.ClientboundPlayerAbilitiesPacket abilities) {
                canFlyAfter = abilities.canFly();
            }
        }
        return respawnSeen && Boolean.TRUE.equals(canFlyAfter);
    }

    /** Long /announce text wraps onto the subtitle and action bar instead of running off the screen. */
    private void fittedTitles(ServerPlayer alice) {
        int titleRoom = (Config.get().messages.titleScreenWidth - 8) / 4;
        int subtitleRoom = (Config.get().messages.titleScreenWidth - 8) / 2;

        net.wbmjunior.serverutilitycommands.util.TitleFit.Lines shortOne =
                net.wbmjunior.serverutilitycommands.util.TitleFit.fit("Round 2", "Get ready", false, 426);
        check("a short title is left alone", shortOne.title().equals("Round 2") && shortOne.subtitle().equals("Get ready")
                && shortOne.actionBar().isEmpty());

        net.wbmjunior.serverutilitycommands.util.TitleFit.Lines longOne =
                net.wbmjunior.serverutilitycommands.util.TitleFit.fit("The build contest starts at spawn in five minutes", "", false, 426);
        check("a long title wraps by whole words", "The build contest starts at spawn in five minutes"
                .equals((longOne.title() + " " + longOne.subtitle() + " " + longOne.actionBar()).trim().replaceAll("\\s+", " ")));
        check("the wrapped title fits a narrow screen",
                net.wbmjunior.serverutilitycommands.util.TitleFit.width(longOne.title(), false) <= titleRoom
                        && net.wbmjunior.serverutilitycommands.util.TitleFit.width(longOne.subtitle(), false) <= subtitleRoom);

        net.wbmjunior.serverutilitycommands.util.TitleFit.Lines withSub =
                net.wbmjunior.serverutilitycommands.util.TitleFit.fit("Build contest starting now", "Head to spawn and grab a plot", false, 426);
        check("a subtitle someone wrote starts on its own line", withSub.subtitle().startsWith("Head to spawn")
                || withSub.actionBar().startsWith("Head to spawn"));

        String huge = "word ".repeat(80).trim();
        net.wbmjunior.serverutilitycommands.util.TitleFit.Lines tooMuch =
                net.wbmjunior.serverutilitycommands.util.TitleFit.fit(huge, "", false, 426);
        check("text that can't fit ends in ...", tooMuch.actionBar().endsWith("..."));

        net.wbmjunior.serverutilitycommands.util.TitleFit.Lines oneWord =
                net.wbmjunior.serverutilitycommands.util.TitleFit.fit("Supercalifragilisticexpialidocious!", "", false, 426);
        check("a single word too wide for the title is split", !oneWord.title().isEmpty()
                && net.wbmjunior.serverutilitycommands.util.TitleFit.width(oneWord.title(), false) <= titleRoom
                && (oneWord.title() + oneWord.subtitle()).equals("Supercalifragilisticexpialidocious!"));

        clearSeen();
        command(alice, "announce Alice The build contest starts at spawn in five minutes");
        boolean fits = true;
        boolean sawSubtitle = false;
        for (Object message : channels.get("Alice").outboundMessages()) {
            if (message instanceof ClientboundSetTitleTextPacket title
                    && net.wbmjunior.serverutilitycommands.util.TitleFit.width(title.text().getString(), false) > titleRoom) fits = false;
            if (message instanceof net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket subtitle
                    && subtitle.text().getString().contains("five")) sawSubtitle = true;
        }
        check("a long /announce title fits on screen", fits && sawTitle("Alice", "The build"));
        check("the rest of a long /announce goes on the subtitle", sawSubtitle);
        check("the whole message is still in chat", saw("Alice", "The build contest starts at spawn in five minutes"));
    }

    private static Config copy(Config config) {
        return JsonFiles.GSON.fromJson(JsonFiles.GSON.toJson(config), Config.class);
    }

    private static String readConfigFile() {
        try {
            return Files.readString(Config.file());
        } catch (java.io.IOException e) {
            return "";
        }
    }

    private boolean sentTabRemoval(String player, UUID id) {
        for (Object message : channels.get(player).outboundMessages()) {
            if (message instanceof net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket remove
                    && remove.profileIds().contains(id)) return true;
        }
        return false;
    }

    private boolean sentTabEntry(String player, UUID id) {
        for (Object message : channels.get(player).outboundMessages()) {
            if (message instanceof ClientboundPlayerInfoUpdatePacket update
                    && update.entries().stream().anyMatch(entry -> id.equals(entry.profileId()))) {
                return true;
            }
        }
        return false;
    }

    private void moderation(ServerPlayer alice, ServerPlayer bob, ServerPlayer carol) {
        check("durations read 1h30m", Durations.parseMillis("1h30m").orElse(-1) == 5_400_000L);
        check("durations refuse nonsense", Durations.parseMillis("soon").isEmpty());

        command(bob, "mute Carol 1h");
        check("a non-operator can't mute", !Mutes.isMuted(carol.getUUID()));
        long before = System.currentTimeMillis();
        command(alice, "mute Bob 10m spamming the chat");
        Mute mute = Mutes.get(bob.getUUID());
        check("mute with a length and reason mutes Bob", mute != null);
        check("the mute keeps its reason", mute != null && mute.reason().equals("spamming the chat"));
        check("the mute lasts 10 minutes", mute != null && Math.abs(mute.until() - before - 600_000L) < 5_000L);
        clearSeen();
        command(bob, "me waves at everyone");
        check("a muted player's /me doesn't reach others", !saw("Carol", "waves at everyone"));
        check("a muted player is told they're muted", saw("Bob", "You're muted"));
        clearSeen();
        command(bob, "msg Carol secret plans");
        check("a muted player's /msg doesn't arrive", !saw("Carol", "secret plans"));
        command(alice, "unmute Bob");
        check("unmute lets Bob talk again", !Mutes.isMuted(bob.getUUID()));
        clearSeen();
        command(bob, "me says hello");
        check("an unmuted player's /me reaches others", saw("Carol", "says hello"));

        command(alice, "mute Carol");
        Mute open = Mutes.get(carol.getUUID());
        check("mute with no length has no end", open != null && open.permanent());
        clearSeen();
        command(alice, "mutelist");
        check("mutelist lists Carol", aliceSaw("Carol"));
        command(alice, "unmute Carol");
        long now = System.currentTimeMillis();
        Mutes.mute(carol.getUUID(), new Mute("Carol", now - 2_000, now - 1_000, "", "test"));
        check("a mute that ran out ends by itself", !Mutes.isMuted(carol.getUUID()));

        command(alice, "warn Bob building too close to spawn");
        check("warn records a warning", PlayerDataStore.get(bob.getUUID()).warnings().size() == 1);
        clearSeen();
        command(alice, "warnings Bob");
        check("warnings lists the warning", aliceSaw("building too close to spawn"));
        command(alice, "delwarn Bob 1");
        check("delwarn removes the warning", PlayerDataStore.get(bob.getUUID()).warnings().isEmpty());

        command(alice, "freeze Bob");
        check("freeze freezes Bob", Freeze.isFrozen(bob));
        StoredLocation frozenAt = StoredLocation.of(bob);
        moveBy(bob, 15, 15);
        Freeze.tick(server);
        check("a frozen player is put back when they move", near(bob, frozenAt));
        command(alice, "unfreeze Bob");
        check("unfreeze lets Bob move", !Freeze.isFrozen(bob));

        clearSeen();
        command(alice, "whois Bob");
        check("whois shows Bob's details", aliceSaw("Warnings"));
        command(alice, "seen Bob");
        check("seen says Bob is online", aliceSaw("online now"));
    }

    private void playerCommands(ServerPlayer alice, ServerPlayer bob, ServerPlayer carol) {
        bob.setHealth(4f);
        command(alice, "heal Bob");
        check("heal restores health", bob.getHealth() == bob.getMaxHealth());
        bob.getFoodData().setFoodLevel(3);
        command(alice, "feed Bob");
        check("feed fills hunger", bob.getFoodData().getFoodLevel() == 20);
        command(alice, "fly Bob");
        check("fly lets Bob fly", bob.getAbilities().mayfly);
        command(alice, "fly Bob");
        check("fly again takes flight away", !bob.getAbilities().mayfly);
        command(alice, "god Bob");
        check("god makes Bob invulnerable", bob.getAbilities().invulnerable);
        command(alice, "god Bob");
        check("god again ends it", !bob.getAbilities().invulnerable);
        command(bob, "fly");
        check("a non-operator can't use fly", !bob.getAbilities().mayfly);

        command(alice, "setnick Bob &cBobby");
        check("setnick changes Bob's display name", bob.getDisplayName().getString().equals("Bobby"));
        clearSeen();
        command(alice, "whois Bob");
        check("whois shows the nickname with its colors, not the codes", saw("Alice", "Nickname: Bobby") && !saw("Alice", "&cBobby"));
        check("the nickname shows in the tab list", DisplayNames.tabName(bob) != null
                && DisplayNames.tabName(bob).getString().contains("Bobby"));
        command(alice, "setnick Bob off");
        check("setnick off restores Bob's name", bob.getDisplayName().getString().equals("Bob"));

        command(carol, "afk");
        check("afk marks Carol AFK", Afk.isAfk(carol));
        check("AFK shows in the tab list", DisplayNames.tabName(carol) != null
                && DisplayNames.tabName(carol).getString().startsWith("[AFK]"));
        command(carol, "afk");
        check("afk again clears it", !Afk.isAfk(carol));
        idleAfk(carol);

        clearSeen();
        command(alice, "broadcast Restart in 5 minutes");
        check("broadcast reaches everyone", saw("Carol", "[Broadcast] Restart in 5 minutes"));
        clearSeen();
        command(bob, "broadcast hi");
        check("a non-operator can't broadcast", !saw("Carol", "[Broadcast] hi"));

        StoredLocation start = StoredLocation.of(carol);
        command(carol, "rtp");
        check("rtp doesn't hold up the server while a new place is made", near(carol, start));
        finishRtp(carol);
        check("rtp moves Carol", !near(carol, start));
        check("rtp stays inside the world border", level.getWorldBorder().isWithinBounds(carol.blockPosition()));
        StoredLocation landed = StoredLocation.of(carol);
        command(carol, "rtp");
        check("rtp has a cooldown for non-operators", near(carol, landed));
    }

    /** Makes the chunks a random teleport waits for, as the server does between ticks. */
    private void finishRtp(ServerPlayer player) {
        for (int i = 0; i < 20 && RandomTeleports.isLooking(player); i++) {
            var chunk = RandomTeleports.waitingFor(player);
            level.getChunk(chunk.getMiddleBlockPosition(0));
            RandomTeleports.tick(server);
        }
        check("the search for a random spot ends", !RandomTeleports.isLooking(player));
    }

    private int members(String group) {
        Group g = Groups.get(group);
        return g == null ? -1 : g.members().size();
    }

    private boolean inGroup(String group, ServerPlayer player) {
        Group g = Groups.get(group);
        return g != null && g.members().containsKey(player.getUUID().toString());
    }

    private int picked(ServerPlayer source, String text) {
        try {
            return Targets.resolve(source.createCommandSourceStack(), text, false).size();
        } catch (CommandSyntaxException e) {
            return 0;
        }
    }

    private static int bread(ServerPlayer player) {
        int count = 0;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (stack.is(Items.BREAD)) count += stack.getCount();
        }
        return count;
    }

    private boolean sawTitle(String player, String text) {
        for (Object message : channels.get(player).outboundMessages()) {
            if (message instanceof ClientboundSetTitleTextPacket title && title.text().getString().contains(text)) return true;
        }
        return false;
    }

    /** Every command that takes players, read with every kind of selector, and SUC lists in vanilla commands. */
    private void selectors(ServerPlayer alice, ServerPlayer bob, ServerPlayer carol) {
        command(alice, "group create sel Bob,Carol");
        List<String> kinds = List.of("@s", "@p", "@a", "@r", "@n", "@e[type=player]", "@a[name=Bob]", "Bob", "Bob,Carol",
                "#sel", "#all,!Alice", "Bob,@a[name=Carol]");
        List<String> listCommands = List.of("heal {}", "feed {}", "fly {}", "god {}", "mute {}", "mute {} 10m spam", "unmute {}",
                "warn {} spam", "freeze {}", "unfreeze {}", "bring {}", "send {} warp shop", "send {} player Bob",
                "gm creative {}", "pvp on {}", "pvp off {}", "notify {} hi", "announce {} hi", "countdown 5 {}", "each {} say hi",
                "group add sel {}", "group set sel {}", "group remove sel {}", "group split {} 2 squad", "group pick {} 1 it",
                "warnings {}", "delwarn {} 1", "whois {}", "seen {}");
        List<String> refused = new ArrayList<>();
        for (String template : listCommands) {
            for (String kind : kinds) {
                String input = template.replace("{}", kind);
                if (!parses(alice, input)) refused.add(input);
            }
        }
        check("every SUC command that takes players reads every kind of selector"
                + (refused.isEmpty() ? "" : " (refused: " + String.join("; ", refused) + ")"), refused.isEmpty());
        check("@s picks yourself in a player list", picked(alice, "@s") == 1);
        check("@e[type=player] picks only the players", picked(alice, "@e[type=player]") == 3);

        alice.getFoodData().setFoodLevel(4);
        command(alice, "feed @s");
        check("/feed @s feeds yourself", alice.getFoodData().getFoodLevel() == 20);
        bob.getFoodData().setFoodLevel(4);
        command(alice, "feed @e[type=player,name=Bob]");
        check("/feed takes a selector that could pick mobs and feeds the player it finds", bob.getFoodData().getFoodLevel() == 20);
        command(alice, "whois @s");
        check("/whois @s works", !sawFailure("Alice"));

        // SUC lists in vanilla commands
        int bobBread = bread(bob), carolBread = bread(carol), aliceBread = bread(alice);
        command(alice, "give #sel bread 2");
        check("/give takes a # group", bread(bob) == bobBread + 2 && bread(carol) == carolBread + 2 && bread(alice) == aliceBread);
        command(alice, "give Bob,Carol bread 1");
        check("/give takes a comma list", bread(bob) == bobBread + 3 && bread(carol) == carolBread + 3);
        command(alice, "effect give #all,!Alice minecraft:speed 30");
        check("/effect takes a list with someone left out", bob.hasEffect(MobEffects.SPEED) && carol.hasEffect(MobEffects.SPEED)
                && !alice.hasEffect(MobEffects.SPEED));
        command(alice, "effect clear #all");
        moveBy(bob, 7, 0);
        moveBy(carol, -7, 0);
        command(alice, "tp #sel Alice");
        check("/tp takes a # group", near(bob, StoredLocation.of(alice)) && near(carol, StoredLocation.of(alice)));
        check("a group can't go where a command wants one player", !parses(alice, "tp Alice #sel"));
        check("#random works where a command wants one player", parses(alice, "tp Alice #random"));
        command(alice, "msg #sel group hello");
        check("/msg reaches a # group", saw("Bob", "group hello") && saw("Carol", "group hello"));
        command(bob, "msg #all sneaky hello");
        check("a non-operator can't use lists in vanilla commands", !saw("Carol", "sneaky hello"));
        command(alice, "execute as #sel run tag @s add sel_tagged");
        check("/execute as takes a # group", bob.entityTags().contains("sel_tagged") && carol.entityTags().contains("sel_tagged")
                && !alice.entityTags().contains("sel_tagged"));
        command(alice, "tag @a remove sel_tagged");

        // What vanilla already read stays the same.
        serverCommand("scoreboard objectives add suctest dummy");
        serverCommand("scoreboard players set #counter suctest 5");
        var objective = server.getScoreboard().getObjective("suctest");
        check("# scoreboard names in datapacks still work",
                objective != null && server.getScoreboard().getOrCreatePlayerScore(ScoreHolder.forNameOnly("#counter"), objective).get() == 5);
        serverCommand("scoreboard objectives remove suctest");
        check("a selector in /say is still read as before", parses(alice, "say hi @a, welcome"));

        // Tab completion for lists in vanilla commands: the client asks the server for those arguments.
        check("vanilla player arguments ask the server for completion", PlayerListSuggestions.covers("give targets")
                && (PlayerListSuggestions.covers("teleport targets") || PlayerListSuggestions.covers("teleport destination"))
                && PlayerListSuggestions.covers("effect give targets"));
        // A game keeps only the newest answer it asked the server for, so two arguments side by side that
        // both ask, like /tp's destination and targets, left /tp with no completion at all.
        check("no two arguments side by side both ask the server for completion: " + PlayerListSuggestions.crowded(),
                PlayerListSuggestions.crowded().isEmpty());
        check("/give completes groups", offers(alice, "give #s", "#sel"));
        check("/give still completes names and selectors, with the groups", offers(alice, "give ", "Bob", "@a", "#sel", "#all"));
        check("/tp completes the next entry after a comma", offers(alice, "tp Bob,", "Carol", "#sel"));
        check("/effect completes after ! for leaving someone out", offers(alice, "effect give #all,!", "Bob"));
        check("/msg completes groups", offers(alice, "msg #", "#sel"));
        check("a non-operator isn't offered groups in vanilla commands",
                completions(bob, "msg #").stream().noneMatch(c -> c.startsWith("#")) && offers(bob, "msg ", "Alice"));
        command(alice, "group delete sel");
    }

    /** Bugs found in the Dec 22 bug hunt, each reproduced here before it was fixed. */
    private void bugHunt(ServerPlayer alice, ServerPlayer bob, ServerPlayer carol) {
        // The game asks "are you sure?" before a chat button runs a command that a player with no
        // permissions couldn't run. Everyone's commands must pass that check, or every [Accept] on a
        // teleport request and every home in /homes asked first.
        var nobody = server.createCommandSourceStack().withPermission(net.minecraft.server.permissions.PermissionSet.NO_PERMISSIONS);
        List<String> asked = new ArrayList<>();
        for (Perms.Node node : List.of(Perms.HOME, Perms.TPA, Perms.BACK, Perms.SPAWN, Perms.WARP, Perms.AFK, Perms.RTP)) {
            if (!Perms.require(node).test(nobody) || !new Perms.NodeCheck(node).check(net.minecraft.server.permissions.PermissionSet.NO_PERMISSIONS)) {
                asked.add(node.name());
            }
        }
        check("everyone's commands run from a chat button without the game asking first" + (asked.isEmpty() ? "" : ": " + asked), asked.isEmpty());
        check("operator commands still count as needing permission there", !Perms.require(Perms.MUTE).test(nobody));
        check("/mute offers lengths after the player: " + completions(alice, "mute Bob "),
                completions(alice, "mute Bob ").containsAll(List.of("10m", "1h", "1d", "perm")) && completions(alice, "mute Bob 1").contains("1h")
                        && completions(alice, "mute Bob 10m sp").isEmpty());

        // An unreadable data file must survive: it used to be replaced by an empty one on the next save.
        try {
            java.nio.file.Path dir = java.nio.file.Files.createTempDirectory("suc-json");
            java.nio.file.Path file = dir.resolve("server.json");
            java.nio.file.Files.writeString(file, "{ \"warps\": { \"shop\": ");
            net.wbmjunior.serverutilitycommands.data.ServerData read = net.wbmjunior.serverutilitycommands.util.JsonFiles.read(
                    file, net.wbmjunior.serverutilitycommands.data.ServerData.class, net.wbmjunior.serverutilitycommands.data.ServerData::new);
            net.wbmjunior.serverutilitycommands.util.JsonFiles.write(file, read);
            boolean kept;
            try (var files = java.nio.file.Files.list(dir)) {
                kept = files.anyMatch(f -> {
                    try {
                        return f.getFileName().toString().startsWith("server.json.unreadable")
                                && java.nio.file.Files.readString(f).contains("\"shop\"");
                    } catch (java.io.IOException e) {
                        return false;
                    }
                });
            }
            check("an unreadable data file is kept aside, not overwritten on the next save", kept);
        } catch (java.io.IOException e) {
            check("an unreadable data file is kept aside (couldn't set up: " + e.getMessage() + ")", false);
        }

        // Files written by the published 1.0.0 load with everything in them.
        try {
            java.nio.file.Path dir = java.nio.file.Files.createTempDirectory("suc-upgrade");
            java.nio.file.Path serverFile = dir.resolve("server.json");
            java.nio.file.Files.writeString(serverFile, """
                    {"spawn":{"dimension":"minecraft:overworld","x":1.5,"y":64.0,"z":2.5,"yaw":90.0,"pitch":0.0},
                     "warps":{"shop":{"dimension":"minecraft:the_nether","x":10.0,"y":70.0,"z":-5.0,"yaw":0.0,"pitch":0.0}},
                     "mutes":{"%s":{"name":"Alice","since":1,"until":0,"reason":"spam","by":"Server"}},
                     "groups":{"red":{"members":{"%s":"Alice"},"createdAt":5,"createdBy":"Server"}}}
                    """.formatted(alice.getUUID(), alice.getUUID()));
            net.wbmjunior.serverutilitycommands.data.ServerData old = net.wbmjunior.serverutilitycommands.util.JsonFiles.read(
                    serverFile, net.wbmjunior.serverutilitycommands.data.ServerData.class, net.wbmjunior.serverutilitycommands.data.ServerData::new);
            int dropped = old.repair();
            check("1.0.0's server.json loads with its spawn, warps, mutes and groups", dropped == 0 && old.spawn() != null
                    && old.warps().containsKey("shop") && old.mutes().size() == 1 && old.groups().get("red") != null
                    && old.groups().get("red").members().size() == 1 && old.pruneAreas().isEmpty() && !old.maintenance().on);
            java.nio.file.Path playerFile = dir.resolve("player.json");
            java.nio.file.Files.writeString(playerFile, """
                    {"homes":{"base":{"dimension":"minecraft:overworld","x":0.0,"y":64.0,"z":0.0,"yaw":0.0,"pitch":0.0}},
                     "back":null,"socialSpy":true,"name":"Alice","firstJoined":1,"lastSeen":2,
                     "warnings":[{"at":3,"reason":"rude","by":"Server"}],"nick":"Ally","frozenAt":null,"vanished":false,"pvpOff":true}
                    """);
            net.wbmjunior.serverutilitycommands.data.PlayerData player = net.wbmjunior.serverutilitycommands.util.JsonFiles.read(
                    playerFile, net.wbmjunior.serverutilitycommands.data.PlayerData.class, net.wbmjunior.serverutilitycommands.data.PlayerData::new);
            check("1.0.0's player files load with homes, warnings and settings", player.homes().containsKey("base")
                    && player.warnings().size() == 1 && player.socialSpy() && !player.flight() && !player.god());
            java.nio.file.Path configFile = dir.resolve("config.json");
            java.nio.file.Files.writeString(configFile, """
                    {"homes":{"max":3},"randomTeleport":{"maxRadius":2000},"permissionLevels":{"fly":0},"disabledCommands":["nick"]}
                    """);
            net.wbmjunior.serverutilitycommands.config.Config config = net.wbmjunior.serverutilitycommands.util.JsonFiles.read(
                    configFile, net.wbmjunior.serverutilitycommands.config.Config.class, net.wbmjunior.serverutilitycommands.config.Config::new);
            check("an older config keeps its settings and gets the newer sections' defaults", config.homes.max == 3 && config.randomTeleport.maxRadius == 2000
                    && config.worldPrune != null && config.restarts != null && config.maintenance != null && config.messages != null
                    && config.disabledCommands.contains("nick"));
        } catch (java.io.IOException | RuntimeException e) {
            check("1.0.0's files load (couldn't run: " + e + ")", false);
        }

        // /rtp used to turn down any spot with grass, flowers or snow on the ground.
        int x = 3000, z = 3000;
        level.getChunk(x >> 4, z >> 4);
        int y = level.getMaxY() - 20;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                for (int dy = level.getMinY() + 1; dy < y; dy++) level.setBlockAndUpdate(new net.minecraft.core.BlockPos(x + dx, dy, z + dz), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
                for (int dy = y; dy < y + 4; dy++) level.setBlockAndUpdate(new net.minecraft.core.BlockPos(x + dx, dy, z + dz), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
            }
        }
        level.setBlockAndUpdate(new net.minecraft.core.BlockPos(x, y - 1, z), net.minecraft.world.level.block.Blocks.GRASS_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(new net.minecraft.core.BlockPos(x, y, z), net.minecraft.world.level.block.Blocks.SHORT_GRASS.defaultBlockState());
        check("/rtp accepts a spot with grass on the ground", net.wbmjunior.serverutilitycommands.command.PlayerCommands.safeSpot(level, x, z) != null);
        level.setBlockAndUpdate(new net.minecraft.core.BlockPos(x, y, z), net.minecraft.world.level.block.Blocks.WATER.defaultBlockState());
        check("/rtp still turns down water", net.wbmjunior.serverutilitycommands.command.PlayerCommands.safeSpot(level, x, z) == null);
        level.setBlockAndUpdate(new net.minecraft.core.BlockPos(x, y, z), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(new net.minecraft.core.BlockPos(x, y + 1, z), net.minecraft.world.level.block.Blocks.OAK_LEAVES.defaultBlockState());
        check("/rtp still turns down a spot with a block at head height", net.wbmjunior.serverutilitycommands.command.PlayerCommands.safeSpot(level, x, z) == null);

        // A hand-edited group with a member that isn't a player id used to break every command using it.
        Group broken = new Group(0, "test");
        broken.members().put("not-a-player-id", "Typo");
        broken.members().put(alice.getUUID().toString(), "Alice");
        ServerDataStore.get().groups().put("handedited", broken);
        // The server repairs this as it loads server.json; a test can't restart it, so it repairs here.
        ServerDataStore.get().repair();
        int picked;
        try {
            picked = Targets.resolve(alice.createCommandSourceStack(), "#handedited", false).size();
        } catch (CommandSyntaxException | RuntimeException e) {
            picked = -1;
        }
        check("a group with a damaged entry still picks its other members", picked == 1);
        ServerDataStore.get().groups().remove("handedited");

        // A muted player could still talk to their team with /teammsg (or /tm).
        command(alice, "team add suchunt");
        command(alice, "team join suchunt Bob");
        command(alice, "team join suchunt Carol");
        command(alice, "mute Bob 10m testing");
        clearSeen();
        command(bob, "teammsg sneaky team hello");
        check("a muted player's /teammsg doesn't reach the team", !saw("Carol", "sneaky team hello"));
        command(alice, "unmute Bob");
        clearSeen();
        command(bob, "teammsg allowed team hello");
        check("/teammsg works again after unmute", saw("Carol", "allowed team hello"));
        command(alice, "team remove suchunt");
    }

    private boolean parses(ServerPlayer player, String input) {
        return net.wbmjunior.serverutilitycommands.compat.Suggestions.parses(player.createCommandSourceStack(), input);
    }

    private boolean sawFailure(String player) {
        for (Object message : channels.get(player).outboundMessages()) {
            if (message instanceof ClientboundSystemChatPacket chat) {
                String text = chat.content().getString();
                if (text.contains("Only players may be affected") || text.contains("Name one player")) return true;
            }
        }
        return false;
    }

    private void groups(ServerPlayer alice, ServerPlayer bob, ServerPlayer carol) {
        // Lists and groups
        command(bob, "group add red Carol");
        check("a non-operator can't make groups", Groups.get("red") == null);
        command(alice, "group add red Bob,Carol");
        check("group add makes a group from a comma list", members("red") == 2);
        command(alice, "group remove red Carol");
        check("group remove takes a player out", members("red") == 1 && inGroup("red", bob));
        command(alice, "group add blue #nonops,!Bob");
        check("#nonops with !Bob picks only Carol", members("blue") == 1 && inGroup("blue", carol));
        check("groups are saved with the server data", ServerDataStore.get().groups().containsKey("blue"));
        command(alice, "group add bad.name Bob");
        check("a group name with odd characters is refused", Groups.get("bad.name") == null);
        command(alice, "group add all Bob");
        check("a built-in list's name can't be used for a group", Groups.get("all") == null);
        check("#all,!Alice picks the other two", picked(alice, "#all,!Alice") == 2);
        check("#ops picks only operators", picked(alice, "#ops") == 1);
        check("#random:1 picks one from the list", picked(alice, "Bob,Carol,#random:1") == 1);
        check("a name that isn't online picks nobody", picked(alice, "Nobody123") == 0);

        // Moderation on a list
        command(alice, "freeze #nonops");
        check("freeze on a list freezes Bob and Carol", Freeze.isFrozen(bob) && Freeze.isFrozen(carol));
        command(alice, "unfreeze Bob,Carol");
        check("unfreeze on a list frees them both", !Freeze.isFrozen(bob) && !Freeze.isFrozen(carol));
        command(alice, "mute #red,#blue 5m");
        check("mute on two groups mutes both players", Mutes.isMuted(bob.getUUID()) && Mutes.isMuted(carol.getUUID()));
        command(alice, "unmute #nonops");
        check("unmute on a list unmutes both", !Mutes.isMuted(bob.getUUID()) && !Mutes.isMuted(carol.getUUID()));
        command(alice, "fly Bob,Carol on");
        check("fly on gives a list flight", bob.getAbilities().mayfly && carol.getAbilities().mayfly);
        command(alice, "fly Bob,Carol off");
        check("fly off takes it from a list", !bob.getAbilities().mayfly && !carol.getAbilities().mayfly);
        bob.setHealth(2f);
        carol.setHealth(2f);
        command(alice, "heal #nonops");
        check("heal on a list heals everyone in it", bob.getHealth() == bob.getMaxHealth() && carol.getHealth() == carol.getMaxHealth());

        // Moving players
        moveBy(bob, 300, 0);
        moveBy(carol, -300, 40);
        command(alice, "bring #nonops");
        check("bring teleports a list to you", near(bob, StoredLocation.of(alice)) && near(carol, StoredLocation.of(alice)));
        check("#near:5 finds the players next to you", picked(alice, "#near:5") == 2);
        command(alice, "freeze Bob");
        moveBy(alice, 80, 80);
        command(alice, "bring Bob");
        Freeze.tick(server);
        check("a frozen player you bring stays frozen at the new spot", Freeze.isFrozen(bob) && near(bob, StoredLocation.of(alice)));
        command(alice, "unfreeze Bob");
        command(alice, "send Bob,Carol spawn");
        StoredLocation spawn = SpawnCommands.spawnPoint(server);
        check("send to spawn teleports a list", near(bob, spawn) && near(carol, spawn));
        command(alice, "send Carol player Alice");
        check("send to a player teleports to them", near(carol, StoredLocation.of(alice)));
        moveBy(bob, 50, 0);
        StoredLocation carolWas = StoredLocation.of(carol);
        command(bob, "bring Carol");
        check("a non-operator can't bring", near(carol, carolWas));

        // Game mode and PvP
        command(alice, "gm creative #nonops");
        check("gm creative on a list", bob.isCreative() && carol.isCreative());
        command(alice, "gm s Bob,Carol");
        check("gm s puts them back in survival", bob.gameMode() == GameType.SURVIVAL && carol.gameMode() == GameType.SURVIVAL);
        boolean pvpBefore = carol.canHarmPlayer(bob);
        command(alice, "pvp off Bob");
        check("PvP off stops Bob hurting players", !bob.canHarmPlayer(carol));
        check("PvP off stops players hurting Bob", !carol.canHarmPlayer(bob));
        command(alice, "pvp on Bob");
        check("PvP on puts it back as the world has it", carol.canHarmPlayer(bob) == pvpBefore && !Pvp.isOff(bob));

        // Messages, titles and countdowns
        clearSeen();
        command(alice, "notify #red Meet at the arena");
        check("notify reaches the group", saw("Bob", "Meet at the arena"));
        check("notify doesn't reach anyone else", !saw("Carol", "Meet at the arena"));
        clearSeen();
        command(alice, "announce #nonops Round 2 | Get ready");
        check("announce shows a title", sawTitle("Bob", "Round 2") && sawTitle("Carol", "Round 2"));
        check("announce also writes it in chat", saw("Carol", "Get ready"));
        clearSeen();
        command(alice, "countdown 3 #nonops Fight!");
        check("countdown starts with the first number", Announcements.running() == 1 && sawTitle("Bob", "3"));
        for (int i = 0; i < 60; i++) Announcements.tick(server);
        check("countdown ends with its message", Announcements.running() == 0 && sawTitle("Carol", "Fight!"));
        command(alice, "countdown 30");
        command(alice, "countdown stop");
        check("countdown stop ends it", Announcements.running() == 0);

        // Run a command for each player
        int bobBread = bread(bob);
        int carolBread = bread(carol);
        command(alice, "each #nonops give {player} minecraft:bread 2");
        check("each runs the command for every player", bread(bob) == bobBread + 2 && bread(carol) == carolBread + 2);
        command(alice, "each #nonops say hi");
        check("each without {player} does nothing", bread(bob) == bobBread + 2);

        // Teams
        command(alice, "group split #all 2 squad");
        check("split makes two teams from everyone", members("squad1") + members("squad2") == 3
                && members("squad1") >= 1 && members("squad2") >= 1);
        command(alice, "group pick #nonops 1 it");
        check("pick puts one random player in a group", members("it") == 1);
        command(alice, "group rename red reds");
        check("rename moves the group", Groups.get("red") == null && members("reds") == 1);
        command(alice, "group set reds #nonops");
        check("set replaces who's in it", members("reds") == 2);
        for (String name : List.of("reds", "blue", "squad1", "squad2", "it")) command(alice, "group delete " + name);
        check("delete removes groups", Groups.all().isEmpty());
    }

    /** What the game would offer when a player presses Tab after typing input (without the slash). */
    private List<String> completions(ServerPlayer player, String input) {
        List<String> out = new ArrayList<>();
        for (Suggestion s : Suggestions.complete(player.createCommandSourceStack(), input).join().getList()) {
            out.add(s.getText());
        }
        return out;
    }

    private boolean offers(ServerPlayer player, String input, String... expected) {
        List<String> got = completions(player, input);
        for (String want : expected) {
            if (!got.contains(want)) {
                ServerUtilityCommands.LOG.info("SUC SELFTEST tab after '{}' gave {}", input, got);
                return false;
            }
        }
        return true;
    }

    private void tabCompletion(ServerPlayer alice, ServerPlayer bob) {
        command(alice, "group add red Bob");
        command(alice, "team add selftest");

        check("/group completes its subcommands",
                offers(alice, "group ", "add", "remove", "set", "show", "list", "split", "pick", "rename", "delete", "clear"));
        check("/group show completes saved group names", offers(alice, "group show ", "red"));
        check("/group add completes group names", offers(alice, "group add r", "red"));
        check("a player list completes names, groups and built-in lists",
                offers(alice, "bring ", "Bob", "Carol", "#red", "#all", "#ops", "#nonops", "#near:", "#world:", "#team:", "#random:"));
        check("a player list completes the next entry after a comma", offers(alice, "bring Bob,", "Carol", "#all"));
        check("a player list completes after ! for leaving someone out", offers(alice, "bring #all,!", "Bob"));
        check("#team: completes scoreboard teams", offers(alice, "bring #team:", "#team:selftest"));
        check("#world: completes worlds", offers(alice, "bring #world:", "#world:overworld"));
        check("#near: offers distances", offers(alice, "bring #near:", "#near:10"));
        check("#random: offers counts", offers(alice, "bring #random:", "#random:3"));
        check("selectors complete inside a list", offers(alice, "bring Bob,@", "@a"));
        check("/send completes its destinations", offers(alice, "send #red ", "spawn", "here", "warp", "player"));
        check("/send player completes the destination", offers(alice, "send #red player ", "Bob"));
        check("/gm completes game modes and then players", offers(alice, "gm ", "creative", "survival")
                && offers(alice, "gm creative ", "#all", "#red"));
        check("/pvp completes on, off, list and then players", offers(alice, "pvp ", "on", "off", "list")
                && offers(alice, "pvp off ", "#red"));
        check("/notify and /announce complete players", offers(alice, "notify ", "#red") && offers(alice, "announce ", "#all"));
        check("/countdown completes stop, seconds and then players", offers(alice, "countdown ", "stop", "10")
                && offers(alice, "countdown 10 ", "#red"));
        check("/each completes players", offers(alice, "each ", "#red"));
        check("/each completes the command it runs", offers(alice, "each #red gi", "give"));
        check("/each offers {player} where a name goes", offers(alice, "each #red give ", "{player}"));
        check("/each completes past {player}", offers(alice, "each #red give {player} minecraft:brea", "minecraft:bread"));
        check("/group split and pick offer counts", offers(alice, "group split #all ", "2")
                && offers(alice, "group pick #all ", "1"));
        check("list commands complete lists too", offers(alice, "mute ", "#red") && offers(alice, "freeze ", "#all")
                && offers(alice, "heal ", "#nonops") && offers(alice, "fly #red ", "on", "off"));
        check("a non-operator isn't offered group commands", completions(bob, "group ").isEmpty()
                && completions(bob, "bring ").isEmpty());

        command(alice, "team remove selftest");
        command(alice, "group delete red");
    }

    private void adminMenus(ServerPlayer alice, ServerPlayer bob) {
        command(bob, "admin");
        check("a non-operator can't open /admin", !(bob.containerMenu instanceof GuiMenu));
        command(alice, "admin");
        check("admin opens the dashboard", gui(alice) instanceof AdminHome);
        var head = alice.containerMenu.getSlot(AdminHome.PLAYERS).getItem();
        var tooltip = head.getOrDefault(net.minecraft.core.component.DataComponents.TOOLTIP_DISPLAY, net.minecraft.world.item.component.TooltipDisplay.DEFAULT);
        check("menu icons don't show the item's own attribute line", !tooltip.shows(net.minecraft.core.component.DataComponents.ATTRIBUTE_MODIFIERS));
        press(alice, AdminHome.PLAYERS);
        check("the players button opens the player list", gui(alice) instanceof PlayerListGui);
        // Online players are sorted by name: Alice, Bob, Carol.
        press(alice, 1);
        check("clicking a head opens that player's panel", gui(alice) instanceof PlayerPanel);
        bob.setHealth(2f);
        press(alice, PlayerPanel.HEAL);
        check("the heal button heals Bob", bob.getHealth() == bob.getMaxHealth());
        press(alice, PlayerPanel.MUTE);
        Mute fromMenu = Mutes.get(bob.getUUID());
        check("the mute button mutes Bob for 10 minutes", fromMenu != null && !fromMenu.permanent()
                && fromMenu.until() - System.currentTimeMillis() <= PlayerPanel.SHORT_MUTE);
        press(alice, PlayerPanel.MUTE);
        check("the same button then unmutes Bob", !Mutes.isMuted(bob.getUUID()));
        press(alice, PlayerPanel.FREEZE);
        check("the freeze button freezes Bob", Freeze.isFrozen(bob));
        press(alice, PlayerPanel.FREEZE);
        check("pressing it again unfreezes Bob", !Freeze.isFrozen(bob));
        press(alice, PlayerPanel.FLY);
        check("the flight button toggles flight", bob.getAbilities().mayfly);
        press(alice, PlayerPanel.FLY);
        check("the panel shows the button's new state",
                alice.containerMenu.slots.get(PlayerPanel.FLY).getItem().getHoverName().getString().endsWith("off"));
        alice.containerMenu.clicked(PlayerPanel.BACK, 0, ContainerInput.PICKUP, alice);
        check("a real click on Back returns to the list", gui(alice) instanceof PlayerListGui);
        check("a click can't take a button out of the menu", alice.containerMenu.getCarried().isEmpty());
        press(alice, PlayerListGui.BACK);
        press(alice, AdminHome.MUTES);
        check("the mutes button opens the mute list", gui(alice) instanceof MuteListGui);
        alice.closeContainer();

        command(alice, "admin");
        press(alice, AdminHome.GROUPS);
        check("the groups button opens the group list", gui(alice) instanceof GroupListGui);
        press(alice, GroupListGui.NONOPS);
        check("clicking #nonops opens its group panel", gui(alice) instanceof GroupPanel);
        bob.setHealth(2f);
        press(alice, GroupPanel.HEAL);
        check("the group heal button heals Bob", bob.getHealth() == bob.getMaxHealth());
        press(alice, GroupPanel.FREEZE);
        check("the group freeze button freezes everyone in it", Freeze.isFrozen(bob));
        press(alice, GroupPanel.UNFREEZE);
        check("the group unfreeze button frees them", !Freeze.isFrozen(bob));
        press(alice, GroupPanel.BACK);
        check("Back returns to the group list", gui(alice) instanceof GroupListGui);
        alice.closeContainer();

        command(alice, "admin");
        check("the dashboard shows World Prune to admins who can prune",
                alice.containerMenu.slots.get(AdminHome.PRUNE).getItem().getHoverName().getString().equals("World Prune"));
        press(alice, AdminHome.PRUNE);
        check("the World Prune button opens its page", gui(alice) instanceof WorldPruneGui);
        check("the page offers a dry run around you", alice.containerMenu.slots.get(WorldPruneGui.AROUND).getItem()
                .getHoverName().getString().contains("around you"));
        press(alice, WorldPruneGui.RADIUS);
        check("the area button changes the size", alice.containerMenu.slots.get(WorldPruneGui.RADIUS).getItem()
                .getHoverName().getString().contains("16 chunks"));
        check("no Confirm button shows without a plan", alice.containerMenu.slots.get(WorldPruneGui.CONFIRM).getItem().isEmpty());
        press(alice, WorldPruneGui.BACK);
        check("Back returns to the dashboard", gui(alice) instanceof AdminHome);
        alice.closeContainer();
        command(alice, "prune outline");
        check("/prune outline without a plan says how to start one", aliceSaw("Start one with /prune here"));
        aliceChannel.outboundMessages().clear();
        int drawn = WorldPrune.selfTestOutline(alice);
        boolean particles = aliceChannel.outboundMessages().stream().anyMatch(m -> m instanceof ClientboundLevelParticlesPacket);
        check("the outline draws red lines around the planned chunks", drawn == 4 * 3 * 17 && particles);
    }

    /** Restarts run on a pretend clock here, and "stopping" only counts, so the test server keeps going. */
    /** Deleting chat that was already sent, signed or not, by command and from the admin page. */
    private void deleteChat(ServerPlayer alice, ServerPlayer bob, ServerPlayer carol) {
        ChatLog.clear();
        clearSeen();
        // The test players have no chat signing, and the game sends their typed /me without a sender, so
        // a /me as a real unsigned player's would arrive is sent by hand.
        server.getPlayerList().broadcastChatMessage(PlayerChatMessage.unsigned(bob.getUUID(), "said a bad word"),
                bob, ChatType.bind(ChatType.EMOTE_COMMAND, bob));
        PlayerChatMessage plain = PlayerChatMessage.unsigned(bob.getUUID(), "ugly words");
        server.getPlayerList().broadcastChatMessage(plain, bob, ChatType.bind(ChatType.CHAT, bob));
        byte[] fakeSignature = new byte[MessageSignature.BYTES];
        Arrays.fill(fakeSignature, (byte) 7);
        MessageSignature signature = new MessageSignature(fakeSignature);
        PlayerChatMessage signed = new PlayerChatMessage(SignedMessageLink.unsigned(bob.getUUID()), signature,
                SignedMessageBody.unsigned("signed rude text"), null, FilterMask.PASS_THROUGH);
        server.getPlayerList().broadcastChatMessage(signed, bob, ChatType.bind(ChatType.CHAT, bob));

        List<ChatLog.Entry> logged = ChatLog.from("Bob");
        check("the chat log keeps each message once", logged.size() == 3);
        check("the chat log knows which messages are signed", logged.size() == 3
                && logged.get(0).signed() && !logged.get(1).signed() && !logged.get(2).signed());
        check("the chat log knows a /me from chat", logged.size() == 3
                && logged.get(2).where().equals("/me") && logged.get(1).where().equals("chat"));

        // What a client with the mod works out from the message it was sent, with the time cut to whole
        // milliseconds as the network does, and then passed through the game's own check for a sender
        // without chat signing, which gives the message a new time of its own.
        ClientboundPlayerChatPacket arrived = chatPacket("Carol", "ugly words");
        PlayerChatMessage received = arrived == null ? null : new PlayerChatMessage(
                SignedMessageLink.unsigned(arrived.sender()), null,
                new SignedMessageBody(arrived.body().content(), Instant.ofEpochMilli(arrived.body().timeStamp().toEpochMilli()),
                        arrived.body().salt(), LastSeenMessages.EMPTY), null, FilterMask.PASS_THROUGH);
        MessageSignature clientKey = null;
        if (received != null) {
            try {
                Thread.sleep(5);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            PlayerChatMessage checked = net.minecraft.network.chat.SignedMessageValidator.ACCEPT_UNSIGNED.updateAndValidate(received);
            net.wbmjunior.serverutilitycommands.moderation.StandInKeys.checked(received, checked);
            clientKey = net.wbmjunior.serverutilitycommands.moderation.StandInKeys.keyOf(checked);
        }
        clearSeen();
        command(bob, "delchat Bob");
        check("a non-operator can't delete chat", deletesSent("Carol") == 0 && !logged.get(0).deleted());

        command(alice, "delchat Bob");
        check("delchat removes Bob's newest message for everyone", deletedFor("Carol", signature) && deletedFor("Bob", signature));
        check("delchat notes who deleted it", "Alice".equals(logged.get(0).deletedBy()) && !logged.get(1).deleted());

        clearSeen();
        command(alice, "delchat id " + logged.get(1).id());
        check("deleting an unsigned message names what clients with the mod work out", clientKey != null && deletedFor("Carol", clientKey));
        check("staff are told unsigned messages need the mod", aliceSaw("without a signature"));

        command(alice, "delchat Bob all");
        check("delchat all removes the rest", logged.get(2).deleted());
        clearSeen();
        command(alice, "delchat Bob");
        check("delchat says when nothing is left", aliceSaw("no recent chat left") && deletesSent("Carol") == 0);
        command(alice, "chatlog Bob");
        check("chatlog lists Bob's messages", aliceSaw("Recent chat from Bob"));

        carol.connection.sendPlayerChatMessage(PlayerChatMessage.unsigned(bob.getUUID(), "hush"),
                ChatType.bind(ChatType.MSG_COMMAND_INCOMING, bob));
        List<ChatLog.Entry> afterMsg = ChatLog.from("Bob");
        check("a /msg is logged as a private message to Carol", !afterMsg.isEmpty()
                && afterMsg.get(0).where().equals("private message to Carol"));

        command(alice, "admin");
        press(alice, AdminHome.CHAT);
        check("the recent chat button opens the chat page", gui(alice) instanceof RecentChatGui);
        clearSeen();
        press(alice, 0);
        check("clicking a message on the chat page deletes it", !afterMsg.isEmpty() && afterMsg.get(0).deleted()
                && deletesSent("Carol") == 1);
        alice.closeContainer();
        ChatLog.clear();
    }

    private void chatMenu(ServerPlayer alice, ServerPlayer bob, ServerPlayer carol) {
        ChatLog.clear();
        clearSeen();
        java.util.List<String> aliceActions = ChatMenu.actionsFor(alice);
        check("an operator gets every chat menu action", aliceActions.containsAll(java.util.List.of(ChatMenu.DELETE,
                ChatMenu.DELETE_RECENT, ChatMenu.MUTE, ChatMenu.WARN, ChatMenu.KICK, ChatMenu.ADMIN)));
        check("a player who isn't staff gets no chat menu", ChatMenu.actionsFor(bob).isEmpty());

        java.util.Map<String, ChatMenuPayload> sent = new java.util.HashMap<>();
        java.util.function.BiConsumer<ServerPlayer, ChatMenuPayload> loaderSender = ChatMenu.sender;
        ChatMenu.sender = (player, payload) -> sent.put(player.getScoreboardName(), payload);
        try {
            server.getCommands().sendCommands(alice);
            server.getCommands().sendCommands(bob);
        } finally {
            ChatMenu.sender = loaderSender;
        }
        check("the chat menu actions go out with the command list", sent.containsKey("Alice")
                && sent.get("Alice").actions().equals(aliceActions) && sent.containsKey("Bob") && sent.get("Bob").actions().isEmpty());

        io.netty.buffer.ByteBuf buffer = io.netty.buffer.Unpooled.buffer();
        ChatMenuPayload.CODEC.encode(buffer, new ChatMenuPayload(aliceActions));
        check("the chat menu message reads back the same", ChatMenuPayload.CODEC.decode(buffer).actions().equals(aliceActions));
        buffer.release();

        PlayerChatMessage rude = PlayerChatMessage.unsigned(bob.getUUID(), "menu test words");
        server.getPlayerList().broadcastChatMessage(rude, bob, ChatType.bind(ChatType.CHAT, bob));
        PlayerChatMessage other = PlayerChatMessage.unsigned(bob.getUUID(), "keep this one");
        server.getPlayerList().broadcastChatMessage(other, bob, ChatType.bind(ChatType.CHAT, bob));
        MessageSignature key = ChatLog.keyOf(rude);
        String hex = ChatLog.keyHex(key);
        check("a message's short key is 32 hex digits", hex.matches("[0-9a-f]{32}"));
        clearSeen();
        command(bob, "delchat key " + hex);
        check("a player who isn't staff can't delete by key", deletesSent("Carol") == 0);
        command(alice, "delchat key " + hex);
        check("the chat menu's delete removes just that message", deletedFor("Carol", key)
                && deletesSent("Carol") == 1 && !ChatLog.from("Bob").get(0).deleted());
        clearSeen();
        command(alice, "delchat key 00000000000000000000000000000000");
        check("deleting by an unknown key says it's too old", aliceSaw("too old") && deletesSent("Carol") == 0);
        ChatLog.clear();
    }

    private int deletesSent(String player) {
        int count = 0;
        for (Object message : channels.get(player).outboundMessages()) {
            if (message instanceof ClientboundDeleteChatPacket) count++;
        }
        return count;
    }

    private boolean deletedFor(String player, MessageSignature signature) {
        for (Object message : channels.get(player).outboundMessages()) {
            if (message instanceof ClientboundDeleteChatPacket delete && signature.equals(delete.messageSignature().fullSignature())) {
                return true;
            }
        }
        return false;
    }

    private ClientboundPlayerChatPacket chatPacket(String player, String text) {
        ClientboundPlayerChatPacket found = null;
        for (Object message : channels.get(player).outboundMessages()) {
            if (message instanceof ClientboundPlayerChatPacket chat && chat.body().content().equals(text)) found = chat;
        }
        return found;
    }

    private void restarts(ServerPlayer alice, ServerPlayer bob) {
        long[] now = {System.currentTimeMillis()};
        int[] stops = {0};
        var realClock = Restarts.clock;
        var realStopper = Restarts.stopper;
        var realStartsAgain = Restarts.startsAgain;
        Restarts.clock = () -> now[0];
        Restarts.stopper = s -> stops[0]++;
        try {
            // With nothing to start the server again, restarting would only stop it, so it isn't offered.
            Restarts.startsAgain = () -> false;
            check("restarts are off on a server nothing starts again", !Restarts.available());
            clearSeen();
            command(alice, "restart");
            check("/restart isn't there when restarts are off", !saw("Alice", "No restart is coming"));
            command(alice, "restart in 2m");
            check("nothing restarts when restarts are off", Restarts.next() == null);
            Config.get().restarts.everyHours = 1;
            check("scheduled restarts don't run when restarts are off", Restarts.next() == null);
            command(alice, "admin");
            press(alice, AdminHome.SERVER);
            check("the admin page says restarts are off instead of offering them", gui(alice) instanceof ServerControlGui
                    && alice.containerMenu.slots.get(ServerControlGui.RESTART_5).getItem().isEmpty()
                    && alice.containerMenu.slots.get(ServerControlGui.RESTART_TYPED).getItem().getHoverName().getString().contains("Restarts are off"));
            alice.closeContainer();

            Restarts.startsAgain = () -> true;
            Restarts.Next comingUp = Restarts.next();
            check("scheduled restarts run once restarts are on", comingUp != null && comingUp.reason() == Restarts.Reason.UPTIME);
            Config.get().restarts.everyHours = 0;

            Restarts.leaveMarker(server);
            java.nio.file.Path marker = server.getServerDirectory().resolve(Restarts.MARKER);
            check("a restart leaves a marker for the start script", java.nio.file.Files.exists(marker));
            Restarts.onServerStarted(server);
            check("the marker is cleared when the server starts", !java.nio.file.Files.exists(marker));

            clearSeen();
            command(alice, "restart");
            check("/restart says when no restart is coming", saw("Alice", "No restart is coming"));
            command(bob, "restart in 2m");
            check("a non-operator can't start a restart", Restarts.next() == null);

            clearSeen();
            command(alice, "restart in 2m");
            Restarts.Next next = Restarts.next();
            check("/restart in 2m starts a restart", next != null && next.reason() == Restarts.Reason.ASKED && next.millisLeft() == 120_000L);
            check("everyone is told when the server restarts", saw("Bob", "The server restarts in 2m"));
            now[0] += 61_000L;
            clearSeen();
            Restarts.update(server);
            check("players are warned a minute before", saw("Bob", "The server restarts in 59s"));
            check("the one-minute warning shows on screen", sent("Bob", ClientboundSetSubtitleTextPacket.class));
            Restarts.update(server);
            check("each warning comes once", !sawTwice("Bob", "The server restarts in"));

            clearSeen();
            command(alice, "restart cancel");
            check("/restart cancel calls it off", Restarts.next() == null);
            check("players who were warned hear it's off", saw("Bob", "The restart was called off"));

            command(alice, "restart in 30s");
            now[0] += 25_000L;
            clearSeen();
            Restarts.update(server);
            check("the last seconds count down on screen", sent("Bob", ClientboundSetTitleTextPacket.class) && stops[0] == 0);
            now[0] += 6_000L;
            Restarts.update(server);
            check("the server stops at zero", stops[0] == 1 && Restarts.next() == null);

            // Scheduled restarts, on fixed dates.
            Config.Restarts daily = new Config.Restarts();
            daily.dailyAt = new ArrayList<>(List.of("04:00", "16:30"));
            daily.timeZone = "UTC";
            long threeAm = java.time.Instant.parse("2026-12-14T03:00:00Z").toEpochMilli();
            long fourAm = java.time.Instant.parse("2026-12-14T04:00:00Z").toEpochMilli();
            long halfPastFour = java.time.Instant.parse("2026-12-14T16:30:00Z").toEpochMilli();
            Restarts.Next first = Restarts.scheduled(threeAm, daily, threeAm, -1);
            check("a daily restart picks the next time today", first != null && first.at() == fourAm && first.reason() == Restarts.Reason.DAILY);
            Restarts.Next skipped = Restarts.scheduled(threeAm, daily, threeAm, fourAm);
            check("a skipped daily restart moves to the next time", skipped != null && skipped.at() == halfPastFour);
            Restarts.Next tomorrow = Restarts.scheduled(halfPastFour + 1, daily, threeAm, -1);
            check("after the last time today it's tomorrow", tomorrow != null && tomorrow.at() == fourAm + 86_400_000L);
            daily.everyHours = 6;
            Restarts.Next uptime = Restarts.scheduled(threeAm, daily, threeAm - 5 * 3_600_000L - 1_800_000L, -1);
            check("hours up comes first when it's sooner", uptime != null && uptime.reason() == Restarts.Reason.UPTIME
                    && uptime.at() == threeAm + 1_800_000L);
            check("no settings means no scheduled restart", Restarts.scheduled(threeAm, new Config.Restarts(), threeAm, -1) == null);

            command(alice, "admin");
            press(alice, AdminHome.SERVER);
            check("the dashboard opens the restarts and maintenance page", gui(alice) instanceof ServerControlGui);
            press(alice, ServerControlGui.RESTART_5);
            Restarts.Next fromMenu = Restarts.next();
            check("the menu's button starts a five-minute restart", fromMenu != null && fromMenu.millisLeft() == 300_000L);
            check("the page then offers to cancel it", gui(alice) instanceof ServerControlGui
                    && !alice.containerMenu.slots.get(ServerControlGui.CANCEL).getItem().isEmpty());
            press(alice, ServerControlGui.CANCEL);
            check("the menu's cancel button calls it off", Restarts.next() == null);
            alice.closeContainer();

            // Skipping an uptime restart moves it one period on, and skipping a daily one after that
            // doesn't bring the skipped uptime restart back.
            long started = net.wbmjunior.serverutilitycommands.ServerUtilityCommands.startedAt();
            Config.Restarts saved = Config.get().restarts;
            Config.Restarts both = new Config.Restarts();
            both.everyHours = 1;
            both.timeZone = "UTC";
            java.time.LocalTime dailyTime = java.time.Instant.ofEpochMilli(started + 90 * 60_000L).atZone(java.time.ZoneOffset.UTC)
                    .toLocalTime().withSecond(0).withNano(0);
            both.dailyAt = new ArrayList<>(List.of(String.format("%02d:%02d", dailyTime.getHour(), dailyTime.getMinute())));
            Config.get().restarts = both;
            try {
                now[0] = started + 30 * 60_000L;
                Restarts.Next firstUp = Restarts.next();
                check("the uptime restart comes first", firstUp != null && firstUp.reason() == Restarts.Reason.UPTIME
                        && firstUp.at() == started + 3_600_000L);
                Restarts.cancel(server);
                Restarts.Next afterSkip = Restarts.next();
                check("after skipping it, the daily restart is next", afterSkip != null && afterSkip.reason() == Restarts.Reason.DAILY);
                Restarts.cancel(server);
                now[0] = started + 65 * 60_000L;
                Restarts.Next afterBoth = Restarts.next();
                check("skipping the daily one too doesn't bring back the skipped uptime restart: "
                        + (afterBoth == null ? "none" : afterBoth.reason() + " in " + afterBoth.millisLeft() / 60_000L + "m"),
                        afterBoth != null && afterBoth.at() == started + 2 * 3_600_000L);
                Config.Restarts onlyUptime = new Config.Restarts();
                onlyUptime.everyHours = 6;
                Restarts.Next moved = Restarts.scheduled(started + 7 * 3_600_000L, onlyUptime, started, started + 6 * 3_600_000L);
                check("a skipped uptime restart comes again one period later", moved != null && moved.at() == started + 12 * 3_600_000L);
            } finally {
                Config.get().restarts = saved;
            }
        } finally {
            Restarts.clock = realClock;
            Restarts.stopper = realStopper;
            Restarts.startsAgain = realStartsAgain;
            Config.get().restarts.everyHours = 0;
            Restarts.clear();
        }
    }

    private void maintenance(ServerPlayer alice, ServerPlayer bob, ServerPlayer carol) {
        // The test server may have a whitelist; maintenance's own check is what's being tested.
        boolean whitelist = server.getPlayerList().isUsingWhitelist();
        if (whitelist) serverCommand("whitelist off");
        try {
            maintenanceChecks(alice, bob, carol);
        } finally {
            if (whitelist) serverCommand("whitelist on");
        }
    }

    private void serverCommand(String command) {
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), command);
    }

    private void maintenanceChecks(ServerPlayer alice, ServerPlayer bob, ServerPlayer carol) {
        String motd = server.getMotd();
        String propertiesBefore = propertiesMotd();
        command(bob, "maintenance on");
        check("a non-operator can't turn maintenance on", !Maintenance.isOn());
        command(alice, "maintenance allow Bob");
        command(alice, "maintenance allow carol");
        check("/maintenance allow adds names", Maintenance.isAllowed("bob") && Maintenance.isAllowed("Carol"));

        clearSeen();
        command(alice, "maintenance on Back at 6pm with the new spawn");
        check("/maintenance on turns it on with the reason", Maintenance.isOn() && Maintenance.reason().equals("Back at 6pm with the new spawn"));
        check("allowed players stay online", server.getPlayerList().getPlayer(bob.getUUID()) != null
                && server.getPlayerList().getPlayer(carol.getUUID()) != null);
        check("the server list shows the maintenance message", statusMotd().equals(Config.get().maintenance.serverListMessage));
        check("server.properties keeps its own message during maintenance", server.getMotd().equals(motd) && propertiesMotd().equals(propertiesBefore));
        // A restart while maintenance is on must not take the maintenance message for the server's own.
        Maintenance.onServerStarted(server);

        java.net.SocketAddress address = new java.net.InetSocketAddress("127.0.0.1", 25565);
        NameAndId erinProfile = new NameAndId(UUID.nameUUIDFromBytes("OfflinePlayer:Erin".getBytes(StandardCharsets.UTF_8)), "Erin");
        Component refused = server.getPlayerList().canPlayerLogin(address, erinProfile);
        check("other players can't log in, and are told why", refused != null && refused.getString().contains("Back at 6pm"));
        check("operators can still log in", server.getPlayerList().canPlayerLogin(address, new NameAndId(alice.getGameProfile())) == null);
        check("allowed players can still log in", server.getPlayerList().canPlayerLogin(address, new NameAndId(bob.getGameProfile())) == null);

        // With a permissions mod, the check happens as they join instead.
        clearSeen();
        ServerPlayer erin = join("Erin", false);
        check("a player let past the login check is sent home as they join", sent("Erin", ClientboundDisconnectPacket.class));
        check("nobody sees them join", !saw("Alice", "Erin joined"));
        // The fake connection doesn't close by itself, so finish the disconnect the way a real one ends.
        if (server.getPlayerList().getPlayer(erin.getUUID()) != null) {
            erin.connection.onDisconnect(new net.minecraft.network.DisconnectionDetails(Maintenance.kickMessage()));
        }
        check("nobody sees them leave", !saw("Alice", "Erin left"));
        check("they're gone and forgotten", server.getPlayerList().getPlayer(erin.getUUID()) == null && !Maintenance.isTurnedAway(erin));

        clearSeen();
        command(alice, "maintenance");
        check("/maintenance shows the reason and who turned it on", saw("Alice", "Back at 6pm") && saw("Alice", "turned on by Alice"));
        command(alice, "maintenance off");
        check("/maintenance off turns it off", !Maintenance.isOn());
        check("the server list message comes back, also after a restart during maintenance",
                statusMotd().equals(motd) && server.getMotd().equals(motd) && propertiesMotd().equals(propertiesBefore));
        check("everyone can log in again", server.getPlayerList().canPlayerLogin(address, erinProfile) == null);
        command(alice, "maintenance disallow bob");
        command(alice, "maintenance disallow Carol");
        check("/maintenance disallow takes names off", Maintenance.allowed().isEmpty());
    }

    private boolean sent(String player, Class<?> packet) {
        return channels.get(player).outboundMessages().stream().anyMatch(packet::isInstance);
    }

    private boolean sawTwice(String player, String text) {
        int count = 0;
        for (Object message : channels.get(player).outboundMessages()) {
            if (message instanceof ClientboundSystemChatPacket chat && chat.content().getString().contains(text)) count++;
        }
        return count > 1;
    }

    private static Gui gui(ServerPlayer player) {
        return player.containerMenu instanceof GuiMenu menu ? menu.gui() : null;
    }

    private static void press(ServerPlayer player, int slot) {
        if (player.containerMenu instanceof GuiMenu menu) menu.press(slot, false, false);
    }

    /** /curiosee, only where Curios is installed (the NeoForge test servers for 26.1 to 26.3). */
    private void curios(ServerPlayer alice, ServerPlayer bob) {
        if (!CuriosAccess.available()) {
            ServerUtilityCommands.LOG.info("SUC SELFTEST skipping /curiosee: Curios isn't installed");
            return;
        }
        List<CuriosAccess.SlotRef> slots = curioSlots(bob);
        if (slots != null && slots.isEmpty()) {
            // Players may start with no Curios slots; Curios's own command gives Bob a ring slot.
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(),
                    "curios add ring Bob 1");
            slots = curioSlots(bob);
        }
        check("Curios slots can be read", slots != null);
        if (slots == null) return;
        ServerUtilityCommands.LOG.info("SUC SELFTEST Bob has {} Curios slots", slots.size());
        clearSeen();
        if (slots.isEmpty()) {
            command(alice, "curiosee Bob");
            check("curiosee says when a player has no Curios slots", saw("Alice", "has no Curios slots"));
            return;
        }
        CuriosAccess.SlotRef first = slots.get(0);
        ItemStack before = first.get();
        first.set(new ItemStack(Items.EMERALD, 2));
        command(alice, "curiosee Bob");
        check("curiosee opens a chest view", alice.containerMenu instanceof ChestMenu);
        check("curiosee shows Bob's first Curios slot first",
                alice.containerMenu instanceof ChestMenu && alice.containerMenu.slots.get(0).getItem().is(Items.EMERALD));
        if (alice.containerMenu instanceof ChestMenu) {
            alice.containerMenu.slots.get(0).set(new ItemStack(Items.GOLD_INGOT));
        }
        check("changes in the view reach Bob's slot", first.get().is(Items.GOLD_INGOT));
        alice.closeContainer();
        first.set(before);
        command(bob, "curiosee Alice");
        check("a non-operator can't use curiosee", !(bob.containerMenu instanceof ChestMenu));
    }

    private static List<CuriosAccess.SlotRef> curioSlots(ServerPlayer player) {
        try {
            return CuriosAccess.slots(player);
        } catch (ReflectiveOperationException | RuntimeException e) {
            ServerUtilityCommands.LOG.error("SUC SELFTEST couldn't read Curios slots", e);
            return null;
        }
    }

    /** The motd line in server.properties on disk, or "" on a server without the file. */
    private String propertiesMotd() {
        try {
            java.nio.file.Path file = java.nio.file.Path.of("server.properties");
            if (!java.nio.file.Files.exists(file)) return "";
            return java.nio.file.Files.readAllLines(file).stream().filter(l -> l.startsWith("motd=")).findFirst().orElse("");
        } catch (java.io.IOException e) {
            return "unreadable";
        }
    }

    /** The message the server list shows now, as the game builds it for a client. */
    private String statusMotd() {
        return ((net.wbmjunior.serverutilitycommands.mixin.MinecraftServerAccessor) server).serverutilitycommands$buildServerStatus().description().getString();
    }

    private void clearSeen() {
        for (EmbeddedChannel channel : channels.values()) channel.outboundMessages().clear();
    }

    /** Whether the player was sent a chat or system message containing the text. */
    private boolean saw(String player, String text) {
        for (Object message : channels.get(player).outboundMessages()) {
            if (message instanceof ClientboundSystemChatPacket chat && chat.content().getString().contains(text)) return true;
            if (message instanceof ClientboundPlayerChatPacket chat && chat.body().content().contains(text)) return true;
            if (message instanceof ClientboundDisguisedChatPacket chat && chat.message().getString().contains(text)) return true;
        }
        return false;
    }

    private ServerPlayer join(String name, boolean op) {
        UUID id = UUID.nameUUIDFromBytes(("OfflinePlayer:" + name).getBytes(StandardCharsets.UTF_8));
        GameProfile profile = new GameProfile(id, name);
        if (op) server.getPlayerList().op(new NameAndId(profile));
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(profile, false);
        ServerPlayer player = new ServerPlayer(server, level, profile, ClientInformation.createDefault());
        if (saved != null) {
            player.load(net.minecraft.world.level.storage.TagValueInput.create(net.minecraft.util.ProblemReporter.DISCARDING, server.registryAccess(), saved));
        }
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        EmbeddedChannel channel = new EmbeddedChannel(connection);
        ServerUtilityCommands.selfTestConnection.accept(connection);
        server.getPlayerList().placeNewPlayer(connection, player, cookie);
        if (name.equals("Alice")) aliceChannel = channel;
        channels.put(name, channel);
        return player;
    }

    private void command(ServerPlayer player, String command) {
        server.getCommands().performPrefixedCommand(player.createCommandSourceStack(), command);
    }

    private void moveBy(ServerPlayer player, double dx, double dz) {
        Teleports.teleport(player, level, player.getX() + dx, player.getY(), player.getZ() + dz, 0, 0);
    }

    private static boolean near(ServerPlayer player, StoredLocation location) {
        return location != null
                && player.level().dimension().identifier().toString().equals(location.dimension())
                && player.distanceToSqr(location.x(), location.y(), location.z()) < 2.25;
    }

    /**
     * Automatic AFK on a world opened from the game client, where the game's clock isn't System.nanoTime.
     * Runs with the game's clock moved 10 hours behind, the way the client's clock differs from it.
     */
    private void idleAfk(ServerPlayer carol) {
        // A dedicated server keeps the game's clock on System.nanoTime, which is put back afterwards.
        check("the test server's clock is System.nanoTime", Math.abs(Util.getNanos() - System.nanoTime()) < 1_000_000_000L);
        long[] shift = {-10L * 60 * 60 * 1_000_000_000L};
        try {
            setGameClock(() -> System.nanoTime() + shift[0]);
            clearSeen();
            for (int second = 0; second < 5; second++) {
                carol.resetLastActionTime();
                Afk.tick(server);
            }
            check("an active player isn't marked AFK on the client's clock",
                    !Afk.isAfk(carol) && !aliceSaw("Carol is now AFK"));
            shift[0] += Config.get().autoAfkMillis() * 1_000_000L + 1_000_000_000L;
            for (int second = 0; second < 5; second++) Afk.tick(server);
            check("an idle player is marked AFK once", Afk.isAfk(carol)
                    && timesSaw("Alice", "Carol is now AFK") == 1 && !aliceSaw("Carol is no longer AFK"));
            carol.resetLastActionTime();
            Afk.tick(server);
            Afk.tick(server);
            check("acting again clears AFK once", !Afk.isAfk(carol)
                    && timesSaw("Alice", "Carol is no longer AFK") == 1);
        } finally {
            setGameClock(System::nanoTime);
        }
    }

    /** Swaps the game's clock. 26.1 has a public field where later versions have a setter. */
    private static void setGameClock(TimeSource.NanoTimeSource source) {
        try {
            try {
                Util.class.getMethod("setTimeSource", TimeSource.NanoTimeSource.class).invoke(null, source);
            } catch (NoSuchMethodException e) {
                Util.class.getField("timeSource").set(null, source);
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("can't swap the game's clock", e);
        }
    }

    private int timesSaw(String player, String text) {
        int count = 0;
        for (Object message : channels.get(player).outboundMessages()) {
            if (message instanceof ClientboundSystemChatPacket chat && chat.content().getString().contains(text)) count++;
        }
        return count;
    }

    private boolean aliceSaw(String text) {
        for (Object message : aliceChannel.outboundMessages()) {
            if (message instanceof ClientboundSystemChatPacket chat && chat.content().getString().contains(text)) {
                return true;
            }
        }
        return false;
    }

    private void check(String what, boolean ok) {
        ServerUtilityCommands.LOG.info("SUC SELFTEST {} {}", ok ? "ok  " : "FAIL", what);
        if (!ok) failures.add(what);
    }
}
