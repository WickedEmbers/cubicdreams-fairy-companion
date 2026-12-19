package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.Config;
import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.block.HeartStoneBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * What wild fairies and the stand-ins get up to (6e home guard, 6i grave watch), every 10 ticks per fairy:
 * <ul>
 *   <li><b>Menace to monsters:</b> they dart at a hostile mob nearby (one chasing a player first), make it glow, nudge it,
 *       poke it (wild ones never below a quarter of its health, so the kill stays yours) and now and then lure it off.
 *       House stand-ins glow, push and lure (never one that is fighting you) and warn you; grave guards zap without limit.</li>
 *   <li><b>Mischief with players</b> (free fairies): rarely a zap or a little push, never damage. 0.38.0: monsters first (3 in
 *       4 when one is about), 15 s per fairy between tricks, and a calm fairy's push never kills on its own ({@link #safePush}).</li>
 *   <li><b>Brats around your things</b> (free fairies): rarely open a door (it closes again) or peek into a chest or barrel.
 *       Nothing is moved. Off with {@code general.noGrief}.</li>
 * </ul>
 * Bosses are left alone. Fairies can't be hurt and no mob targets them.
 */
public final class FairyMischief {
    private static final Map<WildFairyEntity, Long> BUSY = new WeakHashMap<>();
    private static final Map<UUID, Long> WARNED = new HashMap<>();
    private record Undo(ServerLevel level, BlockPos pos, long at, Runnable r) {}
    private static final List<Undo> UNDO = new ArrayList<>();

    private FairyMischief() {}

    /** 0.38.0 (review): ticks a wild fairy waits after a trick on a player (15 s). Proportional: 20 fairies are a pile. */
    public static long TRICK_COOLDOWN = 300;
    private static final Map<WildFairyEntity, Long> NEXT_TRICK = new WeakHashMap<>();
    static boolean trickReady(WildFairyEntity w, long now) { Long t = NEXT_TRICK.get(w); return t == null || t <= now; }

    /**
     * 0.38.0 (review, the hard line): whether a push (knockback away from a fairy at {@code dx, dz} relative to the player) is
     * safe: no lava, fire or void within the few blocks it carries you, and no drop there that would kill you outright
     * (fall damage counted as blocks fallen minus 3, against health plus absorption). Off a pillar into the monsters is fine.
 */
    public static boolean safePush(ServerLevel level, Player p, double dx, double dz) {
        double len = Math.sqrt(dx * dx + dz * dz);
        Vec3 dir = len < 1.0E-4 ? new Vec3(1, 0, 0) : new Vec3(-dx / len, 0, -dz / len); // knockback pushes away from her
        float life = p.getHealth() + p.getAbsorptionAmount();
        for (double step = 0.5; step <= 3.0; step += 0.5) {
            BlockPos at = BlockPos.containing(p.position().add(dir.scale(step)));
            int fall = 0;
            BlockPos q = at;
            while (true) {
                BlockState st = level.getBlockState(q);
                if (st.getFluidState().is(net.minecraft.tags.FluidTags.LAVA) || st.is(net.minecraft.tags.BlockTags.FIRE)) return false;
                if (st.getFluidState().is(net.minecraft.tags.FluidTags.WATER)) break; // water breaks a fall
                if (!st.getCollisionShape(level, q).isEmpty() && q != at) break; // ground
                if (q.getY() <= level.getMinBuildHeight()) return false; // the void
                q = q.below();
                if (++fall > 64) return false;
            }
            if (fall - 1 - 3 >= life) return false;
        }
        return true;
    }

    static boolean busy(WildFairyEntity w) { Long t = BUSY.get(w); return t != null && t > w.level().getGameTime(); }

