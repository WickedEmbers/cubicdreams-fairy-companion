package cubicdreams.fairycompanion.block;

import cubicdreams.fairycompanion.Config;
import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.FairyProfile;
import cubicdreams.fairycompanion.entity.FairyEntity;
import cubicdreams.fairycompanion.entity.FairyManager;
import cubicdreams.fairycompanion.entity.WildFairyEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.Tags;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A heart stone does all of a fairy circle's work, checked a few times a second while its area is loaded:
 * <ul>
 *   <li>Wild fairies move in, up to {@link #MAX_NATURAL} at a natural circle and {@link #MAX_BUILT} at a built one: a natural
 *       circle already has a small crowd the first time a player comes near, new ones appear now and then, and free wild
 *       fairies within 32 blocks drift over and settle.</li>
 *   <li><b>Sanctuary</b>, growing with the residents (radius 4 + 1 per fairy, at most 10): a line in the action bar as you
 *       step in and out, faint sparkles along its edge while you're inside (only you see them); monsters near a player inside are pushed
 *       out (creepers lured off first), arrows from monsters are swatted, and no monster spawns inside.</li>
 *   <li>Your fairies refill sparkle and happiness faster while you rest inside (not while they work).</li>
 *   <li>Breaking a block next to the stone makes the circle angry for 5 minutes: no sanctuary, no wishes, more zaps and
 *       pushes, and your own fairies are upset. Breaking a <b>natural</b> stone (0.28.0) crumbles it to amethyst and
 *       glowstone dust and turns the fairies on you ({@link cubicdreams.fairycompanion.entity.FairyShun}). Built stones (crafted) can be
 *       picked up and moved freely.</li>
 * </ul>
 */
public class HeartStoneBlockEntity extends BlockEntity {
    public static final int MAX_NATURAL = 10, MAX_BUILT = 6, MAX_RADIUS = 10, ANGER_TICKS = 6000;
    private static final Map<ResourceKey<Level>, Set<BlockPos>> ACTIVE = new HashMap<>();
    private static final Map<BlockPos, Long> ANGRY = new HashMap<>();
    /** Players inside each sanctuary at the last check, for the step-in and step-out lines. */
    private final Set<java.util.UUID> inside = new HashSet<>();

    private boolean natural, seeded;
    private long nextSpawn;
    private int residents;

    public HeartStoneBlockEntity(BlockPos pos, BlockState state) { super(FairyBlocks.HEART_STONE_BE.get(), pos, state); }

    public void setNatural(boolean v) { natural = v; setChanged(); }
    public int residents() { return residents; }
    public int maxResidents() { return natural ? MAX_NATURAL : MAX_BUILT; }
    public double radius() { return residents == 0 ? 0 : Math.min(MAX_RADIUS, 4 + residents); }
    public boolean isNatural() { return natural; }
    public boolean angry() { return level != null && ANGRY.getOrDefault(worldPosition, 0L) > level.getGameTime(); }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider r) { super.saveAdditional(tag, r); tag.putBoolean("Natural", natural); tag.putBoolean("Seeded", seeded); }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider r) { super.loadAdditional(tag, r); natural = tag.getBoolean("Natural"); seeded = tag.getBoolean("Seeded"); }

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (level != null) { Set<BlockPos> s = ACTIVE.get(level.dimension()); if (s != null) s.remove(worldPosition); }
    }

    public static void serverTick(Level lvl, BlockPos pos, BlockState state, HeartStoneBlockEntity be) {
        if (!(lvl instanceof ServerLevel level)) return;
        long now = level.getGameTime();
        ACTIVE.computeIfAbsent(level.dimension(), k -> new HashSet<>()).add(pos.immutable());
        if (now % 5 != (pos.asLong() & 3)) return;
        if (now % 20 < 5) be.settle(level, now);
        if (be.residents > 0 && !be.angry()) be.sanctuary(level);
        be.notice(level, now % 20 < 5);
        if (now % 20 < 5) be.restore(level);
        if (now % 10 < 5) level.sendParticles(ParticleTypes.END_ROD, pos.getX() + 0.5, pos.getY() + 0.8, pos.getZ() + 0.5, 1, 0.3, 0.3, 0.3, 0.01);
    }

    /** Everything at once, ignoring the timers (tests). */
    public void runOnce(ServerLevel level) {
        nextSpawn = 1;
        settle(level, level.getGameTime());
        if (residents > 0 && !angry()) sanctuary(level);
        notice(level, true);
        restore(level);
    }

    /** Counts residents, lets a new one appear now and then, and draws free wild fairies in. */
    private void settle(ServerLevel level, long now) {
        Vec3 c = Vec3.atCenterOf(worldPosition);
        List<WildFairyEntity> here = level.getEntitiesOfClass(WildFairyEntity.class, new AABB(worldPosition).inflate(32),
                w -> w.isAlive() && w.getRole() == WildFairyEntity.Role.CIRCLE && worldPosition.equals(w.getHome()));
        residents = here.size();
        if (angry()) return;
        // a natural circle is found already busy: 4 to 6 fairies the first time a player comes near
        if (natural && !seeded && level.getNearestPlayer(c.x, c.y, c.z, 64, false) != null) {
            seeded = true;
            setChanged();
            for (int i = 4 + level.random.nextInt(3); i > 0 && residents < maxResidents(); i--) spawnOne(level, c, i == 1);
        }
        if (residents >= maxResidents()) return;
        for (WildFairyEntity w : level.getEntitiesOfClass(WildFairyEntity.class, new AABB(worldPosition).inflate(32),
                w -> w.isAlive() && w.getRole() == WildFairyEntity.Role.WILD && w.getFriend() == null && !w.isLeaving())) {
            w.setRole(WildFairyEntity.Role.CIRCLE, worldPosition, null);
            w.dartTo(c.add(0, 1.5, 0));
            if (++residents >= maxResidents()) return;
        }
        if (nextSpawn == 0) nextSpawn = now + (natural ? 400 : 2400);
        if (now < nextSpawn || level.getNearestPlayer(c.x, c.y, c.z, 64, false) == null) return;
        long wait = (natural ? 2400 : 7200) + level.random.nextInt(2400); // natural: 2 to 4 min; built: 6 to 8 min
        if (WildFairyEntity.fullMoonNight(level)) wait = Math.round(wait / Config.WILD_FULL_MOON.get()); // faster under a full moon
        nextSpawn = now + wait;
        spawnOne(level, c, true);
    }

    /** A new resident appears at the stone (with a chime when {@code loud}). */
    private void spawnOne(ServerLevel level, Vec3 c, boolean loud) {
        WildFairyEntity w = FairyCompanion.WILD_FAIRY.get().create(level);
        if (w == null) return;
        double a = level.random.nextDouble() * Math.PI * 2, d = level.random.nextDouble() * 2;
        w.moveTo(c.x + Math.cos(a) * d, c.y + 1.2 + level.random.nextDouble(), c.z + Math.sin(a) * d, 0, 0);
        w.finalizeSpawn(level, level.getCurrentDifficultyAt(worldPosition), MobSpawnType.STRUCTURE, null);
        w.setRole(WildFairyEntity.Role.CIRCLE, worldPosition, null);
        level.addFreshEntity(w);
        level.sendParticles(ParticleTypes.END_ROD, w.getX(), w.getY(), w.getZ(), 12, 0.3, 0.3, 0.3, 0.05);
        if (loud) level.playSound(null, worldPosition, FairyCompanion.SOUND_CHIME.get(), SoundSource.AMBIENT, 0.6F, 1.6F);
        residents++;
    }

    /** Step-in and step-out lines, and (once a second) faint sparkles along the edge that only the players inside see. */
    private void notice(ServerLevel level, boolean edge) {
        double r = residents > 0 && !angry() ? radius() : 0;
        Vec3 c = Vec3.atCenterOf(worldPosition);
        Set<java.util.UUID> now = new HashSet<>();
        for (ServerPlayer p : level.players()) {
            if (r <= 0 || p.isSpectator() || p.position().distanceToSqr(c) >= r * r || cubicdreams.fairycompanion.entity.FairyShun.shunned(p)) continue;
            now.add(p.getUUID());
            if (!inside.contains(p.getUUID()))
                p.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.cubicdreams_fairy_companion.sanctuary_in"), true);
            if (edge) for (int i = 0; i < 24; i++) {
                double a = i * Math.PI / 12 + level.random.nextDouble() * 0.2;
                level.sendParticles(p, ParticleTypes.END_ROD, false, c.x + Math.cos(a) * r, p.getY() + 0.2 + level.random.nextDouble() * 0.6,
                        c.z + Math.sin(a) * r, 1, 0, 0.05, 0, 0.002);
            }
        }
        for (java.util.UUID id : inside)
            if (!now.contains(id) && level.getPlayerByUUID(id) instanceof ServerPlayer p)
                p.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.cubicdreams_fairy_companion.sanctuary_out"), true);
        inside.clear();
        inside.addAll(now);
    }

    /** Whether a player is inside this sanctuary (as of the last check). */
    public boolean isInside(Player p) { return inside.contains(p.getUUID()); }

    /** Pushes monsters out (only while a player is inside), lures creepers off, swats arrows. */
    private void sanctuary(ServerLevel level) {
        double r = radius();
        Vec3 c = Vec3.atCenterOf(worldPosition);
        AABB box = new AABB(worldPosition).inflate(r + 2, 4, r + 2);
        List<Player> inside = level.getEntitiesOfClass(Player.class, box, p -> p.isAlive() && !p.isSpectator() && p.position().distanceToSqr(c) < r * r
                && !cubicdreams.fairycompanion.entity.FairyShun.shunned(p));
        if (inside.isEmpty()) return;
        double chance = 0.3 + 0.1 * residents, strength = 0.4 + 0.1 * residents;
        for (Mob m : level.getEntitiesOfClass(Mob.class, box, m -> m.isAlive() && m instanceof Enemy && !m.getType().is(Tags.EntityTypes.BOSSES)
                && m.position().distanceToSqr(c) < (r + 1) * (r + 1))) {
            if (level.random.nextDouble() > chance) continue;
            if (m instanceof Creeper cr) { cr.setSwellDir(-1); cr.setTarget(null); strength += 0.4; }
            if (m.getTarget() instanceof Player) m.setTarget(null);
            m.knockback(strength, c.x - m.getX(), c.z - m.getZ());
            m.hurtMarked = true;
            level.sendParticles(ParticleTypes.END_ROD, m.getX(), m.getY() + m.getBbHeight() * 0.6, m.getZ(), 4, 0.2, 0.2, 0.2, 0.02);
            level.sendParticles(ParticleTypes.POOF, m.getX(), m.getY() + 0.3, m.getZ(), 3, 0.2, 0.1, 0.2, 0.01);
            if (level.random.nextInt(4) == 0) // a soft chime now and then, not on every push
                level.playSound(null, m.blockPosition(), FairyCompanion.SOUND_CHIME.get(), SoundSource.AMBIENT, 0.4F, 1.9F);
        }
        for (AbstractArrow a : level.getEntitiesOfClass(AbstractArrow.class, box, a -> a.isAlive() && a.getOwner() instanceof Enemy
                && a.getDeltaMovement().lengthSqr() > 0.05 && a.position().distanceToSqr(c) < r * r)) {
            if (level.random.nextDouble() < 0.15 * residents) {
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK, a.getX(), a.getY(), a.getZ(), 6, 0.1, 0.1, 0.1, 0.05);
                a.discard();
            }
        }
    }

    /** Your fairies refill faster while you rest inside the circle and they aren't working. */
    private void restore(ServerLevel level) {
        if (residents == 0 || angry()) return;
        double r = radius();
        Vec3 c = Vec3.atCenterOf(worldPosition);
        boolean happy = level.getGameTime() % 400 < 20;
        for (ServerPlayer p : level.players()) {
            if (p.position().distanceToSqr(c) > r * r) continue;
            for (FairyEntity f : FairyManager.all(p)) {
                if (!f.isResting()) continue;
                FairyManager.updateFairy(p, f.getProfileId(), q -> {
                    FairyProfile n = q.withSparkle(q.currentSparkle() + 1F);
                    return happy ? n.withHappiness(Math.min(100, n.happiness() + 1)) : n;
                });
            }
        }
    }

    // ------------------------------------------------------------------ the rest of the mod asks these

    /** The circle a spot is in, or null: an active heart stone with residents whose sanctuary reaches it. */
    public static HeartStoneBlockEntity circleAt(ServerLevel level, BlockPos at) {
        Set<BlockPos> s = ACTIVE.get(level.dimension());
        if (s == null) return null;
        for (BlockPos q : s) {
            if (q.distSqr(at) > (MAX_RADIUS + 1) * (MAX_RADIUS + 1) || !level.isLoaded(q) || !(level.getBlockEntity(q) instanceof HeartStoneBlockEntity be)) continue;
            double r = be.radius();
            if (r > 0 && Vec3.atCenterOf(q).distanceToSqr(Vec3.atCenterOf(at)) < r * r) return be;
        }
        return null;
    }

    /** A heart stone whose circle (at least 5 blocks) reaches this spot, residents or not (0.28.0: they push shunned players out). */
    @Nullable
    public static HeartStoneBlockEntity circleNear(ServerLevel level, BlockPos at) {
        Set<BlockPos> s = ACTIVE.get(level.dimension());
        if (s == null) return null;
        for (BlockPos q : s) {
            if (q.distSqr(at) > (MAX_RADIUS + 2) * (MAX_RADIUS + 2) || !level.isLoaded(q) || !(level.getBlockEntity(q) instanceof HeartStoneBlockEntity be)) continue;
            double r = Math.max(5, be.radius()) + 1;
            if (Vec3.atCenterOf(q).distanceToSqr(Vec3.atCenterOf(at)) < r * r) return be;
        }
        return null;
    }

    /** "Out! You're not welcome here!": a shove away from the stone (and the line now and then). */
    public void pushOut(ServerPlayer p) {
        if (!(level instanceof ServerLevel sl)) return;
        Vec3 c = Vec3.atCenterOf(worldPosition);
        Vec3 away = p.position().subtract(c).multiply(1, 0, 1);
        away = away.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : away.normalize();
        p.knockback(0.9, -away.x, -away.z);
        p.hurtMarked = true;
        sl.sendParticles(ParticleTypes.ANGRY_VILLAGER, p.getX(), p.getY() + 1.6, p.getZ(), 2, 0.3, 0.2, 0.3, 0);
        if (sl.getGameTime() % 60 < 20) p.displayClientMessage(cubicdreams.fairycompanion.entity.WildFairyEntity.line(p.getRandom(), "circle_out"), true);
    }

    /** 0.28.0: you broke a natural heart stone lately, so no fairy befriends you. */
    public static boolean shunned(Player p) { return cubicdreams.fairycompanion.entity.FairyShun.shunned(p); }

    /** Whether a heart stone within 16 blocks is angry (no wishes, more mischief). */
    public static boolean angryNear(ServerLevel level, BlockPos at) {
        long now = level.getGameTime();
        for (var e : ANGRY.entrySet()) if (e.getValue() > now && e.getKey().distSqr(at) < 16 * 16) return true;
        return false;
    }

    public static void registerEvents(IEventBus bus) {
        // no monster spawns inside a sanctuary
        bus.addListener((net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent e) -> {
            if (!(e.getEntity() instanceof Enemy) || !(e.getLevel() instanceof ServerLevel sl)) return;
            if (e.getSpawnType() != MobSpawnType.NATURAL && e.getSpawnType() != MobSpawnType.CHUNK_GENERATION && e.getSpawnType() != MobSpawnType.PATROL) return;
            HeartStoneBlockEntity be = circleAt(sl, e.getEntity().blockPosition());
            if (be != null && !be.angry()) e.setSpawnCancelled(true);
        });
        // breaking a natural stone turns the fairies on you; a block next to a stone angers the circle; your own built stone is yours to move
        bus.addListener((net.neoforged.neoforge.event.level.BlockEvent.BreakEvent e) -> {
            if (!(e.getLevel() instanceof ServerLevel sl) || !(e.getPlayer() instanceof ServerPlayer p) || p.isCreative()) return;
            if (sl.getBlockEntity(e.getPos()) instanceof HeartStoneBlockEntity be) {
                if (!be.natural) return; // a crafted stone: pick it up and move it, no hard feelings
                ANGRY.put(e.getPos().immutable(), sl.getGameTime() + Math.max(ANGER_TICKS, Config.SHUN_MINUTES.get() * 1200L));
                cubicdreams.fairycompanion.entity.FairyShun.broke(p, sl, e.getPos().immutable());
                return;
            }
            Set<BlockPos> s = ACTIVE.get(sl.dimension());
            if (s == null) return;
            for (BlockPos q : s) {
                if (q.distSqr(e.getPos()) > 4 * 4) continue;
                if (sl.getBlockState(e.getPos()).isAir()) continue;
                ANGRY.put(q.immutable(), sl.getGameTime() + ANGER_TICKS);
                sl.playSound(null, q, FairyCompanion.SOUND_SAD.get(), SoundSource.NEUTRAL, 1.0F, 0.9F);
                sl.sendParticles(ParticleTypes.ANGRY_VILLAGER, q.getX() + 0.5, q.getY() + 1.5, q.getZ() + 0.5, 8, 1.5, 0.6, 1.5, 0);
                p.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.cubicdreams_fairy_companion.circle_broken"), true);
                for (FairyEntity f : FairyManager.all(p)) {
                    FairyManager.updateFairy(p, f.getProfileId(), x -> x.withHappiness(Math.max(0, x.happiness() - 10)));
                    f.playSound(FairyCompanion.SOUND_SAD.get(), 0.7F, 1.2F);
                }
                return;
            }
        });
    }

    public static void forgetAll() { ACTIVE.clear(); ANGRY.clear(); }

    /** For tests: the circle at this spot is no longer angry. */
    public static void forgetAnger(BlockPos at) { ANGRY.remove(at); }
}
