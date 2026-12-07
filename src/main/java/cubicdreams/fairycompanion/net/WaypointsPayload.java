package cubicdreams.fairycompanion.net;

import cubicdreams.fairycompanion.FairyCompanion;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

/** Server to client: your fairy places, grave spot and last find, for map mods (JourneyMap). Sent whenever one changes. */
public record WaypointsPayload(List<Entry> entries) implements CustomPacketPayload {
    public static final int MAX = 40;

    /** kind: "place", "grave" or "find". */
    public record Entry(String kind, Component name, ResourceLocation dimension, BlockPos pos) {
        public static final StreamCodec<RegistryFriendlyByteBuf, Entry> CODEC = StreamCodec.composite(
                ByteBufCodecs.stringUtf8(16), Entry::kind,
                ComponentSerialization.TRUSTED_STREAM_CODEC, Entry::name,
                ResourceLocation.STREAM_CODEC, Entry::dimension,
                BlockPos.STREAM_CODEC, Entry::pos,
                Entry::new);
    }

    public static final Type<WaypointsPayload> TYPE = new Type<>(FairyCompanion.id("waypoints"));
    public static final StreamCodec<RegistryFriendlyByteBuf, WaypointsPayload> CODEC = StreamCodec.composite(
            Entry.CODEC.apply(ByteBufCodecs.list(MAX)), WaypointsPayload::entries, WaypointsPayload::new);

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
