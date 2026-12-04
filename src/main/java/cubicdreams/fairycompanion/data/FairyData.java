package cubicdreams.fairycompanion.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.GlobalPos;

import java.util.Map;
import java.util.TreeMap;

/**
 * Per-player fairy settings, stored on the player (survives death and relogging).
 * The fairy entity itself is never saved to the world; it is recreated from this data.
 *
 * @param xp    the fairy's own experience: everything it was ever fed or caught. Never goes down; sets its level.
 * @param marks named places for the wayfinder (/fairy mark)
 */
public record FairyData(boolean summoned, String name, int color, boolean light, int xp, Map<String, GlobalPos> marks) {
    public static final int DEFAULT_COLOR = 0x9FE8FF;
    public static final int MAX_MARKS = 32;
    public static final FairyData DEFAULT = new FairyData(false, "", DEFAULT_COLOR, true, 0, Map.of());

    public static final Codec<FairyData> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.BOOL.optionalFieldOf("summoned", false).forGetter(FairyData::summoned),
            Codec.STRING.optionalFieldOf("name", "").forGetter(FairyData::name),
            Codec.INT.optionalFieldOf("color", DEFAULT_COLOR).forGetter(FairyData::color),
            Codec.BOOL.optionalFieldOf("light", true).forGetter(FairyData::light),
            Codec.INT.optionalFieldOf("xp", 0).forGetter(FairyData::xp),
            Codec.unboundedMap(Codec.STRING, GlobalPos.CODEC).optionalFieldOf("marks", Map.of()).forGetter(FairyData::marks)
    ).apply(i, FairyData::new));

    public FairyData {
        marks = Map.copyOf(marks);
        xp = Math.max(0, xp);
    }

    public FairyData withSummoned(boolean v) { return new FairyData(v, name, color, light, xp, marks); }
    public FairyData withName(String v) { return new FairyData(summoned, v, color, light, xp, marks); }
    public FairyData withColor(int v) { return new FairyData(summoned, name, v & 0xFFFFFF, light, xp, marks); }
    public FairyData withLight(boolean v) { return new FairyData(summoned, name, color, v, xp, marks); }
    public FairyData addXp(int v) { return new FairyData(summoned, name, color, light, (int) Math.min(Integer.MAX_VALUE, (long) xp + Math.max(0, v)), marks); }

    public FairyData withMark(String key, GlobalPos pos) {
        Map<String, GlobalPos> m = new TreeMap<>(marks);
        m.put(key, pos);
        return new FairyData(summoned, name, color, light, xp, m);
    }

    public FairyData withoutMark(String key) {
        Map<String, GlobalPos> m = new TreeMap<>(marks);
        m.remove(key);
        return new FairyData(summoned, name, color, light, xp, m);
    }

    public int level() { return FairyLevels.levelFor(xp); }
}
