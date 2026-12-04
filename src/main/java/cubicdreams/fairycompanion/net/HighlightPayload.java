package cubicdreams.fairycompanion.net;

import cubicdreams.fairycompanion.FairyCompanion;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

import java.util.List;

/**
 * Server to owner only: "show these blocks for a while". Nothing is placed in the world, so nothing can be left behind.
 *
 * @param style OUTLINE adds glowing boxes (treasure); FLOOR replaces the current set of dark-spot squares (an empty list clears them);
 *              ENTITIES outlines the listed entities (monster warnings)
 */
public record HighlightPayload(byte style, int color, int ticks, List<BlockPos> blocks, List<Integer> entities) implements CustomPacketPayload {
    public static final byte OUTLINE = 0, FLOOR = 1, ENTITIES = 2;
    public static final int MAX_BLOCKS = 128;
    public static final Type<HighlightPayload> TYPE = new Type<>(FairyCompanion.id("highlight"));
    public static final StreamCodec<ByteBuf, HighlightPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.BYTE, HighlightPayload::style,
            ByteBufCodecs.INT, HighlightPayload::color,
            ByteBufCodecs.VAR_INT, HighlightPayload::ticks,
            BlockPos.STREAM_CODEC.apply(ByteBufCodecs.list(MAX_BLOCKS)), HighlightPayload::blocks,
            ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(MAX_BLOCKS)), HighlightPayload::entities,
            HighlightPayload::new);

    public HighlightPayload {
        blocks = List.copyOf(blocks.size() > MAX_BLOCKS ? blocks.subList(0, MAX_BLOCKS) : blocks);
        entities = List.copyOf(entities.size() > MAX_BLOCKS ? entities.subList(0, MAX_BLOCKS) : entities);
    }

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }

    public static void send(ServerPlayer to, byte style, int color, int ticks, List<BlockPos> blocks) {
        PacketDistributor.sendToPlayer(to, new HighlightPayload(style, color, ticks, blocks, List.of()));
    }

    /** Outlines these entities (followed as they move) for a while. */
    public static void sendEntities(ServerPlayer to, int color, int ticks, List<Integer> ids) {
        PacketDistributor.sendToPlayer(to, new HighlightPayload(ENTITIES, color, ticks, List.of(), ids));
    }

    public static void register(IEventBus modBus) {
        modBus.addListener((RegisterPayloadHandlersEvent e) -> e.registrar("1").playToClient(TYPE, CODEC,
                // the lambda body only runs on the client, so the client class is never loaded on a server
                (p, ctx) -> ctx.enqueueWork(() -> cubicdreams.fairycompanion.client.ClientHighlights.accept(p))));
    }
}
