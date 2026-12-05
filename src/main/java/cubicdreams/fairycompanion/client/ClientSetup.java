package cubicdreams.fairycompanion.client;

import cubicdreams.fairycompanion.FairyCompanion;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

@EventBusSubscriber(modid = FairyCompanion.MODID, value = Dist.CLIENT)
public final class ClientSetup {
    private ClientSetup() {}

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers e) {
        e.registerEntityRenderer(FairyCompanion.FAIRY.get(), FairyRenderer::new);
        e.registerEntityRenderer(FairyCompanion.WILD_FAIRY.get(), WildFairyRenderer::new);
    }

    /** The glow inside a Fairy Jar takes the caught fairy's colour (model layer 1). */
    @SubscribeEvent
    public static void itemColors(net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.Item e) {
        e.register((stack, layer) -> layer == 1 ? 0xFF000000 | cubicdreams.fairycompanion.item.FairyJarItem.getColor(stack) : -1, FairyCompanion.FAIRY_JAR.get());
    }
}
