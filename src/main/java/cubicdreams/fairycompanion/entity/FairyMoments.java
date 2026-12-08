package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.FairyData;
import cubicdreams.fairycompanion.data.FairyProfile;
import cubicdreams.fairycompanion.data.FairyTree;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.entity.player.AdvancementEvent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Moments she comments on (0.29.0): advancements (V6) and the first sight of a boss, the Swarm arriving, after Rekindle,
 * morning, coming home after a long trip and you standing still for 5 minutes (V7). Lines are chatter pools (see
 * {@link FairyChatter}), with the subject as %7$s. Says nothing when chatter is OFF.
 */
public final class FairyMoments {
    private FairyMoments() {}

    public static final String SEEN = "bosses_seen";
    public static int STILL_TICKS = 6000;       // 5 minutes (tests shorten it)
    public static int TRIP_TICKS = 12000;       // a long trip: 10 minutes away (tests shorten it)
    static final int TRIP_DISTANCE = 256;       // and at least this far from the house (or another dimension)
    static final int HOME_DISTANCE = 24;
    static final int ADV_GAP = 600;             // 30 s between two advancement cheers
    static final int BOSS_RANGE = 32;

    private static final class State {
        long lastMorningDay = -1;
        Vec3 stillAt; long stillSince; boolean stillSaid;
        long awaySince = -1; boolean farAway;
        long nextAdv;
        UUID rekindler; long rekindleAt = -1;
    }
    private static final Map<UUID, State> STATES = new HashMap<>();
    private static State state(ServerPlayer p) { return STATES.computeIfAbsent(p.getUUID(), k -> new State()); }

    /** A fairy out who may speak now, even in a fight: chatter learned, not sulking, stopped or hiding. */
    @Nullable
    static FairyEntity speaker(ServerPlayer p, @Nullable UUID prefer) {
        FairyData d = p.getData(FairyCompanion.FAIRY_DATA);
        List<FairyEntity> l = new ArrayList<>();
        for (FairyEntity f : FairyManager.all(p)) {
            FairyProfile q = d.profile(f.getProfileId());
            if (q == null || !q.has(FairyTree.Ability.CHATTER) || f.isSulking() || f.isStopped() || FairyFocus.hiding(q)) continue;
            if (f.getProfileId().equals(prefer)) return f;
            l.add(f);
        }
        return l.isEmpty() ? null : l.get(p.getRandom().nextInt(l.size()));
    }

    /** Says a line from {@code pool} (her trait's version when it has one). */
    public static boolean say(ServerPlayer p, @Nullable FairyEntity f, String pool, @Nullable Component subject) {
        if (!FairyChatter.important() || FairyChatter.size(pool) == 0) return false;
        if (f == null) f = speaker(p, null);
        if (f == null) return false;
        return FairyChatter.say(p, f, pool, FairyChatter.args(p, f, null, null, null, subject));
    }

    // ------------------------------------------------------------------ hooks

    public static void swarm(ServerPlayer p, FairyEntity f) { say(p, speaker(p, f.getProfileId()), "swarm", null); }

    /** After Rekindle: the fairy who brought you back says something once you've had a few seconds. */
    public static void rekindled(ServerPlayer p, FairyEntity f) {
        State s = state(p);
        s.rekindler = f.getProfileId();
        s.rekindleAt = p.serverLevel().getGameTime() + 100;
    }

    // ------------------------------------------------------------------ once a second

    public static void tickSecond(ServerPlayer p) {
        State s = state(p);
        long now = p.serverLevel().getGameTime();
        if (s.rekindleAt >= 0 && now >= s.rekindleAt) {
            s.rekindleAt = -1;
            FairyEntity f = FairyManager.entityOf(p, s.rekindler);
            if (f != null) say(p, f, "rekindle", null);
        }
        if (FairyManager.all(p).isEmpty()) return;
        bossCheck(p);
        morning(p, s);
        home(p, s, now);
        still(p, s, now);
    }

