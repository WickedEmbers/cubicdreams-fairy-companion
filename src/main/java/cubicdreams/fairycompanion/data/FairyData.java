package cubicdreams.fairycompanion.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import cubicdreams.fairycompanion.Config;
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
 * Per-player fairy data, stored on the player (survives death and relogging). Fairy entities are never saved to the world;
 * they are recreated from this data.
 *
 * <p>Since 1.0 each fairy is her own companion. {@code leader} is only the first fairy out (the one the menu opens on and
 * the one that guides); {@code helpers} are the others out with her. While a fairy acts ({@link Acting}),
 * {@link #leaderProfile()} returns that fairy, so per-fairy code reads naturally.
 *
 * @param summoned  whether the fairies are out (the bottle and /fairy dismiss put them all away)
 * @param light     whether the first fairy gives off light (/fairy light, menu)
 * @param marks     named places for the wayfinder
 * @param ignore    item ids the fairies never fetch
 * @param roster    all of this player's fairies
 * @param leader    the first fairy out
 * @param helpers   the other fairies out (up to {@code general.maxOut} - 1)
 * @param version   data version: 0 = written by 0.12.x or older (trees are reset once, see {@link #fromStored}), 1 = 1.0
 */
public record FairyData(boolean summoned, boolean light, Map<String, GlobalPos> marks, List<String> ignore,
                        List<FairyProfile> roster, Optional<UUID> leader, List<UUID> helpers, int version) {
    public static final int DEFAULT_COLOR = FairyProfile.DEFAULT_COLOR;
    public static final int MAX_MARKS = 32;
    public static final int MAX_IGNORE = 64;
    public static final int MAX_ROSTER = 64; // 1.0.0 (play test 3): was 16
    /** Hard limit of fairies out at once; the config can only lower it. */
    public static final int MAX_OUT = 8; // 1.0.0: the most the setting allows (was 5)
    public static final int VERSION = 1;
    public static final FairyData DEFAULT = new FairyData(false, true, Map.of(), List.of(), List.of(), Optional.empty(), List.of(), VERSION);

    /** Fields as saved, including the ones 0.7.0 and older used (read once, then written in the new form). */
    private record Stored(boolean summoned, boolean light, Map<String, GlobalPos> marks, List<String> ignore,
                          List<FairyProfile> roster, Optional<UUID> leader, List<UUID> helpers, int version,
                          Optional<String> oldName, Optional<Integer> oldColor, Optional<Integer> oldXp, Optional<Boolean> oldFetch) {}

    private static final Codec<Stored> STORED = RecordCodecBuilder.create(i -> i.group(
            Codec.BOOL.optionalFieldOf("summoned", false).forGetter(Stored::summoned),
            Codec.BOOL.optionalFieldOf("light", true).forGetter(Stored::light),
            Codec.unboundedMap(Codec.STRING, GlobalPos.CODEC).optionalFieldOf("marks", Map.of()).forGetter(Stored::marks),
            Codec.STRING.listOf().optionalFieldOf("ignore", List.of()).forGetter(Stored::ignore),
            FairyProfile.CODEC.listOf().optionalFieldOf("roster", List.of()).forGetter(Stored::roster),
            UUIDUtil.CODEC.optionalFieldOf("leader").forGetter(Stored::leader),
            UUIDUtil.CODEC.listOf().optionalFieldOf("helpers", List.of()).forGetter(Stored::helpers),
            Codec.INT.optionalFieldOf("version", 0).forGetter(Stored::version),
            Codec.STRING.optionalFieldOf("name").forGetter(Stored::oldName),
            Codec.INT.optionalFieldOf("color").forGetter(Stored::oldColor),
            Codec.INT.optionalFieldOf("xp").forGetter(Stored::oldXp),
            Codec.BOOL.optionalFieldOf("fetch").forGetter(Stored::oldFetch)
    ).apply(i, Stored::new));

    public static final Codec<FairyData> CODEC = STORED.xmap(FairyData::fromStored,
            d -> new Stored(d.summoned, d.light, d.marks, d.ignore, d.roster, d.leader, d.helpers, d.version,
                    Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty()));

    /** 0.7.0 level thresholds (its defaults), only used to turn an old fairy's level into tree points once. */
    private static final int[] OLD_LEVEL_XP = {100, 350, 800, 1500, 2500, 4000, 6000, 9000, 13000};

    /**
     * No migration from 0.12.x: the trees changed, so an older fairy keeps her name,
     * colour, trait, XP and happiness, but forgets her tree once and gets every point back to spend again.
 */
    private static FairyData fromStored(Stored s) {
        List<FairyProfile> roster = s.roster();
        Optional<UUID> leader = s.leader();
        boolean old = s.oldName().isPresent() || s.oldColor().isPresent() || s.oldXp().isPresent();
        if (roster.isEmpty() && (old || s.summoned())) {
            // kept from 0.8: a 0.7.0 fairy keeps name and colour; its old level becomes unspent points
            int oldXp = s.oldXp().orElse(0), level = 1;
            for (int t : OLD_LEVEL_XP) if (oldXp >= t) level++;
            UUID id = UUID.randomUUID();
            FairyProfile.Trait trait = FairyProfile.Trait.values()[Math.floorMod(id.hashCode(), FairyProfile.Trait.values().length)];
            List<String> disabled = s.oldFetch().orElse(true) ? List.of() : List.of(FairyTree.Ability.FETCH.key());
            roster = List.of(new FairyProfile(id, s.oldName().orElse(""), s.oldColor().orElse(FairyProfile.DEFAULT_COLOR), trait.key(), 0,
                    level, Map.of(), -1F, FairyProfile.DEFAULT_HAPPINESS, disabled, Map.of(), "", 0L, Map.of(), List.of()));
            leader = Optional.of(id);
        }
        if (s.version() < VERSION) roster = roster.stream().map(p -> p.forgetAll().withAway("", 0).withTimer("revive", 0)).toList();
        return new FairyData(s.summoned(), s.light(), s.marks(), s.ignore(), roster, leader, s.helpers(), VERSION);
    }

    public FairyData {
        marks = Map.copyOf(marks);
        ignore = List.copyOf(ignore);
        roster = List.copyOf(roster.size() > MAX_ROSTER ? roster.subList(0, MAX_ROSTER) : roster);
        helpers = List.copyOf(helpers.size() > MAX_OUT - 1 ? helpers.subList(0, MAX_OUT - 1) : helpers);
    }

    /** Fairies allowed out at once (config, 1 to 5). */
    public static int maxOut() {
        try { return Math.max(1, Math.min(MAX_OUT, Config.MAX_OUT.get())); } catch (IllegalStateException e) { return MAX_OUT; }
    }

    // ---- the first fairy, or the one acting right now

    /** The acting fairy if one is acting, else the first fairy out (or the first in the roster), or null if the player has none. */
    @Nullable
    public FairyProfile leaderProfile() {
        if (roster.isEmpty()) return null;
        UUID acting = Acting.current();
        if (acting != null) for (FairyProfile p : roster) if (p.id().equals(acting)) return p;
        return firstProfile();
    }

    /** The first fairy out (menu default, guide, light), ignoring who is acting. */
    @Nullable
    public FairyProfile firstProfile() {
        if (roster.isEmpty()) return null;
        if (leader.isPresent()) for (FairyProfile p : roster) if (p.id().equals(leader.get())) return p;
        return roster.get(0);
    }

    /** Makes sure the player has a fairy (a new one with a random trait if not). */
    public FairyData withFairy(RandomSource random) {
        if (firstProfile() != null) return this;
        FairyProfile p = FairyProfile.create(random);
        List<FairyProfile> r = new ArrayList<>(roster);
        r.add(p);
        return new FairyData(summoned, light, marks, ignore, r, Optional.of(p.id()), helpers, version);
    }

    /** Changes the acting fairy (or the first one when none acts). */
    public FairyData withLeader(UnaryOperator<FairyProfile> change) {
        FairyProfile cur = leaderProfile();
        return cur == null ? this : withProfile(cur.id(), change);
    }

    /** A fairy from the roster by id, or null. */
    @Nullable
    public FairyProfile profile(UUID id) {
        for (FairyProfile p : roster) if (p.id().equals(id)) return p;
        return null;
    }

    /** Changes one fairy of the roster. */
    public FairyData withProfile(UUID id, UnaryOperator<FairyProfile> change) {
        List<FairyProfile> r = new ArrayList<>(roster.size());
        for (FairyProfile p : roster) r.add(p.id().equals(id) ? change.apply(p) : p);
        return new FairyData(summoned, light, marks, ignore, r, leader, helpers, version);
    }

    /** Changes every fairy of the roster. */
    public FairyData withEveryProfile(UnaryOperator<FairyProfile> change) {
        return new FairyData(summoned, light, marks, ignore, roster.stream().map(change).toList(), leader, helpers, version);
    }

    /** Adds a newly befriended fairy; she is the first if she's the only one. Returns this unchanged when the roster is full. */
    public FairyData withNewFairy(FairyProfile p) {
        if (roster.size() >= MAX_ROSTER) return this;
        List<FairyProfile> r = new ArrayList<>(roster);
        r.add(p);
        return new FairyData(summoned, light, marks, ignore, r, firstProfile() == null ? Optional.of(p.id()) : leader, helpers, version);
    }

    /** 1.1.0: a fairy leaves the roster (said goodbye). If she was first, the next one out (or in the roster) becomes first. */
    public FairyData withoutFairy(UUID id) {
        if (profile(id) == null) return this;
        List<FairyProfile> r = new ArrayList<>(roster);
        r.removeIf(p -> p.id().equals(id));
        List<UUID> h = new ArrayList<>(helpers);
        h.remove(id);
        Optional<UUID> first = leader.filter(l -> !l.equals(id));
        if (first.isEmpty() && !h.isEmpty()) first = Optional.of(h.remove(0));
        if (first.isEmpty() && !r.isEmpty()) first = Optional.of(r.get(0).id());
        return new FairyData(summoned, light, marks, ignore, r, first, h, version);
    }

    /** The fairies chosen to be out, in order (first one first), whether or not they're away on a trip right now. */
    public List<UUID> chosenIds() {
        List<UUID> out = new ArrayList<>();
        FairyProfile first = firstProfile();
        if (first != null) out.add(first.id());
        for (UUID id : helpers) if (profile(id) != null && !out.contains(id)) out.add(id);
        return out.size() > maxOut() ? out.subList(0, maxOut()) : out;
    }

    /** Ids of every fairy out right now: chosen, and not away on a trip, resting or living at the fairy house. */
    public List<UUID> outIds() {
        if (!summoned) return List.of();
        List<UUID> out = new ArrayList<>();
        for (UUID id : chosenIds()) { FairyProfile p = profile(id); if (p != null && !p.isAway() && !p.isHome() && !"1".equals(p.extra("hiding"))) out.add(id); }
        return out;
    }

    public List<FairyProfile> outProfiles() { return outIds().stream().map(this::profile).toList(); }

    /** The fairies out besides the first (kept for older call sites). */
    public List<FairyProfile> helperProfiles() {
        List<FairyProfile> l = new ArrayList<>(outProfiles());
        if (!l.isEmpty()) l.remove(0);
        return l;
    }

    /**
     * Brings a fairy out or lets her rest. At most {@code general.maxOut} are chosen; the first one stays first unless she is
     * the one sent to rest. The last fairy can't be sent to rest here (use Stop or the bottle).
 */
    public FairyData withOut(UUID id, boolean out) {
        if (profile(id) == null) return this;
        List<UUID> ids = new ArrayList<>(chosenIds());
        if (out && !ids.contains(id)) { if (ids.size() >= maxOut()) return this; ids.add(id); }
        if (!out) { if (ids.size() <= 1 || !ids.contains(id)) return this; ids.remove(id); }
        UUID first = ids.get(0);
        List<UUID> rest = new ArrayList<>(ids.subList(1, ids.size()));
        return new FairyData(summoned, light, marks, ignore, roster, Optional.of(first), rest, version);
    }

    /** Makes this fairy the first one (she opens the menu, guides and carries the light). */
    public FairyData withFirst(UUID id) {
        if (profile(id) == null) return this;
        List<UUID> ids = new ArrayList<>(chosenIds());
        ids.remove(id);
        if (ids.size() >= maxOut()) ids = new ArrayList<>(ids.subList(0, maxOut() - 1));
        return new FairyData(summoned, light, marks, ignore, roster, Optional.of(id), ids, version);
    }

    public boolean chosen(UUID id) { return chosenIds().contains(id); }

    public String name() { FairyProfile p = leaderProfile(); return p == null ? "" : p.name(); }
    public int color() { FairyProfile p = leaderProfile(); return p == null ? DEFAULT_COLOR : p.color(); }

    public boolean has(FairyTree.Ability a) { FairyProfile p = leaderProfile(); return p != null && p.has(a); }
    public int tier(FairyTree.Branch b) { FairyProfile p = leaderProfile(); return p == null ? 0 : p.tier(b); }
    /** Highest tier of this branch among the fairies out. */
    public int bestTier(FairyTree.Branch b) { int t = 0; for (FairyProfile p : outProfiles()) t = Math.max(t, p.tier(b)); return t; }
    /** The acting (or first) fairy is away: resting after a sacrifice or on a trip. */
    public boolean resting() { FairyProfile p = leaderProfile(); return p != null && p.isAway(); }

    // ---- withers

    public FairyData withSummoned(boolean v) { return new FairyData(v, light, marks, ignore, roster, leader, helpers, version); }
    public FairyData withLight(boolean v) { return new FairyData(summoned, v, marks, ignore, roster, leader, helpers, version); }
    public FairyData withName(String v) { return withLeader(p -> p.withName(v)); }
    public FairyData withColor(int v) { return withLeader(p -> p.withColor(v)); }

    public FairyData withMark(String key, GlobalPos pos) {
        Map<String, GlobalPos> m = new TreeMap<>(marks);
        m.put(key, pos);
        return new FairyData(summoned, light, m, ignore, roster, leader, helpers, version);
    }

    public FairyData withoutMark(String key) {
        Map<String, GlobalPos> m = new TreeMap<>(marks);
        m.remove(key);
        return new FairyData(summoned, light, m, ignore, roster, leader, helpers, version);
    }

    public FairyData withIgnored(String id, boolean add) {
        java.util.TreeSet<String> set = new java.util.TreeSet<>(ignore);
        if (add) set.add(id); else set.remove(id);
        return new FairyData(summoned, light, marks, List.copyOf(set), roster, leader, helpers, version);
    }
}
