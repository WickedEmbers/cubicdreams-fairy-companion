package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.Config;
import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.FairyData;
import cubicdreams.fairycompanion.data.FairyLevels;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Stage 5 spells. They spend the owner's own XP points (option A of the plan: feeding levels the fairy up for good,
 * abilities cost XP each time). Everything runs on the server every 10 ticks per player.
 */
public final class FairySpells {
    private static final class Memory {
        long nextHeal, nextShield, nextZap, nextNeedXp;
        final Map<UUID, Long> nextPet = new HashMap<>();
    }

    private static final Map<UUID, Memory> MEMORY = new HashMap<>();

    private FairySpells() {}

    public static void forget(UUID player) { MEMORY.remove(player); }
    public static void forgetAll() { MEMORY.clear(); }

    /** The player's XP as points (levels and the bar together). */
    public static int points(Player p) {
        long sum = FairyLevels.playerPointsBetween(0, p.experienceLevel) + Math.round(p.experienceProgress * p.getXpNeededForNextLevel());
        return (int) Math.min(Integer.MAX_VALUE, sum);
    }

    private static boolean pay(ServerPlayer p, FairyEntity f, Memory m, long now, int cost) {
        if (cost <= 0) return true;
        if (points(p) >= cost) { p.giveExperiencePoints(-cost); return true; }
        if (now >= m.nextNeedXp) {
            m.nextNeedXp = now + 1200;
            p.displayClientMessage(Component.translatable("message.cubicdreams_fairy_companion.need_xp", f.getDisplayName(), cost), true);
        }
        return false;
    }

