package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.Config;
import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.FairyData;
import cubicdreams.fairycompanion.data.FairyProfile;
import cubicdreams.fairycompanion.data.FairyTree;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.UUID;

/**
 * Focus (Companion tier 2+): overdrive. No pranks, everything she does is better and more reliable, and she
 * tidies up after herself. It costs happiness only: it lasts about 1 / 2 / 3 / 5 minutes from full happiness (tiers 2 to 5).
 * It switches off by itself at 25% ("I'm tired") and again at 10% ("I'm so tired"); forcing it after that drains her to 0%
 * and she passes out into her bottle until cheered up.
 *
 * <p>Also here: hiding in her bottle at 0% happiness. A hiding fairy doesn't come out ({@link FairyData#outIds()}) until her
 * happiness is back to 10 (treats or a coax with the Fairy Bottle, or the fairy house).
 */
public final class FairyFocus {
    private FairyFocus() {}

    public static boolean on(FairyProfile p) { return "on".equals(p.extra("focus")) || "forced".equals(p.extra("focus")); }
    public static boolean hiding(FairyProfile p) { return "1".equals(p.extra("hiding")); }

    /** Focus bonus as a fraction (0.10 to 0.25), or 0 when Focus is off. */
    public static double bonus(FairyProfile p) {
        if (!on(p) || p.tier(FairyTree.Branch.COMPANION) < 2) return 0;
        return Config.byTier(Config.FOCUS_BONUS.get(), p.tier(FairyTree.Branch.COMPANION)) / 100.0;
    }

    /** The acting fairy's Focus multiplier for strengths and amounts (1.0 to 1.25). */
    public static double mult(ServerPlayer p) {
        FairyProfile q = p.getData(FairyCompanion.FAIRY_DATA).leaderProfile();
        return q == null ? 1.0 : 1.0 + bonus(q);
    }

    /** The menu button: switch Focus on or off for one fairy. */
    public static void toggle(ServerPlayer p, UUID id) {
        FairyProfile q = p.getData(FairyCompanion.FAIRY_DATA).profile(id);
        if (q == null || !q.has(FairyTree.Ability.FOCUS)) return;
        Component name = FairyManager.displayName(q.name());
        if (on(q)) {
            FairyManager.updateFairy(p, id, x -> x.withExtra("focus", ""));
            p.displayClientMessage(Component.translatable("message.cubicdreams_fairy_companion.focus_off", name), true);
            return;
        }
        String how = q.happiness() > 10 ? "on" : "forced";
        FairyManager.updateFairy(p, id, x -> x.withExtra("focus", how));
        p.displayClientMessage(Component.translatable(how.equals("on") ? "message.cubicdreams_fairy_companion.focus_on" : "message.cubicdreams_fairy_companion.focus_forced", name), true);
        FairyEntity f = FairyManager.entityOf(p, id);
        if (f != null) f.react(FairyEntity.Reaction.LEVEL_UP);
    }

    /** Once a second for every fairy: Focus drains happiness; hiding fairies come out again once cheered up. */
    static FairyProfile tickSecond(ServerPlayer p, FairyProfile q) {
        if (hiding(q)) return q.happiness() >= 10 ? q.withExtra("hiding", "") : q;
        if (!on(q)) return q;
        int tier = q.tier(FairyTree.Branch.COMPANION);
        double secs = Math.max(10, Config.byTier(Config.FOCUS_SECONDS.get(), tier));
        double drain = 75.0 / secs; // full to 25% in the tier's time
        // happiness is whole numbers: carry the fraction in a timer-free way by rolling the remainder
        int whole = (int) drain;
        if (p.getRandom().nextDouble() < drain - whole) whole++;
        int before = q.happiness(), after = Math.max(0, before - whole);
        FairyProfile n = q.withHappiness(after);
        Component name = FairyManager.displayName(q.name());
        boolean forced = "forced".equals(q.extra("focus"));
        if (!forced && before > 25 && after <= 25) {
            p.displayClientMessage(Component.translatable("message.cubicdreams_fairy_companion.focus_tired", name), true);
            return n.withExtra("focus", "");
        }
        if (!forced && before > 10 && after <= 10) {
            p.displayClientMessage(Component.translatable("message.cubicdreams_fairy_companion.focus_very_tired", name), true);
            return n.withExtra("focus", "");
        }
        if (after <= 0) {
            p.sendSystemMessage(Component.translatable("message.cubicdreams_fairy_companion.passed_out", name));
            return n.withExtra("focus", "").withExtra("hiding", "1");
        }
        return n;
    }

    /** Happiness reached 0 some other way (long neglect): she hides in her bottle. */
    static FairyProfile checkHide(ServerPlayer p, FairyProfile q) {
        if (q.happiness() <= 0 && !hiding(q)) {
            p.sendSystemMessage(Component.translatable("message.cubicdreams_fairy_companion.hiding", FairyManager.displayName(q.name())));
            return q.withExtra("hiding", "1").withExtra("focus", "");
        }
        return q;
    }

    /** The Fairy Bottle coaxes every hiding fairy: +4 happiness each (she comes out again at 10). */
    public static void coax(ServerPlayer p) {
        for (FairyProfile q : p.getData(FairyCompanion.FAIRY_DATA).roster()) {
            if (!hiding(q)) continue;
            FairyManager.updateFairy(p, q.id(), x -> x.withHappiness(x.happiness() + 4));
            int now = Math.min(100, q.happiness() + 4);
            p.displayClientMessage(Component.translatable(now >= 10 ? "message.cubicdreams_fairy_companion.coaxed_out" : "message.cubicdreams_fairy_companion.coax",
                    FairyManager.displayName(q.name()), now), true);
        }
    }
}
