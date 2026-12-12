package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.Config;
import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.FairyData;
import cubicdreams.fairycompanion.data.FairyProfile;
import cubicdreams.fairycompanion.data.FairyTree;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.Bee;
import net.minecraft.world.entity.animal.Cat;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.Ocelot;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The personality engine: every second, a fairy with nothing to do may pick a small behaviour that fits
 * what's around. Warnings, fights, jobs and pranks always come first, and the stop key ends any of these at once.
 * <ul>
 *   <li>Idle: sniffs a flower (and sneezes at the pollen), chases a bee, rides a sheep, cow, pig or horse, splashes in water
 *       and shakes dry, catches snowflakes, naps on your head while you stand still, teases a cat and gets chased off, hums
 *       with another of your fairies.</li>
 *   <li>Playdates: fairies near each other (yours, other players', wild ones) now and then meet for a short dance.</li>
 *   <li>House visits: near your fairy house, a fairy sometimes pops inside for a little rest and comes out sparkling.</li>
 *   <li>Bedtime: when you sleep, your fairies sleep too, at the house if it's near, otherwise curled up by your bed.</li>
 * </ul>
 */
public final class FairyPersonality {
    private FairyPersonality() {}

    /** Per fairy (profile id): game time of her next idle behaviour, playdate and house visit. */
    private static final Map<UUID, Long> NEXT_IDLE = new HashMap<>(), NEXT_PLAYDATE = new HashMap<>(), NEXT_VISIT = new HashMap<>();
    /** Wild fairies: game time of their next playdate. */
    private static final Map<UUID, Long> WILD_PLAYDATE = new HashMap<>();

    public static void tickSecond(ServerPlayer p) {
        if (!Config.MOODS.get()) return;
        ServerLevel level = p.serverLevel();
        long now = level.getGameTime();
        if (p.isSleeping()) { bedtime(p); return; }
        if (FairyChatter.busy(p)) return;
        FairyData d = p.getData(FairyCompanion.FAIRY_DATA);
        for (FairyEntity f : FairyManager.all(p)) {
            FairyProfile q = d.profile(f.getProfileId());
            if (q == null || !f.canWork() || f.isSulking() || FairyFocus.on(q) || FairyFocus.hiding(q) || q.happiness() < 25) continue;
            UUID id = f.getProfileId();
            if (now >= NEXT_PLAYDATE.getOrDefault(id, now + 2400) && p.getRandom().nextInt(60) == 0
                    && playdateFree(p, f, now) && playdate(level, f, now)) { noteRecent(DATES, p, f, now); return; }
            NEXT_PLAYDATE.putIfAbsent(id, now + 2400);
            if (now >= NEXT_VISIT.getOrDefault(id, 0L) && p.getRandom().nextInt(90) == 0 && visitHouse(p, f, q)) { NEXT_VISIT.put(id, now + 12000); return; }
            long due = NEXT_IDLE.computeIfAbsent(id, k -> now + 400 + p.getRandom().nextInt(800));
            if (now < due) continue;
            NEXT_IDLE.put(id, now + (long) ((400 + p.getRandom().nextInt(800)) / Math.max(0.25, Config.curiosity())));
            if (idle(p, f, q)) return; // one new behaviour a second is plenty
        }
    }

    // ------------------------------------------------------------------ idle behaviours

    public enum Idle { SNIFF, BEE, RIDE, SPLASH, SNOWFLAKES, NAP, CAT, HUM }

    /** Picks one idle behaviour that fits here; false if none does. */
    public static boolean idle(ServerPlayer p, FairyEntity f, FairyProfile q) {
        List<Idle> fits = new ArrayList<>(List.of(Idle.values()));
        java.util.Collections.shuffle(fits, new java.util.Random(p.getRandom().nextLong()));
        if (q.traitEnum() == FairyProfile.Trait.SHY) fits.remove(Idle.CAT); // shy ones leave cats alone
        for (Idle i : fits) if (idle(p, f, i)) return true;
        return false;
    }

    public static boolean idle(ServerPlayer p, FairyEntity f, Idle which) {
        ServerLevel level = p.serverLevel();
        var rnd = f.getRandom();
        return switch (which) {
            case SNIFF -> {
                BlockPos fl = nearest(level, p.blockPosition(), 6, q -> level.getBlockState(q).is(BlockTags.FLOWERS) && level.getBlockState(q.above()).isAir());
                if (fl == null) yield false;
                Vec3 at = Vec3.atBottomCenterOf(fl).add(0, 0.7, 0);
                boolean sneeze = rnd.nextInt(3) == 0 && profileHas(p, f, FairyTree.Ability.SNEEZES);
                yield f.play(routine(t -> at.add(0.25 * Math.sin(t * 0.03), 0.08 * Math.sin(t * 0.3), 0.25 * Math.cos(t * 0.03)), t -> {
                    if (t % 80 == 40) f.playSound(FairyCompanion.SOUND_BOOP.get(), 0.3F, 1.8F);
                    if (t % 80 == 70) f.playSound(rnd.nextBoolean() ? FairyCompanion.SOUND_GIGGLE.get() : FairyCompanion.SOUND_HAPPY.get(), 0.3F, 1.5F + rnd.nextFloat() * 0.3F);
                    if (t == 110 && sneeze) {
                        cubicdreams.fairycompanion.entity.FairyFx.particles(level, ParticleTypes.SNEEZE, f.getX(), f.getY() + 0.15, f.getZ(), 4, 0.05, 0.05, 0.05, 0.02);
                        f.playSound(SoundEvents.PANDA_SNEEZE, 0.4F, 2.0F);
                    }
                }, 1.0), span(rnd));
            }
            case BEE -> {
                List<Bee> bees = level.getEntitiesOfClass(Bee.class, p.getBoundingBox().inflate(10), Entity::isAlive);
                if (bees.isEmpty()) yield false;
                Bee b = bees.get(rnd.nextInt(bees.size()));
                yield f.play(routine(t -> b.isAlive() ? b.position().add(Math.cos(t * 0.2) * 0.6, 0.4, Math.sin(t * 0.2) * 0.6) : null,
                        t -> { if (t % 40 == 0) f.playSound(FairyCompanion.SOUND_GIGGLE.get(), 0.3F, 1.6F); }, 1.6), span(rnd));
            }
            case RIDE -> {
                List<net.minecraft.world.entity.animal.Animal> mounts = level.getEntitiesOfClass(net.minecraft.world.entity.animal.Animal.class,
                        p.getBoundingBox().inflate(8), a -> a.isAlive() && !a.isVehicle() && (a instanceof Sheep || a instanceof Cow || a instanceof Pig || a instanceof AbstractHorse));
                if (mounts.isEmpty()) yield false;
                var m = mounts.get(rnd.nextInt(mounts.size()));
                yield f.play(routine(t -> m.isAlive() ? m.position().add(0, m.getBbHeight() + 0.15, 0) : null, t -> {
                    if (t % 120 == 30) f.playSound(FairyCompanion.SOUND_WEE.get(), 0.35F, 1.5F);
                }, 1.8), span(rnd));
            }
            case SPLASH -> {
                BlockPos w = nearest(level, p.blockPosition(), 6, q -> level.getFluidState(q).is(FluidTags.WATER) && level.getFluidState(q).isSource() && level.getBlockState(q.above()).isAir());
                if (w == null) yield false;
                Vec3 at = Vec3.atBottomCenterOf(w).add(0, 0.95, 0);
                // splash, shake dry, and again: rounds of 80 ticks, 8 to 28 s
                yield f.play(routine(t -> t % 80 < 50 ? at.add(0, -0.25 * Math.abs(Math.sin(t * 0.25)), 0) : at.add(0, 0.6, 0), t -> {
                    int u = t % 80;
                    if (u < 50 && u % 12 == 6) { cubicdreams.fairycompanion.entity.FairyFx.particles(level, ParticleTypes.SPLASH, at.x, at.y - 0.2, at.z, 8, 0.2, 0.05, 0.2, 0.1); f.playSound(SoundEvents.GENERIC_SPLASH, 0.15F, 1.9F); }
                    if (u == 65) { cubicdreams.fairycompanion.entity.FairyFx.particles(level, ParticleTypes.FALLING_WATER, f.getX(), f.getY() + 0.2, f.getZ(), 10, 0.25, 0.1, 0.25, 0); f.playSound(FairyCompanion.SOUND_GIGGLE.get(), 0.35F, 1.7F); }
                }, 1.0), rounds(rnd, 80));
            }
            case SNOWFLAKES -> {
                BlockPos at = p.blockPosition();
                if (!level.isRaining() || !level.canSeeSky(at.above()) || !level.getBiome(at).value().coldEnoughToSnow(at)) yield false;
                Vec3 c = p.getEyePosition();
                yield f.play(routine(t -> c.add(Math.sin(t * 0.15) * 1.5, 0.5 + 0.6 * Math.sin(t * 0.4), Math.cos(t * 0.11) * 1.5), t -> {
                    if (t % 15 == 0) { cubicdreams.fairycompanion.entity.FairyFx.particles(level, ParticleTypes.SNOWFLAKE, f.getX(), f.getY() + 0.3, f.getZ(), 3, 0.1, 0.1, 0.1, 0); f.playSound(FairyCompanion.SOUND_BOOP.get(), 0.25F, 2.0F); }
                }, 1.3), span(rnd));
            }
            case NAP -> {
                if (f.ownerStillTicks() < 200 || !(f.getMood() == FairyEntity.Mood.SLEEPY || rnd.nextInt(3) == 0)) yield false;
                yield f.play(routine(t -> p.isAlive() && f.ownerStillTicks() > 0 ? p.getEyePosition().add(0, 0.5, 0) : null, t -> {
                    if (t % 40 == 20) cubicdreams.fairycompanion.entity.FairyFx.particles(level, ParticleTypes.END_ROD, f.getX(), f.getY() + 0.3, f.getZ(), 1, 0.05, 0.05, 0.05, 0.005);
                }, 1.0), 600);
            }
            case CAT -> {
                List<net.minecraft.world.entity.animal.Animal> cats = level.getEntitiesOfClass(net.minecraft.world.entity.animal.Animal.class,
                        p.getBoundingBox().inflate(10), a -> a.isAlive() && (a instanceof Cat || a instanceof Ocelot));
                if (cats.isEmpty()) yield false;
                var cat = cats.get(rnd.nextInt(cats.size()));
                // tease, get hissed at, dart back to you, giggle, and try again: rounds of 100 ticks, 10 to 30 s
                yield f.play(routine(t -> !cat.isAlive() ? null : t % 100 < 50 ? cat.getEyePosition().add(0, 0.4 + 0.1 * Math.sin(t * 0.5), 0) : p.getEyePosition().add(0, 0.6, 0), t -> {
                    int u = t % 100;
                    if (u == 50) { cat.playSound(SoundEvents.CAT_HISS, 0.6F, 1.0F); cat.getLookControl().setLookAt(f); f.playSound(FairyCompanion.SOUND_STARTLE.get(), 0.5F, 1.6F); }
                    if (u == 75) f.playSound(FairyCompanion.SOUND_GIGGLE.get(), 0.35F, 1.5F);
                }, 1.4), rounds(rnd, 100));
            }
            case HUM -> {
                long now = level.getGameTime();
                if (!humFree(p, f, now)) yield false; // 0.41.0 (play test 2): far rarer
                FairyEntity other = null;
                for (FairyEntity e : FairyManager.all(p)) if (e != f && e.canWork()) { other = e; break; }
                if (other == null) yield false;
                FairyEntity o = other;
                Vec3 c = p.getEyePosition().add(0, 0.6, 0);
                int hum = span(rnd);
                // 0.39.0 (the S4 pick): she hums melody A on the flute and the other fairy hums it a third higher, every 4 seconds
                boolean started = f.play(routine(t -> c.add(Math.cos(t * 0.1) * 0.7, 0.1 * Math.sin(t * 0.3), Math.sin(t * 0.1) * 0.7), t -> {
                    if (t % HUM_EVERY == 0) {
                        f.playSound(FairyCompanion.SOUND_HUM.get(), 1.0F, 1.0F);
                        if (o.isAlive()) o.playSound(FairyCompanion.SOUND_HUM_HARMONY.get(), 1.0F, 1.0F);
                    }
                }, 1.0), hum);
                if (started) noteRecent(HUMS, p, f, now);
                if (started) o.play(routine(t -> c.add(Math.cos(t * 0.1 + Math.PI) * 0.7, 0.1 * Math.sin(t * 0.3 + 1), Math.sin(t * 0.1 + Math.PI) * 0.7), t -> {}, 1.0), hum);
                yield started;
            }
        };
    }

    private static boolean profileHas(ServerPlayer p, FairyEntity f, FairyTree.Ability a) {
        FairyProfile q = p.getData(FairyCompanion.FAIRY_DATA).profile(f.getProfileId());
        return q != null && q.has(a);
    }

    /** 0.39.0: the hummed melody lasts 3.4 s. 0.41.0 (play test 2): it starts again every 8 s (was 4). */
    public static final int HUM_EVERY = 160;

    /**
     * 0.41.0 (play test 2): with 3 to 5 fairies the hum duet played every few seconds. Hum duets and playdates now each
     * keep a clock shared by all of a player's fairies ({@link Config#HUM_MINUTES}, {@link Config#PLAYDATE_MINUTES}), and
     * none starts while one started within 16 blocks that recently, so two players' fairies together don't double it.
 */
    record Recent(net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dim, Vec3 at, long time, UUID player) {}
    private static final List<Recent> HUMS = new ArrayList<>(), DATES = new ArrayList<>();

    static boolean clockFree(List<Recent> list, ServerPlayer p, Vec3 at, long now, int minutes) {
        if (minutes <= 0) return true;
        long span = minutes * 1200L;
        list.removeIf(r -> now - r.time() >= span || now < r.time());
        for (Recent r : list)
            if (r.player().equals(p.getUUID()) || r.dim() == p.level().dimension() && r.at().distanceToSqr(at) <= 16 * 16) return false;
        return true;
    }

    static void noteRecent(List<Recent> list, ServerPlayer p, FairyEntity f, long now) {
        list.add(new Recent(p.level().dimension(), f.position(), now, p.getUUID()));
    }

    /** Whether a hum duet may start for this player's fairy (at {@code at}) now. Public for the tests. */
    public static boolean humFree(ServerPlayer p, Vec3 at, long now) { return clockFree(HUMS, p, at, now, Config.HUM_MINUTES.get()); }
    static boolean humFree(ServerPlayer p, FairyEntity f, long now) { return humFree(p, f.position(), now); }

    /** Whether a playdate may start for this player's fairy (at {@code at}) now. Public for the tests. */
    public static boolean playdateFree(ServerPlayer p, Vec3 at, long now) { return clockFree(DATES, p, at, now, Config.PLAYDATE_MINUTES.get()); }
    static boolean playdateFree(ServerPlayer p, FairyEntity f, long now) { return playdateFree(p, f.position(), now); }

    /** Test hooks: record a hum or a playdate as if tickSecond had started it. */
    public static void noteHum(ServerPlayer p, FairyEntity f, long now) { noteRecent(HUMS, p, f, now); }
    public static void notePlaydate(ServerPlayer p, FairyEntity f, long now) { noteRecent(DATES, p, f, now); }

    /** Test hook: forgets every recent hum and playdate. */
    public static void forgetClocks() { HUMS.clear(); DATES.clear(); }

    /** How long one idle activity lasts: 6 to 30 seconds . */
    static int span(net.minecraft.util.RandomSource rnd) { return 120 + rnd.nextInt(481); }

    /** A span rounded to whole rounds of a repeating routine, at least two rounds. */
    static int rounds(net.minecraft.util.RandomSource rnd, int round) { return Math.max(2, span(rnd) / round) * round; }

    static FairyEntity.Routine routine(java.util.function.IntFunction<Vec3> at, java.util.function.IntConsumer tick, double speed) {
        return new FairyEntity.Routine() {
            @Override public Vec3 at(int t) { return at.apply(t); }
            @Override public void tick(int t) { tick.accept(t); }
            @Override public double speed() { return speed; }
        };
    }

    @Nullable
    private static BlockPos nearest(ServerLevel level, BlockPos c, int r, java.util.function.Predicate<BlockPos> ok) {
        BlockPos best = null;
        double bestD = Double.MAX_VALUE;
        for (BlockPos q : BlockPos.betweenClosed(c.offset(-r, -2, -r), c.offset(r, 2, r))) {
            double d = q.distSqr(c);
            if (d < bestD && ok.test(q)) { best = q.immutable(); bestD = d; }
        }
        return best;
    }

    // ------------------------------------------------------------------ playdates

    /**
     * She looks for other fairies within 16 blocks (yours, other players' with their owner close, wild ones). If there's at
     * least one, up to six of them meet: a little ring dance with bumps, giggles and hearts for 10 to 20 seconds. Then each
     * waits 4 to 6 minutes. A wild fairy may follow her for a minute afterwards.
 */
    public static boolean playdate(ServerLevel level, FairyEntity f, long now) { return playdate(level, f, now, e -> true); }

    /** As above; {@code mayJoin} limits which tamed fairies are asked (tests keep other tests' fairies out). */
    public static boolean playdate(ServerLevel level, FairyEntity f, long now, java.util.function.Predicate<FairyEntity> mayJoin) {
        List<FairyEntity> tame = level.getEntitiesOfClass(FairyEntity.class, f.getBoundingBox().inflate(16),
                e -> e != f && e.isAlive() && mayJoin.test(e) && e.canWork() && !e.isSulking() && now >= NEXT_PLAYDATE.getOrDefault(e.getProfileId(), 0L));
        List<WildFairyEntity> wild = level.getEntitiesOfClass(WildFairyEntity.class, f.getBoundingBox().inflate(16),
                w -> w.isAlive() && w.getRole() == WildFairyEntity.Role.WILD && w.getFriend() == null // 0.27.0: not one you're taming
                        && !w.isLeaving() && !w.isPlaying() && now >= WILD_PLAYDATE.getOrDefault(w.getUUID(), 0L));
        if (tame.isEmpty() && wild.isEmpty()) return false;
        List<Entity> all = new ArrayList<>();
        all.add(f);
        for (FairyEntity e : tame) if (all.size() < 6) all.add(e);
        for (WildFairyEntity w : wild) if (all.size() < 6) all.add(w);
        Vec3 c = Vec3.ZERO;
        for (Entity e : all) c = c.add(e.position());
        Vec3 centre = c.scale(1.0 / all.size()).add(0, 0.3, 0);
        int ticks = 200 + f.getRandom().nextInt(200);
        for (int i = 0; i < all.size(); i++) {
            double phase = Math.PI * 2 * i / all.size();
            Entity e = all.get(i);
            long wait = now + ticks + 4800 + f.getRandom().nextInt(2400);
            if (e instanceof FairyEntity fe) {
                FairyEntity.Routine r = routine(t -> dance(centre, phase, t), t -> {
                    if (t % 50 == 25 && fe.level() instanceof ServerLevel sl) { cubicdreams.fairycompanion.entity.FairyFx.particles(sl, ParticleTypes.HEART, fe.getX(), fe.getY() + 0.3, fe.getZ(), 1, 0.1, 0.1, 0.1, 0); fe.playSound(FairyCompanion.SOUND_GIGGLE.get(), 0.35F, 1.4F + fe.getRandom().nextFloat() * 0.4F); }
                }, 1.6);
                if (fe.play(r, ticks)) NEXT_PLAYDATE.put(fe.getProfileId(), wait);
            } else if (e instanceof WildFairyEntity w) {
                w.playdate(centre, phase, ticks, f.getRandom().nextBoolean() ? f : null);
                WILD_PLAYDATE.put(w.getUUID(), wait);
            }
        }
        return true;
    }

    /** Where a dancer is on tick t: circling the middle, every few seconds all bump together and bounce out again. */
    public static Vec3 dance(Vec3 centre, double phase, int t) {
        double bump = (t % 60) < 8 ? 0.25 : 1.3;
        double a = phase + t * 0.12;
        return centre.add(Math.cos(a) * bump, 0.25 * Math.sin(t * 0.2 + phase), Math.sin(a) * bump);
    }

    // ------------------------------------------------------------------ house visits and bedtime

    @Nullable
    private static BlockPos houseNear(ServerPlayer p, double r) {
        for (GlobalPos g : FairyHouse.houses(p))
            if (g.dimension() == p.level().dimension() && g.pos().distToCenterSqr(p.position()) <= r * r) return g.pos();
        return null;
    }

    /** Near your house (24 blocks): she flies over, pops inside for a few seconds and comes out with a little more sparkle. */
    public static boolean visitHouse(ServerPlayer p, FairyEntity f, FairyProfile q) {
        BlockPos h = houseNear(p, 24);
        if (h == null) return false;
        Vec3 door = Vec3.atBottomCenterOf(h).add(0, 1.1, 0);
        int inside = 100 + f.getRandom().nextInt(100);
        return f.play(new FairyEntity.Routine() {
            int arrived = -1;
            @Override public Vec3 at(int t) {
                if (arrived < 0 && f.position().distanceToSqr(door) < 0.5) {
                    arrived = t;
                    f.setInvisible(true);
                    pop(f);
                }
                if (arrived >= 0 && t - arrived > inside) return null;
                return door;
            }
            @Override public void end() {
                if (arrived < 0) return;
                f.setInvisible(false);
                pop(f);
                f.playSound(FairyCompanion.SOUND_HAPPY.get(), 0.4F, 1.6F);
                FairyManager.updateFairy(p, q.id(), x -> x.withSparkle(x.currentSparkle() + x.maxSparkle() * 0.1F).withHappiness(Math.min(100, x.happiness() + 2)));
            }
            @Override public double leash() { return 40; }
        }, 200 + inside + 200);
    }

    private static void pop(FairyEntity f) {
        if (f.level() instanceof ServerLevel sl) cubicdreams.fairycompanion.entity.FairyFx.particles(sl, ParticleTypes.END_ROD, f.getX(), f.getY() + 0.2, f.getZ(), 10, 0.2, 0.2, 0.2, 0.05);
        f.playSound(FairyCompanion.SOUND_BOOP.get(), 0.4F, 1.9F);
    }

    /**
     * You're asleep: each fairy out sleeps too, inside the house if it's within 48 blocks, otherwise by your pillow with a slow
     * glow. When you get up, they come back. An unhappy untrained fairy may poke you awake instead (a mean prank).
 */
    public static void bedtime(ServerPlayer p) {
        BlockPos house = houseNear(p, 48);
        BlockPos bed = p.getSleepingPos().orElse(p.blockPosition());
        int i = 0;
        for (FairyEntity f : FairyManager.all(p)) {
            int n = i++;
            if (f.isPlaying() || !f.canWork()) continue;
            if (FairyTraining.pokeAwake(p, f)) return;
            Vec3 spot = house != null ? Vec3.atBottomCenterOf(house).add(0, 1.1, 0)
                    : Vec3.atBottomCenterOf(bed).add((n % 3 - 1) * 0.3, 0.75, (n / 3) * 0.3 - 0.2);
            boolean home = house != null;
            f.play(new FairyEntity.Routine() {
                @Override public Vec3 at(int t) {
                    if (!p.isSleeping() || !p.isAlive()) return null;
                    if (home && !f.isInvisible() && f.position().distanceToSqr(spot) < 0.5) { f.setInvisible(true); pop(f); }
                    return spot.add(0, 0.04 * Math.sin(t * 0.05), 0);
                }
                @Override public void tick(int t) {
                    if (!home && t % 60 == 30 && f.level() instanceof ServerLevel sl) cubicdreams.fairycompanion.entity.FairyFx.particles(sl, ParticleTypes.END_ROD, f.getX(), f.getY() + 0.3, f.getZ(), 1, 0.05, 0.05, 0.05, 0.004);
                }
                @Override public void end() { if (f.isInvisible()) { f.setInvisible(false); pop(f); } }
                @Override public double speed() { return 0.8; }
                @Override public double leash() { return 64; }
            }, 24000);
        }
    }

    public static void forget(ServerPlayer p) {
        for (UUID k : FairyManager.keys(p)) { NEXT_IDLE.remove(k); NEXT_PLAYDATE.remove(k); NEXT_VISIT.remove(k); }
    }

    public static void forgetAll() { NEXT_IDLE.clear(); NEXT_PLAYDATE.clear(); NEXT_VISIT.clear(); WILD_PLAYDATE.clear(); forgetClocks(); }
}