    public static void tick(WildFairyEntity w) {
        if (!(w.level() instanceof ServerLevel level) || w.isLeaving() || w.getHome() == null) return;
        long now = level.getGameTime();
        WildFairyEntity.Role role = w.getRole();
        if (role == WildFairyEntity.Role.HOUSE && level.getBlockEntity(w.getHome()) instanceof
                cubicdreams.fairycompanion.block.FairyHouseBlockEntity house && !house.canWork(level, w)) return;
        double reach = switch (role) { case WILD, CIRCLE -> 8; case HOUSE -> 14; case GRAVE -> 10; };
        Vec3 centre = role == WildFairyEntity.Role.WILD ? w.position() : Vec3.atCenterOf(w.getHome());
        Mob foe = pickFoe(level, centre, reach, role == WildFairyEntity.Role.HOUSE);
        if (foe != null && (role != WildFairyEntity.Role.WILD && role != WildFairyEntity.Role.CIRCLE || w.getRandom().nextInt(3) == 0)) {
            BUSY.put(w, now + 30);
            menace(w, level, foe, role, now);
        }
        if (!w.isFree()) return;
        boolean angry = HeartStoneBlockEntity.angryNear(level, w.blockPosition());
        // mischief with players: rare; much more often around a circle someone broke
        Player pl = level.getNearestPlayer(w, 5);
        boolean shunned = pl != null && FairyShun.shunned(pl); // 0.38.0: you broke a heart stone, and they all know
        if (shunned) angry = true; // no safety line for the shunned either
        if (pl != null && !pl.isSpectator() && !pl.isCreative() && trickReady(w, now)
                && w.getRandom().nextInt(shunned ? 600 / FairyShun.TRICK_BOOST : angry ? 30 : 600) == 0) {
            // 0.38.0 (review): monsters first. With one about, she'd rather pick on it 3 times in 4
            if (!angry && foe != null && w.getRandom().nextInt(4) != 0) { BUSY.put(w, now + 30); menace(w, level, foe, role, now); return; }
            NEXT_TRICK.put(w, now + TRICK_COOLDOWN);
            w.dartTo(pl.getEyePosition());
            // the hard line (0.38.0): a calm fairy's push never kills on its own; an angry circle doesn't care
            if (w.getRandom().nextBoolean() || !angry && !safePush(level, pl, w.getX() - pl.getX(), w.getZ() - pl.getZ())) {
                cubicdreams.fairycompanion.entity.FairyFx.particles(level, ParticleTypes.ELECTRIC_SPARK, pl.getX(), pl.getY() + 1.2, pl.getZ(), 8, 0.2, 0.3, 0.2, 0.05);
                level.playSound(null, pl.blockPosition(), FairyCompanion.SOUND_ZAP.get(), SoundSource.NEUTRAL, 0.5F, 1.9F);
            } else {
                pl.knockback(0.35, w.getX() - pl.getX(), w.getZ() - pl.getZ());
                pl.hurtMarked = true;
                level.playSound(null, pl.blockPosition(), FairyCompanion.SOUND_GIGGLE.get(), SoundSource.NEUTRAL, 0.6F, 1.6F);
            }
        }
        // brats around your things: rare
        if (!Config.NO_GRIEF.get() && w.getRandom().nextInt(1200) == 0) peek(w, level, now);
    }

    @Nullable
    private static Mob pickFoe(ServerLevel level, Vec3 c, double r, boolean house) {
        List<Mob> l = level.getEntitiesOfClass(Mob.class, new net.minecraft.world.phys.AABB(c, c).inflate(r), m -> m.isAlive() && m instanceof Enemy
                && !m.getType().is(Tags.EntityTypes.BOSSES) && !m.getType().is(FairyCombat.NEVER_TARGET) && m.position().distanceToSqr(c) < r * r);
        if (l.isEmpty()) return null;
        // creepers first at the house; elsewhere monsters chasing a player first; then the nearest
        Comparator<Mob> order = Comparator.comparingInt((Mob m) -> house && m instanceof Creeper ? 0 : m.getTarget() instanceof Player ? 1 : 2)
                .thenComparingDouble(m -> m.position().distanceToSqr(c));
        return l.stream().min(order).orElse(null);
    }

