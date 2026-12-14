package net.wbmjunior.serverutilitycommands.gui.screen;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;
import net.wbmjunior.serverutilitycommands.config.Config;
import net.wbmjunior.serverutilitycommands.gui.Gui;
import net.wbmjunior.serverutilitycommands.gui.Icon;
import net.wbmjunior.serverutilitycommands.prune.WorldPrune;

/**
 * The World Prune page in /admin: everything /prune does, as buttons, for admins with no map mod.
 * Each button runs the matching command as the viewer, so permissions and messages stay the same.
 */
public final class WorldPruneGui extends Gui {
    public static final int STATUS = 4, RADIUS = 10, AROUND = 12, AROUND_ALL = 14, WHOLE_WORLD = 16;
    public static final int SHOW = 20, CONFIRM = 22, CANCEL = 24;
    public static final int UNDO = 28, BACKUPS = 30, PROTECT = 32, PROTECTED = 34, BACK = 36, CLOSE = 40;
    private static final int[] RADII = {4, 8, 16, 32};

    private int radius = 8;

    public WorldPruneGui(ServerPlayer viewer) {
        super(viewer, 5);
    }

    @Override
    protected Component title() {
        return Component.literal("World Prune");
    }

    @Override
    protected void draw() {
        WorldPrune.Task task = WorldPrune.running();
        WorldPrune.PlanSummary plan = WorldPrune.planSummary(viewer);
        int seconds = Config.get().worldPrune.maxVisitSeconds;

        Icon status = Icon.of(Items.FILLED_MAP, Component.literal("World Prune").withStyle(ChatFormatting.GOLD))
                .line("Removes chunks players barely visited,")
                .line("so they generate fresh. Every step starts")
                .line("as a dry run, makes a backup and can be undone.").blank();
        if (task != null) {
            status.line(task.describe(), ChatFormatting.YELLOW);
        } else if (plan != null) {
            status.line("Your plan: %s chunks can go in %s".formatted(WorldPrune.count(plan.chunks()), plan.dimension()), ChatFormatting.GREEN)
                    .line("About %s on disk, waiting %d more minutes".formatted(WorldPrune.size(plan.bytes()), plan.minutesLeft()));
        } else {
            status.line("Nothing running and no plan waiting.");
        }
        set(STATUS, status);

        set(RADIUS, Icon.of(Items.COMPASS, "Area: %d chunks around you".formatted(radius))
                .line("That's %d by %d blocks, centered on you.".formatted((radius * 2 + 1) * 16, (radius * 2 + 1) * 16)).blank()
                .hint("Click to change the size"), c -> radius = next(radius));
        set(AROUND, Icon.of(Items.GRASS_BLOCK, "Find barely visited chunks around you")
                .line("Plans to remove chunks in the area that")
                .line("players spent under %s in.".formatted(describe(seconds)))
                .line("Builds, homes and protected places stay.").blank()
                .hint("Click for a dry run"), c -> runClosed("prune here " + radius));
        set(AROUND_ALL, Icon.of(Items.TNT, "Find every chunk around you")
                .line("Plans to remove the whole area, however")
                .line("long players spent there. Homes, warps")
                .line("and protected places still stay.").blank()
                .hint("Click for a dry run"), c -> runClosed("prune here " + radius + " all"));
        set(WHOLE_WORLD, Icon.of(Items.ENDER_EYE, "Scan this whole world")
                .line("Plans to remove barely visited chunks")
                .line("everywhere in " + dimension() + ".").blank()
                .hint("Click for a dry run"), c -> runClosed("prune scan"));

        if (plan != null) {
            boolean outline = WorldPrune.outlineShowing(viewer);
            set(SHOW, Icon.of(Items.SPYGLASS, "Show the plan again")
                    .line("Lists what goes and what stays, and")
                    .line("draws red lines on the ground around")
                    .line("the chunks that would go.").blank()
                    .hint(outline ? "The lines are showing now" : "Click to show it"), c -> runClosed("prune show"));
            set(CONFIRM, Icon.of(Items.EMERALD_BLOCK, Component.literal("Remove %s chunks".formatted(WorldPrune.count(plan.chunks())))
                            .withStyle(ChatFormatting.GREEN))
                    .line("A backup is made first, and Undo")
                    .line("below puts the chunks back.").blank()
                    .hint("Click to confirm"), c -> runClosed("prune confirm"));
            set(CANCEL, Icon.of(Items.REDSTONE_BLOCK, Component.literal("Cancel the plan").withStyle(ChatFormatting.RED))
                    .line("Nothing has changed yet."), c -> Screens.run(viewer, "prune cancel"));
        }

        set(UNDO, Icon.of(Items.RECOVERY_COMPASS, "Undo the last prune")
                .line("Puts the removed chunks back from")
                .line("their backup.").blank()
                .hint("Click to undo"), c -> runClosed("prune undo"));
        set(BACKUPS, Icon.of(Items.CHEST, "Backups")
                .line("Lists each prune's backup, with its size")
                .line("and a button to delete it.").blank()
                .hint("Click to list them in chat"), c -> runClosed("prune backups"));
        set(PROTECT, Icon.of(Items.SHIELD, "Protect this place")
                .line("World Prune always keeps the chunks")
                .line("around where you stand.").blank()
                .hint("Click to name it in chat"), c -> Screens.suggest(viewer, "name this protected place", "/prune protect add "));
        set(PROTECTED, Icon.of(Items.WRITABLE_BOOK, "Protected places")
                .line("Spawn, warps, homes and players' last")
                .line("places are always kept too.").blank()
                .hint("Click to list them in chat"), c -> runClosed("prune protect list"));

        set(BACK, Screens.back(), c -> show(new AdminHome(viewer)));
        set(CLOSE, Icon.of(Items.BARRIER, "Close"), c -> close());
    }

    /** Runs a command whose answer comes in chat, closing the menu so it can be read. */
    private void runClosed(String command) {
        close();
        Screens.run(viewer, command);
    }

    private String dimension() {
        return ((ServerLevel) viewer.level()).dimension().identifier().toString();
    }

    private static int next(int radius) {
        for (int i = 0; i < RADII.length; i++) {
            if (RADII[i] == radius) return RADII[(i + 1) % RADII.length];
        }
        return RADII[0];
    }

    private static String describe(int seconds) {
        if (seconds % 60 == 0 && seconds > 0) return (seconds / 60) + (seconds == 60 ? " minute" : " minutes");
        return seconds + (seconds == 1 ? " second" : " seconds");
    }
}
