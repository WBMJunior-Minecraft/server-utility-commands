package net.wbmjunior.serverutilitycommands.data;

/** A place World Prune always keeps: every chunk within radius chunks of the block at x, z. */
public record PruneArea(String dimension, int x, int z, int radius) {
}
