package cubicdreams.fairycompanion.effect;

import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;

import javax.annotation.Nullable;

/**
 * Fairy effects ("no unexplained or permanent effects"). Everything a fairy gives you is cast visibly by
 * her and runs out. 0.24.0: no longer one Blessing bundle; each vanilla effect is hidden (no icon, no particles) and
 * shown by its own fairy mark, see {@link FairyEffects}.
 *
 * <p>Vanilla 1.21.1 hides effects without an icon from the corner of the screen but still lists them in the inventory; the
 * client mixin {@code EffectListMixin} hides them there too, so only the marks show.
 */
public final class FairyBlessing {
    private FairyBlessing() {}

    /**
     * Gives an effect for {@code ticks} (never shorter than one already running). 0.24.0: a vanilla effect is added hidden
     * with its own visible fairy mark ("Fairy Night Vision") of the same length and level; the mod's own effects (Steady,
     * Ethereal) show themselves.
 */
    public static void give(LivingEntity target, Holder<MobEffect> effect, int ticks, int amplifier, @Nullable net.minecraft.world.entity.Entity source) {
        if (ticks <= 0) return;
        MobEffectInstance had = target.getEffect(effect);
        if (had != null && had.getAmplifier() > amplifier && had.getDuration() > 20) return; // a stronger one is running
        Holder<MobEffect> mark = FairyEffects.markFor(effect);
        boolean own = effect.is(FairyEffects.STEADY) || effect.is(FairyEffects.ETHEREAL);
        target.addEffect(new MobEffectInstance(effect, ticks, amplifier, false, false, own), source);
        if (mark != null) target.addEffect(new MobEffectInstance(mark, ticks, amplifier, false, false, true), source);
    }


    /** Whether this player has the hidden effect from a fairy right now. */
    public static boolean has(LivingEntity e, Holder<MobEffect> effect) { return e.hasEffect(effect); }

    /** 0.40.2: ticks after Rekindle in which acting doesn't end the ethereal state, so a stray click can't break it. */
    public static final int ETHEREAL_GRACE = 100;

    /** Ends the ethereal state (Rekindle) with a little message, when the player acts (not in its first {@link #ETHEREAL_GRACE} ticks). */
    private static void endEthereal(Player p) {
        if (p instanceof ServerPlayer sp && sp.getEffect(FairyEffects.ETHEREAL) instanceof net.minecraft.world.effect.MobEffectInstance e
                && e.getDuration() <= cubicdreams.fairycompanion.Config.ETHEREAL_SECONDS.get() * 20 - ETHEREAL_GRACE) { // 0.40.2: the first 5 s hold, whatever you do
            sp.removeEffect(FairyEffects.ETHEREAL);
            sp.displayClientMessage(cubicdreams.fairycompanion.entity.FairyVoice.msg("message.cubicdreams_fairy_companion.ethereal_end"), true);
        }
    }

    public static void registerEvents(IEventBus bus) {
        // ethereal: monsters can't pick you as a target or hurt you
        bus.addListener((LivingChangeTargetEvent e) -> {
            if (e.getNewAboutToBeSetTarget() instanceof Player p && p.hasEffect(FairyEffects.ETHEREAL) && e.getEntity() instanceof Mob) e.setCanceled(true);
        });
        bus.addListener((LivingIncomingDamageEvent e) -> {
            LivingEntity v = e.getEntity();
            if (v instanceof Player p && p.hasEffect(FairyEffects.ETHEREAL) && e.getSource().getEntity() instanceof Mob
                    && !e.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) { e.setCanceled(true); return; }
            // Petal ward from Healing 4 (Steady II): explosions hurt half as much
            MobEffectInstance s = v.getEffect(FairyEffects.STEADY);
            if (s != null && s.getAmplifier() >= 1 && e.getSource().is(DamageTypeTags.IS_EXPLOSION)) e.setAmount(e.getAmount() * 0.5F);
        });
        // attacking, breaking, placing or using anything ends it
        bus.addListener((AttackEntityEvent e) -> endEthereal(e.getEntity()));
        bus.addListener((BlockEvent.BreakEvent e) -> { if (!cubicdreams.fairycompanion.entity.FairyClaims.asking()) endEthereal(e.getPlayer()); });
        bus.addListener((BlockEvent.EntityPlaceEvent e) -> { if (e.getEntity() instanceof Player p) endEthereal(p); });
        bus.addListener((PlayerInteractEvent.RightClickBlock e) -> endEthereal(e.getEntity()));
        bus.addListener((PlayerInteractEvent.RightClickItem e) -> endEthereal(e.getEntity()));
        bus.addListener((PlayerInteractEvent.EntityInteract e) -> endEthereal(e.getEntity()));
    }
}
