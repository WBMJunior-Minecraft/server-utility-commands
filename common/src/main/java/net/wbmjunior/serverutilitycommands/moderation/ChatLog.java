package net.wbmjunior.serverutilitycommands.moderation;

import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.MessageSignature;
import net.minecraft.network.chat.PlayerChatMessage;
import net.minecraft.network.protocol.game.ClientboundDeleteChatPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.wbmjunior.serverutilitycommands.ServerUtilityCommands;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * The last few hundred chat messages players sent, kept in memory only, so staff can delete one from
 * everyone's chat after it was sent.
 *
 * <p>A signed message (the normal case on an online-mode server) is removed with the game's own
 * delete packet, which every client understands, so players don't need this mod. A message without a
 * signature (offline-mode servers, or players running a mod that strips signatures) has nothing the
 * game can point at. For those the server sends the same packet with a stand-in signature made from
 * the message, and players who have this mod installed give the message that same stand-in when it
 * arrives (see ChatListenerMixin), so it's removed for them. Players without the mod keep seeing it.
 */
public final class ChatLog {
    /** How many messages are kept. Older ones can't be deleted any more. */
    public static final int KEEP = 200;

    public static final class Entry {
        private final int id;
        private final UUID sender;
        private final String senderName;
        private final String text;
        private final long sentAt;
        private final boolean signed;
        private final MessageSignature key;
        private final String kind;
        private String to;
        private String deletedBy;

        Entry(int id, UUID sender, String senderName, String text, long sentAt, boolean signed, MessageSignature key, String kind) {
            this.id = id;
            this.sender = sender;
            this.senderName = senderName;
            this.text = text;
            this.sentAt = sentAt;
            this.signed = signed;
            this.key = key;
            this.kind = kind;
        }

        public int id() { return id; }
        public UUID sender() { return sender; }
        public String senderName() { return senderName; }
        public String text() { return text; }
        public long sentAt() { return sentAt; }
        /** Whether every player's game can remove it, not just players who have this mod. */
        public boolean signed() { return signed; }
        public boolean deleted() { return deletedBy != null; }
        public String deletedBy() { return deletedBy; }

        /** Where it was said, like "chat", "/me" or "private message to Carol". */
        public String where() {
            if (kind.equals("private")) return to != null ? "private message to " + to : "private message";
            if (kind.equals("team")) return "team message";
            return kind;
        }
    }

    private static final Deque<Entry> ENTRIES = new ArrayDeque<>();
    private static int nextId = 1;

    private ChatLog() {}

    /** Called each time a player's chat message is sent to someone, so the same message comes once per reader. */
    public static synchronized void record(ServerPlayer reader, PlayerChatMessage message, ChatType.Bound type) {
        if (message.isSystem()) return;
        MessageSignature key = keyOf(message);
        String kind = kindOf(type);
        Entry existing = find(key);
        if (existing != null) {
            if (kind.equals("private") && existing.to == null) existing.to = privateTarget(reader, message, type);
            return;
        }
        MinecraftServer server = reader.level().getServer();
        ServerPlayer sender = server.getPlayerList().getPlayer(message.sender());
        String name = sender != null ? sender.getScoreboardName() : type.name().getString();
        Entry entry = new Entry(nextId++, message.sender(), name, message.signedContent(), System.currentTimeMillis(),
                message.signature() != null, key, kind);
        if (kind.equals("private")) entry.to = privateTarget(reader, message, type);
        ENTRIES.addLast(entry);
        while (ENTRIES.size() > KEEP) ENTRIES.removeFirst();
    }

    /** Newest first. */
    public static synchronized List<Entry> recent() {
        List<Entry> out = new ArrayList<>(ENTRIES);
        java.util.Collections.reverse(out);
        return out;
    }

    /** Newest first, only messages the named player sent. */
    public static synchronized List<Entry> from(String player) {
        List<Entry> out = new ArrayList<>();
        Iterator<Entry> it = ENTRIES.descendingIterator();
        while (it.hasNext()) {
            Entry entry = it.next();
            if (entry.senderName.equalsIgnoreCase(player)) out.add(entry);
        }
        return out;
    }

    /** The message whose key starts with these hex digits, as the chat menu names it. */
    public static synchronized Entry byKey(String hex) {
        String want = hex.toLowerCase(java.util.Locale.ROOT);
        if (want.length() < 16) return null;
        Iterator<Entry> it = ENTRIES.descendingIterator();
        while (it.hasNext()) {
            Entry entry = it.next();
            if (keyHex(entry.key).startsWith(want)) return entry;
        }
        return null;
    }

