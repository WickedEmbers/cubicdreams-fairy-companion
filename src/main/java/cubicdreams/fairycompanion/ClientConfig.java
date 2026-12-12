package cubicdreams.fairycompanion;

import cubicdreams.fairycompanion.data.AlertColors;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Settings for this player's own game (0.32.0): {@code config/cubicdreams_fairy_companion-client.toml}. They change only what you see,
 * and the server is told so it can send fewer particles and trail dots in your colours.
 */
public final class ClientConfig {
    private ClientConfig() {}

    private static final ModConfigSpec.Builder B = new ModConfigSpec.Builder();

    public static final ModConfigSpec.EnumValue<AlertColors.Palette> PALETTE = B
            .comment("X5: colours of her alerts and the outlines and trails she shows: DEFAULT (red monsters, yellow hazards, teal finds),",
                     "COLORBLIND (Okabe-Ito colours: orange-red, yellow and sky blue, told apart with red-green colour blindness), or CUSTOM (the three below).")
            .defineEnum("alerts.palette", AlertColors.Palette.DEFAULT);
    public static final ModConfigSpec.ConfigValue<String> MONSTER = B.comment("CUSTOM: monster colour as hex RRGGBB.").define("alerts.monster", "E0574F", ClientConfig::hex);
    public static final ModConfigSpec.ConfigValue<String> HAZARD = B.comment("CUSTOM: hazard colour as hex RRGGBB.").define("alerts.hazard", "F2D64B", ClientConfig::hex);
    public static final ModConfigSpec.ConfigValue<String> FIND = B.comment("CUSTOM: colour for things she finds, as hex RRGGBB.").define("alerts.find", "3FD0C0", ClientConfig::hex);
    public static final ModConfigSpec.BooleanValue FEWER_PARTICLES = B
            .comment("X6: fewer particles from this mod (about a quarter: sparkles, hearts, trails and the fairies' own glitter). Warnings and outlines stay.")
            .define("effects.fewerParticles", false);

    /** 0.41.1 (play test 2: a mute button): which fairy sounds this player hears. Only changes your own game. */
    public enum Sounds { ALL, ALERTS, OFF }
    public static final ModConfigSpec.EnumValue<Sounds> SOUNDS = B
            .comment("0.41.1: the fairy sounds you hear (every fairy's, yours and others'): ALL, ALERTS (only her monster and hazard warnings), or OFF.",
                     "Also the sound button on her Fairy tab. Vanilla sounds she makes happen (a note block she plays, a cat's hiss) are not muted.")
            .defineEnum("sounds.fairySounds", Sounds.ALL);

    /** 0.41.1: whether a sound (by its id) is muted in this mode. ALERTS keeps her warnings ({@code fairy.alert*}) and the notes layered on them ({@code fx.*}). */
    public static boolean muted(String namespace, String path, Sounds mode) {
        if (!FairyCompanion.MODID.equals(namespace)) return false;
        return switch (mode) {
            case ALL -> false;
            case OFF -> true;
            case ALERTS -> !(path.startsWith("fairy.alert") || path.startsWith("fx."));
        };
    }

    public static final ModConfigSpec SPEC = B.build();

    private static boolean hex(Object o) { return o instanceof String s && s.matches("#?[0-9a-fA-F]{6}"); }

    /** The custom colours as RGB (monster, hazard, find). */
    public static int[] custom() { return new int[]{AlertColors.parse(MONSTER.get()), AlertColors.parse(HAZARD.get()), AlertColors.parse(FIND.get())}; }
}
