package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.Config;
import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.FairyProfile;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Swarm, the Combat ultimate: 12 wild fairies (combat.swarmSpirits, up to 16) burst in for a few seconds, each
 * doing a random fairy action (zap, lift and drop, heal you, charm). One Swarm per player at a time. No sparkle; a cooldown
 * per fairy.
 * <p>
 * 0.33.0: they are real wild fairies. The server still moves them (each follows her spirit point), and while they
 * swarm they can't be hurt, caught or befriended and are never saved, so a server that stops mid-swarm leaves nothing
 * behind. When it ends, 1 or 2 stay as ordinary wild fairies you can befriend (if wild fairies are on) and the rest
 * flutter off and vanish.
 */
public final class FairySwarm {
    public enum Act { ZAP, LIFT, HEAL, CHARM }

    private static final class Spirit {
        Vec3 pos;
        @Nullable UUID target;
        final Act act;
        int wait;
        final double phase;
        /** 0.31.0 (T2): her place in the ring above you before they dive. */
        double ring;
        @Nullable WildFairyEntity body; // 0.33.0: the real wild fairy flying this spirit
        Spirit(Vec3 pos, Act act, double phase, int wait) { this.pos = pos; this.act = act; this.phase = phase; this.wait = wait; }
    }

    private static final class Swarm {
        final List<Spirit> spirits = new ArrayList<>();
        final UUID fairy;
        final int color;
        long until, gatherUntil;
        boolean healed;
        Swarm(UUID fairy, int color) { this.fairy = fairy; this.color = color; }
    }

    private static final Map<UUID, Swarm> SWARMS = new HashMap<>();

    private FairySwarm() {}

    public static boolean active(ServerPlayer p) { return SWARMS.containsKey(p.getUUID()); }
    /** 0.31.0 (T2): ticks the spirits spend ringing above you before they dive in. */
    public static final int GATHER_TICKS = 30;
    public static boolean gathering(ServerPlayer p) { Swarm s = SWARMS.get(p.getUUID()); return s != null && p.level().getGameTime() < s.gatherUntil; }
    /** Where the spirits are (tests). */
    public static List<Vec3> spiritPositions(ServerPlayer p) { Swarm s = SWARMS.get(p.getUUID()); return s == null ? List.of() : s.spirits.stream().map(x -> x.pos).toList(); }

    public static int spirits(ServerPlayer p) { Swarm s = SWARMS.get(p.getUUID()); return s == null ? 0 : s.spirits.size(); }

    /** A deliberate battle call uses the same party timer, daze and damage rules as an emergency. */
    public static boolean request(ServerPlayer p) {
        if (!p.isAlive() || p.isSpectator() || !Config.COMBAT.get() || !Config.MANUAL_SWARM.get())
            return explain(p,"off");
        if (active(p)) return explain(p,"active");
        var data=p.getData(FairyCompanion.FAIRY_DATA);
        for (var f:FairyManager.all(p)) {
            var q=data.profile(f.getProfileId());
            if (q==null || f.isStopped() || !f.isAlive() || f.level()!=p.level() || q.isAway() || FairyFocus.hiding(q)
                    || !q.has(cubicdreams.fairycompanion.data.FairyTree.Ability.SWARM)) continue;
            long now=p.server.overworld().getGameTime();
            long remaining=data.roster().stream().mapToLong(x->x.timer("swarm")).max().orElse(0)-now;
            if (remaining>0) return explain(p,"wait",(remaining+19)/20);
            if (FairyCombat.foes(p,24).isEmpty()) return explain(p,"peace");
            return call(p,f,q);
        }
        return explain(p,"learn");
    }

    private static boolean explain(ServerPlayer p,String reason,Object... args) {
        p.displayClientMessage(Component.translatable("skills.cubicdreams_fairy_companion.swarm."+reason,args),true);
        return false;
    }

