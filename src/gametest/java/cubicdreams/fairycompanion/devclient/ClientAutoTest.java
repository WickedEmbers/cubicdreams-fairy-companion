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
        if (t >= 1300 && t < 1420 && t % 2 == 0) cmd(mc, "tp @s ~ ~ ~-0.2"); // walk home behind the guide
        switch (t) {
            case 20 -> {
                mc.options.hideGui = false;
                cmd(mc, "gamerule doDaylightCycle false");
                cmd(mc, "gamerule doMobSpawning false");
                cmd(mc, "gamerule sendCommandFeedback false");
                cmd(mc, "weather clear");
                cmd(mc, "time set midnight");
                cmd(mc, "tp @s 0 -60 0 -70 20");
                cmd(mc, "setblock 2 -60 -3 minecraft:chest");
                cmd(mc, "setblock -2 -60 -2 minecraft:poppy");
                cmd(mc, "setblock 3 -60 2 minecraft:oak_fence");
                cmd(mc, "setblock 4 -60 -1 minecraft:lantern");
                cmd(mc, "give @s cubicdreams_fairy_companion:fairy_bottle");
                cmd(mc, "fairy summon");
            }
            case 30 -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            case 200 -> shot(mc, "fc2_01_night_walking");
            case 280 -> { cmd(mc, "fairy color #FF66CC"); cmd(mc, "fairy name Pip"); }
            case 340 -> { cmd(mc, "tp @s ~ ~ ~ 90 10"); mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT); }
            case 520 -> shot(mc, "fc2_02_idle_front");
            // stage 2: level it up, then treasure sense
            case 540 -> { mc.options.setCameraType(CameraType.FIRST_PERSON); cmd(mc, "xp add @s 60 levels"); cmd(mc, "fairy feed 40"); }
            case 560 -> {
                cmd(mc, "tp @s 30 -60 0 90 25");
                cmd(mc, "fill 24 -61 -3 26 -58 3 minecraft:stone");
                cmd(mc, "setblock 25 -60 0 minecraft:diamond_ore");
            }
            case 700 -> shot(mc, "fc2_03_treasure_sense");
            case 760 -> shot(mc, "fc2_04_treasure_sense_later");
            // warning: an almost broken pickaxe
            case 800 -> cmd(mc, "item replace entity @s weapon.mainhand with minecraft:diamond_pickaxe[minecraft:damage=1558]");
            case 830 -> shot(mc, "fc2_05_warning");
            // wayfinder
            case 900 -> { cmd(mc, "item replace entity @s weapon.mainhand with cubicdreams_fairy_companion:fairy_bottle"); cmd(mc, "tp @s 30 -60 -40 180 15"); cmd(mc, "fairy mark home"); }
            case 920 -> cmd(mc, "tp @s 30 -60 0 180 15");
            case 1000 -> { mc.options.setCameraType(CameraType.THIRD_PERSON_BACK); cmd(mc, "fairy guide home"); }
            case 1100 -> shot(mc, "fc2_06_guiding");
            case 1360 -> shot(mc, "fc2_07_guiding_walk");
            case 1500 -> { mc.options.setCameraType(CameraType.FIRST_PERSON); }
            case 1520 -> shot(mc, "fc2_08_bottle_in_hand");
            case 1540 -> mc.stop();
            default -> {}
        }
    }
}
