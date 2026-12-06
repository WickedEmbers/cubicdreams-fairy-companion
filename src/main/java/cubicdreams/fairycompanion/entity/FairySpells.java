package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.Config;
import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.FairyData;
import cubicdreams.fairycompanion.data.FairyProfile;
import cubicdreams.fairycompanion.data.FairyTree;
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
 * Spells. They cost the fairy's own sparkle (never the player's XP), succeed with a chance that grows with the branch
 * tier, and fizzle visibly when they fail. Everything runs on the server every 10 ticks per player.
 */
public final class FairySpells {
    private static final class Memory {
        long nextHeal, nextShield, nextZap, nextHearts, wardUntil;
        @Nullable UUID zapTarget;
        final Map<UUID, Long> nextPet = new HashMap<>();
        final Map<UUID, Long> nextFriend = new HashMap<>();
    }

    private static final Map<UUID, Memory> MEMORY = new HashMap<>();

    private FairySpells() {}

    public static void forget(UUID player) { MEMORY.remove(player); }
    public static void forgetAll() { MEMORY.clear(); }

    /**
     * Tries a spell: pays its sparkle and rolls the branch's reliability. On a miss the fairy fizzles, a fifth of the cost
     * is spent and the caller should only wait a short while before trying again.
     * @return true if the spell should happen now
 */
    static boolean attempt(ServerPlayer p, FairyEntity f, FairyTree.Branch branch, float cost) {
        if (FairyManager.sparkle(p) < cost) { spellLog(p, branch, cost, "not enough sparkle"); return false; }
        // in a fight, the small combat spells leave enough sparkle for Wild Magic when it's ready, or it would never get cast
        if (branch == FairyTree.Branch.COMBAT && !FairyCombat.castingWild && FairyCombat.wildReady(p)
                && FairyManager.sparkle(p) - cost < cubicdreams.fairycompanion.Config.WILD_MAGIC_COST.get()) { spellLog(p, branch, cost, "saving sparkle for Wild Magic"); return false; }
        double chance = FairyTree.reliability(p.getData(FairyCompanion.FAIRY_DATA).tier(branch));
        if (f.getRandom().nextDouble() < chance) {
            FairyManager.spend(p, cost);
            FairyManager.jobXp(p, 1);
            spellLog(p, branch, cost, "cast");
            return true;
        }
        FairyManager.spend(p, cost * 0.2F);
        f.fizzle();
        spellLog(p, branch, cost, "fizzled");
        return false;
    }

    /** Names the spell by where in the source it was asked for (method, file and line), which pins down the exact spell. */
    private static void spellLog(ServerPlayer p, FairyTree.Branch branch, float cost, String result) {
        if (!cubicdreams.fairycompanion.FairyLog.on()) return;
        String spell = StackWalker.getInstance().walk(s -> s.skip(2).findFirst()
                .map(fr -> fr.getMethodName() + " " + fr.getFileName() + ":" + fr.getLineNumber()).orElse("?"));
        cubicdreams.fairycompanion.FairyLog.log(p, "spell", "%s (%s, cost %.0f, sparkle %.0f): %s", spell, branch, cost, FairyManager.sparkle(p), result);
    }

    /** A cooldown, a little shorter for every tier above the first. */
    /** A cooldown for this player's fairy: shorter for higher tiers and with helpers out. */
    static long cooldown(ServerPlayer p, int seconds, int tier) {
        return Math.round(cooldown(seconds, tier) / FairyManager.helperBoost(p));
    }

    static long cooldown(int seconds, int tier) {
        return Math.round(seconds * 20L * Math.max(0.5, 1.0 - 0.05 * Math.max(0, tier - 1)));
    }

