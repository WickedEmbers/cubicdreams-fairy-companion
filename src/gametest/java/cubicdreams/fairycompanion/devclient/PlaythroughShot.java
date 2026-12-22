package cubicdreams.fairycompanion.devclient;

import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.FairyData;
import cubicdreams.fairycompanion.entity.FairyEntity;
import cubicdreams.fairycompanion.entity.FairyManager;
import cubicdreams.fairycompanion.net.FairyActionPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;
import java.util.function.Consumer;

/**
 * Development only: plays a world for a while in a real client, in two sittings. FAIRY_PLAY=before makes a flat world with a
 * small fairy household and writes down her saved data; FAIRY_PLAY=after opens it again (with a newer build), writes the
 * data down again and tries rewards, the thief, the map waypoints and the journal. Results: run/play_*.txt and screenshots.
 */
@EventBusSubscriber(modid = FairyCompanion.MODID, value = Dist.CLIENT)
public final class PlaythroughShot {
    private PlaythroughShot() {}
    static final String MODE = System.getenv("FAIRY_PLAY");
    private static int t, title;

    private static void server(Consumer<ServerPlayer> job) {
        var mc = Minecraft.getInstance();
        var server = mc.getSingleplayerServer();
        var id = mc.player.getUUID();
        server.execute(() -> { try { job.accept(server.getPlayerList().getPlayer(id)); } catch (Throwable e) { say("ERROR " + e); e.printStackTrace(); } });
    }
    private static void cmd(String c) { server(p -> p.server.getCommands().performPrefixedCommand(p.createCommandSourceStack().withPermission(4), c)); }
    private static void shot(String name) { var mc = Minecraft.getInstance(); Screenshot.grab(mc.gameDirectory, "play_" + name + ".png", mc.getMainRenderTarget(), m -> {}); }
    private static void say(String s) { System.out.println("FC-PLAY " + MODE + " " + s); }
    private static void send(byte action) { PacketDistributor.sendToServer(new FairyActionPayload(action, "")); }

