package cubicdreams.fairycompanion.net;

import cubicdreams.fairycompanion.FairyCompanion;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Client to server (0.32.0): this player's display settings, sent when they join and when the client config changes, so the
 * server sends them fewer particles (X6) and trail dots in their alert colours (X5). Nothing is saved on the server.
 */
public record PrefsPayload(byte palette, int monster, int hazard, int find, boolean fewerParticles) implements CustomPacketPayload {
    public static final Type<PrefsPayload> TYPE = new Type<>(FairyCompanion.id("prefs"));
    public static final StreamCodec<ByteBuf, PrefsPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.BYTE, PrefsPayload::palette,
            ByteBufCodecs.INT, PrefsPayload::monster,
            ByteBufCodecs.INT, PrefsPayload::hazard,
            ByteBufCodecs.INT, PrefsPayload::find,
            ByteBufCodecs.BOOL, PrefsPayload::fewerParticles,
            PrefsPayload::new);

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
