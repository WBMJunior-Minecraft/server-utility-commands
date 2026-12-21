package net.wbmjunior.serverutilitycommands.group;

/**
 * Added to the game's entity selectors so a selector can stand for a SUC player list, such as
 * {@code #staff} or {@code Bob,#red}, typed where a vanilla command takes players.
 */
public interface GroupSelector {
    /** The list as typed, or null for an ordinary selector. */
    String serverutilitycommands$list();

    void serverutilitycommands$setList(String list);

    /**
     * Whether a word typed where the game expects an entity is a SUC list. Only words that the game
     * can't read on its own count: ones starting with # and names joined by commas. A word starting
     * with @ is always left to the game, because /say and other message commands read "@a," as a
     * selector followed by text.
     */
    static boolean isList(String word) {
        if (word.isEmpty() || word.startsWith("@")) return false;
        if (word.startsWith("#")) return true;
        return Targets.split(word).size() > 1;
    }

    /** Lists that always pick one player, so they work where a command wants exactly one. */
    static boolean single(String word) {
        String lower = word.toLowerCase(java.util.Locale.ROOT);
        return lower.equals("#random") || lower.equals("#random:1");
    }
}
