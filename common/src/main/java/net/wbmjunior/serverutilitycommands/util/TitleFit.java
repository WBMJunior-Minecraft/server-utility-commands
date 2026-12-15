package net.wbmjunior.serverutilitycommands.util;

import java.util.ArrayList;
import java.util.List;

/**
 * Splits announcement text so it fits on screen. The game draws a title at four times the size of normal
 * text and a subtitle at twice the size, on one line each, so anything wider than the player's screen is
 * cut off at both edges. The server can't see a player's screen, so this plans for a narrow one: a width
 * in GUI pixels from the config, 426 by default, which is what a 16:9 window gets at its largest automatic
 * GUI scale (1280x720 at scale 3, 2560x1440 at scale 6).
 *
 * Text that doesn't fit is wrapped by whole words onto the next line: title, then subtitle, then the action
 * bar above the hotbar. If even that runs out, the last line ends in "..." and the full text is in chat.
 */
public final class TitleFit {
    /** The three lines an announcement can use, from biggest to smallest. */
    public record Lines(String title, String subtitle, String actionBar) {}

    private static final int TITLE_SCALE = 4;
    private static final int SUBTITLE_SCALE = 2;
    /** Room left at the screen's edges, in GUI pixels. */
    private static final int MARGIN = 8;
    private static final String MORE = "...";

    private TitleFit() {}

    /**
     * @param title    the big line; it may be long
     * @param subtitle the smaller line someone asked for, or an empty string
     * @param bold     whether the title is bold, which makes each letter a pixel wider
     */
    public static Lines fit(String title, String subtitle, boolean bold, int screenWidth) {
        int screen = Math.max(160, screenWidth);
        int[] room = {
                (screen - MARGIN) / TITLE_SCALE,
                (screen - MARGIN) / SUBTITLE_SCALE,
                screen - MARGIN
        };
        boolean[] boldLine = {bold, false, false};
        String[] out = {"", "", ""};

        List<String> pieces = new ArrayList<>();
        pieces.add(title == null ? "" : title.trim());
        if (subtitle != null && !subtitle.isBlank()) pieces.add(subtitle.trim());

        int line = 0;
        for (int p = 0; p < pieces.size() && line < out.length; p++) {
            String text = pieces.get(p);
            if (p > 0 && !out[line].isEmpty()) line++;
            List<String> words = new ArrayList<>(List.of(text.split("\\s+")));
            while (!words.isEmpty() && line < out.length) {
                String word = words.getFirst();
                if (word.isEmpty()) {
                    words.removeFirst();
                    continue;
                }
                String joined = out[line].isEmpty() ? word : out[line] + " " + word;
                if (width(joined, boldLine[line]) <= room[line]) {
                    out[line] = joined;
                    words.removeFirst();
                } else if (out[line].isEmpty()) {
                    // One word wider than the whole line: cut it and carry on with the rest of it.
                    int cut = longestPrefix(word, room[line], boldLine[line]);
                    out[line] = word.substring(0, cut);
                    words.set(0, word.substring(cut));
                    line++;
                } else {
                    line++;
                }
            }
            if (!words.isEmpty()) {
                // Out of lines: end the last one with "..." so it's clear there's more in chat.
                int last = out.length - 1;
                out[last] = shorten(out[last], room[last], boldLine[last]);
                return new Lines(out[0], out[1], out[2]);
            }
        }
        return new Lines(out[0], out[1], out[2]);
    }

    private static String shorten(String text, int room, boolean bold) {
        String cut = text;
        while (!cut.isEmpty() && width(cut + MORE, bold) > room) {
            int space = cut.lastIndexOf(' ');
            cut = space > 0 ? cut.substring(0, space) : cut.substring(0, cut.length() - 1);
        }
        return cut + MORE;
    }

    private static int longestPrefix(String word, int room, boolean bold) {
        int end = 1;
        while (end < word.length() && width(word.substring(0, end + 1), bold) <= room) end++;
        return end;
    }

    /** How wide the game's default font draws this text, in GUI pixels, counting the gap after each letter. */
    public static int width(String text, boolean bold) {
        int total = 0;
        for (int i = 0; i < text.length(); ) {
            int c = text.codePointAt(i);
            i += Character.charCount(c);
            total += advance(c) + (bold ? 1 : 0);
        }
        return total;
    }

    private static int advance(int c) {
        if (c >= 'A' && c <= 'Z') return c == 'I' ? 4 : 6;
        if (c >= 'a' && c <= 'z') {
            return switch (c) {
                case 'i' -> 2;
                case 'l' -> 3;
                case 't' -> 4;
                case 'f', 'k' -> 5;
                default -> 6;
            };
        }
        if (c >= '0' && c <= '9') return 6;
        return switch (c) {
            case ' ' -> 4;
            case '!', '\'', ',', '.', ':', ';', '|', 'i' -> 2;
            case '`' -> 3;
            case '"', '(', ')', '*', '[', ']', '{', '}' -> 4;
            case '<', '>' -> 5;
            case '@', '~' -> 7;
            default -> c < 0x250 ? 6 : 9;
        };
    }
}
