package cubicdreams.fairycompanion.net;

import cubicdreams.fairycompanion.FairyCompanion;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.network.PacketDistributor;

/** Server to client: a fairy says something (a floating line above her head for a few seconds). */
public record ChatterPayload(int entity, Component text, int ticks) implements CustomPacketPayload {
    public static final Type<ChatterPayload> TYPE = new Type<>(FairyCompanion.id("chatter"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ChatterPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ChatterPayload::entity,
            ComponentSerialization.TRUSTED_STREAM_CODEC, ChatterPayload::text,
            ByteBufCodecs.VAR_INT, ChatterPayload::ticks,
            ChatterPayload::new);

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }

    /** To everyone who can see the fairy. */
    public static void send(Entity speaker, Component text, int ticks) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(speaker, new ChatterPayload(speaker.getId(), text, ticks));
    }
}
