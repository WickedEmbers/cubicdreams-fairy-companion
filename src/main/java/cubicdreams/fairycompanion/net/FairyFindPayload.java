package cubicdreams.fairycompanion.net;

import cubicdreams.fairycompanion.FairyCompanion;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;

/** Server to owner: what matches a search in the Find tab, as lines of "kind\tid" (the menu shows translated names). */
public record FairyFindPayload(String query, List<String> results) implements CustomPacketPayload {
    public static final Type<FairyFindPayload> TYPE = new Type<>(FairyCompanion.id("find"));
    public static final StreamCodec<FriendlyByteBuf, FairyFindPayload> CODEC = StreamCodec.of((buf, p) -> {
        buf.writeUtf(p.query, 64);
        buf.writeCollection(p.results, (b, s) -> b.writeUtf(s, 256));
    }, buf -> new FairyFindPayload(buf.readUtf(64), buf.readList(b -> b.readUtf(256))));

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }

    public static void send(ServerPlayer p, String query, List<String> results) {
        PacketDistributor.sendToPlayer(p, new FairyFindPayload(query.length() > 64 ? query.substring(0, 64) : query, results));
    }
}
