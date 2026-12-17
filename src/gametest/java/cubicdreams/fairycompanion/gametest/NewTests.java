package cubicdreams.fairycompanion.gametest;

import cubicdreams.fairycompanion.Config;
import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.FairyProfile;
import cubicdreams.fairycompanion.data.FairyTree;
import cubicdreams.fairycompanion.entity.FairyArch;
import cubicdreams.fairycompanion.entity.FairyManager;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 0.33.0: new features. */
@GameTestHolder(FairyCompanion.MODID)
@PrefixGameTestTemplate(false)
public final class NewTests {
    private static final String ARENA = "arena";

    /** 0.37.0: dreads killed with her build her courage (Wary at 1, Brave at 3); her nemesis dying makes her happy. */
    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void dreadKillsBuildCourageAndNemesisKillsJoy(GameTestHelper h) {
        FairyGameTests.clearArena(h);
        ServerPlayer p = FairyGameTests.player(h, 8, 0, 8);
        FairyGameTests.teach(p, FairyTree.Branch.COMBAT, 1);
        FairyGameTests.summon(p);
        FairyManager.updateLeader(p, q -> q.withExtra("enemy", "minecraft:skeleton").withHappiness(50).withTimer("archjoy", 0));
        h.getLevel().getServer().setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
        h.runAfterDelay(3, () -> {
            h.assertTrue(FairyArch.stage(FairyGameTests.fairy(p)) == FairyArch.Stage.SCARED, "she starts Scared of dreads");
            for (int i = 0; i < 3; i++) {
                var w = h.spawnWithNoFreeWill(EntityType.WARDEN, new BlockPos(8, 0, 12));
                w.setAttackTarget(p); // a Warden keeps its target in its brain
                w.kill();
                if (i == 0) h.assertTrue(FairyArch.stage(FairyGameTests.fairy(p)) == FairyArch.Stage.WARY, "Wary after one dread kill");
            }
            h.assertTrue(FairyArch.courage(FairyGameTests.fairy(p)) == 3 && FairyArch.stage(FairyGameTests.fairy(p)) == FairyArch.Stage.BRAVE,
                    "Brave after three, no daily limit: " + FairyArch.courage(FairyGameTests.fairy(p)));
            var sk = h.spawnWithNoFreeWill(EntityType.SKELETON, new BlockPos(8, 0, 11));
            sk.setTarget(p);
            sk.kill();
            h.assertTrue(FairyGameTests.fairy(p).happiness() >= 50 + Config.ARCH_JOY.get(), "her nemesis gone: big joy, " + FairyGameTests.fairy(p).happiness());
            FairyGameTests.done(h, p);
        });
    }

