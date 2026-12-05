package cubicdreams.fairycompanion.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.GlobalPos;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Per-player fairy settings, stored on the player (survives death and relogging).
 * The fairy entity itself is never saved to the world; it is recreated from this data.
 *
 * @param xp    the fairy's own experience: everything it was ever fed or caught. Never goes down; sets its level.
 * @param marks named places for the wayfinder (/fairy mark)
 * @param fetch  whether the fairy fetches dropped items (/fairy fetch on|off)
 * @param ignore item ids the fairy never fetches (/fairy fetch ignore)
 * @param spells whether the fairy may spend the player's XP on spells (/fairy spells on|off)
 * @param reviveReadyAt overworld game time from which the fairy can bring the player back again
 * @param faintUntil overworld game time until which a fainted fairy rests (0 = not fainted; only with companion.mortal)
 */
public record FairyData(boolean summoned, String name, int color, boolean light, int xp, Map<String, GlobalPos> marks,
                        boolean fetch, List<String> ignore, boolean spells, long reviveReadyAt, long faintUntil) {
    public static final int DEFAULT_COLOR = 0x9FE8FF;
    public static final int MAX_MARKS = 32;
    public static final int MAX_IGNORE = 64;
    public static final FairyData DEFAULT = new FairyData(false, "", DEFAULT_COLOR, true, 0, Map.of(), true, List.of(), true, 0L, 0L);

    public static final Codec<FairyData> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.BOOL.optionalFieldOf("summoned", false).forGetter(FairyData::summoned),
            Codec.STRING.optionalFieldOf("name", "").forGetter(FairyData::name),
            Codec.INT.optionalFieldOf("color", DEFAULT_COLOR).forGetter(FairyData::color),
            Codec.BOOL.optionalFieldOf("light", true).forGetter(FairyData::light),
            Codec.INT.optionalFieldOf("xp", 0).forGetter(FairyData::xp),
            Codec.unboundedMap(Codec.STRING, GlobalPos.CODEC).optionalFieldOf("marks", Map.of()).forGetter(FairyData::marks),
            Codec.BOOL.optionalFieldOf("fetch", true).forGetter(FairyData::fetch),
            Codec.STRING.listOf().optionalFieldOf("ignore", List.of()).forGetter(FairyData::ignore),
            Codec.BOOL.optionalFieldOf("spells", true).forGetter(FairyData::spells),
            Codec.LONG.optionalFieldOf("reviveReadyAt", 0L).forGetter(FairyData::reviveReadyAt),
            Codec.LONG.optionalFieldOf("faintUntil", 0L).forGetter(FairyData::faintUntil)
    ).apply(i, FairyData::new));

    public FairyData {
        marks = Map.copyOf(marks);
        ignore = List.copyOf(ignore);
        xp = Math.max(0, xp);
    }

    public FairyData withSummoned(boolean v) { return new FairyData(v, name, color, light, xp, marks, fetch, ignore, spells, reviveReadyAt, faintUntil); }
    public FairyData withName(String v) { return new FairyData(summoned, v, color, light, xp, marks, fetch, ignore, spells, reviveReadyAt, faintUntil); }
    public FairyData withColor(int v) { return new FairyData(summoned, name, v & 0xFFFFFF, light, xp, marks, fetch, ignore, spells, reviveReadyAt, faintUntil); }
    public FairyData withLight(boolean v) { return new FairyData(summoned, name, color, v, xp, marks, fetch, ignore, spells, reviveReadyAt, faintUntil); }
    public FairyData addXp(int v) { return new FairyData(summoned, name, color, light, (int) Math.min(Integer.MAX_VALUE, (long) xp + Math.max(0, v)), marks, fetch, ignore, spells, reviveReadyAt, faintUntil); }

    public FairyData withMark(String key, GlobalPos pos) {
        Map<String, GlobalPos> m = new TreeMap<>(marks);
        m.put(key, pos);
        return new FairyData(summoned, name, color, light, xp, m, fetch, ignore, spells, reviveReadyAt, faintUntil);
    }

    public FairyData withoutMark(String key) {
        Map<String, GlobalPos> m = new TreeMap<>(marks);
        m.remove(key);
        return new FairyData(summoned, name, color, light, xp, m, fetch, ignore, spells, reviveReadyAt, faintUntil);
    }

    public FairyData withFetch(boolean v) { return new FairyData(summoned, name, color, light, xp, marks, v, ignore, spells, reviveReadyAt, faintUntil); }

    public FairyData withIgnored(String id, boolean add) {
        java.util.TreeSet<String> set = new java.util.TreeSet<>(ignore);
        if (add) set.add(id); else set.remove(id);
        return new FairyData(summoned, name, color, light, xp, marks, fetch, List.copyOf(set), spells, reviveReadyAt, faintUntil);
    }

    public FairyData withSpells(boolean v) { return new FairyData(summoned, name, color, light, xp, marks, fetch, ignore, v, reviveReadyAt, faintUntil); }

    public FairyData withReviveReadyAt(long v) { return new FairyData(summoned, name, color, light, xp, marks, fetch, ignore, spells, v, faintUntil); }

    public FairyData withFaintUntil(long v) { return new FairyData(summoned, name, color, light, xp, marks, fetch, ignore, spells, reviveReadyAt, v); }

    public int level() { return FairyLevels.levelFor(xp); }
}
