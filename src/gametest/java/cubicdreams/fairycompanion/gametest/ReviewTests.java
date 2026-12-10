package cubicdreams.fairycompanion.gametest;

import cubicdreams.fairycompanion.Config;
import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.FairyProfile;
import cubicdreams.fairycompanion.data.FairyProfile.Trait;
import cubicdreams.fairycompanion.data.FairyTree;
import cubicdreams.fairycompanion.entity.FairyArch;
import cubicdreams.fairycompanion.entity.FairyExplorer;
import cubicdreams.fairycompanion.entity.FairyKnacks;
import cubicdreams.fairycompanion.entity.FairyManager;
import cubicdreams.fairycompanion.entity.FairyTraining;
import cubicdreams.fairycompanion.entity.FairyXp;
import cubicdreams.fairycompanion.entity.WildFairyEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

import static cubicdreams.fairycompanion.gametest.FairyGameTests.*;

/** 0.38.0: the full review (topics 1 to 13 and knacks). */
@GameTestHolder(FairyCompanion.MODID)
@PrefixGameTestTemplate(false)
public final class ReviewTests {
    private static final String ARENA = "arena";
    private static final InteractionHand MAIN = InteractionHand.MAIN_HAND;

    private static WildFairyEntity wildAt(GameTestHelper h, int x, int z) {
        return h.spawn(FairyCompanion.WILD_FAIRY.get(), new BlockPos(x, 1, z));
    }

    // ------------------------------------------------------------------ topic 1 and 2

    @GameTest(template = ARENA, timeoutTicks = 20)
    public static void fourOutAndNewDefaults(GameTestHelper h) {
        h.assertTrue(Config.MAX_OUT.getDefault() == 4, "four fairies out by default");
        h.assertTrue(Config.WILD_SPAWN_CHANCE.getDefault() == 0.25 && Config.WILD_GROUP_MAX.getDefault() == 2, "spawns: doubled chance, groups of 1 to 2");
        h.assertTrue(Config.CIRCLE_FAIRIES.getDefault() == 24 && Config.SHUN_MINUTES.getDefault() == 30 && Config.SHUN_MAX_MINUTES.getDefault() == 120, "circle crowd 24, shun 30 min, at most 2 h");
        h.assertTrue(Config.DEWDROP_PERCENT.getDefault().equals(List.of(5.0, 7.0, 9.0, 10.0, 12.0))
                && Config.DEWDROP_COOLDOWN.getDefault().equals(List.of(60, 50, 45, 35, 30)), "Dewdrop 5 to 12% every 60 to 30 s");
        h.assertTrue(Config.WARD_COOLDOWN.getDefault() == 90 && Config.WARD_SECONDS.getDefault() == 15 && Config.HEARTSONG_COOLDOWN.getDefault() == 60, "Ward 15 s every 90 s, Heartsong every 60 s");
        h.assertTrue(Config.SAFE_HAVEN_SECONDS.getDefault() == 600 && Config.SWARM_HEALTH.getDefault() == 0.35, "Safe haven 10 min, Swarm below 35%");
        h.assertTrue(Config.FIND_BIOME_RADIUS.getDefault().equals(List.of(3000, 4000, 6000, 8000, 10000))
                && Config.FIND_STRUCTURE_RADIUS.getDefault().equals(List.of(64, 64, 64, 80, 100)), "search radii");
        h.succeed();
    }

