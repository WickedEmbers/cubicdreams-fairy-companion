package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.Config;
import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.block.HeartStoneBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * A fairy in trouble (0.31.0, W4). Now and then, near a fairy circle, one of its fairies asks you for help:
 * <ul>
 *   <li><b>lost</b>: she dropped her keepsake somewhere near the circle (it glows); bring it back and give it to her.</li>
 *   <li><b>web</b>: a friend of hers is caught in a cobweb near the circle; cut the web.</li>
 *   <li><b>home</b>: a fairy who lost her way asks you to walk her home; she follows you to the circle.</li>
 * </ul>
 * Each pays a Fairy Treat and a little more, and raises your standing with the circle. One at a time per circle, at most one
 * every 20 minutes per player, 5 minutes to do it. Anything a request put in the world (the keepsake, the cobweb) is taken
 * away again if it times out.
 */
public final class FairyRequests {
    private FairyRequests() {}

    public static final String[] KINDS = {"lost", "web", "home"};
    /** Ticks to do it, and the per-player pause between requests (mutable for tests). */
    public static int TICKS = 6000, COOLDOWN = 24000;
    /** How far from the stone the keepsake lies and the cobweb hangs (mutable for tests, which have a small arena). */
    public static int LOST_MIN = 8, LOST_MAX = 16, WEB_MIN = 6, WEB_MAX = 12;
    private static final Map<UUID, Long> NEXT = new HashMap<>();
    private static final String TAG = "cubicdreams_fairy_companion_keepsake";
    private static final Item[] KEEPSAKES = {Items.AMETHYST_SHARD, Items.FEATHER, Items.GOLD_NUGGET, Items.PINK_PETALS, Items.PRISMARINE_CRYSTALS};

    public static void forgetAll() { NEXT.clear(); }

    /** Whether this player may be asked now (cooldown, not shunned). */
    public static boolean mayAsk(ServerPlayer p, long now) {
        return Config.CIRCLE_REQUESTS.get() && !p.isSpectator() && !FairyShun.shunned(p) && NEXT.getOrDefault(p.getUUID(), 0L) <= now;
    }

    /**
     * Starts a request of {@code kind} at this circle for {@code p}. Returns the fairy who asks, or null when it can't start
     * here (no fairy to ask, no room for the cobweb).
 */
    @Nullable
    public static WildFairyEntity start(ServerLevel level, HeartStoneBlockEntity stone, ServerPlayer p, String kind) {
        return start(level, stone, p, kind, null);
    }

