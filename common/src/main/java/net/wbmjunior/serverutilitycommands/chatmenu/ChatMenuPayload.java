package net.wbmjunior.serverutilitycommands.chatmenu;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.wbmjunior.serverutilitycommands.ServerUtilityCommands;

import java.util.List;

/**
 * Sent by the server to a player whose game also has this mod: which chat menu actions they may use.
 * An empty list turns the menu off. Clients without the mod never get it.
 */
public record ChatMenuPayload(List<String> actions) implements CustomPacketPayload {
    public static final Type<ChatMenuPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ServerUtilityCommands.MOD_ID, "chat_menu"));
    public static final StreamCodec<ByteBuf, ChatMenuPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list(32)), ChatMenuPayload::actions,
            ChatMenuPayload::new);

    public ChatMenuPayload {
        actions = List.copyOf(actions);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
