package cubicdreams.fairycompanion.net;

import cubicdreams.fairycompanion.FairyCompanion;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Private to the recipient. A marker never opens a screen. */
// page: what to show; InvitationScreen lists the pages and their buttons. token: goes back with the answer.
// entity: who gets the marker, or -1. color: her portrait, or -1 for none.
public record InvitationPayload(String page, String token, int entity, int color, Component name, Component text)
        implements CustomPacketPayload {
    public static final Type<InvitationPayload> TYPE = new Type<>(FairyCompanion.id("invitation"));
    public static final StreamCodec<RegistryFriendlyByteBuf, InvitationPayload> CODEC = StreamCodec.composite(
        ByteBufCodecs.stringUtf8(64), InvitationPayload::page,
        ByteBufCodecs.stringUtf8(64), InvitationPayload::token,
        ByteBufCodecs.VAR_INT, InvitationPayload::entity,
        ByteBufCodecs.INT, InvitationPayload::color,
        ComponentSerialization.TRUSTED_STREAM_CODEC, InvitationPayload::name,
        ComponentSerialization.TRUSTED_STREAM_CODEC, InvitationPayload::text, InvitationPayload::new);
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