    static WildFairyEntity start(ServerLevel level, HeartStoneBlockEntity stone, ServerPlayer p, String kind, @Nullable WildFairyEntity chosen) {
        BlockPos sp = stone.getBlockPos();
        long now = level.getGameTime();
        WildFairyEntity asker;
        if (kind.equals("home")) { // a newcomer who lost her way, right by you
            asker = FairyCompanion.WILD_FAIRY.get().create(level);
            if (asker == null) return null;
            Vec3 at = p.position().add(p.getLookAngle().multiply(2, 0, 2)).add(0, 1.2, 0);
            asker.moveTo(at.x, at.y, at.z, 0, 0);
            asker.finalizeSpawn(level, level.getCurrentDifficultyAt(p.blockPosition()), MobSpawnType.EVENT, null);
            level.addFreshEntity(asker);
        } else {
            var residents = level.getEntitiesOfClass(WildFairyEntity.class, new net.minecraft.world.phys.AABB(sp).inflate(32),
                    w -> w.isAlive() && w.getRole() == WildFairyEntity.Role.CIRCLE && sp.equals(w.getHome()) && w.request.isEmpty() && !w.isStuck());
            if (residents.isEmpty()) return null;
            if (chosen != null && !residents.contains(chosen)) return null;
            asker = chosen != null ? chosen : residents.get(level.random.nextInt(residents.size()));
        }
        if (kind.equals("lost")) {
            BlockPos spot = groundNear(level, sp, LOST_MIN, LOST_MAX);
            if (spot == null) return null;
            ItemStack keep = new ItemStack(KEEPSAKES[level.random.nextInt(KEEPSAKES.length)]);
            CompoundTag t = new CompoundTag();
            t.putUUID(TAG, asker.getUUID());
            keep.set(DataComponents.CUSTOM_DATA, CustomData.of(t));
            keep.set(DataComponents.ITEM_NAME, Component.translatable("item.cubicdreams_fairy_companion.keepsake"));
            keep.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
            ItemEntity drop = new ItemEntity(level, spot.getX() + 0.5, spot.getY() + 0.2, spot.getZ() + 0.5, keep);
            drop.setUnlimitedLifetime();
            drop.setGlowingTag(true);
            drop.setDeltaMovement(Vec3.ZERO);
            level.addFreshEntity(drop);
            asker.showItem(keep);
        } else if (kind.equals("web")) {
            BlockPos spot = groundNear(level, sp, WEB_MIN, WEB_MAX);
            if (spot == null || !level.getBlockState(spot.above()).isAir()) return null;
            BlockPos web = spot.above(); // at head height: easy to see
            WildFairyEntity stuck = FairyCompanion.WILD_FAIRY.get().create(level);
            if (stuck == null) return null;
            if (!FairyClaims.mayChange(p, web) || !level.setBlock(web, Blocks.COBWEB.defaultBlockState(), 3)) return null;
            stuck.moveTo(web.getX() + 0.5, web.getY() + 0.3, web.getZ() + 0.5, 0, 0);
            stuck.finalizeSpawn(level, level.getCurrentDifficultyAt(web), MobSpawnType.EVENT, null);
            stuck.setRole(WildFairyEntity.Role.CIRCLE, sp, null);
            stuck.stuckAt = web;
            begin(stuck, "web", p, sp, now);
            level.addFreshEntity(stuck);
            asker.webFriend = stuck.getUUID();
        }
        begin(asker, kind, p, sp, now);
        NEXT.put(p.getUUID(), now + COOLDOWN);
        p.displayClientMessage(FairyVoice.msg("message.cubicdreams_fairy_companion.help_" + kind), false);
        level.playSound(null, asker.blockPosition(), FairyCompanion.SOUND_CHIME.get(), SoundSource.NEUTRAL, 0.7F, 1.2F);
        level.playSound(null, asker.blockPosition(), FairyCompanion.SOUND_ATTENTION.get(), SoundSource.NEUTRAL, 1.0F, 1.0F); // 0.35.0: a fairy asks for help
        cubicdreams.fairycompanion.entity.FairyFx.particles(level, ParticleTypes.NOTE, asker.getX(), asker.getY() + 0.6, asker.getZ(), 2, 0.2, 0.1, 0.2, 0.5);
        return asker;
    }

    private static void begin(WildFairyEntity w, String kind, ServerPlayer p, BlockPos stone, long now) {
        w.request = kind;
        w.helper = p.getUUID();
        w.requestUntil = now + TICKS;
        w.reqStone = stone;
        w.setPersistenceRequired();
        w.setGlowingTag(true); // 1.0.0 (play test 3): you can see who asked, among many fairies
    }