    private static void menace(WildFairyEntity w, ServerLevel level, Mob foe, WildFairyEntity.Role role, long now) {
        w.dartTo(foe.position().add(0, foe.getBbHeight() + 0.4, 0));
        if (w.distanceToSqr(foe) > 4 * 4) return;
        if (!foe.hasEffect(MobEffects.GLOWING)) foe.addEffect(new MobEffectInstance(MobEffects.GLOWING, 80, 0, false, false), w);
        var rnd = w.getRandom();
        switch (role) {
            case GRAVE -> { // pure tiny-fairy wrath
                cubicdreams.fairycompanion.entity.FairyFx.particles(level, ParticleTypes.ELECTRIC_SPARK, foe.getX(), foe.getY() + foe.getBbHeight() * 0.6, foe.getZ(), 6, 0.2, 0.3, 0.2, 0.05);
                foe.hurt(level.damageSources().indirectMagic(w, w), Config.ZAP_DAMAGE.get().floatValue() * 0.5F);
                if (rnd.nextInt(3) == 0) push(foe, Vec3.atCenterOf(w.getHome()), 0.6);
            }
            case HOUSE -> {
                warnOwner(w, level, foe, now);
                if (!(foe.getTarget() instanceof Player) && rnd.nextInt(8) == 0) lure(foe, Vec3.atCenterOf(w.getHome()), 32);
                else push(foe, Vec3.atCenterOf(w.getHome()), 0.5);
            }
            default -> {
                int pick = rnd.nextInt(10);
                if (pick < 4) push(foe, w.position(), 0.3);
                else if (pick < 8 && foe.getHealth() > foe.getMaxHealth() * 0.25F) { // never the killing blow
                    cubicdreams.fairycompanion.entity.FairyFx.particles(level, ParticleTypes.ELECTRIC_SPARK, foe.getX(), foe.getY() + foe.getBbHeight() * 0.6, foe.getZ(), 4, 0.2, 0.3, 0.2, 0.05);
                    float floor = foe.getMaxHealth() * 0.25F;
                    foe.hurt(level.damageSources().indirectMagic(w, w), Math.min(1F, foe.getHealth() - floor));
                    // 1.3.1 (self-test with the pack): a mod that makes magic hit harder could still let them kill it
                    if (foe.isAlive() && foe.getHealth() < floor) foe.setHealth(floor);
                } else if (pick == 9) lure(foe, w.position(), 6);
            }
        }
        level.playSound(null, w.blockPosition(), SoundEvents.ALLAY_AMBIENT_WITHOUT_ITEM, SoundSource.NEUTRAL, 0.4F, 1.6F + rnd.nextFloat() * 0.3F);
    }

    private static void push(Mob foe, Vec3 from, double strength) {
        foe.knockback(strength, from.x - foe.getX(), from.z - foe.getZ());
        foe.hurtMarked = true;
    }

    /** Leads a monster a short way off ({@code past} blocks beyond where it is, away from {@code from}), then lets it go. */
    private static void lure(Mob foe, Vec3 from, double past) {
        Vec3 away = foe.position().subtract(from).multiply(1, 0, 1);
        if (away.lengthSqr() < 0.01) away = new Vec3(1, 0, 0);
        Vec3 to = foe.position().add(away.normalize().scale(past));
        foe.setTarget(null);
        foe.getNavigation().moveTo(to.x, foe.getY(), to.z, 1.1);
        if (foe instanceof Creeper c) c.setSwellDir(-1);
    }

    /** "Watch out! Creeper at the house!", once per monster kind per minute. */
    private static void warnOwner(WildFairyEntity w, ServerLevel level, Mob foe, long now) {
        if (w.getOwnerId() == null || !(level.getPlayerByUUID(w.getOwnerId()) instanceof ServerPlayer p)) return;
        if (p.distanceToSqr(w) > 128 * 128) return;
        UUID key = new UUID(w.getOwnerId().getMostSignificantBits(), foe.getType().hashCode());
        Long at = WARNED.get(key);
        if (at != null && now - at < 1200) return;
        WARNED.put(key, now);
        boolean creeper = foe instanceof Creeper;
        p.displayClientMessage(FairyVoice.warn((FairyEntity) null, "message.cubicdreams_fairy_companion.house_guard", creeper, foe.getType().getDescription()), true);
        level.playSound(null, p.blockPosition(), FairyCompanion.SOUND_ALERT.get(), SoundSource.NEUTRAL, creeper ? 1.0F : 0.6F, creeper ? 1.9F : 1.5F);
    }

