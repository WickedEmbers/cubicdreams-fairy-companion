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
                cmd(mc, "effect give @s minecraft:resistance infinite 4 true");
                cmd(mc, "effect give @s minecraft:regeneration infinite 2 true");
                cmd(mc, "tp @s 0 -60 100 0 10");
                cmd(mc, "fairy summon");
                cmd(mc, "fairy color #FF66CC");
                cmd(mc, "fairy name Pip");
                cmd(mc, "xp add @s 100 levels");
                cmd(mc, "fairy feed 60");
            }
            // one zombie sneaking up from behind
            case 80 -> { mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT); cmd(mc, "summon zombie 0 -60 90"); }
            case 110 -> shot(mc, "fc4_01_zombie_behind");
            case 125 -> shot(mc, "fc4_02_zombie_behind_later");
            case 140 -> shot(mc, "fc4_03_zombie_behind_close");
            case 160 -> cmd(mc, "kill @e[type=zombie]");
            // three at once, one of them a creeper
            case 200 -> {
                cmd(mc, "tp @s 30 -60 100 0 10");
                cmd(mc, "summon zombie 26 -60 90");
                cmd(mc, "summon zombie 34 -60 89");
                cmd(mc, "summon skeleton 30 -60 86");
            }
            case 240 -> shot(mc, "fc4_04_several");
            case 260 -> shot(mc, "fc4_05_several_later");
            case 290 -> mc.stop();
            default -> {}
        }
    }
}
