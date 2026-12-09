package cubicdreams.fairycompanion.data;

import cubicdreams.fairycompanion.entity.FairyEntity;

/** Alert colour sets (0.32.0, X5). The mod sends its own three alert colours; each player's game swaps them for theirs. */
public final class AlertColors {
    private AlertColors() {}

    public enum Palette { DEFAULT, COLORBLIND, CUSTOM }

    /** Okabe & Ito (2008): vermillion, yellow, sky blue. */
    public static final int[] COLORBLIND = {0xD55E00, 0xF0E442, 0x56B4E9};
    public static final int[] DEFAULT = {FairyEntity.ALERT_MONSTER, FairyEntity.ALERT_HAZARD, FairyEntity.ALERT_FIND};

    /** {@code rgb} in this palette: one of the three alert colours is swapped, anything else stays. */
    public static int map(int rgb, Palette p, int[] custom) {
        if (p == Palette.DEFAULT) return rgb;
        int[] to = p == Palette.COLORBLIND ? COLORBLIND : custom;
        int c = rgb & 0xFFFFFF;
        for (int i = 0; i < 3; i++) if (c == DEFAULT[i]) return (rgb & 0xFF000000) | (to[i] & 0xFFFFFF);
        return rgb;
    }

    public static int parse(String hex) {
        try { return Integer.parseInt(hex.startsWith("#") ? hex.substring(1) : hex, 16) & 0xFFFFFF; } catch (NumberFormatException e) { return 0xFFFFFF; }
    }
}
