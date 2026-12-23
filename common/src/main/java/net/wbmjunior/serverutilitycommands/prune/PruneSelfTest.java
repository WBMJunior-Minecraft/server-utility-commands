package net.wbmjunior.serverutilitycommands.prune;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.wbmjunior.serverutilitycommands.ServerUtilityCommands;
import net.wbmjunior.serverutilitycommands.data.PruneArea;
import net.wbmjunior.serverutilitycommands.data.ServerDataStore;

import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * Used only by the build server's self-test. Generates an 8 by 8 patch of chunks far from spawn, marks
 * a few as visited, holding a player's chest or protected, then runs a real scan, removal and undo on
 * the patch and checks each step: the right chunks are picked, the removed one regenerates fresh, the
 * backup holds it, and undo brings the original back.
 */
public final class PruneSelfTest {
    private static final int SIZE = 8;
    private static final int TIMEOUT_TICKS = 20 * 120;

    private enum Step { WAIT_UNLOAD, WAIT_FLUSH, SCAN, REMOVE, CHECK_REMOVED, WAIT_UNLOAD_AGAIN, UNDO, CHECK_UNDONE, WAIT_UNLOAD_ANYWAY, UNDO_ANYWAY, CHECK_ANYWAY, AREA_SCAN, WAIT_UNLOAD_PART, WAIT_FLUSH_PART, PART_LOADED, PART_SCAN, PART_REMOVE, DONE }

    private final MinecraftServer server;
    private final ServerLevel level;
    private final List<String> failures;
    private final CommandSourceStack source;
    private final PruneStorage storage;
    private final int x0;
    private final int z0;
    private Step step = Step.WAIT_UNLOAD;
    private CompletableFuture<?> waiting;
    private int ticks;
    /** A removed chunk that a player comes back to and builds on before the undo. */
    private long built = Long.MIN_VALUE;
    /** When the chunks around the test's loaded chunk have had time to load partway. */
    private int partLoadedAt;

    private PruneSelfTest(MinecraftServer server, List<String> failures) {
        this.server = server;
        this.level = server.overworld();
        this.failures = failures;
        this.source = server.createCommandSourceStack();
        this.storage = PruneStorage.of(level);
        this.x0 = 1250;
        this.z0 = 1250;
    }

    /** Builds the test patch. The test then moves forward with each call to tick. */
    public static PruneSelfTest start(MinecraftServer server, List<String> failures) {
        PruneSelfTest test = new PruneSelfTest(server, failures);
        test.build();
        test.checkRects();
        WorldPrune.addListener(test.maps);
        return test;
    }

    /** Stands in for a web map, to see that it's told when a plan appears and goes. */
    private final class FakeMap implements WorldPrune.PlanListener {
        int chunksShown = -1;
        boolean gone;

        @Override
        public void planShown(ServerLevel shownLevel, String owner, String ownerName, long[] chunks) {
            if ("server".equals(owner)) {
                chunksShown = chunks.length;
                gone = false;
            }
        }

        @Override
        public void planGone(String owner) {
            if ("server".equals(owner)) gone = true;
        }
    }

    private final FakeMap maps = new FakeMap();

    private void checkRects() {
        long[] chunks = new long[10];
        int n = 0;
        for (int x = 0; x < 3; x++) {
            for (int z = 0; z < 3; z++) chunks[n++] = ChunkKeys.pack(x - 1, z - 1);
        }
        chunks[n] = ChunkKeys.pack(10, -7);
        java.util.List<ChunkRects.Rect> rects = ChunkRects.merge(chunks);
        check("map areas join a 3 by 3 block into one shape", rects.size() == 2
                && rects.get(0).equals(new ChunkRects.Rect(-1, -1, 1, 1)) && rects.get(1).chunks() == 1);
    }

    private long key(int dx, int dz) {
        return ChunkKeys.pack(x0 + dx, z0 + dz);
    }

    private BlockPos builtMarker() {
        return new BlockPos(ChunkKeys.x(built) * 16 + 8, 250, ChunkKeys.z(built) * 16 + 8);
    }

    private BlockPos marker(int dx, int dz) {
        return new BlockPos((x0 + dx) * 16 + 8, 250, (z0 + dz) * 16 + 8);
    }

