package cubicdreams.fairycompanion.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import cubicdreams.fairycompanion.Config;
import net.minecraft.core.UUIDUtil;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

/**
 * One fairy: who she is and what she has learned. Since 1.0 every fairy is her own companion with her own tree, sparkle,
 * cooldowns and trips. A player keeps all their fairies in {@link FairyData#roster()}; they are never stored only inside an
 * item or a block, so nothing can lose a trained fairy.
 *
 * @param xp          the fairy's own experience from time together and from her jobs; never goes down; earns tree points
 * @param bonusPoints points given outside the XP curve (starting point, admin command)
 * @param tiers       learned tier per branch key (0 to 5)
 * @param sparkle     current energy (-1 = full)
 * @param happiness   0 (hides in her bottle) to 100 (overjoyed)
 * @param disabled    ability keys switched off in the menu
 * @param timers      named times, all in overworld game time: when a cooldown ends ("revive", "reset", "bigjob", ...)
 * @param away        why she isn't with you: "" (here or parked), "rest" (after a sacrifice), "treasure", "fetch", "home"
 * @param awayTicks   online ticks until she's back from "rest", "treasure" or "fetch"
 * @param extra       small named settings: "style" (guard, hunter, trickster), "arch" (arch enemy entity id), "fetch" (item id) ...
 * @param finds       items she brought back from a trip and holds until you take them
 */