    /** The first time each fairy out sees a kind of boss (tag c:bosses) within 32 blocks. */
    static void bossCheck(ServerPlayer p) {
        List<LivingEntity> bosses = p.serverLevel().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(BOSS_RANGE),
                e -> e.isAlive() && e.getType().is(Tags.EntityTypes.BOSSES));
        if (bosses.isEmpty()) return;
        for (LivingEntity b : bosses) if (seeBoss(p, b)) return;
    }

    /** True if one of the fairies out had never seen this kind of boss (and one of them says so). */
    public static boolean seeBoss(ServerPlayer p, LivingEntity b) {
        FairyData d = p.getData(FairyCompanion.FAIRY_DATA);
        {
            String id = BuiltInRegistries.ENTITY_TYPE.getKey(b.getType()).toString();
            FairyEntity speaker = null;
            for (FairyEntity f : FairyManager.all(p)) {
                FairyProfile q = d.profile(f.getProfileId());
                if (q == null) continue;
                Set<String> seen = new HashSet<>(Arrays.asList(q.extra(SEEN).split(",")));
                if (seen.contains(id)) continue;
                if (speaker == null) speaker = f;
                seen.remove("");
                seen.add(id);
                String v = String.join(",", seen);
                FairyManager.updateFairy(p, q.id(), x -> x.withExtra(SEEN, v));
            }
            if (speaker == null) return false;
            say(p, speaker(p, speaker.getProfileId()), "boss_first", b.getType().getDescription());
            return true;
        }
    }

    /** Once per in-game day, early in the morning, in the Overworld. */
    static void morning(ServerPlayer p, State s) {
        Level level = p.level();
        if (level.dimension() != Level.OVERWORLD) return;
        long dayTime = level.getDayTime();
        long day = dayTime / 24000, t = dayTime % 24000;
        if (t >= 1200 || day == s.lastMorningDay) return;
        s.lastMorningDay = day;
        if (FairyChatter.busy(p)) return;
        say(p, null, "morning", null);
    }

    /** Away from the fairy house for 10 minutes and far off (or in another dimension), then back within 24 blocks. */
    static void home(ServerPlayer p, State s, long now) {
        List<GlobalPos> houses = FairyHouse.houses(p);
        if (houses.isEmpty()) { s.awaySince = -1; s.farAway = false; return; }
        double best = Double.MAX_VALUE;
        for (GlobalPos g : houses)
            if (g.dimension() == p.level().dimension()) best = Math.min(best, g.pos().distToCenterSqr(p.position()));
        if (best <= HOME_DISTANCE * HOME_DISTANCE) {
            if (s.awaySince >= 0 && s.farAway && now - s.awaySince >= TRIP_TICKS && !FairyChatter.busy(p)) say(p, null, "home", null);
            s.awaySince = -1; s.farAway = false;
            return;
        }
        if (s.awaySince < 0) s.awaySince = now;
        if (best > TRIP_DISTANCE * TRIP_DISTANCE) s.farAway = true;
    }

    /** You haven't moved for 5 minutes: once, until you move again. */
    static void still(ServerPlayer p, State s, long now) {
        Vec3 at = p.position();
        if (s.stillAt == null || s.stillAt.distanceToSqr(at) > 0.25 || p.isSleeping()) { s.stillAt = at; s.stillSince = now; s.stillSaid = false; return; }
        if (s.stillSaid || now - s.stillSince < STILL_TICKS) return;
        s.stillSaid = true;
        if (!FairyChatter.busy(p)) say(p, null, "still", null);
    }

    // ------------------------------------------------------------------ advancements (V6)

    /** Vanilla advancements have their own line (two times in three); any other one that shows in chat gets a cheer naming it. */
    public static void advancement(ServerPlayer p, AdvancementHolder a) {
        var display = a.value().display().orElse(null);
        if (display == null || a.value().parent().isEmpty() || display.isHidden() && !display.shouldAnnounceChat()) return;
        State s = state(p);
        long now = p.serverLevel().getGameTime();
        if (now < s.nextAdv) return;
        String own = "adv_" + a.id().getPath().replace('/', '_');
        boolean vanilla = a.id().getNamespace().equals("minecraft") && FairyChatter.size(own) > 0;
        if (!vanilla && !display.shouldAnnounceChat()) return;
        String pool = vanilla && p.getRandom().nextInt(3) < 2 ? own : "adv_any";
        if (say(p, null, pool, display.getTitle())) s.nextAdv = now + ADV_GAP;
    }

    public static void registerEvents(IEventBus bus) {
        bus.addListener((AdvancementEvent.AdvancementEarnEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer sp) advancement(sp, e.getAdvancement());
        });
    }

    public static void forget(ServerPlayer p) { STATES.remove(p.getUUID()); }
    public static void forgetAll() { STATES.clear(); }
}
