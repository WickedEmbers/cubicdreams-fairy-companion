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
 * Breaking a natural fairy circle's heart stone (0.28.0). For one minute the wild fairies within 32 blocks turn on you
 * (about a heart a second in all, never below one heart); for wild.shunMinutes no fairy befriends you, every fairy in a jar
 * you carry pops out and leaves, and every fairy circle pushes you out. Your own fairies are hurt by it and say so.
 * The time is kept with the player (it survives logging out and dying).
 */
public final class FairyShun {
    private FairyShun() {}

    private static final String KEY = "cubicdreams_fairy_companion_shunned";
    /** The one minute the fairies fight you, per player (game time). Not saved: logging out ends it. */
    private static final Map<UUID, Long> HOSTILE = new HashMap<>();
    public static final int HOSTILE_TICKS = 1200;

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
            FairyManager.updateFairy(p, f.getProfileId(), x -> x.withHappiness(Math.max(0, x.happiness() - 25)));
            f.playSound(FairyCompanion.SOUND_SAD.get(), 0.8F, 1.1F);
            FairyChatter.sayNow(p, f, "circle_broken");
        }
        level.playSound(null, at, FairyCompanion.SOUND_SAD.get(), SoundSource.NEUTRAL, 1.0F, 0.7F);
        cubicdreams.fairycompanion.entity.FairyFx.particles(level, ParticleTypes.ANGRY_VILLAGER, at.getX() + 0.5, at.getY() + 1.5, at.getZ() + 0.5, 12, 2, 0.8, 2, 0);
        p.displayClientMessage(WildFairyEntity.line(p.getRandom(), "shunned"), true);
    }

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
        if (c != null) c.pushOut(p);
        if (!hostile(p)) return;
        List<WildFairyEntity> near = level.getEntitiesOfClass(WildFairyEntity.class, p.getBoundingBox().inflate(32),
                w -> w.isAlive() && w.isFree() && w.getFriend() == null);
        near.sort(Comparator.comparingDouble(w -> w.distanceToSqr(p)));
        int n = Math.min(3, near.size());
        if (n == 0) return;
        for (int i = 0; i < n; i++) near.get(i).dartTo(p.getEyePosition());
        WildFairyEntity w = near.get(0);
        if (w.distanceToSqr(p) > 6 * 6) return; // they have to get to you first
        float dmg = Math.min(2.0F, p.getHealth() - 2.0F); // never below one heart
        double x = p.getX(), y = p.getY() + 1.2, z = p.getZ();
        switch (p.getRandom().nextInt(3)) {
            case 0 -> {
                cubicdreams.fairycompanion.entity.FairyFx.particles(level, ParticleTypes.ELECTRIC_SPARK, x, y, z, 8, 0.2, 0.3, 0.2, 0.05);
                level.playSound(null, p.blockPosition(), FairyCompanion.SOUND_ZAP.get(), SoundSource.NEUTRAL, 0.7F, 1.7F);
            }
            case 1 -> cubicdreams.fairycompanion.entity.FairyFx.particles(level, ParticleTypes.CRIT, x, y, z, 6, 0.2, 0.2, 0.2, 0.1);
            default -> {
                Vec3 push = p.position().subtract(w.position()).multiply(1, 0, 1);
                if (push.lengthSqr() > 1.0E-4) { p.knockback(0.5, -push.x, -push.z); p.hurtMarked = true; }
            }
        }
        if (dmg > 0) p.hurt(level.damageSources().indirectMagic(w, w), dmg);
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
