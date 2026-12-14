package net.wbmjunior.serverutilitycommands.prune;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Joins a set of chunks into as few rectangles as it easily can, so a map draws a few shapes, not thousands. */
public final class ChunkRects {
    public record Rect(int minX, int minZ, int maxX, int maxZ) {
        public int chunks() {
            return (maxX - minX + 1) * (maxZ - minZ + 1);
        }
    }

    private ChunkRects() {
    }

    /** Runs along each row, then stacks runs that line up with the one in the row above. Largest first. */
    public static List<Rect> merge(long[] chunks) {
        long[] sorted = new long[chunks.length];
        for (int i = 0; i < chunks.length; i++) {
            // Sort by z, then x, with both made non-negative so the order is plain numeric order.
            sorted[i] = ((long) (ChunkKeys.z(chunks[i]) + (1 << 30)) << 32) | (ChunkKeys.x(chunks[i]) + (1L << 30));
        }
        Arrays.sort(sorted);

        List<Rect> done = new ArrayList<>();
        // Rectangles still open at the previous row, by their x span.
        Map<Long, Rect> open = new HashMap<>();
        Map<Long, Rect> next = new HashMap<>();
        int row = Integer.MIN_VALUE;
        int i = 0;
        while (i < sorted.length) {
            int z = (int) ((sorted[i] >>> 32) - (1 << 30));
            if (z != row) {
                if (z != row + 1) {
                    done.addAll(open.values());
                    open.clear();
                }
                // Anything from the last row not carried into this one is finished.
                row = z;
            }
            next.clear();
            while (i < sorted.length && (int) ((sorted[i] >>> 32) - (1 << 30)) == z) {
                int start = (int) ((sorted[i] & 0xFFFFFFFFL) - (1L << 30));
                int end = start;
                i++;
                while (i < sorted.length && (int) ((sorted[i] >>> 32) - (1 << 30)) == z
                        && (int) ((sorted[i] & 0xFFFFFFFFL) - (1L << 30)) == end + 1) {
                    end++;
                    i++;
                }
                long span = ((long) start << 32) | (end & 0xFFFFFFFFL);
                Rect above = open.remove(span);
                next.put(span, above != null ? new Rect(start, above.minZ(), end, z) : new Rect(start, z, end, z));
            }
            done.addAll(open.values());
            open.clear();
            open.putAll(next);
        }
        done.addAll(open.values());
        done.sort((a, b) -> Integer.compare(b.chunks(), a.chunks()));
        return done;
    }
}
