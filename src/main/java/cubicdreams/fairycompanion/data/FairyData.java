package cubicdreams.fairycompanion.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * Per-player fairy settings, stored on the player (survives death and relogging).
 * The fairy entity itself is never saved to the world; it is recreated from this data.
 */
public record FairyData(boolean summoned, String name, int color, boolean light) {
    public static final int DEFAULT_COLOR = 0x9FE8FF;
    public static final FairyData DEFAULT = new FairyData(false, "", DEFAULT_COLOR, true);

    public static final Codec<FairyData> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.BOOL.optionalFieldOf("summoned", false).forGetter(FairyData::summoned),
            Codec.STRING.optionalFieldOf("name", "").forGetter(FairyData::name),
            Codec.INT.optionalFieldOf("color", DEFAULT_COLOR).forGetter(FairyData::color),
            Codec.BOOL.optionalFieldOf("light", true).forGetter(FairyData::light)
    ).apply(i, FairyData::new));

    public FairyData withSummoned(boolean v) { return new FairyData(v, name, color, light); }
    public FairyData withName(String v) { return new FairyData(summoned, v, color, light); }
    public FairyData withColor(int v) { return new FairyData(summoned, name, v & 0xFFFFFF, light); }
    public FairyData withLight(boolean v) { return new FairyData(summoned, name, color, v); }
}
