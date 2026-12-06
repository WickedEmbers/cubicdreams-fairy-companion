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
 * Fairy's Blessing ("no unexplained or permanent effects"). Everything a fairy gives you is cast
 * visibly by her and added here as a hidden effect (no icon, no particles); one Blessing icon shows that something is
 * active and its tooltip in the inventory lists what (client: FairyBlessingClient). Every effect runs out.
 *
 * <p>Vanilla 1.21.1 hides effects without an icon from the corner of the screen but still lists them in the inventory; the
 * client mixin {@code EffectListMixin} hides them there too (build check).
 */
public final class FairyBlessing {
    private FairyBlessing() {}

    /** Gives a hidden effect for {@code ticks} (never shorter than one already running) and keeps the Blessing icon up as long. */
    public static void give(LivingEntity target, Holder<MobEffect> effect, int ticks, int amplifier, @Nullable net.minecraft.world.entity.Entity source) {
        if (ticks <= 0) return;
        MobEffectInstance had = target.getEffect(effect);
        if (had != null && had.getAmplifier() > amplifier && had.getDuration() > 20) return; // a stronger one is running
        target.addEffect(new MobEffectInstance(effect, ticks, amplifier, false, false, false), source);
        MobEffectInstance b = target.getEffect(FairyEffects.BLESSING);
        if (b == null || b.getDuration() < ticks)
            target.addEffect(new MobEffectInstance(FairyEffects.BLESSING, ticks, 0, false, false, true), source);
    }

    /** Whether this player has the hidden effect from a fairy right now. */
    public static boolean has(LivingEntity e, Holder<MobEffect> effect) { return e.hasEffect(effect); }

    /** Ends the ethereal state (Rekindle) with a little message, when the player acts. */
    private static void endEthereal(Player p) {
        if (p instanceof ServerPlayer sp && sp.hasEffect(FairyEffects.ETHEREAL)) {
            sp.removeEffect(FairyEffects.ETHEREAL);
            sp.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.cubicdreams_fairy_companion.ethereal_end"), true);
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
        bus.addListener((BlockEvent.BreakEvent e) -> endEthereal(e.getPlayer()));
        bus.addListener((BlockEvent.EntityPlaceEvent e) -> { if (e.getEntity() instanceof Player p) endEthereal(p); });
        bus.addListener((PlayerInteractEvent.RightClickBlock e) -> endEthereal(e.getEntity()));
        bus.addListener((PlayerInteractEvent.RightClickItem e) -> endEthereal(e.getEntity()));
        bus.addListener((PlayerInteractEvent.EntityInteract e) -> endEthereal(e.getEntity()));
    }
}