    /**
     * A short name for a message: the first 16 bytes of its key in hex. That's enough to tell any two
     * messages apart, and short enough for a command.
     */
    public static String keyHex(MessageSignature key) {
        byte[] bytes = key.bytes();
        StringBuilder out = new StringBuilder(32);
        for (int i = 0; i < 16 && i < bytes.length; i++) out.append(String.format("%02x", bytes[i] & 0xff));
        return out.toString();
    }

    public static synchronized Entry byId(int id) {
        for (Entry entry : ENTRIES) if (entry.id == id) return entry;
        return null;
    }

    /** Everyone who has a message in the log, newest talker first, for command suggestions. */
    public static synchronized Set<String> senders() {
        Set<String> out = new LinkedHashSet<>();
        Iterator<Entry> it = ENTRIES.descendingIterator();
        while (it.hasNext()) out.add(it.next().senderName);
        return out;
    }

    /**
     * Removes the messages from every online player's chat, skipping ones already deleted. Returns how
     * many were deleted now.
     */
    public static synchronized int delete(MinecraftServer server, List<Entry> entries, String by) {
        int count = 0;
        for (Entry entry : entries) {
            if (entry.deleted()) continue;
            server.getPlayerList().broadcastAll(new ClientboundDeleteChatPacket(new MessageSignature.Packed(entry.key)));
            entry.deletedBy = by;
            count++;
            ServerUtilityCommands.LOG.info("{} deleted {}'s chat message: {}", by, entry.senderName, entry.text);
        }
        return count;
    }

    /** Forgets every message. Only the self-test uses this. */
    public static synchronized void clear() {
        ENTRIES.clear();
    }

    private static Entry find(MessageSignature key) {
        Iterator<Entry> it = ENTRIES.descendingIterator();
        for (int i = 0; it.hasNext() && i < 64; i++) {
            Entry entry = it.next();
            if (entry.key.equals(key)) return entry;
        }
        return null;
    }

    private static String kindOf(ChatType.Bound type) {
        if (type.chatType().is(ChatType.MSG_COMMAND_INCOMING) || type.chatType().is(ChatType.MSG_COMMAND_OUTGOING)) return "private";
        if (type.chatType().is(ChatType.TEAM_MSG_COMMAND_INCOMING) || type.chatType().is(ChatType.TEAM_MSG_COMMAND_OUTGOING)) return "team";
        if (type.chatType().is(ChatType.EMOTE_COMMAND)) return "/me";
        if (type.chatType().is(ChatType.SAY_COMMAND)) return "/say";
        return "chat";
    }

    private static String privateTarget(ServerPlayer reader, PlayerChatMessage message, ChatType.Bound type) {
        if (type.chatType().is(ChatType.MSG_COMMAND_OUTGOING)) {
            return type.targetName().map(c -> c.getString()).orElse(null);
        }
        return reader.getUUID().equals(message.sender()) ? null : reader.getScoreboardName();
    }

    /** The signature the delete packet names: the real one, or for an unsigned message its stand-in. */
    public static MessageSignature keyOf(PlayerChatMessage message) {
        if (message.signature() != null) return message.signature();
        return unsignedKey(message.sender(), message.signedContent(), message.timeStamp(), message.salt());
    }

    /**
     * A stand-in signature for an unsigned message, worked out the same way on the server and on a
     * client with this mod, from what both sides know about the message. It's 256 bytes like a real
     * signature, so the game's delete packet can carry it.
     */
    public static MessageSignature unsignedKey(UUID sender, String content, Instant sentAt, long salt) {
        try {
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            sha.update("serverutilitycommands:unsigned-chat:1".getBytes(StandardCharsets.UTF_8));
            ByteBuffer head = ByteBuffer.allocate(32);
            head.putLong(sender.getMostSignificantBits()).putLong(sender.getLeastSignificantBits());
            // The network carries the time in whole milliseconds.
            head.putLong(sentAt.toEpochMilli()).putLong(salt);
            sha.update(head.array());
            sha.update(content.getBytes(StandardCharsets.UTF_8));
            byte[] seed = sha.digest();
            byte[] out = new byte[MessageSignature.BYTES];
            for (int block = 0; block * 32 < out.length; block++) {
                sha.reset();
                sha.update(seed);
                sha.update((byte) block);
                byte[] part = sha.digest();
                System.arraycopy(part, 0, out, block * 32, Math.min(32, out.length - block * 32));
            }
            return new MessageSignature(out);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is missing", e);
        }
    }
}
