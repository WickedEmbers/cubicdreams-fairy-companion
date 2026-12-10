package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.Config;
import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.Acting;
import cubicdreams.fairycompanion.data.FairyData;
import cubicdreams.fairycompanion.data.FairyProfile;
import cubicdreams.fairycompanion.data.FairyTree;
import cubicdreams.fairycompanion.mixin.FishingHookAccessor;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Small helpers and the fairy hop. Always on (each has a switch under Toggles, "Always"), except
 * arrow swatting, which belongs to the Guard fighting style from Combat 3.
 * <ul>
 *   <li>Fish-bite signal: a chirp and sparkles over your bobber the moment a fish bites.</li>
 *   <li>Shooing phantoms: phantoms near you glow; each fairy pushes one away every 5 s (never hurt).</li>
 *   <li>Swatting arrows: a Guard fairy now and then knocks a monster's arrow aside before it hits you.</li>
 *   <li>Fairy hop: jump again in mid-air for a small boost; one hop per fairy out, a little sparkle each. It doesn't cancel the fall
 *       (0.39.0); a fairy with Hazards 2 halves the fall so far.</li>
 * </ul>
 */
public final class FairyHelpers {
    private FairyHelpers() {}

    /** Players whose bobber has a fish on right now (so the signal plays once per bite). */
    private static final Set<UUID> BITING = new HashSet<>();
    /** Hops used since the player last stood on the ground. */
    private static final Map<UUID, Integer> HOPS = new HashMap<>();
    /** Per player: game time before which no fairy swats again (so a volley isn't all swatted). */
    private static final Map<UUID, Long> SWAT_GAP = new HashMap<>();

    public static void registerEvents(IEventBus bus) {
        bus.addListener((ProjectileImpactEvent e) -> {
            if (e.getRayTraceResult() instanceof EntityHitResult hit && hit.getEntity() instanceof ServerPlayer p
                    && e.getProjectile() instanceof AbstractArrow a && a.getOwner() instanceof Enemy && swat(p, a)) e.setCanceled(true);
        });
    }

    /** Every player tick. */
    static void tick(ServerPlayer p) {
        if (p.onGround() || p.isInWater() || p.isPassenger() || p.onClimbable()) HOPS.remove(p.getUUID());
        if (p.tickCount % 2 == 0) fishBite(p);
        if (p.tickCount % 20 == 15) shooPhantoms(p);
    }

    // ------------------------------------------------------------------ fish bite

    public static void fishBite(ServerPlayer p) {
        FishingHook hook = p.fishing;
        boolean biting = hook != null && hook.isAlive() && ((FishingHookAccessor) hook).cubicdreams_fairy_companion$nibble() > 0;
        if (!biting) { BITING.remove(p.getUUID()); return; }
        if (!BITING.add(p.getUUID())) return; // already signalled this bite
        FairyEntity f = FairyManager.best(p, null, FairyTree.Ability.FISH_BITE);
        if (f == null) return;
        ServerLevel level = p.serverLevel();
        cubicdreams.fairycompanion.entity.FairyFx.particles(level, ParticleTypes.END_ROD, hook.getX(), hook.getY() + 0.4, hook.getZ(), 10, 0.15, 0.25, 0.15, 0.03);
        cubicdreams.fairycompanion.entity.FairyFx.particles(level, ParticleTypes.HAPPY_VILLAGER, hook.getX(), hook.getY() + 0.3, hook.getZ(), 4, 0.2, 0.1, 0.2, 0);
        f.playSound(FairyCompanion.SOUND_DISCOVER.get(), 0.9F, 1.8F);
        f.flashColor(FairyEntity.ALERT_FIND);
    }

    public static boolean signalled(ServerPlayer p) { return BITING.contains(p.getUUID()); }

    // ------------------------------------------------------------------ phantoms

    /** 0.38.0 review (topic 14): each fairy shoos one phantom, then waits this long (ticks). */
    public static final int SHOO_TICKS = 100;
    private static final Map<UUID, Long> NEXT_SHOO = new HashMap<>();

    /**
     * Phantoms within 24 blocks glow; one within 12 is pushed away by each fairy who is ready. 0.39.0 (review topic 14):
     * each fairy shoos one phantom every 5 s (was up to two a second for the whole group), so staying up at night isn't free.
 */
    public static int shooPhantoms(ServerPlayer p) {
        FairyEntity best = FairyManager.best(p, null, FairyTree.Ability.SHOO_PHANTOMS);
        if (best == null || best.isStopped()) return 0;
        ServerLevel level = p.serverLevel();
        List<Phantom> near = level.getEntitiesOfClass(Phantom.class, p.getBoundingBox().inflate(24, 20, 24), Phantom::isAlive);
        if (near.isEmpty()) return 0;
        long now = level.getGameTime();
        FairyData d = p.getData(FairyCompanion.FAIRY_DATA);
        List<FairyEntity> ready = new java.util.ArrayList<>();
        for (FairyEntity f : FairyManager.all(p)) {
            FairyProfile q = d.profile(f.getProfileId());
            if (q != null && q.has(FairyTree.Ability.SHOO_PHANTOMS) && !f.isStopped() && now >= NEXT_SHOO.getOrDefault(q.id(), 0L)) ready.add(f);
        }
        int pushed = 0;
        for (Phantom ph : near) {
            ph.addEffect(new MobEffectInstance(MobEffects.GLOWING, 60, 0, false, false));
            if (pushed >= ready.size() || ph.distanceToSqr(p) > 12 * 12) continue;
            FairyEntity f = ready.get(pushed);
            NEXT_SHOO.put(f.getProfileId(), now + SHOO_TICKS);
            Vec3 away = ph.position().subtract(p.position()).multiply(1, 0, 1);
            away = away.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : away.normalize();
            ph.setDeltaMovement(away.scale(1.4).add(0, 0.7, 0));
            ph.hasImpulse = true;
            ph.hurtMarked = true;
            trail(level, f.position(), ph.position());
            f.playSound(FairyCompanion.SOUND_BOOP.get(), 0.8F, 1.5F + f.getRandom().nextFloat() * 0.3F);
            pushed++;
        }
        return pushed;
    }

