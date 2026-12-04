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
                cmd(mc, "xp add @s 100 levels");
                cmd(mc, "fairy feed 60");
            }
            // low health: the fairy heals for XP
            case 60 -> { mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT); cmd(mc, "damage @s 14 minecraft:generic"); }
            case 70 -> shot(mc, "fc5_01_heal");
            case 76 -> shot(mc, "fc5_02_heal_later");
            // a zombie attacks: shield and zaps
            case 120 -> { cmd(mc, "effect give @s minecraft:regeneration infinite 3 true"); cmd(mc, "summon zombie 0 -60 102"); }
            case 170 -> shot(mc, "fc5_03_zap");
            case 185 -> shot(mc, "fc5_04_zap_later");
            case 200 -> shot(mc, "fc5_05_zap_more");
            case 230 -> mc.stop();
            default -> {}
        }
    }
}
