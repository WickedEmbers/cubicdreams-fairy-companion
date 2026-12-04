package cubicdreams.fairycompanion.data;

import cubicdreams.fairycompanion.Config;
import net.minecraft.network.chat.Component;

import java.util.List;

/** Fairy levels and what each one unlocks. Thresholds are total fairy XP points and come from the config. */
public final class FairyLevels {
    public static final int MAX_LEVEL = 10;

    /** Abilities in unlock order. Stage 1 behaviour (following, light, personality) is always on. */
    public enum Ability {
        WARNINGS(1), HAZARDS(1), WAYFINDER(2), DARK_SPOTS(2), TREASURE_SENSE(3), MONSTERS(3), FETCH(4), HIGHLIGHT(5), MONSTER_OUTLINES(6), HEAL(4), PET_CARE(5), HARVEST(6), SHIELD(7), ZAP(8), REVIVE(10);

        public final int defaultLevel;
        Ability(int defaultLevel) { this.defaultLevel = defaultLevel; }

        public int level() {
            return switch (this) {
                case WARNINGS -> Config.LEVEL_WARNINGS.get();
                case WAYFINDER -> Config.LEVEL_WAYFINDER.get();
                case TREASURE_SENSE -> Config.LEVEL_TREASURE_SENSE.get();
                case HAZARDS -> Config.LEVEL_HAZARDS.get();
                case DARK_SPOTS -> Config.LEVEL_DARK_SPOTS.get();
                case FETCH -> Config.LEVEL_FETCH.get();
                case HIGHLIGHT -> Config.LEVEL_HIGHLIGHT.get();
                case MONSTERS -> Config.LEVEL_MONSTERS.get();
                case MONSTER_OUTLINES -> Config.LEVEL_MONSTER_OUTLINES.get();
                case HEAL -> Config.LEVEL_HEAL.get();
                case PET_CARE -> Config.LEVEL_PET_CARE.get();
                case HARVEST -> Config.LEVEL_HARVEST.get();
                case SHIELD -> Config.LEVEL_SHIELD.get();
                case ZAP -> Config.LEVEL_ZAP.get();
                case REVIVE -> Config.LEVEL_REVIVE.get();
            };
        }

        /** All abilities, lowest unlock level first. */
        public static List<Ability> byLevel() {
            return java.util.Arrays.stream(values()).sorted(java.util.Comparator.comparingInt(Ability::level)).toList();
        }

        public Component displayName() {
            return Component.translatable("ability.cubicdreams_fairy_companion." + name().toLowerCase(java.util.Locale.ROOT));
        }
    }

    private FairyLevels() {}

    /** XP needed to reach each level, index 0 = level 2. */
    public static List<? extends Integer> thresholds() {
        return Config.LEVEL_XP.get();
    }

    public static int levelFor(int xp) {
        int level = 1;
        for (int t : thresholds()) {
            if (xp >= t && level < MAX_LEVEL) level++;
            else break;
        }
        return level;
    }

    /** Total XP needed for the next level, or -1 at the top. */
    public static int xpForNext(int level) {
        List<? extends Integer> t = thresholds();
        return level - 1 < t.size() && level < MAX_LEVEL ? t.get(level - 1) : -1;
    }

    public static boolean has(int level, Ability a) {
        return level >= a.level();
    }

    /** Vanilla XP points needed to go from level {@code from} to level {@code to} (player experience curve). */
    public static long playerPointsBetween(int from, int to) {
        long sum = 0;
        for (int l = from; l < to; l++) sum += l >= 30 ? 112 + (l - 30) * 9 : l >= 15 ? 37 + (l - 15) * 5 : 7 + l * 2;
        return sum;
    }
}
