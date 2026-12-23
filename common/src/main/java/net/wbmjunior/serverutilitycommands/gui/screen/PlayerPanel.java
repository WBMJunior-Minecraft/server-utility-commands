package net.wbmjunior.serverutilitycommands.gui.screen;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.wbmjunior.serverutilitycommands.data.PlayerDataStore;
import net.wbmjunior.serverutilitycommands.gui.Gui;
import net.wbmjunior.serverutilitycommands.gui.Icon;
import net.wbmjunior.serverutilitycommands.moderation.Freeze;
import net.wbmjunior.serverutilitycommands.moderation.Mutes;
import net.wbmjunior.serverutilitycommands.moderation.PlayerActions;
import net.wbmjunior.serverutilitycommands.teleport.Teleports;
import net.wbmjunior.serverutilitycommands.util.Messages;
import net.wbmjunior.serverutilitycommands.util.Perms;

import java.util.UUID;

/** Everything an operator can do to one player, as buttons. */
public final class PlayerPanel extends Gui {
    public static final int HEAD = 4,
            TELEPORT = 10, BRING = 11, INVENTORY = 12, ENDER = 13, HEAL = 14, FEED = 15, GAME_MODE = 16,
            FLY = 19, GOD = 20, FREEZE = 21, MUTE = 23, WARN = 24, WARNINGS = 25,
            NICK = 29, KICK = 31, BAN = 33, BACK = 45;
    /** Left click mutes for 10 minutes, right click for an hour, shift-click with no end. */
    public static final long SHORT_MUTE = 10 * 60_000L, LONG_MUTE = 60 * 60_000L;

    private final UUID target;

    public PlayerPanel(ServerPlayer viewer, UUID target) {
        super(viewer, 6);
        this.target = target;
    }

    private ServerPlayer target() {
        return viewer.level().getServer().getPlayerList().getPlayer(target);
    }

    @Override
    protected Component title() {
        ServerPlayer player = target();
        return Component.literal(player == null ? "Player" : player.getName().getString());
    }