    private static int gold(ServerPlayer p) {
        int n = p.getInventory().countItem(Items.GOLD_INGOT);
        for (var e : p.serverLevel().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(32))) if (e.getItem().is(Items.GOLD_INGOT)) n += e.getItem().getCount();
        return n;
    }
    private static void dump(ServerPlayer p, String file) {
        FairyData d = p.getData(FairyCompanion.FAIRY_DATA);
        var tag = FairyData.CODEC.encodeStart(p.registryAccess().createSerializationContext(NbtOps.INSTANCE), d).getOrThrow();
        try { java.nio.file.Files.writeString(java.nio.file.Path.of(file), new net.minecraft.nbt.SnbtPrinterTagVisitor().visit(tag)); }
        catch (java.io.IOException e) { say("ERROR " + e); }
        say("dumped " + d.roster().size() + " fairies, " + d.marks().size() + " places, houses " + cubicdreams.fairycompanion.data.FairyWorldData.get(p.server).houses.values());
    }
    private static FairyEntity rich(ServerPlayer p) {
        for (FairyEntity f : FairyManager.all(p)) if (!p.getData(FairyCompanion.FAIRY_DATA).profile(f.getProfileId()).finds().isEmpty()) return f;
        return null;
    }
    private static void reward(ServerPlayer p) {
        FairyManager.updateLeader(p, q -> q.withFinds(List.of(new ItemStack(Items.GOLD_INGOT, 3))));
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post e) {
        if (MODE == null) return;
        var mc = Minecraft.getInstance();
        mc.options.pauseOnLostFocus = false;
        if (mc.level == null) {
            if (MODE.equals("after") && mc.screen != null && mc.getOverlay() == null && ++title % 100 == 0) {
                say("waiting at " + mc.screen.getClass().getSimpleName() + " " + mc.screen.getTitle().getString());
                if (title == 100) mc.createWorldOpenFlows().openWorld("fairytest", () -> say("ERROR the world didn't open"));
            }
            if (MODE.equals("before") && mc.screen != null && mc.getOverlay() == null && ++title == 60) {
                say("creating the world");
                var rules = new GameRules();
                rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
                rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
                mc.createWorldOpenFlows().createFreshLevel("fairytest", new LevelSettings("fairytest", GameType.SURVIVAL, false, Difficulty.NORMAL, true, rules, WorldDataConfiguration.DEFAULT),
                        new WorldOptions(42, false, false), r -> r.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(), mc.screen);
            }
            return;
        }
        if (mc.player == null || mc.getSingleplayerServer() == null || mc.getOverlay() != null) return;
        t++;
        if (MODE.equals("before")) before(mc); else after(mc);
    }

    private static void before(Minecraft mc) {
        switch (t) {
            case 40 -> {
                cmd("time set 18000"); cmd("fairy summon"); cmd("fairy name Pip"); cmd("fairy points add 9");
                for (String b : new String[]{"healing", "healing", "healing", "combat", "explorer", "explorer", "training"}) cmd("fairy learn " + b);
                server(p -> { FairyManager.befriend(p, 0x99E6FF); FairyManager.befriend(p, 0xFFD966); });
            }
            case 80 -> server(PlaythroughShot::reward);
            case 140, 180, 220 -> send(FairyActionPayload.STOP);
            case 260 -> server(p -> say("gold after three Stops, before collecting the promised 3: " + gold(p)));
            case 270 -> server(p -> { var f = rich(p); if (f != null) cubicdreams.fairycompanion.entity.FairyTrips.giveFinds(p, f); });
            case 300 -> server(p -> say("gold in all after collecting (3 is right): " + gold(p)));
            case 310 -> { cmd("clear @s minecraft:gold_ingot"); cmd("kill @e[type=item]"); }
            case 320 -> server(p -> {
                BlockPos at = p.blockPosition().offset(6, 0, 0);
                p.serverLevel().setBlock(at, cubicdreams.fairycompanion.block.FairyBlocks.FAIRY_HOUSE.get().defaultBlockState(), 3);
                ((cubicdreams.fairycompanion.block.FairyHouseBlockEntity) p.serverLevel().getBlockEntity(at)).setOwner(p.getUUID());
                cubicdreams.fairycompanion.entity.FairyHouse.placed(p, p.serverLevel(), at);
                reward(p);
            });
            case 330 -> { cmd("fairy mark base"); cmd("tp @s ~-20 ~ ~10"); }
            case 350 -> { cmd("fairy mark mine"); cmd("tp @s ~20 ~ ~-10"); }
            case 420 -> shot("before");
            case 430 -> server(p -> dump(p, "play_before.txt"));
            case 450 -> { say("done"); mc.stop(); }
            default -> {}
        }
    }

    private static void after(Minecraft mc) {
        switch (t) {
            case 5 -> server(p -> dump(p, "play_after.txt"));
            case 60 -> { waypoints(); shot("after"); }
            case 70 -> { mc.player.setYRot(-90); mc.player.setXRot(0); }
            case 90 -> shot("house_beacon");
            case 100 -> { mc.player.setYRot(63); }
            case 115 -> shot("mine_beacon");
            case 120 -> openMap();
            case 200 -> shot("map");
            case 205 -> mc.setScreen(null);
            case 210, 240, 270 -> send(FairyActionPayload.STOP);
            case 300 -> server(p -> say("gold after three Stops, before collecting the promised 3: " + gold(p)));
            case 310 -> server(p -> { var f = rich(p); if (f == null) say("ERROR nobody holds a reward"); else cubicdreams.fairycompanion.entity.FairyTrips.giveFinds(p, f); });
            case 330 -> server(p -> say("gold in all after collecting (3 is right): " + gold(p)));
            case 340 -> server(p -> {
                FairyManager.updateLeader(p, q -> q.withExtra("enemy", "minecraft:zombie").withExtra("favourite", "minecraft:apple"));
                cubicdreams.fairycompanion.entity.FairyQuests.NEMESIS_MIN = 5; cubicdreams.fairycompanion.entity.FairyQuests.NEMESIS_MAX = 8;
                say("thief quest started: " + cubicdreams.fairycompanion.entity.FairyQuests.startNemesis(p, FairyManager.get(p)));
            });
            case 380 -> {
                for (var en : mc.level.entitiesForRendering()) if (en instanceof net.minecraft.world.entity.monster.Zombie z) {
                    say("client sees the thief holding " + z.getMainHandItem());
                    mc.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, z.position().add(0, 1, 0));
                }
            }
            case 384 -> shot("thief");
            case 390 -> cmd("kill @e[type=minecraft:zombie]");
            case 440 -> server(p -> { var q = cubicdreams.fairycompanion.entity.FairyQuests.of(p); var it = q == null ? null : p.serverLevel().getEntity(q.target); say("after the thief is gone: " + it); if (it != null) p.teleportTo(it.getX(), it.getY(), it.getZ()); });
            case 500 -> server(p -> say("quest finished: " + (cubicdreams.fairycompanion.entity.FairyQuests.of(p) == null)));
            case 510 -> cmd("fairy journal");
            case 540 -> shot("journal");
            case 545 -> mc.setScreen(null);
            case 550 -> { cmd("fairy mark camp"); }
            case 570 -> waypoints();
            case 575 -> cmd("fairy unmark camp");
            case 595 -> waypoints();
            case 610 -> { say("done"); mc.stop(); }
            default -> {}
        }
    }

    /** What the server sent, and what JourneyMap itself holds (asked by reflection: the dev build doesn't depend on it). */
    private static void waypoints() {
        try {
            Class<?> link = Class.forName("cubicdreams.fairycompanion.client.ClientWaypoints");
            say("sent by the server: " + ((List<?>) link.getField("current").get(null)).size() + ", link active: " + (link.getField("listener").get(null) != null));
            Object api = null;
            Class<?> impl = Class.forName("journeymap.api.client.impl.ClientAPI");
            for (var f : impl.getFields()) if (f.getType() == impl) api = f.get(null);
            if (api == null) api = impl.getEnumConstants()[0];
            var names = new java.util.TreeSet<String>();
            for (Object w : (List<?>) impl.getMethod("getWaypoints", String.class).invoke(api, FairyCompanion.MODID)) names.add(w.getClass().getMethod("getName").invoke(w) + " " + w.getClass().getMethod("getBlockPos").invoke(w));
            say("JourneyMap holds: " + names);
        } catch (Throwable e) { say("JourneyMap: " + e); }
    }
    private static void openMap() {
        try {
            Class<?> ui = Class.forName("journeymap.client.ui.UIManager");
            ui.getMethod("getOrOpenFullscreenMap").invoke(ui.getField("INSTANCE").get(null));
        } catch (Throwable e) { say("map: " + e); }
    }
}
