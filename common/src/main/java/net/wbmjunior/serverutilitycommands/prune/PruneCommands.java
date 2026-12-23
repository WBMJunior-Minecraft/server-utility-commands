package net.wbmjunior.serverutilitycommands.prune;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.DimensionArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.wbmjunior.serverutilitycommands.compat.Suggestions;
import net.wbmjunior.serverutilitycommands.config.Config;
import net.wbmjunior.serverutilitycommands.data.PruneArea;
import net.wbmjunior.serverutilitycommands.data.ServerDataStore;
import net.wbmjunior.serverutilitycommands.util.Args;
import net.wbmjunior.serverutilitycommands.util.Messages;
import net.wbmjunior.serverutilitycommands.util.Perms;

import java.io.IOException;
import java.nio.file.Path;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * /prune: World Prune's commands. Operators only by default (level 4).
 * scan and area are dry runs; confirm removes, after a backup; undo puts chunks back.
 */
public final class PruneCommands {
    private static final int MAX_AREA_CHUNKS = 1_000_000;
    static final int DEFAULT_HERE_RADIUS = 8;
    static final int MAX_HERE_RADIUS = 64;

    private static final SuggestionProvider<CommandSourceStack> BACKUPS = Suggestions.of((source, builder) -> {
        for (PruneBackups.Manifest manifest : PruneBackups.list(source.getServer())) {
            if (manifest.id.startsWith(builder.getRemaining())) builder.suggest(manifest.id);
        }
        return builder.buildFuture();
    });

    private static final SuggestionProvider<CommandSourceStack> AREAS = Suggestions.of((source, builder) -> {
        String typed = builder.getRemaining().toLowerCase(Locale.ROOT);
        for (String name : ServerDataStore.get().pruneAreas().keySet()) {
            if (name.startsWith(typed)) builder.suggest(name);
        }
        return builder.buildFuture();
    });

