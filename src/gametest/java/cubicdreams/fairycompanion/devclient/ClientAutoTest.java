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
            // a fatal hit: the fairy brings you back for 50 levels
            case 60 -> { mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT); cmd(mc, "damage @s 100 minecraft:generic"); }
            case 64 -> shot(mc, "fc6_01_revived");
            case 75 -> shot(mc, "fc6_02_revived_later");
            // with a totem the totem goes first and no levels are spent
            case 110 -> cmd(mc, "item replace entity @s weapon.offhand with minecraft:totem_of_undying");
            case 120 -> cmd(mc, "damage @s 100 minecraft:generic");
            case 130 -> shot(mc, "fc6_03_totem_first");
            case 160 -> mc.stop();
            default -> {}
        }
    }
}
