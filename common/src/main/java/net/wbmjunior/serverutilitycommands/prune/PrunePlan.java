package net.wbmjunior.serverutilitycommands.prune;

/**
 * What a dry run found: the chunks that can go, and why the others stay.
 * Nothing is removed until its owner confirms it, within the configured minutes.
 */
record PrunePlan(
        String owner,
        String dimension,
        long createdAt,
        long[] chunks,
        boolean everything,
        int existing,
        int unfinished,
        int keptProtected,
        int keptLoaded,
        int keptVisited,
        int keptItems,
        int keptBuffer,
        int keptOld,
        long bytes) {

    int kept() {
        return keptProtected + keptLoaded + keptVisited + keptItems + keptBuffer + keptOld;
    }
}
