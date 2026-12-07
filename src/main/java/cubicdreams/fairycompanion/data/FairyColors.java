package cubicdreams.fairycompanion.data;

/**
 * The colours offered in the fairy menu (0.24.0): ten hues, each light, medium and deep, plus white and black, instead of
 * Minecraft's 16 dye colours (whose greys looked like a dim white fairy). Any colour can still be typed as hex, and dyes
 * still work on a fairy. Columns are hues; rows are light, medium, deep. Names are in the language file as
 * {@code color.cubicdreams_fairy_companion.<id>}.
 */
public final class FairyColors {
    private FairyColors() {}

    public record Swatch(String id, int rgb) {}

    /** [hue][shade]: light, medium, deep. */
    public static final Swatch[][] HUES = {
            {new Swatch("rose", 0xFF8A8A), new Swatch("red", 0xE53935), new Swatch("crimson", 0x9E1B1B)},
            {new Swatch("peach", 0xFFC08A), new Swatch("orange", 0xFF8C1A), new Swatch("rust", 0xC25400)},
            {new Swatch("lemon", 0xFFF3A0), new Swatch("yellow", 0xFFD21F), new Swatch("gold", 0xC9A000)},
            {new Swatch("pale_lime", 0xD4FF8A), new Swatch("lime", 0x9BE01A), new Swatch("olive", 0x5E8F0A)},
            {new Swatch("mint", 0xA8F0B4), new Swatch("green", 0x2EBD4F), new Swatch("forest", 0x1B6B30)},
            {new Swatch("aqua", 0xA0F5F0), new Swatch("teal", 0x1FC7C0), new Swatch("deep_teal", 0x0E7C7B)},
            {new Swatch("light_blue", 0xA6CCFF), new Swatch("royal_blue", 0x2E6BFF), new Swatch("navy", 0x1A2F8A)},
            {new Swatch("lavender", 0xD8B4FF), new Swatch("purple", 0x9B4DFF), new Swatch("plum", 0x5A1E9E)},
            {new Swatch("blush", 0xFFC2E6), new Swatch("pink", 0xFF5CB8), new Swatch("magenta", 0xB0237A)},
            {new Swatch("sand", 0xE0C09A), new Swatch("brown", 0xA8703A), new Swatch("chocolate", 0x6B4223)},
    };
    public static final Swatch WHITE = new Swatch("white", 0xFFFFFF);
    /** A violet-black, so her pale wings and a faint halo still show at night (FairyRenderer). */
    public static final Swatch BLACK = new Swatch("black", 0x2A1F3D);
}
