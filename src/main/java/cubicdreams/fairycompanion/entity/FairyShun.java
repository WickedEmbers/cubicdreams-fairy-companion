package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.Config;
import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.block.HeartStoneBlockEntity;
import cubicdreams.fairycompanion.item.FairyJarItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Breaking a natural fairy circle's heart stone (0.28.0; 0.38.0 review). For one minute a swarm of wild fairies follows
 * you wherever you go (no distance limit, no health floor: see {@link FairyCircleWrath#sting}); then for wild.shunLength
 * (30 minutes) no fairy befriends you, every fairy in a jar you carry pops out and leaves, wild fairies play many more tricks
 * on you, your own fairies berate you now and then, and every fairy circle repels you the way it repels monsters. Getting
 * into a circle anyway makes it hostile and resets the timer; every further crime against the fairies adds 30 minutes, up to
 * wild.shunMostMinutes (2 hours). Your own fairies lose {@link #HAPPINESS_LOSS} happiness for each crime.
 * The time is kept with the player (it survives logging out and dying).
 */
public final class FairyShun {
    private FairyShun() {}

    private static final String KEY = "cubicdreams_fairy_companion_shunned";
    /** The one minute the fairies fight you, per player (game time). Not saved: logging out ends it. */
    private static final Map<UUID, Long> HOSTILE = new HashMap<>();
    public static final int HOSTILE_TICKS = 1200;
    /** 0.38.0 (): what each crime costs your own fairies (was 25). */
    public static int HAPPINESS_LOSS = 40;
    /** About how often (seconds) one of your fairies tells you off while you're shunned. */
    public static int BERATE_SECONDS = 240;

    /** Until when (game time) no fairy befriends this player. */
    public static long until(Player p) { return p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getLong(KEY); }

    public static boolean shunned(Player p) { return until(p) > p.level().getGameTime(); }

    public static boolean hostile(Player p) { return HOSTILE.getOrDefault(p.getUUID(), 0L) > p.level().getGameTime(); }

    /** You broke the natural heart stone at {@code at}. */
    public static void broke(ServerPlayer p, ServerLevel level, BlockPos at) {
        long now = level.getGameTime();
        CompoundTag keep = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        keep.putLong(KEY, now + Config.SHUN_MINUTES.get() * 1200L);
        p.getPersistentData().put(Player.PERSISTED_NBT_TAG, keep);

        HOSTILE.put(p.getUUID(), now + HOSTILE_TICKS);
        showEffects(p);
        // its residents leave the circle for good (and join in)
        for (WildFairyEntity w : level.getEntitiesOfClass(WildFairyEntity.class, new AABB(at).inflate(32),
                w -> w.getRole() == WildFairyEntity.Role.CIRCLE && at.equals(w.getHome())))
            w.leaveCircle();
        // every fairy in a jar you carry pops out and leaves
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (s.is(FairyCompanion.FAIRY_JAR.get())) FairyJarItem.escape(level, p, s);
        }
        // your own fairies take it hard
        for (FairyEntity f : FairyManager.all(p)) {
            FairyManager.updateFairy(p, f.getProfileId(), x -> x.withHappiness(Math.max(0, x.happiness() - HAPPINESS_LOSS)));
            f.playSound(FairyCompanion.SOUND_SAD.get(), 0.8F, 1.1F);
            FairyChatter.sayNow(p, f, "circle_broken");
        }
        level.playSound(null, at, FairyCompanion.SOUND_SAD.get(), SoundSource.NEUTRAL, 1.0F, 0.7F);
        cubicdreams.fairycompanion.entity.FairyFx.particles(level, ParticleTypes.ANGRY_VILLAGER, at.getX() + 0.5, at.getY() + 1.5, at.getZ() + 0.5, 12, 2, 0.8, 2, 0);
        p.displayClientMessage(WildFairyEntity.line(p.getRandom(), "shunned"), true);
    }

    private static void setUntil(Player p, long until) {
        CompoundTag keep = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        keep.putLong(KEY, until);
        p.getPersistentData().put(Player.PERSISTED_NBT_TAG, keep);
    }

    /**
     * 0.38.0 (review): another crime against the fairies while shunned (a heart stone or ring piece broken, a circle
     * fairy caught after the warning, a circle made hostile): 30 more minutes, up to wild.shunMostMinutes from now, and your
     * own fairies lose heart again. Nothing happens if you aren't shunned.
 */
    public static void crime(ServerPlayer p, ServerLevel level) {
        if (!shunned(p)) return;
        long now = level.getGameTime(), most = now + Config.SHUN_MAX_MINUTES.get() * 1200L;
        setUntil(p, Math.min(most, until(p) + Config.SHUN_MINUTES.get() * 1200L));
        showEffects(p);
        for (FairyEntity f : FairyManager.all(p)) {
            FairyManager.updateFairy(p, f.getProfileId(), x -> x.withHappiness(Math.max(0, x.happiness() - HAPPINESS_LOSS)));
            f.playSound(FairyCompanion.SOUND_SAD.get(), 0.8F, 1.1F);
        }
        p.displayClientMessage(WildFairyEntity.line(p.getRandom(), "shun_longer"), true);
    }

    /** Breaking into a circle while shunned: the timer starts again (never shorter than it was). */
    static void resetTimer(ServerPlayer p, ServerLevel level) {
        setUntil(p, Math.max(until(p), level.getGameTime() + Config.SHUN_MINUTES.get() * 1200L));
        showEffects(p);
    }

    /** How many tricks a shunned player gets from wild fairies compared with anyone else. */
    public static int TRICK_BOOST = 10;

    /**
     * Once a second for every player: during the hostile minute, up to three wild fairies within 32 blocks dart at you and
     * zap, poke or push you, about a heart a second in all, never below one heart. While shunned, circles push you out.
 */
    public static void tickSecond(ServerPlayer p) {
        if (!shunned(p)) { HOSTILE.remove(p.getUUID()); clearEffects(p); return; }
        showEffects(p); // 0.33.0: the icons follow the state (back after milk, death or logging in)
        if (p.isCreative() || p.isSpectator()) { HOSTILE.remove(p.getUUID()); return; }
        ServerLevel level = p.serverLevel();
        HeartStoneBlockEntity c = HeartStoneBlockEntity.circleNear(level, p.blockPosition());
        if (c != null) {
            // 0.38.0: got in anyway (a pearl, an elytra, a push)? Hostile, and the timer starts again
            double r = c.radius();
            if (r > 0 && !c.angry() && p.position().distanceToSqr(Vec3.atCenterOf(c.getBlockPos())) < r * r * 0.36) {
                FairyCircleWrath.hostile(level, c, p);
                resetTimer(p, level);
            } else c.pushOut(p);
        }
        // 0.38.0: your own fairies tell you off now and then
        if (p.getRandom().nextInt(BERATE_SECONDS) == 0) {
            List<FairyEntity> mine = FairyManager.all(p);
            if (!mine.isEmpty()) FairyChatter.sayNow(p, mine.get(p.getRandom().nextInt(mine.size())), "shun_berate");
        }
        if (!hostile(p)) return;
        // 0.38.0 (review): the swarm follows you for the whole minute, wherever you run
        List<WildFairyEntity> near = level.getEntitiesOfClass(WildFairyEntity.class, p.getBoundingBox().inflate(48),
                w -> w.isAlive() && w.isFree() && w.getFriend() == null);
        near.sort(Comparator.comparingDouble(w -> w.distanceToSqr(p)));
        FairyCircleWrath.sting(level, p, near.subList(0, Math.min(8, near.size())));
    }

    /**
     * 0.33.0: the two status icons with their countdowns, Fairy Wrath (the hostile minute) and Shunned by Fairies. Put on
     * again whenever they are missing or more than 2 s off.
 */
    static void showEffects(ServerPlayer p) {
        long now = p.level().getGameTime();
        show(p, cubicdreams.fairycompanion.effect.FairyEffects.SHUNNED, (int) (until(p) - now));
        show(p, cubicdreams.fairycompanion.effect.FairyEffects.FAIRY_WRATH, hostile(p) ? (int) (HOSTILE.get(p.getUUID()) - now) : 0);
    }

    private static void show(ServerPlayer p, net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> e, int ticks) {
        var have = p.getEffect(e);
        if (ticks <= 0) { if (have != null) p.removeEffect(e); return; }
        if (have != null && Math.abs(have.getDuration() - ticks) <= 40) return;
        if (have != null) p.removeEffect(e);
        p.addEffect(new net.minecraft.world.effect.MobEffectInstance(e, ticks, 0, false, false, true));
    }

    static void clearEffects(ServerPlayer p) {
        if (p.hasEffect(cubicdreams.fairycompanion.effect.FairyEffects.SHUNNED)) p.removeEffect(cubicdreams.fairycompanion.effect.FairyEffects.SHUNNED);
        if (p.hasEffect(cubicdreams.fairycompanion.effect.FairyEffects.FAIRY_WRATH)) p.removeEffect(cubicdreams.fairycompanion.effect.FairyEffects.FAIRY_WRATH);
    }

    public static void forget(ServerPlayer p) { HOSTILE.remove(p.getUUID()); }
    public static void forgetAll() { HOSTILE.clear(); }

    /** For tests and commands: end it now. */
    public static void clear(Player p) {
        CompoundTag keep = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        keep.remove(KEY);
        p.getPersistentData().put(Player.PERSISTED_NBT_TAG, keep);
        HOSTILE.remove(p.getUUID());
        if (p instanceof ServerPlayer sp) clearEffects(sp);
    }

    static Component[] none() { return new Component[6]; }
}
