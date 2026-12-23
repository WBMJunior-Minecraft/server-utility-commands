package net.wbmjunior.serverutilitycommands.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.wbmjunior.serverutilitycommands.data.ServerDataStore;
import net.wbmjunior.serverutilitycommands.data.StoredLocation;
import net.wbmjunior.serverutilitycommands.teleport.Teleports;
import net.wbmjunior.serverutilitycommands.util.Messages;
import net.wbmjunior.serverutilitycommands.util.Perms;

/** /spawn for everyone; /setspawn for operators. */
public final class SpawnCommands {
    private SpawnCommands() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("spawn").requires(Perms.require(Perms.SPAWN)).executes(SpawnCommands::spawn));
        dispatcher.register(Commands.literal("setspawn").requires(Perms.require(Perms.SET_SPAWN)).executes(SpawnCommands::setSpawn));
    }

    /** The spawn set with /setspawn, or the world spawn if none was set. */
    public static StoredLocation spawnPoint(MinecraftServer server) {
        StoredLocation set = ServerDataStore.get().spawn();
        if (set != null) return set;
        ServerLevel world = server.overworld();
        BlockPos pos = world.getSharedSpawnPos();
        return new StoredLocation(world.dimension().location().toString(),
                pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, world.getSharedSpawnAngle(), 0);
    }

    private static int spawn(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        if (!Teleports.teleport(ctx.getSource(), player, spawnPoint(ctx.getSource().getServer()), "Spawn")) return 0;
        ctx.getSource().sendSuccess(() -> Messages.success("Teleported to spawn"), false);
        return 1;
    }

    private static int setSpawn(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        StoredLocation here = StoredLocation.of(player);
        ServerDataStore.get().setSpawn(here);
        ServerDataStore.save();
        ctx.getSource().sendSuccess(() -> Messages.success("Set /spawn to %s. This doesn't change where new players appear; use /setworldspawn for that", here.describe()), true);
        return 1;
    }
}
