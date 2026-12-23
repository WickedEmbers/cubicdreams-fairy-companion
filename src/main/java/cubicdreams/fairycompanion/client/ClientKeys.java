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

/** The stop key (Y), the menu (Shift+Y) and Big job (Ctrl+Y), all on Y (0.33.1). All three are in Options, Controls, "CubicDreams - Fairy Companion". */
public final class ClientKeys {
    private ClientKeys() {}

    public static final String CATEGORY = "key.categories.cubicdreams_fairy_companion";
    public static final KeyMapping SWARM = new KeyMapping("key.cubicdreams_fairy_companion.swarm", KeyConflictContext.IN_GAME,
            net.neoforged.neoforge.client.settings.KeyModifier.ALT, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Y, CATEGORY);
    public static final KeyMapping TALK = new KeyMapping("key.cubicdreams_fairy_companion.talk", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_SEMICOLON, CATEGORY);
    public static final KeyMapping STOP = new KeyMapping("key.cubicdreams_fairy_companion.stop", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Y, CATEGORY);
    /** Big job (Companion 5): Ctrl+Y by default (0.33.1; was Shift+Y). NeoForge's key modifiers keep plain Y (stop) from firing with it. */
    public static final KeyMapping BIG_JOB = new KeyMapping("key.cubicdreams_fairy_companion.big_job", KeyConflictContext.IN_GAME,
            net.neoforged.neoforge.client.settings.KeyModifier.CONTROL, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Y, CATEGORY);
    /** The fairy menu: Shift+Y by default (0.33.1; was unbound). */
    public static final KeyMapping MENU = new KeyMapping("key.cubicdreams_fairy_companion.menu", KeyConflictContext.IN_GAME,
            net.neoforged.neoforge.client.settings.KeyModifier.SHIFT, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Y, CATEGORY);

    @EventBusSubscriber(modid = FairyCompanion.MODID, value = Dist.CLIENT)
    public static final class Registration {
        @SubscribeEvent
        public static void register(RegisterKeyMappingsEvent e) {
            e.register(SWARM);
            e.register(TALK);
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
            while (SWARM.consumeClick()) PacketDistributor.sendToServer(new FairyActionPayload(FairyActionPayload.SWARM, ""));
            while (TALK.consumeClick()) InvitationScreen.send("open");
            while (STOP.consumeClick()) PacketDistributor.sendToServer(new FairyActionPayload(FairyActionPayload.STOP, ""));
            while (BIG_JOB.consumeClick()) PacketDistributor.sendToServer(new FairyActionPayload(FairyActionPayload.BIG_JOB, ""));
            while (MENU.consumeClick()) PacketDistributor.sendToServer(new FairyActionPayload(FairyActionPayload.OPEN, ""));
            hop(Minecraft.getInstance());
        }

        private static boolean jumpWasDown;
        private static int airTicks;

        /** Fairy hop: a fresh press of jump in mid-air asks the server for a boost (it checks fairies, hops left and sparkle). */
        private static void hop(Minecraft mc) {
            var pl = mc.player;
            boolean down = mc.options.keyJump.isDown();
            boolean air = !pl.onGround() && !pl.isInWater() && !pl.isInLava() && !pl.isFallFlying() && !pl.getAbilities().flying
                    && !pl.isPassenger() && !pl.onClimbable() && !pl.isSpectator();
            airTicks = air ? airTicks + 1 : 0;
            if (down && !jumpWasDown && air && airTicks > 2 && mc.screen == null)
                PacketDistributor.sendToServer(new FairyActionPayload(FairyActionPayload.HOP, ""));
            jumpWasDown = down;
        }
    }
}
