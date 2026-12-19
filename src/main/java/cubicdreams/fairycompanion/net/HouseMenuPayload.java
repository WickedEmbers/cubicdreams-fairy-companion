package cubicdreams.fairycompanion.net;

import cubicdreams.fairycompanion.entity.FairyHouse;
import net.minecraft.core.GlobalPos;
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
 * Each row contains id, name, colour, state, job, favourite, happiness and residence. Residence
 * is "here", "none" or the current home's dimension and coordinates. Today's totals follow the
 * order of {@link FairyHomeLife#COUNTS}.
 */
public record HouseMenuPayload(boolean open, long pos, int comfort, List<String> rows, List<Integer> today) implements CustomPacketPayload {
    public static final Type<HouseMenuPayload> TYPE = new Type<>(FairyCompanion.id("house_menu"));
    public static final StreamCodec<FriendlyByteBuf, HouseMenuPayload> CODEC = StreamCodec.of((buf, p) -> {
        buf.writeBoolean(p.open);
        buf.writeLong(p.pos);
        buf.writeVarInt(p.comfort);
        buf.writeCollection(p.rows, (b, s) -> b.writeUtf(s, 512));
        buf.writeCollection(p.today, FriendlyByteBuf::writeVarInt);
    }, buf -> new HouseMenuPayload(buf.readBoolean(), buf.readLong(), buf.readVarInt(), buf.readList(b -> b.readUtf(512)), buf.readList(FriendlyByteBuf::readVarInt)));

    /** How close you must stand to use the menu (the server checks every click). */
    public static final double REACH = 8;

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }

    /** Rows describe the destination house. Moving a residence never changes the active party. */
    public static List<String> rows(ServerPlayer p, BlockPos at) {
        var here = GlobalPos.of(p.level().dimension(), at);
        var homes = FairyHouse.residences(p);
        FairyData d = p.getData(FairyCompanion.FAIRY_DATA);
        List<String> rows = new ArrayList<>();
        var out = d.outIds();
        for (FairyProfile q : d.roster()) {
            GlobalPos assigned = homes.get(q.id());
            String residence = assigned == null ? "none" : assigned.equals(here) ? "here" :
                    assigned.dimension().location() + " " + assigned.pos().toShortString();
            String state;
            if (out.contains(q.id())) state = "out";
            else if (q.isAway()) state = "away";
            else if (FairyHouseBlockEntity.hiding(q)) state = "hiding";
            else if (assigned == null) state = "unassigned";
            else if (!assigned.equals(here)) state = "elsewhere";
            else state = q.happiness() >= 25 ? "home" : "resting";
            String name = q.name().length() > 32 ? q.name().substring(0, 32) : q.name();
            rows.add(q.id() + "\t" + name.replace('\t', ' ') + "\t" + Integer.toHexString(q.color() & 0xFFFFFF) + "\t" + state + "\t"
                    + FairyHomeLife.job(q).key() + "\t" + FairyHomeLife.favourite(q).key() + "\t" + q.happiness() + "\t" + residence);
        }
        return rows;
    }

    public static void send(ServerPlayer p, FairyHouseBlockEntity be, boolean open) {
        List<Integer> today = new ArrayList<>();
        for (int i = 0; i < FairyHomeLife.COUNTS.length; i++) today.add(be.today(i));
        PacketDistributor.sendToPlayer(p, new HouseMenuPayload(open, be.getBlockPos().asLong(), be.comfort(), rows(p, be.getBlockPos()), today));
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
            case "move" -> {
                if (q == null) return;
                if (!FairyHouse.moveIn(p, q.id(), be)) {
                    p.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.cubicdreams_fairy_companion.house_full"), true);
                }
            }
            case "job" -> {
                FairyHomeLife.Job j = a.length >= 4 ? FairyHomeLife.Job.byKey(a[3]) : null;
                if (q == null || j == null || !GlobalPos.of(p.level().dimension(), pos)
                        .equals(FairyHouse.residences(p).get(q.id()))) return;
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