    // A: barely visited, should go. B: visited a long time. C: a player's chest. P: protected.
    private void build() {
        for (int dx = 0; dx < SIZE; dx++) {
            for (int dz = 0; dz < SIZE; dz++) level.getChunk(x0 + dx, z0 + dz);
        }
        level.setBlock(marker(2, 2), Blocks.DIAMOND_BLOCK.defaultBlockState(), 3);
        level.setBlock(marker(5, 2), Blocks.GOLD_BLOCK.defaultBlockState(), 3);
        level.setBlock(marker(1, 1), Blocks.LAPIS_BLOCK.defaultBlockState(), 3);
        LevelChunk visited = level.getChunk(x0 + 5, z0 + 2);
        visited.setInhabitedTime(20L * 60 * 60);
        level.setBlock(marker(2, 5), Blocks.CHEST.defaultBlockState(), 3);
        BlockEntity chest = level.getBlockEntity(marker(2, 5));
        if (chest instanceof Container container) {
            container.setItem(0, new ItemStack(Items.DIAMOND));
            chest.setChanged();
        } else {
            failures.add("prune: test chest wasn't placed");
        }
        BlockPos protectedPos = marker(5, 5);
        ServerDataStore.get().pruneAreas().put("selftest", new PruneArea("minecraft:overworld", protectedPos.getX(), protectedPos.getZ(), 0));
    }

