package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.Config;
import cubicdreams.fairycompanion.data.FairyWorldData;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;

/** Absolute overworld game ticks. Only reservation, rescheduling and state changes dirty the save.
 * Selection and reservation both run on the server thread before the next player can tick. */
public final class AdventureClock {
    private AdventureClock() {}
    static final long MINUTE = 1200L;
    static long now(ServerPlayer p) { return p.server.overworld().getGameTime(); }
    /**
     * This player's saved schedule. The first call plans the first invitation and the first event at a random moment, so a
     * new player isn't asked at once. Keys: quest and event (next allowed roll), nextCheck, ended, mode, busyUntil,
     * again.<kind>, animal.<species>, history, visitor, nickname, name.<species>, builderRefill.
 */
    static CompoundTag data(ServerPlayer p) {
        var world = FairyWorldData.get(p.server);
        var root = world.adventures;
        String key = p.getUUID().toString();
        if (!root.contains(key)) {
            var tag = new CompoundTag();
            long now = now(p);
            tag.putLong("quest", now + between(p, Config.STORY_QUEST_MIN.get(), Config.STORY_QUEST_MAX.get()));
            tag.putLong("event", now + between(p, Config.STORY_EVENT_MIN.get(), Config.STORY_EVENT_MAX.get()));
            root.put(key, tag);
            world.setDirty();
        }
        return root.getCompound(key);
    }
    static void dirty(ServerPlayer p) { FairyWorldData.get(p.server).setDirty(); }
    /** A random time between two numbers of minutes, in ticks. If high is below low, low is used. */
    static long between(ServerPlayer p, int low, int high) {
        return low * MINUTE + p.getRandom().nextInt(1 + Math.max(0, high - low) * (int) MINUTE);
    }
    /** Sets a timer to this many ticks from now. A delay of 0 simply records "now". */
    static void delay(ServerPlayer p, String key, long ticks) {
        data(p).putLong(key, now(p) + ticks);
        dirty(p);
    }
    /** When this player's last story ended or was offered, or null if there was none yet. */
    static Long last(ServerPlayer p) {
        var d = data(p);
        return d.contains("ended") ? d.getLong("ended") : null;
    }
    static void ended(ServerPlayer p) { delay(p, "ended", 0); }
    static void afterQuest(ServerPlayer p) { delay(p, "quest", Config.STORY_QUEST_WAIT.get() * MINUTE); }
    static void afterEvent(ServerPlayer p) {
        delay(p, "event", between(p, Config.EVENT_MIN_MINUTES.get(), Config.EVENT_MAX_MINUTES.get()));
    }
    /** How often the player wants to be asked: normal, eager, quiet or busy. A timed "busy" wins until it runs out. */
    static String mode(ServerPlayer p) {
        var d = data(p);
        if (d.getLong("busyUntil") > now(p)) return "busy";
        String mode = d.getString("mode");
        return mode.isEmpty() ? "normal" : mode;
    }
    static boolean busy(ServerPlayer p) {
        return switch (mode(p)) { case "quiet", "busy" -> true; default -> false; };
    }
    /**
     * Whether this kind of story may start here: not too soon for this player, and not right next to another player's recent
     * story. Without the second check, friends playing together would all be asked the same thing at once.
 */
    public static boolean eligible(ServerPlayer p, String kind) {
        long t = now(p);
        if (data(p).getLong("again." + kind) > t) return false;
        // 0 switches the check for nearby players off
        int r = Config.STORY_RANGE.get();
        if (r == 0) return true;
        var records = FairyWorldData.get(p.server).adventures.getList("nearby", Tag.TAG_COMPOUND);
        for (int i = records.size()-1; i >= 0; --i) {
            var e = records.getCompound(i);
            if (!e.getString("dim").equals(p.level().dimension().location().toString())) continue;
            long wait = Config.STORY_STAGGER.get();
            // the same story nearby has to wait longer than a different one
            if (kind.equals(e.getString("kind"))) wait = Math.max(wait, Config.STORY_DUPLICATE.get());
            if (t - e.getLong("at") < wait * MINUTE
                    && p.blockPosition().distSqr(BlockPos.of(e.getLong("pos"))) <= (double)r*r) return false;
        }
        return true;
    }
    /** Reserve as the prompt appears. Even a declined visit shouldn't immediately appear next door. */
    public static void reserve(ServerPlayer p, String kind) {
        var world = FairyWorldData.get(p.server);
        var d = data(p);
        long t = now(p);
        var e = new CompoundTag();
        e.putString("kind", kind);
        e.putLong("at", t);
        e.putString("dim", p.level().dimension().location().toString());
        e.putLong("pos", p.blockPosition().asLong());
        var nearby = world.adventures.getList("nearby", Tag.TAG_COMPOUND);
        long keep = Math.max(Config.STORY_STAGGER.get(), Config.STORY_DUPLICATE.get()) * MINUTE;
        // Forget old entries here, so the saved list can't grow without end.
        nearby.removeIf(x -> t - ((CompoundTag)x).getLong("at") >= keep);
        nearby.add(e);
        world.adventures.put("nearby", nearby);
        var history = d.getList("history", Tag.TAG_COMPOUND);
        history.add(e.copy());
        while (history.size() > Config.STORY_HISTORY.get()) history.remove(0);
        d.put("history", history);
        delay(p, "again." + kind, Config.STORY_REPEAT.get() * MINUTE);
        ended(p);
    }
}
