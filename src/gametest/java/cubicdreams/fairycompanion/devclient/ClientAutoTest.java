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

    /** Runs something on the server with this player's fairy. */
    private static void server(Minecraft mc, java.util.function.Consumer<cubicdreams.fairycompanion.entity.FairyEntity> job) {
        var server = mc.getSingleplayerServer();
        ServerPlayer sp = server.getPlayerList().getPlayer(mc.player.getUUID());
        server.execute(() -> { var f = cubicdreams.fairycompanion.entity.FairyManager.get(sp); if (f != null) job.accept(f); });
    }

    private static void lookAtFairy(Minecraft mc) {
        for (var e : mc.level.entitiesForRendering())
            if (e instanceof cubicdreams.fairycompanion.entity.FairyEntity f && f.distanceTo(mc.player) < 16) {
                mc.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, f.getBoundingBox().getCenter());
                return;
            }
    }

    private static void clickTab(Minecraft mc, int i) {
        var s = mc.screen;
        if (s == null) return;
        int left = (s.width - 360) / 2, top = (s.height - 222) / 2;
        s.mouseClicked(left + 5 + i * 50 + 24, top + 12, 0);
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
                cmd(mc, "kill @e[type=cubicdreams_fairy_companion:wild_fairy]");
                cmd(mc, "tp @s 0 -60 100 0 10");
                cmd(mc, "fairy summon");
                cmd(mc, "fairy color #FF66CC");
                cmd(mc, "fairy name Pip");
                cmd(mc, "fairy forget");
                cmd(mc, "fairy points add 7");
                for (String b : new String[]{"healing", "healing", "healing", "combat", "explorer", "explorer", "training"}) cmd(mc, "fairy learn " + b);
            }
            // close up: it stops and looks back when you look at it
            case 80 -> lookAtFairy(mc);
            case 100 -> lookAtFairy(mc);
            case 110 -> lookAtFairy(mc);
            case 120 -> shot(mc, "fc9_01_fairy_night");
            case 130 -> { cmd(mc, "time set noon"); lookAtFairy(mc); }
            case 160 -> { lookAtFairy(mc); shot(mc, "fc9_02_fairy_day"); }
            // a red alert flash, then it fades back
            case 170 -> { server(mc, f -> f.flashColor(cubicdreams.fairycompanion.entity.FairyEntity.ALERT_MONSTER)); lookAtFairy(mc); }
            case 180 -> shot(mc, "fc9_03_alert_red");
            case 190 -> server(mc, f -> f.flashColor(cubicdreams.fairycompanion.entity.FairyEntity.ALERT_FIND));
            case 200 -> { lookAtFairy(mc); shot(mc, "fc9_04_alert_find"); }
            // a wild fairy with a wish bubble
            case 205 -> server(mc, f -> {
                var sp = f.getOwner();
                var w = FairyCompanion.WILD_FAIRY.get().create(sp.serverLevel());
                w.moveTo(sp.getX() + 1.5, sp.getEyeY() - 0.2, sp.getZ() - 2.5, 0, 0);
                w.setColor(0xB3F0FF);
                sp.serverLevel().addFreshEntity(w);
                w.befriendBy(sp);
            });
            case 240 -> { for (var en : mc.level.entitiesForRendering()) if (en instanceof cubicdreams.fairycompanion.entity.WildFairyEntity w) mc.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, w.position()); }
            case 250 -> shot(mc, "fc9_04b_wild_wish");
            case 255 -> cmd(mc, "kill @e[type=cubicdreams_fairy_companion:wild_fairy]");
            // sad: droopy and dim
            case 270 -> { cmd(mc, "time set midnight"); server(mc, f -> cubicdreams.fairycompanion.entity.FairyManager.updateLeader(f.getOwner(), q -> q.withHappiness(5))); }
            case 320 -> lookAtFairy(mc);
            case 330 -> shot(mc, "fc9_05_sad");
            // the menu, all seven tabs, with two more fairies
            case 335 -> {
                for (String m : new String[]{"mine-entrance", "base", "nether-portal", "village", "witch-hut"}) cmd(mc, "fairy mark " + m);
                for (String i : new String[]{"minecraft:cobblestone", "minecraft:dirt", "minecraft:rotten_flesh", "minecraft:andesite"}) cmd(mc, "fairy fetch ignore " + i);
                cmd(mc, "fairy guide spawn");
                server(mc, f -> { cubicdreams.fairycompanion.entity.FairyManager.befriend(f.getOwner(), 0x99E6FF); cubicdreams.fairycompanion.entity.FairyManager.befriend(f.getOwner(), 0xFFD966); });
            }
            case 340 -> cmd(mc, "fairy menu");
            case 360 -> shot(mc, "fc9_06_menu_fairy");
            case 370 -> clickTab(mc, 1);
            case 380 -> shot(mc, "fc9_07_menu_fairies");
            case 390 -> clickTab(mc, 2);
            case 400 -> shot(mc, "fc9_08_menu_toggles");
            case 410 -> clickTab(mc, 3);
            case 420 -> shot(mc, "fc9_09_menu_places");
            case 430 -> clickTab(mc, 4);
            case 440 -> shot(mc, "fc9_10_menu_find");
            case 450 -> clickTab(mc, 5);
            case 460 -> shot(mc, "fc9_11_menu_fetch");
            case 470 -> clickTab(mc, 6);
            case 485 -> shot(mc, "fc9_12_menu_tree");
            case 500 -> mc.stop();
            default -> {}
        }
    }
}