    /** Moves the test forward. Returns true once it's finished, passed or not. */
    public boolean tick() {
        ticks++;
        if (ticks > TIMEOUT_TICKS) {
            failures.add("prune: timed out at step " + step);
            return finish();
        }
        try {
            return switch (step) {
                case WAIT_UNLOAD -> {
                    if (patchInUse()) yield false;
                    waiting = storage.flush();
                    next(Step.WAIT_FLUSH);
                    yield false;
                }
                case WAIT_FLUSH -> {
                    if (!waiting.isDone()) yield false;
                    ScanTask.start(source, level, new PruneScanner.Area(x0, z0, x0 + SIZE - 1, z0 + SIZE - 1, false), null);
                    next(Step.SCAN);
                    yield false;
                }
                case SCAN -> {
                    if (WorldPrune.running() != null) yield false;
                    PrunePlan plan = WorldPrune.plan("server");
                    if (plan == null) {
                        failures.add("prune: the scan made no plan");
                        yield finish();
                    }
                    if (!contains(plan, key(2, 2))) {
                        // This failed once on NeoForge and passed on the next run; say why it was kept next time.
                        ServerUtilityCommands.LOG.info("SUC SELFTEST prune plan when the barely visited chunk was kept: {}; "
                                + "that chunk loaded now: {}", plan, level.getChunkSource().getChunkNow(x0 + 2, z0 + 2) != null);
                    }
                    check("scan picks the barely visited chunk", contains(plan, key(2, 2)));
                    check("scan keeps the long-visited chunk", !contains(plan, key(5, 2)) && plan.keptVisited() > 0);
                    check("scan keeps the chunk with a player's chest", !contains(plan, key(2, 5)) && plan.keptItems() > 0);
                    check("scan keeps the protected chunk", !contains(plan, key(5, 5)) && plan.keptProtected() > 0);
                    check("scan keeps a buffer around kept chunks", !contains(plan, key(4, 2)) && plan.keptBuffer() > 0);
                    if (!failures.isEmpty()) yield finish();
                    WorldPrune.takePlan("server");
                    String problem = RemoveTask.start(source, plan);
                    if (problem != null) {
                        failures.add("prune: confirm refused: " + problem);
                        yield finish();
                    }
                    next(Step.REMOVE);
                    yield false;
                }
                case REMOVE -> {
                    if (WorldPrune.running() != null) yield false;
                    PruneBackups.Manifest manifest = newest();
                    check("removal finishes with a backup", manifest != null && "done".equals(manifest.state) && manifest.files > 0);
                    check("the backup lists the removed chunk", manifest != null && java.util.Arrays.stream(manifest.removed).anyMatch(k -> k == key(2, 2)));
                    if (manifest != null) {
                        for (long removedKey : manifest.removed) {
                            if (removedKey != key(2, 2)) {
                                built = removedKey;
                                break;
                            }
                        }
                    }
                    check("the prune removed a second chunk to build on", built != Long.MIN_VALUE);
                    waiting = storage.read(key(2, 2));
                    next(Step.CHECK_REMOVED);
                    yield false;
                }
                case CHECK_REMOVED -> {
                    if (!waiting.isDone()) yield false;
                    ChunkBackup after = (ChunkBackup) waiting.join();
                    check("the removed chunk is gone from the save", after.region() == null && after.entities() == null);
                    // Visiting it generates it fresh, without the marker block.
                    level.getChunk(x0 + 2, z0 + 2);
                    check("the removed chunk regenerates fresh", !level.getBlockState(marker(2, 2)).is(Blocks.DIAMOND_BLOCK));
                    check("kept chunks are untouched", level.getBlockState(marker(5, 2)).is(Blocks.GOLD_BLOCK));
                    // A player comes back to the other removed chunk, spends a while there and builds.
                    LevelChunk rebuilt = level.getChunk(ChunkKeys.x(built), ChunkKeys.z(built));
                    level.setBlock(builtMarker(), Blocks.EMERALD_BLOCK.defaultBlockState(), 3);
                    rebuilt.setInhabitedTime(20L * 60 * 5);
                    if (!failures.isEmpty()) yield finish();
                    next(Step.WAIT_UNLOAD_AGAIN);
                    yield false;
                }
                case WAIT_UNLOAD_AGAIN -> {
                    if (patchInUse()) yield false;
                    String problem = UndoTask.start(source, newest());
                    if (problem != null) {
                        failures.add("prune: undo refused: " + problem);
                        yield finish();
                    }
                    next(Step.UNDO);
                    yield false;
                }
                case UNDO -> {
                    if (WorldPrune.running() != null) yield false;
                    PruneBackups.Manifest manifest = newest();
                    check("undo puts back what it can and keeps the rebuilt chunk for later", manifest != null
                            && "done".equals(manifest.state) && manifest.restored > 0
                            && manifest.removed.length == 1 && manifest.removed[0] == built);
                    next(Step.CHECK_UNDONE);
                    yield false;
                }
                case CHECK_UNDONE -> {
                    level.getChunk(x0 + 2, z0 + 2);
                    check("undo brings the original chunk back", level.getBlockState(marker(2, 2)).is(Blocks.DIAMOND_BLOCK));
                    level.getChunk(ChunkKeys.x(built), ChunkKeys.z(built));
                    check("undo leaves a chunk players built on since the prune as it is",
                            level.getBlockState(builtMarker()).is(Blocks.EMERALD_BLOCK));
                    if (!failures.isEmpty()) yield finish();
                    next(Step.WAIT_UNLOAD_ANYWAY);
                    yield false;
                }
                case WAIT_UNLOAD_ANYWAY -> {
                    if (patchInUse()) yield false;
                    String problem = UndoTask.start(source, newest(), true);
                    if (problem != null) {
                        failures.add("prune: undo anyway refused: " + problem);
                        yield finish();
                    }
                    next(Step.UNDO_ANYWAY);
                    yield false;
                }
                case UNDO_ANYWAY -> {
                    if (WorldPrune.running() != null) yield false;
                    PruneBackups.Manifest manifest = newest();
                    check("undo anyway finishes the backup", manifest != null && "undone".equals(manifest.state));
                    next(Step.CHECK_ANYWAY);
                    yield false;
                }
                case CHECK_ANYWAY -> {
                    level.getChunk(ChunkKeys.x(built), ChunkKeys.z(built));
                    check("undo anyway puts the old land back over the new build", !level.getBlockState(builtMarker()).is(Blocks.EMERALD_BLOCK));
                    if (!failures.isEmpty()) yield finish();
                    // An area someone picked keeps chunks that are loaded right now in the plan; they're
                    // only skipped if still loaded at confirm. The chunk was just loaded above.
                    ScanTask.start(source, level, new PruneScanner.Area(x0 + 2, z0 + 2, x0 + 2, z0 + 2, true), null);
                    next(Step.AREA_SCAN);
                    yield false;
                }
                case AREA_SCAN -> {
                    if (WorldPrune.running() != null) yield false;
                    check("a web map is shown the plan", maps.chunksShown == 1 && !maps.gone);
                    PrunePlan plan = WorldPrune.takePlan("server");
                    check("a web map is told when the plan goes", maps.gone);
                    check("an area plan keeps a loaded chunk in it", plan != null && contains(plan, key(2, 2)));
                    level.getChunk(x0 + 2, z0 + 2);
                    check("confirm sees which planned chunks are loaded", plan != null && WorldPrune.loadedNow(server, plan) == 1);
                    if (!failures.isEmpty()) yield finish();
                    next(Step.WAIT_UNLOAD_PART);
                    yield false;
                }
                case WAIT_UNLOAD_PART -> {
                    if (patchInUse()) yield false;
                    waiting = storage.flush();
                    next(Step.WAIT_FLUSH_PART);
                    yield false;
                }
                case WAIT_FLUSH_PART -> {
                    if (!waiting.isDone()) yield false;
                    // Loads a chunk outside the patch for real. The patch's near edge is then in memory, but only
                    // partway: players and mobs can't be in it. Every player has a ring of these at the edge of
                    // what they can see.
                    level.setChunkForced(x0 - 4, z0 + 1, true);
                    partLoadedAt = ticks + 100;
                    next(Step.PART_LOADED);
                    yield false;
                }
                case PART_LOADED -> {
                    if (ticks < partLoadedAt || level.getChunkSource().getChunkNow(x0 - 4, z0 + 1) == null) yield false;
                    check("the test's edge chunk isn't fully loaded", level.getChunkSource().getChunkNow(x0 + 1, z0 + 1) == null);
                    check("a partly loaded chunk counts as in use", storage.inUse(key(1, 1)));
                    ScanTask.start(source, level, null, null);
                    next(Step.PART_SCAN);
                    yield false;
                }
                case PART_SCAN -> {
                    if (WorldPrune.running() != null) yield false;
                    PrunePlan plan = WorldPrune.takePlan("server");
                    check("a whole-world scan keeps a partly loaded chunk", plan != null && plan.keptLoaded() > 0 && !contains(plan, key(1, 1)));
                    // Even a plan that names it leaves it alone.
                    String problem = RemoveTask.start(source, new PrunePlan("server", WorldPrune.dimensionId(level), System.currentTimeMillis(),
                            new long[] {key(1, 1)}, true, 1, 0, 0, 0, 0, 0, 0, 0, 0));
                    if (problem != null) {
                        failures.add("prune: confirm refused: " + problem);
                        yield finish();
                    }
                    next(Step.PART_REMOVE);
                    yield false;
                }
                case PART_REMOVE -> {
                    if (WorldPrune.running() != null) yield false;
                    PruneBackups.Manifest manifest = newest();
                    check("confirm never removes a partly loaded chunk", manifest != null && manifest.removed.length == 0);
                    level.setChunkForced(x0 - 4, z0 + 1, false);
                    yield finish();
                }
                case DONE -> true;
            };
        } catch (RuntimeException e) {
            ServerUtilityCommands.LOG.error("World Prune self-test error", e);
            failures.add("prune: " + e);
            return finish();
        }
    }

    private void next(Step next) {
        step = next;
    }

    private boolean patchInUse() {
        for (int dx = -1; dx <= SIZE; dx++) {
            for (int dz = -1; dz <= SIZE; dz++) {
                if (storage.inUse(key(dx, dz))) return true;
            }
        }
        return false;
    }

    private static boolean contains(PrunePlan plan, long key) {
        for (long chunk : plan.chunks()) {
            if (chunk == key) return true;
        }
        return false;
    }

    private PruneBackups.Manifest newest() {
        List<PruneBackups.Manifest> manifests = PruneBackups.list(server);
        return manifests.isEmpty() ? null : manifests.getFirst();
    }

    private void check(String what, boolean ok) {
        ServerUtilityCommands.LOG.info("SUC SELFTEST {} {}", ok ? "ok  " : "FAIL", what);
        if (!ok) failures.add("prune: " + what);
    }

    private boolean finish() {
        ServerDataStore.get().pruneAreas().remove("selftest");
        step = Step.DONE;
        return true;
    }
}
