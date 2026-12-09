package cubicdreams.fairycompanion.devclient;

import cubicdreams.fairycompanion.FairyCompanion;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.inventory.BookViewScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * Development only (never shipped; 0.35.0): with the environment variable FAIRY_GUIDE_CHECK set, the dev client opens the
 * fairy guide, screenshots every page (guide_N.png), then plays each layered fairy sound four seconds apart and quits.
 * Run under Xvfb with OpenAL Soft's "wave" driver to record what the sounds really sound like in the game.
 */
@EventBusSubscriber(modid = FairyCompanion.MODID, value = Dist.CLIENT)
public final class GuideSoundCheck {
    static final boolean ENABLED = System.getenv("FAIRY_GUIDE_CHECK") != null;
    private static int t, page, step;
    private static final String[] SOUNDS = {"fairy.boop", "fairy.alert", "fairy.discover", "fairy.heal", "fairy.zap", "fairy.shield",
            "fairy.fizzle", "fairy.attention", "fairy.huff", "fairy.revive"};

    private GuideSoundCheck() {}

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post e) {
        if (!ENABLED) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.getOverlay() != null) return; // still loading
        t++;
        if (t == 100) cubicdreams.fairycompanion.client.ClientGuide.open();
        if (t > 100 && mc.screen instanceof BookViewScreen b) {
            if (t % 6 == 3) Screenshot.grab(mc.gameDirectory, "guide_" + (page + 1) + ".png", mc.getMainRenderTarget(), m -> {});
            if (t % 6 == 5) { page++; if (!b.setPage(page)) { mc.setScreen(new net.minecraft.client.gui.screens.TitleScreen()); t = 1000; } }
            return;
        }
        if (t >= 1000 && (t - 1000) % 80 == 0) {
            if (step < SOUNDS.length) {
                String s = SOUNDS[step++];
                System.out.println("GUIDECHECK sound " + s + " at ms " + System.currentTimeMillis());
                mc.getSoundManager().play(new SimpleSoundInstance(SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(FairyCompanion.MODID, s)),
                        net.minecraft.sounds.SoundSource.NEUTRAL, s.equals("fairy.alert") ? 1.0F : 0.8F, 1.0F, net.minecraft.util.RandomSource.create(),
                        0, 0, 0));
            } else { System.out.println("GUIDECHECK done"); mc.stop(); }
        }
    }
}
