package cubicdreams.fairycompanion.data;

import cubicdreams.fairycompanion.Config;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import javax.annotation.Nullable;
import java.util.Locale;

/**
 * The fairy's skill tree: five branches of five tiers. Every node is a whole tier (no filler nodes). A tier keeps the
 * abilities of the tiers below it and gently improves them. Names and descriptions live in the language file, so a
 * resource pack can rename them; numbers live in the server config.
 */
public final class FairyTree {
    public static final int TIERS = 5;
    public static final int NODES = 25;

    public enum Branch {
        COMPANION(Items.BOOK, 0xE8C15A),
        HEALING(Items.GOLDEN_APPLE, 0xF27C9B),
        HAZARDS(Items.LAVA_BUCKET, 0xF2D64B),
        COMBAT(Items.IRON_SWORD, 0xE0574F),
        EXPLORER(Items.COMPASS, 0x52C7B8);

        public final Item icon;
        public final int color;
        Branch(Item icon, int color) { this.icon = icon; this.color = color; }

        public String key() { return name().toLowerCase(Locale.ROOT); }
        public Component displayName() { return Component.translatable("branch.cubicdreams_fairy_companion." + key()); }
        /** Fits a small button (falls back to the full name). */
        public Component shortName() { return Component.translatableWithFallback("branch.cubicdreams_fairy_companion." + key() + ".short", displayName().getString()); }
        public Component tierName(int tier) { return Component.translatable("node.cubicdreams_fairy_companion." + key() + "." + tier); }
        public Component tierDescription(int tier) { return Component.translatable("node.cubicdreams_fairy_companion." + key() + "." + tier + ".desc"); }

        @Nullable
        public static Branch byKey(String key) {
            for (Branch b : values()) if (b.key().equals(key)) return b;
            return null;
        }
    }

    /**
     * Everything a fairy can do that a node unlocks, each with an on/off switch in the menu. {@code branch == null} means
     * every fairy has it.
 */
    public enum Ability {
        // always on, outside the trees
        WARNINGS(null, 0),           // gear about to break, hunger
        FAIRY_HOP(null, 0),
        FISH_BITE(null, 0),
        SHOO_PHANTOMS(null, 0),
        GRAVE_WATCH(null, 0),
        SNEEZES(null, 0),          // folklore: sneezes near iron
        CHATTER(null, 0),          // chatter lines and comments on the world
        // Companion
        FETCH(Branch.COMPANION, 1),
        FOCUS(Branch.COMPANION, 2),
        PLANTING(Branch.COMPANION, 2), // 0.33.0: saplings, small flowers and seeds lying on the ground
        FARM_HELP(Branch.COMPANION, 3),
        TIDY(Branch.COMPANION, 3),       // 0.36.0 (ability sweep): Tidy and Close doors at 3, Helping hand at 4 (was the other way)
        CLOSE_DOORS(Branch.COMPANION, 3),
        HELPING_HAND(Branch.COMPANION, 4),
        BIG_JOB(Branch.COMPANION, 5),
        // Healing and protection
        DEWDROP(Branch.HEALING, 1),
        BALM(Branch.HEALING, 2),
        WARD(Branch.HEALING, 2),
        HEARTSONG(Branch.HEALING, 3),
        ROOTED(Branch.HEALING, 3),       // 0.38.0 (review topic 8): Petal ward split into its own abilities
        BLOOM(Branch.HEALING, 4),
        PETAL_HEARTS(Branch.HEALING, 4),
        BLAST_GUARD(Branch.HEALING, 4),
        REKINDLE(Branch.HEALING, 5),
        // Hazards
        HAZARDS(Branch.HAZARDS, 1),      // 0.38.0 (review topic 9): drops only at 1, lava at 2, explosives at 3
        LIGHTS(Branch.HAZARDS, 1),
        DARK_SPOTS(Branch.HAZARDS, 1),   // 0.38.0: was Explorer 1
        LAVA(Branch.HAZARDS, 2),
        FEATHERFALL(Branch.HAZARDS, 2),
        AIR(Branch.HAZARDS, 2),
        WATCHFUL(Branch.HAZARDS, 3),
        MORSEL(Branch.HAZARDS, 3),       // 0.38.0: its own ability (was part of Watchful), so it can be switched off
        FORETHOUGHT(Branch.HAZARDS, 4),
        SAFE_HAVEN(Branch.HAZARDS, 5),
        // Combat
        PESTER(Branch.COMBAT, 1),
        ARCH_ENEMY(Branch.COMBAT, 1),
        MARK(Branch.COMBAT, 2),
        MEDDLE(Branch.COMBAT, 2),
        LURE(Branch.COMBAT, 2),          // 0.36.0 (sweep): was 3
        STING(Branch.COMBAT, 3),
        THISTLEDOWN(Branch.COMBAT, 3),
        HEX(Branch.COMBAT, 4),
        RALLY(Branch.COMBAT, 4),         // 0.36.0: replaces changing her enemy
        FIZZLE(Branch.COMBAT, 4),        // 0.36.0 (sweep): was 3
        SWARM(Branch.COMBAT, 5),
        WILD_MAGIC(Branch.COMBAT, 5),
        // Explorer
        WAYFINDER(Branch.EXPLORER, 1),
        BIOMES(Branch.EXPLORER, 2),
        TREASURE_HUNTER(Branch.EXPLORER, 2),
        BUILDINGS(Branch.EXPLORER, 3),
        FAIRY_RING(Branch.EXPLORER, 3),
        SIGHT(Branch.EXPLORER, 4),
        TREASURE_SENSE(Branch.EXPLORER, 4),
        FETCH_ITEM(Branch.EXPLORER, 5);

        @Nullable public final Branch branch;
        public final int tier;
        Ability(@Nullable Branch branch, int tier) { this.branch = branch; this.tier = tier; }

        public String key() { return name().toLowerCase(Locale.ROOT); }
        public Component displayName() { return Component.translatable("ability.cubicdreams_fairy_companion." + key()); }

        @Nullable
        public static Ability byKey(String key) {
            for (Ability a : values()) if (a.key().equals(key)) return a;
            return null;
        }
    }

    /** Whether this version already has the behaviour behind a node (the rest is learned now and works once added). */
    public static boolean implemented(Branch b, int tier) {
        for (Ability a : Ability.values()) if (a.branch == b && a.tier == tier) return true;
        return false;
    }

    /** Fairy XP needed for the k-th point earned (k from 1). */
    public static int costOfPoint(int k) {
        return Config.POINT_BASE.get() + Config.POINT_STEP.get() * (k - 1);
    }

    /** Points earned with this much fairy XP (not counting starting or bonus points), at most {@link #NODES}. */
    public static int pointsFor(int xp) {
        int points = 0;
        long need = 0;
        while (points < NODES) {
            need += costOfPoint(points + 1);
            if (xp < need) break;
            points++;
        }
        return points;
    }

    /** Fairy XP still needed for the next point, or -1 if every point is earned. */
    public static int xpToNextPoint(int xp) {
        int points = pointsFor(xp);
        if (points >= NODES) return -1;
        long need = 0;
        for (int k = 1; k <= points + 1; k++) need += costOfPoint(k);
        return (int) (need - xp);
    }

    /** Success chance of abilities at a branch tier (50 / 60 / 70 / 80 / 90 %): a tier lifts everything below it. Focus adds to it. */
    public static double reliability(int tier) {
        var list = Config.RELIABILITY.get();
        if (list.isEmpty()) return 1.0;
        return list.get(Math.max(0, Math.min(list.size() - 1, tier - 1)));
    }

    private FairyTree() {}
}