    /** 0.37.0: stages, the nemesis pool, hate versus fear, and a fresh fairy. */
    @GameTest(template = ARENA, timeoutTicks = 20)
    public static void courageStagesAndNemesisRules(GameTestHelper h) {
        FairyGameTests.clearArena(h);
        h.assertTrue(FairyArch.stageOf(0) == FairyArch.Stage.SCARED && FairyArch.stageOf(1) == FairyArch.Stage.WARY, "Wary at 1");
        h.assertTrue(FairyArch.stageOf(2) == FairyArch.Stage.WARY && FairyArch.stageOf(3) == FairyArch.Stage.BRAVE, "Brave at 3");
        h.assertTrue(FairyArch.stageOf(5) == FairyArch.Stage.BRAVE && FairyArch.stageOf(6) == FairyArch.Stage.SEASONED, "Seasoned at 6");
        var r = h.getLevel().getRandom();
        java.util.Set<String> picked = new java.util.HashSet<>();
        for (int i = 0; i < 200; i++) {
            String id = FairyArch.randomEnemy(r);
            var t = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.get(net.minecraft.resources.ResourceLocation.parse(id));
            h.assertTrue(FairyArch.allowed(t), "a nemesis is a non-boss monster: " + id);
            picked.add(id);
        }
        h.assertTrue(picked.size() > 10 && !picked.contains("minecraft:wither"), "nemeses come from all monsters: " + picked.size());
        FairyProfile f = FairyArch.firstEnemy(FairyProfile.create(r), r);
        h.assertTrue(FairyArch.enemy(f) != null && FairyArch.stage(f) == FairyArch.Stage.SCARED && f.happiness() == 50, "a new fairy: a nemesis, Scared, 50%");
        long now = h.getLevel().getGameTime();
        var warden = h.spawnWithNoFreeWill(EntityType.WARDEN, new BlockPos(2, 0, 2));
        var zombie = h.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(8, 0, 12));
        var ravager = h.spawnWithNoFreeWill(EntityType.RAVAGER, new BlockPos(12, 0, 2));
        FairyProfile z = f.withExtra("enemy", "minecraft:zombie");
        h.assertTrue(FairyArch.hates(z, zombie, now) && FairyArch.mult(z, zombie, now) == Config.ARCH_DAMAGE.get().floatValue(), "she hates her nemesis at once, 25% harder");
        h.assertTrue(!FairyArch.avoids(z, ravager, now) && !FairyArch.isDread(ravager), "big monsters are ordinary monsters again");
        h.assertTrue(FairyArch.avoids(z, warden, now) && !FairyArch.timid(z, warden, now), "Scared: she doesn't go for a dread");
        FairyProfile wary = z.withExtra("dreadcourage", "1");
        h.assertTrue(!FairyArch.avoids(wary, warden, now) && FairyArch.timid(wary, warden, now) && !FairyArch.braveAgainst(wary, warden, now), "Wary: pokes only");
        h.assertTrue(FairyArch.braveAgainst(wary.withTimer("rallyuntil", now + 100), warden, now), "Rally: one stage braver");
        FairyProfile seasoned = z.withExtra("dreadcourage", "6");
        h.assertTrue(FairyArch.braveAgainst(seasoned, warden, now) && FairyArch.mult(seasoned, warden, now) == 1.25F, "Seasoned: 25% harder on dreads");
        FairyProfile dreadNemesis = f.withExtra("enemy", "minecraft:warden");
        h.assertTrue(!FairyArch.hates(dreadNemesis, warden, now) && FairyArch.hates(dreadNemesis.withExtra("dreadcourage", "3"), warden, now),
                "a dread nemesis: fear first, hate once she's Brave");
        warden.discard(); zombie.discard(); ravager.discard();
        h.succeed();
    }

    /** 0.37.0: a Scared fairy still sneaks in a poke at a dread that's after you, and warns about it only once. */
    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void scaredFairyPokesADreadAndWarnsOnce(GameTestHelper h) {
        FairyGameTests.clearArena(h);
        ServerPlayer p = FairyGameTests.player(h, 8, 0, 8);
        FairyGameTests.teach(p, FairyTree.Branch.COMBAT, 1);
        FairyGameTests.summon(p);
        FairyManager.updateLeader(p, q -> q.withExtra("enemy", "minecraft:shulker").withExtra("dreadcourage", "0")); // 1.3.1: no shulkers nearby, unlike the zombies of other tests
        h.getLevel().getServer().setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
        var w = h.spawnWithNoFreeWill(EntityType.WARDEN, new BlockPos(8, 0, 14));
        w.setAttackTarget(p); // a Warden keeps its target in its brain
        h.runAfterDelay(3, () -> {
            cubicdreams.fairycompanion.entity.FairyVoice.last = "";
            FairyArch.check(p);
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyVoice.last.startsWith("message.cubicdreams_fairy_companion.dread."), "she warns about the dread: " + cubicdreams.fairycompanion.entity.FairyVoice.last);
            h.assertTrue(w.getHealth() < w.getMaxHealth(), "and sneaks in a poke: " + w.getHealth());
            float after = w.getHealth();
            cubicdreams.fairycompanion.entity.FairyVoice.last = "";
            FairyArch.check(p);
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyVoice.last.isEmpty(), "no second warning while it stays: " + cubicdreams.fairycompanion.entity.FairyVoice.last);
            h.assertTrue(w.getHealth() == after, "at most one poke every 5 s");
            w.discard();
            FairyGameTests.done(h, p);
        });
    }

    /** 0.37.0: a monster you already saw in front of you isn't announced when it gets behind you. */
    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void noWarningForAMonsterYouSaw(GameTestHelper h) {
        FairyGameTests.clearArena(h);
        ServerPlayer p = FairyGameTests.player(h, 8, 0, 3);
        FairyGameTests.teach(p, FairyTree.Branch.COMBAT, 1);
        FairyGameTests.summon(p);
        p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, h.absoluteVec(new net.minecraft.world.phys.Vec3(8.5, 1.6, 12.5)));
        var z = FairyGameTests.hunter(h, new BlockPos(8, 0, 12), p);
        h.runAfterDelay(5, () -> {
            FairyManager.checkMonsters(p);
            p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, h.absoluteVec(new net.minecraft.world.phys.Vec3(8.5, 1.6, -6.5)));
            h.runAfterDelay(3, () -> {
                cubicdreams.fairycompanion.entity.FairyVoice.last = "";
                FairyManager.checkMonsters(p);
                h.assertTrue(cubicdreams.fairycompanion.entity.FairyVoice.last.isEmpty() && FairyManager.get(p).getState() != cubicdreams.fairycompanion.entity.FairyEntity.State.MONSTER,
                        "you saw it already: " + cubicdreams.fairycompanion.entity.FairyVoice.last);
                z.discard();
                FairyGameTests.done(h, p);
            });
        });
    }

    /** 0.37.0: when a dread kills you, most fairies drop two stages, a Shy one back to Scared, a Bold one one stage. */
    @GameTest(template = ARENA, timeoutTicks = 20)
    public static void dreadSetbackByTrait(GameTestHelper h) {
        FairyGameTests.clearArena(h);
        ServerPlayer p = FairyGameTests.player(h, 8, 0, 8);
        FairyGameTests.summon(p);
        var warden = h.spawnWithNoFreeWill(EntityType.WARDEN, new BlockPos(8, 0, 14));
        int[][] cases = {{0, 6, 1}, {1, 6, 0}, {2, 6, 3}, {0, 3, 0}, {2, 3, 1}, {0, 1, 0}};
        FairyProfile.Trait[] traits = {FairyProfile.Trait.DILIGENT, FairyProfile.Trait.SHY, FairyProfile.Trait.BOLD};
        for (int[] c : cases) {
            FairyManager.updateLeader(p, q -> q.withExtra("dreadcourage", Integer.toString(c[1])).withTrait(traits[c[0]]));
            FairyArch.setback(p, warden);
            int got = FairyArch.courage(FairyGameTests.fairy(p));
            h.assertTrue(got == c[2], traits[c[0]] + " at " + c[1] + " should drop to " + c[2] + ", got " + got);
        }
        FairyManager.updateLeader(p, q -> q.withExtra("dreadcourage", "6").withExtra("enemy", "minecraft:skeleton").withTrait(FairyProfile.Trait.DILIGENT));
        FairyArch.setback(p, h.spawnWithNoFreeWill(EntityType.SKELETON, new BlockPos(4, 0, 12)));
        h.assertTrue(FairyArch.courage(FairyGameTests.fairy(p)) == 6, "her nemesis or any other monster costs nothing");
        warden.discard();
        FairyGameTests.done(h, p);
    }

    /** 0.36.0 moves, and 0.37.0 pranks: rarer with every step in any tree, and happiness alone picks the kind. */
    @GameTest(template = ARENA, timeoutTicks = 20)
    public static void abilitiesMovedAndPrankRules(GameTestHelper h) {
        h.assertTrue(FairyTree.Ability.TIDY.tier == 3 && FairyTree.Ability.CLOSE_DOORS.tier == 3 && FairyTree.Ability.HELPING_HAND.tier == 4, "Companion moves");
        h.assertTrue(FairyTree.Ability.LURE.tier == 2 && FairyTree.Ability.RALLY.tier == 4 && FairyTree.Ability.FIZZLE.tier == 4, "Combat moves");
        var r = h.getLevel().getRandom();
        FairyProfile f = FairyProfile.create(r).withHappiness(50).withTrait(FairyProfile.Trait.DILIGENT);
        FairyProfile healer = f.addBonusPoints(1).learn(FairyTree.Branch.HEALING);
        FairyProfile two = healer.addBonusPoints(1).learn(FairyTree.Branch.EXPLORER);
        double m0 = cubicdreams.fairycompanion.entity.FairyTraining.prankMinutes(f), m1 = cubicdreams.fairycompanion.entity.FairyTraining.prankMinutes(healer),
                m2 = cubicdreams.fairycompanion.entity.FairyTraining.prankMinutes(two);
        h.assertTrue(m0 < m1 && m1 < m2, "any tree makes pranks rarer: " + m0 + " " + m1 + " " + m2);
        h.assertTrue(Math.abs(m2 / m1 - 0.95 / 0.90) < 0.01, "5% fewer per step: " + m2 / m1);
        h.assertTrue(cubicdreams.fairycompanion.entity.FairyTraining.happyShare(f.withHappiness(70)) == 0.7
                && cubicdreams.fairycompanion.entity.FairyTraining.happyShare(f.withHappiness(0)) == 0, "happiness is the chance of a happy prank");
        h.succeed();
    }

    private static net.minecraft.world.entity.item.ItemEntity drop(GameTestHelper h, BlockPos rel, net.minecraft.world.item.Item item, long id) {
        var at = h.absoluteVec(net.minecraft.world.phys.Vec3.atBottomCenterOf(rel));
        var it = new net.minecraft.world.entity.item.ItemEntity(h.getLevel(), at.x, at.y + 0.1, at.z, new net.minecraft.world.item.ItemStack(item));
        it.setDeltaMovement(0, 0, 0);
        it.setUUID(new java.util.UUID(0x33, id)); // even ids are left for planting
        h.getLevel().addFreshEntity(it);
        return it;
    }

    /** Planting from Companion 2: a small flower on grass and seeds on farmland get planted; seeds on grass don't. */
    @GameTest(template = ARENA, timeoutTicks = 400)
    public static void plantsFlowersAndSeedsFromCompanion2(GameTestHelper h) {
        FairyGameTests.clearArena(h);
        h.setBlock(new BlockPos(4, 0, 8), net.minecraft.world.level.block.Blocks.GRASS_BLOCK);
        h.setBlock(new BlockPos(12, 0, 8), net.minecraft.world.level.block.Blocks.FARMLAND.defaultBlockState().setValue(net.minecraft.world.level.block.FarmBlock.MOISTURE, 7));
        h.setBlock(new BlockPos(8, 0, 12), net.minecraft.world.level.block.Blocks.GRASS_BLOCK);
        ServerPlayer p = FairyGameTests.player(h, 8, 0, 8);
        FairyGameTests.teach(p, FairyTree.Branch.COMPANION, 2);
        FairyManager.updateLeader(p, q -> q.withHappiness(90));
        FairyGameTests.summon(p);
        h.assertTrue(FairyGameTests.fairy(p).has(FairyTree.Ability.PLANTING) && !FairyGameTests.fairy(p).has(FairyTree.Ability.FARM_HELP), "Planting at Companion 2, farm help still at 3");
        var poppy = drop(h, new BlockPos(4, 1, 8), net.minecraft.world.item.Items.POPPY, 2);
        var seeds = drop(h, new BlockPos(12, 1, 8), net.minecraft.world.item.Items.WHEAT_SEEDS, 4);
        var stray = drop(h, new BlockPos(8, 1, 12), net.minecraft.world.item.Items.WHEAT_SEEDS, 6);
        h.assertTrue(cubicdreams.fairycompanion.entity.FairyTraining.plantableItem(poppy.getItem()) && cubicdreams.fairycompanion.entity.FairyTraining.plantableItem(seeds.getItem())
                && !cubicdreams.fairycompanion.entity.FairyTraining.plantableItem(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.CARROT))
                && !cubicdreams.fairycompanion.entity.FairyTraining.plantableItem(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.SUNFLOWER)), "small flowers, seeds and saplings only");
        cubicdreams.fairycompanion.Config.HARVEST.set(true);
        FairyGameTests.noRandomPranks(p);
        FairyGameTests.keepTraining(h, p);
        h.runAfterDelay(30, () -> h.assertTrue(FairyManager.get(p).findFetchable(p) == null, "she leaves them for planting a while"));
        h.succeedWhen(() -> {
            h.assertBlockPresent(net.minecraft.world.level.block.Blocks.POPPY, new BlockPos(4, 1, 8));
            h.assertBlockPresent(net.minecraft.world.level.block.Blocks.WHEAT, new BlockPos(12, 1, 8));
            h.assertTrue(h.getBlockState(new BlockPos(8, 1, 12)).isAir(), "seeds on grass are not planted");
            poppy.discard(); seeds.discard(); stray.discard();
            FairyManager.remove(p);
            h.getLevel().removePlayerImmediately(p, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
        });
    }

    /** Find tab: anyone can search items, and "Don't fetch" puts the item on her ignore list (Fetch again takes it off). */
    @GameTest(template = ARENA, timeoutTicks = 20)
    public static void dontFetchFromTheFindTab(GameTestHelper h) {
        FairyGameTests.clearArena(h);
        ServerPlayer p = FairyGameTests.player(h, 8, 0, 8);
        FairyGameTests.summon(p);
        var hits = cubicdreams.fairycompanion.entity.FairyExplorer.search(p, "diamond");
        h.assertTrue(hits.contains("item\tminecraft:diamond"), "items show up without Explorer: " + hits);
        h.assertFalse(hits.stream().anyMatch(x -> x.startsWith("biome") || x.startsWith("block")), "but nothing Explorer gives");
        cubicdreams.fairycompanion.net.FairyActionPayload.handle(new cubicdreams.fairycompanion.net.FairyActionPayload(cubicdreams.fairycompanion.net.FairyActionPayload.IGNORE, "minecraft:diamond"), p);
        h.assertTrue(p.getData(FairyCompanion.FAIRY_DATA).ignore().contains("minecraft:diamond"), "Don't fetch adds it");
        cubicdreams.fairycompanion.net.FairyActionPayload.handle(new cubicdreams.fairycompanion.net.FairyActionPayload(cubicdreams.fairycompanion.net.FairyActionPayload.IGNORE, "minecraft:no_such_thing"), p);
        h.assertFalse(p.getData(FairyCompanion.FAIRY_DATA).ignore().contains("minecraft:no_such_thing"), "unknown ids are refused");
        cubicdreams.fairycompanion.net.FairyActionPayload.handle(new cubicdreams.fairycompanion.net.FairyActionPayload(cubicdreams.fairycompanion.net.FairyActionPayload.UNIGNORE, "minecraft:diamond"), p);
        h.assertFalse(p.getData(FairyCompanion.FAIRY_DATA).ignore().contains("minecraft:diamond"), "Fetch again takes it off");
        FairyGameTests.done(h, p);
    }

    /** Thistledown from Combat 4: lifted clear of a tree beside it, thrown away from you, over a drop when there is one. */
    @GameTest(template = ARENA, timeoutTicks = 20)
    public static void thistledownThrowsClearOfTreesAndTowardADrop(GameTestHelper h) {
        FairyGameTests.clearArena(h);
        var level = h.getLevel();
        var stone = net.minecraft.world.level.block.Blocks.STONE;
        for (BlockPos q : BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(16, 3, 16))) h.setBlock(q, stone); // ground at y 4
        for (BlockPos q : BlockPos.betweenClosed(new BlockPos(5, 0, 12), new BlockPos(11, 3, 16))) h.setBlock(q, net.minecraft.world.level.block.Blocks.AIR); // a pit past it
        BlockPos at = new BlockPos(8, 4, 8);
        for (int y = 4; y <= 9; y++) h.setBlock(new BlockPos(9, y, 8), net.minecraft.world.level.block.Blocks.OAK_LOG); // a tree beside it
        h.setBlock(new BlockPos(9, 10, 8), net.minecraft.world.level.block.Blocks.OAK_LEAVES);
        var z = h.spawnWithNoFreeWill(EntityType.ZOMBIE, at);
        int ticks = cubicdreams.fairycompanion.entity.FairyCombat.liftTicks(level, z, 1);
        h.assertTrue(ticks >= (7 - 1) / 0.09 && ticks <= 80, "lifted long enough to clear the tree top: " + ticks);
        var you = h.absoluteVec(new net.minecraft.world.phys.Vec3(8.5, 4, 3.5));
        var to = cubicdreams.fairycompanion.entity.FairyCombat.throwTo(level, h.absolutePos(at), you);
        var rel = to.subtract(h.absoluteVec(net.minecraft.world.phys.Vec3.ZERO));
        h.assertTrue(rel.z >= 11 && rel.z <= 13.6, "thrown away from you, 3 to 5 blocks, into the pit: " + rel);
        h.assertTrue(level.getBlockState(BlockPos.containing(to).below()).isAir(), "over the drop");
        // no drop: straight away from you, 4 blocks
        for (BlockPos q : BlockPos.betweenClosed(new BlockPos(0, 0, 9), new BlockPos(16, 3, 16))) h.setBlock(q, stone);
        var flat = cubicdreams.fairycompanion.entity.FairyCombat.throwTo(level, h.absolutePos(at), you).subtract(h.absoluteVec(net.minecraft.world.phys.Vec3.ZERO));
        h.assertTrue(Math.abs(flat.z - 12.5) < 0.01 && Math.abs(flat.x - 8.5) < 0.01, "no drop: 4 blocks straight away: " + flat);
        z.discard();
        FairyGameTests.clearArena(h);
        h.setBlock(new BlockPos(9, 9, 8), net.minecraft.world.level.block.Blocks.AIR);
        h.setBlock(new BlockPos(9, 10, 8), net.minecraft.world.level.block.Blocks.AIR);
        h.succeed();
    }

    /** The Swarm brings 12 real wild fairies that can't be caught while they fight; afterwards 1 or 2 stay, the rest fly off. */
    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void swarmIsRealWildFairiesAndSomeStay(GameTestHelper h) {
        FairyGameTests.clearArena(h);
        ServerPlayer p = FairyGameTests.player(h, 8, 0, 8);
        FairyGameTests.summon(p);
        Config.WILD_FAIRIES.set(true);
        try {
            h.assertTrue(Config.SWARM_SPIRITS.getDefault() == 12, "12 by default");
            h.assertTrue(cubicdreams.fairycompanion.entity.FairySwarm.call(p, FairyManager.get(p), FairyGameTests.fairy(p)), "the Swarm comes");
            var bodies = cubicdreams.fairycompanion.entity.FairySwarm.bodies(p);
            h.assertTrue(bodies.size() == Config.SWARM_SPIRITS.get(), "one wild fairy per spirit: " + bodies.size());
            h.assertTrue(bodies.stream().allMatch(w -> w.isSwarming() && !w.isFree() && !w.shouldBeSaved()), "while swarming: not catchable, never saved");
            for (int i = 0; i < 4; i++) cubicdreams.fairycompanion.entity.FairySwarm.tick(p);
            cubicdreams.fairycompanion.entity.FairySwarm.finish(p);
            long stay = bodies.stream().filter(w -> w.isAlive() && w.isFree() && !w.isLeaving()).count();
            long gone = bodies.stream().filter(w -> w.isLeaving()).count();
            h.assertTrue(stay >= 1 && stay <= 2 && stay + gone == bodies.size(), "1 or 2 stay, the rest leave: " + stay + " stay, " + gone + " leave");
            for (var w : bodies) w.discard();
        } finally {
            Config.WILD_FAIRIES.set(false);
        }
        FairyGameTests.done(h, p);
    }

    /** Snack pouch: 3 kinds, 16 each; she nibbles one when low; the button gives them back. */
    @GameTest(template = ARENA, timeoutTicks = 20)
    public static void snackPouchFillsFeedsAndGivesBack(GameTestHelper h) {
        FairyGameTests.clearArena(h);
        ServerPlayer p = FairyGameTests.player(h, 8, 0, 8);
        FairyGameTests.summon(p);
        var f = FairyManager.get(p);
        var berries = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.SWEET_BERRIES, 20);
        h.assertTrue(cubicdreams.fairycompanion.entity.FairyPouch.fill(p, f, berries) && berries.getCount() == 4, "16 berries go in, 4 stay in your hand: " + berries.getCount());
        cubicdreams.fairycompanion.entity.FairyPouch.fill(p, f, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.POPPY, 2));
        cubicdreams.fairycompanion.entity.FairyPouch.fill(p, f, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.SUGAR, 3));
        var apple = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.APPLE, 1);
        cubicdreams.fairycompanion.entity.FairyPouch.fill(p, f, apple);
        h.assertTrue(apple.getCount() == 1, "a fourth kind doesn't fit");
        h.assertFalse(cubicdreams.fairycompanion.entity.FairyPouch.fill(p, f, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_INGOT)), "only treats");
        h.assertTrue(cubicdreams.fairycompanion.entity.FairyPouch.count(FairyGameTests.fairy(p)) == 21, "16 + 2 + 3");
        cubicdreams.fairycompanion.entity.FairyPouch.tickSecond(p);
        h.assertTrue(cubicdreams.fairycompanion.entity.FairyPouch.count(FairyGameTests.fairy(p)) == 21, "not hungry: nothing eaten");
        FairyManager.updateLeader(p, q -> q.withSparkle(0).withHappiness(80));
        cubicdreams.fairycompanion.entity.FairyPouch.tickSecond(p);
        h.assertTrue(cubicdreams.fairycompanion.entity.FairyPouch.count(FairyGameTests.fairy(p)) == 20 && FairyGameTests.fairy(p).currentSparkle() > 0, "low on sparkle: one snack");
        cubicdreams.fairycompanion.entity.FairyPouch.tickSecond(p);
        h.assertTrue(cubicdreams.fairycompanion.entity.FairyPouch.count(FairyGameTests.fairy(p)) == 20, "at most one every 30 s");
        cubicdreams.fairycompanion.entity.FairyPouch.giveBack(p, FairyGameTests.fairy(p).id());
        h.assertTrue(cubicdreams.fairycompanion.entity.FairyPouch.count(FairyGameTests.fairy(p)) == 0, "the pouch is empty");
        h.assertTrue(p.getInventory().countItem(net.minecraft.world.item.Items.SWEET_BERRIES) == 15 && p.getInventory().countItem(net.minecraft.world.item.Items.SUGAR) == 3, "and you have them back");
        FairyGameTests.done(h, p);
    }

    /** Two status icons with countdowns follow the shun: Fairy Wrath (1 minute) and Shunned by Fairies; milk doesn't take them. */
    @GameTest(template = ARENA, timeoutTicks = 20)
    public static void shunShowsTwoStatusEffects(GameTestHelper h) {
        FairyGameTests.clearArena(h);
        ServerPlayer p = FairyGameTests.player(h, 8, 0, 8);
        var W = cubicdreams.fairycompanion.effect.FairyEffects.FAIRY_WRATH;
        var S = cubicdreams.fairycompanion.effect.FairyEffects.SHUNNED;
        cubicdreams.fairycompanion.entity.FairyShun.broke(p, h.getLevel(), h.absolutePos(new BlockPos(2, 0, 2)));
        h.assertTrue(p.hasEffect(W) && p.hasEffect(S), "both icons show");
        h.assertTrue(Math.abs(p.getEffect(W).getDuration() - 1200) <= 2 && Math.abs(p.getEffect(S).getDuration() - Config.SHUN_MINUTES.get() * 1200) <= 2,
                "1 minute and the whole shun: " + p.getEffect(W).getDuration() + ", " + p.getEffect(S).getDuration());
        p.removeEffectsCuredBy(net.neoforged.neoforge.common.EffectCures.MILK);
        h.assertTrue(p.hasEffect(W) && p.hasEffect(S), "milk doesn't cure them");
        p.removeAllEffects();
        cubicdreams.fairycompanion.entity.FairyShun.tickSecond(p);
        h.assertTrue(p.hasEffect(W) && p.hasEffect(S), "back within a second when something took them");
        cubicdreams.fairycompanion.entity.FairyShun.clear(p);
        h.assertFalse(p.hasEffect(W) || p.hasEffect(S), "gone when the shun ends");
        p.setHealth(p.getMaxHealth());
        FairyGameTests.done(h, p);
    }

    /** Mystical Agriculture seeds are in the common seeds tag, but fairies never plant, eat or wish for them. */
    @GameTest(template = ARENA, timeoutTicks = 20)
    public static void handsOffItemsAreNeverPlantedOrEaten(GameTestHelper h) {
        var before = Config.HANDS_OFF.get();
        try {
            Config.HANDS_OFF.set(java.util.List.of("minecraft:beetroot_seeds"));
            var s = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BEETROOT_SEEDS);
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyWishes.handsOff(s), "on the list");
            h.assertFalse(cubicdreams.fairycompanion.entity.FairyTraining.plantableItem(s) || cubicdreams.fairycompanion.entity.FairyEntity.isTreat(s)
                    || cubicdreams.fairycompanion.entity.FairyWishes.Group.SEEDS.has(s), "not planted, eaten or wished for");
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyTraining.plantableItem(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.WHEAT_SEEDS)), "other seeds still are");
            Config.HANDS_OFF.set(java.util.List.of("minecraft"));
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyWishes.handsOff(s), "a whole mod by its id");
            h.assertTrue(before.contains("mysticalagriculture"), "Mystical Agriculture by default");
        } finally {
            Config.HANDS_OFF.set(before);
        }
        h.succeed();
    }

    /** The fly-away-and-back loop: an item she can't reach in 6 s is left alone for a minute, or (0.34.0) until you move 8 blocks. */
    @GameTest(template = ARENA, timeoutTicks = 200)
    public static void unreachableItemIsLeftAlone(GameTestHelper h) {
        FairyGameTests.clearArena(h);
        // the egg sits in a sealed glass box: she can't get to it
        for (BlockPos q : BlockPos.betweenClosed(new BlockPos(1, 0, 7), new BlockPos(3, 2, 9))) h.setBlock(q, net.minecraft.world.level.block.Blocks.GLASS);
        h.setBlock(new BlockPos(2, 1, 8), net.minecraft.world.level.block.Blocks.AIR);
        ServerPlayer p = FairyGameTests.player(h, 7, 0, 8);
        FairyGameTests.teach(p, FairyTree.Branch.COMPANION, 1);
        FairyGameTests.summon(p);
        var egg = drop(h, new BlockPos(2, 1, 8), net.minecraft.world.item.Items.EGG, 7);
        boolean[] tried = {false};
        h.onEachTick(() -> { var f = FairyManager.get(p); if (f != null && f.getState() == cubicdreams.fairycompanion.entity.FairyEntity.State.FETCH) tried[0] = true; });
        h.runAfterDelay(170, () -> {
            var f = FairyManager.get(p);
            h.assertTrue(tried[0], "she tried to fetch it");
            h.assertTrue(egg.isAlive(), "she couldn't get it");
            h.assertTrue(f.findFetchable(p) != egg, "and leaves it alone for a while instead of flying back and forth");
            FairyGameTests.move(h, p, net.minecraft.world.phys.Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(5, 0, 5))));
            h.assertTrue(f.findFetchable(p) != egg, "a few steps don't change that");
            FairyGameTests.move(h, p, net.minecraft.world.phys.Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(0, 0, 3))));
            h.assertTrue(f.findFetchable(p) == egg, "but once you've moved 8 blocks she tries again");
            egg.discard();
            FairyGameTests.clearArena(h);
            FairyGameTests.done(h, p);
        });
    }

    /** 0.34.0: the first fairy circle you step into gives you the fairy guide, once ever. */
    @GameTest(template = ARENA, timeoutTicks = 30)
    public static void firstCircleGivesTheGuideOnce(GameTestHelper h) {
        FairyGameTests.clearArena(h);
        ServerPlayer p = FairyGameTests.player(h, 9, 0, 8);
        BlockPos at = new BlockPos(8, 0, 8);
        h.setBlock(at, cubicdreams.fairycompanion.block.FairyBlocks.HEART_STONE.get());
        var be = (cubicdreams.fairycompanion.block.HeartStoneBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(at));
        be.setNatural(true);
        h.assertFalse(p.getData(FairyCompanion.GOT_GUIDE), "no guide before");
        be.runOnce(h.getLevel());
        int first = p.getInventory().countItem(FairyCompanion.FAIRY_GUIDE.get());
        boolean got = p.getData(FairyCompanion.GOT_GUIDE);
        // step out and back in: no second copy
        FairyGameTests.move(h, p, net.minecraft.world.phys.Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(8, 0, 8))).add(40, 0, 0));
        be.runOnce(h.getLevel());
        FairyGameTests.move(h, p, net.minecraft.world.phys.Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(9, 0, 8))));
        be.runOnce(h.getLevel());
        int second = p.getInventory().countItem(FairyCompanion.FAIRY_GUIDE.get());
        for (var w : h.getLevel().getEntitiesOfClass(cubicdreams.fairycompanion.entity.WildFairyEntity.class, new net.minecraft.world.phys.AABB(h.absolutePos(at)).inflate(8), wf -> wf.getFriend() == null)) w.discard();
        FairyGameTests.clearArena(h);
        h.assertTrue(first == 1 && got, "one guide the first time: " + first);
        h.assertTrue(second == 1, "and never a second one: " + second);
        FairyGameTests.done(h, p);
    }

    /** 0.34.0: the guide's pages are numbered without gaps, name the version, and never say "tame". */
    @GameTest(template = ARENA, timeoutTicks = 20)
    public static void guidePagesAreComplete(GameTestHelper h) {
        var lang = net.minecraft.locale.Language.getInstance();
        int n = 0;
        while (lang.has(cubicdreams.fairycompanion.item.FairyGuideItem.PAGE + (n + 1))) n++;
        h.assertTrue(n >= 40, "a full guide: " + n + " pages");
        h.assertTrue(lang.getOrDefault(cubicdreams.fairycompanion.item.FairyGuideItem.PAGE + 1).contains("%1$s"), "the title page shows the mod version");
        for (int i = 1; i <= n; i++) {
            String t = lang.getOrDefault(cubicdreams.fairycompanion.item.FairyGuideItem.PAGE + i).toLowerCase(java.util.Locale.ROOT);
            h.assertFalse(t.contains("tame") || t.contains("taming"), "page " + i + " says befriend, never tame");
        }
        h.assertTrue(lang.has("item.cubicdreams_fairy_companion.fairy_guide.tooltip.0") && lang.has("item.cubicdreams_fairy_companion.fairy_guide.tooltip.1"), "it has a tooltip");
        h.succeed();
    }
}
