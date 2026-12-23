package net.wbmjunior.serverutilitycommands.moderation;

import net.minecraft.network.chat.MessageSignature;
import net.minecraft.network.chat.PlayerChatMessage;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Client side. A message from a player without chat signing passes the game's own check before it's
 * shown, and that check gives it a new time stamp, so the stand-in signature worked out from it
 * afterwards no longer matches the server's. This keeps the key from the message as it arrived, until
 * the checked message is shown or forgotten. Kept free of client classes so the server's self-test
 * can check it.
 */
public final class StandInKeys {
    private static final Map<PlayerChatMessage, MessageSignature> ARRIVED = Collections.synchronizedMap(new WeakHashMap<>());

    private StandInKeys() {
    }

    /** Called with the message as it arrived and as the game's check returned it. */
    public static void checked(PlayerChatMessage arrived, PlayerChatMessage checked) {
        if (arrived == null || checked == null || checked == arrived || checked.isSystem()) return;
        ARRIVED.put(checked, ChatLog.keyOf(arrived));
    }

    /** The key a delete from the server names this message by. */
    public static MessageSignature keyOf(PlayerChatMessage message) {
        if (message.signature() != null) return message.signature();
        MessageSignature key = ARRIVED.get(message);
        return key != null ? key : ChatLog.keyOf(message);
    }
}
