package cubicdreams.fairycompanion;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.slf4j.Logger;

import java.util.HashMap;
import java.util.Map;

/**
 * The optional play-test log (config {@code debug.log}, off by default). Lines go to the normal game log (logs/latest.log)
 * and start with {@code [FairyDebug]}, so they are easy to find. Players appear only as a short tag made from their id,
 * never by name. The same line from the same player is written at most once every 5 seconds, so it can't flood the log.
 */
public final class FairyLog {
    private static final Logger LOG = org.slf4j.LoggerFactory.getLogger("FairyDebug");
    private static final Map<String, Long> LAST = new HashMap<>();
    private static final long REPEAT_MS = 5000;

    private FairyLog() {}

    public static boolean on() {
        return Config.SPEC.isLoaded() && Config.DEBUG_LOG.get();
    }

    /** @param area a short topic: target, warn, hazard, fetch, spell, state, errand, treasure */
    public static void log(ServerPlayer p, String area, String msg, Object... args) {
        if (!on()) return;
        String text = args.length == 0 ? msg : String.format(java.util.Locale.ROOT, msg, args);
        String who = p == null ? "-" : "p" + Integer.toHexString(p.getUUID().hashCode() & 0xFFFF);
        String key = who + area + text;
        long now = System.currentTimeMillis();
        synchronized (LAST) {
            Long last = LAST.get(key);
            if (last != null && now - last < REPEAT_MS) return;
            if (LAST.size() > 2000) LAST.values().removeIf(t -> now - t > REPEAT_MS);
            LAST.put(key, now);
        }
        LOG.info("[FairyDebug] {} {}: {}", who, area, text);
    }

    /** "zombie@12,64,-30 d=4.2" */
    public static String at(Entity e, Entity from) {
        String type = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath();
        return String.format(java.util.Locale.ROOT, "%s@%d,%d,%d d=%.1f", type, e.getBlockX(), e.getBlockY(), e.getBlockZ(), from == null ? 0 : e.distanceTo(from));
    }
}
