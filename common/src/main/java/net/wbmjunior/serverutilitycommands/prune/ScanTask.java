package net.wbmjunior.serverutilitycommands.prune;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.wbmjunior.serverutilitycommands.ServerUtilityCommands;
import net.wbmjunior.serverutilitycommands.config.Config;
import net.wbmjunior.serverutilitycommands.util.Messages;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

/** A dry run in progress. Reports progress every few seconds and shows the plan when it's done. */
final class ScanTask implements WorldPrune.Task {
    private final CommandSourceStack source;
    private final PruneScanner scanner;
    private final PruneStorage storage;
    private final boolean wholeWorld;
    private final CompletableFuture<PrunePlan> result;
    private int ticks;

    private ScanTask(CommandSourceStack source, PruneScanner scanner, PruneStorage storage, boolean wholeWorld) {
        this.source = source;
        this.scanner = scanner;
        this.storage = storage;
        this.wholeWorld = wholeWorld;
        this.result = CompletableFuture.supplyAsync(() -> {
            try {
                return scanner.run();
            } catch (Exception e) {
                throw new CompletionException(e);
            }
        }, WorldPrune.executor());
    }

    /** Starts a scan of a whole world, or of an area of chunks in it. Must run on the server thread. */
    static ScanTask start(CommandSourceStack source, ServerLevel level, PruneScanner.Area area, Integer maxSeconds) {
        Config.WorldPrune settings = Config.get().worldPrune;
        PruneStorage storage = PruneStorage.of(level);
        // A whole-world scan skips chunks in use now. An area someone picked keeps them in the plan:
        // they're removed only if nobody is near them when the plan is confirmed.
        UUID planner = area != null && source.getPlayer() != null ? source.getPlayer().getUUID() : null;
        LongSet keepLoaded = area != null ? new LongOpenHashSet(level.getForceLoadedChunks()) : WorldPrune.inUseSnapshot(storage);
        PruneScanner scanner = new PruneScanner(
                WorldPrune.owner(source),
                WorldPrune.dimensionId(level),
                WorldPrune.dimensionFolder(level).resolve("region"),
                storage.scanner(),
                Protection.build(level, settings.protectRadiusChunks, planner),
                keepLoaded,
                area,
                new PruneScanner.Settings(WorldPrune.maxInhabitedTicks(maxSeconds), settings.bufferChunks,
                        settings.keepChunksWithPlayerItems));
        ScanTask task = new ScanTask(source, scanner, storage, area == null);
        WorldPrune.start(task);
        return task;
    }

    @Override
    public boolean tick(MinecraftServer server) {
        ticks++;
        if (!result.isDone()) {
            if (ticks % 200 == 0 && scanner.total.get() > 0) {
                source.sendSystemMessage(Messages.info("World Prune: read %s of %s chunks...",
                        WorldPrune.count(scanner.scanned.get()), WorldPrune.count(scanner.total.get())));
            }
            return false;
        }
        try {
            PrunePlan plan = result.join();
            if (plan == null) return true;
            // The scan started from the chunks the game could list, which can leave out partly loaded ones.
            if (wholeWorld) plan = scanner.without(plan, storage::inUse);
            WorldPrune.putPlan(plan);
            ServerUtilityCommands.LOG.info("World Prune scan of {}: {} of {} chunks can go", plan.dimension(),
                    plan.chunks().length, plan.existing());
            WorldPrune.showPlan(source, plan);
            PruneOutline.start(source, plan);
            if (plan.chunks().length > 0) WorldPrune.announce(server, plan, source.getTextName());
        } catch (RuntimeException e) {
            Throwable cause = e instanceof CompletionException && e.getCause() != null ? e.getCause() : e;
            ServerUtilityCommands.LOG.error("World Prune scan failed", cause);
            source.sendSystemMessage(Messages.error("The scan failed: %s. Nothing was changed.", cause.getMessage()));
        }
        return true;
    }

    @Override
    public String describe() {
        return "Scanning %s: read %s of %s chunks".formatted(scanner.dimension(),
                WorldPrune.count(scanner.scanned.get()), WorldPrune.count(scanner.total.get()));
    }

    @Override
    public void cancel() {
        scanner.cancelled.set(true);
    }
}
