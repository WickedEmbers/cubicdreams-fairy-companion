package cubicdreams.fairycompanion.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import cubicdreams.fairycompanion.Config;
import net.minecraft.core.UUIDUtil;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

/**
 * One fairy: who it is and what it has learned. A player keeps all their fairies in {@link FairyData#roster()}; they are
 * never stored only inside an item, so a lost jar can never lose a trained fairy.
 *
 * @param xp         the fairy's own experience from time together and from its jobs; never goes down; earns tree points
 * @param bonusPoints points given outside the XP curve (starting point, migration from 0.7.0, admin command)
 * @param tiers      learned tier per branch key (0 to 5)
 * @param sparkle    current energy
 * @param happiness  0 (very sad) to 100 (overjoyed)
 * @param disabled   ability keys switched off in the menu
 * @param reviveReadyAt overworld game time from which Rekindle can be cast again
 */
public record FairyProfile(UUID id, String name, int color, String trait, int xp, int bonusPoints, Map<String, Integer> tiers,
                           float sparkle, int happiness, List<String> disabled, long reviveReadyAt) {
    public static final int DEFAULT_COLOR = 0x9FE8FF;
    public static final int DEFAULT_HAPPINESS = 70;

    public enum Trait {
        DILIGENT, SHY, BOLD, CHEEKY, DREAMY;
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
            Codec.INT.optionalFieldOf("happiness", DEFAULT_HAPPINESS).forGetter(FairyProfile::happiness),
            Codec.STRING.listOf().optionalFieldOf("disabled", List.of()).forGetter(FairyProfile::disabled),
            Codec.LONG.optionalFieldOf("reviveReadyAt", 0L).forGetter(FairyProfile::reviveReadyAt)
    ).apply(i, FairyProfile::new));

    public FairyProfile {
        tiers = Map.copyOf(tiers);
        disabled = List.copyOf(disabled);
        xp = Math.max(0, xp);
        happiness = Mth.clamp(happiness, 0, 100);
    }

    /** A brand-new fairy with a random trait and its starting points. */
    public static FairyProfile create(RandomSource random) {
        Trait t = Trait.values()[random.nextInt(Trait.values().length)];
        return new FairyProfile(UUID.randomUUID(), "", DEFAULT_COLOR, t.key(), 0, Config.STARTING_POINTS.get(), Map.of(),
                -1F, DEFAULT_HAPPINESS, List.of(), 0L);
    }

    public Trait traitEnum() {
        for (Trait t : Trait.values()) if (t.key().equals(trait)) return t;
        return Trait.DILIGENT;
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
        if (a.branch == null) return true;
        return tier(a.branch) >= a.tier && !disabled.contains(a.key());
    }

    /** Learned, whether or not it is switched off. */
    public boolean knows(FairyTree.Ability a) { return a.branch == null || tier(a.branch) >= a.tier; }

    public FairyProfile learn(FairyTree.Branch b) {
        if (availablePoints() <= 0 || tier(b) >= FairyTree.TIERS) return this;
        Map<String, Integer> m = new TreeMap<>(tiers);
        m.put(b.key(), tier(b) + 1);
        return new FairyProfile(id, name, color, trait, xp, bonusPoints, m, sparkle, happiness, disabled, reviveReadyAt);
    }

    /** Forgets everything learned (the points come back). */
    public FairyProfile forgetAll() {
        return new FairyProfile(id, name, color, trait, xp, bonusPoints, Map.of(), Math.min(sparkle, maxSparkleFor(0)), happiness, disabled, reviveReadyAt);
    }

    // ---- sparkle

    private static float maxSparkleFor(int spent) {
        return (float) (Config.SPARKLE_BASE.get() + Config.SPARKLE_PER_NODE.get() * spent);
    }

    public float maxSparkle() { return maxSparkleFor(spentPoints()); }

    /** Current sparkle; a fairy that has never been saved starts full. */
    public float currentSparkle() { return sparkle < 0 ? maxSparkle() : Math.min(sparkle, maxSparkle()); }

    public float sparkleFraction() { return Mth.clamp(currentSparkle() / Math.max(1F, maxSparkle()), 0F, 1F); }

    // ---- withers

    public FairyProfile withName(String v) { return new FairyProfile(id, v, color, trait, xp, bonusPoints, tiers, sparkle, happiness, disabled, reviveReadyAt); }
    public FairyProfile withColor(int v) { return new FairyProfile(id, name, v & 0xFFFFFF, trait, xp, bonusPoints, tiers, sparkle, happiness, disabled, reviveReadyAt); }
    public FairyProfile addXp(int v) { return new FairyProfile(id, name, color, trait, (int) Math.min(Integer.MAX_VALUE, (long) xp + Math.max(0, v)), bonusPoints, tiers, sparkle, happiness, disabled, reviveReadyAt); }
    public FairyProfile addBonusPoints(int v) { return new FairyProfile(id, name, color, trait, xp, Math.max(0, bonusPoints + v), tiers, sparkle, happiness, disabled, reviveReadyAt); }
    public FairyProfile withSparkle(float v) { return new FairyProfile(id, name, color, trait, xp, bonusPoints, tiers, Mth.clamp(v, 0F, maxSparkle()), happiness, disabled, reviveReadyAt); }
    public FairyProfile withTrait(Trait v) { return new FairyProfile(id, name, color, v.key(), xp, bonusPoints, tiers, sparkle, happiness, disabled, reviveReadyAt); }
    public FairyProfile withHappiness(int v) { return new FairyProfile(id, name, color, trait, xp, bonusPoints, tiers, sparkle, v, disabled, reviveReadyAt); }
    public FairyProfile withReviveReadyAt(long v) { return new FairyProfile(id, name, color, trait, xp, bonusPoints, tiers, sparkle, happiness, disabled, v); }

    public FairyProfile withEnabled(FairyTree.Ability a, boolean on) {
        java.util.TreeSet<String> set = new java.util.TreeSet<>(disabled);
        if (on) set.remove(a.key()); else set.add(a.key());
        return new FairyProfile(id, name, color, trait, xp, bonusPoints, tiers, sparkle, happiness, List.copyOf(set), reviveReadyAt);
    }

    /** Learned tiers as an enum map (for the menu). */
    public Map<FairyTree.Branch, Integer> tierMap() {
        Map<FairyTree.Branch, Integer> m = new EnumMap<>(FairyTree.Branch.class);
        for (FairyTree.Branch b : FairyTree.Branch.values()) m.put(b, tier(b));
        return m;
    }
}
