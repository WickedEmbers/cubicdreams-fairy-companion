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
 * @param errandWait minutes until the next errand; negative while it's away on one (minus the minutes left)
 */
public record FairyMenuPayload(boolean open, String name, int color, String trait, List<Integer> tiers, int points, int earned,
                               int xp, int xpToNext, float sparkle, float maxSparkle, int happiness,
                               List<String> known, List<String> disabled, boolean light, boolean staying, boolean out,
                               List<String> marks, boolean hasBed, boolean hasDeath, boolean wayfinder, String guiding,
                               List<String> ignore, List<String> pets, int errandWait, List<String> roster, String viewing) implements CustomPacketPayload {
    /** One roster line: id, name, colour, trait, points learned, points earned, L(eading)/H(elping)/R(esting), happiness. */
    public static String rosterLine(FairyProfile f, String status) {
        return f.id() + "\t" + f.name() + "\t" + f.color() + "\t" + f.trait() + "\t" + f.spentPoints() + "\t" + f.earnedPoints() + "\t" + status + "\t" + f.happiness();
    }

    /** A translatable label goes as "#key" so the client shows it in its own language; a mark name goes as is. */
    private static String guideLabel(net.minecraft.network.chat.Component c) {
        return c.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t ? "#" + t.getKey() : c.getString();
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
        buf.writeVarInt(p.errandWait);
        buf.writeCollection(p.roster, (b, s) -> b.writeUtf(s, 256));
        buf.writeUtf(p.viewing, 64);
    }, buf -> new FairyMenuPayload(buf.readBoolean(), buf.readUtf(64), buf.readInt(), buf.readUtf(32),
            buf.readList(FriendlyByteBuf::readVarInt), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(),
            buf.readFloat(), buf.readFloat(), buf.readVarInt(), buf.readList(b -> b.readUtf(64)), buf.readList(b -> b.readUtf(64)),
            buf.readBoolean(), buf.readBoolean(), buf.readBoolean(),
            buf.readList(b -> b.readUtf(256)), buf.readBoolean(), buf.readBoolean(), buf.readBoolean(), buf.readUtf(128),
            buf.readList(b -> b.readUtf(256)), buf.readList(b -> b.readUtf(256)), buf.readVarInt(), buf.readList(b -> b.readUtf(256)), buf.readUtf(64)));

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
        for (FairyTree.Ability a : FairyTree.Ability.values()) if (a.branch != null && f.knows(a)) known.add(a.key());
        FairyEntity e = FairyManager.get(p);
        PacketDistributor.sendToPlayer(p, new FairyMenuPayload(open, f.name(), f.color(), f.trait(), tiers, f.availablePoints(),
                f.earnedPoints(), f.xp(), FairyTree.xpToNextPoint(f.xp()), f.currentSparkle(), f.maxSparkle(), f.happiness(),
                known, f.disabled(), d.light(), e != null && e.getState() == FairyEntity.State.STAY, e != null,
                d.marks().entrySet().stream().sorted(java.util.Map.Entry.comparingByKey()).map(m -> markLine(m.getKey(), m.getValue())).toList(),
                p.getRespawnPosition() != null, p.getLastDeathLocation().isPresent(),
                d.has(FairyTree.Ability.WAYFINDER) && cubicdreams.fairycompanion.Config.WAYFINDER.get(),
                e != null && e.getGuideTarget() != null ? guideLabel(e.getGuideLabel()) : "", d.ignore(),
                cubicdreams.fairycompanion.entity.FairyPlaces.lostPets(p), d.onErrand() ? -(int) Math.max(1, (d.restTicks() + 1199) / 1200) : (int) cubicdreams.fairycompanion.entity.FairyExplorer.errandWaitMinutes(p),
                d.roster().stream().map(r -> rosterLine(r, r.id().equals(lead.id()) ? "L" : d.helperProfiles().stream().anyMatch(h -> h.id().equals(r.id())) ? "H" : "R")).toList(), f.id().toString()));
    }
}
