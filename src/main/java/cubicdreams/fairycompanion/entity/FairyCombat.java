package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.FairyLog;

import cubicdreams.fairycompanion.Config;
import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.FairyData;
import cubicdreams.fairycompanion.data.FairyLights;
import cubicdreams.fairycompanion.data.FairyProfile;
import cubicdreams.fairycompanion.data.FairyTree;
import cubicdreams.fairycompanion.net.HighlightPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The Combat tree. Runs every 10 ticks for each fairy out (acting). Per monster she works through the
 * routine as far as her tier allows: warn you (Pester), light it up and mark it (Mark, tier 2), put one debuff on it
 * (Hex, tier 4), then attack it (Sting, tier 3) or hop to the next one. Meddle pushes (tier 2), Thistledown, lure and
 * creeper fizzling come at tier 3. Tier 5 is Swarm ({@link FairySwarm}) and Wild Magic (Glamour, Whisked away, Bramble ring).
 * <p>
 * Teamwork grows with the Combat tier: untrained fairies may all chase the same monster; from tier 3 they split ordinary
 * monsters one each; from tier 4 they all pile on the worst danger (a boss, a hissing creeper next to you, what is hurting you)
 * and a spark hits harder on a monster another fairy marked. The fighting style tilts what she prefers. Her arch enemy
 * ({@link FairyArch}) is her first target (0.37.0: at any tier), after a dread she's brave enough to fight.
 * <p>
 * Never players, pets, golems, peaceful animals or {@link #NEVER_TARGET}; neutral mobs only while angry at you; bosses
 * are never lifted, lured or whisked away.
 */
public final class FairyCombat {
    /** Entity types she never fights or targets with any spell (data pack tag). */
    public static final net.minecraft.tags.TagKey<net.minecraft.world.entity.EntityType<?>> NEVER_TARGET =
            net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ENTITY_TYPE, FairyCompanion.id("never_target"));

    public enum Wild { GLAMOUR, BRAMBLE, WHISK }

    private static final class Memory {
        final Map<UUID, Long> marked = new HashMap<>();
        /** How far along the routine each monster is: 1 warned, 2 lit, 3 marked, 4 debuffed. */
        final Map<UUID, Integer> steps = new HashMap<>();
        final java.util.Set<UUID> lit = new java.util.HashSet<>();
        long nextHex;
        @Nullable UUID current;
        /** 0.31.0 (T1): the monster her follow-up spark is for, when it lands, and when the next one may come. */
        @Nullable UUID critTarget;
        long critAt, nextCrit;
        long hopAt, nextThistle, nextPush, nextFizzle, nextLure, nextWild, nextOutline, nextSting, nextPoke;
        @Nullable UUID lured; long lureUntil; Vec3 lureSpot = Vec3.ZERO;
        final Map<UUID, BlockPos> lights = new HashMap<>();
        @Nullable ResourceKey<Level> lightLevel;
        @Nullable Wild lastWild;
        long ringUntil; Vec3 ringCentre = Vec3.ZERO;
        @Nullable UUID glamourA, glamourB; long glamourUntil;
    }

    private static final Map<UUID, Memory> MEMORY = new HashMap<>();
    /** Monsters that aren't after you are only pestered this close, and only when you can see them. */
    private static final int CALM_RANGE = 12;
    private static final int MAX_LIGHTS = 4, MARK_TICKS = 200;

    private FairyCombat() {}

    public static int radius(int tier) {
        var l = Config.COMBAT_RADIUS.get();
        if (tier <= 0 || l.isEmpty()) return 0;
        return l.get(Math.min(l.size(), tier) - 1);
    }

    // ------------------------------------------------------------------ the check

    /**
     * 0.31.0 (T1): your critical hit on a monster: the fairy out who knows Sting (Combat 3) follows it up with a small spark
     * half a second later (after the hit's own invulnerability), at most every 2 seconds, for half a Sting's sparkle.
 */
    public static void criticalHit(ServerPlayer p, LivingEntity target) {
        if (!Config.CRIT_SPARK.get() || !Config.COMBAT.get() || !(target instanceof Mob mob) || !(mob instanceof Enemy || after(mob, p)) || mob.getType().is(NEVER_TARGET)) return;
        Memory m = MEMORY.computeIfAbsent(FairyManager.key(p), k -> new Memory());
        long now = p.serverLevel().getGameTime();
        if (now < m.nextCrit) return;
        FairyData data = p.getData(FairyCompanion.FAIRY_DATA);
        if (FairyManager.get(p) == null || data.tier(FairyTree.Branch.COMBAT) < 3) return;
        m.nextCrit = now + 40;
        m.critTarget = mob.getUUID();
        m.critAt = now + 11;
    }

    /** Lands a follow-up spark that's due (checked every tick with the other per-player work). */
    public static void tickCrit(ServerPlayer p) {
        Memory m = MEMORY.get(FairyManager.key(p));
        if (m == null || m.critTarget == null || p.serverLevel().getGameTime() < m.critAt) return;
        UUID id = m.critTarget;
        m.critTarget = null;
        FairyEntity f = FairyManager.get(p);
        if (f == null || f.isStopped() || !(p.serverLevel().getEntity(id) instanceof Mob mob) || !mob.isAlive() || mob.distanceToSqr(f) > 16 * 16) return;
        if (!FairySpells.attempt(p, f, FairyTree.Branch.COMBAT, Config.ZAP_COST.get() * 0.5F)) return;
        f.castOn(mob, FairyEntity.Spell.ZAP);
        cubicdreams.fairycompanion.entity.FairyFx.particles(p.serverLevel(), ParticleTypes.ELECTRIC_SPARK, mob.getX(), mob.getY() + mob.getBbHeight() * 0.6, mob.getZ(), 8, 0.2, 0.3, 0.2, 0.05);
        mob.hurt(p.serverLevel().damageSources().indirectMagic(f, p), (float) (Config.ZAP_DAMAGE.get() * 0.6 * FairyFocus.mult(p)));
    }

    public static void check(ServerPlayer p) {
        Memory m = MEMORY.computeIfAbsent(FairyManager.key(p), k -> new Memory());
        FairyEntity f = FairyManager.get(p);
        FairyData data = p.getData(FairyCompanion.FAIRY_DATA);
        FairyProfile prof = data.leaderProfile();
        int tier = data.tier(FairyTree.Branch.COMBAT);
        if (f == null || prof == null || f.isStopped() || !Config.COMBAT.get() || tier < 1 || !p.isAlive() || p.isCreative() || p.isSpectator()
                || p.level().getDifficulty() == net.minecraft.world.Difficulty.PEACEFUL) {
            release(p, m);
            return;
        }
        ServerLevel level = p.serverLevel();
        long now = level.getGameTime();
        FairyProfile.Style style = prof.style();
        int r = (int) Math.round(radius(tier) * FairyTraits.combatRadius(prof.traitEnum()));
        List<Mob> foes = foes(p, r);

        tickOngoing(p, f, m, level, now, data, tier);

        // forget monsters that died, wandered off or were marked long ago
        m.marked.entrySet().removeIf(e -> e.getValue() < now || !(level.getEntity(e.getKey()) instanceof Mob mob) || !mob.isAlive()
                || mob.distanceToSqr(p) > (r + 8) * (r + 8));
        m.steps.keySet().removeIf(id -> !(level.getEntity(id) instanceof Mob mob) || !mob.isAlive() || mob.distanceToSqr(p) > (r + 8) * (r + 8));
        m.lit.removeIf(id -> !m.marked.containsKey(id));

        Mob target = pick(p, m, foes, now, tier, data, prof, style);
        if (target == null) {
            m.current = null;
            updateLights(p, m, level, data, tier);
            return;
        }
        if (FairyLog.on() && !target.getUUID().equals(m.current)) {
            Mob nearest = foes.stream().filter(e -> after(e, p)).min(java.util.Comparator.comparingDouble(e -> e.distanceToSqr(p))).orElse(null);
            FairyLog.log(p, "target", "%s, after you: %s, %d monsters in reach, nearest after you: %s, style %s", FairyLog.at(target, p), after(target, p) ? "yes" : "no",
                    foes.size(), nearest == null ? "none" : FairyLog.at(nearest, p), style.key());
        }
        m.current = target.getUUID();
        boolean fight = foes.stream().anyMatch(e -> after(e, p));
        boolean timid = FairyArch.timid(prof, target, now); // 0.37.0: Wary of a dread: pokes, marks and pushes only

        // the routine: one step per check on the monster she's on
        int step = m.steps.getOrDefault(target.getUUID(), 0);
        boolean marks = tier >= 2 && data.has(FairyTree.Ability.MARK);
        if (data.has(FairyTree.Ability.PESTER)) {
            f.engage(target);
            // Pokes (0.24.0, "pokes for tiny damage"): free, from Combat 1, never the killing blow
            if (fight && after(target, p) && now >= m.nextPoke && target.getHealth() > target.getMaxHealth() * 0.25F && f.distanceToSqr(target) < 4 * 4) {
                float seasoned = FairyArch.mult(prof, target, now); // 0.37.0: her nemesis, a dread once Seasoned, Rally
                float dmg = Math.min(Config.POKE_DAMAGE.get().floatValue() * (1 + 0.25F * (tier - 1)) * seasoned, target.getHealth() - target.getMaxHealth() * 0.25F);
                var keep = target.getDeltaMovement(); // a poke doesn't shove it (that's Meddle's push)
                if (dmg > 0 && target.hurt(level.damageSources().indirectMagic(f, p), dmg)) {
                    target.setDeltaMovement(keep);
                    f.castOn(target, FairyEntity.Spell.POKE);
                    FairyDuets.flank(p, f, target);
                }

                m.nextPoke = now + Config.POKE_SECONDS.get() * 20L;
            }
        }
        if (step < 1) step = 1;                                                  // 1 warn (Pester, and the warnings)
        else if (step < 2 && marks) { m.lit.add(target.getUUID()); step = 2; }   // 2 light it up (Magelight)
        else if (step < 3 && marks) {                                            // 3 mark it: the outline builds up monster by monster
            if (m.marked.size() < maxMarked(tier)) m.marked.put(target.getUUID(), now + MARK_TICKS);
            step = 3;
        } else if (step < 4 && tier >= 4 && data.has(FairyTree.Ability.HEX) && !timid) { // 4 one debuff
            if (now >= m.nextHex && hex(p, f, m, target, now, tier, style)) step = 4;
        } else if (!after(target, p)) m.hopAt = Math.min(m.hopAt, now);           // 5 nothing more to do on a calm one: hop on
        m.steps.put(target.getUUID(), Math.max(step, m.steps.getOrDefault(target.getUUID(), 0)));
        if (m.marked.containsKey(target.getUUID())) m.marked.put(target.getUUID(), now + MARK_TICKS);
        if (marks && now >= m.nextOutline && !m.marked.isEmpty()) {
            m.nextOutline = now + 40;
            HighlightPayload.sendEntities(p, FairyEntity.ALERT_MONSTER, 50, markedMobs(level, m).stream().map(Mob::getId).toList());
        }

        // Meddle first: a hissing creeper beside you is the most urgent thing there is
        if (data.has(FairyTree.Ability.MEDDLE) && tier >= 2) meddle(p, f, m, foes, now, tier, data, style);
        if (fight && tier >= 3 && data.has(FairyTree.Ability.STING) && now >= m.nextSting) sting(p, f, m, foes, target, now, tier, prof, style);
        if (fight && tier >= 5) {
            if (data.has(FairyTree.Ability.SWARM) && swarmFits(p, foes)) FairySwarm.call(p, f, prof);
            if (data.has(FairyTree.Ability.WILD_MAGIC) && now >= m.nextWild && !timid) wildMagic(p, f, m, foes, after(target, p) ? target
                    : foes.stream().filter(e -> after(e, p)).findFirst().get(), now, style);
        }
        if (after(target, p) && !timid && tier >= 3 && data.has(FairyTree.Ability.THISTLEDOWN) && now >= m.nextThistle) thistledown(p, f, m, target, now, tier, style);
        // Hex: with the one she's on done, a debuff for another marked monster that has none yet (still one per cast)
        if (tier >= 4 && data.has(FairyTree.Ability.HEX) && now >= m.nextHex && step >= 4)
            for (Mob other : markedMobs(level, m)) if (other != target && !fullyHexed(other) && hex(p, f, m, other, now, tier, style)) break;
        updateLights(p, m, level, data, tier);
    }

    private static int maxMarked(int tier) { return tier >= 4 ? 12 : 6; }

    /** When a boss was first seen near each player, and when the Swarm may come for it (rule 3). */
    private static final Map<UUID, Long> BOSS_DUE = new HashMap<>();

    /**
     * Swarm fits (0.28.0), any one of: you're low (below swarmHealth) with a monster after you; a crowd of swarmCrowd monsters
     * after you within swarmCrowdRadius; or a boss has been fighting near you for a random swarmBossDelay seconds.
 */
    public static boolean swarmFits(ServerPlayer p, List<Mob> foes) {
        long now = p.serverLevel().getGameTime();
        boolean boss = foes.stream().anyMatch(FairyCombat::isBoss);
        if (!boss) BOSS_DUE.remove(p.getUUID());
        else if (!BOSS_DUE.containsKey(p.getUUID())) {
            var d = Config.SWARM_BOSS_DELAY.get();
            int lo = d.isEmpty() ? 5 : d.get(0), hi = d.size() < 2 ? lo : Math.max(lo, d.get(1));
            BOSS_DUE.put(p.getUUID(), now + (lo + p.getRandom().nextInt(hi - lo + 1)) * 20L);
        }
        long after = foes.stream().filter(e -> after(e, p)).count();
        if (after >= 1 && p.getHealth() < p.getMaxHealth() * Config.SWARM_HEALTH.get()) return true;
        double cr = Config.SWARM_CROWD_RADIUS.get();
        if (foes.stream().filter(e -> after(e, p) && e.distanceToSqr(p) <= cr * cr).count() >= Config.SWARM_CROWD.get()) return true;
        return boss && now >= BOSS_DUE.get(p.getUUID());
    }

    /** Right when you're hurt (0.28.0): each fairy out with Swarm checks at once, so it lands between two hits. */
    public static void hurtCheck(ServerPlayer p) {
        if (!Config.COMBAT.get() || p.isCreative() || p.isSpectator() || FairySwarm.active(p)) return;
        FairyManager.forEachOut(p, f -> {
            if (FairySwarm.active(p) || f.isStopped()) return;
            FairyData data = p.getData(FairyCompanion.FAIRY_DATA);
            FairyProfile prof = data.leaderProfile();
            if (prof == null || data.tier(FairyTree.Branch.COMBAT) < 5 || !data.has(FairyTree.Ability.SWARM)) return;
            int r = (int) Math.round(radius(5) * FairyTraits.combatRadius(prof.traitEnum()));
            List<Mob> foes = foes(p, r);
            if (foes.stream().anyMatch(e -> after(e, p)) && swarmFits(p, foes)) FairySwarm.call(p, f, prof);
        });
    }

    /** The worst danger gets every fairy at once from Combat 4: a boss, a hissing creeper beside you, what is hurting you now. */
    private static boolean pileOn(Mob e, ServerPlayer p) {
        return isBoss(e) || hissing(e, p, 7) || e == p.getLastHurtByMob() && p.tickCount - p.getLastHurtByMobTimestamp() < 100;
    }

    /** Monsters the other fairies out are on right now (for teamwork). */
    private static java.util.Set<UUID> othersOn(ServerPlayer p) {
        java.util.Set<UUID> s = new java.util.HashSet<>();
        UUID me = FairyManager.key(p);
        for (FairyEntity o : FairyManager.all(p)) {
            if (o.getProfileId() == null || o.getProfileId().equals(me)) continue;
            Memory om = MEMORY.get(o.getProfileId());
            if (om != null && om.current != null) s.add(om.current);
        }
        return s;
    }

    /** Whether another fairy out has this monster marked (combo: her spark hits harder). */
    private static boolean markedByAnother(ServerPlayer p, Mob mob) {
        UUID me = FairyManager.key(p);
        for (FairyEntity o : FairyManager.all(p)) {
            if (o.getProfileId() == null || o.getProfileId().equals(me)) continue;
            Memory om = MEMORY.get(o.getProfileId());
            if (om != null && om.marked.containsKey(mob.getUUID())) return true;
        }
        return false;
    }

    /** Monsters within the radius that are after you, plus calm monsters you can see close by. */
    public static List<Mob> foes(ServerPlayer p, int r) {
        List<Mob> l = new ArrayList<>();
        if (r <= 0) return l;
        for (Mob mob : p.level().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(r), e -> e.isAlive() && FairySpells.isFoe(e, p, 64))) {
            double d = mob.distanceTo(p);
            if (d > r || Math.abs(mob.getY() - p.getY()) > 10) continue;
            if (after(mob, p) || mob instanceof Enemy && d <= CALM_RANGE && p.hasLineOfSight(mob)) l.add(mob);
        }
        return l;
    }

    /** After you: targeting you, hurt you, or an angry neutral mob. */
    private static boolean after(Mob mob, ServerPlayer p) {
        return mob.getTarget() == p || mob == p.getLastHurtByMob() || mob instanceof net.minecraft.world.entity.NeutralMob n && n.isAngryAt(p);
    }

    private static boolean hissing(Mob mob, ServerPlayer p, double within) {
        return mob instanceof Creeper c && (c.getSwellDir() > 0 || c.getSwelling(1F) > 0) && c.distanceToSqr(p) < within * within;
    }

    /**
     * What she goes for: a hissing creeper beside you, then her arch enemy (Combat 3), what hurt you, the nearest monster
     * after you, then (Mark) a tour of the calm ones. From Combat 3 she leaves ordinary monsters another fairy is on to
     * her; from Combat 4 the worst danger is shared by everyone.
 */
    @Nullable
    private static Mob pick(ServerPlayer p, Memory m, List<Mob> foes, long now, int tier, FairyData data, FairyProfile prof, FairyProfile.Style style) {
        foes = foes.stream().filter(e -> !FairyArch.avoids(prof, e, now)).toList(); // 0.37.0: a dread while she's Scared
        if (foes.isEmpty()) return null;
        Comparator<Mob> near = Comparator.comparingDouble(e -> e.distanceToSqr(p));
        for (Mob e : foes) if (hissing(e, p, 7)) return e;
        for (Mob e : foes) if (FairyArch.braveAgainst(prof, e, now)) return e; // 0.37.0: a Brave fairy goes for a dread first
        if (data.has(FairyTree.Ability.ARCH_ENEMY)) // her nemesis next (0.37.0: at any tier)
            for (Mob e : foes) if (FairyArch.hates(prof, e, now)) return e;
        // teamwork: from tier 3 ordinary monsters another fairy is on are left to her (unless nothing else is left)
        java.util.Set<UUID> taken = tier >= 3 ? othersOn(p) : java.util.Set.of();
        List<Mob> free = foes.stream().filter(e -> !taken.contains(e.getUUID()) || tier >= 4 && pileOn(e, p)).toList();
        List<Mob> pool = free.isEmpty() ? foes : free;
        LivingEntity hurt = p.getLastHurtByMob();
        if (hurt instanceof Mob hm && pool.contains(hm) && p.tickCount - p.getLastHurtByMobTimestamp() < 100) return hm;
        Mob current = m.current == null ? null : pool.stream().filter(e -> e.getUUID().equals(m.current)).findFirst().orElse(null);
        // a monster that is after you comes first, the nearest one; it only stays on its current one while that one is
        // also after you and not clearly further away (3 blocks of slack, so it doesn't flicker between two)
        Mob chaser = pool.stream().filter(e -> after(e, p)).min(near).orElse(null);
        if (chaser != null) {
            // a Guard always switches to the one closest to you
            if (style != FairyProfile.Style.GUARD && current != null && current != chaser && after(current, p) && current.distanceTo(p) <= chaser.distanceTo(p) + 3) return current;
            return chaser;
        }
        // nothing is after you: she tours the calm ones to mark them, nearest unmarked first
        List<Mob> calm = pool;
        boolean hop = tier >= 2 && data.has(FairyTree.Ability.MARK) && calm.size() > 1 && now >= m.hopAt;
        if (current != null && calm.contains(current) && !hop) return current;
        if (hop) {
            m.hopAt = now + (tier >= 4 ? 20 : 40);
            Mob next = calm.stream().filter(e -> e != current && !m.marked.containsKey(e.getUUID())).min(near)
                    .orElse(calm.stream().filter(e -> e != current).min(Comparator.comparingLong(e -> m.marked.getOrDefault(e.getUUID(), 0L))).orElse(null));
            if (next != null) return next;
        }
        return calm.stream().min(near).orElse(null);
    }

    private static List<Mob> markedMobs(ServerLevel level, Memory m) {
        List<Mob> l = new ArrayList<>();
        for (UUID id : m.marked.keySet()) if (level.getEntity(id) instanceof Mob mob && mob.isAlive()) l.add(mob);
        return l;
    }

    private static boolean isBoss(LivingEntity e) { return e.getType().is(Tags.EntityTypes.BOSSES); }

    // ------------------------------------------------------------------ Mark: Thistledown

    private static void thistledown(ServerPlayer p, FairyEntity f, Memory m, Mob target, long now, int tier, FairyProfile.Style style) {
        if (isBoss(target) || !target.onGround() || target.hasEffect(MobEffects.LEVITATION) || hissing(target, p, 4)) return;
        if (FairyManager.sparkle(p) < Config.THISTLEDOWN_COST.get()) return;
        if (FairySpells.attempt(p, f, FairyTree.Branch.COMBAT, Config.THISTLEDOWN_COST.get())) {
            // grows with each tier: 1 s up at tier 2, then higher and longer
            int ticks = 20 + 10 * (tier - 2), amp = tier >= 5 ? 2 : tier >= 3 ? 1 : 0;
            if (tier >= 4) { // 0.33.0: from Combat 4 she lifts it clear of the trees around it, then throws it
                ticks = Math.max(ticks, liftTicks(p.serverLevel(), target, amp));
                FLINGS.add(new Fling(p.getUUID(), target.getUUID(), now + ticks, throwTo(p.serverLevel(), target.blockPosition(), p.position())));
            }
            target.addEffect(new MobEffectInstance(MobEffects.LEVITATION, ticks, amp), f);
            f.castOn(target, FairyEntity.Spell.LIFT);
            m.nextThistle = now + Math.round(FairySpells.cooldown(p, Config.THISTLEDOWN_COOLDOWN.get(), tier) * styleMult(style, 1.2, 0.7));
        } else m.nextThistle = now + 100;
    }

    /** 0.33.0: a monster lifted by Thistledown (Combat 4+), to be thrown toward {@code to} when the lift ends. */
    record Fling(UUID owner, UUID mob, long at, Vec3 to) {}
    private static final List<Fling> FLINGS = new java.util.ArrayList<>();

    /** How long to lift it so it ends a block above anything solid right around it (tree tops), at most 4 s. */
    public static int liftTicks(ServerLevel level, Mob mob, int amp) {
        BlockPos b = mob.blockPosition();
        int top = 0;
        for (int dy = 1; dy <= 12; dy++)
            for (BlockPos q : BlockPos.betweenClosed(b.offset(-1, dy, -1), b.offset(1, dy, 1)))
                if (!level.getBlockState(q).getCollisionShape(level, q).isEmpty() || level.getBlockState(q).is(net.minecraft.tags.BlockTags.LEAVES)) top = dy;
        double rise = Math.max(3, top + 1 - mob.getBbHeight() + 1); // its feet a block over the top
        double speed = 0.05 * (amp + 1) * 0.9; // levitation's climbing speed per tick, a little under its top speed
        return (int) Math.min(80, Math.ceil(rise / speed) + 5);
    }

    /**
     * Where to throw it: 3 to 5 blocks further from you; toward a drop of 4 or more blocks if there is one that way, so the
     * fall does the work. Never back toward you.
 */
    public static Vec3 throwTo(ServerLevel level, BlockPos from, Vec3 you) {
        Vec3 away = Vec3.atBottomCenterOf(from).subtract(you).multiply(1, 0, 1);
        away = away.lengthSqr() < 0.01 ? new Vec3(1, 0, 0) : away.normalize();
        Vec3 best = null;
        double bestScore = -1;
        for (int a = 0; a < 16; a++) {
            double ang = a * Math.PI / 8;
            Vec3 dir = new Vec3(Math.cos(ang), 0, Math.sin(ang));
            double dot = dir.dot(away);
            if (dot < 0.2) continue; // not toward you, nor along you
            for (int d = 3; d <= 5; d++) {
                BlockPos q = BlockPos.containing(from.getX() + 0.5 + dir.x * d, from.getY(), from.getZ() + 0.5 + dir.z * d);
                int depth = 0;
                while (depth < 24 && level.getBlockState(q.below(depth + 1)).getCollisionShape(level, q.below(depth + 1)).isEmpty()
                        && level.getFluidState(q.below(depth + 1)).isEmpty()) depth++;
                if (depth >= 4 && level.getBlockState(q).getCollisionShape(level, q).isEmpty()) {
                    double score = depth + dot * 4;
                    if (score > bestScore) { bestScore = score; best = Vec3.atBottomCenterOf(q); }
                    break;
                }
            }
        }
        return best != null ? best : Vec3.atBottomCenterOf(from).add(away.scale(4));
    }

    /** Every tick: a lifted monster whose time is up is thrown, a puff of fluff behind it. */
    public static void tickFlings(ServerPlayer p) {
        if (FLINGS.isEmpty()) return;
        long now = p.serverLevel().getGameTime();
        FLINGS.removeIf(fl -> {
            if (now > fl.at() + 200) return true; // stale (its player left)
            if (!fl.owner().equals(p.getUUID()) || now < fl.at()) return false;
            if (p.serverLevel().getEntity(fl.mob()) instanceof Mob mob && mob.isAlive()) fling(mob, fl.to());
            return true;
        });
    }

    /** Throws it so it lands near {@code to}: in the air a monster keeps about 91% of its sideways speed each tick. */
    static void fling(Mob mob, Vec3 to) {
        mob.removeEffect(MobEffects.LEVITATION);
        Vec3 d = to.subtract(mob.position()).multiply(1, 0, 1);
        double len = d.length();
        if (len < 0.5) return;
        double v = Math.min(1.0, len * 0.09 / 0.75); // about 3/4 of its sideways run happens before it lands
        mob.setDeltaMovement(d.scale(v / len).add(0, 0.25, 0));
        mob.hurtMarked = true;
        if (mob.level() instanceof ServerLevel sl)
            cubicdreams.fairycompanion.entity.FairyFx.particles(sl, ParticleTypes.WHITE_ASH, mob.getX(), mob.getY() + 0.5, mob.getZ(), 12, 0.3, 0.3, 0.3, 0.02);
    }

    // ------------------------------------------------------------------ Meddle

    private static void meddle(ServerPlayer p, FairyEntity f, Memory m, List<Mob> foes, long now, int tier, FairyData data, FairyProfile.Style style) {
        // fizzle a creeper that is about to blow (tier 3)
        if (data.has(FairyTree.Ability.FIZZLE) && now >= m.nextFizzle) { // 0.36.0: Combat 4 (was 3)
            Mob c = foes.stream().filter(e -> hissing(e, p, 6)).min(Comparator.comparingDouble(e -> e.distanceToSqr(p))).orElse(null);
            if (c instanceof Creeper creeper && FairyManager.sparkle(p) >= Config.FIZZLE_COST.get()) {
                if (FairySpells.attempt(p, f, FairyTree.Branch.COMBAT, Config.FIZZLE_COST.get())) {
                    fizzle(creeper, p);
                    f.castOn(creeper, FairyEntity.Spell.FIZZLE);
                    p.displayClientMessage(FairyVoice.msg("message.cubicdreams_fairy_companion.fizzled", f.getDisplayName(), creeper.getName()), true);
                    m.nextFizzle = now + FairySpells.cooldown(p, Config.FIZZLE_COOLDOWN.get(), tier);
                    return;
                }
                m.nextFizzle = now + 20; // it tries again quickly: this one matters
            }
        }
        // push back a monster right next to you
        if (now >= m.nextPush && FairyManager.sparkle(p) >= Config.PUSH_COST.get()) {
            double reach = style == FairyProfile.Style.GUARD ? 3.5 : 2.5;
            Mob close = foes.stream().filter(e -> e.distanceToSqr(p) < reach * reach && !isBoss(e) && after(e, p))
                    .min(Comparator.comparingDouble(e -> e.distanceToSqr(p))).orElse(null);
            if (close != null) {
                if (FairySpells.attempt(p, f, FairyTree.Branch.COMBAT, Config.PUSH_COST.get())) {
                    close.knockback(1.6 + 0.2 * (tier - 2), p.getX() - close.getX(), p.getZ() - close.getZ()); // 0.24.0: stronger, so you notice
                    close.hurtMarked = true;
                    f.castOn(close, FairyEntity.Spell.PUSH);

                    m.nextPush = now + Math.round(FairySpells.cooldown(p, Config.PUSH_COOLDOWN.get(), tier) * (style == FairyProfile.Style.GUARD ? 0.5 : 1.0));
                } else m.nextPush = now + 60;
                return;
            }
        }
        // lure one of two or more chasers away for a few seconds
        if (data.has(FairyTree.Ability.LURE) && now >= m.nextLure && m.lured == null && FairyManager.sparkle(p) >= Config.LURE_COST.get()) {
            List<Mob> chasers = foes.stream().filter(e -> e.getTarget() == p && !(e instanceof Creeper) && !isBoss(e)).toList();
            if (chasers.size() >= 2) {
                Mob lure = chasers.stream().max(Comparator.comparingDouble(e -> e.distanceToSqr(p))).get(); // the one furthest back
                if (FairySpells.attempt(p, f, FairyTree.Branch.COMBAT, Config.LURE_COST.get())) {
                    Vec3 away = lure.position().subtract(p.position()).multiply(1, 0, 1);
                    if (away.lengthSqr() < 0.01) away = new Vec3(1, 0, 0);
                    m.lured = lure.getUUID();
                    m.lureSpot = lure.position().add(away.normalize().scale(8));
                    m.lureUntil = now + 80 + 20L * (tier - 3);
                    f.castOn(lure, FairyEntity.Spell.LURE);
                    p.displayClientMessage(FairyVoice.msg("message.cubicdreams_fairy_companion.lured", f.getDisplayName(), lure.getName()), true);
                    m.nextLure = now + Math.round(FairySpells.cooldown(p, Config.LURE_COOLDOWN.get(), tier) * (style == FairyProfile.Style.TRICKSTER ? 0.7 : 1.0));
                } else m.nextLure = now + 100;
            }
        }
    }

    /**
     * Sting (tier 3): a spark at the monster she's on, while it's after you; from tier 4 it jumps to a second monster close
     * to the first (stronger and farther at tier 5). Focus makes it stronger; so does a mark from another fairy (tier 4
     * combo), her nemesis (0.37.0: 25% harder at any tier) and dreads once she's Seasoned. A Hunter shoots more often and farther, a Trickster less.
 */
    private static void sting(ServerPlayer p, FairyEntity f, Memory m, List<Mob> foes, Mob target, long now, int tier, FairyProfile prof, FairyProfile.Style style) {
        if (FairyArch.timid(prof, target, now)) return; // 0.37.0: Wary of a dread, she only pokes it
        boolean arch = FairyArch.hates(prof, target, now);
        double every = Config.ZAP_INTERVAL.get() * styleMult(style, 0.7, 1.3) * (style == FairyProfile.Style.GUARD ? 1.2 : 1.0);
        m.nextSting = now + Math.max(5, Math.round(every));
        double reach = style == FairyProfile.Style.HUNTER ? 16 : 12;
        if (!after(target, p) && !arch || target.distanceToSqr(f) > reach * reach) return;
        if (!FairySpells.attempt(p, f, FairyTree.Branch.COMBAT, Config.ZAP_COST.get())) return;
        ServerLevel level = p.serverLevel();
        double mult = FairyFocus.mult(p) * (tier >= 4 ? 1.25 : 1.0) * FairyArch.mult(prof, target, now)
                * (tier >= 4 && markedByAnother(p, target) ? 1.25 : 1.0);
        float dmg = (float) (Config.ZAP_DAMAGE.get() * mult);
        f.castOn(target, FairyEntity.Spell.ZAP);
        target.hurt(level.damageSources().indirectMagic(f, p), dmg);
        if (tier < 4) return;
        double jump = tier >= 5 ? 6 : 4;
        foes.stream().filter(e -> e != target && e.isAlive() && e.distanceToSqr(target) < jump * jump)
                .min(Comparator.comparingDouble(e -> e.distanceToSqr(target))).ifPresent(second -> {
                    cubicdreams.fairycompanion.entity.FairyFx.particles(level, ParticleTypes.ELECTRIC_SPARK, second.getX(), second.getY() + second.getBbHeight() * 0.6, second.getZ(), 8, 0.2, 0.3, 0.2, 0.05);
                    second.hurt(level.damageSources().indirectMagic(f, p), dmg * 0.6F);
                });
    }

    /** A style's multiplier: Hunter gets {@code hunter}, Trickster {@code trickster}, Guard 1. */
    private static double styleMult(FairyProfile.Style s, double hunter, double trickster) {
        return s == FairyProfile.Style.HUNTER ? hunter : s == FairyProfile.Style.TRICKSTER ? trickster : 1.0;
    }

    /**
     * Hex (tier 4): one debuff on one monster per cast, the first it doesn't have yet: slowness, weakness, then brittle
     * (less armour). A Trickster casts it more often. Returns true if something was cast or the monster has them all.
 */
    private static boolean hex(ServerPlayer p, FairyEntity f, Memory m, Mob mob, long now, int tier, FairyProfile.Style style) {
        var which = nextHex(mob);
        if (which == null) return true;
        if (FairyManager.sparkle(p) < Config.HEX_COST.get()) return false;
        long cd = Math.round(Config.byTier(Config.HEX_SECONDS.get(), tier) * 20 * styleMult(style, 1.0, 0.6));
        if (!FairySpells.attempt(p, f, FairyTree.Branch.COMBAT, Config.HEX_COST.get())) { m.nextHex = now + 20; return false; }
        m.nextHex = now + Math.max(10, cd);
        mob.addEffect(new MobEffectInstance(which, Config.HEX_TICKS.get(), 0), f);
        f.castOn(mob, FairyEntity.Spell.CHARM);
        cubicdreams.fairycompanion.entity.FairyFx.particles(p.serverLevel(), ParticleTypes.GLOW, mob.getX(), mob.getY() + mob.getBbHeight() * 0.7, mob.getZ(), 6,
                mob.getBbWidth() * 0.4, mob.getBbHeight() * 0.3, mob.getBbWidth() * 0.4, 0.01);
        return true;
    }

    @Nullable
    private static net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> nextHex(Mob mob) {
        if (!mob.hasEffect(MobEffects.MOVEMENT_SLOWDOWN)) return MobEffects.MOVEMENT_SLOWDOWN;
        if (!mob.hasEffect(MobEffects.WEAKNESS)) return MobEffects.WEAKNESS;
        if (!mob.hasEffect(cubicdreams.fairycompanion.effect.FairyEffects.BRITTLE)) return cubicdreams.fairycompanion.effect.FairyEffects.BRITTLE;
        return null;
    }

    private static boolean fullyHexed(Mob mob) { return nextHex(mob) == null; }

    /** Stops a creeper's fuse: resets its swell, sends it back a few blocks and makes it forget you for a moment. */
    static void fizzle(Creeper c, ServerPlayer p) {
        c.setSwellDir(-1);
        try {
            var swell = net.neoforged.fml.util.ObfuscationReflectionHelper.findField(Creeper.class, "swell");
            swell.setInt(c, 0);
        } catch (RuntimeException | IllegalAccessException e) {
            com.mojang.logging.LogUtils.getLogger().debug("Couldn't reset a creeper's fuse; pushing it away only", e);
        }
        c.setTarget(null);
        c.knockback(1.6, p.getX() - c.getX(), p.getZ() - c.getZ());
        c.hurtMarked = true;
    }

    // ------------------------------------------------------------------ Magelight and fairy dust

    /** Magelight: a light block at the head of up to four lit monsters, moved as they move, removed when they're forgotten. */
    private static void updateLights(ServerPlayer p, Memory m, ServerLevel level, FairyData data, int tier) {
        boolean on = tier >= 2 && data.has(FairyTree.Ability.MARK) && Config.MAGELIGHT_LIGHT.get() && Config.LIGHT_ENABLED.get();
        if (m.lightLevel != null && m.lightLevel != level.dimension()) clearLights(p.server, m);
        Map<UUID, BlockPos> want = new HashMap<>();
        if (on) for (Mob mob : litMobs(level, m)) {
            if (want.size() >= MAX_LIGHTS) break;
            BlockPos at = BlockPos.containing(mob.getEyePosition());
            BlockPos had = m.lights.get(mob.getUUID());
            // 0.33.0: when its eye spot is taken (often by a fairy's own light right beside you), the spot above or its feet
            BlockPos[] spots = {at, at.above(), mob.blockPosition()};
            if (had != null && java.util.Arrays.asList(spots).contains(had) && level.getBlockState(had).is(net.minecraft.world.level.block.Blocks.LIGHT)) {
                want.put(mob.getUUID(), had);
                continue;
            }
            BlockPos put = null;
            for (BlockPos c : spots) if (FairyLights.place(level, c, 10)) { put = c.immutable(); break; }
            if (put != null) want.put(mob.getUUID(), put);
            else if (had != null && level.getBlockState(had).is(net.minecraft.world.level.block.Blocks.LIGHT)) want.put(mob.getUUID(), had);
        }
        for (var e : m.lights.entrySet()) if (!e.getValue().equals(want.get(e.getKey()))) FairyLights.remove(level, e.getValue());
        m.lights.clear();
        m.lights.putAll(want);
        m.lightLevel = want.isEmpty() ? null : level.dimension();
    }

    private static void clearLights(MinecraftServer server, Memory m) {
        if (m.lightLevel != null) {
            ServerLevel l = server.getLevel(m.lightLevel);
            if (l != null) for (BlockPos q : m.lights.values()) FairyLights.remove(l, q);
        }
        m.lights.clear();
        m.lightLevel = null;
    }

    private static List<Mob> litMobs(ServerLevel level, Memory m) {
        List<Mob> l = new ArrayList<>();
        for (UUID id : m.lit) if (level.getEntity(id) instanceof Mob mob && mob.isAlive()) l.add(mob);
        return l;
    }

    // ------------------------------------------------------------------ Wild Magic

    private static void wildMagic(ServerPlayer p, FairyEntity f, Memory m, List<Mob> foes, Mob target, long now, FairyProfile.Style style) {
        if (FairyManager.sparkle(p) < Config.WILD_MAGIC_COST.get()) return;
        List<Wild> fits = new ArrayList<>();
        Mob creeper = foes.stream().filter(e -> hissing(e, p, 5) || e instanceof Creeper && e.distanceToSqr(p) < 16).findFirst().orElse(null);
        Mob whiskable = creeper != null && !isBoss(creeper) ? creeper
                : !isBoss(target) && target.distanceToSqr(p) < 9 && p.getHealth() < p.getMaxHealth() * 0.4F ? target : null;
        long near = foes.stream().filter(e -> e.distanceToSqr(p) < 8 * 8).count();
        if (whiskable != null) fits.add(Wild.WHISK);
        if (near >= 3 && now >= m.ringUntil) fits.add(Wild.BRAMBLE);
        if (foes.size() >= 2 && m.glamourA == null) fits.add(Wild.GLAMOUR);
        if (fits.isEmpty()) return;
        // the most fitting spell, unless it was the last one and something else also fits: it varies its moves
        Wild pick = fits.size() > 1 && fits.get(0) == m.lastWild && fits.get(0) != Wild.WHISK ? fits.get(1) : fits.get(0);
        boolean ok = FairySpells.attempt(p, f, FairyTree.Branch.COMBAT, Config.WILD_MAGIC_COST.get());
        if (!ok) { m.nextWild = now + 100; return; }
        m.lastWild = pick;
        m.nextWild = now + Math.round(FairySpells.cooldown(p, Config.WILD_MAGIC_COOLDOWN.get(), 5) * styleMult(style, 1.0, 0.7));
        switch (pick) {
            case WHISK -> whisk(p, f, whiskable);
            case BRAMBLE -> {
                m.ringCentre = p.position();
                m.ringUntil = now + 200;
                f.castOn(p, FairyEntity.Spell.RING);
            }
            case GLAMOUR -> {
                Mob a = target, b = foes.stream().filter(e -> e != a).min(Comparator.comparingDouble(e -> e.distanceToSqr(a))).orElse(null);
                if (b == null) return;
                m.glamourA = a.getUUID();
                m.glamourB = b.getUUID();
                m.glamourUntil = now + 160;
                f.castOn(a, FairyEntity.Spell.CHARM);
                a.setTarget(b);
                if (b.getTarget() == p) b.setTarget(a);
            }
        }
        p.displayClientMessage(FairyVoice.msg("message.cubicdreams_fairy_companion.wild." + pick.name().toLowerCase(java.util.Locale.ROOT), f.getDisplayName()), true);
    }

    /** Whisked away: the monster vanishes in a swirl and lands somewhere 8 to 16 blocks from you. */
    static boolean whisk(ServerPlayer p, FairyEntity f, Mob mob) {
        f.castOn(mob, FairyEntity.Spell.WHISK);
        if (mob instanceof Creeper c) fizzle(c, p);
        var rnd = mob.getRandom();
        for (int i = 0; i < 16; i++) {
            double a = rnd.nextDouble() * Math.PI * 2, d = 8 + rnd.nextDouble() * 8;
            double x = p.getX() + Math.cos(a) * d, z = p.getZ() + Math.sin(a) * d;
            double y = Mth.clamp(p.getY() + rnd.nextInt(9) - 4, p.level().getMinBuildHeight(), p.level().getMaxBuildHeight() - 1);
            if (mob.randomTeleport(x, y, z, true)) {
                mob.setTarget(null);
                cubicdreams.fairycompanion.entity.FairyFx.particles(((ServerLevel) p.level()), ParticleTypes.PORTAL, mob.getX(), mob.getY() + 0.5, mob.getZ(), 30, 0.4, 0.6, 0.4, 0.3);
                return true;
            }
        }
        return false;
    }

    /** Spells that last a while: lure, Bramble ring, Glamour. */
    private static void tickOngoing(ServerPlayer p, FairyEntity f, Memory m, ServerLevel level, long now, FairyData data, int tier) {
        if (m.lured != null) {
            if (now < m.lureUntil && level.getEntity(m.lured) instanceof Mob mob && mob.isAlive()) {
                mob.setTarget(null);
                mob.getNavigation().moveTo(m.lureSpot.x, m.lureSpot.y, m.lureSpot.z, 1.1);
                cubicdreams.fairycompanion.entity.FairyFx.particles(level, new DustParticleOptions(rgb(f.getColor()), 1.0F), mob.getX(), mob.getY() + mob.getBbHeight() + 0.4, mob.getZ(), 3, 0.2, 0.2, 0.2, 0);
            } else m.lured = null;
        }
        if (now < m.ringUntil) {
            Vec3 c = m.ringCentre;
            double R = 4.0;
            Vector3f col = rgb(f.getColor());
            for (int i = 0; i < 24; i++) {
                double a = i * Math.PI * 2 / 24 + now * 0.05;
                cubicdreams.fairycompanion.entity.FairyFx.particles(level, new DustParticleOptions(col, 1.2F), c.x + Math.cos(a) * R, c.y + 0.2, c.z + Math.sin(a) * R, 1, 0, 0.05, 0, 0);
            }
            cubicdreams.fairycompanion.entity.FairyFx.particles(level, ParticleTypes.END_ROD, c.x, c.y + 0.3, c.z, 4, R * 0.6, 0.1, R * 0.6, 0.01);
            for (Mob mob : level.getEntitiesOfClass(Mob.class, new net.minecraft.world.phys.AABB(c, c).inflate(R, 3, R),
                    e -> e.isAlive() && FairySpells.isFoe(e, p, 64) && e.position().distanceToSqr(c.x, e.getY(), c.z) < R * R)) {
                if (!isBoss(mob)) {
                    mob.knockback(0.8, c.x - mob.getX(), c.z - mob.getZ());
                    mob.hurtMarked = true;
                }
                mob.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 1), f);
            }
        }
        if (m.glamourA != null) {
            if (now < m.glamourUntil && level.getEntity(m.glamourA) instanceof Mob a && a.isAlive()
                    && level.getEntity(m.glamourB) instanceof Mob b && b.isAlive()) {
                a.setTarget(b);
                if (b.getTarget() == p) b.setTarget(a);
                cubicdreams.fairycompanion.entity.FairyFx.particles(level, ParticleTypes.WITCH, a.getX(), a.getY() + a.getBbHeight() + 0.3, a.getZ(), 2, 0.2, 0.1, 0.2, 0);
            } else {
                if (level.getEntity(m.glamourA) instanceof Mob a && a.isAlive() && a.getTarget() instanceof Mob) a.setTarget(null);
                m.glamourA = m.glamourB = null;
            }
        }
    }

    private static Vector3f rgb(int c) {
        return new Vector3f(((c >> 16) & 255) / 255F, ((c >> 8) & 255) / 255F, (c & 255) / 255F);
    }

    // ------------------------------------------------------------------ for tests and the rest of the mod

    @Nullable public static UUID currentTarget(ServerPlayer p) { Memory m = MEMORY.get(FairyManager.key(p)); return m == null ? null : m.current; }
    public static boolean isMarked(ServerPlayer p, LivingEntity e) { Memory m = MEMORY.get(FairyManager.key(p)); return m != null && m.marked.containsKey(e.getUUID()); }
    public static boolean ringActive(ServerPlayer p) { Memory m = MEMORY.get(FairyManager.key(p)); return m != null && p.level().getGameTime() < m.ringUntil; }
    @Nullable public static Wild lastWild(ServerPlayer p) { Memory m = MEMORY.get(FairyManager.key(p)); return m == null ? null : m.lastWild; }
    public static int lightCount(ServerPlayer p) { Memory m = MEMORY.get(FairyManager.key(p)); return m == null ? 0 : m.lights.size(); }

    /** Ends everything that is going on (lights included); the memory itself is kept for cooldowns. */
    private static void release(ServerPlayer p, Memory m) {
        clearLights(p.server, m);
        m.marked.clear();
        m.current = null;
        m.lured = null;
        m.ringUntil = 0;
        m.glamourA = m.glamourB = null;
        m.steps.clear();
        m.lit.clear();
    }

    public static void forget(ServerPlayer p) {
        BOSS_DUE.remove(p.getUUID());
        for (UUID k : FairyManager.keys(p)) {
            Memory m = MEMORY.remove(k);
            if (m != null) clearLights(p.server, m);
        }
    }

    public static void forgetAll(MinecraftServer server) {
        for (Iterator<Memory> it = MEMORY.values().iterator(); it.hasNext(); ) { clearLights(server, it.next()); it.remove(); }
    }
}
