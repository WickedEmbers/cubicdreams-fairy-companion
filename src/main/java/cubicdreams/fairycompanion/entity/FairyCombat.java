package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.FairyLog;

import cubicdreams.fairycompanion.Config;
import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.FairyData;
import cubicdreams.fairycompanion.data.FairyLights;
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
 * The Combat branch (phase 2). Runs on the server every 10 ticks per player. The fairy is a meddler, not a fighter: it
 * pesters, marks, slows and confuses monsters so your weapon does the real work; Sting's spark shots live in FairySpells.
 * <ul>
 *   <li>1 Pester: hovers over the monster that matters most (a hissing creeper, then what hurt you, then what chases you,
 *       then the nearest one you can see), glowing red.</li>
 *   <li>2 Mark: hops between the monsters in range and outlines each; Thistledown lifts one and drops it.</li>
 *   <li>3 Meddle: pushes back a monster right next to you, fizzles hissing creepers, lures one away for a few seconds.
 *       Magelight and fairy dust: marked monsters give off light and are slowed.</li>
 *   <li>4 Sting: spectral vision (every monster in range outlined through walls), Weakness on marked monsters.</li>
 *   <li>5 Wild Magic: Glamour, Fairy ring, Whisked away or Swarm, picked by the situation and varied.</li>
 * </ul>
 * Never players, pets, golems or peaceful animals; neutral mobs only while they are angry at you; bosses are never lifted,
 * lured or whisked away.
 */
