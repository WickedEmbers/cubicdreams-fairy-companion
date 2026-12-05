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
        switch (t) {
            case 20 -> {
                cmd(mc, "gamerule doDaylightCycle false");
                cmd(mc, "gamerule doMobSpawning false");
                cmd(mc, "gamemode survival");
                cmd(mc, "difficulty normal");
                cmd(mc, "gamerule sendCommandFeedback false");
                cmd(mc, "weather clear");
                cmd(mc, "time set midnight");
                                                cmd(mc, "tp @s 0 -60 100 0 10");
                cmd(mc, "fairy summon");
                cmd(mc, "fairy color #FF66CC");
                cmd(mc, "fairy name Pip");
                cmd(mc, "xp add @s 120 levels");
                cmd(mc, "fairy feed 60");
            }
            // wild fairies drifting about, and a Fairy Jar in hand
            case 60 -> {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                cmd(mc, "tp @s 0 -60 100 0 5");
                cmd(mc, "fill -6 -60 103 6 -60 112 minecraft:poppy");
                cmd(mc, "summon cubicdreams_fairy_companion:wild_fairy 0 -58 106 {Color:16758758}");
                cmd(mc, "summon cubicdreams_fairy_companion:wild_fairy -3 -59 108 {Color:11792639}");
                cmd(mc, "summon cubicdreams_fairy_companion:wild_fairy 3 -58.5 109 {Color:16773811}");
                cmd(mc, "summon cubicdreams_fairy_companion:wild_fairy 1 -59.2 104 {Color:13238271}");
                cmd(mc, "give @s cubicdreams_fairy_companion:fairy_jar[minecraft:custom_data={Color:13238271}]");
            }
            case 140 -> shot(mc, "fc7_01_wild_fairies");
            case 200 -> shot(mc, "fc7_02_wild_fairies_later");
            case 230 -> mc.stop();
            default -> {}
        }
    }
}
