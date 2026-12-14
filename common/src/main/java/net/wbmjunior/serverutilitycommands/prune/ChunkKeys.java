package net.wbmjunior.serverutilitycommands.prune;

/** Chunk positions packed into one long, the same way the game packs them. */
final class ChunkKeys {
    private ChunkKeys() {}

    static long pack(int x, int z) {
        return (x & 0xFFFFFFFFL) | ((z & 0xFFFFFFFFL) << 32);
    }

    static int x(long key) {
        return (int) key;
    }

    static int z(long key) {
        return (int) (key >>> 32);
    }

    static String describe(long key) {
        return x(key) + ", " + z(key);
    }
}
