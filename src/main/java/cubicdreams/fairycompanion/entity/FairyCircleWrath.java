package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.Config;
import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.block.HeartStoneBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 0.38.0 (review): disturbing a fairy circle. Like a swarm of bees.
 * <ul>
 *   <li><b>Warnings first:</b> breaking a block near a circle, holding an empty bottle near it, or trying to catch one of its
 *       fairies gets a warning: a fairy darts in and smacks you back (the smack keeps the hard line of
 *       {@link FairyMischief#safePush}, since nothing has happened yet) with "That's OUR circle!". The same offence again
 *       within a minute makes the circle hostile. Breaking the heart stone or a ring piece skips the warning.</li>
 *   <li><b>Hostile:</b> for one minute every resident goes for you: pushes, stinging pokes with real damage, zaps and a
 *       shuffled hotbar now and then. No safety line and no health floor. Running works: past {@link #CHASE} blocks from the
 *       stone they give up and go home. The circle stays cold (no sanctuary, no wishes) for 5 minutes, and your own fairies
 *       lose 10 happiness. While you're shunned, a hostile circle is another crime ({@link FairyShun#crime}).</li>
 * </ul>
 */
public final class FairyCircleWrath {
    private FairyCircleWrath() {}

    /** A second offence within this many ticks makes the circle hostile. */
    public static long WARN_WINDOW = 1200;
    /** Ticks between bottle warnings for the same player. */
    public static long BOTTLE_COOLDOWN = 600;
    /** How long the swarm goes for you, and how far from the stone it follows. */
    public static long SWARM_TICKS = 1200;
    public static double CHASE = 32;
    /** Ring pieces of natural circles (the blocks our own circle features place); breaking one is hostile at once. */
    public static final TagKey<Block> RING = TagKey.create(net.minecraft.core.registries.Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath(FairyCompanion.MODID, "circle_ring"));

    private record Swarm(UUID target, long until) {}
    private static final Map<BlockPos, Swarm> SWARMS = new HashMap<>();
    private static final Map<String, Long> WARNED = new HashMap<>();

    private static String key(HeartStoneBlockEntity be, Player p, String kind) { return be.getBlockPos().asLong() + "/" + p.getUUID() + "/" + kind; }

    /**
     * An offence against a circle: a warning the first time, hostile the second time within a minute (or at once when
     * {@code immediate}). @return true if the circle went hostile.
 */
    public static boolean offence(ServerPlayer p, HeartStoneBlockEntity be, String kind, boolean immediate) {
        ServerLevel sl = p.serverLevel();
        long now = sl.getGameTime();
        String k = key(be, p, kind);
        Long last = WARNED.get(k);
        if (immediate || last != null && now - last <= WARN_WINDOW) {
            WARNED.remove(k);
            hostile(sl, be, p);
            return true;
        }
        WARNED.put(k, now);
        warn(sl, be, p, kind);
        return false;
    }

    /** "Hey! That's OUR circle!": a resident darts in and smacks you back, once. */
    public static void warn(ServerLevel sl, HeartStoneBlockEntity be, ServerPlayer p, String kind) {
        WildFairyEntity w = residents(sl, be).stream().min(Comparator.comparingDouble(f -> f.distanceToSqr(p))).orElse(null);
        Vec3 from = w != null ? w.position() : Vec3.atCenterOf(be.getBlockPos());
        if (w != null) w.dartTo(p.getEyePosition());
        double dx = from.x - p.getX(), dz = from.z - p.getZ();
        if (FairyMischief.safePush(sl, p, dx, dz)) { p.knockback(0.6, dx, dz); p.hurtMarked = true; }
        FairyFx.particles(sl, ParticleTypes.ANGRY_VILLAGER, p.getX(), p.getY() + 1.6, p.getZ(), 3, 0.3, 0.2, 0.3, 0);
        FairyFx.particles(sl, ParticleTypes.CRIT, p.getX(), p.getY() + 1.2, p.getZ(), 6, 0.2, 0.2, 0.2, 0.1);
        sl.playSound(null, p.blockPosition(), FairyCompanion.SOUND_ZAP.get(), SoundSource.NEUTRAL, 0.8F, 1.5F);
        p.displayClientMessage(WildFairyEntity.line(p.getRandom(), "circle_warn_" + kind), true);
    }

    /** The circle turns on you: one minute of swarm, 5 minutes cold, your fairies upset, and a crime if you're shunned. */
    public static void hostile(ServerLevel sl, HeartStoneBlockEntity be, ServerPlayer p) {
        long now = sl.getGameTime();
        BlockPos q = be.getBlockPos();
        be.anger(now + HeartStoneBlockEntity.ANGER_TICKS);
        SWARMS.put(q, new Swarm(p.getUUID(), now + SWARM_TICKS));
        sl.playSound(null, q, FairyCompanion.SOUND_SAD.get(), SoundSource.NEUTRAL, 1.0F, 0.9F);
        sl.playSound(null, p.blockPosition(), FairyCompanion.SOUND_ZAP.get(), SoundSource.NEUTRAL, 1.0F, 1.2F);
        FairyFx.particles(sl, ParticleTypes.ANGRY_VILLAGER, q.getX() + 0.5, q.getY() + 1.5, q.getZ() + 0.5, 8, 1.5, 0.6, 1.5, 0);
        p.displayClientMessage(WildFairyEntity.line(p.getRandom(), "circle_swarm"), true);
        be.addStanding(p, HeartStoneBlockEntity.BREAK, false);
        for (FairyEntity f : FairyManager.all(p)) {
            FairyManager.updateFairy(p, f.getProfileId(), x -> x.withHappiness(Math.max(0, x.happiness() - 10)));
            f.playSound(FairyCompanion.SOUND_SAD.get(), 0.7F, 1.2F);
        }
        FairyShun.crime(p, sl);
    }

    /** 0.39.1: whether this fairy is in a circle swarm that is after this player (then nothing keeps her away from you). */
    public static boolean swarmingFor(Player p, WildFairyEntity w) {
        if (w.getRole() != WildFairyEntity.Role.CIRCLE || w.getHome() == null) return false;
        Swarm s = SWARMS.get(w.getHome());
        return s != null && s.target().equals(p.getUUID()) && s.until() > w.level().getGameTime();
    }

    /** Whether this circle's swarm is out after someone. */
    public static boolean swarming(HeartStoneBlockEntity be) {
        Swarm s = SWARMS.get(be.getBlockPos());
        return s != null && be.getLevel() != null && s.until() > be.getLevel().getGameTime();
    }

    /** Whether a broken block counts as one of a natural circle's ring pieces. */
    public static boolean ringPiece(ServerLevel sl, HeartStoneBlockEntity be, BlockPos at) {
        if (!be.isNatural() || !sl.getBlockState(at).is(RING)) return false;
        BlockPos c = be.getBlockPos();
        double dx = at.getX() - c.getX(), dz = at.getZ() - c.getZ(), d = Math.sqrt(dx * dx + dz * dz);
        return d >= 1.5 && d <= 6.6 && Math.abs(at.getY() - c.getY()) <= 3;
    }

    /** Trying to catch one of a circle's fairies: she dodges and warns the first time; the second time you catch her. */
    public static boolean mayCatch(ServerPlayer p, WildFairyEntity w) {
        if (w.getRole() != WildFairyEntity.Role.CIRCLE || w.getHome() == null
                || !(p.serverLevel().getBlockEntity(w.getHome()) instanceof HeartStoneBlockEntity be) || !be.isNatural()) return true; // 1.0.4
        if (offence(p, be, "catch", false)) return true;
        double a = p.getRandom().nextDouble() * Math.PI * 2;
        w.dartTo(w.position().add(Math.cos(a) * 4, 1.5, Math.sin(a) * 4));
        return false;
    }

    private static List<WildFairyEntity> residents(ServerLevel sl, HeartStoneBlockEntity be) {
        BlockPos q = be.getBlockPos();
        return sl.getEntitiesOfClass(WildFairyEntity.class, new AABB(q).inflate(CHASE + 8),
                w -> w.isAlive() && w.getRole() == WildFairyEntity.Role.CIRCLE && q.equals(w.getHome()) && !w.isLeaving());
    }

    /** Once a second per player: the bottle warning, and every swarm that's after this player. */
    public static void tickSecond(ServerPlayer p) {
        if (p.isCreative() || p.isSpectator()) return;
        ServerLevel sl = p.serverLevel();
        long now = sl.getGameTime();
        // an empty bottle out near a circle
        if (p.getMainHandItem().is(Items.GLASS_BOTTLE) || p.getOffhandItem().is(Items.GLASS_BOTTLE)) {
            HeartStoneBlockEntity be = HeartStoneBlockEntity.circleAt(sl, p.blockPosition());
            if (be == null) be = HeartStoneBlockEntity.circleNear(sl, p.blockPosition());
            if (be != null && be.isNatural() && !be.angry()) { // 1.0.4: not at a stone you crafted
                String k = key(be, p, "bottle_said");
                Long last = WARNED.get(k);
                if (last == null || now - last >= BOTTLE_COOLDOWN) { WARNED.put(k, now); warn(sl, be, p, "bottle"); }
            }
        }
        for (Iterator<Map.Entry<BlockPos, Swarm>> it = SWARMS.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            Swarm s = e.getValue();
            if (s.until() <= now) { it.remove(); continue; }
            if (!s.target().equals(p.getUUID())) continue;
            if (!(sl.getBlockEntity(e.getKey()) instanceof HeartStoneBlockEntity be)) { it.remove(); continue; }
            if (p.position().distanceToSqr(Vec3.atCenterOf(e.getKey())) > CHASE * CHASE) { // you got away
                it.remove();
                for (WildFairyEntity w : residents(sl, be)) w.dartTo(Vec3.atCenterOf(e.getKey()).add(0, 1.5, 0));
                p.displayClientMessage(WildFairyEntity.line(p.getRandom(), "circle_swarm_gone"), true);
                continue;
            }
            sting(sl, p, residents(sl, be));
        }
    }

    /**
     * The swarm's sting, once a second: every fairy in it darts at you; the ones within 6 blocks hurt you together
     * (half a point each, at most {@code wild.swarmSting} a second), push you about and now and then shuffle your hotbar.
     * No safety line, no health floor ().
 */
    public static void sting(ServerLevel sl, ServerPlayer p, List<WildFairyEntity> swarm) {
        if (swarm.isEmpty()) return;
        List<WildFairyEntity> close = new ArrayList<>();
        for (WildFairyEntity w : swarm) {
            w.dartTo(p.getEyePosition().add(sl.random.nextGaussian() * 0.6, sl.random.nextGaussian() * 0.4, sl.random.nextGaussian() * 0.6));
            if (w.distanceToSqr(p) < 6 * 6) close.add(w);
        }
        if (close.isEmpty()) return; // they have to get to you first
        WildFairyEntity w = close.get(0);
        float dmg = (float) Math.min(Config.SWARM_STING.get(), 0.5 * close.size());
        double x = p.getX(), y = p.getY() + 1.2, z = p.getZ();
        FairyFx.particles(sl, ParticleTypes.ELECTRIC_SPARK, x, y, z, 4 + 2 * Math.min(6, close.size()), 0.3, 0.4, 0.3, 0.05);
        sl.playSound(null, p.blockPosition(), FairyCompanion.SOUND_ZAP.get(), SoundSource.NEUTRAL, 0.7F, 1.4F + sl.random.nextFloat() * 0.5F);
        int roll = sl.random.nextInt(8);
        if (roll < 3) {
            Vec3 push = p.position().subtract(w.position()).multiply(1, 0, 1);
            if (push.lengthSqr() > 1.0E-4) { p.knockback(0.6, -push.x, -push.z); p.hurtMarked = true; }
        } else if (roll == 3) shuffleHotbar(p);
        p.hurt(sl.damageSources().indirectMagic(w, w), dmg);
    }

    /** Two hotbar slots swapped, never the one in your hand. */
    static void shuffleHotbar(ServerPlayer p) {
        var inv = p.getInventory();
        int held = inv.selected, a = p.getRandom().nextInt(9), b = p.getRandom().nextInt(9);
        if (a == held || b == held || a == b) return;
        ItemStack sa = inv.getItem(a);
        inv.setItem(a, inv.getItem(b));
        inv.setItem(b, sa);
    }

    public static void forget(Player p) { SWARMS.values().removeIf(s -> s.target().equals(p.getUUID())); }
    public static void forgetAll() { SWARMS.clear(); WARNED.clear(); }
}
