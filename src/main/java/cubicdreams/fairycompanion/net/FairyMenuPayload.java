package cubicdreams.fairycompanion.net;

import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.FairyData;
import cubicdreams.fairycompanion.data.FairyProfile;
import cubicdreams.fairycompanion.data.FairyTree;
import cubicdreams.fairycompanion.entity.FairyEntity;
import cubicdreams.fairycompanion.entity.FairyManager;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;

/**
 * Server to owner: a snapshot of the leading fairy for the menu. {@code open} opens the menu; otherwise an open menu just
 * refreshes (after a change made in it). Everything the menu shows comes from here, so the client never guesses.
 *
 * @param tiers     learned tier per branch, in {@link FairyTree.Branch} order
 * @param known     abilities the fairy has learned (keys)
 * @param disabled  learned abilities switched off (keys)
 * @param xpToNext  fairy XP until the next point, -1 when all are earned
 * @param staying   whether it's in lantern mode (staying put)
 * @param ringWait  minutes until the Fairy ring is ready (0 ready, -1 no fairy out knows it)
 * @param focus     the shown fairy's Focus: "", "on" or "forced"
 * @param style     the shown fairy's fighting style key
 * @param resetWait minutes until the shown fairy's tree can be reset again (0 = now)
 * @param bigJobWait minutes until a Big job is ready (0 ready, -1 no fairy out knows it)
 * @param explorerOut the best Explorer tier among the fairies out (Find tab and Fairy ring use the best one)
 * @param enemy     the shown fairy's nemesis, as the entity type's translation key ("" if none yet)
 * @param courage   0.36.0: her courage against it, stage * 1,000,000 + points * 1,000 + points for the next stage (0 when Seasoned); see {@link #courage}
 * @param favourite the shown fairy's favourite item id (0.27.0; "" when favourites are off)
 * @param bond      0.30.0: tab-separated days together, favourite place key, favourite time key, gross mob's translation key,
 *                  best friend's name, rival's name, diary entries ("" parts when switched off or none yet)
 * @param pouch     0.33.0: her snack pouch, "id*count" per slot, tab-separated ("" when empty)
 */
