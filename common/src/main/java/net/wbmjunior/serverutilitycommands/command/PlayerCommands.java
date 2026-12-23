package net.wbmjunior.serverutilitycommands.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.MessageArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.levelgen.Heightmap;
import net.wbmjunior.serverutilitycommands.data.PlayerDataStore;
import net.wbmjunior.serverutilitycommands.group.Report;
import net.wbmjunior.serverutilitycommands.group.Targets;
import net.wbmjunior.serverutilitycommands.moderation.PlayerActions;
import net.wbmjunior.serverutilitycommands.player.Afk;
import net.wbmjunior.serverutilitycommands.player.Colors;
import net.wbmjunior.serverutilitycommands.player.DisplayNames;
import net.wbmjunior.serverutilitycommands.teleport.Teleports;
import net.wbmjunior.serverutilitycommands.util.Args;
import net.wbmjunior.serverutilitycommands.util.Durations;
import net.wbmjunior.serverutilitycommands.util.Messages;
import net.wbmjunior.serverutilitycommands.util.Perms;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Everyday player commands. /afk and /rtp are for everyone; /heal, /feed, /fly, /god, /nick and
 * /broadcast are for operators.
 */
public final class PlayerCommands {
    private static final Map<UUID, Long> LAST_RTP = new HashMap<>();

