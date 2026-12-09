package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.data.AlertColors;
import cubicdreams.fairycompanion.net.PrefsPayload;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Particles and colours per player (0.32.0, X5 and X6). The mod's particles go out through {@link #particles}, which sends
 * them to each player nearby (within 32 blocks, as the game does) with about a quarter as many for players who asked for
 * fewer. Trail dots use {@link #color} to show each player's own alert colours.
 */
public final class FairyFx {
    private FairyFx() {}

    private static final Map<UUID, PrefsPayload> PREFS = new HashMap<>();

    public static void set(ServerPlayer p, PrefsPayload prefs) { PREFS.put(p.getUUID(), prefs); }
    public static void forget(Player p) { PREFS.remove(p.getUUID()); }
    public static void forgetAll() { PREFS.clear(); }
    public static boolean fewer(Player p) { PrefsPayload q = PREFS.get(p.getUUID()); return q != null && q.fewerParticles(); }

    /** An alert colour as this player wants to see it. */
    public static int color(Player p, int rgb) {
        PrefsPayload q = PREFS.get(p.getUUID());
        if (q == null) return rgb;
        AlertColors.Palette[] all = AlertColors.Palette.values();
        return AlertColors.map(rgb, all[Math.floorMod(q.palette(), all.length)], new int[]{q.monster(), q.hazard(), q.find()});
    }

    /** How many of {@code count} particles this player gets (0 stays 0: a single particle with a set direction). */
    public static int count(Player p, int count) { return count <= 1 || !fewer(p) ? count : Math.max(1, (count + 2) / 4); }

    /** Like {@code ServerLevel.sendParticles} for everyone nearby, but with each player's own amount. Returns how many were sent. */
    public static <T extends ParticleOptions> int particles(ServerLevel level, T type, double x, double y, double z, int count, double dx, double dy, double dz, double speed) {
        if (PREFS.isEmpty()) return level.sendParticles(type, x, y, z, count, dx, dy, dz, speed);
        int sent = 0;
        for (ServerPlayer p : level.players()) {
            int n = count(p, count);
            if (count == 0) n = 0;
            else if (fewer(p) && count == 1 && level.random.nextInt(4) != 0) continue; // a lone particle: one time in four
            if (level.sendParticles(p, type, false, x, y, z, n, dx, dy, dz, speed)) sent++;
        }
        return sent;
    }

    /** Coloured dust in one of the alert colours: each player nearby sees it in their own colour set, and their own amount. */
    public static void alertDust(ServerLevel level, int rgb, float size, double x, double y, double z, int count, double dx, double dy, double dz) {
        for (ServerPlayer p : level.players()) {
            int c = color(p, rgb);
            particles(level, p, new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(((c >> 16) & 255) / 255F, ((c >> 8) & 255) / 255F, (c & 255) / 255F), size),
                    false, x, y, z, count, dx, dy, dz, 0);
        }
    }

    /** Like {@code ServerLevel.sendParticles(player, …)}: one player, their own amount. */
    public static <T extends ParticleOptions> boolean particles(ServerLevel level, ServerPlayer p, T type, boolean force, double x, double y, double z, int count, double dx, double dy, double dz, double speed) {
        if (fewer(p) && count == 1 && level.random.nextInt(4) != 0) return false;
        return level.sendParticles(p, type, force, x, y, z, count == 0 ? 0 : count(p, count), dx, dy, dz, speed);
    }
}
