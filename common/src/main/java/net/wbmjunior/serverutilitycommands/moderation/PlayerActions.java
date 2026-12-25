package net.wbmjunior.serverutilitycommands.moderation;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerPlayer;
import net.wbmjunior.serverutilitycommands.data.Mute;
import net.wbmjunior.serverutilitycommands.data.PlayerData;
import net.wbmjunior.serverutilitycommands.data.PlayerDataStore;
import net.wbmjunior.serverutilitycommands.data.Warning;
import net.wbmjunior.serverutilitycommands.player.Afk;
import net.wbmjunior.serverutilitycommands.util.Durations;
import net.wbmjunior.serverutilitycommands.util.Messages;

import java.util.UUID;

/**
 * Player management steps shared by the commands and the /admin menus, so both behave the same way
 * and tell the same people.
 */
public final class PlayerActions {
    private PlayerActions() {}

    /** Who did something, for records and messages. */
    public static String actor(CommandSourceStack source) {
        return source.getTextName();
    }

    /**
     * @param millis how long, or 0 for no end
     * @param target the player if they're online, so they can be told
     */
    public static Mute mute(CommandSourceStack source, UUID id, String name, long millis, String reason, ServerPlayer target) {
        return mute(source, id, name, millis, reason, target, true);
    }

    /** @param report whether to tell the source; lists of players get one summary line instead */
    public static Mute mute(CommandSourceStack source, UUID id, String name, long millis, String reason, ServerPlayer target,
                            boolean report) {
        long now = System.currentTimeMillis();
        Mute mute = new Mute(name, now, millis <= 0 ? 0 : now + millis, reason == null ? "" : reason, actor(source));
        Mutes.mute(id, mute);
        if (target != null) target.sendSystemMessage(Messages.error(Mutes.describeForPlayer(mute)));
        String why = mute.reason().isBlank() ? "" : " (" + mute.reason() + ")";
        if (report) source.sendSuccess(() -> Messages.success("Muted %s %s%s", name, Mutes.describeLength(mute), why), true);
        return mute;
    }

    public static boolean unmute(CommandSourceStack source, UUID id, String name, ServerPlayer target) {
        return unmute(source, id, name, target, true);
    }

    public static boolean unmute(CommandSourceStack source, UUID id, String name, ServerPlayer target, boolean report) {
        if (!Mutes.unmute(id)) {
            if (report) source.sendFailure(Messages.error("%s isn't muted", name));
            return false;
        }
        if (target != null) target.sendSystemMessage(Messages.success("You can chat again"));
        if (report) source.sendSuccess(() -> Messages.success("Unmuted %s", name), true);
        return true;
    }

    public static void warn(CommandSourceStack source, UUID id, String name, String reason, ServerPlayer target) {
        warn(source, id, name, reason, target, true);
    }

    public static void warn(CommandSourceStack source, UUID id, String name, String reason, ServerPlayer target, boolean report) {
        PlayerData data = PlayerDataStore.get(id);
        data.warnings().add(new Warning(System.currentTimeMillis(), reason, actor(source)));
        PlayerDataStore.save(id);
        int count = data.warnings().size();
        if (target != null) target.sendSystemMessage(Messages.error("You were warned: %s", reason));
        if (report) source.sendSuccess(() -> Messages.success("Warned %s (%d warning%s in total)", name, count, count == 1 ? "" : "s"), true);
    }

    public static void setFrozen(CommandSourceStack source, ServerPlayer target, boolean frozen) {
        setFrozen(source, target, frozen, true);
    }

    public static void setFrozen(CommandSourceStack source, ServerPlayer target, boolean frozen, boolean report) {
        Freeze.setFrozen(target, frozen);
        target.sendSystemMessage(frozen
                ? Messages.error("An operator froze you. You can't move until they unfreeze you")
                : Messages.success("You can move again"));
        if (report) source.sendSuccess(() -> Messages.success(frozen ? "Froze %s" : "Unfroze %s", target.getName().getString()), true);
    }

    public static void heal(ServerPlayer target) {
        target.setHealth(target.getMaxHealth());
        target.clearFire();
        target.setAirSupply(target.getMaxAirSupply());
    }

    public static void feed(ServerPlayer target) {
        target.getFoodData().setFoodLevel(20);
        target.getFoodData().setSaturation(20f);
    }

    /** @return whether the player can now fly */
    public static boolean toggleFly(ServerPlayer target) {
        return setFly(target, !target.getAbilities().mayfly);
    }