    private static void trail(ServerLevel level, Vec3 from, Vec3 to) {
        Vec3 d = to.subtract(from);
        for (int i = 1; i <= 6; i++) {
            Vec3 q = from.add(d.scale(i / 6.0));
            cubicdreams.fairycompanion.entity.FairyFx.particles(level, ParticleTypes.END_ROD, q.x, q.y + 0.3, q.z, 1, 0.05, 0.05, 0.05, 0);
        }
    }

    // ------------------------------------------------------------------ arrows (Guard style, Combat 3)

    /** A Guard fairy from Combat 3 knocks the arrow aside: 25% (35% from tier 4), then she waits 4 s (3 s). */
    public static boolean swat(ServerPlayer p, AbstractArrow a) {
        long now = p.server.overworld().getGameTime();
        if (now < SWAT_GAP.getOrDefault(p.getUUID(), 0L)) return false;
        FairyData d = p.getData(FairyCompanion.FAIRY_DATA);
        for (FairyEntity f : FairyManager.all(p)) {
            FairyProfile q = d.profile(f.getProfileId());
            if (q == null || f.isStopped() || q.style() != FairyProfile.Style.GUARD || !Config.COMBAT.get()) continue;
            int tier = q.tier(FairyTree.Branch.COMBAT);
            if (tier < 3 || !q.has(FairyTree.Ability.STING) || q.happiness() <= 0 || !q.ready("swat", now)) continue;
            if (p.getRandom().nextDouble() >= (tier >= 4 ? 0.35 : 0.25)) continue;
            FairyManager.updateFairy(p, q.id(), x -> x.withTimer("swat", now + (tier >= 4 ? 60 : 80)));
            SWAT_GAP.put(p.getUUID(), now + 10);
            Vec3 v = a.getDeltaMovement();
            Vec3 side = new Vec3(-v.z, 0, v.x);
            side = side.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : side.normalize();
            a.setDeltaMovement(side.scale(p.getRandom().nextBoolean() ? 0.3 : -0.3).add(0, 0.2, 0));
            a.hasImpulse = true;
            ServerLevel level = p.serverLevel();
            cubicdreams.fairycompanion.entity.FairyFx.particles(level, ParticleTypes.CRIT, a.getX(), a.getY(), a.getZ(), 8, 0.1, 0.1, 0.1, 0.2);
            trail(level, f.position(), a.position());
            f.playSound(FairyCompanion.SOUND_BOOP.get(), 0.9F, 1.9F);
            return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ fairy hop

    /** The jump key pressed in mid-air. One hop per fairy out (in order), each paid by that fairy's sparkle. */
    public static boolean hop(ServerPlayer p) {
        if (p.onGround() || p.isInWater() || p.isInLava() || p.isFallFlying() || p.getAbilities().flying || p.isPassenger()
                || p.onClimbable() || p.isSpectator()) return false;
        FairyData d = p.getData(FairyCompanion.FAIRY_DATA);
        List<FairyEntity> out = FairyManager.all(p).stream().filter(f -> {
            FairyProfile q = d.profile(f.getProfileId());
            return q != null && q.has(FairyTree.Ability.FAIRY_HOP) && q.happiness() > 0;
        }).toList();
        int used = HOPS.getOrDefault(p.getUUID(), 0);
        if (used >= out.size()) return false;
        FairyEntity f = out.get(used);
        float cost = Config.HOP_SPARKLE.get().floatValue();
        if (!Acting.as(f.getProfileId(), () -> FairyManager.spend(p, cost))) { f.fizzle(); return false; }
        HOPS.put(p.getUUID(), used + 1);
        Vec3 v = p.getDeltaMovement();
        p.setDeltaMovement(v.x, 0.42 + (p.hasEffect(MobEffects.JUMP) ? 0.1 * (p.getEffect(MobEffects.JUMP).getAmplifier() + 1) : 0), v.z);
        // 0.39.0 (review topic 14): a hop no longer cancels the fall (it was a free, never-failing fall save);
        // a fairy with Hazards 2 softens it: half the fall so far is forgiven
        FairyProfile hopper = d.profile(f.getProfileId());
        if (hopper != null && hopper.tier(FairyTree.Branch.HAZARDS) >= 2) p.fallDistance *= 0.5F;
        p.hurtMarked = true;
        ServerLevel level = p.serverLevel();
        cubicdreams.fairycompanion.entity.FairyFx.particles(level, ParticleTypes.END_ROD, p.getX(), p.getY() - 0.1, p.getZ(), 10, 0.25, 0.05, 0.25, 0.02);
        cubicdreams.fairycompanion.entity.FairyFx.particles(level, ParticleTypes.CLOUD, p.getX(), p.getY() - 0.1, p.getZ(), 3, 0.2, 0.02, 0.2, 0.01);
        f.playSound(FairyCompanion.SOUND_HAPPY.get(), 0.6F, 1.6F + used * 0.08F);
        return true;
    }

    public static int hopsUsed(ServerPlayer p) { return HOPS.getOrDefault(p.getUUID(), 0); }

    public static void forget(ServerPlayer p) { BITING.remove(p.getUUID()); HOPS.remove(p.getUUID()); SWAT_GAP.remove(p.getUUID()); }

    public static void forgetAll() { BITING.clear(); HOPS.clear(); SWAT_GAP.clear(); NEXT_SHOO.clear(); }
}
