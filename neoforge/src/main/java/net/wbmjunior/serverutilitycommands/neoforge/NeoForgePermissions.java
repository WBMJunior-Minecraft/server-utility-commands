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

    NeoForgePermissions() {
        for (Perms.Node node : Perms.all()) {
            PermissionNode<Boolean> permission = new PermissionNode<>(ServerUtilityCommands.MOD_ID, "command." + node.name(),
                    PermissionTypes.BOOLEAN, (player, uuid, context) -> player != null && Perms.byLevel(player, node));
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

    @Override
    public boolean levelsOnly() {
        try {
            return DefaultPermissionHandler.IDENTIFIER.equals(PermissionAPI.getActivePermissionHandler());
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }
}
