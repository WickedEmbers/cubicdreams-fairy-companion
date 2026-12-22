package cubicdreams.fairycompanion.devclient;

import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.FairyData;
import cubicdreams.fairycompanion.entity.FairyManager;
import cubicdreams.fairycompanion.net.FairyActionPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;

/** Development only: two real clients over LAN. FAIRY_LAN=host opens the world "fairytest" to LAN, FAIRY_LAN=guest joins it. */
@EventBusSubscriber(modid = FairyCompanion.MODID, value = Dist.CLIENT)
public final class LanShot {
    private LanShot() {}
    static final String MODE = System.getenv("FAIRY_LAN");
    private static final int PORT = 25599;
    private static int t, title, tries;

    private static void say(String s) { System.out.println("FC-LAN " + MODE + " " + s); }
    private static void shot(String name) { var mc = Minecraft.getInstance(); Screenshot.grab(mc.gameDirectory, "lan_" + MODE + "_" + name + ".png", mc.getMainRenderTarget(), m -> {}); }
    private static void command(String c) { Minecraft.getInstance().player.connection.sendCommand(c); }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post e) {
        if (MODE == null) return;
        var mc = Minecraft.getInstance();
        mc.options.pauseOnLostFocus = false;
        if (mc.level == null || mc.player == null) {
            if (mc.screen == null || mc.getOverlay() != null) return;
            title++;
            if (MODE.equals("host") && title == 100) mc.createWorldOpenFlows().openWorld("fairytest", () -> say("ERROR the world didn't open"));
            if (MODE.equals("guest") && title % 60 == 0) {
                if (mc.screen instanceof DisconnectedScreen d) {
                    var text = new StringBuilder();
                    for (var w : d.children()) if (w instanceof net.minecraft.client.gui.components.AbstractWidget a) text.append(a.getMessage().getString()).append(" | ");
                    say("not connected: " + d.getTitle().getString() + " | " + text);
                    if (!text.toString().contains("refused")) { shot("refused"); if (tries++ > 0) mc.stop(); return; }
                } else if (mc.screen instanceof ConnectScreen) return;
                ConnectScreen.startConnecting(new TitleScreen(), mc, new ServerAddress("127.0.0.1", PORT), new ServerData("lan", "127.0.0.1:" + PORT, ServerData.Type.LAN), false, null);
            }
            return;
        }
        t++;
        if (MODE.equals("host")) host(mc); else guest(mc);
    }

    private static ServerPlayer other(Minecraft mc) {
        for (var p : mc.getSingleplayerServer().getPlayerList().getPlayers()) if (!p.getUUID().equals(mc.player.getUUID())) return p;
        return null;
    }
    private static int seen;
    private static void host(Minecraft mc) {
        var server = mc.getSingleplayerServer();
        if (t == 20) server.execute(() -> { server.setUsesAuthentication(false); say("open to LAN: " + server.publishServer(GameType.SURVIVAL, true, PORT)); });
        if (t % 20 == 0) server.execute(() -> {
            var p = other(mc);
            if (p == null) { if (seen > 0) { say("the guest left"); mc.execute(mc::stop); } return; }
            seen++;
            if (seen == 1) say("joined: " + p.getGameProfile().getName());
            if (seen == 6) FairyManager.updateLeader(p, q -> q.withFinds(List.of(new ItemStack(Items.GOLD_INGOT, 3))));
            if (seen == 16) {
                FairyData mine = p.getData(FairyCompanion.FAIRY_DATA);
                say("guest's fairies " + mine.roster().size() + ", places " + mine.marks().keySet() + ", gold after Stop " + p.getInventory().countItem(Items.GOLD_INGOT));
                var f = FairyManager.get(p);
                cubicdreams.fairycompanion.entity.FairyTrips.giveFinds(p, f);
                say("gold after collecting (3 is right) " + p.getInventory().countItem(Items.GOLD_INGOT));
            }
        });
        if (seen == 14) shot("sees_guest");
        if (t > 3000) mc.stop();
    }

    private static void guest(Minecraft mc) {
        switch (t) {
            case 20 -> say("connected");
            case 40 -> { command("fairy summon"); }
            case 60 -> { command("fairy name Lumi"); command("fairy mark den"); }
            case 180, 210 -> PacketDistributor.sendToServer(new FairyActionPayload(FairyActionPayload.STOP, ""));
            case 240 -> {
                int n = 0;
                for (var en : mc.level.entitiesForRendering()) if (en instanceof cubicdreams.fairycompanion.entity.FairyEntity) n++;
                say("fairies in sight " + n);
                shot("world");
            }
            case 250 -> command("fairy journal");
            case 290 -> { say("screen: " + (mc.screen == null ? "none" : mc.screen.getClass().getSimpleName())); shot("journal"); mc.setScreen(null); }
            case 400 -> { say("done"); mc.stop(); }
            default -> {}
        }
    }
}