    /** Peeks into a container or opens a door within 6 blocks; everything is put back after a few seconds. */
    private static void peek(WildFairyEntity w, ServerLevel level, long now) {
        BlockPos c = w.blockPosition();
        for (BlockPos q : BlockPos.betweenClosed(c.offset(-6, -3, -6), c.offset(6, 3, 6))) {
            BlockState s = level.getBlockState(q);
            if (s.is(FairyTraining.NEVER_TOUCH)) continue;
            BlockPos pos = q.immutable();
            if (s.is(FairyTraining.PRANK_DOORS) && (s.getBlock() instanceof DoorBlock || s.getBlock() instanceof FenceGateBlock)
                    && s.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.OPEN)
                    && !s.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.OPEN)) {
                if (s.getBlock() instanceof DoorBlock d) d.setOpen(null, level, s, pos, true);
                else level.setBlock(pos, s.setValue(FenceGateBlock.OPEN, true), 10);
                w.dartTo(Vec3.atCenterOf(pos));
                UNDO.add(new Undo(level, pos, now + 100, () -> {
                    BlockState n = level.getBlockState(pos);
                    if (n.getBlock() instanceof DoorBlock d2) d2.setOpen(null, level, n, pos, false);
                    else if (n.getBlock() instanceof FenceGateBlock) level.setBlock(pos, n.setValue(FenceGateBlock.OPEN, false), 10);
                }));
                giggle(w, level, pos);
                return;
            }
            if (s.is(FairyTraining.PRANK_CONTAINERS)) {
                w.dartTo(Vec3.atCenterOf(pos).add(0, 1, 0));
                if (s.getBlock() instanceof BarrelBlock && !s.getValue(BarrelBlock.OPEN)) {
                    level.setBlock(pos, s.setValue(BarrelBlock.OPEN, true), 3);
                    level.playSound(null, pos, SoundEvents.BARREL_OPEN, SoundSource.BLOCKS, 0.5F, 1.2F);
                    UNDO.add(new Undo(level, pos, now + 40, () -> {
                        BlockState n = level.getBlockState(pos);
                        if (n.getBlock() instanceof BarrelBlock) { level.setBlock(pos, n.setValue(BarrelBlock.OPEN, false), 3);
                            level.playSound(null, pos, SoundEvents.BARREL_CLOSE, SoundSource.BLOCKS, 0.5F, 1.2F); }
                    }));
                } else if (s.getBlock() instanceof net.minecraft.world.level.block.ChestBlock) {
                    level.blockEvent(pos, s.getBlock(), 1, 1);
                    level.playSound(null, pos, SoundEvents.CHEST_OPEN, SoundSource.BLOCKS, 0.4F, 1.3F);
                    UNDO.add(new Undo(level, pos, now + 40, () -> {
                        if (level.getBlockEntity(pos) instanceof net.minecraft.world.level.block.entity.ChestBlockEntity be) {
                            level.blockEvent(pos, level.getBlockState(pos).getBlock(), 1, 0);
                            level.playSound(null, pos, SoundEvents.CHEST_CLOSE, SoundSource.BLOCKS, 0.4F, 1.3F);
                        }
                    }));
                }
                giggle(w, level, pos);
                return;
            }
        }
    }

    private static void giggle(WildFairyEntity w, ServerLevel level, BlockPos pos) {
        level.playSound(null, pos, FairyCompanion.SOUND_GIGGLE.get(), SoundSource.NEUTRAL, 0.6F, 1.5F + w.getRandom().nextFloat() * 0.3F);
        BUSY.put(w, level.getGameTime() + 40);
    }

    /**
     * Grave guards also look after the dropped items: no despawning while they watch, and monsters near the items are
     * pushed off them (some pick items up). Called from {@link FairyGrave}.
 */
    static void guardItems(ServerLevel level, BlockPos at) {
        var box = new net.minecraft.world.phys.AABB(at).inflate(6);
        for (ItemEntity it : level.getEntitiesOfClass(ItemEntity.class, box)) it.setUnlimitedLifetime();
        for (ItemEntity it : level.getEntitiesOfClass(ItemEntity.class, box))
            for (Mob m : level.getEntitiesOfClass(Mob.class, it.getBoundingBox().inflate(2.5), m -> m instanceof Enemy && m.isAlive())) push(m, it.position(), 0.6);
    }

    /** Puts back doors and lids, every tick. */
    public static void serverTick(MinecraftServer server) {
        if (UNDO.isEmpty()) return;
        for (Iterator<Undo> it = UNDO.iterator(); it.hasNext(); ) {
            Undo u = it.next();
            if (u.level.getGameTime() >= u.at) { if (u.level.isLoaded(u.pos)) u.r.run(); it.remove(); }
        }
    }

    /** Server stopping: put everything back now. */
    public static void undoAll() {
        for (Undo u : UNDO) if (u.level.isLoaded(u.pos)) u.r.run();
        UNDO.clear();
        WARNED.clear();
    }
}
