package cubicdreams.fairycompanion.devclient;

import cubicdreams.fairycompanion.FairyCompanion;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Development only (never shipped): 1.0.3 colour preview on the Fairy tab. A swatch only picks; closing without Apply keeps her colour. */
@EventBusSubscriber(modid = FairyCompanion.MODID, value = Dist.CLIENT)
public final class MenuShot {
    private static final boolean ENABLED = System.getenv("FAIRY_MENU_SHOT") != null;
    private static int t;

    private MenuShot() {}

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name + ".png", mc.getMainRenderTarget(), m -> {});
    }

    private static void click(Minecraft mc, int dx, int dy) {
        var s = mc.screen;
        if (s == null) { System.out.println("MENUSHOT no screen"); return; }
        int left = (s.width - 360) / 2, top = (s.height - 222) / 2;
        s.mouseClicked(left + dx, top + dy, 0);
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post e) {
        if (!ENABLED) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.getOverlay() != null) return; // still loading
        t++;
        var L = java.util.List.<String>of();
        switch (t) {
            case 100 -> mc.setScreen(new cubicdreams.fairycompanion.client.FairyScreen(new cubicdreams.fairycompanion.net.FairyMenuPayload(true, "Pip", 0xFF66CC, "shy",
                    java.util.List.of(0, 0, 0, 0, 0), 0, 0, 0, 100, 1F, 1F, 80, L, L, false, false, true, L, false, false, false, "", L, L, 0, L, "",
                    "", "", 0, 0, 0, "", 5, "", "", "", "")));
            case 120 -> shot(mc, "menu_1_own_colour");
            case 122 -> click(mc, 10 + 3 * 12 + 5, 44 + 36 + 2 * 12 + 5); // a deep swatch (fourth hue): only picks, sends nothing
            case 130 -> shot(mc, "menu_2_picked");
            case 132 -> click(mc, 10 + 7 * 12 + 5, 44 + 36 + 0 * 12 + 5); // a light swatch
            case 140 -> shot(mc, "menu_3_picked_light");
            case 150 -> { System.out.println("MENUSHOT done"); mc.stop(); }
            default -> {}
        }
    }
}
