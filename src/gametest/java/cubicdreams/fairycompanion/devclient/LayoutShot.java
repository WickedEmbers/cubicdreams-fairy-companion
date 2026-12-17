package cubicdreams.fairycompanion.devclient;

import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.FairyTree;
import cubicdreams.fairycompanion.entity.FairyManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * Development only (never shipped; 1.0.4): env FAIRY_LAYOUT_SHOT. In the quick-play world, gives the fairy long names, every skill,
 * a long nemesis and favourite, a full roster, marks and fetch list, then screenshots each menu tab (layout_N.png) and quits.
 */
@EventBusSubscriber(modid = FairyCompanion.MODID, value = Dist.CLIENT)
public final class LayoutShot {
    private static final boolean ENABLED = System.getenv("FAIRY_LAYOUT_SHOT") != null;
    private static int t;

    private LayoutShot() {}

    private static ServerPlayer sp(Minecraft mc) { return mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID()); }

    private static void cmd(Minecraft mc, String c) {
        var server = mc.getSingleplayerServer();
        server.execute(() -> server.getCommands().performPrefixedCommand(sp(mc).createCommandSourceStack().withPermission(4), c));
    }

    private static void server(Minecraft mc, java.util.function.Consumer<ServerPlayer> job) {
        var server = mc.getSingleplayerServer();
        server.execute(() -> job.accept(sp(mc)));
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name + ".png", mc.getMainRenderTarget(), m -> {});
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
                for (String c : new String[]{"gamerule doDaylightCycle false", "gamerule doMobSpawning false", "gamerule sendCommandFeedback false",
                        "weather clear", "time set noon", "gamemode creative", "fairy summon", "fairy name Sparklewing Moonberry Dewdrops",
                        "fairy points add 25"}) cmd(mc, c);
                for (FairyTree.Branch b : FairyTree.Branch.values()) for (int i = 0; i < 5; i++) cmd(mc, "fairy learn " + b.key());
                for (String m : new String[]{"the-very-long-mine-entrance-north", "home-base", "nether-portal-by-the-lake", "village", "witch-hut",
                        "ocean-monument-far-away", "desert-temple"}) cmd(mc, "fairy mark " + m);
                for (String i : new String[]{"minecraft:polished_blackstone_pressure_plate", "minecraft:dirt", "minecraft:rotten_flesh",
                        "minecraft:andesite", "minecraft:enchanted_golden_apple", "minecraft:cobblestone", "minecraft:gravel"}) cmd(mc, "fairy fetch ignore " + i);
            }
            case 40 -> server(mc, p -> {
                FairyManager.updateLeader(p, q -> q.withExtra("enemy", "minecraft:zombified_piglin")
                        .withExtra(cubicdreams.fairycompanion.entity.FairyFavourite.KEY, "minecraft:polished_blackstone_pressure_plate"));
                String[] names = {"Thistledown Featherlight", "Bramblewick Starshimmer", "Pip", "Honeysuckle Glimmerwing", "Moss", "Wisteria Dawnpetal",
                        "Clover Brightwater", "Juniper Mistvale"};
                for (int i = 0; i < names.length; i++) FairyManager.befriend(p, 0x55AAFF + i * 0x111100);
                var d = p.getData(FairyCompanion.FAIRY_DATA);
                int i = 0;
                for (var f : d.roster()) if (!f.id().equals(d.leaderProfile().id()) && i < names.length) { String n = names[i++]; FairyManager.updateFairy(p, f.id(), q -> q.withName(n)); }
                FairyManager.ensure(p);
            });
            case 60 -> cmd(mc, "fairy menu");
            case 80 -> shot(mc, "layout_0");
            default -> {
                if (t > 80 && t <= 80 + 6 * 20) {
                    int k = (t - 80) / 20;
                    if ((t - 80) % 20 == 1) clickTab(mc, k + 1);
                    if ((t - 80) % 20 == 0) shot(mc, "layout_" + k);
                }
                if (t == 210) { System.out.println("LAYOUTSHOT done"); mc.stop(); }
            }
        }
    }
}