    @GameTest(template = ARENA, timeoutTicks = 300)
    public static void befriendByRightClickThenWalkAway(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        cubicdreams.fairycompanion.entity.FairyShun.clear(p);
        Config.IRON_BOTHERS.set(true);
        var w = wildAt(h, 9, 8);
        p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
        p.setItemInHand(MAIN, ItemStack.EMPTY);
        w.interact(p, MAIN);
        h.assertTrue(w.getFriend() == null, "not while you wear iron");
        p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, ItemStack.EMPTY);
        w.interact(p, MAIN);
        h.assertTrue(p.getUUID().equals(w.getFriend()), "an empty hand and no iron: she starts her game");
        p.setPos(p.getX() + 30, p.getY(), p.getZ());
        h.succeedWhen(() -> {
            h.assertTrue(w.getFriend() == null || w.isLeaving() || w.isRemoved(), "past 24 blocks she gives up");
            w.discard();
            FairyManager.remove(p);
            h.getLevel().removePlayerImmediately(p, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void catchingOneScattersTheRest(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        var a = wildAt(h, 9, 8);
        var b = wildAt(h, 11, 9);
        p.setItemInHand(MAIN, new ItemStack(Items.GLASS_BOTTLE));
        a.interact(p, MAIN);
        h.assertTrue(a.isRemoved(), "caught");
        h.assertTrue(WildFairyEntity.scares(p), "the others are scared of you for a while");
        b.discard();
        p.getInventory().clearContent();
        done(h, p);
    }

    // ------------------------------------------------------------------ topic 4: circle warnings

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void circleWarnsFirstThenGoesHostile(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 12);
        BlockPos at = new BlockPos(8, 0, 8);
        h.setBlock(at, cubicdreams.fairycompanion.block.FairyBlocks.HEART_STONE.get());
        var be = (cubicdreams.fairycompanion.block.HeartStoneBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(at));
        be.setNatural(true);
        boolean first = cubicdreams.fairycompanion.entity.FairyCircleWrath.offence(p, be, "break", false);
        boolean second = cubicdreams.fairycompanion.entity.FairyCircleWrath.offence(p, be, "break", false);
        boolean angry = be.angry();
        h.setBlock(at, Blocks.AIR);
        cubicdreams.fairycompanion.entity.FairyCircleWrath.forget(p);
        h.getLevel().getEntitiesOfClass(WildFairyEntity.class, new net.minecraft.world.phys.AABB(h.absolutePos(at)).inflate(30), wf -> wf.getFriend() == null).forEach(net.minecraft.world.entity.Entity::discard);
        h.assertTrue(!first && second && angry, "a warning first, then the circle swarms you: " + first + " " + second + " " + angry);
        done(h, p);
    }

    // ------------------------------------------------------------------ topic 6: XP

    @GameTest(template = ARENA, timeoutTicks = 20)
    public static void xpCurveLandsTheLastPointAtAboutSixteenHours(GameTestHelper h) {
        int total = 0;
        for (int k = 1; k <= FairyTree.NODES; k++) total += FairyTree.costOfPoint(k);
        h.assertTrue(total == 4600, "all 25 points take 4,600 XP: " + total);
        int five = 0;
        for (int k = 1; k <= 5; k++) five += FairyTree.costOfPoint(k);
        h.assertTrue(FairyTree.pointsFor(five) == 5 && five <= 600, "five points by ~560 XP (about 2 hours of busy play): " + five);
        h.assertTrue(Config.STARTING_POINTS.getDefault() == 0, "no free starting point");
        h.succeed();
    }

    @GameTest(template = ARENA, timeoutTicks = 20)
    public static void xpMultipliersAndTheTogetherCap(GameTestHelper h) {
        ServerPlayer p = player(h, 8, 1, 8);
        summon(p);
        double night = FairyXp.night(p) ? 2 : 1;
        FairyProfile sad = fairy(p).withHappiness(0).withTrait(Trait.SHY), glad = sad.withHappiness(100);
        h.assertTrue(Math.abs(FairyXp.multiplier(p, sad, FairyXp.Source.JOB, false) - 0.5 * night) < 1e-9, "x0.5 at no happiness");
        h.assertTrue(Math.abs(FairyXp.multiplier(p, glad, FairyXp.Source.JOB, false) - 1.5 * night) < 1e-9, "x1.5 at full happiness");
        h.assertTrue(Math.abs(FairyXp.multiplier(p, glad.withTrait(Trait.DILIGENT), FairyXp.Source.JOB, false) - 1.5 * night * 1.25) < 1e-9, "Diligent leans to jobs");
        h.assertTrue(Math.abs(FairyXp.multiplier(p, glad, FairyXp.Source.TIME, true) - 1.5 * night * 1.25) < 1e-9, "Shy leans to time close to you");
        FairyManager.updateLeader(p, q -> q.withHappiness(100).withTrait(Trait.SHY));
        int before = fairy(p).xp();
        FairyXp.earn(p, fairy(p).id(), FairyXp.Source.ACTIVITY, 10000);
        FairyXp.earn(p, fairy(p).id(), FairyXp.Source.FIGHT, 10000);
        int got = fairy(p).xp() - before;
        int cap = Config.TOGETHER_XP_CAP.get();
        h.assertTrue(got <= Math.ceil(cap * 1.5 * night * 1.25) + 1 && got >= cap, "together XP is capped per 10 minutes: " + got);
        done(h, p);
    }

    @GameTest(template = ARENA, timeoutTicks = 20)
    public static void aPlaceIsDiscoveredOnce(GameTestHelper h) {
        ServerPlayer p = player(h, 8, 1, 8);
        summon(p);
        int before = fairy(p).xp();
        FairyXp.checkDiscoveries(p);
        int once = fairy(p).xp();
        FairyXp.checkDiscoveries(p);
        h.assertTrue(once > before && fairy(p).xp() == once, "a new biome teaches her once: " + before + " -> " + once + " -> " + fairy(p).xp());
        h.assertTrue(FairyXp.seen(p).stream().anyMatch(s -> s.startsWith("b:")), "and it's remembered");
        done(h, p);
    }

    // ------------------------------------------------------------------ topic 7

    @GameTest(template = ARENA, timeoutTicks = 20)
    public static void bigJobRestShrinksWithHelpers(GameTestHelper h) {
        h.assertTrue(FairyTraining.restMinutes(64, 1) == 15, "one fairy, 64 blocks: 15 min (capped)");
        h.assertTrue(FairyTraining.restMinutes(64, 4) == 4, "four fairies: 16 / 4 = 4 min");
        h.assertTrue(FairyTraining.restMinutes(3, 4) == 1, "never below 1 min");
        h.assertTrue(Config.BIG_JOB_REACH.getDefault() == 32, "point up to 32 blocks away");
        h.succeed();
    }

    // ------------------------------------------------------------------ topic 9

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void lavaWarningsStartAtHazardsTwo(GameTestHelper h) {
        clearArena(h);
        h.setBlock(new BlockPos(9, -1, 8), Blocks.STONE);
        h.setBlock(new BlockPos(9, 0, 8), Blocks.LAVA);
        ServerPlayer p = player(h, 8, 1, 8);
        p.setOnGround(true);
        teach(p, FairyTree.Branch.HAZARDS, 1);
        summon(p);
        h.runAfterDelay(5, () -> {
            FairyManager.checkHazards(p);
            FairyManager.checkHazards(p);
            var f = FairyManager.get(p);
            h.assertTrue(f.getState() != cubicdreams.fairycompanion.entity.FairyEntity.State.HAZARD, "Hazards 1 warns about drops only, is " + f.getState());
            h.assertTrue(fairy(p).has(FairyTree.Ability.DARK_SPOTS) && !fairy(p).has(FairyTree.Ability.LAVA), "dark spots at Hazards 1, lava not yet");
            done(h, p);
        });
    }

    // ------------------------------------------------------------------ topic 10

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void oneSwarmForAllYourFairies(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        FairyManager.befriend(p, 0x8AF0E6);
        var d = p.getData(FairyCompanion.FAIRY_DATA);
        var first = d.profile(d.outIds().get(0));
        var f = FairyManager.entityOf(p, first.id());
        int daze = Config.SWARM_DAZE.get();
        Config.SWARM_DAZE.set(0); // don't daze the monsters of tests next door
        boolean came = cubicdreams.fairycompanion.entity.FairySwarm.call(p, f, first);
        Config.SWARM_DAZE.set(daze);
        h.assertTrue(came, "the Swarm comes");
        long now = p.server.overworld().getGameTime();
        for (var q : p.getData(FairyCompanion.FAIRY_DATA).roster()) h.assertTrue(!q.ready("swarm", now), "every fairy rests from it");
        cubicdreams.fairycompanion.entity.FairySwarm.finish(p);
        done(h, p);
    }

    // ------------------------------------------------------------------ topic 11

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void biomeSearchRunsInRings(GameTestHelper h) {
        ServerPlayer p = player(h, 8, 1, 8);
        var here = h.getLevel().getBiome(p.blockPosition()).unwrapKey().orElseThrow().location();
        BlockPos hit = FairyExplorer.searchNow(p, here, 200);
        h.assertTrue(hit != null && hit.distSqr(p.blockPosition().atY(hit.getY())) < 64 * 64, "the biome you stand in is found right here: " + hit);
        BlockPos none = FairyExplorer.searchNow(p, ResourceLocation.withDefaultNamespace("the_void"), 64);
        h.assertTrue(none == null, "a biome that isn't here: nothing");
        h.getLevel().getServer().getPlayerList(); // keep the player list touched (fake players)
        done(h, p);
    }

    // ------------------------------------------------------------------ knacks

    @GameTest(template = ARENA, timeoutTicks = 20)
    public static void knacksGoQuietOnceSheLearnsTheRealThing(GameTestHelper h) {
        ServerPlayer p = player(h, 8, 1, 8);
        summon(p);
        FairyManager.updateLeader(p, q -> q.withTrait(Trait.DILIGENT));
        h.assertTrue(FairyKnacks.active(fairy(p)), "a new Diligent fairy has her knack");
        teach(p, FairyTree.Branch.COMPANION, 1);
        h.assertTrue(!FairyKnacks.active(fairy(p)), "and loses it once she learns Fetch");
        for (Trait t : Trait.values()) h.assertTrue(FairyKnacks.realAbility(t).tier == 1, "every knack stands for a step-1 ability: " + t);
        done(h, p);
    }

    // ------------------------------------------------------------------ topic 12

    @GameTest(template = ARENA, timeoutTicks = 20)
    public static void nemesisComesFromWhereYouMetHer(GameTestHelper h) {
        var level = h.getLevel();
        BlockPos at = h.absolutePos(new BlockPos(8, 1, 8));
        var spawns = level.getBiome(at).value().getMobSettings().getMobs(MobCategory.MONSTER).unwrap().stream()
                .map(s -> BuiltInRegistries.ENTITY_TYPE.getKey(s.type).toString()).toList();
        for (int i = 0; i < 20; i++) {
            String id = FairyArch.homeEnemy(level, at, level.random);
            var type = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse(id));
            h.assertTrue(FairyArch.allowed(type), "a monster, never a boss: " + id);
            h.assertTrue(spawns.isEmpty() || spawns.contains(id), "one that spawns here: " + id + " in " + spawns);
        }
        h.succeed();
    }

    // ------------------------------------------------------------------ 0.39.0: topics 14, 15, 19 and the sounds (S2 to S5)

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void phantomsOneFairyEachEveryFiveSeconds(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        FairyManager.befriend(p, 0x8AF0E6);
        var a = h.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.PHANTOM, new BlockPos(8, 4, 13));
        var b = h.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.PHANTOM, new BlockPos(13, 4, 8));
        var c = h.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.PHANTOM, new BlockPos(3, 4, 8));
        h.runAfterDelay(2, () -> {
            h.assertTrue(FairyManager.all(p).size() == 2, "two fairies out: " + FairyManager.all(p).size());
            int pushed = cubicdreams.fairycompanion.entity.FairyHelpers.shooPhantoms(p);
            h.assertTrue(pushed == 2, "one phantom per fairy: " + pushed);
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyHelpers.shooPhantoms(p) == 0, "then each fairy waits");
            for (var ph : List.of(a, b, c)) h.assertTrue(ph.hasEffect(net.minecraft.world.effect.MobEffects.GLOWING), "every phantom near you glows");
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyHelpers.SHOO_TICKS == 100, "a 5 second wait");
            finishMobs(h, p, a, b, c);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void hopKeepsTheFallUnlessHazardsTwo(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 4, 8);
        summon(p);
        h.runAfterDelay(2, () -> {
            FairyManager.updateLeader(p, q -> q.withSparkle(50));
            p.setOnGround(false);
            p.fallDistance = 10;
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyHelpers.hop(p), "a hop");
            h.assertTrue(p.fallDistance == 10, "the fall so far still counts: " + p.fallDistance);
            cubicdreams.fairycompanion.entity.FairyHelpers.forget(p);
            teach(p, FairyTree.Branch.HAZARDS, 2);
            FairyManager.updateLeader(p, q -> q.withSparkle(50));
            p.fallDistance = 10;
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyHelpers.hop(p), "a hop with Hazards 2");
            h.assertTrue(p.fallDistance == 5, "half the fall is forgiven: " + p.fallDistance);
            p.fallDistance = 0;
            done(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void reunionNeverHalvesTheRingOrSafeHaven(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        teach(p, FairyTree.Branch.EXPLORER, 3);
        summon(p);
        cubicdreams.fairycompanion.entity.FairyGrave.startRecoveryForTest(p);
        h.assertTrue(cubicdreams.fairycompanion.entity.FairyGrave.recoveryActive(p), "after the reunion");
        h.assertTrue(cubicdreams.fairycompanion.entity.FairySpells.cooldown(p, 60) == 600, "other cooldowns are halved");
        h.assertTrue(cubicdreams.fairycompanion.entity.FairySpells.fullCooldown(Config.SAFE_HAVEN_SECONDS.get()) == 12000, "Safe haven keeps its 10 minutes");
        BlockPos spot = h.absolutePos(new BlockPos(3, 0, 3));
        p.setData(FairyCompanion.FAIRY_DATA, p.getData(FairyCompanion.FAIRY_DATA).withMark("glade", net.minecraft.core.GlobalPos.of(h.getLevel().dimension(), spot)));
        var err = FairyExplorer.ring(p, "place:mark:glade");
        h.assertTrue(err == null, "the ring works: " + (err == null ? "" : err.getString()));
        h.assertTrue(FairyExplorer.ringWaitMinutes(p) == 60, "and still rests a full hour: " + FairyExplorer.ringWaitMinutes(p));
        cubicdreams.fairycompanion.entity.FairyGrave.forgetAll();
        done(h, p);
    }

    @GameTest(template = ARENA, timeoutTicks = 20)
    public static void chatterSharesOneClockAndSpeedsUpGently(GameTestHelper h) {
        ServerPlayer p = player(h, 8, 1, 8);
        long m = cubicdreams.fairycompanion.Config.chatterMinutes() * 1200L;
        for (int i = 0; i < 30; i++) {
            long one = cubicdreams.fairycompanion.entity.FairyChatter.interval(p, 1), four = cubicdreams.fairycompanion.entity.FairyChatter.interval(p, 4);
            h.assertTrue(one >= m && one <= 2 * m, "one fairy: the usual wait: " + one);
            h.assertTrue(four >= m / 2 && four <= m, "four fairies: twice as chatty, not four times: " + four);
        }
        done(h, p);
    }

    @GameTest(template = ARENA, timeoutTicks = 20)
    public static void everyFairyHasHerOwnVoice(GameTestHelper h) {
        java.util.Set<Float> seen = new java.util.HashSet<>();
        for (int i = 0; i < 200; i++) {
            float v = cubicdreams.fairycompanion.entity.FairyPitch.of(java.util.UUID.randomUUID());
            h.assertTrue(v >= 1.039F && v <= 1.201F, "4 to 20 percent higher: " + v);
            seen.add(Math.round(v * 100) / 100F);
        }
        h.assertTrue(seen.size() == 5, "five voices: " + seen);
        var id = java.util.UUID.randomUUID();
        h.assertTrue(cubicdreams.fairycompanion.entity.FairyPitch.apply(FairyCompanion.SOUND_GIGGLE.get(), 1.0F, id) > 1.0F, "her voice is hers");
        h.assertTrue(cubicdreams.fairycompanion.entity.FairyPitch.apply(FairyCompanion.SOUND_GIGGLE.get(), 1.95F, id) <= 2.0F, "never above 2");
        for (var s : List.of(FairyCompanion.SOUND_BOOP, FairyCompanion.SOUND_HUM, FairyCompanion.SOUND_LAND, FairyCompanion.SOUND_TUNE_TIER, FairyCompanion.SOUND_ZAP))
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyPitch.apply(s.get(), 1.3F, id) == 1.3F, "tunes, taps and magic keep their pitch: " + s.getId());
        h.succeed();
    }

    @GameTest(template = ARENA, timeoutTicks = 20)
    public static void everySoundIsDefinedWithASubtitle(GameTestHelper h) {
        try (var in = ReviewTests.class.getResourceAsStream("/assets/cubicdreams_fairy_companion/sounds.json");
             var lang = ReviewTests.class.getResourceAsStream("/assets/cubicdreams_fairy_companion/lang/en_us.json")) {
            var json = com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(in)).getAsJsonObject();
            var en = com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(lang)).getAsJsonObject();
            for (var e : BuiltInRegistries.SOUND_EVENT.entrySet()) {
                var key = e.getKey().location();
                if (!key.getNamespace().equals(FairyCompanion.MODID) || key.getPath().startsWith("fx.")) continue;
                h.assertTrue(json.has(key.getPath()), "in sounds.json: " + key);
                String sub = json.getAsJsonObject(key.getPath()).get("subtitle").getAsString();
                h.assertTrue(en.has(sub), "with a subtitle: " + sub);
            }
            for (String fx : List.of("fx.flute", "fx.pling")) h.assertTrue(json.has(fx), "the tune notes: " + fx);
        } catch (java.io.IOException ex) { throw new RuntimeException(ex); }
        h.succeed();
    }
}
