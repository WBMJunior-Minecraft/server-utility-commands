package net.wbmjunior.serverutilitycommands.neoforge;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.server.permission.PermissionAPI;
import net.neoforged.neoforge.server.permission.events.PermissionGatherEvent;
import net.neoforged.neoforge.server.permission.handler.DefaultPermissionHandler;
import net.neoforged.neoforge.server.permission.nodes.PermissionNode;
import net.neoforged.neoforge.server.permission.nodes.PermissionTypes;
import net.wbmjunior.serverutilitycommands.ServerUtilityCommands;
import net.wbmjunior.serverutilitycommands.util.Perms;

import java.util.HashMap;
import java.util.Map;

/**
 * Registers every node with NeoForge's permission API, which LuckPerms and other permissions mods answer
 * through. Without one, NeoForge's default handler uses each node's resolver, which is the op level from
 * the config file.
 */
final class NeoForgePermissions implements Perms.Bridge {
    private final Map<Perms.Node, PermissionNode<Boolean>> nodes = new HashMap<>();

    /** The player {@link #checkJoining} is asking about, for the resolver, which isn't given a player then. */
    private ServerPlayer joining;

    NeoForgePermissions() {
        for (Perms.Node node : Perms.all()) {
            PermissionNode<Boolean> permission = new PermissionNode<>(ServerUtilityCommands.MOD_ID, "command." + node.name(),
                    PermissionTypes.BOOLEAN, (player, uuid, context) -> {
                        ServerPlayer asked = player != null ? player : joining;
                        return asked != null && asked.getUUID().equals(uuid) && Perms.byLevel(asked, node);
                    });
            permission.setInformation(Component.literal(node.fullName()), Component.literal(node.description()));
            nodes.put(node, permission);
        }
    }

    void gather(PermissionGatherEvent.Nodes event) {
        for (PermissionNode<Boolean> permission : nodes.values()) event.addNodes(permission);
    }

    @Override
    public boolean check(ServerPlayer player, Perms.Node node, boolean fallback) {
        PermissionNode<Boolean> permission = nodes.get(node);
        if (permission == null) return fallback;
        Boolean allowed = PermissionAPI.getPermission(player, permission);
        return allowed == null ? fallback : allowed;
    }

    /**
     * LuckPerms ties a player's settings to them in the logged-in event, which is after the join message and
     * maintenance mode are decided. It has loaded their settings by then, so ask by id.
     */
    @Override
    public boolean checkJoining(ServerPlayer player, Perms.Node node, boolean fallback) {
        PermissionNode<Boolean> permission = nodes.get(node);
        if (permission == null) return fallback;
        joining = player;
        try {
            Boolean allowed = PermissionAPI.getOfflinePermission(player.getUUID(), permission);
            return allowed == null ? fallback : allowed;
        } finally {
            joining = null;
        }
    }

    @Override
    public boolean levelsOnly() {
        try {
            return DefaultPermissionHandler.IDENTIFIER.equals(PermissionAPI.getActivePermissionHandler());
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }
}
