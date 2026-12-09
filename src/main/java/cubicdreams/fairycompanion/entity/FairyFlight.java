package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.Config;
import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.FairyData;
import cubicdreams.fairycompanion.data.FairyProfile;
import cubicdreams.fairycompanion.data.FairyTree;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Flying with an elytra (0.31.0, T3). Your fairies fly in a V behind you ({@link #slot}), and with Hazards 2 one of them
 * gives you a small push once a minute when you're gliding slowly.
 */
public final class FairyFlight {
    private FairyFlight() {}

    /** Below this speed (blocks per tick) a glide counts as slow. */
    public static final double SLOW = 0.9, PUSH = 0.9;
    public static final long COOLDOWN = 1200;

    /** Where fairy number {@code k} of those out flies: rows of two, each row 1.6 blocks further back and wider. */
    @Nullable
    public static Vec3 slot(ServerPlayer p, FairyEntity f) {
        if (!Config.ELYTRA_FORMATION.get() || !p.isFallFlying()) return null;
        List<FairyEntity> out = FairyManager.all(p);
        int k = out.indexOf(f);
        if (k < 0) return null;
        Vec3 look = p.getLookAngle().multiply(1, 0, 1);
        look = look.lengthSqr() < 1.0E-4 ? new Vec3(0, 0, 1) : look.normalize();
        Vec3 right = new Vec3(-look.z, 0, look.x);
        int row = k / 2 + 1, side = k % 2 == 0 ? 1 : -1;
        return p.position().add(0, 0.9, 0).subtract(look.scale(1.6 * row)).add(right.scale(side * 1.3 * row));
    }

    /** Once a second for every player: the push, when it's due. */
    public static void tickSecond(ServerPlayer p) {
        if (!Config.ELYTRA_BOOST.get() || !p.isFallFlying()) return;
        FairyData d = p.getData(FairyCompanion.FAIRY_DATA);
        long now = p.server.overworld().getGameTime();
        FairyEntity helper = null;
        FairyProfile prof = null;
        for (FairyEntity f : FairyManager.all(p)) {
            FairyProfile q = d.profile(f.getProfileId());
            if (q == null || q.tier(FairyTree.Branch.HAZARDS) < 2 || f.isStopped() || !q.ready("boost", now)) continue;
            helper = f; prof = q; break;
        }
        if (helper == null || p.getDeltaMovement().length() >= SLOW) return;
        boost(p, helper, prof, now);
    }

    /** The push: along where you look, a bit up; sparkles and her "wee!". */
    public static void boost(ServerPlayer p, FairyEntity f, FairyProfile q, long now) {
        FairyManager.updateFairy(p, q.id(), x -> x.withTimer("boost", now + COOLDOWN));
        Vec3 look = p.getLookAngle();
        p.setDeltaMovement(p.getDeltaMovement().add(look.x * PUSH, look.y * PUSH + 0.15, look.z * PUSH));
        p.hurtMarked = true; // sends the new motion to the client
        cubicdreams.fairycompanion.entity.FairyFx.particles(p.serverLevel(), ParticleTypes.END_ROD, p.getX(), p.getY() + 0.5, p.getZ(), 14, 0.4, 0.3, 0.4, 0.08);
        p.serverLevel().playSound(null, f.getX(), f.getY(), f.getZ(), FairyCompanion.SOUND_WEE.get(), SoundSource.NEUTRAL, 0.7F, 1.4F);
    }
}
