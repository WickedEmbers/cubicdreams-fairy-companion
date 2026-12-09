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

    /** T4: after the set number of wins over her arch enemy (at most one every 30 s) she is a seasoned hunter with one free change. */
    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void seasonedHunterAfterEnoughWins(GameTestHelper h) {
        FairyGameTests.clearArena(h);
        ServerPlayer p = FairyGameTests.player(h, 8, 0, 8);
        FairyGameTests.summon(p);
        var id = FairyGameTests.fairy(p).id();
        p.setData(FairyCompanion.FAIRY_DATA, p.getData(FairyCompanion.FAIRY_DATA).withProfile(id, q -> {
            while (q.tier(FairyTree.Branch.COMBAT) < 4) q = q.addBonusPoints(1).learn(FairyTree.Branch.COMBAT);
            return q.withExtra("enemy", "minecraft:skeleton").withTrait(FairyProfile.Trait.DILIGENT);
        }));
        int before = Config.ARCH_SEASONED_WINS.get();
        Config.ARCH_SEASONED_WINS.set(3);
        h.getLevel().getServer().setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
        h.runAfterDelay(3, () -> {
            try {
                for (int i = 0; i < 4; i++) {
                    var sk = h.spawnWithNoFreeWill(EntityType.SKELETON, new BlockPos(8, 0, 11));
                    sk.setTarget(p);
                    sk.kill();
                    if (i == 0) {
                        h.assertTrue(FairyArch.wins(FairyGameTests.fairy(p)) == 1, "first win counted");
                        continue; // the second kill comes too soon and doesn't count
                    }
                    if (i == 1) h.assertTrue(FairyArch.wins(FairyGameTests.fairy(p)) == 1, "a second win within 30 s doesn't count");
                    FairyManager.updateLeader(p, q -> q.withTimer("archwin", 0));
                }
                FairyProfile f = FairyGameTests.fairy(p);
                h.assertTrue(FairyArch.wins(f) == 3 && FairyArch.seasoned(f), "seasoned after 3 counted wins: " + FairyArch.wins(f));
                h.assertTrue("1".equals(f.extra("freechange")), "one free change of enemy");
            } finally {
                Config.ARCH_SEASONED_WINS.set(before);
            }
            FairyGameTests.done(h, p);
        });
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
