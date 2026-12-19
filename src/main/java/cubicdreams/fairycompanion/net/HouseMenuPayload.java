package cubicdreams.fairycompanion.net;

import cubicdreams.fairycompanion.Config;
import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.block.FairyHomeLife;
import cubicdreams.fairycompanion.block.FairyHouseBlockEntity;
import cubicdreams.fairycompanion.data.FairyData;
import cubicdreams.fairycompanion.data.FairyProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;

/**
 * 1.3.0 (): server to owner, what the house menu shows.
 * One row per fairy, "id\tname\tcolour\tstate\tjob\tfavourite\thappiness", state being home (living here, doing her job),
 * resting (here, but more than the house shows), out (with you) or away (on a trip). {@code today} is today's chores, in the
 * order of {@link FairyHomeLife#COUNTS}.
 */
public record HouseMenuPayload(boolean open, long pos, int comfort, List<String> rows, List<Integer> today) implements CustomPacketPayload {
    public static final Type<HouseMenuPayload> TYPE = new Type<>(FairyCompanion.id("house_menu"));
    public static final StreamCodec<FriendlyByteBuf, HouseMenuPayload> CODEC = StreamCodec.of((buf, p) -> {
        buf.writeBoolean(p.open);
        buf.writeLong(p.pos);
        buf.writeVarInt(p.comfort);
        buf.writeCollection(p.rows, (b, s) -> b.writeUtf(s, 160));
        buf.writeCollection(p.today, FriendlyByteBuf::writeVarInt);
    }, buf -> new HouseMenuPayload(buf.readBoolean(), buf.readLong(), buf.readVarInt(), buf.readList(b -> b.readUtf(160)), buf.readList(FriendlyByteBuf::readVarInt)));

    /** How close you must stand to use the menu (the server checks every click). */
    public static final double REACH = 8;

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }

    /** The rows, in roster order (also used by the tests). */
    public static List<String> rows(ServerPlayer p) {
        FairyData d = p.getData(FairyCompanion.FAIRY_DATA);
        List<String> rows = new ArrayList<>();
        var out = d.outIds();
        int home = 0;
        for (FairyProfile q : d.roster()) {
            String state;
            if (out.contains(q.id())) state = "out";
            else if (q.isAway()) state = "away";
            else if (FairyHouseBlockEntity.hiding(q)) state = "hiding";
            else state = home++ < Config.HOUSE_CAPACITY.get() && q.happiness() >= 25 ? "home" : "resting"; // as FairyHouseBlockEntity.refresh picks them
            String name = q.name().length() > 32 ? q.name().substring(0, 32) : q.name();
            rows.add(q.id() + "\t" + name.replace('\t', ' ') + "\t" + Integer.toHexString(q.color() & 0xFFFFFF) + "\t" + state + "\t"
                    + FairyHomeLife.job(q).key() + "\t" + FairyHomeLife.favourite(q).key() + "\t" + q.happiness());
        }
        return rows;
    }

    public static void send(ServerPlayer p, FairyHouseBlockEntity be, boolean open) {
        List<Integer> today = new ArrayList<>();
        for (int i = 0; i < FairyHomeLife.COUNTS.length; i++) today.add(be.today(i));
        PacketDistributor.sendToPlayer(p, new HouseMenuPayload(open, be.getBlockPos().asLong(), be.comfort(), rows(p), today));
    }

    /** The house at this spot, if it is yours and you are near it; else null. */
    public static FairyHouseBlockEntity mine(ServerPlayer p, BlockPos pos) {
        if (p.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > REACH * REACH || !p.level().isLoaded(pos)) return null;
        return p.level().getBlockEntity(pos) instanceof FairyHouseBlockEntity be && p.getUUID().equals(be.owner()) ? be : null;
    }

    /**
     * A click in the house menu, arg "pos|what|fairy|value": what is "job" (value the job key), "out" (take her out),
     * "home" (send her home) or "look" (just refresh). Only your own house, from up close.
 */
    public static void handle(ServerPlayer p, String arg) {
        String[] a = arg.split("\\|", -1);
        if (a.length < 2) return;
        BlockPos pos;
        try { pos = BlockPos.of(Long.parseLong(a[0])); } catch (NumberFormatException e) { return; }
        FairyHouseBlockEntity be = mine(p, pos);
        if (be == null) return;
        java.util.UUID id = null;
        if (a.length >= 3 && !a[2].isEmpty()) try { id = java.util.UUID.fromString(a[2]); } catch (IllegalArgumentException e) { return; }
        FairyData d = p.getData(FairyCompanion.FAIRY_DATA);
        FairyProfile q = id == null ? null : d.profile(id);
        switch (a[1]) {
            case "job" -> {
                FairyHomeLife.Job j = a.length >= 4 ? FairyHomeLife.Job.byKey(a[3]) : null;
                if (q == null || j == null) return;
                cubicdreams.fairycompanion.entity.FairyManager.updateFairy(p, q.id(), x -> x.withExtra("job", j.key()));
            }
            case "out", "home" -> {
                if (q == null) return;
                FairyActionPayload.setOut(p, q.id(), "out".equals(a[1]));
                if (p.level() instanceof net.minecraft.server.level.ServerLevel sl) be.refresh(sl);
            }
            case "look" -> {}
            default -> { return; }
        }
        send(p, be, false);
    }
}
