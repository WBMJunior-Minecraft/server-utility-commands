package net.wbmjunior.serverutilitycommands.gui.screen;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;
import net.wbmjunior.serverutilitycommands.config.Config;
import net.wbmjunior.serverutilitycommands.data.MaintenanceState;
import net.wbmjunior.serverutilitycommands.gui.Gui;
import net.wbmjunior.serverutilitycommands.gui.Icon;
import net.wbmjunior.serverutilitycommands.server.Maintenance;
import net.wbmjunior.serverutilitycommands.server.Restarts;
import net.wbmjunior.serverutilitycommands.util.Perms;

/**
 * The restarts and maintenance page in /admin. Each button runs the matching command as the viewer,
 * so permissions and messages stay the same as typing it.
 */
public final class ServerControlGui extends Gui {
    public static final int STATUS = 4;
    public static final int RESTART_1 = 10, RESTART_5 = 11, RESTART_15 = 12, RESTART_TYPED = 13, CANCEL = 14;
    public static final int MAINTENANCE = 16, MAINTENANCE_MESSAGE = 25, ALLOW = 33, ALLOWED = 34;
    public static final int BACK = 36, CLOSE = 40;

    public ServerControlGui(ServerPlayer viewer) {
        super(viewer, 5);
    }

    @Override
    protected Component title() {
        return Component.literal("Restarts and maintenance");
    }

    @Override
    protected void draw() {
        boolean restarts = Perms.has(viewer, Perms.RESTART);
        boolean maintenance = Perms.has(viewer, Perms.MAINTENANCE);
        Restarts.Next next = Restarts.next();
        MaintenanceState state = Maintenance.state();

        boolean available = Restarts.available();
        Icon status = Icon.of(Items.CLOCK, Component.literal(available ? "Restarts and maintenance" : "Maintenance").withStyle(ChatFormatting.GOLD));
        Config.Restarts settings = Config.get().restarts;
        if (available) {
            status.line(next == null ? "No restart is coming" : next.describe(), next == null ? ChatFormatting.GRAY : ChatFormatting.YELLOW);
            if (!settings.dailyAt.isEmpty()) status.line("Every day at " + String.join(", ", settings.dailyAt));
            if (settings.everyHours > 0) status.line("After every " + settings.everyHours + " hours up");
            if (settings.dailyAt.isEmpty() && settings.everyHours == 0) status.line("No regular restarts set in the config");
        }
        status.blank().line(state.on ? "Maintenance mode is on" : "Maintenance mode is off", state.on ? ChatFormatting.RED : ChatFormatting.GREEN);
        set(STATUS, status);

        if (restarts && !available) {
            set(RESTART_TYPED, Icon.of(Items.PAPER, Component.literal("Restarts are off").withStyle(ChatFormatting.GRAY))
                    .line("Nothing would start the server again")
                    .line("after it stops, so restarting would")
                    .line("just leave it off.").blank()
                    .line("To turn them on, start the server with")
                    .line("the start script from the README, or set")
                    .line("restarts.hostStartsServerAgain in the")
                    .line("config if your host restarts it."));
        }
        if (restarts && available) {
            restartButton(RESTART_1, 1, Items.REDSTONE_TORCH);
            restartButton(RESTART_5, 5, Items.REPEATER);
            restartButton(RESTART_15, 15, Items.COMPARATOR);
            set(RESTART_TYPED, Icon.of(Items.WRITABLE_BOOK, "Restart at another time")
                    .line("Like 30s, 2h or 45m.").blank()
                    .hint("Click to type it in chat"), c -> Screens.suggest(viewer, "choose when to restart", "/restart in "));
            if (next != null) {
                set(CANCEL, Icon.of(Items.REDSTONE_BLOCK, Component.literal("Cancel the restart").withStyle(ChatFormatting.RED))
                        .line(next.reason() == Restarts.Reason.ASKED ? "Calls off this restart." : "Skips this scheduled restart;")
                        .line(next.reason() == Restarts.Reason.ASKED ? "Players who were warned are told." : "the next one still happens.").blank()
                        .hint("Click to cancel"), c -> Screens.run(viewer, "restart cancel"));
            }
        }

        if (maintenance) {
            if (state.on) {
                set(MAINTENANCE, Icon.of(Items.EMERALD_BLOCK, Component.literal("Turn maintenance off").withStyle(ChatFormatting.GREEN))
                        .line("Players see: " + Maintenance.reason())
                        .line("Everyone can join again once it's off.").blank()
                        .hint("Click to turn off").glow(true), c -> Screens.run(viewer, "maintenance off"));
            } else {
                set(MAINTENANCE, Icon.of(Items.IRON_BARS, Component.literal("Turn maintenance on").withStyle(ChatFormatting.GOLD))
                        .line("Only staff and the allow list can join.")
                        .line("Everyone else online is sent home with:")
                        .line(Config.get().maintenance.defaultReason, ChatFormatting.GRAY).blank()
                        .hint("Click to turn on"), c -> Screens.run(viewer, "maintenance on"));
            }
            set(MAINTENANCE_MESSAGE, Icon.of(Items.OAK_SIGN, state.on ? "Change the message" : "Turn on with your own message")
                    .line("The message players see when they")
                    .line("can't join, like when you'll be back.").blank()
                    .hint("Click to write it in chat"), c -> Screens.suggest(viewer, "write the maintenance message", "/maintenance on "));
            set(ALLOW, Icon.of(Items.NAME_TAG, "Let a player in during maintenance")
                    .line("For a builder or tester who isn't staff.").blank()
                    .hint("Click to name them in chat"), c -> Screens.suggest(viewer, "name a player to let in", "/maintenance allow "));
            int allowed = state.allowed().size();
            set(ALLOWED, Icon.of(Items.BOOK, "Allow list")
                    .line(allowed == 0 ? "Nobody yet; staff can always join" : allowed == 1 ? "1 player" : allowed + " players").blank()
                    .hint("Click to list them in chat"), c -> {
                close();
                Screens.run(viewer, "maintenance allowed");
            });
        }

        set(BACK, Screens.back(), c -> show(new AdminHome(viewer)));
        set(CLOSE, Icon.of(Items.BARRIER, "Close"), c -> close());
    }

    private void restartButton(int slot, int minutes, net.minecraft.world.item.Item item) {
        String label = minutes == 1 ? "1 minute" : minutes + " minutes";
        set(slot, Icon.of(item, "Restart in " + label)
                .line("Everyone is warned in chat and sees")
                .line("a countdown at the end. You can cancel.").blank()
                .hint("Click to start the countdown"), c -> Screens.run(viewer, "restart in " + minutes + "m"));
    }
}
