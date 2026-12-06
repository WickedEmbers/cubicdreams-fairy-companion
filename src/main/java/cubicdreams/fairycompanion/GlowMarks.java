package cubicdreams.fairycompanion;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Monsters the fairy outlines for its owner, by client entity id and colour. Filled on the client only (by ClientHighlights);
 * the mixins read it so those monsters get the vanilla glowing outline, like Spectral arrows, in the fairy's colour. Only the
 * owner sees it: nothing is changed on the server or for other players.
 */
public final class GlowMarks {
    private static final Map<Integer, Integer> COLORS = new ConcurrentHashMap<>();

    private GlowMarks() {}

    public static void set(int id, int rgb) { COLORS.put(id, rgb & 0xFFFFFF); }
    public static void remove(int id) { COLORS.remove(id); }
    public static void clear() { COLORS.clear(); }
    /** The outline colour, or -1 when this entity isn't outlined. */
    public static int color(int id) { Integer c = COLORS.get(id); return c == null ? -1 : c; }
}
