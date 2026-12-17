package cubicdreams.fairycompanion.devclient;

import cubicdreams.fairycompanion.FairyCompanion;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Development only (never shipped): prints which screen is open every 5 seconds (env FAIRY_SCREEN_PROBE), to debug headless runs. */
@EventBusSubscriber(modid = FairyCompanion.MODID, value = Dist.CLIENT)
public final class ScreenProbe {
    private static final boolean ENABLED = System.getenv("FAIRY_SCREEN_PROBE") != null;
    private static int t;
    private ScreenProbe() {}

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post e) {
        if (!ENABLED || ++t % 100 != 0) return;
        Minecraft mc = Minecraft.getInstance();
        System.out.println("PROBE t=" + t + " screen=" + (mc.screen == null ? "none" : mc.screen.getClass().getName())
                + " overlay=" + (mc.getOverlay() != null) + " level=" + (mc.level != null));
    }
}