    /**
     * Turns flight on or off. It's remembered, so it stays through deaths, relogs and game mode changes
     * until it's turned off again. Turning it off leaves the flight that creative and spectator mode give.
     */
    public static boolean setFly(ServerPlayer target, boolean fly) {
        PlayerData data = PlayerDataStore.get(target.getUUID());
        data.setFlight(fly);
        PlayerDataStore.save(target.getUUID());
        var abilities = target.getAbilities();
        abilities.mayfly = fly || modeGivesFlight(target);
        if (!abilities.mayfly) abilities.flying = false;
        target.onUpdateAbilities();
        return fly;
    }

    /** @return whether the player is now invulnerable */
    public static boolean toggleGod(ServerPlayer target) {
        return setGod(target, !target.getAbilities().invulnerable);
    }

    /** Turns god mode on or off. Like flight, it's remembered until it's turned off. */
    public static boolean setGod(ServerPlayer target, boolean god) {
        PlayerData data = PlayerDataStore.get(target.getUUID());
        data.setGod(god);
        PlayerDataStore.save(target.getUUID());
        target.getAbilities().invulnerable = god || modeGivesGod(target);
        target.onUpdateAbilities();
        return god;
    }

    /**
     * Gives back flight and god mode that were turned on with /fly and /god, after the game reset them: on
     * respawning, logging in and changing game mode. It only ever adds, so it can't take away flight another
     * mod or the game mode gave.
     */
    public static void restoreToggles(ServerPlayer player) {
        if (!PlayerDataStore.isOpen()) return;
        PlayerData data = PlayerDataStore.get(player.getUUID());
        var abilities = player.getAbilities();
        boolean changed = false;
        if (data.flight() && !abilities.mayfly) {
            abilities.mayfly = true;
            changed = true;
        }
        if (data.god() && !abilities.invulnerable) {
            abilities.invulnerable = true;
            changed = true;
        }
        if (changed) player.onUpdateAbilities();
    }

    /**
     * Lets someone who may fly fly on when they're in the air, after something stopped them there: logging back in,
     * a new game mode or being unfrozen. Otherwise they'd drop from wherever they were.
     */
    public static void keepInTheAir(ServerPlayer player) {
        var abilities = player.getAbilities();
        if (!abilities.mayfly || abilities.flying || player.onGround() || player.isPassenger()) return;
        var level = player.level();
        if (!level.getFluidState(player.blockPosition()).isEmpty()) return;
        // Someone a step above the ground, mid-jump or on stairs, just lands.
        if (!level.noCollision(player, player.getBoundingBox().expandTowards(0, -2, 0))) return;
        abilities.flying = true;
        player.onUpdateAbilities();
    }

    /** Gives back /fly and /god and tells the client again, even if the server already had them right. */
    public static void resendToggles(ServerPlayer player) {
        if (player == null || !PlayerDataStore.isOpen()) return;
        restoreToggles(player);
        PlayerData data = PlayerDataStore.get(player.getUUID());
        if (data.flight() || data.god()) player.onUpdateAbilities();
    }

    private static boolean modeGivesFlight(ServerPlayer player) {
        return player.isCreative() || player.isSpectator();
    }

    private static boolean modeGivesGod(ServerPlayer player) {
        return player.isCreative() || player.isSpectator();
    }

    /** One line for menus and /whois, like "Muted for 9m (spam)". */
    public static String muteStatus(UUID id) {
        Mute mute = Mutes.get(id);
        if (mute == null) return "Not muted";
        String length = mute.permanent() ? "Muted with no end" : "Muted for " + Durations.format(mute.until() - System.currentTimeMillis());
        return mute.reason().isBlank() ? length : length + " (" + mute.reason() + ")";
    }

    public static String flags(ServerPlayer player) {
        StringBuilder out = new StringBuilder();
        if (Mutes.isMuted(player.getUUID())) out.append("Muted, ");
        if (Freeze.isFrozen(player)) out.append("Frozen, ");
        if (Vanish.isVanished(player)) out.append("Vanished, ");
        if (Afk.isAfk(player)) out.append("AFK, ");
        if (Pvp.isOff(player)) out.append("PvP off, ");
        if (player.getAbilities().invulnerable && !player.isCreative() && !player.isSpectator()) out.append("God mode, ");
        return out.isEmpty() ? "" : out.substring(0, out.length() - 2);
    }
}
