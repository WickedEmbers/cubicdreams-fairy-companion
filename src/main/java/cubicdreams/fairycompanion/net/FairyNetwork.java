package cubicdreams.fairycompanion.net;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Registers the mod's packets. Client handlers sit in lambdas that only run on the client, so client classes never load on a server. */
public final class FairyNetwork {
    private FairyNetwork() {}

    public static void register(IEventBus modBus) {
        modBus.addListener((RegisterPayloadHandlersEvent e) -> {
            var r = e.registrar("11"); // 11: 0.30.0 menu sends the bond line
            r.playToClient(HighlightPayload.TYPE, HighlightPayload.CODEC,
                    (p, ctx) -> ctx.enqueueWork(() -> cubicdreams.fairycompanion.client.ClientHighlights.accept(p)));
            r.playToClient(FairyMenuPayload.TYPE, FairyMenuPayload.CODEC,
                    (p, ctx) -> ctx.enqueueWork(() -> cubicdreams.fairycompanion.client.FairyScreen.accept(p)));
            r.playToClient(FairyFindPayload.TYPE, FairyFindPayload.CODEC,
                    (p, ctx) -> ctx.enqueueWork(() -> cubicdreams.fairycompanion.client.FairyScreen.acceptFind(p)));
            r.playToClient(ChatterPayload.TYPE, ChatterPayload.CODEC,
                    (p, ctx) -> ctx.enqueueWork(() -> cubicdreams.fairycompanion.client.ClientChatter.accept(p)));
            r.playToClient(WaypointsPayload.TYPE, WaypointsPayload.CODEC,
                    (p, ctx) -> ctx.enqueueWork(() -> cubicdreams.fairycompanion.client.ClientWaypoints.accept(p)));
            r.playToServer(FairyActionPayload.TYPE, FairyActionPayload.CODEC,
                    (p, ctx) -> ctx.enqueueWork(() -> { if (ctx.player() instanceof ServerPlayer sp) FairyActionPayload.handle(p, sp); }));
        });
    }
}
