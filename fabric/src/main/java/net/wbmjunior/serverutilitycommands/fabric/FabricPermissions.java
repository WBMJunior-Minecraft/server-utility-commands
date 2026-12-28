package net.wbmjunior.serverutilitycommands.fabric;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.wbmjunior.serverutilitycommands.ServerUtilityCommands;
import net.wbmjunior.serverutilitycommands.util.Perms;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * Asks fabric-permissions-api, which LuckPerms and other permissions mods answer through. It's looked up
 * by name, so the mod runs fine without it. Permissions.check(Entity, String, boolean) is used, since that one
 * has kept the same shape across versions, and its by-id twin for players who are still joining.
 */
final class FabricPermissions implements Perms.Bridge {
    private static final String MOD_ID = "fabric-permissions-api-v0";
    /** How long joining waits for a permissions mod that has to look a player up first, in milliseconds. */
    private static final long LOOK_UP_MILLIS = 1000;

    private final MethodHandle check;
    /** Permissions.check(UUID, String, boolean), or null in old versions of the API that don't have it. */
    private final MethodHandle checkById;

    private FabricPermissions(MethodHandle check, MethodHandle checkById) {
        this.check = check;
        this.checkById = checkById;
    }

    static Perms.Bridge find() {
        if (!FabricLoader.getInstance().isModLoaded(MOD_ID)) return null;
        try {
            Class<?> permissions = Class.forName("me.lucko.fabric.api.permissions.v0.Permissions");
            MethodHandle check = MethodHandles.publicLookup().findStatic(permissions, "check",
                    MethodType.methodType(boolean.class, Entity.class, String.class, boolean.class));
            MethodHandle checkById = null;
            try {
                checkById = MethodHandles.publicLookup().findStatic(permissions, "check",
                        MethodType.methodType(CompletableFuture.class, UUID.class, String.class, boolean.class));
            } catch (NoSuchMethodException e) {
                ServerUtilityCommands.LOG.info("This fabric-permissions-api can't look players up by id, so while someone joins their op level decides");
            }
            ServerUtilityCommands.LOG.info("Using fabric-permissions-api for permission nodes");
            return new FabricPermissions(check, checkById);
        } catch (ReflectiveOperationException | LinkageError e) {
            ServerUtilityCommands.LOG.warn("fabric-permissions-api is installed but couldn't be used, so op levels decide", e);
            return null;
        }
    }

    @Override
    public boolean check(ServerPlayer player, Perms.Node node, boolean fallback) {
        try {
            return (boolean) check.invokeExact((Entity) player, node.fullName(), fallback);
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable t) {
            throw new IllegalStateException(t);
        }
    }

    /**
     * LuckPerms only answers for a player object once the game has made their connection, which is after the
     * join message and maintenance mode are decided. It has their settings by then, so ask by id.
     */
    @Override
    @SuppressWarnings("unchecked")
    public boolean checkJoining(ServerPlayer player, Perms.Node node, boolean fallback) {
        if (checkById == null) return check(player, node, fallback);
        try {
            return ((CompletableFuture<Boolean>) checkById.invoke(player.getUUID(), node.fullName(), fallback))
                    .get(LOOK_UP_MILLIS, TimeUnit.MILLISECONDS);
        } catch (Throwable t) {
            if (t instanceof InterruptedException) Thread.currentThread().interrupt();
            ServerUtilityCommands.LOG.warn("The permissions mod didn't say whether {} has {}, so their op level decides",
                    player.getName().getString(), node.fullName(), t);
            return fallback;
        }
    }
}