    private PlayerCommands() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("heal").requires(Perms.require(Perms.HEAL))
                .executes(ctx -> heal(ctx, List.of(ctx.getSource().getPlayerOrException()), null))
                .then(Targets.argument("players")
                        .executes(ctx -> {
                            Targets.Picked picked = Targets.online(ctx, "players");
                            return heal(ctx, picked.players(), picked);
                        })));
        dispatcher.register(Commands.literal("feed").requires(Perms.require(Perms.FEED))
                .executes(ctx -> feed(ctx, List.of(ctx.getSource().getPlayerOrException()), null))
                .then(Targets.argument("players")
                        .executes(ctx -> {
                            Targets.Picked picked = Targets.online(ctx, "players");
                            return feed(ctx, picked.players(), picked);
                        })));
        dispatcher.register(Commands.literal("fly").requires(Perms.require(Perms.FLY))
                .executes(ctx -> fly(ctx, List.of(ctx.getSource().getPlayerOrException()), null, null))
                .then(Targets.argument("players")
                        .executes(ctx -> fly(ctx, null, Targets.online(ctx, "players"), null))
                        .then(Commands.literal("on").executes(ctx -> fly(ctx, null, Targets.online(ctx, "players"), true)))
                        .then(Commands.literal("off").executes(ctx -> fly(ctx, null, Targets.online(ctx, "players"), false)))));
        dispatcher.register(Commands.literal("god").requires(Perms.require(Perms.GOD))
                .executes(ctx -> god(ctx, List.of(ctx.getSource().getPlayerOrException()), null, null))
                .then(Targets.argument("players")
                        .executes(ctx -> god(ctx, null, Targets.online(ctx, "players"), null))
                        .then(Commands.literal("on").executes(ctx -> god(ctx, null, Targets.online(ctx, "players"), true)))
                        .then(Commands.literal("off").executes(ctx -> god(ctx, null, Targets.online(ctx, "players"), false)))));

        dispatcher.register(Commands.literal("afk").requires(Perms.require(Perms.AFK)).executes(PlayerCommands::afk));

        dispatcher.register(Commands.literal("nick").requires(Perms.require(Perms.NICK))
                .then(Commands.literal("off").executes(ctx -> clearNick(ctx, ctx.getSource().getPlayerOrException())))
                .then(Commands.argument("nickname", Args.greedy())
                        .executes(ctx -> nick(ctx, ctx.getSource().getPlayerOrException(), Args.getWord(ctx, "nickname")))));
        dispatcher.register(Commands.literal("setnick").requires(Perms.require(Perms.NICK_OTHERS))
                .then(Commands.argument("player", EntityArgument.player())
                        .then(Commands.literal("off").executes(ctx -> clearNick(ctx, EntityArgument.getPlayer(ctx, "player"))))
                        .then(Commands.argument("nickname", Args.greedy())
                                .executes(ctx -> nick(ctx, EntityArgument.getPlayer(ctx, "player"), Args.getWord(ctx, "nickname"))))));

        dispatcher.register(Commands.literal("rtp").requires(Perms.require(Perms.RTP)).executes(PlayerCommands::rtp));
        dispatcher.register(Commands.literal("wild").requires(Perms.require(Perms.RTP)).executes(PlayerCommands::rtp));

        dispatcher.register(Commands.literal("broadcast").requires(Perms.require(Perms.BROADCAST))
                .then(Commands.argument("message", MessageArgument.message())
                        .executes(PlayerCommands::broadcast)));
    }

    private static String name(ServerPlayer player) {
        return player.getName().getString();
    }

    private static boolean self(CommandContext<CommandSourceStack> ctx, ServerPlayer player) {
        return ctx.getSource().getEntity() == player;
    }

    private static int heal(CommandContext<CommandSourceStack> ctx, List<ServerPlayer> players, Targets.Picked picked) {
        for (ServerPlayer player : players) {
            PlayerActions.heal(player);
            if (!self(ctx, player)) player.sendSystemMessage(Messages.success("You were healed"));
        }
        Report.done(ctx.getSource(), "Healed", names(players), "", picked);
        return players.size();
    }

    private static int feed(CommandContext<CommandSourceStack> ctx, List<ServerPlayer> players, Targets.Picked picked) {
        for (ServerPlayer player : players) {
            PlayerActions.feed(player);
            if (!self(ctx, player)) player.sendSystemMessage(Messages.success("You were fed"));
        }
        Report.done(ctx.getSource(), "Fed", names(players), "", picked);
        return players.size();
    }

    private static List<String> names(List<ServerPlayer> players) {
        List<String> names = new ArrayList<>();
        for (ServerPlayer player : players) names.add(name(player));
        return names;
    }

    /**
     * With no on or off, one player is toggled. A list is turned on, unless everyone in it already
     * has it, in which case it's turned off, so running the same command twice undoes it.
     */
    private static boolean pick(List<ServerPlayer> players, Boolean on, java.util.function.Predicate<ServerPlayer> has) {
        if (on != null) return on;
        for (ServerPlayer player : players) if (!has.test(player)) return true;
        return false;
    }

    private static int fly(CommandContext<CommandSourceStack> ctx, List<ServerPlayer> players, Targets.Picked picked, Boolean on) {
        if (players == null) players = picked.players();
        boolean fly = pick(players, on, p -> p.getAbilities().mayfly);
        for (ServerPlayer player : players) {
            PlayerActions.setFly(player, fly);
            if (!self(ctx, player)) player.sendSystemMessage(fly
                    ? Messages.success("You can fly now. Double-tap jump to take off")
                    : Messages.info("You can't fly anymore"));
        }
        Report.done(ctx.getSource(), fly ? "Flight on for" : "Flight off for", names(players), "", picked);
        return players.size();
    }

    private static int god(CommandContext<CommandSourceStack> ctx, List<ServerPlayer> players, Targets.Picked picked, Boolean on) {
        if (players == null) players = picked.players();
        boolean god = pick(players, on, p -> p.getAbilities().invulnerable);
        for (ServerPlayer player : players) {
            PlayerActions.setGod(player, god);
            if (!self(ctx, player)) player.sendSystemMessage(god
                    ? Messages.success("You can't be hurt now")
                    : Messages.info("You can be hurt again"));
        }
        Report.done(ctx.getSource(), god ? "God mode on for" : "God mode off for", names(players),
                "", picked);
        return players.size();
    }

    private static int afk(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        Afk.setAfk(player, !Afk.isAfk(player));
        return 1;
    }

    private static int nick(CommandContext<CommandSourceStack> ctx, ServerPlayer player, String nickname) {
        String text = nickname.trim();
        String plain = Colors.strip(text).trim();
        if (plain.isEmpty()) {
            ctx.getSource().sendFailure(Messages.error("A nickname needs at least one letter or number"));
            return 0;
        }
        int maxLength = net.wbmjunior.serverutilitycommands.config.Config.get().nicknames.maxLength;
        if (plain.length() > maxLength) {
            ctx.getSource().sendFailure(Messages.error("Nicknames can be up to %d characters long, not counting color codes",
                    maxLength));
            return 0;
        }
        PlayerDataStore.get(player.getUUID()).setNick(text);
        PlayerDataStore.save(player.getUUID());
        DisplayNames.refresh(player);
        Component shown = Colors.parse(text);
        ctx.getSource().sendSuccess(() -> Messages.success("%s's nickname is now ", name(player)).append(shown), true);
        return 1;
    }

    private static int clearNick(CommandContext<CommandSourceStack> ctx, ServerPlayer player) {
        PlayerDataStore.get(player.getUUID()).setNick(null);
        PlayerDataStore.save(player.getUUID());
        DisplayNames.refresh(player);
        ctx.getSource().sendSuccess(() -> Messages.success("Removed %s's nickname", name(player)), true);
        return 1;
    }

    private static int broadcast(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Component message = MessageArgument.getMessage(ctx, "message");
        Component line = Component.empty()
                .append(Component.literal(net.wbmjunior.serverutilitycommands.config.Config.get().messages.broadcastPrefix).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD))
                .append(Component.empty().withStyle(ChatFormatting.YELLOW).append(message));
        ctx.getSource().getServer().getPlayerList().broadcastSystemMessage(line, false);
        return 1;
    }

    private static int rtp(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        ServerLevel level = player.serverLevel();
        if (level.dimension() == Level.NETHER) {
            ctx.getSource().sendFailure(Messages.error("Random teleport doesn't work in the Nether"));
            return 0;
        }
        boolean noCooldown = Perms.has(player, Perms.RTP_NO_COOLDOWN);
        long cooldown = net.wbmjunior.serverutilitycommands.config.Config.get().rtpCooldownMillis();
        long now = System.currentTimeMillis();
        Long last = LAST_RTP.get(player.getUUID());
        if (!noCooldown && last != null && now - last < cooldown) {
            ctx.getSource().sendFailure(Messages.error("You can random teleport again in %s",
                    Durations.format(cooldown - (now - last))));
            return 0;
        }
        BlockPos spot = findSpot(level, level.getRandom());
        if (spot == null) {
            ctx.getSource().sendFailure(Messages.error("Couldn't find a safe spot. Try again"));
            return 0;
        }
        if (!Teleports.teleport(player, level, spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, player.getYRot(), player.getXRot())) {
            ctx.getSource().sendFailure(Messages.error("Couldn't teleport you"));
            return 0;
        }
        if (!noCooldown) LAST_RTP.put(player.getUUID(), now);
        ctx.getSource().sendSuccess(() -> Messages.success("Teleported you to %d, %d, %d. Use /back to return",
                spot.getX(), spot.getY(), spot.getZ()), false);
        return 1;
    }

    /** A dry, solid spot inside the world border, or null after a few tries. Loads the chunks it checks. */
    public static BlockPos findSpot(ServerLevel level, RandomSource random) {
        WorldBorder border = level.getWorldBorder();
        int radius = (int) Math.max(16, Math.min(net.wbmjunior.serverutilitycommands.config.Config.get().randomTeleport.maxRadius, border.getSize() / 2 - 16));
        for (int attempt = 0; attempt < 12; attempt++) {
            int x = (int) Math.floor(border.getCenterX()) + random.nextInt(radius * 2 + 1) - radius;
            int z = (int) Math.floor(border.getCenterZ()) + random.nextInt(radius * 2 + 1) - radius;
            if (!border.isWithinBounds(new BlockPos(x, 0, z))) continue;
            BlockPos feet = safeSpot(level, x, z);
            if (feet != null) return feet;
        }
        return null;
    }

    /** Where a player can stand at this column: on solid, dry ground with room to stand. Loads the chunk. */
    public static BlockPos safeSpot(ServerLevel level, int x, int z) {
        level.getChunk(x >> 4, z >> 4);
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        if (y <= level.getMinBuildHeight()) return null;
        BlockPos feet = new BlockPos(x, y, z);
        BlockState ground = level.getBlockState(feet.below());
        if (!ground.getFluidState().isEmpty() || ground.isAir()) return null;
        if (!roomFor(level, feet) || !roomFor(level, feet.above())) return null;
        return feet;
    }

    /**
     * Whether a player fits in this block: nothing solid, no water or lava, nothing that hurts or traps.
     * Grass, flowers and snow layers are fine; turning them down made /rtp fail in most land.
     */
    private static boolean roomFor(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.isAir()) return true;
        if (!state.getFluidState().isEmpty()) return false;
        if (!state.getCollisionShape(level, pos).isEmpty()) return false;
        return !state.is(net.minecraft.tags.BlockTags.FIRE) && !state.is(net.minecraft.world.level.block.Blocks.SWEET_BERRY_BUSH)
                && !state.is(net.minecraft.world.level.block.Blocks.POWDER_SNOW) && !state.is(net.minecraft.world.level.block.Blocks.COBWEB)
                && !state.is(net.minecraft.world.level.block.Blocks.WITHER_ROSE) && !state.is(net.minecraft.world.level.block.Blocks.NETHER_PORTAL)
                && !state.is(net.minecraft.world.level.block.Blocks.END_PORTAL);
    }

    public static void clear() {
        LAST_RTP.clear();
    }
}