    public static void check(ServerPlayer p) {
        FairyEntity f = FairyManager.get(p);
        FairyData data = p.getData(FairyCompanion.FAIRY_DATA);
        if (f == null || !p.isAlive() || p.isCreative() || p.isSpectator() || f.isStopped()) return;
        long now = p.serverLevel().getGameTime();
        Memory m = MEMORY.computeIfAbsent(p.getUUID(), k -> new Memory());
        int healing = data.tier(FairyTree.Branch.HEALING);

        // heal: Petal Balm (tier 2+, costs sparkle) when low, or Dewdrop (tier 1, free) when lower still
        if (Config.HEAL.get() && data.has(FairyTree.Ability.HEAL) && now >= m.nextHeal) {
            float max = p.getMaxHealth(), hp = p.getHealth();
            boolean balm = healing >= 2 && hp <= max * Config.HEAL_BELOW.get() && FairyManager.sparkle(p) >= Config.HEAL_COST.get();
            boolean dew = !balm && hp <= max * 0.3F;
            if (balm || dew) {
                if (attempt(p, f, FairyTree.Branch.HEALING, balm ? Config.HEAL_COST.get() : 0)) {
                    float amount = balm ? (float) (max * (Config.HEAL_SHARE.get() + 0.05 * (healing - 2)))
                            : (float) (Config.HEAL_SMALL.get() + 0.5 * (healing - 1));
                    p.heal(amount);
                    // Heartsong (tier 4): the balm keeps working for a few seconds
                    if (balm && data.has(FairyTree.Ability.HEARTSONG) && Config.HEARTSONG_SECONDS.get() > 0)
                        p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, Config.HEARTSONG_SECONDS.get() * 20, 0, false, true, true), f);
                    m.nextHeal = now + cooldown(p, Config.HEAL_COOLDOWN.get(), healing);
                    f.castOn(p, FairyEntity.Spell.HEAL);
                    p.displayClientMessage(Component.translatable("message.cubicdreams_fairy_companion.healed", f.getDisplayName()), true);
                } else m.nextHeal = now + 100;
            }
        }

        LivingEntity attacker = recentAttacker(p);
        boolean threatened = attacker != null || closeChaser(p, 8) != null;

        // Petal ward: monsters are hurting you and you're below 70%, or now and then just before a fight starts
        boolean wardNow = attacker != null && p.getHealth() < p.getMaxHealth() * 0.7F
                || attacker == null && threatened && f.getRandom().nextFloat() < 0.3F;
        if (Config.SHIELD.get() && data.has(FairyTree.Ability.SHIELD) && now >= m.nextShield && wardNow
                && !p.hasEffect(MobEffects.DAMAGE_RESISTANCE) && FairyManager.sparkle(p) >= Config.SHIELD_COST.get()) {
            if (attempt(p, f, FairyTree.Branch.HEALING, Config.SHIELD_COST.get())) {
                p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 160, healing >= 5 ? 1 : 0, false, true, true), f); // stronger at Rekindle
                m.nextShield = now + cooldown(p, Config.SHIELD_COOLDOWN.get(), healing);
                m.wardUntil = now + 160;
                f.castOn(p, FairyEntity.Spell.SHIELD);
                p.displayClientMessage(Component.translatable("message.cubicdreams_fairy_companion.shielded", f.getDisplayName()), true);
            } else m.nextShield = now + 100;
        }
        if (now < m.wardUntil) wardPetals(p, now);

        // Petal hearts (tier 3): absorption hearts as a fight starts
        if (Config.PETAL_HEARTS.get() && data.has(FairyTree.Ability.PETAL_HEARTS) && now >= m.nextHearts && threatened
                && p.getAbsorptionAmount() < 1 && FairyManager.sparkle(p) >= Config.PETAL_HEARTS_COST.get()) {
            if (attempt(p, f, FairyTree.Branch.HEALING, Config.PETAL_HEARTS_COST.get())) {
                p.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 600, healing >= 4 ? 1 : 0, false, true, true), f);
                m.nextHearts = now + cooldown(p, Config.PETAL_HEARTS_COOLDOWN.get(), healing);
                f.castOn(p, FairyEntity.Spell.HEARTS);
                p.displayClientMessage(Component.translatable("message.cubicdreams_fairy_companion.petal_hearts", f.getDisplayName()), true);
            } else m.nextHearts = now + 100;
        }

        // zap: the monster attacking you, or the one it is already zapping while that is still after you
        if (Config.ZAP.get() && data.has(FairyTree.Ability.ZAP) && now >= m.nextZap) {
            LivingEntity target = attacker != null ? attacker : keptTarget(p, m);
            if (target == null) target = foughtMonster(p);
            if (target != null && FairyManager.sparkle(p) >= Config.ZAP_COST.get()) {
                m.zapTarget = target.getUUID();
                m.nextZap = now + Config.ZAP_INTERVAL.get();
                if (attempt(p, f, FairyTree.Branch.COMBAT, Config.ZAP_COST.get())) {
                    f.castOn(target, FairyEntity.Spell.ZAP);
                    target.hurt(p.level().damageSources().indirectMagic(f, p), Config.ZAP_DAMAGE.get().floatValue());
                    // Sting: now and then the spark jumps on to a second monster close by, at half strength
                    LivingEntity first = target;
                    if (f.getRandom().nextFloat() < 0.5F) p.level().getEntitiesOfClass(net.minecraft.world.entity.Mob.class, first.getBoundingBox().inflate(4),
                                    e -> e != first && isFoe(e, p) && (e.getTarget() == p || e instanceof Enemy)).stream()
                            .min(java.util.Comparator.comparingDouble(e -> e.distanceToSqr(first))).ifPresent(second -> {
                                f.castOn(second, FairyEntity.Spell.ZAP);
                                second.hurt(p.level().damageSources().indirectMagic(f, p), Config.ZAP_DAMAGE.get().floatValue() * 0.5F);
                            });
                }
            } else if (target == null) m.zapTarget = null;
        }

        // pet care: your own tamed animals nearby below half health
        if (Config.PET_CARE.get() && data.has(FairyTree.Ability.PET_CARE)) {
            m.nextPet.values().removeIf(t -> t < now);
            for (LivingEntity pet : p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(16),
                    e -> e.isAlive() && e instanceof OwnableEntity o && p.getUUID().equals(o.getOwnerUUID()) && e.getHealth() <= e.getMaxHealth() * 0.5F)) {
                if (m.nextPet.containsKey(pet.getUUID())) continue;
                if (FairyManager.sparkle(p) < Config.PET_HEAL_COST.get()) break;
                m.nextPet.put(pet.getUUID(), now + 600);
                if (attempt(p, f, FairyTree.Branch.HEALING, Config.PET_HEAL_COST.get())) {
                    pet.heal(6);
                    f.castOn(pet, FairyEntity.Spell.HEAL);
                    p.displayClientMessage(Component.translatable("message.cubicdreams_fairy_companion.healed_pet", f.getDisplayName(), pet.getDisplayName()), true);
                } else m.nextPet.put(pet.getUUID(), now + 100);
                break; // one per check
            }
            // Kindred Glow also looks after other players close by
            m.nextFriend.values().removeIf(t -> t < now);
            for (Player other : p.level().getEntitiesOfClass(Player.class, p.getBoundingBox().inflate(12),
                    e -> e != p && e.isAlive() && !e.isSpectator() && e.getHealth() <= e.getMaxHealth() * 0.5F)) {
                if (m.nextFriend.containsKey(other.getUUID())) continue;
                if (FairyManager.sparkle(p) < Config.HEAL_COST.get()) break;
                m.nextFriend.put(other.getUUID(), now + 600);
                if (attempt(p, f, FairyTree.Branch.HEALING, Config.HEAL_COST.get())) {
                    other.heal(other.getMaxHealth() * Config.HEAL_SHARE.get().floatValue());
                    f.castOn(other, FairyEntity.Spell.HEAL);
                    p.displayClientMessage(Component.translatable("message.cubicdreams_fairy_companion.healed_pet", f.getDisplayName(), other.getDisplayName()), true);
                } else m.nextFriend.put(other.getUUID(), now + 100);
                break;
            }
        }
    }

    /** Petals circling you while the ward lasts. */
    private static void wardPetals(ServerPlayer p, long now) {
        var level = p.serverLevel();
        for (int i = 0; i < 6; i++) {
            double a = i * Math.PI / 3 + now * 0.12, r = 1.0;
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.CHERRY_LEAVES, p.getX() + Math.cos(a) * r, p.getY() + 0.6 + (i % 3) * 0.4,
                    p.getZ() + Math.sin(a) * r, 1, 0, 0, 0, 0);
        }
    }

    /** A monster that is after you and close by, about to start a fight. */
    @Nullable
    private static LivingEntity closeChaser(ServerPlayer p, double within) {
        return p.level().getEntitiesOfClass(net.minecraft.world.entity.Mob.class, p.getBoundingBox().inflate(within),
                e -> e.getTarget() == p && e.distanceToSqr(p) < within * within && isFoe(e, p)).stream().findFirst().orElse(null);
    }

    /**
     * Rekindle (Healing tier 5), death protection of last resort. Runs at the lowest priority and only if no one cancelled
     * the death already, so a Totem of Undying (vanilla checks it before any death event) and other mods' charms go first.
     * With enough sparkle the fairy casts it (it can fail); with less it sacrifices itself, which always works.
     * @return true if the fairy saved the player
 */
    public static boolean tryRevive(ServerPlayer p, net.minecraft.world.damagesource.DamageSource source) {
        FairyEntity f = FairyManager.get(p);
        FairyData data = p.getData(FairyCompanion.FAIRY_DATA);
        FairyProfile prof = data.leaderProfile();
        if (f == null || prof == null || !Config.REVIVE.get() || !data.has(FairyTree.Ability.REVIVE)) return false;
        if (source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) return false; // /kill and the void
        if (p.getY() < p.level().getMinBuildHeight()) return false;
        long now = p.server.overworld().getGameTime();
        if (now < prof.reviveReadyAt()) return false;
        long ready = now + Math.max(40, Config.REVIVE_COOLDOWN.get() * 20L); // at least 2 s, so one blow can't use it twice
        boolean cast = prof.currentSparkle() >= Config.REVIVE_SPARKLE.get();
        if (cast && f.getRandom().nextDouble() >= Config.REVIVE_CHANCE.get()) {
            // it tried and couldn't: everything spent, and it is sad for a while
            FairyManager.updateLeader(p, x -> x.withSparkle(0).withReviveReadyAt(ready).withHappiness(x.happiness() - 25));
            f.fizzle();
            p.sendSystemMessage(Component.translatable("message.cubicdreams_fairy_companion.revive_failed", f.getDisplayName()));
            return false;
        }
        p.setHealth(p.getMaxHealth() * 0.5F);
        p.clearFire();
        p.removeAllEffects();
        p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 200, 1), f);
        p.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 600, 0), f);
        p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 100, 1), f);
        f.revived(p);
        if (cast) {
            FairyManager.updateLeader(p, x -> x.withSparkle(0).withReviveReadyAt(ready));
            p.sendSystemMessage(Component.translatable("message.cubicdreams_fairy_companion.revived", f.getDisplayName()));
        } else {
            // the sacrifice: it gives all it has and rests in its jar (counts only while you play)
            FairyManager.updateLeader(p, x -> x.withSparkle(0).withReviveReadyAt(ready));
            p.setData(FairyCompanion.FAIRY_DATA, p.getData(FairyCompanion.FAIRY_DATA).withRestTicks(Config.SACRIFICE_MINUTES.get() * 1200L));
            p.sendSystemMessage(Component.translatable("message.cubicdreams_fairy_companion.sacrificed", f.getDisplayName(), Config.SACRIFICE_MINUTES.get()));
            FairyManager.ensure(p);
        }
        return true;
    }

    /** Never iron or snow golems, players or anyone's pets; neutral mobs only while they are angry at you. */
    static boolean isFoe(LivingEntity e, ServerPlayer p) {
        return isFoe(e, p, Math.max(16, FairyCombat.radius(p.getData(FairyCompanion.FAIRY_DATA).tier(FairyTree.Branch.COMBAT))));
    }

    static boolean isFoe(LivingEntity e, ServerPlayer p, int range) {
        if (!e.isAlive() || e instanceof Player || e.distanceToSqr(p) > range * range) return false;
        if (e instanceof net.minecraft.world.entity.animal.IronGolem || e instanceof net.minecraft.world.entity.animal.SnowGolem) return false;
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
        return t instanceof net.minecraft.world.entity.Mob mob && mob.getTarget() == p
                && p.tickCount - p.getLastHurtMobTimestamp() < Config.ZAP_MEMORY.get() * 20 && isFoe(t, p) ? t : null;
    }

    /** The monster the fairy is already zapping, while it is still after you (so it no longer gives up after a few shots). */
    @Nullable
    private static LivingEntity keptTarget(ServerPlayer p, Memory m) {
        if (m.zapTarget == null) return null;
        var e = p.serverLevel().getEntity(m.zapTarget);
        if (e instanceof net.minecraft.world.entity.Mob mob && mob.getTarget() == p && isFoe(mob, p)) return mob;
        m.zapTarget = null;
        return null;
    }
}
