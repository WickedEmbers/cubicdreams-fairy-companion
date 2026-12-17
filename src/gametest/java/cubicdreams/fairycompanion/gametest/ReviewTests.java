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
        h.assertTrue(Config.MAX_OUT.getDefault() == 5, "1.0.0: five fairies out by default (0.38.0 had four)");
        h.assertTrue(Config.WILD_SPAWN_CHANCE.getDefault() == 0.25 && Config.WILD_GROUP_MAX.getDefault() == 2, "spawns: doubled chance, groups of 1 to 2");
        h.assertTrue(Config.CIRCLE_FAIRIES.getDefault() == 24 && Config.SHUN_MINUTES.getDefault() == 30 && Config.SHUN_MAX_MINUTES.getDefault() == 120, "circle crowd 24, shun 30 min, at most 2 h");
        h.assertTrue(Config.DEWDROP_PERCENT.getDefault().equals(List.of(8.0, 9.0, 10.0, 11.0, 12.0))
                && Config.DEWDROP_COOLDOWN.getDefault().equals(List.of(45, 40, 35, 32, 30)), "Dewdrop 8 to 12% every 45 to 30 s");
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
        p.setPos(p.getX() + 40, p.getY(), p.getZ()); // 0.39.1: she follows, but not past 32 blocks
        h.succeedWhen(() -> {
            h.assertTrue(w.getFriend() == null || w.isLeaving() || w.isRemoved(), "left behind past 32 blocks she gives up");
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

    // ------------------------------------------------------------------ 0.39.1: play test 1

    @GameTest(template = ARENA, timeoutTicks = 40, batch = "rekindle")
    public static void rekindleSavesYouFromARealDeath(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        cubicdreams.fairycompanion.entity.FairySpells.clearLock(p);
        teach(p, FairyTree.Branch.HEALING, 5);
        summon(p);
        h.runAfterDelay(2, () -> {
            p.hurt(h.getLevel().damageSources().stalagmite(), 1000F);
            h.assertTrue(p.isAlive() && p.getHealth() > 0, "a fall onto a stalagmite: she brings you back, health " + p.getHealth());
            cubicdreams.fairycompanion.entity.FairySpells.clearLock(p);
            done(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void anAngrySwarmIsNotKeptAwayByACatch(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 12);
        BlockPos at = new BlockPos(8, 0, 8);
        h.setBlock(at, cubicdreams.fairycompanion.block.FairyBlocks.HEART_STONE.get());
        var be = (cubicdreams.fairycompanion.block.HeartStoneBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(at));
        be.setNatural(true);
        var w = wildAt(h, 8, 10);
        w.setRole(WildFairyEntity.Role.CIRCLE, h.absolutePos(at), null);
        WildFairyEntity.scare(p);
        boolean before = w.keepFromIron();
        cubicdreams.fairycompanion.entity.FairyCircleWrath.hostile(h.getLevel(), be, p);
        boolean swarming = cubicdreams.fairycompanion.entity.FairyCircleWrath.swarmingFor(p, w), after = w.keepFromIron();
        h.setBlock(at, Blocks.AIR);
        cubicdreams.fairycompanion.entity.FairyCircleWrath.forget(p);
        WildFairyEntity.forgetScares();
        cubicdreams.fairycompanion.entity.FairyShun.clear(p);
        h.getLevel().getEntitiesOfClass(WildFairyEntity.class, new net.minecraft.world.phys.AABB(h.absolutePos(at)).inflate(30), wf -> wf.getFriend() == null).forEach(net.minecraft.world.entity.Entity::discard);
        h.assertTrue(before, "after a catch she keeps away");
        h.assertTrue(swarming && !after, "but not while her circle swarms you: " + swarming + " " + after);
        done(h, p);
    }

    @GameTest(template = ARENA, timeoutTicks = 20)
    public static void combatKeepsASparkleReserveForSavingYou(GameTestHelper h) {
        ServerPlayer p = player(h, 8, 1, 8);
        summon(p);
        var f = FairyManager.get(p);
        h.assertTrue(cubicdreams.fairycompanion.entity.FairySpells.reserve(p, f) == 0, "no lifesavers known: no reserve");
        teach(p, FairyTree.Branch.HAZARDS, 2);
        h.assertTrue(cubicdreams.fairycompanion.entity.FairySpells.reserve(p, f) == Config.SPARKLE_RESERVE.get() && Config.SPARKLE_RESERVE.getDefault() == 25, "Featherfall known: 25 kept back");
        done(h, p);
    }

    @GameTest(template = ARENA, timeoutTicks = 20)
    public static void fairyInfoSaysWhyRekindleWontSaveYou(GameTestHelper h) {
        ServerPlayer p = player(h, 8, 1, 8);
        cubicdreams.fairycompanion.entity.FairySpells.clearLock(p);
        summon(p);
        h.assertTrue("no fairy out has Healing 5".equals(cubicdreams.fairycompanion.entity.FairySpells.whyNoRekindle(p, null)), "without Healing 5");
        teach(p, FairyTree.Branch.HEALING, 5);
        h.assertTrue(cubicdreams.fairycompanion.entity.FairySpells.whyNoRekindle(p, null) == null, "with it: ready");
        FairyManager.updateLeader(p, q -> q.withEnabled(FairyTree.Ability.REKINDLE, false));
        h.assertTrue(String.valueOf(cubicdreams.fairycompanion.entity.FairySpells.whyNoRekindle(p, null)).contains("switched off"), "switched off in her toggles");
        done(h, p);
    }

    @GameTest(template = ARENA, timeoutTicks = 20)
    public static void vengeanceSpiritsAreNoDread(GameTestHelper h) {
        try (var in = ReviewTests.class.getResourceAsStream("/data/cubicdreams_fairy_companion/tags/entity_type/dreads.json")) {
            String s = new String(in.readAllBytes());
            h.assertTrue(!s.contains("vengeance_spirit"), "EvilCraft's spirits appear after every kill: not a dread");
        } catch (java.io.IOException ex) { throw new RuntimeException(ex); }
        h.succeed();
    }

    @GameTest(template = ARENA, timeoutTicks = 20)
    public static void noBarePercentInMessagesWithPlaceholders(GameTestHelper h) {
        try (var lang = ReviewTests.class.getResourceAsStream("/assets/cubicdreams_fairy_companion/lang/en_us.json")) {
            var en = com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(lang)).getAsJsonObject();
            var bad = java.util.regex.Pattern.compile("%(?!%|s|\\d+\\$s)");
            for (var e : en.entrySet()) {
                String v = e.getValue().getAsString();
                if (!v.contains("%s") && !v.matches("(?s).*%\\d+\\$s.*")) continue; // no placeholders: Minecraft shows it as it is
                String rest = v.replace("%%", "");
                h.assertTrue(!bad.matcher(rest).find(), "a bare % breaks the whole message (write %%): " + e.getKey());
            }
        } catch (java.io.IOException ex) { throw new RuntimeException(ex); }
        h.succeed();
    }

    @GameTest(template = ARENA, timeoutTicks = 20)
    public static void fairyWishesListsEveryGroup(GameTestHelper h) {
        ServerPlayer p = player(h, 8, 1, 8);
        var server = h.getLevel().getServer();
        int n;
        try { n = server.getCommands().getDispatcher().execute("fairy wishes", p.createCommandSourceStack().withPermission(0).withSuppressedOutput()); }
        catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) { throw new RuntimeException(e); }
        h.assertTrue(n >= cubicdreams.fairycompanion.entity.FairyWishes.Group.values().length, "every group listed, items counted: " + n);
        done(h, p);
    }

    // ------------------------------------------------------------------ 0.39.1: befriending by kinds you've had

    private static void had(ServerPlayer p, net.minecraft.world.item.Item i) {
        p.getStats().setValue(p, net.minecraft.stats.Stats.ITEM_PICKED_UP.get(i), 1);
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void sheAsksForKindsYouveHad(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 1, 8);
        forgetGifts(p);
        had(p, Items.RED_WOOL);
        had(p, Items.STRING);
        had(p, Items.RAW_GOLD); // one golden kind: not enough for her to ask for golden things
        var rnd = net.minecraft.util.RandomSource.create(3);
        for (int i = 0; i < 20; i++) {
            var g = cubicdreams.fairycompanion.entity.FairyWishes.pick(List.of(), p, rnd);
            h.assertTrue(g == cubicdreams.fairycompanion.entity.FairyWishes.Group.SOFT, "only soft has two kinds you've had: " + g);
            var l = cubicdreams.fairycompanion.entity.FairyWishes.wishList(g, p, List.of(), rnd);
            h.assertTrue(l.size() == 5 && l.contains("minecraft:red_wool") && l.contains("minecraft:string"), "what you've had, shown as you had it: " + l);
            h.assertTrue(l.stream().noneMatch(x -> x.endsWith("_wool") && !x.equals("minecraft:red_wool")), "one wool, not two: " + l);
        }
        // a newcomer who has had nothing never gets golden or shiny things
        ServerPlayer q = player(h, 9, 1, 9);
        for (int i = 0; i < 40; i++) {
            var g = cubicdreams.fairycompanion.entity.FairyWishes.pick(List.of(), q, rnd);
            h.assertTrue(g != cubicdreams.fairycompanion.entity.FairyWishes.Group.GOLDEN && g != cubicdreams.fairycompanion.entity.FairyWishes.Group.SHINY, "not for a newcomer: " + g);
        }
        q.discard();
        done(h, p);
    }

    @GameTest(template = ARENA, timeoutTicks = 60)
    public static void anyColourOfAWishedKindCounts(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 1, 8);
        forgetGifts(p);
        var w = h.spawn(FairyCompanion.WILD_FAIRY.get(), new BlockPos(9, 2, 8));
        w.befriendBy(p);
        w.setRound(cubicdreams.fairycompanion.entity.FairyWishes.Group.SOFT, List.of("minecraft:red_wool", "minecraft:white_bed", "minecraft:string"), "minecraft:air");
        h.assertTrue(w.verdict(p, new ItemStack(Items.BLUE_WOOL)) == WildFairyEntity.Verdict.LIKE, "any wool for red wool");
        h.assertTrue(w.verdict(p, new ItemStack(Items.PURPLE_BED)) == WildFairyEntity.Verdict.LIKE, "any bed");
        h.assertTrue(w.verdict(p, new ItemStack(Items.WHITE_CARPET)) == WildFairyEntity.Verdict.NEUTRAL, "a carpet is not wool");
        w.setRound(cubicdreams.fairycompanion.entity.FairyWishes.Group.COLOURFUL, List.of("minecraft:red_dye"), "minecraft:red_dye");
        h.assertTrue(w.verdict(p, new ItemStack(Items.RED_DYE)) == WildFairyEntity.Verdict.LOVE && w.verdict(p, new ItemStack(Items.BLUE_DYE)) == WildFairyEntity.Verdict.NEUTRAL,
                "dyes: each colour its own kind, and her love counts");
        w.setRound(cubicdreams.fairycompanion.entity.FairyWishes.Group.GOLDEN, List.of("minecraft:golden_sword"), "minecraft:air");
        h.assertTrue(w.verdict(p, new ItemStack(Items.GOLDEN_PICKAXE)) == WildFairyEntity.Verdict.LIKE, "any golden tool");
        done(h, p);
    }

    @GameTest(template = ARENA, timeoutTicks = 100)
    public static void threeEmptyHandTapsCallItOff(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 1, 8);
        forgetGifts(p);
        cubicdreams.fairycompanion.entity.FairyShun.clear(p);
        var w = h.spawn(FairyCompanion.WILD_FAIRY.get(), new BlockPos(9, 2, 8));
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        w.interact(p, InteractionHand.MAIN_HAND); // starts the game
        w.interact(p, InteractionHand.MAIN_HAND); // a double click
        w.interact(p, InteractionHand.MAIN_HAND);
        h.assertTrue(p.getUUID().equals(w.getFriend()), "clicks right after the start don't call it off");
        h.runAfterDelay(45, () -> {
            w.interact(p, InteractionHand.MAIN_HAND);
            w.interact(p, InteractionHand.MAIN_HAND);
            h.assertTrue(w.getFriend() != null, "two taps: still playing");
            w.interact(p, InteractionHand.MAIN_HAND);
            h.assertTrue(w.getFriend() == null, "three taps: she goes");
            done(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 200)
    public static void sheFollowsYouWhileYouFetch(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 3, 1, 3);
        forgetGifts(p);
        var w = h.spawn(FairyCompanion.WILD_FAIRY.get(), new BlockPos(4, 2, 3));
        w.befriendBy(p);
        move(h, p, net.minecraft.world.phys.Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(13, 1, 13))));
        h.runAfterDelay(160, () -> {
            h.assertTrue(w.getFriend() != null && w.distanceTo(p) < 6, "she came along: " + w.distanceTo(p));
            done(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 20)
    public static void ironIsAWholeWord(GameTestHelper h) {
        h.assertTrue(cubicdreams.fairycompanion.entity.FairyWishes.isIron(new ItemStack(Items.IRON_INGOT)) && cubicdreams.fairycompanion.entity.FairyWishes.isIron(new ItemStack(Items.RAW_IRON))
                && cubicdreams.fairycompanion.entity.FairyWishes.isIron(new ItemStack(Items.IRON_DOOR)), "iron things");
        h.assertTrue(!cubicdreams.fairycompanion.entity.FairyWishes.isIron(new ItemStack(Items.GOLD_INGOT)), "gold is fine");
        h.succeed();
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void bigJobRefusesIron(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 1, 8);
        BlockPos at = new BlockPos(10, 1, 8);
        h.setBlock(at, Blocks.IRON_ORE);
        h.assertTrue(FairyTraining.startBigJob(p, h.absolutePos(at)) == 0, "she won't touch iron ore");
        h.setBlock(at, Blocks.AIR);
        done(h, p);
    }

    // ------------------------------------------------------------------ 0.40.0 sweep

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void oneBefriendingAtATime(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 1, 8);
        forgetGifts(p);
        cubicdreams.fairycompanion.entity.FairyShun.clear(p);
        var a = h.spawn(FairyCompanion.WILD_FAIRY.get(), new BlockPos(9, 2, 8));
        var b = h.spawn(FairyCompanion.WILD_FAIRY.get(), new BlockPos(7, 2, 8));
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        h.assertTrue(a.startBefriending(p) && p.getUUID().equals(a.getFriend()), "the first one starts");
        b.startBefriending(p);
        h.assertTrue(b.getFriend() == null, "the second one waits her turn");
        done(h, p);
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void aFullRosterIsSaidBeforeTheGame(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 1, 8);
        cubicdreams.fairycompanion.entity.FairyShun.clear(p);
        var d = p.getData(FairyCompanion.FAIRY_DATA);
        for (int i = 0; i < cubicdreams.fairycompanion.data.FairyData.MAX_ROSTER; i++) d = d.withNewFairy(cubicdreams.fairycompanion.data.FairyProfile.create(p.getRandom()));
        p.setData(FairyCompanion.FAIRY_DATA, d);
        var w = h.spawn(FairyCompanion.WILD_FAIRY.get(), new BlockPos(9, 2, 8));
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        w.startBefriending(p);
        h.assertTrue(w.getFriend() == null, "sixteen friends: she doesn't start a game you can't finish");
        done(h, p);
    }

    @GameTest(template = ARENA, timeoutTicks = 60)
    public static void stuckBehindAWallSheHopsToYou(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 1, 1, 1);
        forgetGifts(p);
        var w = h.spawn(FairyCompanion.WILD_FAIRY.get(), new BlockPos(2, 2, 1));
        w.befriendBy(p);
        BlockPos c = new BlockPos(14, 3, 14); // a sealed stone box in the far corner of the arena
        for (BlockPos q : BlockPos.betweenClosed(c.offset(-1, -1, -1), c.offset(1, 1, 1))) if (!q.equals(c)) h.setBlock(q, Blocks.STONE);
        var at = h.absolutePos(c);
        w.teleportTo(at.getX() + 0.5, at.getY() + 0.1, at.getZ() + 0.5);
        h.runAfterDelay(25, () -> {
            h.assertTrue(w.getFriend() != null && w.distanceTo(p) < 6, "she popped over: " + w.distanceTo(p));
            done(h, p);
        });
    }

    // ------------------------------------------------------------------ 0.40.2

    @GameTest(template = ARENA, timeoutTicks = 20)
    public static void rekindlesFirstSecondsHoldWhateverYouDo(GameTestHelper h) {
        ServerPlayer p = player(h, 8, 1, 8);
        var eth = cubicdreams.fairycompanion.effect.FairyEffects.ETHEREAL;
        int full = Config.ETHEREAL_SECONDS.get() * 20;
        p.addEffect(new net.minecraft.world.effect.MobEffectInstance(eth, full, 0));
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickItem(p, InteractionHand.MAIN_HAND));
        h.assertTrue(p.hasEffect(eth), "a click right after Rekindle doesn't end it");
        p.removeEffect(eth);
        p.addEffect(new net.minecraft.world.effect.MobEffectInstance(eth, full - 200, 0));
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickItem(p, InteractionHand.MAIN_HAND));
        h.assertTrue(!p.hasEffect(eth), "after the first 5 s, acting ends it as before");
        done(h, p);
    }

    @GameTest(template = ARENA, timeoutTicks = 20)
    public static void housesAndCirclesAreMapWaypoints(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 1, 8);
        BlockPos at = new BlockPos(8, 1, 4);
        h.setBlock(at, cubicdreams.fairycompanion.block.FairyBlocks.HEART_STONE.get());
        var g = net.minecraft.core.GlobalPos.of(h.getLevel().dimension(), h.absolutePos(at));
        cubicdreams.fairycompanion.entity.FairyWaypoints.circleSeen(p, g);
        cubicdreams.fairycompanion.entity.FairyWaypoints.circleSeen(p, g);
        h.assertTrue(cubicdreams.fairycompanion.entity.FairyWaypoints.entries(p).stream().filter(x -> x.kind().equals("circle")).count() == 1, "a circle you've been near, once");
        h.setBlock(at, Blocks.AIR);
        h.assertTrue(cubicdreams.fairycompanion.entity.FairyWaypoints.entries(p).stream().noneMatch(x -> x.kind().equals("circle")), "gone with its stone");
        BlockPos hp = new BlockPos(4, 1, 4);
        cubicdreams.fairycompanion.entity.FairyHouse.placed(p, h.getLevel(), h.absolutePos(hp));
        h.assertTrue(cubicdreams.fairycompanion.entity.FairyWaypoints.entries(p).stream().anyMatch(x -> x.kind().equals("house")), "your fairy house");
        cubicdreams.fairycompanion.entity.FairyHouse.removed(h.getLevel(), p.getUUID(), h.absolutePos(hp));
        h.assertTrue(cubicdreams.fairycompanion.entity.FairyWaypoints.entries(p).stream().noneMatch(x -> x.kind().equals("house")), "and gone when it is");
        done(h, p);
    }

    @GameTest(template = ARENA, timeoutTicks = 20)
    public static void fairiesHaveMapIcons(GameTestHelper h) {
        for (String e : new String[]{"fairy", "wild_fairy"})
            for (String path : new String[]{"/assets/journeymap/icon/entity/cubicdreams_fairy_companion/" + e + ".png", "/assets/journeymap/icon/entity/cubicdreams_fairy_companion/" + e + "_outlined.png",
                    "/assets/ftblibrary/textures/faces/cubicdreams_fairy_companion/" + e + ".png"})
                h.assertTrue(ReviewTests.class.getResource(path) != null, "map icon missing: " + path);
        h.succeed();
    }

    @GameTest(template = ARENA, timeoutTicks = 20)
    public static void machinesCantCatchOrBefriendFairies(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 1, 8);
        cubicdreams.fairycompanion.entity.FairyShun.clear(p);
        var w = h.spawn(FairyCompanion.WILD_FAIRY.get(), new BlockPos(9, 2, 8));
        cubicdreams.fairycompanion.Machines.allowFakePlayersForTests = false; // now it's a Deployer
        try {
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.GLASS_BOTTLE));
            w.interact(p, InteractionHand.MAIN_HAND);
            h.assertTrue(!w.isRemoved(), "a machine can't catch her");
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            w.interact(p, InteractionHand.MAIN_HAND);
            h.assertTrue(w.getFriend() == null, "nor start befriending her");
        } finally { cubicdreams.fairycompanion.Machines.allowFakePlayersForTests = true; }
        w.interact(p, InteractionHand.MAIN_HAND);
        h.assertTrue(p.getUUID().equals(w.getFriend()), "a real player still can");
        done(h, p);
    }
}