    /** A spot on the ground {@code min} to {@code max} blocks from {@code c}: open air over a solid block, close to its height. */
    @Nullable
    private static BlockPos groundNear(ServerLevel level, BlockPos c, int min, int max) {
        for (int i = 0; i < 16; i++) {
            double a = level.random.nextDouble() * Math.PI * 2, d = min + level.random.nextDouble() * (max - min);
            int x = c.getX() + (int) Math.round(Math.cos(a) * d), z = c.getZ() + (int) Math.round(Math.sin(a) * d);
            if (!level.isLoaded(new BlockPos(x, c.getY(), z))) continue;
            for (int y = c.getY() + 4; y >= c.getY() - 4; y--) { // near the stone's height (caves, cliffs, roofs)
                BlockPos at = new BlockPos(x, y, z);
                if (level.getBlockState(at).isAir() && level.getBlockState(at.below()).isFaceSturdy(level, at.below(), net.minecraft.core.Direction.UP)) return at;
            }
            BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, z));
            if (Math.abs(top.getY() - c.getY()) <= 6) return top;
        }
        return null;
    }

    /** Tests: her time is up at the next check. */
    public static void expire(WildFairyEntity w) { w.requestUntil = 1; }

    public static boolean isKeepsakeFor(ItemStack s, WildFairyEntity w) {
        CompoundTag t = s.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        return t.hasUUID(TAG) && t.getUUID(TAG).equals(w.getUUID());
    }

    /** Twice a second for a fairy with a request (or stuck): following, freed, timed out. */
    static void tick(WildFairyEntity w) {
        if (!(w.level() instanceof ServerLevel level)) return;
        long now = level.getGameTime();
        if (w.stuckAt != null && !level.getBlockState(w.stuckAt).is(Blocks.COBWEB)) { freed(level, w); return; }
        if (w.request.isEmpty()) return;
        ServerPlayer p = w.helper == null ? null : (level.getPlayerByUUID(w.helper) instanceof ServerPlayer sp0 ? sp0 : null);
        if (now >= w.requestUntil) { timeOut(level, w, p); return; }
        trail(level, w, p);
        if (w.request.equals("home") && w.reqStone != null) {
            Vec3 stone = Vec3.atCenterOf(w.reqStone);
            if (w.position().distanceToSqr(stone) < 5 * 5) { home(level, w, p); return; }
            if (p != null && p.level() == level && p.distanceToSqr(w) < 24 * 24) // she follows you, a little behind and above
                w.goToward(p.position().add(p.getLookAngle().multiply(-1.5, 0, -1.5)).add(0, 1.6, 0), p.distanceToSqr(w) > 36 ? 1.6 : 1.0);
        } else if (w.request.equals("lost") || w.request.equals("web")) {
            if (w.stuckAt == null && w.reqStone != null && w.position().distanceToSqr(Vec3.atCenterOf(w.reqStone)) > 10 * 10)
                w.goToward(Vec3.atCenterOf(w.reqStone).add(0, 1.5, 0), 0.8);
            if (w.stuckAt != null && now % 40 < 10) cubicdreams.fairycompanion.entity.FairyFx.particles(level, ParticleTypes.CLOUD, w.getX(), w.getY() + 0.3, w.getZ(), 1, 0.15, 0.1, 0.15, 0.005);
        }
    }

    /**
     * 1.0.0 (): a line of sparkles, seen only by the
     * player she asked, from them towards what to do next: the cobweb (from the stuck fairy), the keepsake on the ground or,
     * once you carry it, back to her, and the circle when you're walking a lost fairy home. Like the grave-watch trail.
 */
    static void trail(ServerLevel level, WildFairyEntity w, @Nullable ServerPlayer p) {
        if (p == null || p.level() != level || p.distanceToSqr(w) > 64 * 64) return;
        Vec3 to = null;
        if (w.stuckAt != null) to = Vec3.atCenterOf(w.stuckAt);
        else if (w.request.equals("web")) return; // the stuck one draws it
        else if (w.request.equals("home") && w.reqStone != null) to = Vec3.atCenterOf(w.reqStone);
        else if (w.request.equals("lost")) {
            boolean carrying = isKeepsakeFor(p.getMainHandItem(), w) || isKeepsakeFor(p.getOffhandItem(), w);
            for (int i = 0; !carrying && i < p.getInventory().getContainerSize(); i++) carrying = isKeepsakeFor(p.getInventory().getItem(i), w);
            if (carrying) to = w.position();
            else if (w.reqStone != null)
                for (ItemEntity e : level.getEntitiesOfClass(ItemEntity.class, new net.minecraft.world.phys.AABB(w.reqStone).inflate(32), e -> isKeepsakeFor(e.getItem(), w))) to = e.position();
        }
        if (to == null) return;
        double dist = p.position().distanceTo(to);
        if (dist < 3) return;
        Vec3 dir = to.subtract(p.position()).normalize();
        for (int i = 2; i <= Math.min(14, (int) dist); i++) {
            Vec3 q = p.position().add(dir.scale(i)).add(0, 0.6 + Math.sin((p.tickCount + i) * 0.4) * 0.15, 0);
            level.sendParticles(p, new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(0.75F, 1F, 0.6F), 0.9F), true, q.x, q.y, q.z, 1, 0.05, 0.05, 0.05, 0);
        }
    }

    /** Her keepsake, given back. */
    static void returned(WildFairyEntity w, ServerPlayer p, ItemStack held) {
        held.shrink(1);
        w.showItem(ItemStack.EMPTY);
        reward((ServerLevel) w.level(), w, p);
    }

    /** The cobweb is gone: the stuck fairy is free, and her friend thanks whoever she asked. */
    private static void freed(ServerLevel level, WildFairyEntity stuck) {
        stuck.stuckAt = null;
        cubicdreams.fairycompanion.entity.FairyFx.particles(level, ParticleTypes.HEART, stuck.getX(), stuck.getY() + 0.4, stuck.getZ(), 4, 0.2, 0.2, 0.2, 0);
        WildFairyEntity asker = null;
        if (stuck.reqStone != null)
            for (WildFairyEntity w : level.getEntitiesOfClass(WildFairyEntity.class, new net.minecraft.world.phys.AABB(stuck.reqStone).inflate(40),
                    w -> stuck.getUUID().equals(w.webFriend))) asker = w;
        ServerPlayer p = stuck.helper == null ? null : (level.getPlayerByUUID(stuck.helper) instanceof ServerPlayer sp0 ? sp0 : null);
        clear(stuck);
        if (asker != null && p != null) reward(level, asker, p);
        else if (asker != null) clear(asker);
    }

    private static void home(ServerLevel level, WildFairyEntity w, @Nullable ServerPlayer p) {
        BlockPos stone = w.reqStone;
        if (stone != null) w.setRole(WildFairyEntity.Role.CIRCLE, stone, null);
        if (p != null) reward(level, w, p);
        else clear(w);
    }

    private static void reward(ServerLevel level, WildFairyEntity w, ServerPlayer p) {
        BlockPos stone = w.reqStone;
        clear(w);
        p.displayClientMessage(FairyVoice.msg("message.cubicdreams_fairy_companion.help_thanks"), false);
        cubicdreams.fairycompanion.entity.FairyFx.particles(level, ParticleTypes.HEART, w.getX(), w.getY() + 0.4, w.getZ(), 6, 0.3, 0.3, 0.3, 0);
        level.playSound(null, w.blockPosition(), FairyCompanion.SOUND_HAPPY.get(), SoundSource.NEUTRAL, 0.8F, 1.4F);
        give(p, new ItemStack(FairyCompanion.FAIRY_TREAT.get()));
        give(p, new ItemStack(level.random.nextBoolean() ? Items.GLOWSTONE_DUST : Items.AMETHYST_SHARD, 2 + level.random.nextInt(3)));
        p.giveExperiencePoints(5 + level.random.nextInt(6));
        if (stone != null && level.getBlockEntity(stone) instanceof HeartStoneBlockEntity be) be.addStanding(p, HeartStoneBlockEntity.HELP_STANDING, false);
    }

    private static void give(ServerPlayer p, ItemStack s) { if (!p.getInventory().add(s)) p.drop(s, false); }

    /** Time's up: she gives up sadly; the keepsake on the ground and the cobweb go away; a lost newcomer flies off. */
    private static void timeOut(ServerLevel level, WildFairyEntity w, @Nullable ServerPlayer p) {
        String kind = w.request;
        if (p != null && w.stuckAt == null) p.displayClientMessage(FairyVoice.msg("message.cubicdreams_fairy_companion.help_gave_up"), false);
        if (kind.equals("lost") && w.reqStone != null)
            level.getEntitiesOfClass(ItemEntity.class, new net.minecraft.world.phys.AABB(w.reqStone).inflate(32), e -> isKeepsakeFor(e.getItem(), w)).forEach(ItemEntity::discard);
        if (w.stuckAt != null) { // she wriggles free by herself
            if (level.getBlockState(w.stuckAt).is(Blocks.COBWEB)) level.removeBlock(w.stuckAt, false);
            w.stuckAt = null;
        }
        w.showItem(ItemStack.EMPTY);
        clear(w);
        if (kind.equals("home")) w.zoomOff();
    }

    static void cancel(ServerLevel level, WildFairyEntity w) {
        if (w.webFriend != null && level.getEntity(w.webFriend) instanceof WildFairyEntity stuck
                && stuck.stuckAt != null) timeOut(level, stuck, null);
        timeOut(level, w, null);
    }

    private static void clear(WildFairyEntity w) {
        w.setGlowingTag(false);
        w.request = "";
        w.helper = null;
        w.webFriend = null;
        w.requestUntil = 0;
    }
}
