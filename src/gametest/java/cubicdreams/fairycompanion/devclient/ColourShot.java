package cubicdreams.fairycompanion.devclient;

import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.client.FairyRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Development only (never shipped): old and new wild-fairy colours side by side, night and day, three centre strengths. */
@EventBusSubscriber(modid = FairyCompanion.MODID, value = Dist.CLIENT)
public final class ColourShot {
    private static final boolean ENABLED = System.getenv("FAIRY_COLOUR_SHOT") != null;
    private static final int[] OLD = {0xFFB3E6, 0xB3F0FF, 0xFFF2B3, 0xC9FFB3, 0xD9C2FF, 0xFFD1B3};
    private static final int[] NEW = {0x1FC7C0, 0xFF5CB8, 0xFFD21F, 0x2E6BFF, 0x9B4DFF, 0xFFC08A};
    private static int t;

    private ColourShot() {}

    private static void cmd(Minecraft mc, String c) {
        var server = mc.getSingleplayerServer();
        ServerPlayer sp = server.getPlayerList().getPlayer(mc.player.getUUID());
        server.execute(() -> server.getCommands().performPrefixedCommand(sp.createCommandSourceStack().withPermission(4), c));
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name + ".png", mc.getMainRenderTarget(), m -> {});
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post e) {
        if (!ENABLED) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.getSingleplayerServer() == null) return;
        t++;
        switch (t) {
            case 20 -> {
                mc.options.hideGui = true;
                for (String c : new String[]{"gamerule doDaylightCycle false", "gamerule doMobSpawning false", "weather clear", "time set midnight",
                        "gamemode creative", "kill @e[type=!minecraft:player]", "fill -14 245 -14 16 245 8 minecraft:grass_block",
                        "fill -14 246 -14 16 252 8 minecraft:air", "tp @s 1.7 246 2 180 0"}) cmd(mc, c);
            }
            case 40 -> {
                var server = mc.getSingleplayerServer();
                server.execute(() -> {
                    var lvl = server.overworld();
                    for (int row = 0; row < 2; row++) for (int i = 0; i < 6; i++) {
                        var w = FairyCompanion.WILD_FAIRY.get().create(lvl);
                        w.moveTo(0.2 + i * 0.6, row == 0 ? 247.95 : 247.3, 0.2, 0, 0);
                        w.setNoAi(true);
                        w.setColor((row == 0 ? OLD : NEW)[i]);
                        lvl.addFreshEntity(w);
                    }
                });
            }
            case 60 -> mc.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, new net.minecraft.world.phys.Vec3(1.7, 247.62, 0.2));
            case 80 -> shot(mc, "night_centre_60");
            case 82 -> FairyRenderer.centreLift = 0.3F;
            case 86 -> shot(mc, "night_centre_30");
            case 88 -> FairyRenderer.centreLift = 0F;
            case 92 -> shot(mc, "night_centre_0");
            case 94 -> { FairyRenderer.centreLift = 0.6F; cmd(mc, "time set noon"); }
            case 120 -> shot(mc, "day_centre_60");
            case 122 -> FairyRenderer.centreLift = 0.3F;
            case 126 -> shot(mc, "day_centre_30");
            case 128 -> FairyRenderer.centreLift = 0F;
            case 132 -> shot(mc, "day_centre_0");
            case 150 -> mc.stop();
            default -> {}
        }
    }
}
