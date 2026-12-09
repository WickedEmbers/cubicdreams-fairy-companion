package cubicdreams.fairycompanion.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Fairy-dust trails (0.24.0): while a fairy warns about a danger or shows a find, a line of dust in the alert
 * colour runs from you towards it every half second, so you can follow it. Only the owner sees the dust. Nothing is saved.
 * Also the direction words for warnings ("to your left", "behind you").
 */
public final class FairyTrails {
    private FairyTrails() {}

    private record Trail(@Nullable BlockPos block, int entity, int rgb, long until) {}

    private static final Map<UUID, List<Trail>> TRAILS = new HashMap<>();

    /** A trail to a block for {@code ticks}. A new trail to the same spot replaces the old one. */
    public static void toBlock(ServerPlayer p, BlockPos at, int rgb, int ticks) {
        add(p, new Trail(at.immutable(), -1, rgb, p.serverLevel().getGameTime() + ticks));
    }

    /** A trail to an entity (it follows a moving monster) for {@code ticks}. */
    public static void toEntity(ServerPlayer p, Entity e, int rgb, int ticks) {
        add(p, new Trail(null, e.getId(), rgb, p.serverLevel().getGameTime() + ticks));
    }

    private static void add(ServerPlayer p, Trail t) {
        List<Trail> l = TRAILS.computeIfAbsent(p.getUUID(), k -> new ArrayList<>());
        l.removeIf(o -> t.block != null ? t.block.equals(o.block) : o.entity == t.entity);
        l.add(t);
        while (l.size() > 4) l.remove(0);
    }

    /** Ends the trail to this block (the danger is gone). */
    public static void stop(ServerPlayer p, BlockPos at) {
        List<Trail> l = TRAILS.get(p.getUUID());
        if (l != null) l.removeIf(o -> at.equals(o.block));
    }

    /** Every 10 ticks per player: draws each trail as dust from just in front of you towards its end, up to 24 blocks. */
    public static void tick(ServerPlayer p) {
        List<Trail> l = TRAILS.get(p.getUUID());
        if (l == null) return;
        long now = p.serverLevel().getGameTime();
        l.removeIf(t -> now > t.until || t.block == null && !(p.level().getEntity(t.entity) instanceof Entity e && e.isAlive()));
        if (l.isEmpty()) { TRAILS.remove(p.getUUID()); return; }
        for (Trail t : l) {
            Vec3 to = t.block != null ? Vec3.atCenterOf(t.block) : p.level().getEntity(t.entity).position().add(0, 0.8, 0);
            Vec3 from = p.position().add(0, 1.0, 0);
            Vec3 d = to.subtract(from);
            double len = Math.min(d.length(), 24);
            if (len < 1.2) continue;
            Vec3 dir = d.normalize();
            int rgb = FairyFx.color(p, t.rgb); // in this player's own alert colours (X5)
            Vector3f c = new Vector3f(((rgb >> 16) & 255) / 255F, ((rgb >> 8) & 255) / 255F, (rgb & 255) / 255F);
            DustParticleOptions dust = new DustParticleOptions(c, 0.6F);
            double phase = (now / 10 % 2) * 0.3; // the dots shift a little each time, so the trail seems to flow
            double gap = FairyFx.fewer(p) ? 1.2 : 0.6; // fewer particles: dots twice as far apart, the trail still shows the way (X6)
            for (double s = 0.8 + phase; s < len - 0.4; s += gap) {
                Vec3 q = from.add(dir.scale(s));
                p.serverLevel().sendParticles(p, dust, true, q.x, q.y, q.z, 1, 0.03, 0.03, 0.03, 0);
            }
        }
    }

    /** Where something is, seen from you: ahead, behind you, to your left or right, below or above you. */
    public static Component where(ServerPlayer p, Vec3 at) {
        Vec3 to = at.subtract(p.getEyePosition());
        double flat = Math.sqrt(to.x * to.x + to.z * to.z);
        if (to.y < -2.5 && -to.y > flat * 1.5) return Component.translatable("message.cubicdreams_fairy_companion.dir.below");
        if (to.y > 2.5 && to.y > flat * 1.5) return Component.translatable("message.cubicdreams_fairy_companion.dir.above");
        Vec3 look = p.getLookAngle().multiply(1, 0, 1);
        if (flat < 1.0E-3 || look.lengthSqr() < 1.0E-6) return Component.translatable("message.cubicdreams_fairy_companion.dir.near");
        look = look.normalize();
        Vec3 h = new Vec3(to.x / flat, 0, to.z / flat);
        double ahead = look.dot(h), right = look.x * h.z - look.z * h.x; // y of the cross product look × h: positive = to the right
        if (ahead > 0.7) return Component.translatable("message.cubicdreams_fairy_companion.dir.ahead");
        if (ahead < -0.5) return Component.translatable("message.cubicdreams_fairy_companion.dir.behind");
        return Component.translatable(right > 0 ? "message.cubicdreams_fairy_companion.dir.right" : "message.cubicdreams_fairy_companion.dir.left");
    }

    /** Ends the trail to this entity (you've seen it, or she let go). */
    public static void stopEntity(ServerPlayer p, Entity e) {
        List<Trail> l = TRAILS.get(p.getUUID());
        if (l != null) l.removeIf(o -> o.block == null && o.entity == e.getId());
    }

    public static void forget(ServerPlayer p)
 { TRAILS.remove(p.getUUID()); }
    public static void forgetAll() { TRAILS.clear(); }
}
