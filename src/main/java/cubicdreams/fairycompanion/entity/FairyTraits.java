package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.data.FairyProfile.Trait;
import net.minecraft.server.level.ServerLevel;

/**
 * What a fairy's trait changes (phase 5). Every trait has an upside and a downside, and none is better overall:
 * <ul>
 *   <li>Diligent: duty costs less and it earns more from its jobs; it plays fewer pranks but is less curious.</li>
 *   <li>Shy: warns about monsters from further away and perches more; takes on monsters only close by.</li>
 *   <li>Bold: takes on monsters from further away; warns about them later (only close ones).</li>
 *   <li>Cheeky: brings gifts more often; plays far more pranks and duty tires it sooner.</li>
 *   <li>Dreamy: refills fast at night and searches cheaply; slow to refill by day.</li>
 * </ul>
 */
public final class FairyTraits {
    private FairyTraits() {}

    public static double refill(Trait t, ServerLevel level) {
        if (t != Trait.DREAMY) return 1.0;
        return level.isNight() ? 1.5 : 0.85;
    }

    /** Multiplies the average minutes between pranks (more = fewer pranks). */
    public static double prankMinutes(Trait t) {
        return switch (t) { case CHEEKY -> 0.5; case DILIGENT -> 2.0; default -> 1.0; };
    }

    public static double dutyDrain(Trait t) {
        return switch (t) { case DILIGENT -> 0.75; case CHEEKY -> 1.2; default -> 1.0; };
    }

    public static double jobXp(Trait t) { return t == Trait.DILIGENT ? 1.5 : 1.0; }

    public static double curiosity(Trait t) { return t == Trait.DILIGENT ? 0.5 : t == Trait.CHEEKY ? 1.3 : 1.0; }

    public static double combatRadius(Trait t) {
        return switch (t) { case BOLD -> 1.25; case SHY -> 0.75; default -> 1.0; };
    }

    /** Added to the monster warning radius (blocks). */
    public static int warningRadius(Trait t) {
        return switch (t) { case SHY -> 6; case BOLD -> -6; default -> 0; };
    }

    public static double findCost(Trait t) { return t == Trait.DREAMY ? 0.7 : 1.0; }

    /** Multiplies the minutes between gifts (less = more often). */
    public static double giftMinutes(Trait t) { return t == Trait.CHEEKY ? 0.6 : 1.0; }

    public static double perchChance(Trait t) { return t == Trait.SHY ? 1.6 : 1.0; }
}