public final class FairyCombat {
    /** Entity types she never fights or targets with any spell (data pack tag). */
    public static final net.minecraft.tags.TagKey<net.minecraft.world.entity.EntityType<?>> NEVER_TARGET =
            net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ENTITY_TYPE, FairyCompanion.id("never_target"));

    public enum Wild { GLAMOUR, RING, WHISK, SWARM }

    private static final class Memory {
        final Map<UUID, Long> marked = new HashMap<>();
        @Nullable UUID current;
        long hopAt, nextThistle, nextPush, nextFizzle, nextLure, nextDust, nextSpectral, nextWild, nextOutline, nextSting;
        @Nullable UUID lured; long lureUntil; Vec3 lureSpot = Vec3.ZERO;
        final Map<UUID, BlockPos> lights = new HashMap<>();
        @Nullable ResourceKey<Level> lightLevel;
        @Nullable Wild lastWild;
        long ringUntil; Vec3 ringCentre = Vec3.ZERO;
        @Nullable UUID glamourA, glamourB; long glamourUntil;
        @Nullable UUID swarmTarget; int swarmHits;
    }

    private static final Map<UUID, Memory> MEMORY = new HashMap<>();
    /** Monsters that aren't after you are only pestered this close, and only when you can see them. */
    private static final int CALM_RANGE = 12;
    private static final int MAX_MARKED = 6, MAX_LIGHTS = 4, MARK_TICKS = 200;

    private FairyCombat() {}

    public static int radius(int tier) {
        var l = Config.COMBAT_RADIUS.get();
        if (tier <= 0 || l.isEmpty()) return 0;
        return l.get(Math.min(l.size(), tier) - 1);
    }

    // ------------------------------------------------------------------ the check

    public static void check(ServerPlayer p) {
        Memory m = MEMORY.computeIfAbsent(FairyManager.key(p), k -> new Memory());
        FairyEntity f = FairyManager.get(p);
        FairyData data = p.getData(FairyCompanion.FAIRY_DATA);
        int tier = data.tier(FairyTree.Branch.COMBAT);
        if (f == null || f.isStopped() || !Config.COMBAT.get() || tier < 1 || !p.isAlive() || p.isCreative() || p.isSpectator()
                || p.level().getDifficulty() == net.minecraft.world.Difficulty.PEACEFUL) {
            release(p, m);
            return;
        }
        ServerLevel level = p.serverLevel();
        long now = level.getGameTime();
        int r = (int) Math.round(radius(tier) * FairyTraits.combatRadius(data.leaderProfile().traitEnum()));
        List<Mob> foes = foes(p, r);

        tickOngoing(p, f, m, level, now, data, tier);

        // Mark: forget monsters that died, wandered off or were marked long ago
        m.marked.entrySet().removeIf(e -> e.getValue() < now || !(level.getEntity(e.getKey()) instanceof Mob mob) || !mob.isAlive()
                || mob.distanceToSqr(p) > (r + 8) * (r + 8));

        Mob target = pick(p, m, foes, now, tier, data);
        if (target == null) {
            m.current = null;
            updateLights(p, m, level, data, tier);
            if (tier >= 4 && data.has(FairyTree.Ability.HEX) && now >= m.nextSpectral) spectral(p, m, now, r);
            return;
        }
        if (FairyLog.on() && !target.getUUID().equals(m.current)) {
            Mob nearest = foes.stream().filter(e -> after(e, p)).min(java.util.Comparator.comparingDouble(e -> e.distanceToSqr(p))).orElse(null);
            FairyLog.log(p, "target", "%s, after you: %s, %d monsters in reach, nearest after you: %s", FairyLog.at(target, p), after(target, p) ? "yes" : "no",
                    foes.size(), nearest == null ? "none" : FairyLog.at(nearest, p));
        }
        m.current = target.getUUID();
        if (data.has(FairyTree.Ability.PESTER)) f.engage(target);
        if (tier >= 2 && data.has(FairyTree.Ability.MARK) && m.marked.size() < MAX_MARKED)
            m.marked.putIfAbsent(target.getUUID(), now + MARK_TICKS);
        if (tier >= 2 && data.has(FairyTree.Ability.MARK) && now >= m.nextOutline && !m.marked.isEmpty()) {
            m.nextOutline = now + 40;
            HighlightPayload.sendEntities(p, FairyEntity.ALERT_MONSTER, 50, markedMobs(level, m).stream().map(Mob::getId).toList());
        }

        // it only starts real trouble with monsters that are after you; calm ones are just pestered, marked and dusted
        boolean fight = foes.stream().anyMatch(e -> after(e, p));
        // Meddle first: a hissing creeper beside you is the most urgent thing there is
        if (data.has(FairyTree.Ability.MEDDLE) && tier >= 2) meddle(p, f, m, foes, now, tier, data);
        if (fight && tier >= 3 && data.has(FairyTree.Ability.STING) && now >= m.nextSting) sting(p, f, m, foes, target, now, tier);
        if (fight && tier >= 5 && data.has(FairyTree.Ability.WILD_MAGIC) && now >= m.nextWild) wildMagic(p, f, m, foes, after(target, p) ? target
                : foes.stream().filter(e -> after(e, p)).findFirst().get(), now);
        if (after(target, p) && tier >= 3 && data.has(FairyTree.Ability.THISTLEDOWN) && now >= m.nextThistle) thistledown(p, f, m, target, now, tier);
        if (tier >= 4 && data.has(FairyTree.Ability.HEX) && now >= m.nextDust) dust(p, f, m, level, now, tier);
        updateLights(p, m, level, data, tier);
        if (tier >= 4 && data.has(FairyTree.Ability.HEX) && now >= m.nextSpectral) spectral(p, m, now, r);
    }

    /** Monsters within the radius that are after you, plus calm monsters you can see close by. */
    static List<Mob> foes(ServerPlayer p, int r) {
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

    /** What the fairy goes for: a hissing creeper, what hurt you, what chases you, the nearest; at Mark it hops between them. */
    @Nullable
    private static Mob pick(ServerPlayer p, Memory m, List<Mob> foes, long now, int tier, FairyData data) {
        if (foes.isEmpty()) return null;
        Comparator<Mob> near = Comparator.comparingDouble(e -> e.distanceToSqr(p));
        for (Mob e : foes) if (hissing(e, p, 7)) return e;
        LivingEntity hurt = p.getLastHurtByMob();
        if (hurt instanceof Mob hm && foes.contains(hm) && p.tickCount - p.getLastHurtByMobTimestamp() < 100) return hm;
        Mob current = m.current == null ? null : foes.stream().filter(e -> e.getUUID().equals(m.current)).findFirst().orElse(null);
        // a monster that is after you comes first, the nearest one; it only stays on its current one while that one is
        // also after you and not clearly further away (3 blocks of slack, so it doesn't flicker between two)
        Mob chaser = foes.stream().filter(e -> after(e, p)).min(near).orElse(null);
        if (chaser != null) {
            if (current != null && current != chaser && after(current, p) && current.distanceTo(p) <= chaser.distanceTo(p) + 3) return current;
            return chaser;
        }
        // nothing is after you: it tours the calm ones to mark them, nearest unmarked first
        boolean hop = tier >= 2 && data.has(FairyTree.Ability.MARK) && foes.size() > 1 && now >= m.hopAt;
        if (current != null && !hop) return current;
        if (hop) {
            m.hopAt = now + 40;
            Mob next = foes.stream().filter(e -> !m.marked.containsKey(e.getUUID())).min(near)
                    .orElse(foes.stream().min(Comparator.comparingLong(e -> m.marked.getOrDefault(e.getUUID(), 0L))).orElse(null));
            if (next != null) return next;
        }
        return foes.stream().min(near).orElse(null);
    }

    private static List<Mob> markedMobs(ServerLevel level, Memory m) {
        List<Mob> l = new ArrayList<>();
        for (UUID id : m.marked.keySet()) if (level.getEntity(id) instanceof Mob mob && mob.isAlive()) l.add(mob);
        return l;
    }

    private static boolean isBoss(LivingEntity e) { return e.getType().is(Tags.EntityTypes.BOSSES); }

    // ------------------------------------------------------------------ Mark: Thistledown

    private static void thistledown(ServerPlayer p, FairyEntity f, Memory m, Mob target, long now, int tier) {
        if (isBoss(target) || !target.onGround() || target.hasEffect(MobEffects.LEVITATION) || hissing(target, p, 4)) return;
        if (FairyManager.sparkle(p) < Config.THISTLEDOWN_COST.get()) return;
        if (FairySpells.attempt(p, f, FairyTree.Branch.COMBAT, Config.THISTLEDOWN_COST.get())) {
            // grows with each tier: 1 s up at tier 2, then higher and longer
            int ticks = 20 + 10 * (tier - 2), amp = tier >= 5 ? 2 : tier >= 3 ? 1 : 0;
            target.addEffect(new MobEffectInstance(MobEffects.LEVITATION, ticks, amp), f);
            f.castOn(target, FairyEntity.Spell.LIFT);
            m.nextThistle = now + FairySpells.cooldown(p, Config.THISTLEDOWN_COOLDOWN.get(), tier);
        } else m.nextThistle = now + 100;
    }

    // ------------------------------------------------------------------ Meddle

    private static void meddle(ServerPlayer p, FairyEntity f, Memory m, List<Mob> foes, long now, int tier, FairyData data) {
        // fizzle a creeper that is about to blow (tier 3)
        if (tier >= 3 && data.has(FairyTree.Ability.FIZZLE) && now >= m.nextFizzle) {
            Mob c = foes.stream().filter(e -> hissing(e, p, 6)).min(Comparator.comparingDouble(e -> e.distanceToSqr(p))).orElse(null);
            if (c instanceof Creeper creeper && FairyManager.sparkle(p) >= Config.FIZZLE_COST.get()) {
                if (FairySpells.attempt(p, f, FairyTree.Branch.COMBAT, Config.FIZZLE_COST.get())) {
                    fizzle(creeper, p);
                    f.castOn(creeper, FairyEntity.Spell.FIZZLE);
                    p.displayClientMessage(Component.translatable("message.cubicdreams_fairy_companion.fizzled", f.getDisplayName(), creeper.getName()), true);
                    m.nextFizzle = now + FairySpells.cooldown(p, Config.FIZZLE_COOLDOWN.get(), tier);
                    return;
                }
                m.nextFizzle = now + 20; // it tries again quickly: this one matters
            }
        }
        // push back a monster right next to you
        if (now >= m.nextPush && FairyManager.sparkle(p) >= Config.PUSH_COST.get()) {
            Mob close = foes.stream().filter(e -> e.distanceToSqr(p) < 2.5 * 2.5 && !isBoss(e) && after(e, p))
                    .min(Comparator.comparingDouble(e -> e.distanceToSqr(p))).orElse(null);
            if (close != null) {
                if (FairySpells.attempt(p, f, FairyTree.Branch.COMBAT, Config.PUSH_COST.get())) {
                    close.knockback(1.2 + 0.2 * (tier - 3), p.getX() - close.getX(), p.getZ() - close.getZ());
                    close.hurtMarked = true;
                    f.castOn(close, FairyEntity.Spell.LIFT);
                    m.nextPush = now + FairySpells.cooldown(p, Config.PUSH_COOLDOWN.get(), tier);
                } else m.nextPush = now + 60;
                return;
            }
        }
        // lure one of two or more chasers away for a few seconds
        if (tier >= 3 && data.has(FairyTree.Ability.LURE) && now >= m.nextLure && m.lured == null && FairyManager.sparkle(p) >= Config.LURE_COST.get()) {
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
                    p.displayClientMessage(Component.translatable("message.cubicdreams_fairy_companion.lured", f.getDisplayName(), lure.getName()), true);
                    m.nextLure = now + FairySpells.cooldown(p, Config.LURE_COOLDOWN.get(), tier);
                } else m.nextLure = now + 100;
            }
        }
    }

    /**
     * Sting (tier 3): a spark at the monster she's on, while it's after you; from tier 4 it jumps to a second monster close
     * to the first (stronger and farther at tier 5). Focus makes it stronger.
 */
    private static void sting(ServerPlayer p, FairyEntity f, Memory m, List<Mob> foes, Mob target, long now, int tier) {
        m.nextSting = now + Config.ZAP_INTERVAL.get();
        if (!after(target, p) || target.distanceToSqr(f) > 12 * 12) return;
        if (!FairySpells.attempt(p, f, FairyTree.Branch.COMBAT, Config.ZAP_COST.get())) return;
        ServerLevel level = p.serverLevel();
        float dmg = (float) (Config.ZAP_DAMAGE.get() * FairyFocus.mult(p) * (tier >= 4 ? 1.25 : 1.0));
        f.castOn(target, FairyEntity.Spell.ZAP);
        target.hurt(level.damageSources().indirectMagic(f, p), dmg);
        if (tier < 4) return;
        double jump = tier >= 5 ? 6 : 4;
        foes.stream().filter(e -> e != target && e.isAlive() && e.distanceToSqr(target) < jump * jump)
                .min(Comparator.comparingDouble(e -> e.distanceToSqr(target))).ifPresent(second -> {
                    level.sendParticles(ParticleTypes.ELECTRIC_SPARK, second.getX(), second.getY() + second.getBbHeight() * 0.6, second.getZ(), 8, 0.2, 0.3, 0.2, 0.05);
                    second.hurt(level.damageSources().indirectMagic(f, p), dmg * 0.6F);
                });
    }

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

    private static void dust(ServerPlayer p, FairyEntity f, Memory m, ServerLevel level, long now, int tier) {
        List<Mob> marked = markedMobs(level, m);
        if (marked.isEmpty()) return;
        m.nextDust = now + 60;
        if (FairyManager.sparkle(p) < 1) return;
        FairyManager.spend(p, 1);
        for (Mob mob : marked) {
            mob.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 80, 0), f);
            if (tier >= 4) mob.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 80, 0), f);
            level.sendParticles(ParticleTypes.GLOW, mob.getX(), mob.getY() + mob.getBbHeight() * 0.7, mob.getZ(), 6,
                    mob.getBbWidth() * 0.4, mob.getBbHeight() * 0.3, mob.getBbWidth() * 0.4, 0.01);
        }
    }

    /** Magelight: a light block at the head of up to four marked monsters, moved as they move, removed when they're unmarked. */
    private static void updateLights(ServerPlayer p, Memory m, ServerLevel level, FairyData data, int tier) {
        boolean on = tier >= 2 && data.has(FairyTree.Ability.MARK) && Config.MAGELIGHT_LIGHT.get() && Config.LIGHT_ENABLED.get();
        if (m.lightLevel != null && m.lightLevel != level.dimension()) clearLights(p.server, m);
        Map<UUID, BlockPos> want = new HashMap<>();
        if (on) for (Mob mob : markedMobs(level, m)) {
            if (want.size() >= MAX_LIGHTS) break;
            BlockPos at = BlockPos.containing(mob.getEyePosition());
            BlockPos had = m.lights.get(mob.getUUID());
            if (had != null && had.equals(at)) { want.put(mob.getUUID(), had); continue; }
            if (FairyLights.place(level, at, 10)) want.put(mob.getUUID(), at.immutable());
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

    // ------------------------------------------------------------------ Sting: spectral vision

    private static void spectral(ServerPlayer p, Memory m, long now, int r) {
        m.nextSpectral = now + 40;
        List<Integer> ids = p.level().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(r),
                e -> e.isAlive() && e instanceof Enemy && e.distanceTo(p) <= r && FairySpells.isFoe(e, p, 64)).stream().map(Mob::getId).toList();
        if (!ids.isEmpty()) HighlightPayload.sendEntities(p, FairyEntity.ALERT_MONSTER, 50, ids);
    }

    // ------------------------------------------------------------------ Wild Magic

    /** Set while Wild Magic itself is being paid for (so the reserve below doesn't block it). Server thread only. */
    static boolean castingWild;

    /** Wild Magic is learned, switched on, off cooldown and a fight is on: the other combat spells save sparkle for it. */
    static boolean wildReady(ServerPlayer p) {
        FairyData data = p.getData(FairyCompanion.FAIRY_DATA);
        Memory m = MEMORY.get(FairyManager.key(p));
        return m != null && m.current != null && data.tier(FairyTree.Branch.COMBAT) >= 5 && data.has(FairyTree.Ability.WILD_MAGIC)
                && p.serverLevel().getGameTime() >= m.nextWild;
    }

    private static void wildMagic(ServerPlayer p, FairyEntity f, Memory m, List<Mob> foes, Mob target, long now) {
        if (FairyManager.sparkle(p) < Config.WILD_MAGIC_COST.get()) return;
        List<Wild> fits = new ArrayList<>();
        Mob creeper = foes.stream().filter(e -> hissing(e, p, 5) || e instanceof Creeper && e.distanceToSqr(p) < 16).findFirst().orElse(null);
        Mob whiskable = creeper != null && !isBoss(creeper) ? creeper
                : !isBoss(target) && target.distanceToSqr(p) < 9 && p.getHealth() < p.getMaxHealth() * 0.4F ? target : null;
        long near = foes.stream().filter(e -> e.distanceToSqr(p) < 8 * 8).count();
        if (whiskable != null) fits.add(Wild.WHISK);
        if (near >= 3 && now >= m.ringUntil) fits.add(Wild.RING);
        if (foes.size() >= 2 && m.glamourA == null) fits.add(Wild.GLAMOUR);
        if (m.swarmTarget == null) fits.add(Wild.SWARM);
        if (fits.isEmpty()) return;
        // the most fitting spell, unless it was the last one and something else also fits: it varies its moves
        Wild pick = fits.size() > 1 && fits.get(0) == m.lastWild && fits.get(0) != Wild.WHISK ? fits.get(1) : fits.get(0);
        castingWild = true;
        boolean ok;
        try { ok = FairySpells.attempt(p, f, FairyTree.Branch.COMBAT, Config.WILD_MAGIC_COST.get()); } finally { castingWild = false; }
        if (!ok) { m.nextWild = now + 100; return; }
        m.lastWild = pick;
        m.nextWild = now + FairySpells.cooldown(p, Config.WILD_MAGIC_COOLDOWN.get(), 5);
        switch (pick) {
            case WHISK -> whisk(p, f, whiskable);
            case RING -> {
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
            case SWARM -> {
                m.swarmTarget = target.getUUID();
                m.swarmHits = 4;
            }
        }
        p.displayClientMessage(Component.translatable("message.cubicdreams_fairy_companion.wild." + pick.name().toLowerCase(java.util.Locale.ROOT), f.getDisplayName()), true);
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
                ((ServerLevel) p.level()).sendParticles(ParticleTypes.PORTAL, mob.getX(), mob.getY() + 0.5, mob.getZ(), 30, 0.4, 0.6, 0.4, 0.3);
                return true;
            }
        }
        return false;
    }

    /** Spells that last a while: lure, fairy ring, glamour, swarm. */
    private static void tickOngoing(ServerPlayer p, FairyEntity f, Memory m, ServerLevel level, long now, FairyData data, int tier) {
        if (m.lured != null) {
            if (now < m.lureUntil && level.getEntity(m.lured) instanceof Mob mob && mob.isAlive()) {
                mob.setTarget(null);
                mob.getNavigation().moveTo(m.lureSpot.x, m.lureSpot.y, m.lureSpot.z, 1.1);
                level.sendParticles(new DustParticleOptions(rgb(f.getColor()), 1.0F), mob.getX(), mob.getY() + mob.getBbHeight() + 0.4, mob.getZ(), 3, 0.2, 0.2, 0.2, 0);
            } else m.lured = null;
        }
        if (now < m.ringUntil) {
            Vec3 c = m.ringCentre;
            double R = 4.0;
            Vector3f col = rgb(f.getColor());
            for (int i = 0; i < 24; i++) {
                double a = i * Math.PI * 2 / 24 + now * 0.05;
                level.sendParticles(new DustParticleOptions(col, 1.2F), c.x + Math.cos(a) * R, c.y + 0.2, c.z + Math.sin(a) * R, 1, 0, 0.05, 0, 0);
            }
            level.sendParticles(ParticleTypes.END_ROD, c.x, c.y + 0.3, c.z, 4, R * 0.6, 0.1, R * 0.6, 0.01);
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
                level.sendParticles(ParticleTypes.WITCH, a.getX(), a.getY() + a.getBbHeight() + 0.3, a.getZ(), 2, 0.2, 0.1, 0.2, 0);
            } else {
                if (level.getEntity(m.glamourA) instanceof Mob a && a.isAlive() && a.getTarget() instanceof Mob) a.setTarget(null);
                m.glamourA = m.glamourB = null;
            }
        }
        if (m.swarmTarget != null) {
            if (m.swarmHits > 0 && level.getEntity(m.swarmTarget) instanceof Mob mob && mob.isAlive()) {
                m.swarmHits--;
                f.castOn(mob, FairyEntity.Spell.ZAP);
                level.sendParticles(new DustParticleOptions(rgb(f.getColor()), 0.9F), mob.getX(), mob.getY() + mob.getBbHeight() * 0.6, mob.getZ(),
                        12, 0.6, 0.5, 0.6, 0);
                mob.hurt(level.damageSources().indirectMagic(f, p), Config.ZAP_DAMAGE.get().floatValue() * 0.75F);
            } else m.swarmTarget = null;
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
        m.swarmTarget = null;
    }

    public static void forget(ServerPlayer p) {
        for (UUID k : FairyManager.keys(p)) {
            Memory m = MEMORY.remove(k);
            if (m != null) clearLights(p.server, m);
        }
    }

    public static void forgetAll(MinecraftServer server) {
        for (Iterator<Memory> it = MEMORY.values().iterator(); it.hasNext(); ) { clearLights(server, it.next()); it.remove(); }
    }
}
