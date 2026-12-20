package cubicdreams.fairycompanion.net;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Registers the mod's packets. Client handlers sit in lambdas that only run on the client, so client classes never load on a server. */
public final class FairyNetwork {
    private FairyNetwork() {}

    public static void register(IEventBus modBus) {
        modBus.addListener((RegisterPayloadHandlersEvent e) -> {
            var r = e.registrar("24"); // 2.0.1 adds a separate synced trip preview.
            r.playToClient(JournalPayload.TYPE, JournalPayload.CODEC,
                    (p, ctx) -> ctx.enqueueWork(() -> cubicdreams.fairycompanion.client.JournalScreen.open(p)));
            r.playToClient(InvitationPayload.TYPE, InvitationPayload.CODEC,
                    (p, ctx) -> ctx.enqueueWork(() -> cubicdreams.fairycompanion.client.InvitationScreen.receive(p)));
            r.playToClient(HighlightPayload.TYPE, HighlightPayload.CODEC,
                    (p, ctx) -> ctx.enqueueWork(() -> cubicdreams.fairycompanion.client.ClientHighlights.accept(p)));
            r.playToClient(FairyMenuPayload.TYPE, FairyMenuPayload.CODEC,
                    (p, ctx) -> ctx.enqueueWork(() -> cubicdreams.fairycompanion.client.FairyScreen.accept(p)));
            r.playToClient(FairyFindPayload.TYPE, FairyFindPayload.CODEC,
                    (p, ctx) -> ctx.enqueueWork(() -> cubicdreams.fairycompanion.client.FairyScreen.acceptFind(p)));
            r.playToClient(ChatterPayload.TYPE, ChatterPayload.CODEC,
                    (p, ctx) -> ctx.enqueueWork(() -> cubicdreams.fairycompanion.client.ClientChatter.accept(p)));
            r.playToClient(HouseMenuPayload.TYPE, HouseMenuPayload.CODEC,
                    (p, ctx) -> ctx.enqueueWork(() -> cubicdreams.fairycompanion.client.HouseScreen.accept(p)));
            r.playToClient(WaypointsPayload.TYPE, WaypointsPayload.CODEC,
                    (p, ctx) -> ctx.enqueueWork(() -> cubicdreams.fairycompanion.client.ClientWaypoints.accept(p)));
            r.playToServer(FairyActionPayload.TYPE, FairyActionPayload.CODEC,
                    (p, ctx) -> ctx.enqueueWork(() -> { if (ctx.player() instanceof ServerPlayer sp) FairyActionPayload.handle(p, sp); }));
            r.playToServer(PrefsPayload.TYPE, PrefsPayload.CODEC,
                    (p, ctx) -> ctx.enqueueWork(() -> { if (ctx.player() instanceof ServerPlayer sp) cubicdreams.fairycompanion.entity.FairyFx.set(sp, p); }));
        });
    }
}