    public static void check(ServerPlayer p) {
        FairyEntity f = FairyManager.get(p);
        FairyData data = p.getData(FairyCompanion.FAIRY_DATA);
        if (f == null || !data.spells() || !p.isAlive() || p.isCreative() || p.isSpectator()) return;
        int level = data.level();
        long now = p.serverLevel().getGameTime();
        Memory m = MEMORY.computeIfAbsent(p.getUUID(), k -> new Memory());
        long ready = data.reviveReadyAt();
        if (ready > 0 && p.server.overworld().getGameTime() >= ready) {
            p.setData(FairyCompanion.FAIRY_DATA, data.withReviveReadyAt(0));
            p.displayClientMessage(Component.translatable("message.cubicdreams_fairy_companion.revive_ready", f.getDisplayName()), true);
        }

        // heal: low health
        if (Config.HEAL.get() && FairyLevels.has(level, FairyLevels.Ability.HEAL) && now >= m.nextHeal
                && p.getHealth() <= p.getMaxHealth() * Config.HEAL_BELOW.get()) {
            int cost = Config.HEAL_COST.get();
            if (pay(p, f, m, now, cost)) {
                p.heal(Config.HEAL_AMOUNT.get());
                m.nextHeal = now + Config.HEAL_COOLDOWN.get() * 20L;
                f.castOn(p, FairyEntity.Spell.HEAL);
                p.displayClientMessage(Component.translatable("message.cubicdreams_fairy_companion.healed", f.getDisplayName(), cost), true);
            }
        }

        LivingEntity attacker = recentAttacker(p);

        // shield: monsters are hurting you and you're below 70%
        if (Config.SHIELD.get() && FairyLevels.has(level, FairyLevels.Ability.SHIELD) && now >= m.nextShield && attacker != null
                && p.getHealth() < p.getMaxHealth() * 0.7F && !p.hasEffect(MobEffects.DAMAGE_RESISTANCE)) {
            int cost = Config.SHIELD_COST.get();
            if (pay(p, f, m, now, cost)) {
                p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 160, 0, false, true, true), f);
                m.nextShield = now + Config.SHIELD_COOLDOWN.get() * 20L;
                f.castOn(p, FairyEntity.Spell.SHIELD);
                p.displayClientMessage(Component.translatable("message.cubicdreams_fairy_companion.shielded", f.getDisplayName(), cost), true);
            }
        }

        // zap: the monster attacking you (or the one you're fighting, if it's after you)
        if (Config.ZAP.get() && FairyLevels.has(level, FairyLevels.Ability.ZAP) && now >= m.nextZap) {
            LivingEntity target = attacker != null ? attacker : foughtMonster(p);
            if (target != null && pay(p, f, m, now, Config.ZAP_COST.get())) {
                m.nextZap = now + Config.ZAP_INTERVAL.get();
                f.castOn(target, FairyEntity.Spell.ZAP);
                target.hurt(p.level().damageSources().indirectMagic(f, p), Config.ZAP_DAMAGE.get().floatValue());
            }
        }

        // pet care: your own tamed animals nearby below half health
        if (Config.PET_CARE.get() && FairyLevels.has(level, FairyLevels.Ability.PET_CARE)) {
            m.nextPet.values().removeIf(t -> t < now);
            for (LivingEntity pet : p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(16),
                    e -> e.isAlive() && e instanceof OwnableEntity o && p.getUUID().equals(o.getOwnerUUID()) && e.getHealth() <= e.getMaxHealth() * 0.5F)) {
                if (m.nextPet.containsKey(pet.getUUID())) continue;
                int cost = Config.PET_HEAL_COST.get();
                if (!pay(p, f, m, now, cost)) break;
                pet.heal(6);
                m.nextPet.put(pet.getUUID(), now + 600);
                f.castOn(pet, FairyEntity.Spell.HEAL);
                p.displayClientMessage(Component.translatable("message.cubicdreams_fairy_companion.healed_pet", f.getDisplayName(), pet.getDisplayName(), cost), true);
                break; // one per check
            }
        }
    }

    /**
     * Death protection of last resort. Runs at the lowest priority and only if no one cancelled the death already, so a
     * Totem of Undying (vanilla checks it before any death event) and other mods' charms always go first.
     * @return true if the fairy saved the player
 */
    public static boolean tryRevive(ServerPlayer p, net.minecraft.world.damagesource.DamageSource source) {
        FairyEntity f = FairyManager.get(p);
        FairyData data = p.getData(FairyCompanion.FAIRY_DATA);
        if (f == null || !Config.REVIVE.get() || !data.spells() || !FairyLevels.has(data.level(), FairyLevels.Ability.REVIVE)) return false;
        if (source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) return false; // /kill and the void
        if (p.getY() < p.level().getMinBuildHeight()) return false;
        long now = p.server.overworld().getGameTime();
        int cost = Config.REVIVE_COST_LEVELS.get();
        if (now < data.reviveReadyAt() || p.experienceLevel < cost) return false;
        p.setExperienceLevels(p.experienceLevel - cost);
        p.setData(FairyCompanion.FAIRY_DATA, data.withReviveReadyAt(now + Config.REVIVE_COOLDOWN.get() * 1200L));
        p.setHealth(p.getMaxHealth() * 0.5F);
        p.clearFire();
        p.removeAllEffects();
        p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 200, 1), f);
        p.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 600, 0), f);
        p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 100, 1), f);
        f.revived(p);
        p.sendSystemMessage(Component.translatable("message.cubicdreams_fairy_companion.revived", f.getDisplayName(), cost));
        return true;
    }

    private static boolean isFoe(LivingEntity e, ServerPlayer p) {
        if (!e.isAlive() || e instanceof Player || e.distanceToSqr(p) > 12 * 12) return false;
        if (e instanceof OwnableEntity o && o.getOwnerUUID() != null) return false; // anyone's pet
        return e instanceof Enemy || e instanceof NeutralMob n && n.isAngryAt(p);
    }

    /** A monster that hurt you in the last 5 seconds. */
    @Nullable
    private static LivingEntity recentAttacker(ServerPlayer p) {
        LivingEntity a = p.getLastHurtByMob();
        return a != null && p.tickCount - p.getLastHurtByMobTimestamp() < 100 && isFoe(a, p) ? a : null;
    }

    /** The monster you last hit, if it's still after you. */
    @Nullable
    private static LivingEntity foughtMonster(ServerPlayer p) {
        LivingEntity t = p.getLastHurtMob();
        return t instanceof net.minecraft.world.entity.Mob mob && mob.getTarget() == p && p.tickCount - p.getLastHurtMobTimestamp() < 100 && isFoe(t, p) ? t : null;
    }
}
