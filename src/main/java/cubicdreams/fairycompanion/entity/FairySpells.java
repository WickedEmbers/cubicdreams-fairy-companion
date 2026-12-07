package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.Config;
import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.Acting;
import cubicdreams.fairycompanion.data.FairyData;
import cubicdreams.fairycompanion.data.FairyProfile;
import cubicdreams.fairycompanion.data.FairyTree;
import cubicdreams.fairycompanion.effect.FairyBlessing;
import cubicdreams.fairycompanion.effect.FairyEffects;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The Healing and protection tree, per fairy, every 10 ticks, plus the shared rules for casting
 * ({@link #attempt}): sparkle, reliability by tier (50 to 90%, Focus adds to it) and a visible fizzle on a miss.
 * <ol>
 *   <li>Dewdrop: a weak, free heal when you're hurt (5 to 18% of max health, 60 to 20 s).</li>
 *   <li>Petal Balm (puts out fire, cures poison) and Petal ward (a shield as a fight starts).</li>
 *   <li>Heartsong: a group heal for every non-hostile creature nearby; Balm cures more, Ward steadies you.</li>
 *   <li>Bloom: every heal keeps healing; Balm cures every harmful effect; Balm and Ward reach allies; Ward adds explosion
 *       protection and Petal hearts.</li>
 *   <li>Rekindle: revive, then ethereal for 30 s. If it's on cooldown she sacrifices herself instead and rests in her bottle.</li>
 * </ol>
 * What she casts: first what fits the moment (burning or poisoned, several hurt, a fight starting, you hurt), then the
 * highest tier among those; one spell per check, so every cast is seen. Everything she gives you is part of Fairy's Blessing.
 */
public final class FairySpells {
    private static final class Memory {
        long nextDew, nextBalm, nextWard, nextSong;
    }

    private static final Map<UUID, Memory> MEMORY = new HashMap<>();
    /** When a fairy of this player last healed (teamwork from Healing 3: one heals while the others do other things). */
    private static final Map<UUID, Long> LAST_GROUP_HEAL = new HashMap<>();

    private FairySpells() {}

    public static void forget(UUID key) { MEMORY.remove(key); LAST_GROUP_HEAL.remove(key); }
    public static void forgetAll() { MEMORY.clear(); LAST_GROUP_HEAL.clear(); }

    // ------------------------------------------------------------------ casting rules

    /** Success chance of the acting fairy in this branch: 50 to 90% by tier, plus Focus. */
    static double chance(ServerPlayer p, FairyTree.Branch branch) {
        FairyProfile q = p.getData(FairyCompanion.FAIRY_DATA).leaderProfile();
        if (q == null) return 0;
        double base = FairyTree.reliability(q.tier(branch));
        if (base >= 1.0) return 1.0; // only when the config says 100%; otherwise there's always a small chance to fizzle
        return Math.min(0.99, base + FairyFocus.bonus(q));
    }

    /**
     * Tries an ability: pays its sparkle and rolls the branch's reliability. On a miss the fairy fizzles, a fifth of the cost
     * is spent and the caller should only wait a short while before trying again (about a second for emergencies).
     * @return true if the ability should happen now
 */
    static boolean attempt(ServerPlayer p, FairyEntity f, FairyTree.Branch branch, float cost) {
        if (FairyManager.sparkle(p) < cost) { spellLog(p, branch, cost, "not enough sparkle"); return false; }
        if (f.getRandom().nextDouble() < chance(p, branch)) {
            FairyManager.spend(p, cost);
            FairyManager.jobXp(p, 1);
            spellLog(p, branch, cost, "cast");
            return true;
        }
        FairyManager.spend(p, cost * 0.2F);
        f.fizzle();
        FairyChatter.sorry(p, f, false);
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

    /** A cooldown in ticks; halved during death recovery. */
    static long cooldown(ServerPlayer p, double seconds) {
        long t = Math.round(seconds * 20);
        return FairyGrave.recoveryActive(p) ? t / 2 : t;
    }

    /** Older call sites: a cooldown a little shorter for every tier above the first. */
    static long cooldown(ServerPlayer p, int seconds, int tier) {
        return cooldown(p, seconds * Math.max(0.5, 1.0 - 0.05 * Math.max(0, tier - 1)));
    }

    // ------------------------------------------------------------------ the check

    public static void check(ServerPlayer p) {
        FairyEntity f = FairyManager.get(p);
        FairyData data = p.getData(FairyCompanion.FAIRY_DATA);
        int tier = data.tier(FairyTree.Branch.HEALING);
        if (f == null || tier < 1 || !p.isAlive() || p.isSpectator() || f.isStopped() || !Config.HEAL.get()) return;
        long now = p.serverLevel().getGameTime();
        Memory m = MEMORY.computeIfAbsent(FairyManager.key(p), k -> new Memory());
        double focus = FairyFocus.mult(p);
        // teamwork from Healing 3: if another of your fairies just healed, this one leaves the heal to her
        boolean teamHealing = tier >= 3 && now - LAST_GROUP_HEAL.getOrDefault(p.getUUID(), -1000L) < 40;

        // 1. Balm: burning or poisoned (or worse, from tier 3) is the most urgent
        if (data.has(FairyTree.Ability.BALM) && now >= m.nextBalm) {
            LivingEntity who = balmTarget(p, tier);
            if (who != null) {
                if (attempt(p, f, FairyTree.Branch.HEALING, Config.BALM_SPARKLE.get())) {
                    cure(who, tier);
                    f.castOn(who, FairyEntity.Spell.HEAL);
                    bloom(who, f, tier);
                    say(p, who == p ? Component.translatable("message.cubicdreams_fairy_companion.balm", f.getDisplayName())
                            : Component.translatable("message.cubicdreams_fairy_companion.balm_other", f.getDisplayName(), who.getDisplayName()));
                    m.nextBalm = now + cooldown(p, Config.byTier(Config.BALM_COOLDOWN.get(), tier));
                } else m.nextBalm = now + 20;
                return;
            }
        }

        // 2. Heartsong (tier 3): two or more of you are hurt, or an ally is badly hurt
        if (data.has(FairyTree.Ability.HEARTSONG) && now >= m.nextSong && !teamHealing) {
            int r = (int) Config.byTier(Config.HEARTSONG_RADIUS.get(), tier);
            List<LivingEntity> hurt = friends(p, r, 0.75F);
            boolean badly = hurt.stream().anyMatch(e -> e != p && e.getHealth() < e.getMaxHealth() * 0.5F);
            if (hurt.size() >= 2 || badly) {
                if (attempt(p, f, FairyTree.Branch.HEALING, Config.HEARTSONG_SPARKLE.get())) {
                    double pct = Config.byTier(Config.HEARTSONG_PERCENT.get(), tier) / 100.0 * focus;
                    for (LivingEntity e : hurt) {
                        e.heal((float) (e.getMaxHealth() * pct));
                        bloom(e, f, tier);
                        p.serverLevel().sendParticles(net.minecraft.core.particles.ParticleTypes.HEART, e.getX(), e.getY() + e.getBbHeight() + 0.3, e.getZ(), 3, 0.3, 0.2, 0.3, 0);
                    }
                    f.castOn(p, FairyEntity.Spell.HEARTS);
                    songNotes(p, r);
                    say(p, Component.translatable("message.cubicdreams_fairy_companion.heartsong", f.getDisplayName(), hurt.size()));
                    m.nextSong = now + cooldown(p, Config.HEARTSONG_COOLDOWN.get());
                    LAST_GROUP_HEAL.put(p.getUUID(), now);
                } else m.nextSong = now + 20;
                return;
            }
        }

        // 3. Petal ward: a fight is starting (a monster close and after you, or one just hurt you)
        LivingEntity attacker = recentAttacker(p);
        boolean fight = attacker != null || closeChaser(p, 8) != null;
        if (data.has(FairyTree.Ability.WARD) && now >= m.nextWard && fight && !FairyBlessing.has(p, MobEffects.DAMAGE_RESISTANCE)) {
            if (attempt(p, f, FairyTree.Branch.HEALING, Config.WARD_SPARKLE.get())) {
                List<LivingEntity> to = new ArrayList<>();
                to.add(p);
                if (tier >= 4) to.addAll(friends(p, 8, 1.01F).stream().filter(e -> e != p && closeChaser(e, 8) != null).limit(3).toList());
                int ticks = (int) Math.round(Config.byTier(Config.WARD_SECONDS.get(), tier) * 20 * focus);
                for (LivingEntity e : to) ward(e, f, tier, ticks);
                f.castOn(p, FairyEntity.Spell.SHIELD);
                say(p, Component.translatable(tier >= 4 ? "message.cubicdreams_fairy_companion.ward_hearts" : "message.cubicdreams_fairy_companion.ward", f.getDisplayName()));
                m.nextWard = now + cooldown(p, Config.WARD_COOLDOWN.get());
            } else m.nextWard = now + 20;
            return;
        }

        // 4. Dewdrop: you're hurt
        if (data.has(FairyTree.Ability.DEWDROP) && now >= m.nextDew && !teamHealing) {
            float max = p.getMaxHealth(), hp = p.getHealth();
            float amount = (float) (max * Config.byTier(Config.DEWDROP_PERCENT.get(), tier) / 100.0 * focus);
            if (hp < max * 0.85F && hp <= max - amount * 0.5F) {
                if (attempt(p, f, FairyTree.Branch.HEALING, 0)) {
                    p.heal(amount);
                    bloom(p, f, tier);
                    f.castOn(p, FairyEntity.Spell.HEAL);
                    say(p, Component.translatable("message.cubicdreams_fairy_companion.dewdrop", f.getDisplayName()));
                    m.nextDew = now + cooldown(p, Config.byTier(Config.DEWDROP_COOLDOWN.get(), tier));
                    if (tier >= 3) LAST_GROUP_HEAL.put(p.getUUID(), now);
                } else m.nextDew = now + 20;
            }
        }
    }

    // ------------------------------------------------------------------ the spells

    /** Who needs Balm: you first, then (tier 4+) an ally nearby. Burning, poisoned, or from tier 3 the listed effects. */
    @Nullable
    private static LivingEntity balmTarget(ServerPlayer p, int tier) {
        if (needsBalm(p, tier)) return p;
        if (tier >= 4) for (LivingEntity e : friends(p, 8, 1.01F)) if (e != p && needsBalm(e, tier)) return e;
        return null;
    }

    private static final List<Holder<MobEffect>> BALM_3 = List.of(MobEffects.POISON, MobEffects.WITHER, MobEffects.MOVEMENT_SLOWDOWN,
            MobEffects.WEAKNESS, MobEffects.HUNGER, MobEffects.CONFUSION);

    private static boolean needsBalm(LivingEntity e, int tier) {
        if (e.isOnFire() && !e.fireImmune() && !e.hasEffect(MobEffects.FIRE_RESISTANCE)) return true;
        if (e.hasEffect(MobEffects.POISON)) return true;
        if (tier >= 3) for (Holder<MobEffect> h : BALM_3) if (e.hasEffect(h)) return true;
        if (tier >= 4) for (MobEffectInstance i : e.getActiveEffects()) if (i.getEffect().value().getCategory() == MobEffectCategory.HARMFUL) return true;
        return false;
    }

    private static void cure(LivingEntity e, int tier) {
        e.clearFire();
        e.removeEffect(MobEffects.POISON);
        if (tier >= 3) for (Holder<MobEffect> h : BALM_3) e.removeEffect(h);
        if (tier >= 4) {
            List<Holder<MobEffect>> bad = new ArrayList<>();
            for (MobEffectInstance i : e.getActiveEffects()) if (i.getEffect().value().getCategory() == MobEffectCategory.HARMFUL) bad.add(i.getEffect());
            for (Holder<MobEffect> h : bad) e.removeEffect(h);
        }
    }

    /** Petal ward: armour (Resistance), from tier 3 steadier (knockback), from tier 4 explosion protection and Petal hearts. */
    private static void ward(LivingEntity e, FairyEntity f, int tier, int ticks) {
        FairyBlessing.give(e, MobEffects.DAMAGE_RESISTANCE, ticks, tier >= 5 ? 1 : 0, f);
        if (tier >= 3) FairyBlessing.give(e, FairyEffects.STEADY, ticks, tier >= 4 ? 1 : 0, f);
        if (tier >= 4) FairyBlessing.give(e, MobEffects.ABSORPTION, ticks * 2, tier >= 5 ? 1 : 0, f);
    }

    /** Bloom (tier 4+): a heal keeps healing for a few seconds. */
    private static void bloom(LivingEntity e, FairyEntity f, int tier) {
        int secs = (int) Config.byTier(Config.BLOOM_SECONDS.get(), tier);
        if (secs > 0) FairyBlessing.give(e, MobEffects.REGENERATION, secs * 20, 0, f);
    }

    /** You and every non-hostile creature nearby that is below {@code below} of its health: players, pets, villagers, animals. */
    private static List<LivingEntity> friends(ServerPlayer p, int r, float below) {
        List<LivingEntity> l = new ArrayList<>();
        if (p.getHealth() < p.getMaxHealth() * below) l.add(p);
        for (LivingEntity e : p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(r), e -> e != p && e.isAlive()
                && e.distanceToSqr(p) <= r * r && e.getHealth() < e.getMaxHealth() * below
                && (e instanceof Player pl && !pl.isSpectator() || e instanceof OwnableEntity o && o.getOwnerUUID() != null
                    || e instanceof AbstractVillager || e instanceof Animal || e instanceof net.minecraft.world.entity.animal.AbstractGolem)
                && !(e instanceof Enemy) && !(e instanceof FairyEntity))) l.add(e);
        return l;
    }

    private static void songNotes(ServerPlayer p, int r) {
        var level = p.serverLevel();
        for (int i = 0; i < 16; i++) {
            double a = i * Math.PI / 8;
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.NOTE, p.getX() + Math.cos(a) * r * 0.5, p.getY() + 1.5, p.getZ() + Math.sin(a) * r * 0.5, 1, 0, 0, 0, i / 16.0);
        }
    }

    private static void say(ServerPlayer p, Component c) { p.displayClientMessage(c, true); }

    // ------------------------------------------------------------------ Rekindle and the sacrifice

    /**
     * Rekindle (Healing tier 5), death protection of last resort. Runs at the lowest priority and only if no one
     * cancelled the death already, so a Totem of Undying (vanilla checks it before any death event) and other mods' charms go
     * first. A fairy whose Rekindle is ready casts it (no sparkle); if it fizzles, or every Rekindle is on cooldown, one of
     * them sacrifices herself instead, which never fails, and rests in her bottle.
     * @return true if a fairy saved the player
 */
    public static boolean tryRevive(ServerPlayer p, net.minecraft.world.damagesource.DamageSource source) {
        if (!Config.REVIVE.get()) return false;
        if (source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) return false; // /kill and the void
        if (p.getY() < p.level().getMinBuildHeight()) return false;
        FairyData data = p.getData(FairyCompanion.FAIRY_DATA);
        long now = p.server.overworld().getGameTime();
        FairyEntity ready = null, sacrifice = null;
        for (FairyEntity f : FairyManager.all(p)) {
            FairyProfile q = data.profile(f.getProfileId());
            if (q == null || !q.has(FairyTree.Ability.REKINDLE)) continue;
            if (ready == null && q.ready("revive", now)) ready = f;
            else if (sacrifice == null) sacrifice = f;
        }
        if (ready == null && sacrifice == null) return false;
        if (ready != null) {
            FairyEntity r = ready;
            boolean cast = Acting.as(r.getProfileId(), () -> attempt(p, r, FairyTree.Branch.HEALING, 0));
            long cd = cooldown(p, Config.REKINDLE_COOLDOWN.get() * 60.0);
            FairyManager.updateFairy(p, r.getProfileId(), x -> x.withReviveReadyAt(now + Math.max(40, cd)));
            if (cast) {
                revive(p, r);
                p.sendSystemMessage(Component.translatable("message.cubicdreams_fairy_companion.revived", r.getDisplayName()));
                return true;
            }
            if (sacrifice == null) sacrifice = r; // it fizzled: she gives herself instead, so you're still saved
        }
        FairyEntity s = sacrifice;
        revive(p, s);
        int minutes = FairyHouse.hasHouse(p) ? Config.SACRIFICE_HOUSE_MINUTES.get() : Config.SACRIFICE_MINUTES.get();
        FairyManager.updateFairy(p, s.getProfileId(), x -> x.withSparkle(0).withAway("rest", minutes * 1200L));
        p.sendSystemMessage(Component.translatable("message.cubicdreams_fairy_companion.sacrificed", s.getDisplayName(), minutes));
        FairyManager.ensure(p);
        return true;
    }

    private static void revive(ServerPlayer p, FairyEntity f) {
        p.setHealth(p.getMaxHealth() * 0.5F);
        p.clearFire();
        List<Holder<MobEffect>> bad = new ArrayList<>();
        for (MobEffectInstance i : p.getActiveEffects()) if (i.getEffect().value().getCategory() == MobEffectCategory.HARMFUL) bad.add(i.getEffect());
        for (Holder<MobEffect> h : bad) p.removeEffect(h);
        FairyBlessing.give(p, MobEffects.REGENERATION, 200, 1, f);
        FairyBlessing.give(p, MobEffects.FIRE_RESISTANCE, 300, 0, f);
        int eth = Config.ETHEREAL_SECONDS.get() * 20;
        if (eth > 0) {
            FairyBlessing.give(p, FairyEffects.ETHEREAL, eth, 0, f);
            // monsters that were after you lose you
            for (var mob : p.level().getEntitiesOfClass(net.minecraft.world.entity.Mob.class, p.getBoundingBox().inflate(32), m -> m.getTarget() == p)) mob.setTarget(null);
        }
        f.revived(p);
    }

    // ------------------------------------------------------------------ shared helpers

    /** Never iron or snow golems, players or anyone's pets; neutral mobs only while they are angry at you. */
    static boolean isFoe(LivingEntity e, ServerPlayer p) {
        return isFoe(e, p, Math.max(16, FairyCombat.radius(p.getData(FairyCompanion.FAIRY_DATA).tier(FairyTree.Branch.COMBAT))));
    }

    static boolean isFoe(LivingEntity e, ServerPlayer p, int range) {
        if (!e.isAlive() || e instanceof Player || e instanceof FairyEntity || e instanceof WildFairyEntity || e.distanceToSqr(p) > range * range) return false;
        if (e instanceof net.minecraft.world.entity.animal.AbstractGolem && !(e instanceof Enemy)) return false; // iron, snow, modded golems
        if (e instanceof AbstractVillager) return false;
        if (e instanceof OwnableEntity o && o.getOwnerUUID() != null) return false; // anyone's pet
        if (e.getType().is(FairyCombat.NEVER_TARGET)) return false;
        return e instanceof Enemy || e instanceof NeutralMob n && n.isAngryAt(p);
    }

    /** A monster that hurt you in the last 5 seconds. */
    @Nullable
    static LivingEntity recentAttacker(ServerPlayer p) {
        LivingEntity a = p.getLastHurtByMob();
        return a != null && p.tickCount - p.getLastHurtByMobTimestamp() < 100 && isFoe(a, p) ? a : null;
    }

    /** A monster that is after this creature (or you) and close by, about to start a fight. */
    @Nullable
    static LivingEntity closeChaser(LivingEntity who, double within) {
        return who.level().getEntitiesOfClass(net.minecraft.world.entity.Mob.class, who.getBoundingBox().inflate(within),
                e -> e.isAlive() && e.getTarget() == who && e.distanceToSqr(who) < within * within && e instanceof Enemy).stream().findFirst().orElse(null);
    }
}