    @Override
    protected void draw() {
        set(BACK, Screens.back(), c -> show(new PlayerListGui(viewer, 0)));
        ServerPlayer player = target();
        if (player == null) {
            set(22, Icon.of(Items.BARRIER, "This player left the server").line("Use /whois to see their details"));
            return;
        }
        String name = player.getName().getString();
        boolean self = player == viewer;

        Icon head = Icon.head(player, Component.literal(name).withStyle(ChatFormatting.GOLD))
                .line("Health %.1f of %.1f, food %d".formatted(player.getHealth(), player.getMaxHealth(),
                        player.getFoodData().getFoodLevel()))
                .line("Game mode: " + player.gameMode.getGameModeForPlayer().getName())
                .line("At %d, %d, %d in %s".formatted(player.getBlockX(), player.getBlockY(), player.getBlockZ(),
                        player.level().dimension().location().getPath()))
                .line("Ping: " + player.connection.latency() + " ms")
                .line(PlayerActions.muteStatus(target))
                .line("Warnings: " + PlayerDataStore.get(target).warnings().size());
        String flags = PlayerActions.flags(player);
        if (!flags.isEmpty()) head.line(flags, ChatFormatting.RED);
        set(HEAD, head.blank().hint("Click for full details in chat"), c -> Screens.run(viewer, "whois " + name));

        // Buttons that act directly only show for viewers allowed to do the same by command.
        if (!self && Perms.isOp(viewer)) {
            set(TELEPORT, Icon.of(Items.ENDER_PEARL, "Teleport to " + name), c -> {
                if (Teleports.teleport(viewer, player)) viewer.sendSystemMessage(Messages.success("Teleported to %s", name));
            });
            set(BRING, Icon.of(Items.LEAD, "Bring " + name + " here"), c -> {
                if (Teleports.teleport(player, viewer)) viewer.sendSystemMessage(Messages.success("Brought %s to you", name));
            });
            set(INVENTORY, Icon.of(Items.CHEST, "Open inventory").line("You can take and add items"),
                    c -> Screens.run(viewer, "invsee " + name));
        }
        set(ENDER, Icon.of(Items.ENDER_CHEST, "Open ender chest"), c -> Screens.run(viewer, "endersee " + name));
        if (Perms.has(viewer, Perms.HEAL)) {
            set(HEAL, Icon.of(Items.GOLDEN_APPLE, "Heal").line("Full health, no fire, full air"), c -> {
                PlayerActions.heal(player);
                viewer.sendSystemMessage(Messages.success("Healed %s", name));
            });
        }
        if (Perms.has(viewer, Perms.FEED)) {
            set(FEED, Icon.of(Items.COOKED_BEEF, "Feed").line("Full hunger and saturation"), c -> {
                PlayerActions.feed(player);
                viewer.sendSystemMessage(Messages.success("Fed %s", name));
            });
        }
        GameType mode = player.gameMode.getGameModeForPlayer();
        GameType next = switch (mode) {
            case SURVIVAL -> GameType.CREATIVE;
            case CREATIVE -> GameType.ADVENTURE;
            case ADVENTURE -> GameType.SPECTATOR;
            default -> GameType.SURVIVAL;
        };
        set(GAME_MODE, Icon.of(Items.GRASS_BLOCK, "Game mode: " + mode.getName()).blank()
                .hint("Click to switch to " + next.getName()), c -> Screens.run(viewer, "gamemode " + next.getName() + " " + name));

        boolean flying = player.getAbilities().mayfly;
        if (Perms.has(viewer, Perms.FLY)) {
            set(FLY, Icon.of(Items.FEATHER, "Flight: " + (flying ? "on" : "off")).glow(flying).blank().hint("Click to turn it " + (flying ? "off" : "on")),
                    c -> viewer.sendSystemMessage(Messages.success("Flight %s for %s", PlayerActions.toggleFly(player) ? "on" : "off", name)));
        }
        boolean god = player.getAbilities().invulnerable;
        if (Perms.has(viewer, Perms.GOD)) {
            set(GOD, Icon.of(Items.TOTEM_OF_UNDYING, "God mode: " + (god ? "on" : "off")).glow(god).blank().hint("Click to turn it " + (god ? "off" : "on")),
                    c -> viewer.sendSystemMessage(Messages.success("God mode %s for %s", PlayerActions.toggleGod(player) ? "on" : "off", name)));
        }
        if (!self && Perms.has(viewer, Perms.FREEZE)) {
            boolean frozen = Freeze.isFrozen(player);
            set(FREEZE, Icon.of(Items.ICE, "Frozen: " + (frozen ? "yes" : "no")).glow(frozen).line("A frozen player can't move").blank()
                    .hint("Click to " + (frozen ? "unfreeze" : "freeze")), c -> PlayerActions.setFrozen(viewer.createCommandSourceStack(), player, !frozen));
        }

        if (!Perms.has(viewer, Perms.MUTE)) {
            // No mute button for viewers who can't mute.
        } else if (Mutes.isMuted(target)) {
            set(MUTE, Icon.of(Items.PAPER, "Unmute " + name).glow(true).line(PlayerActions.muteStatus(target)).blank()
                    .hint("Click to unmute"), c -> PlayerActions.unmute(viewer.createCommandSourceStack(), target, name, player));
        } else if (!self) {
            set(MUTE, Icon.of(Items.PAPER, "Mute " + name)
                    .line("Left click: 10 minutes").line("Right click: 1 hour").line("Shift-click: until unmuted").blank()
                    .hint("Use /mute to give a reason"), c -> {
                long length = c.shift() ? 0 : c.right() ? LONG_MUTE : SHORT_MUTE;
                PlayerActions.mute(viewer.createCommandSourceStack(), target, name, length, "", player);
            });
        }
        if (!self) {
            set(WARN, Icon.of(Items.GOLD_INGOT, "Warn " + name).blank().hint("Click to write the reason in chat"),
                    c -> Screens.suggest(viewer, "warn " + name, "/warn " + name + " "));
            set(KICK, Icon.of(Items.IRON_DOOR, "Kick " + name).blank().hint("Click to write the reason in chat"),
                    c -> Screens.suggest(viewer, "kick " + name, "/kick " + name + " "));
            set(BAN, Icon.of(Items.BARRIER, Component.literal("Ban " + name).withStyle(ChatFormatting.RED)).blank()
                    .hint("Click to write the reason in chat"), c -> Screens.suggest(viewer, "ban " + name, "/ban " + name + " "));
        }
        set(WARNINGS, Icon.of(Items.WRITABLE_BOOK, "See warnings")
                .line(PlayerDataStore.get(target).warnings().size() + " so far"), c -> {
            viewer.closeContainer();
            Screens.run(viewer, "warnings " + name);
        });
        set(NICK, Icon.of(Items.NAME_TAG, "Set nickname").blank().hint("Click to write it in chat"),
                c -> Screens.suggest(viewer, "set " + name + "'s nickname", "/setnick " + name + " "));
    }
}
