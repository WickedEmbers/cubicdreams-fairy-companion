package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.Config;
import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.FairyData;
import cubicdreams.fairycompanion.data.FairyProfile;
import cubicdreams.fairycompanion.data.FairyProfile.Trait;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.List;
import java.util.UUID;

/**
 * Best friends and friendly rivals among your fairies (0.30.0, B4). Two fairies out together for {@link #FORM_MINUTES}
 * minutes become one or the other, by their traits (see {@link #rivals}); each fairy has at most one best friend and one
 * rival. Best friends fly a little loop together now and then and chat more (they're picked first for conversations);
 * rivals race each other to an item lying near you (they leave it for you) and tease each other. Text only, no new sounds.
 * Off with {@code bond.pals}.
 */
public final class FairyPals {
    private FairyPals() {}

    public static final String FRIEND = "best_friend", RIVAL = "rival", TOGETHER = "together.";
    public static int FORM_MINUTES = 60;
    /** Ticks between two pal moments per player: 4 to 8 minutes. */
    static final int GAP = 4800;

    /** Rival pairs: two Bold or two Cheeky fairies, Cheeky with Diligent, Bold with Dreamy. Everyone else gets along. */
    public static boolean rivals(Trait a, Trait b) {
        if (a == b) return a == Trait.BOLD || a == Trait.CHEEKY;
        return pair(a, b, Trait.CHEEKY, Trait.DILIGENT) || pair(a, b, Trait.BOLD, Trait.DREAMY);
    }

    private static boolean pair(Trait a, Trait b, Trait x, Trait y) { return a == x && b == y || a == y && b == x; }

    @Nullable
    public static UUID friend(FairyProfile q) { return id(q.extra(FRIEND)); }
    @Nullable
    public static UUID rival(FairyProfile q) { return id(q.extra(RIVAL)); }

    @Nullable
    private static UUID id(String s) { try { return s.isEmpty() ? null : UUID.fromString(s); } catch (IllegalArgumentException e) { return null; } }

    private static int together(FairyProfile q, UUID other) { try { return Integer.parseInt(q.extra(TOGETHER + other)); } catch (NumberFormatException e) { return 0; } }

    /** Once a minute: time together for every pair out, new friendships and rivalries, and now and then a pal moment. */
    static void helped(ServerPlayer p, UUID a, UUID b) {
        var d = p.getData(FairyCompanion.FAIRY_DATA);
        var q = d.profile(a);
        int minutes = together(q,b) + 5;
        FairyManager.updateFairy(p,a,x -> x.withExtra(TOGETHER+b,Integer.toString(minutes)));
        if (minutes >= FORM_MINUTES) form(p,p.getData(FairyCompanion.FAIRY_DATA).profile(a),d.profile(b));
    }

    public static void minute(ServerPlayer p) {
        if (!Config.PALS.get()) return;
        FairyData d = p.getData(FairyCompanion.FAIRY_DATA);
        List<FairyProfile> out = d.outProfiles();
        for (int i = 0; i < out.size(); i++)
            for (int j = i + 1; j < out.size(); j++) {
                UUID a = out.get(i).id(), b = out.get(j).id();
                FairyManager.updateFairy(p, a, x -> x.withExtra(TOGETHER + b, Integer.toString(together(x, b) + 1)));
                FairyManager.updateFairy(p, b, x -> x.withExtra(TOGETHER + a, Integer.toString(together(x, a) + 1)));
                FairyData now = p.getData(FairyCompanion.FAIRY_DATA);
                if (together(now.profile(a), b) >= FORM_MINUTES) form(p, now.profile(a), now.profile(b));
            }
        long t = p.serverLevel().getGameTime();
        if (out.size() >= 2 && t >= FairyBond.nextPal(p) && !FairyChatter.busy(p)) {
            FairyBond.nextPal(p, t + GAP + p.getRandom().nextInt(GAP));
            moment(p);
        }
    }

    /** Makes them best friends or rivals, if they aren't anything yet and both have room. @return "friend", "rival" or null. */
    @Nullable
    public static String form(ServerPlayer p, FairyProfile a, FairyProfile b) {
        if (a == null || b == null || b.id().equals(friend(a)) || b.id().equals(rival(a))) return null;
        boolean wantRival = rivals(a.traitEnum(), b.traitEnum());
        boolean friendRoom = friend(a) == null && friend(b) == null, rivalRoom = rival(a) == null && rival(b) == null;
        String kind = wantRival ? (rivalRoom ? RIVAL : friendRoom ? FRIEND : null) : (friendRoom ? FRIEND : rivalRoom ? RIVAL : null);
        if (kind == null) return null;
        FairyManager.updateFairy(p, a.id(), x -> x.withExtra(kind, b.id().toString()));
        FairyManager.updateFairy(p, b.id(), x -> x.withExtra(kind, a.id().toString()));
        FairyDiary.add(p, a.id(), kind, FairyManager.displayName(b.name()).getString());
        FairyDiary.add(p, b.id(), kind, FairyManager.displayName(a.name()).getString());
        FairyEntity fa = FairyManager.entityOf(p, a.id()), fb = FairyManager.entityOf(p, b.id());
        if (fa != null && fb != null) say(p, fa, fb, kind.equals(FRIEND) ? "pal_new_friend" : "pal_new_rival");
        return kind.equals(FRIEND) ? "friend" : "rival";
    }

    /** Her best friend (or rival) out with her, to talk to first. */
    @Nullable
    public static FairyEntity partner(ServerPlayer p, FairyEntity f, List<FairyEntity> talkers) {
        if (!Config.PALS.get()) return null;
        FairyProfile q = p.getData(FairyCompanion.FAIRY_DATA).profile(f.getProfileId());
        if (q == null) return null;
        UUID fr = friend(q), rv = rival(q);
        FairyEntity rivalOut = null;
        for (FairyEntity e : talkers) {
            if (e.getProfileId().equals(fr)) return e;
            if (e.getProfileId().equals(rv)) rivalOut = e;
        }
        return rivalOut;
    }

