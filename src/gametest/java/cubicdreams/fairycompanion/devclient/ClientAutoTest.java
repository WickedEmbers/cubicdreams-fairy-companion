package cubicdreams.fairycompanion.devclient;

import cubicdreams.fairycompanion.FairyCompanion;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Development only (never shipped): drives a client through a scripted visit and takes screenshots. */
@EventBusSubscriber(modid = FairyCompanion.MODID, value = Dist.CLIENT)
public final class ClientAutoTest {
    private static final boolean ENABLED = Boolean.getBoolean("cubicdreams_fairy_companion.autotest");
    private static int t;

    private ClientAutoTest() {}

    private static void cmd(Minecraft mc, String c) {
        var server = mc.getSingleplayerServer();
        ServerPlayer sp = server.getPlayerList().getPlayer(mc.player.getUUID());
        server.execute(() -> server.getCommands().performPrefixedCommand(sp.createCommandSourceStack().withPermission(4), c));
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name + ".png", mc.getMainRenderTarget(), m -> FairyCompanionLog.info("screenshot " + name));
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post e) {
        if (!ENABLED) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.getSingleplayerServer() == null) return;
        t++;
        if (t >= 120 && t < 260 && t % 2 == 0) cmd(mc, "tp @s ~0.25 ~ ~-0.1"); // walk along so it has to follow
        switch (t) {
            case 20 -> {
                mc.options.hideGui = false;
                cmd(mc, "gamerule doDaylightCycle false");
                cmd(mc, "gamerule doMobSpawning false");
                cmd(mc, "weather clear");
                cmd(mc, "time set midnight");
                cmd(mc, "tp @s 0 -60 0 -70 20");
                cmd(mc, "fill -12 -61 -12 12 -61 12 minecraft:grass_block");
                cmd(mc, "fill -12 -60 -12 12 -50 12 minecraft:air");
                cmd(mc, "setblock 2 -60 -3 minecraft:chest");
                cmd(mc, "setblock -2 -60 -2 minecraft:poppy");
                cmd(mc, "setblock -3 -60 1 minecraft:dandelion");
                cmd(mc, "setblock 3 -60 2 minecraft:oak_fence");
                cmd(mc, "setblock 4 -60 -1 minecraft:lantern");
                cmd(mc, "fairy summon");
            }
            case 30 -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            case 90 -> shot(mc, "fc_01_night_follow_still");
            case 200 -> shot(mc, "fc_03_night_walking");
            case 260 -> shot(mc, "fc_04_night_walking_more");
            case 280 -> { cmd(mc, "fairy color #FF66CC"); cmd(mc, "fairy name Pip"); }
            case 330 -> shot(mc, "fc_05_pink_named");
            case 340 -> { cmd(mc, "tp @s ~ ~ ~ 90 10"); mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT); }
            case 520 -> shot(mc, "fc_06_idle_front");
            case 700 -> shot(mc, "fc_07_idle_front_later");
            case 710 -> cmd(mc, "time set noon");
            case 760 -> shot(mc, "fc_08_day");
            case 770 -> { cmd(mc, "time set midnight"); mc.options.setCameraType(CameraType.FIRST_PERSON); cmd(mc, "tp @s ~ ~ ~ 0 30"); }
            case 830 -> shot(mc, "fc_09_first_person_light_on");
            case 840 -> cmd(mc, "fairy light off");
            case 900 -> shot(mc, "fc_10_first_person_light_off");
            case 920 -> mc.stop();
            default -> {}
        }
    }
}
