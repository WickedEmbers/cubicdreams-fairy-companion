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

    public static final ModConfigSpec SPEC = B.build();

    private static boolean hex(Object o) { return o instanceof String s && s.matches("#?[0-9a-fA-F]{6}"); }

    /** The custom colours as RGB (monster, hazard, find). */
    public static int[] custom() { return new int[]{AlertColors.parse(MONSTER.get()), AlertColors.parse(HAZARD.get()), AlertColors.parse(FIND.get())}; }
}
