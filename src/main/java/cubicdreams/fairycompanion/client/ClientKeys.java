package cubicdreams.fairycompanion.client;

import com.mojang.blaze3d.platform.InputConstants;
import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.net.FairyActionPayload;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/** The stop key (default Y), Big job (Shift+Y) and an optional menu key (unbound by default). Both are in Options, Controls, "CubicDreams - Fairy Companion". */
public final class ClientKeys {
    private ClientKeys() {}

    public static final String CATEGORY = "key.categories.cubicdreams_fairy_companion";
    public static final KeyMapping STOP = new KeyMapping("key.cubicdreams_fairy_companion.stop", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Y, CATEGORY);
    /** Big job (Companion 5): Shift+Y by default. NeoForge's key modifiers keep plain Y (stop) from firing with it. */
    public static final KeyMapping BIG_JOB = new KeyMapping("key.cubicdreams_fairy_companion.big_job", KeyConflictContext.IN_GAME,
            net.neoforged.neoforge.client.settings.KeyModifier.SHIFT, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Y, CATEGORY);
    public static final KeyMapping MENU = new KeyMapping("key.cubicdreams_fairy_companion.menu", KeyConflictContext.IN_GAME,
            InputConstants.UNKNOWN, CATEGORY);

    @EventBusSubscriber(modid = FairyCompanion.MODID, value = Dist.CLIENT)
    public static final class Registration {
        @SubscribeEvent
        public static void register(RegisterKeyMappingsEvent e) {
            e.register(STOP);
            e.register(MENU);
            e.register(BIG_JOB);
        }
    }

    @EventBusSubscriber(modid = FairyCompanion.MODID, value = Dist.CLIENT)
    public static final class Ticking {
        @SubscribeEvent
        public static void tick(ClientTickEvent.Post e) {
            if (Minecraft.getInstance().player == null) return;
            while (STOP.consumeClick()) PacketDistributor.sendToServer(new FairyActionPayload(FairyActionPayload.STOP, ""));
            while (BIG_JOB.consumeClick()) PacketDistributor.sendToServer(new FairyActionPayload(FairyActionPayload.BIG_JOB, ""));
            while (MENU.consumeClick()) PacketDistributor.sendToServer(new FairyActionPayload(FairyActionPayload.OPEN, ""));
        }
    }
}