public record FairyMenuPayload(boolean open, String name, int color, String trait, List<Integer> tiers, int points, int earned,
                               int xp, int xpToNext, float sparkle, float maxSparkle, int happiness,
                               List<String> known, List<String> disabled, boolean light, boolean staying, boolean out,
                               List<String> marks, boolean hasBed, boolean hasDeath, boolean wayfinder, String guiding,
                               List<String> ignore, List<String> pets, int ringWait, List<String> roster, String viewing,
                               String focus, String style, int resetWait, int bigJobWait, int explorerOut, String enemy, int courage, String favourite, String bond, String pouch, String house) implements CustomPacketPayload {
    /**
     * One roster line: id, name, colour, trait, points learned, points earned, status, happiness. Status: F first out,
     * O out, R resting at home, A away (resting after a sacrifice or on a trip), H hiding in her bottle.
 */
    public static String rosterLine(FairyProfile f, String status) {
        return f.id() + "\t" + f.name() + "\t" + f.color() + "\t" + f.trait() + "\t" + f.spentPoints() + "\t" + f.earnedPoints() + "\t" + status + "\t" + f.happiness();
    }

    /** A translatable label goes as "#key" so the client shows it in its own language; a mark name goes as is. */
    private static String guideLabel(net.minecraft.network.chat.Component c) {
        return c.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t ? "#" + t.getKey() : c.getString();
    }

    /** 1.3.0: your fairy house in this dimension as "x y z", or "". */
    private static String houseLine(ServerPlayer p) {
        var g = cubicdreams.fairycompanion.entity.FairyPlaces.resolve(p, "house");
        return g == null ? "" : g.pos().getX() + " " + g.pos().getY() + " " + g.pos().getZ();
    }

    /** One mark as sent: name, a tab, "x y z", a tab, the dimension id. */
    public static String markLine(String name, net.minecraft.core.GlobalPos gp) {
        return name + "\t" + gp.pos().getX() + " " + gp.pos().getY() + " " + gp.pos().getZ() + "\t" + gp.dimension().location();
    }

    public static final Type<FairyMenuPayload> TYPE = new Type<>(FairyCompanion.id("menu"));
    public static final StreamCodec<FriendlyByteBuf, FairyMenuPayload> CODEC = StreamCodec.of((buf, p) -> {
        buf.writeBoolean(p.open);
        buf.writeUtf(p.name, 64);
        buf.writeInt(p.color);
        buf.writeUtf(p.trait, 32);
        buf.writeCollection(p.tiers, FriendlyByteBuf::writeVarInt);
        buf.writeVarInt(p.points);
        buf.writeVarInt(p.earned);
        buf.writeVarInt(p.xp);
        buf.writeVarInt(p.xpToNext);
        buf.writeFloat(p.sparkle);
        buf.writeFloat(p.maxSparkle);
        buf.writeVarInt(p.happiness);
        buf.writeCollection(p.known, (b, s) -> b.writeUtf(s, 64));
        buf.writeCollection(p.disabled, (b, s) -> b.writeUtf(s, 64));
        buf.writeBoolean(p.light);
        buf.writeBoolean(p.staying);
        buf.writeBoolean(p.out);
        buf.writeCollection(p.marks, (b, s) -> b.writeUtf(s, 256));
        buf.writeBoolean(p.hasBed);
        buf.writeBoolean(p.hasDeath);
        buf.writeBoolean(p.wayfinder);
        buf.writeUtf(p.guiding, 128);
        buf.writeCollection(p.ignore, (b, s) -> b.writeUtf(s, 256));
        buf.writeCollection(p.pets, (b, s) -> b.writeUtf(s, 256));
        buf.writeVarInt(p.ringWait);
        buf.writeCollection(p.roster, (b, s) -> b.writeUtf(s, 256));
        buf.writeUtf(p.viewing, 64);
        buf.writeUtf(p.focus, 16);
        buf.writeUtf(p.style, 16);
        buf.writeVarInt(p.resetWait);
        buf.writeVarInt(p.bigJobWait);
        buf.writeVarInt(p.explorerOut);
        buf.writeUtf(p.enemy, 128);
        buf.writeVarInt(p.courage);
        buf.writeUtf(p.favourite, 128);
        buf.writeUtf(p.bond, 512);
        buf.writeUtf(p.pouch, 512);
        buf.writeUtf(p.house, 128);
    }, buf -> new FairyMenuPayload(buf.readBoolean(), buf.readUtf(64), buf.readInt(), buf.readUtf(32),
            buf.readList(FriendlyByteBuf::readVarInt), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(),
            buf.readFloat(), buf.readFloat(), buf.readVarInt(), buf.readList(b -> b.readUtf(64)), buf.readList(b -> b.readUtf(64)),
            buf.readBoolean(), buf.readBoolean(), buf.readBoolean(),
            buf.readList(b -> b.readUtf(256)), buf.readBoolean(), buf.readBoolean(), buf.readBoolean(), buf.readUtf(128),
            buf.readList(b -> b.readUtf(256)), buf.readList(b -> b.readUtf(256)), buf.readVarInt(), buf.readList(b -> b.readUtf(256)), buf.readUtf(64),
            buf.readUtf(16), buf.readUtf(16), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readUtf(128), buf.readVarInt(), buf.readUtf(128), buf.readUtf(512), buf.readUtf(512), buf.readUtf(128)));

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }

    public int tier(FairyTree.Branch b) { return b.ordinal() < tiers.size() ? tiers.get(b.ordinal()) : 0; }

    /** Opens the menu for the player's leading fairy (nothing happens without one). */
    public static void open(ServerPlayer p) { VIEWING.remove(p.getUUID()); send(p, true); }

    /** Opens the menu showing this fairy (sneak + right-click on a helper opens that helper's page). */
    public static void open(ServerPlayer p, java.util.UUID fairy) { view(p, fairy); send(p, true); }

    /** Which fairy the Fairy, Toggles and Tree tabs show, per player; the leader when unset. Forgotten on log out. */
    private static final java.util.Map<java.util.UUID, java.util.UUID> VIEWING = new java.util.HashMap<>();

    public static void view(ServerPlayer p, java.util.UUID fairy) { VIEWING.put(p.getUUID(), fairy); }
    public static void forget(ServerPlayer p) { VIEWING.remove(p.getUUID()); }

    /** The fairy the menu is showing: the chosen one if it's still in the roster, else the leader. */
    @org.jetbrains.annotations.Nullable
    public static FairyProfile viewed(ServerPlayer p) {
        FairyData d = p.getData(FairyCompanion.FAIRY_DATA);
        java.util.UUID id = VIEWING.get(p.getUUID());
        FairyProfile v = id == null ? null : d.profile(id);
        return v != null ? v : d.leaderProfile();
    }

    /** Refreshes the menu if it is open. */
    public static void refresh(ServerPlayer p) { send(p, false); }

    private static void send(ServerPlayer p, boolean open) {
        FairyData d = p.getData(FairyCompanion.FAIRY_DATA);
        FairyProfile lead = d.leaderProfile();
        FairyProfile f = viewed(p);
        if (f == null || lead == null) return;
        List<Integer> tiers = new ArrayList<>();
        for (FairyTree.Branch b : FairyTree.Branch.values()) tiers.add(f.tier(b));
        List<String> known = new ArrayList<>();
        for (FairyTree.Ability a : FairyTree.Ability.values()) if (f.knows(a)) known.add(a.key());
        FairyEntity e = FairyManager.get(p);
        PacketDistributor.sendToPlayer(p, new FairyMenuPayload(open, f.name(), f.color(), f.trait(), tiers, f.availablePoints(),
                f.earnedPoints(), f.xp(), FairyTree.xpToNextPoint(f.xp()), f.currentSparkle(), f.maxSparkle(), f.happiness(),
                known, f.disabled(), d.light(), e != null && e.getState() == FairyEntity.State.STAY, e != null,
                d.marks().entrySet().stream().sorted(java.util.Map.Entry.comparingByKey()).map(m -> markLine(m.getKey(), m.getValue())).toList(),
                p.getRespawnPosition() != null, p.getLastDeathLocation().isPresent(),
                d.has(FairyTree.Ability.WAYFINDER) && cubicdreams.fairycompanion.Config.WAYFINDER.get(),
                e != null && e.getGuideTarget() != null ? guideLabel(e.getGuideLabel()) : "", d.ignore(),
                cubicdreams.fairycompanion.entity.FairyPlaces.lostPets(p), (int) cubicdreams.fairycompanion.entity.FairyExplorer.ringWaitMinutes(p),
                d.roster().stream().map(r -> rosterLine(r, status(d, r))).toList(), f.id().toString(),
                f.extra("focus"), f.style().key(), (int) minutesLeft(p, f.timer("reset")), bigJobWait(p),
                d.outProfiles().stream().mapToInt(q -> q.tier(FairyTree.Branch.EXPLORER)).max().orElse(0),
                enemyKey(f), courage(f),
                cubicdreams.fairycompanion.entity.FairyFavourite.of(p, f), bond(p, f), cubicdreams.fairycompanion.entity.FairyPouch.line(f),
                houseLine(p)));
    }

    /** 0.30.0: what the Fairy tab shows about your bond (see {@code bond} above). */
    public static String bond(ServerPlayer p, FairyProfile f) {
        long days = Math.max(0, cubicdreams.fairycompanion.entity.FairyMemories.days(p, f));
        String[] likes = cubicdreams.fairycompanion.Config.LIKES.get() ? cubicdreams.fairycompanion.entity.FairyBond.likes(p, f) : new String[]{"", "", ""};
        var gross = cubicdreams.fairycompanion.entity.FairyBond.grossType(likes[2]);
        boolean pals = cubicdreams.fairycompanion.Config.PALS.get();
        return days + "\t" + likes[0] + "\t" + likes[1] + "\t" + (gross == null ? "" : gross.getDescriptionId())
                + "\t" + (pals ? cubicdreams.fairycompanion.entity.FairyPals.name(p, cubicdreams.fairycompanion.entity.FairyPals.friend(f)).getString() : "")
                + "\t" + (pals ? cubicdreams.fairycompanion.entity.FairyPals.name(p, cubicdreams.fairycompanion.entity.FairyPals.rival(f)).getString() : "")
                + "\t" + (cubicdreams.fairycompanion.Config.DIARY.get() ? cubicdreams.fairycompanion.entity.FairyDiary.entries(f).size() : -1);
    }

    /** 0.36.0: her courage against her nemesis, packed as described for {@code courage}. */
    public static int courage(FairyProfile f) {
        int pts = Math.min(999, cubicdreams.fairycompanion.entity.FairyArch.courage(f));
        var s = cubicdreams.fairycompanion.entity.FairyArch.stageOf(pts);
        int next = s == cubicdreams.fairycompanion.entity.FairyArch.Stage.SEASONED ? 0
                : Math.min(999, cubicdreams.fairycompanion.entity.FairyArch.start(cubicdreams.fairycompanion.entity.FairyArch.Stage.values()[s.ordinal() + 1]));
        return s.ordinal() * 1_000_000 + pts * 1000 + (next == Integer.MAX_VALUE ? 0 : next);
    }

    private static String enemyKey(FairyProfile f) {
        var t = cubicdreams.fairycompanion.entity.FairyArch.enemy(f);
        return t == null ? "" : t.getDescriptionId();
    }

    private static String status(FairyData d, FairyProfile r) {
        if (cubicdreams.fairycompanion.entity.FairyFocus.hiding(r)) return "H";
        if (r.isAway()) return "A";
        var out = d.outIds();
        if (!out.contains(r.id())) return "R";
        return out.get(0).equals(r.id()) ? "F" : "O";
    }

    private static long minutesLeft(ServerPlayer p, long at) {
        long left = at - p.server.overworld().getGameTime();
        return left > 0 ? (left + 1199) / 1200 : 0;
    }

    private static int bigJobWait(ServerPlayer p) {
        FairyData d = p.getData(FairyCompanion.FAIRY_DATA);
        long best = -1;
        for (FairyProfile q : d.outProfiles()) {
            if (!q.has(FairyTree.Ability.BIG_JOB)) continue;
            long m = minutesLeft(p, q.timer("bigjob"));
            best = best < 0 ? m : Math.min(best, m);
        }
        return (int) best;
    }
}
