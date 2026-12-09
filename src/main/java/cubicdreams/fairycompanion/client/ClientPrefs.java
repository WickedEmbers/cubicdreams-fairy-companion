package cubicdreams.fairycompanion.client;

import cubicdreams.fairycompanion.ClientConfig;
import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.AlertColors;
import cubicdreams.fairycompanion.entity.FairyEntity;
import cubicdreams.fairycompanion.net.PrefsPayload;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * This player's display settings (0.32.0, X5 and X6): applies the alert colours and the particle setting on this side, and
 * tells the server, so particles it sends and trail dots match. Sent on joining and whenever the client config changes.
 */
@EventBusSubscriber(modid = FairyCompanion.MODID, value = Dist.CLIENT)
public final class ClientPrefs {
    private ClientPrefs() {}

    @SubscribeEvent static void loaded(ModConfigEvent.Loading e) { if (e.getConfig().getSpec() == ClientConfig.SPEC) apply(); }
    @SubscribeEvent static void reloaded(ModConfigEvent.Reloading e) { if (e.getConfig().getSpec() == ClientConfig.SPEC) { apply(); send(); } }
    @SubscribeEvent static void joined(ClientPlayerNetworkEvent.LoggingIn e) { send(); }

    static void apply() {
        AlertColors.Palette p = ClientConfig.PALETTE.get();
        int[] custom = ClientConfig.custom();
        FairyEntity.ALERT_VIEW = rgb -> AlertColors.map(rgb, p, custom);
        FairyEntity.FEWER_PARTICLES = ClientConfig.FEWER_PARTICLES.get();
    }

    static void send() {
        if (Minecraft.getInstance().getConnection() == null) return;
        int[] c = ClientConfig.custom();
        try {
            PacketDistributor.sendToServer(new PrefsPayload((byte) ClientConfig.PALETTE.get().ordinal(), c[0], c[1], c[2], ClientConfig.FEWER_PARTICLES.get()));
        } catch (RuntimeException ignored) {} // a server without this mod: nothing to tell
    }
}