    private PruneCommands() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        LiteralArgumentBuilder<CommandSourceStack> prune = Commands.literal("prune").requires(Perms.require(Perms.PRUNE))
                .executes(PruneCommands::status)
                .then(Commands.literal("status").executes(PruneCommands::status))
                .then(Commands.literal("scan")
                        .executes(ctx -> scan(ctx, ctx.getSource().getLevel(), null))
                        .then(Commands.argument("world", DimensionArgument.dimension())
                                .executes(ctx -> scan(ctx, DimensionArgument.getDimension(ctx, "world"), null))
                                .then(Commands.argument("maxVisitSeconds", Args.integer(0, 31_536_000))
                                        .executes(ctx -> scan(ctx, DimensionArgument.getDimension(ctx, "world"),
                                                Args.getInteger(ctx, "maxVisitSeconds"))))))
                .then(Commands.literal("area")
                        .then(Commands.argument("world", DimensionArgument.dimension())
                                .then(Commands.argument("x1", Args.integer(-2_000_000, 2_000_000))
                                        .then(Commands.argument("z1", Args.integer(-2_000_000, 2_000_000))
                                                .then(Commands.argument("x2", Args.integer(-2_000_000, 2_000_000))
                                                        .then(Commands.argument("z2", Args.integer(-2_000_000, 2_000_000))
                                                                .executes(ctx -> area(ctx, false))
                                                                .then(Commands.literal("all").executes(ctx -> area(ctx, true)))))))))
                .then(Commands.literal("here")
                        .executes(ctx -> here(ctx, DEFAULT_HERE_RADIUS, false))
                        .then(Commands.literal("all").executes(ctx -> here(ctx, DEFAULT_HERE_RADIUS, true)))
                        .then(Commands.argument("radius", Args.integer(1, MAX_HERE_RADIUS))
                                .executes(ctx -> here(ctx, Args.getInteger(ctx, "radius"), false))
                                .then(Commands.literal("all").executes(ctx -> here(ctx, Args.getInteger(ctx, "radius"), true)))))
                .then(Commands.literal("show").executes(PruneCommands::show))
                .then(Commands.literal("outline").executes(PruneCommands::outline))
                .then(Commands.literal("confirm")
                        .executes(ctx -> confirm(ctx, false))
                        .then(Commands.literal("anyway").executes(ctx -> confirm(ctx, true))))
                .then(Commands.literal("cancel").executes(PruneCommands::cancel))
                .then(Commands.literal("undo")
                        .executes(ctx -> undo(ctx, null, false))
                        .then(Commands.argument("backup", Args.word()).suggests(BACKUPS)
                                .executes(ctx -> undo(ctx, Args.getWord(ctx, "backup"), false))
                                .then(Commands.literal("anyway").executes(ctx -> undo(ctx, Args.getWord(ctx, "backup"), true)))))
                .then(Commands.literal("backups")
                        .executes(PruneCommands::backups)
                        .then(Commands.literal("delete")
                                .then(Commands.argument("backup", Args.word()).suggests(BACKUPS)
                                        .executes(PruneCommands::deleteBackup))))
                .then(Commands.literal("protect")
                        .executes(PruneCommands::listAreas)
                        .then(Commands.literal("list").executes(PruneCommands::listAreas))
                        .then(Commands.literal("add")
                                .then(Commands.argument("place", Args.word()).suggests(AREAS)
                                        .executes(ctx -> addArea(ctx, Config.get().worldPrune.protectRadiusChunks))
                                        .then(Commands.argument("radius", Args.integer(0, 256))
                                                .executes(ctx -> addArea(ctx, Args.getInteger(ctx, "radius"))))))
                        .then(Commands.literal("remove")
                                .then(Commands.argument("place", Args.word()).suggests(AREAS)
                                        .executes(PruneCommands::removeArea))));
        dispatcher.register(prune);
    }

    private static boolean busy(CommandSourceStack source) {
        WorldPrune.Task task = WorldPrune.running();
        if (task == null) return false;
        source.sendFailure(Messages.error("World Prune is busy: %s. Check with /prune status.", task.describe()));
        return true;
    }

    private static int status(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        WorldPrune.Task task = WorldPrune.running();
        if (task != null) {
            source.sendSuccess(() -> Messages.info("%s.", task.describe()), false);
            return 1;
        }
        PrunePlan plan = WorldPrune.plan(WorldPrune.owner(source));
        if (plan != null && !expired(plan)) {
            source.sendSuccess(() -> Messages.info("Your plan for %s is waiting: /prune show, /prune confirm or /prune cancel.", plan.dimension()), false);
            return 1;
        }
        source.sendSuccess(() -> Messages.info("World Prune removes chunks players barely visited, so they generate fresh. "
                + "Start with /prune here for the chunks around you, or /prune scan for the whole world. Both are dry runs that change nothing. "
                + "/prune protect keeps places safe, and /admin has buttons for all of it."), false);
        return 1;
    }

    private static int scan(CommandContext<CommandSourceStack> ctx, ServerLevel level, Integer maxSeconds) {
        if (busy(ctx.getSource())) return 0;
        try {
            ScanTask.start(ctx.getSource(), level, null, maxSeconds);
        } catch (IllegalStateException e) {
            ctx.getSource().sendFailure(Messages.error("%s", e.getMessage()));
            return 0;
        }
        int seconds = maxSeconds != null ? maxSeconds : Config.get().worldPrune.maxVisitSeconds;
        ctx.getSource().sendSuccess(() -> Messages.info("Scanning %s for chunks visited under %s. This is a dry run; nothing changes yet.",
                WorldPrune.dimensionId(level), describeSeconds(seconds)), true);
        return 1;
    }

    private static int area(CommandContext<CommandSourceStack> ctx, boolean everything) throws CommandSyntaxException {
        if (busy(ctx.getSource())) return 0;
        ServerLevel level = DimensionArgument.getDimension(ctx, "world");
        int x1 = Args.getInteger(ctx, "x1");
        int z1 = Args.getInteger(ctx, "z1");
        int x2 = Args.getInteger(ctx, "x2");
        int z2 = Args.getInteger(ctx, "z2");
        PruneScanner.Area area = new PruneScanner.Area(Math.min(x1, x2), Math.min(z1, z2), Math.max(x1, x2), Math.max(z1, z2), everything);
        return startArea(ctx.getSource(), level, area, null);
    }

    /** /prune here: the chunks around the player, for admins without a map mod. */
    private static int here(CommandContext<CommandSourceStack> ctx, int radius, boolean everything) throws CommandSyntaxException {
        if (busy(ctx.getSource())) return 0;
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        int cx = player.blockPosition().getX() >> 4;
        int cz = player.blockPosition().getZ() >> 4;
        PruneScanner.Area area = new PruneScanner.Area(cx - radius, cz - radius, cx + radius, cz + radius, everything);
        return startArea(ctx.getSource(), (ServerLevel) player.level(), area, radius);
    }

    private static int startArea(CommandSourceStack source, ServerLevel level, PruneScanner.Area area, Integer radius) {
        boolean everything = area.everything();
        long chunks = (long) (area.maxX() - area.minX() + 1) * (area.maxZ() - area.minZ() + 1);
        if (chunks > MAX_AREA_CHUNKS) {
            source.sendFailure(Messages.error("That area is %s chunks. Pick at most %s, or use /prune scan for the whole world.",
                    WorldPrune.count(chunks), WorldPrune.count(MAX_AREA_CHUNKS)));
            return 0;
        }
        try {
            ScanTask.start(source, level, area, null);
        } catch (IllegalStateException e) {
            source.sendFailure(Messages.error("%s", e.getMessage()));
            return 0;
        }
        String which = everything ? ", every chunk however long it was visited" : "";
        if (radius != null) {
            source.sendSuccess(() -> Messages.info("Checking the chunks within %d of you%s. This is a dry run; nothing changes yet.",
                    radius, which), true);
        } else {
            source.sendSuccess(() -> Messages.info("Checking chunks %d, %d to %d, %d in %s%s. This is a dry run; nothing changes yet.",
                    area.minX(), area.minZ(), area.maxX(), area.maxZ(), WorldPrune.dimensionId(level), which), true);
        }
        return 1;
    }

    private static boolean expired(PrunePlan plan) {
        return WorldPrune.expired(plan);
    }

    private static PrunePlan ownPlan(CommandSourceStack source) {
        PrunePlan plan = WorldPrune.plan(WorldPrune.owner(source));
        if (plan == null) {
            source.sendFailure(Messages.error("You have no prune plan. Start one with /prune here or /prune scan."));
            return null;
        }
        if (expired(plan)) {
            WorldPrune.takePlan(plan.owner());
            source.sendFailure(Messages.error("Your plan is more than %d minutes old, so the world may have changed. Run /prune scan again.",
                    Config.get().worldPrune.planMinutes));
            return null;
        }
        return plan;
    }

    private static int show(CommandContext<CommandSourceStack> ctx) {
        PrunePlan plan = ownPlan(ctx.getSource());
        if (plan == null) return 0;
        WorldPrune.showPlan(ctx.getSource(), plan);
        ServerPlayer player = ctx.getSource().getPlayer();
        if (player != null) PruneOutline.start(ctx.getSource(), plan);
        return 1;
    }

    /** /prune outline: turns the red lines around the plan's chunks on or off. */
    private static int outline(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        if (PruneOutline.hide(player.getUUID())) {
            ctx.getSource().sendSuccess(() -> Messages.success("Outline off."), false);
            return 1;
        }
        PrunePlan plan = ownPlan(ctx.getSource());
        if (plan == null) return 0;
        if (plan.chunks().length == 0) {
            ctx.getSource().sendFailure(Messages.error("Your plan has no chunks to outline."));
            return 0;
        }
        PruneOutline.show(player, plan);
        if (PruneOutline.near(player, plan) == 0) {
            ctx.getSource().sendSuccess(() -> Messages.info("Outline on for %d minutes, but none of the plan's chunks are within %d chunks of you. "
                    + "Go closer to see the lines.", PruneOutline.SECONDS / 60, PruneOutline.NEAR_CHUNKS), false);
        } else {
            ctx.getSource().sendSuccess(() -> Messages.success("Red lines on the ground mark the chunks that would go, for %d minutes.",
                    PruneOutline.SECONDS / 60), false);
        }
        return 1;
    }

    private static int confirm(CommandContext<CommandSourceStack> ctx, boolean anyway) {
        CommandSourceStack source = ctx.getSource();
        if (busy(source)) return 0;
        PrunePlan plan = ownPlan(source);
        if (plan == null) return 0;
        if (plan.chunks().length == 0) {
            WorldPrune.takePlan(plan.owner());
            source.sendFailure(Messages.error("Your plan has no chunks to remove."));
            return 0;
        }
        int loaded = anyway ? 0 : WorldPrune.loadedNow(source.getServer(), plan);
        if (loaded > 0) {
            source.sendFailure(Messages.error("%s of the %s chunks %s still loaded, because a player is near or left in the last minute, so %s be skipped. "
                    + "Move away (for example with /spawn), wait a minute and confirm again, or remove the rest now.",
                    WorldPrune.count(loaded), WorldPrune.count(plan.chunks().length), loaded == 1 ? "is" : "are",
                    loaded == 1 ? "it would" : "they would"));
            source.sendSystemMessage(Component.empty()
                    .append(Messages.button("Confirm", "/prune confirm", ChatFormatting.GREEN))
                    .append(Component.literal(" "))
                    .append(Messages.button("Remove the rest", "/prune confirm anyway", ChatFormatting.GOLD))
                    .append(Component.literal(" "))
                    .append(Messages.button("Cancel", "/prune cancel", ChatFormatting.RED)));
            return 0;
        }
        WorldPrune.takePlan(plan.owner());
        String problem;
        try {
            problem = RemoveTask.start(source, plan);
        } catch (IllegalStateException e) {
            problem = e.getMessage();
        }
        if (problem != null) {
            source.sendFailure(Messages.error("%s. Nothing was removed.", problem));
            return 0;
        }
        return 1;
    }

    private static int cancel(CommandContext<CommandSourceStack> ctx) {
        if (WorldPrune.takePlan(WorldPrune.owner(ctx.getSource())) == null) {
            ctx.getSource().sendFailure(Messages.error("You have no prune plan to cancel."));
            return 0;
        }
        ctx.getSource().sendSuccess(() -> Messages.success("Prune plan cancelled. Nothing was changed."), false);
        return 1;
    }

    private static int undo(CommandContext<CommandSourceStack> ctx, String id, boolean anyway) {
        CommandSourceStack source = ctx.getSource();
        if (busy(source)) return 0;
        PruneBackups.Manifest manifest = null;
        if (id == null) {
            for (PruneBackups.Manifest candidate : PruneBackups.list(source.getServer())) {
                if ("done".equals(candidate.state) || "removing".equals(candidate.state)) {
                    manifest = candidate;
                    break;
                }
            }
            if (manifest == null) {
                source.sendFailure(Messages.error("There's no prune to undo. /prune backups lists them all."));
                return 0;
            }
        } else {
            manifest = PruneBackups.readManifest(PruneBackups.root(source.getServer()).resolve(cleanId(id)));
            if (manifest == null) {
                source.sendFailure(Messages.error("There's no backup called %s. /prune backups lists them.", id));
                return 0;
            }
        }
        String problem;
        try {
            problem = UndoTask.start(source, manifest, anyway);
        } catch (IllegalStateException e) {
            problem = e.getMessage();
        }
        if (problem != null) {
            source.sendFailure(Messages.error("%s.", problem));
            return 0;
        }
        return 1;
    }

    private static int backups(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        List<PruneBackups.Manifest> manifests = PruneBackups.list(source.getServer());
        if (manifests.isEmpty()) {
            source.sendSuccess(() -> Messages.info("No World Prune backups yet."), false);
            return 0;
        }
        SimpleDateFormat date = new SimpleDateFormat("MMM d, HH:mm", Locale.ROOT);
        source.sendSuccess(() -> Messages.info("World Prune backups, newest first:"), false);
        for (PruneBackups.Manifest manifest : manifests) {
            Path folder = PruneBackups.root(source.getServer()).resolve(manifest.id);
            String what = switch (manifest.state) {
                case "done", "removing" -> WorldPrune.count(manifest.removed.length) + " chunks removed, can be undone";
                case "undone" -> "put back";
                case "failed" -> "stopped before removing anything";
                default -> manifest.state;
            };
            Component line = Component.literal(manifest.id).withStyle(ChatFormatting.WHITE)
                    .append(Messages.info(" %s, %s, %s, %s ", manifest.dimension, date.format(new Date(manifest.createdAt)),
                            what, WorldPrune.size(PruneBackups.size(folder))))
                    .append(Messages.button("Delete", "/prune backups delete " + manifest.id, ChatFormatting.RED));
            source.sendSuccess(() -> line, false);
        }
        return manifests.size();
    }

    private static int deleteBackup(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        if (busy(source)) return 0;
        String id = cleanId(Args.getWord(ctx, "backup"));
        Path folder = PruneBackups.root(source.getServer()).resolve(id);
        PruneBackups.Manifest manifest = PruneBackups.readManifest(folder);
        if (manifest == null) {
            source.sendFailure(Messages.error("There's no backup called %s.", id));
            return 0;
        }
        try {
            PruneBackups.delete(folder);
        } catch (IOException e) {
            source.sendFailure(Messages.error("Couldn't delete backup %s: %s", id, e.getMessage()));
            return 0;
        }
        boolean couldUndo = "done".equals(manifest.state) || "removing".equals(manifest.state);
        source.sendSuccess(() -> Messages.success("Deleted backup %s.%s", id,
                couldUndo ? " Its prune can't be undone any more." : ""), true);
        return 1;
    }

    /** Backup ids are folder names; this keeps one from naming a folder elsewhere. */
    private static String cleanId(String id) {
        return id.replaceAll("[^0-9A-Za-z_-]", "");
    }

    private static int listAreas(CommandContext<CommandSourceStack> ctx) {
        Map<String, PruneArea> areas = ServerDataStore.get().pruneAreas();
        if (areas.isEmpty()) {
            ctx.getSource().sendSuccess(() -> Messages.info("No protected places yet. Stand somewhere and use /prune protect add <name> [radius]. "
                    + "Spawn, warps, homes and players' last places are always kept."), false);
            return 0;
        }
        ctx.getSource().sendSuccess(() -> Messages.info("Places World Prune always keeps:"), false);
        for (Map.Entry<String, PruneArea> entry : areas.entrySet()) {
            PruneArea area = entry.getValue();
            ctx.getSource().sendSuccess(() -> Messages.info("%s: %d, %d in %s, %d chunks around", entry.getKey(),
                    area.x(), area.z(), area.dimension(), area.radius()), false);
        }
        return areas.size();
    }

    private static int addArea(CommandContext<CommandSourceStack> ctx, int radius) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        String name = Args.getWord(ctx, "place").toLowerCase(Locale.ROOT);
        PruneArea area = new PruneArea(WorldPrune.dimensionId((ServerLevel) player.level()),
                (int) Math.floor(player.getX()), (int) Math.floor(player.getZ()), radius);
        boolean replaced = ServerDataStore.get().pruneAreas().put(name, area) != null;
        ServerDataStore.save();
        ctx.getSource().sendSuccess(() -> Messages.success("%s %s: World Prune keeps every chunk within %d of here.",
                replaced ? "Moved" : "Protected", name, radius), true);
        return 1;
    }

    private static int removeArea(CommandContext<CommandSourceStack> ctx) {
        String name = Args.getWord(ctx, "place").toLowerCase(Locale.ROOT);
        if (ServerDataStore.get().pruneAreas().remove(name) == null) {
            ctx.getSource().sendFailure(Messages.error("There's no protected place called %s.", name));
            return 0;
        }
        ServerDataStore.save();
        ctx.getSource().sendSuccess(() -> Messages.success("%s is no longer protected.", name), true);
        return 1;
    }

    private static String describeSeconds(int seconds) {
        if (seconds % 60 == 0 && seconds > 0) return (seconds / 60) + (seconds == 60 ? " minute" : " minutes");
        return seconds + (seconds == 1 ? " second" : " seconds");
    }
}