public record FairyProfile(UUID id, String name, int color, String trait, int xp, int bonusPoints, Map<String, Integer> tiers,
                           float sparkle, int happiness, List<String> disabled, Map<String, Long> timers, String away, long awayTicks,
                           Map<String, String> extra, List<ItemStack> finds) {
    public static final int DEFAULT_COLOR = 0x9FE8FF;
    public static final int DEFAULT_HAPPINESS = 50; // 0.36.0: new fairies start as troublemakers (was 70)
    /** The saved-data default stays 70: the codec leaves out a value equal to its default, so older saves at 70 must still read 70. */
    private static final int SAVED_DEFAULT_HAPPINESS = 70;

    public enum Trait {
        DILIGENT, SHY, BOLD, CHEEKY, DREAMY;
        public String key() { return name().toLowerCase(Locale.ROOT); }
    }

    /** Fighting style (Combat, chosen in the menu). */
    public enum Style {
        GUARD, HUNTER, TRICKSTER;
        public String key() { return name().toLowerCase(Locale.ROOT); }
    }

    public static final Codec<FairyProfile> CODEC = RecordCodecBuilder.create(i -> i.group(
            UUIDUtil.CODEC.fieldOf("id").forGetter(FairyProfile::id),
            Codec.STRING.optionalFieldOf("name", "").forGetter(FairyProfile::name),
            Codec.INT.optionalFieldOf("color", DEFAULT_COLOR).forGetter(FairyProfile::color),
            Codec.STRING.optionalFieldOf("trait", Trait.DILIGENT.key()).forGetter(FairyProfile::trait),
            Codec.INT.optionalFieldOf("xp", 0).forGetter(FairyProfile::xp),
            Codec.INT.optionalFieldOf("bonusPoints", 0).forGetter(FairyProfile::bonusPoints),
            Codec.unboundedMap(Codec.STRING, Codec.INT).optionalFieldOf("tiers", Map.of()).forGetter(FairyProfile::tiers),
            Codec.FLOAT.optionalFieldOf("sparkle", -1F).forGetter(FairyProfile::sparkle),
            Codec.INT.optionalFieldOf("happiness", SAVED_DEFAULT_HAPPINESS).forGetter(FairyProfile::happiness),
            Codec.STRING.listOf().optionalFieldOf("disabled", List.of()).forGetter(FairyProfile::disabled),
            Codec.unboundedMap(Codec.STRING, Codec.LONG).optionalFieldOf("timers", Map.of()).forGetter(FairyProfile::timers),
            Codec.STRING.optionalFieldOf("away", "").forGetter(FairyProfile::away),
            Codec.LONG.optionalFieldOf("awayTicks", 0L).forGetter(FairyProfile::awayTicks),
            Codec.unboundedMap(Codec.STRING, Codec.STRING).optionalFieldOf("extra", Map.of()).forGetter(FairyProfile::extra),
            ItemStack.OPTIONAL_CODEC.listOf().optionalFieldOf("finds", List.of()).forGetter(FairyProfile::finds)
    ).apply(i, FairyProfile::new));

    public FairyProfile {
        tiers = Map.copyOf(tiers);
        disabled = List.copyOf(disabled);
        timers = Map.copyOf(timers);
        extra = Map.copyOf(extra);
        finds = finds.stream().filter(s -> !s.isEmpty()).map(ItemStack::copy).toList();
        xp = Math.max(0, xp);
        happiness = Mth.clamp(happiness, 0, 100);
        awayTicks = Math.max(0, awayTicks);
        if (away == null) away = "";
    }

    /** A brand-new fairy with a random trait and her starting points. */
    public static FairyProfile create(RandomSource random) {
        Trait t = Trait.values()[random.nextInt(Trait.values().length)];
        return new FairyProfile(UUID.randomUUID(), "", DEFAULT_COLOR, t.key(), 0, Config.STARTING_POINTS.get(), Map.of(),
                -1F, DEFAULT_HAPPINESS, List.of(), Map.of(), "", 0L, Map.of(), List.of());
    }

    public Trait traitEnum() {
        for (Trait t : Trait.values()) if (t.key().equals(trait)) return t;
        return Trait.DILIGENT;
    }

    public Style style() {
        String s = extra.getOrDefault("style", "");
        for (Style v : Style.values()) if (v.key().equals(s)) return v;
        return Style.GUARD;
    }

    // ---- tree

    public int tier(FairyTree.Branch b) { return Mth.clamp(tiers.getOrDefault(b.key(), 0), 0, FairyTree.TIERS); }

    public int spentPoints() {
        int sum = 0;
        for (FairyTree.Branch b : FairyTree.Branch.values()) sum += tier(b);
        return sum;
    }

    public int earnedPoints() { return Math.min(FairyTree.NODES, FairyTree.pointsFor(xp) + bonusPoints); }

    public int availablePoints() { return Math.max(0, earnedPoints() - spentPoints()); }

    public boolean has(FairyTree.Ability a) {
        if (a.branch == null) return !disabled.contains(a.key());
        return tier(a.branch) >= a.tier && !disabled.contains(a.key());
    }

    /** Learned, whether or not it is switched off. */
    public boolean knows(FairyTree.Ability a) { return a.branch == null || tier(a.branch) >= a.tier; }

    public FairyProfile learn(FairyTree.Branch b) {
        if (availablePoints() <= 0 || tier(b) >= FairyTree.TIERS) return this;
        Map<String, Integer> m = new TreeMap<>(tiers);
        m.put(b.key(), tier(b) + 1);
        return withTiers(m);
    }

    /** Forgets everything learned (the points come back). */
    public FairyProfile forgetAll() {
        FairyProfile p = withTiers(Map.of());
        return p.withSparkle(Math.min(currentSparkle(), p.maxSparkle()));
    }

    // ---- sparkle

    private static float maxSparkleFor(int spent) {
        return (float) (Config.SPARKLE_BASE.get() + Config.SPARKLE_PER_NODE.get() * spent);
    }

    public float maxSparkle() { return maxSparkleFor(spentPoints()); }

    /** Current sparkle; a fairy that has never been saved starts full. */
    public float currentSparkle() { return sparkle < 0 ? maxSparkle() : Math.min(sparkle, maxSparkle()); }

    public float sparkleFraction() { return Mth.clamp(currentSparkle() / Math.max(1F, maxSparkle()), 0F, 1F); }

    // ---- timers and trips

    public long timer(String key) { return timers.getOrDefault(key, 0L); }
    /** Whether the cooldown named {@code key} has run out at game time {@code now}. */
    public boolean ready(String key, long now) { return now >= timer(key); }
    public long reviveReadyAt() { return timer("revive"); }
    /** Away on a trip or resting after a sacrifice (not "home", which is the fairy house). */
    public boolean isAway() { return awayTicks > 0 && !away.isEmpty() && !"home".equals(away); }
    public boolean isHome() { return "home".equals(away); }
    public String extra(String key) { return extra.getOrDefault(key, ""); }

    // ---- withers

    private FairyProfile withTiers(Map<String, Integer> t) { return new FairyProfile(id, name, color, trait, xp, bonusPoints, t, sparkle, happiness, disabled, timers, away, awayTicks, extra, finds); }
    public FairyProfile withName(String v) { return new FairyProfile(id, v, color, trait, xp, bonusPoints, tiers, sparkle, happiness, disabled, timers, away, awayTicks, extra, finds); }
    public FairyProfile withColor(int v) { return new FairyProfile(id, name, v & 0xFFFFFF, trait, xp, bonusPoints, tiers, sparkle, happiness, disabled, timers, away, awayTicks, extra, finds); }
    public FairyProfile addXp(int v) { return new FairyProfile(id, name, color, trait, (int) Math.min(Integer.MAX_VALUE, (long) xp + Math.max(0, v)), bonusPoints, tiers, sparkle, happiness, disabled, timers, away, awayTicks, extra, finds); }
    public FairyProfile addBonusPoints(int v) { return new FairyProfile(id, name, color, trait, xp, Math.max(0, bonusPoints + v), tiers, sparkle, happiness, disabled, timers, away, awayTicks, extra, finds); }
    public FairyProfile withSparkle(float v) { return new FairyProfile(id, name, color, trait, xp, bonusPoints, tiers, Mth.clamp(v, 0F, maxSparkle()), happiness, disabled, timers, away, awayTicks, extra, finds); }
    public FairyProfile withTrait(Trait v) { return new FairyProfile(id, name, color, v.key(), xp, bonusPoints, tiers, sparkle, happiness, disabled, timers, away, awayTicks, extra, finds); }
    public FairyProfile withHappiness(int v) { return new FairyProfile(id, name, color, trait, xp, bonusPoints, tiers, sparkle, v, disabled, timers, away, awayTicks, extra, finds); }
    public FairyProfile withReviveReadyAt(long v) { return withTimer("revive", v); }
    public FairyProfile withAway(String why, long ticks) { return new FairyProfile(id, name, color, trait, xp, bonusPoints, tiers, sparkle, happiness, disabled, timers, why == null ? "" : why, ticks, extra, finds); }
    public FairyProfile withFinds(List<ItemStack> v) { return new FairyProfile(id, name, color, trait, xp, bonusPoints, tiers, sparkle, happiness, disabled, timers, away, awayTicks, extra, v); }

    /** Saved as a pair in the existing long map. Only the end is a game time.
     * Old profiles have no end, so their first award opens a new window. */
    public FairyProfile withTogetherXp(long end, long hundredths) {
        return withTimer("togetherEnd", end).withTimer("togetherHundredths", hundredths);
    }

    public FairyProfile withTimer(String key, long at) {
        Map<String, Long> m = new TreeMap<>(timers);
        if (at <= 0) m.remove(key); else m.put(key, at);
        return new FairyProfile(id, name, color, trait, xp, bonusPoints, tiers, sparkle, happiness, disabled, m, away, awayTicks, extra, finds);
    }

    public FairyProfile withExtra(String key, String value) {
        Map<String, String> m = new TreeMap<>(extra);
        if (value == null || value.isEmpty()) m.remove(key); else m.put(key, value);
        return new FairyProfile(id, name, color, trait, xp, bonusPoints, tiers, sparkle, happiness, disabled, timers, away, awayTicks, m, finds);
    }

    public FairyProfile withStyle(Style s) { return withExtra("style", s.key()); }

    public FairyProfile withEnabled(FairyTree.Ability a, boolean on) {
        java.util.TreeSet<String> set = new java.util.TreeSet<>(disabled);
        if (on) set.remove(a.key()); else set.add(a.key());
        return new FairyProfile(id, name, color, trait, xp, bonusPoints, tiers, sparkle, happiness, List.copyOf(set), timers, away, awayTicks, extra, finds);
    }

    public FairyProfile addFind(ItemStack s) {
        List<ItemStack> l = new ArrayList<>(finds);
        l.add(s.copy());
        return withFinds(l);
    }

    /** Learned tiers as an enum map (for the menu). */
    public Map<FairyTree.Branch, Integer> tierMap() {
        Map<FairyTree.Branch, Integer> m = new EnumMap<>(FairyTree.Branch.class);
        for (FairyTree.Branch b : FairyTree.Branch.values()) m.put(b, tier(b));
        return m;
    }
}
