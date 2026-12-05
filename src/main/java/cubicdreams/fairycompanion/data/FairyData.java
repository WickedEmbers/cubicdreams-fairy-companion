package cubicdreams.fairycompanion.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.util.RandomSource;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.UnaryOperator;

/**
 * Per-player fairy data, stored on the player (survives death and relogging). The fairy entity itself is never saved to
 * the world; it is recreated from this data.
 *
 * @param summoned  whether the leading fairy is out
 * @param light     whether the fairy gives off light (/fairy light, menu)
 * @param marks     named places for the wayfinder
 * @param ignore    item ids the fairy never fetches
 * @param roster    all of this player's fairies (phase 1 uses only the leader)
 * @param leader    id of the fairy that comes out and uses its abilities
 * @param restTicks online ticks the fairy still rests in its jar after sacrificing itself (0 = not resting)
 */
public record FairyData(boolean summoned, boolean light, Map<String, GlobalPos> marks, List<String> ignore,
                        List<FairyProfile> roster, Optional<UUID> leader, long restTicks) {
    public static final int DEFAULT_COLOR = FairyProfile.DEFAULT_COLOR;
    public static final int MAX_MARKS = 32;
    public static final int MAX_IGNORE = 64;
    public static final int MAX_ROSTER = 16;
    public static final FairyData DEFAULT = new FairyData(false, true, Map.of(), List.of(), List.of(), Optional.empty(), 0L);

    /** Fields as saved, including the ones 0.7.0 and older used (read once, then written in the new form). */
    private record Stored(boolean summoned, boolean light, Map<String, GlobalPos> marks, List<String> ignore,
                          List<FairyProfile> roster, Optional<UUID> leader, long restTicks,
                          Optional<String> oldName, Optional<Integer> oldColor, Optional<Integer> oldXp, Optional<Boolean> oldFetch) {}

    private static final Codec<Stored> STORED = RecordCodecBuilder.create(i -> i.group(
            Codec.BOOL.optionalFieldOf("summoned", false).forGetter(Stored::summoned),
            Codec.BOOL.optionalFieldOf("light", true).forGetter(Stored::light),
            Codec.unboundedMap(Codec.STRING, GlobalPos.CODEC).optionalFieldOf("marks", Map.of()).forGetter(Stored::marks),
            Codec.STRING.listOf().optionalFieldOf("ignore", List.of()).forGetter(Stored::ignore),
            FairyProfile.CODEC.listOf().optionalFieldOf("roster", List.of()).forGetter(Stored::roster),
            UUIDUtil.CODEC.optionalFieldOf("leader").forGetter(Stored::leader),
            Codec.LONG.optionalFieldOf("restTicks", 0L).forGetter(Stored::restTicks),
            Codec.STRING.optionalFieldOf("name").forGetter(Stored::oldName),
            Codec.INT.optionalFieldOf("color").forGetter(Stored::oldColor),
            Codec.INT.optionalFieldOf("xp").forGetter(Stored::oldXp),
            Codec.BOOL.optionalFieldOf("fetch").forGetter(Stored::oldFetch)
    ).apply(i, Stored::new));

    public static final Codec<FairyData> CODEC = STORED.xmap(FairyData::fromStored, d -> new Stored(d.summoned, d.light, d.marks,
            d.ignore, d.roster, d.leader, d.restTicks, Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty()));

    /** 0.7.0 level thresholds (its defaults), only used to turn an old fairy's level into tree points once. */
    private static final int[] OLD_LEVEL_XP = {100, 350, 800, 1500, 2500, 4000, 6000, 9000, 13000};

    private static FairyData fromStored(Stored s) {
        List<FairyProfile> roster = s.roster();
        Optional<UUID> leader = s.leader();
        boolean old = s.oldName().isPresent() || s.oldColor().isPresent() || s.oldXp().isPresent();
        if (roster.isEmpty() && (old || s.summoned())) {
            // migrate a 0.7.0 fairy: same name and colour; its old level becomes unspent points (choose in the new tree)
            int oldXp = s.oldXp().orElse(0), level = 1;
            for (int t : OLD_LEVEL_XP) if (oldXp >= t) level++;
            UUID id = UUID.randomUUID();
            FairyProfile.Trait trait = FairyProfile.Trait.values()[Math.floorMod(id.hashCode(), FairyProfile.Trait.values().length)];
            List<String> disabled = s.oldFetch().orElse(true) ? List.of() : List.of(FairyTree.Ability.FETCH.key());
            FairyProfile p = new FairyProfile(id, s.oldName().orElse(""), s.oldColor().orElse(DEFAULT_COLOR), trait.key(), 0,
                    1 + (level - 1), Map.of(), -1F, FairyProfile.DEFAULT_HAPPINESS, disabled, 0L);
            roster = List.of(p);
            leader = Optional.of(id);
        }
        return new FairyData(s.summoned(), s.light(), s.marks(), s.ignore(), roster, leader, s.restTicks());
    }

    public FairyData {
        marks = Map.copyOf(marks);
        ignore = List.copyOf(ignore);
        roster = List.copyOf(roster.size() > MAX_ROSTER ? roster.subList(0, MAX_ROSTER) : roster);
        restTicks = Math.max(0, restTicks);
    }

    // ---- the leading fairy

    /** The fairy that comes out, or null if the player has none yet. */
    @Nullable
    public FairyProfile leaderProfile() {
        if (roster.isEmpty()) return null;
        if (leader.isPresent()) for (FairyProfile p : roster) if (p.id().equals(leader.get())) return p;
        return roster.get(0);
    }

    /** Makes sure the player has a fairy (a new one with a random trait if not). */
    public FairyData withFairy(RandomSource random) {
        if (leaderProfile() != null) return this;
        FairyProfile p = FairyProfile.create(random);
        List<FairyProfile> r = new ArrayList<>(roster);
        r.add(p);
        return new FairyData(summoned, light, marks, ignore, r, Optional.of(p.id()), restTicks);
    }

    /** Changes the leading fairy (does nothing if there is none). */
    public FairyData withLeader(UnaryOperator<FairyProfile> change) {
        FairyProfile cur = leaderProfile();
        if (cur == null) return this;
        FairyProfile next = change.apply(cur);
        List<FairyProfile> r = new ArrayList<>(roster.size());
        for (FairyProfile p : roster) r.add(p.id().equals(cur.id()) ? next : p);
        return new FairyData(summoned, light, marks, ignore, r, Optional.of(cur.id()), restTicks);
    }

    public String name() { FairyProfile p = leaderProfile(); return p == null ? "" : p.name(); }
    public int color() { FairyProfile p = leaderProfile(); return p == null ? DEFAULT_COLOR : p.color(); }

    public boolean has(FairyTree.Ability a) { FairyProfile p = leaderProfile(); return p != null && p.has(a); }
    public int tier(FairyTree.Branch b) { FairyProfile p = leaderProfile(); return p == null ? 0 : p.tier(b); }
    public boolean resting() { return restTicks > 0; }

    // ---- withers

    public FairyData withSummoned(boolean v) { return new FairyData(v, light, marks, ignore, roster, leader, restTicks); }
    public FairyData withLight(boolean v) { return new FairyData(summoned, v, marks, ignore, roster, leader, restTicks); }
    public FairyData withRestTicks(long v) { return new FairyData(summoned, light, marks, ignore, roster, leader, v); }
    public FairyData withName(String v) { return withLeader(p -> p.withName(v)); }
    public FairyData withColor(int v) { return withLeader(p -> p.withColor(v)); }

    public FairyData withMark(String key, GlobalPos pos) {
        Map<String, GlobalPos> m = new TreeMap<>(marks);
        m.put(key, pos);
        return new FairyData(summoned, light, m, ignore, roster, leader, restTicks);
    }

    public FairyData withoutMark(String key) {
        Map<String, GlobalPos> m = new TreeMap<>(marks);
        m.remove(key);
        return new FairyData(summoned, light, m, ignore, roster, leader, restTicks);
    }

    public FairyData withIgnored(String id, boolean add) {
        java.util.TreeSet<String> set = new java.util.TreeSet<>(ignore);
        if (add) set.add(id); else set.remove(id);
        return new FairyData(summoned, light, marks, List.copyOf(set), roster, leader, restTicks);
    }
}