    /** A line about her pal (best friends: fond; rivals: teasing). @return whether she said one. */
    public static boolean palLine(ServerPlayer p, FairyEntity f, FairyEntity other) {
        FairyProfile q = p.getData(FairyCompanion.FAIRY_DATA).profile(f.getProfileId());
        if (q == null) return false;
        String pool = other.getProfileId().equals(friend(q)) ? "pal_friend" : other.getProfileId().equals(rival(q)) ? "pal_rival" : null;
        return pool != null && say(p, f, other, pool);
    }

    private static boolean say(ServerPlayer p, FairyEntity f, FairyEntity other, String pool) {
        return FairyBond.mayTalk(p, f) && FairyChatter.say(p, f, pool, FairyChatter.args(p, f, other, null, null, null));
    }

    // ------------------------------------------------------------------ moments

    /** One pal moment: best friends fly a loop together; rivals race to an item near you (or tease each other). */
    public static boolean moment(ServerPlayer p) {
        FairyData d = p.getData(FairyCompanion.FAIRY_DATA);
        for (FairyEntity f : FairyManager.all(p)) {
            FairyProfile q = d.profile(f.getProfileId());
            if (q == null || !f.canWork()) continue;
            FairyEntity fr = friend(q) == null ? null : FairyManager.entityOf(p, friend(q));
            if (fr != null && fr.canWork() && loop(p, f, fr)) return true;
            FairyEntity rv = rival(q) == null ? null : FairyManager.entityOf(p, rival(q));
            if (rv != null && rv.canWork() && (race(p, f, rv) || palLine(p, f, rv))) return true;
        }
        return false;
    }

    /** Best friends: an 8 s loop side by side above you, then one says something fond. */
    public static boolean loop(ServerPlayer p, FairyEntity a, FairyEntity b) {
        int len = 160;
        FairyEntity.Routine ra = loopRoutine(p, a, 0, len), rb = loopRoutine(p, b, Math.PI, len);
        if (!a.play(ra, len)) return false;
        if (!b.play(rb, len)) { a.endPlay(); return false; }
        palLine(p, a, b);
        return true;
    }

    private static FairyEntity.Routine loopRoutine(ServerPlayer p, FairyEntity f, double phase, int len) {
        return new FairyEntity.Routine() {
            @Override public Vec3 at(int t) {
                double ang = phase + t * 0.08;
                return p.position().add(Math.cos(ang) * 1.6, 2.4 + 0.2 * Math.sin(t * 0.2), Math.sin(ang) * 1.6);
            }
            @Override public void tick(int t) {
                if (t % 20 == 0 && f.level() instanceof ServerLevel sl) cubicdreams.fairycompanion.entity.FairyFx.particles(sl, ParticleTypes.HEART, f.getX(), f.getY() + 0.3, f.getZ(), 1, 0, 0, 0, 0);
            }
            @Override public double speed() { return 1.8; }
        };
    }

    /** The last race's winner (tests). */
    public static volatile UUID lastWinner;

    /** Rivals: both race to the nearest item lying within 8 blocks of you; the first one there gloats (the item stays for you). */
    public static boolean race(ServerPlayer p, FairyEntity a, FairyEntity b) {
        ItemEntity item = p.serverLevel().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(8), ItemEntity::isAlive)
                .stream().min(java.util.Comparator.comparingDouble(i -> i.distanceToSqr(p))).orElse(null);
        if (item == null) return false;
        FairyEntity[] winner = {null};
        // each aims just beside the item (they'd only bump into each other over the same spot)
        Vec3 side = item.position().subtract(p.position()).multiply(1, 0, 1);
        side = side.lengthSqr() < 1.0E-4 ? new Vec3(0.45, 0, 0) : new Vec3(-side.z, 0, side.x).normalize().scale(0.45);
        Vec3 at = item.position().add(0, 0.6, 0);
        FairyEntity.Routine ra = raceRoutine(item, at.add(side), a, b, winner), rb = raceRoutine(item, at.subtract(side), b, a, winner);
        if (!a.play(ra, 200)) return false;
        if (!b.play(rb, 200)) { a.endPlay(); return false; }
        return true;
    }

    private static FairyEntity.Routine raceRoutine(ItemEntity item, Vec3 spot, FairyEntity me, FairyEntity other, FairyEntity[] winner) {
        return new FairyEntity.Routine() {
            int after = -1;
            @Override public Vec3 at(int t) {
                if (!item.isAlive()) return null;
                if (winner[0] == null && me.position().distanceToSqr(spot) < 1.0) {
                    winner[0] = me;
                    lastWinner = me.getProfileId();
                    if (me.getOwner() != null) {
                        ServerPlayer p = me.getOwner();
                        me.jingle();
                        if (FairyBond.mayTalk(p, me)) FairyChatter.say(p, me, "pal_race_win", FairyChatter.args(p, me, other, null, null, null));
                    }
                }
                if (winner[0] != null) {
                    if (after < 0) after = t;
                    if (t - after > 30) return null; // a moment to gloat (or sulk), then back to you
                    return spot.add(0, winner[0] == me ? 0.6 : 0.2, 0);
                }
                return spot;
            }
            @Override public double speed() { return 2.2; }
        };
    }

    public static Component name(ServerPlayer p, @Nullable UUID id) {
        FairyProfile q = id == null ? null : p.getData(FairyCompanion.FAIRY_DATA).profile(id);
        return q == null ? Component.empty() : FairyManager.displayName(q.name());
    }
}