    /** Calls a swarm for the acting fairy. False if one is already out for this player or she's on cooldown. */
    public static boolean call(ServerPlayer p, FairyEntity f, FairyProfile prof) {
        long now = p.server.overworld().getGameTime();
        if (active(p) || !prof.ready("swarm", now) || p.getData(FairyCompanion.FAIRY_DATA).roster()
                .stream().anyMatch(q -> !q.ready("swarm",now))) return false;
        // 0.38.0 (review topic 10): one Swarm per player per cooldown, so every fairy you have rests together
        for (FairyProfile q : p.getData(cubicdreams.fairycompanion.FairyCompanion.FAIRY_DATA).roster())
            FairyManager.updateFairy(p, q.id(), x -> x.withTimer("swarm", now + Config.SWARM_COOLDOWN.get() * 1200L));
        Swarm s = new Swarm(prof.id(), f.getColor());
        long gather = Config.SWARM_GATHER.get() ? GATHER_TICKS : 0; // 0.31.0 (T2): they gather in a ring above you first
        s.gatherUntil = p.level().getGameTime() + gather;
        s.until = s.gatherUntil + Config.SWARM_SECONDS.get() * 20L;
        var rnd = p.getRandom();
        int n = Config.SWARM_SPIRITS.get();
        Act[] acts = Act.values();
        for (int i = 0; i < n; i++) {
            double a = i * Math.PI * 2 / n;
            Vec3 at = f.position().add(Math.cos(a) * 1.5, 0.5 + rnd.nextDouble(), Math.sin(a) * 1.5);
            Spirit sp = new Spirit(at, acts[rnd.nextInt(acts.length)], rnd.nextDouble() * Math.PI * 2, 6 + rnd.nextInt(14));
            sp.ring = a;
            s.spirits.add(sp);
        }
        SWARMS.put(p.getUUID(), s);
        ServerLevel level = p.serverLevel();
        for (Spirit sp : s.spirits) {
            WildFairyEntity w = FairyCompanion.WILD_FAIRY.get().create(level);
            if (w == null) continue;
            w.moveTo(sp.pos.x, sp.pos.y, sp.pos.z, rnd.nextFloat() * 360F, 0);
            w.setColor(WildFairyEntity.PALETTE[rnd.nextInt(WildFairyEntity.PALETTE.length)]);
            w.getTrait();
            w.swarmAt(sp.pos);
            if (level.addFreshEntity(w)) sp.body = w;
        }
        cubicdreams.fairycompanion.entity.FairyFx.particles(level, ParticleTypes.END_ROD, f.getX(), f.getY() + 0.5, f.getZ(), 40, 0.8, 0.8, 0.8, 0.15);
        level.playSound(null, f.getX(), f.getY(), f.getZ(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.NEUTRAL, 1.0F, 1.6F);
        level.playSound(null, f.getX(), f.getY(), f.getZ(), SoundEvents.ALLAY_THROW, SoundSource.NEUTRAL, 1.0F, 1.2F);
        level.playSound(null, f.getX(), f.getY(), f.getZ(), FairyCompanion.SOUND_TUNE_SWARM.get(), SoundSource.NEUTRAL, 1.0F, 1.0F); // 0.39.0: the rush
        p.displayClientMessage(FairyVoice.msg("message.cubicdreams_fairy_companion.wild.swarm", f.getDisplayName()), true);
        daze(p, level);
        FairyMoments.swarm(p, f);
        return true;
    }

    /** Monsters dazed by a Swarm, until when (game time). While dazed they can't move or hurt anyone (0.28.0). */
    private static final Map<UUID, Long> DAZED = new HashMap<>();

    /** Dazes every monster within 24 blocks for swarmDazeSeconds: it stops, can't attack, and stars spin over its head. */
    private static void daze(ServerPlayer p, ServerLevel level) {
        int ticks = Config.SWARM_DAZE.get() * 20;
        if (ticks <= 0) return;
        long until = level.getGameTime() + ticks;
        for (Mob m : level.getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(24),
                e -> e.isAlive() && (e instanceof net.minecraft.world.entity.monster.Enemy || e.getTarget() == p) && e.distanceToSqr(p) <= 24 * 24)) {
            DAZED.put(m.getUUID(), until);
            m.getNavigation().stop();
            m.setDeltaMovement(0, Math.min(0, m.getDeltaMovement().y), 0);
            m.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, ticks, 9, false, false));
            if (m instanceof net.minecraft.world.entity.monster.Creeper c) c.setSwellDir(-1);
            cubicdreams.fairycompanion.entity.FairyFx.particles(level, ParticleTypes.CRIT, m.getX(), m.getY() + m.getBbHeight() + 0.3, m.getZ(), 8, 0.3, 0.1, 0.3, 0.05);
        }
    }

    /** Whether this entity (or the owner of this projectile) is dazed right now. */
    public static boolean dazed(@Nullable net.minecraft.world.entity.Entity e) {
        if (e == null || DAZED.isEmpty()) return false;
        Long until = DAZED.get(e.getUUID());
        if (until == null) return false;
        if (until > e.level().getGameTime()) return true;
        DAZED.remove(e.getUUID());
        return false;
    }

    /** Every 2 ticks: dazed monsters stay put and show stars; finished ones are forgotten. */
    public static void tickDazed(net.minecraft.server.MinecraftServer server) {
        if (DAZED.isEmpty()) return;
        DAZED.entrySet().removeIf(en -> {
            for (ServerLevel l : server.getAllLevels()) {
                if (!(l.getEntity(en.getKey()) instanceof Mob m)) continue;
                if (!m.isAlive() || en.getValue() <= l.getGameTime()) return true;
                m.getNavigation().stop();
                m.setDeltaMovement(0, Math.min(0, m.getDeltaMovement().y), 0);
                if (l.getGameTime() % 6 == 0) {
                    double a = l.getGameTime() * 0.5;
                    cubicdreams.fairycompanion.entity.FairyFx.particles(l, ParticleTypes.CRIT, m.getX() + Math.cos(a) * 0.4, m.getY() + m.getBbHeight() + 0.3, m.getZ() + Math.sin(a) * 0.4, 1, 0, 0, 0, 0);
                }
                return false;
            }
            return true;
        });
    }

    /** Every 2 ticks for every player: moves and draws the spirits, and lets each act when she reaches her monster. */
    public static void tick(ServerPlayer p) {
        Swarm s = SWARMS.get(p.getUUID());
        if (s == null) return;
        ServerLevel level = p.serverLevel();
        long now = level.getGameTime();
        if (now >= s.until || !p.isAlive() || s.spirits.isEmpty()) { end(p, s); return; }
        FairyProfile prof = p.getData(FairyCompanion.FAIRY_DATA).profile(s.fairy);
        Vector3f rgb = new Vector3f(((s.color >> 16) & 255) / 255F, ((s.color >> 8) & 255) / 255F, (s.color & 255) / 255F);
        if (now < s.gatherUntil) { // a spinning ring of spirits overhead, then they dive in together
            for (Spirit sp : s.spirits) {
                double a = sp.ring + now * 0.18;
                Vec3 goal = p.position().add(Math.cos(a) * 2.2, 3.2 + 0.15 * Math.sin(now * 0.3 + sp.ring * 3), Math.sin(a) * 2.2);
                Vec3 step = goal.subtract(sp.pos);
                double len = step.length();
                sp.pos = len > 1.2 ? sp.pos.add(step.scale(1.2 / len)) : goal;
                show(level, sp, rgb, now);
            }
            if (s.gatherUntil - now <= 2) level.playSound(null, p.getX(), p.getY() + 3, p.getZ(), SoundEvents.ALLAY_THROW, SoundSource.NEUTRAL, 1.0F, 1.6F);
            return;
        }
        List<Mob> foes = FairyCombat.foes(p, 24);
        boolean diving = now < s.gatherUntil + 16;
        for (Spirit sp : s.spirits) {
            Mob target = sp.target != null && level.getEntity(sp.target) instanceof Mob m && m.isAlive() && foes.contains(m) ? m : null;
            if (target == null && sp.act != Act.HEAL) {
                target = pickTarget(p, prof, foes, sp);
                sp.target = target == null ? null : target.getUUID();
            }
            // fly: towards the monster (or you, for a heal), circling it a little
            Vec3 goal = sp.act == Act.HEAL || target == null ? p.position().add(0, 1.2, 0) : target.position().add(0, target.getBbHeight() * 0.7, 0);
            double ang = now * 0.4 + sp.phase;
            goal = goal.add(Math.cos(ang) * 0.9, Math.sin(ang * 1.3) * 0.3, Math.sin(ang) * 0.9);
            Vec3 step = goal.subtract(sp.pos);
            double len = step.length();
            double fly = diving ? 2.2 : 1.4; // the dive is fast
            sp.pos = len > fly ? sp.pos.add(step.scale(fly / len)) : goal;
            show(level, sp, rgb, now);
            if (now % 4 == 0) cubicdreams.fairycompanion.entity.FairyFx.particles(level, ParticleTypes.END_ROD, sp.pos.x, sp.pos.y, sp.pos.z, 1, 0, 0, 0, 0);
            if (--sp.wait > 0 || len > 2.5) continue;
            sp.wait = 10 + p.getRandom().nextInt(10);
            act(p, s, sp, target, level);
        }
    }

    /** Moves her wild fairy to the spirit's point (or, if she has none, draws the point as before). */
    private static void show(ServerLevel level, Spirit sp, Vector3f rgb, long now) {
        if (sp.body != null && sp.body.isAlive()) { sp.body.swarmAt(sp.pos); return; }
        cubicdreams.fairycompanion.entity.FairyFx.particles(level, new DustParticleOptions(rgb, 0.9F), sp.pos.x, sp.pos.y, sp.pos.z, 2, 0.05, 0.05, 0.05, 0);
    }

    /** Dreads first, then her nemesis (Combat 5), then what's after you, spread out over the monsters. */
    @Nullable
    private static Mob pickTarget(ServerPlayer p, @Nullable FairyProfile prof, List<Mob> foes, Spirit sp) {
        if (foes.isEmpty()) return null;
        for (Mob m : foes) if (FairyArch.isDread(m)) return m; // 0.36.0: together they're fierce: dreads first
        if (prof != null) for (Mob m : foes) if (FairyArch.isEnemy(prof, m)) return m;
        List<Mob> after = foes.stream().filter(m -> m.getTarget() == p || m == p.getLastHurtByMob()).toList();
        List<Mob> pool = after.isEmpty() ? foes : after;
        return pool.get((int) (Math.abs(sp.phase * 1000) % pool.size()));
    }

    private static void act(ServerPlayer p, Swarm s, Spirit sp, @Nullable Mob target, ServerLevel level) {
        FairyEntity f = FairyManager.entityOf(p, s.fairy);
        net.minecraft.world.entity.Entity by = f != null ? f : p;
        switch (sp.act) {
            case HEAL -> {
                if (s.healed && p.getHealth() >= p.getMaxHealth()) return;
                p.heal(Math.max(1F, p.getMaxHealth() * 0.03F));
                s.healed = true;
                cubicdreams.fairycompanion.entity.FairyFx.particles(level, ParticleTypes.HEART, p.getX(), p.getY() + 1.8, p.getZ(), 1, 0.3, 0.1, 0.3, 0);
            }
            case ZAP -> {
                if (target == null) return;
                cubicdreams.fairycompanion.entity.FairyFx.particles(level, ParticleTypes.ELECTRIC_SPARK, target.getX(), target.getY() + target.getBbHeight() * 0.6, target.getZ(), 6, 0.2, 0.3, 0.2, 0.05);
                target.hurt(level.damageSources().indirectMagic(by, p), Config.ZAP_DAMAGE.get().floatValue() * 0.5F);
            }
            case LIFT -> {
                if (target == null || target.getType().is(net.neoforged.neoforge.common.Tags.EntityTypes.BOSSES) || target.hasEffect(MobEffects.LEVITATION)) return;
                target.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 20, 1), by);
                cubicdreams.fairycompanion.entity.FairyFx.particles(level, ParticleTypes.WHITE_ASH, target.getX(), target.getY() + 0.1, target.getZ(), 12, 0.4, 0.1, 0.4, 0.02);
            }
            case CHARM -> {
                if (target == null) return;
                if (target.getTarget() == p) target.setTarget(null);
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 1), by);
                cubicdreams.fairycompanion.entity.FairyFx.particles(level, ParticleTypes.WITCH, target.getX(), target.getY() + target.getBbHeight() + 0.2, target.getZ(), 6, 0.2, 0.2, 0.2, 0.02);
            }
        }
    }

    private static void end(ServerPlayer p, Swarm s) {
        SWARMS.remove(p.getUUID());
        ServerLevel level = p.serverLevel();
        // 1 or 2 stay as ordinary wild fairies (only where wild fairies are on); the rest flutter off
        int stay = Config.WILD_FAIRIES.get() ? 1 + p.getRandom().nextInt(2) : 0;
        for (Spirit sp : s.spirits) {
            cubicdreams.fairycompanion.entity.FairyFx.particles(level, ParticleTypes.END_ROD, sp.pos.x, sp.pos.y, sp.pos.z, 3, 0.1, 0.1, 0.1, 0.05);
            if (sp.body == null || !sp.body.isAlive()) continue;
            if (stay > 0 && level.noCollision(sp.body)) { stay--; sp.body.swarmStay(); }
            else sp.body.swarmScatter();
        }
    }

    /** The wild fairies of a Swarm in progress (tests). */
    public static List<WildFairyEntity> bodies(ServerPlayer p) {
        Swarm s = SWARMS.get(p.getUUID());
        return s == null ? List.of() : s.spirits.stream().map(x -> x.body).filter(b -> b != null && b.isAlive()).toList();
    }

    /** Ends a player's Swarm now (they left, or a test): every fairy of it leaves. */
    public static void forget(ServerPlayer p) {
        Swarm s = SWARMS.remove(p.getUUID());
        if (s != null) for (Spirit sp : s.spirits) if (sp.body != null && sp.body.isAlive()) sp.body.discard();
    }
    /** Ends it the regular way, as when its time is up (tests). */
    public static void finish(ServerPlayer p) { Swarm s = SWARMS.get(p.getUUID()); if (s != null) end(p, s); }
    public static void forgetAll() { SWARMS.clear(); DAZED.clear(); }
}
