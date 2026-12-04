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
        if (t >= 570 && t < 600) cmd(mc, "tp @s ~0.06 ~ ~"); // edge toward the lava
        if (t >= 690 && t < 716) cmd(mc, "tp @s ~0.1 ~ ~"); // edge toward the drop
        switch (t) {
            case 20 -> {
                cmd(mc, "gamerule doDaylightCycle false");
                cmd(mc, "gamerule doMobSpawning false");
                cmd(mc, "gamemode survival"); // hazard warnings are off in creative
                cmd(mc, "gamerule sendCommandFeedback false");
                cmd(mc, "weather clear");
                cmd(mc, "time set midnight");
                cmd(mc, "tp @s 0 -60 0 -70 20");
                cmd(mc, "give @s cubicdreams_fairy_companion:fairy_bottle");
                cmd(mc, "fairy summon");
                cmd(mc, "fairy color #FF66CC");
                cmd(mc, "fairy name Pip");
                cmd(mc, "xp add @s 100 levels");
                cmd(mc, "fairy feed 60");
            }
            // dark-spot finder in a closed stone room
            case 60 -> {
                cmd(mc, "fill 40 -61 -6 52 -55 6 minecraft:stone hollow");
                cmd(mc, "tp @s 50 -60 0 90 35");
                cmd(mc, "item replace entity @s weapon.mainhand with minecraft:torch");
            }
            case 200 -> shot(mc, "fc3_01_dark_spots");
            case 220 -> { cmd(mc, "setblock 44 -60 -3 minecraft:torch"); cmd(mc, "setblock 44 -60 3 minecraft:torch"); }
            case 300 -> shot(mc, "fc3_02_after_two_torches");
            // highlight: a small diamond vein behind stone
            case 320 -> {
                cmd(mc, "item replace entity @s weapon.mainhand with minecraft:air");
                cmd(mc, "fill 23 -61 -3 26 -57 3 minecraft:stone");
                cmd(mc, "setblock 24 -60 0 minecraft:diamond_ore");
                cmd(mc, "setblock 24 -59 0 minecraft:diamond_ore");
                cmd(mc, "setblock 24 -60 1 minecraft:diamond_ore");
                cmd(mc, "tp @s 30 -60 0 90 15");
            }
            case 440 -> shot(mc, "fc3_03_vein_highlight");
            case 520 -> shot(mc, "fc3_04_vein_highlight_later");
            // lava beside the path
            case 540 -> {
                cmd(mc, "fill 2 -61 29 4 -61 33 minecraft:lava");
                cmd(mc, "tp @s -1.5 -60 31.5 -90 30");
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            }
            case 600 -> shot(mc, "fc3_05_lava_warning");
            case 615 -> shot(mc, "fc3_05b_lava_warning");
            // a tall ledge
            case 640 -> {
                cmd(mc, "fill -20 -61 40 -16 -45 44 minecraft:stone");
                cmd(mc, "tp @s -19.5 -44 42.5 -90 40");
            }
            case 724 -> shot(mc, "fc3_06_drop_warning");
            case 738 -> shot(mc, "fc3_06b_drop_warning");
            // fetching
            case 760 -> {
                cmd(mc, "tp @s 0.5 -60 60.5 0 25");
                cmd(mc, "summon item 0.5 -60 68.5 {Item:{id:\"minecraft:diamond\",count:1},PickupDelay:0}");
            }
            case 790 -> shot(mc, "fc3_07_fetch_a");
            case 805 -> shot(mc, "fc3_07b_fetch");
            case 850 -> shot(mc, "fc3_08_fetch_b");
            case 880 -> shot(mc, "fc3_09_fetch_c");
            case 920 -> mc.stop();
            default -> {}
        }
    }
}
