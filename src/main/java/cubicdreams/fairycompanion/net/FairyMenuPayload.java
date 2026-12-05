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
 */
public record FairyMenuPayload(boolean open, String name, int color, String trait, List<Integer> tiers, int points, int earned,
                               int xp, int xpToNext, float sparkle, float maxSparkle, int happiness,
                               List<String> known, List<String> disabled, boolean light, boolean staying, boolean out) implements CustomPacketPayload {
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
    }, buf -> new FairyMenuPayload(buf.readBoolean(), buf.readUtf(64), buf.readInt(), buf.readUtf(32),
            buf.readList(FriendlyByteBuf::readVarInt), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(),
            buf.readFloat(), buf.readFloat(), buf.readVarInt(), buf.readList(b -> b.readUtf(64)), buf.readList(b -> b.readUtf(64)),
            buf.readBoolean(), buf.readBoolean(), buf.readBoolean()));

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }

    public int tier(FairyTree.Branch b) { return b.ordinal() < tiers.size() ? tiers.get(b.ordinal()) : 0; }

    /** Opens the menu for the player's leading fairy (nothing happens without one). */
    public static void open(ServerPlayer p) { send(p, true); }

    /** Refreshes the menu if it is open. */
    public static void refresh(ServerPlayer p) { send(p, false); }

    private static void send(ServerPlayer p, boolean open) {
        FairyData d = p.getData(FairyCompanion.FAIRY_DATA);
        FairyProfile f = d.leaderProfile();
        if (f == null) return;
        List<Integer> tiers = new ArrayList<>();
        for (FairyTree.Branch b : FairyTree.Branch.values()) tiers.add(f.tier(b));
        List<String> known = new ArrayList<>();
        for (FairyTree.Ability a : FairyTree.Ability.values()) if (a.branch != null && f.knows(a)) known.add(a.key());
        FairyEntity e = FairyManager.get(p);
        PacketDistributor.sendToPlayer(p, new FairyMenuPayload(open, f.name(), f.color(), f.trait(), tiers, f.availablePoints(),
                f.earnedPoints(), f.xp(), FairyTree.xpToNextPoint(f.xp()), f.currentSparkle(), f.maxSparkle(), f.happiness(),
                known, f.disabled(), d.light(), e != null && e.getState() == FairyEntity.State.STAY, e != null));
    }
}
