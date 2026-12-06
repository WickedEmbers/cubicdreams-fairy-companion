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
        TRAINING(Items.BOOK, 0xE8C15A),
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
     * Everything the fairy can do that a node unlocks. {@code branch == null} means always free (companion basics).
     * Phase 1 carries over the 0.7.0 abilities; later phases add the rest of the design.
 */
    public enum Ability {
        WARNINGS(null, 0),
        HAZARDS(Branch.HAZARDS, 1),
        FEATHERFALL(Branch.HAZARDS, 2),
        SNACKS(Branch.HAZARDS, 2),
        EMBER_VEIL(Branch.HAZARDS, 3),
        AIR_BUBBLE(Branch.HAZARDS, 3),
        ANTIDOTE(Branch.HAZARDS, 4),
        SAFE_HAVEN(Branch.HAZARDS, 5),
        WAYFINDER(Branch.EXPLORER, 1),
        DARK_SPOTS(Branch.EXPLORER, 1),
        BIOMES(Branch.EXPLORER, 2),
        TREASURE_SENSE(Branch.EXPLORER, 3),
        HIGHLIGHT(Branch.EXPLORER, 3),
        ORE_SIGHT(Branch.EXPLORER, 3),
        NIGHT_VISION(Branch.EXPLORER, 3),
        BUILDINGS(Branch.EXPLORER, 4),
        FIND_ANYTHING(Branch.EXPLORER, 5),
        ERRAND(Branch.EXPLORER, 5),
        MONSTERS(Branch.COMBAT, 1),          // Pester (and the sneaking-monster warnings)
        MONSTER_OUTLINES(Branch.COMBAT, 2),  // Mark
        THISTLEDOWN(Branch.COMBAT, 2),
        MEDDLE(Branch.COMBAT, 3),
        MAGELIGHT(Branch.COMBAT, 3),         // Magelight and fairy dust
        ZAP(Branch.COMBAT, 4),               // Sting
        SPECTRAL(Branch.COMBAT, 4),
        WILD_MAGIC(Branch.COMBAT, 5),
        FETCH(Branch.TRAINING, 1),
        ON_DUTY(Branch.TRAINING, 2),
        SHEAR(Branch.TRAINING, 2),
        HARVEST(Branch.TRAINING, 3),
        GROWTH_DUST(Branch.TRAINING, 3),
        XP_ORBS(Branch.TRAINING, 3),
        TIDY(Branch.TRAINING, 4),
        LUCK(Branch.TRAINING, 5),
        HEAL(Branch.HEALING, 1),
        SHIELD(Branch.HEALING, 2),           // Petal ward
        PET_CARE(Branch.HEALING, 3),         // Kindred Glow: pets and other players
        PETAL_HEARTS(Branch.HEALING, 3),
        HEARTSONG(Branch.HEALING, 4),
        REVIVE(Branch.HEALING, 5);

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

    /** Success chance of spells at a branch tier: a tier lifts everything below it. */
    public static double reliability(int tier) {
        var list = Config.RELIABILITY.get();
        if (list.isEmpty()) return 1.0;
        return list.get(Math.max(0, Math.min(list.size() - 1, tier - 1)));
    }

    private FairyTree() {}
}
