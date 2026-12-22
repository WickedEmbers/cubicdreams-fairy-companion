package cubicdreams.fairycompanion.gametest;

import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.block.FairyHomeLife;
import cubicdreams.fairycompanion.block.FairyHouseBlockEntity;
import cubicdreams.fairycompanion.data.FairyProfile;
import cubicdreams.fairycompanion.entity.FairyManager;
import cubicdreams.fairycompanion.entity.FairyQuests;
import cubicdreams.fairycompanion.entity.WildFairyEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

import static cubicdreams.fairycompanion.gametest.FairyGameTests.*;

/** 1.2.0: home jobs, busywork, welcome home, and the Fairy ring taking friends along. */
@GameTestHolder(FairyCompanion.MODID)
@PrefixGameTestTemplate(false)
public final class PlayTest6Tests {
    private static final String ARENA = "arena";
    private static final BlockPos HOUSE = new BlockPos(8, 0, 8), CHEST = new BlockPos(9, 0, 8);

    /** A house with one parked fairy in the given job, and a chest beside it. @return her id. */
    private static UUID home(GameTestHelper h, ServerPlayer p, FairyHomeLife.Job job) {
        summon(p);
        FairyManager.befriend(p, 0x8AF0E6);
        var d = p.getData(FairyCompanion.FAIRY_DATA);
        UUID id = d.outIds().size() > 1 ? d.outIds().get(1) : d.roster().get(d.roster().size() - 1).id();
        p.setData(FairyCompanion.FAIRY_DATA, d.withOut(id, false));
        FairyManager.ensure(p);
        if (job != null) FairyManager.updateFairy(p, id, q -> q.withExtra("job", job.key()));
        // 1.3.0: her favourite job gets an extra go; these tests count single chores, so she gets a trait that doesn't love this job
        if (job != null) FairyManager.updateFairy(p, id, q -> {
            for (FairyProfile.Trait t : FairyProfile.Trait.values()) if (FairyHomeLife.favourite(q.withTrait(t)) != job) return q.withTrait(t);
            return q;
        });
        h.setBlock(HOUSE, cubicdreams.fairycompanion.block.FairyBlocks.FAIRY_HOUSE.get());
        be(h).setOwner(p.getUUID());
        be(h).jobsForTests = true;
        cubicdreams.fairycompanion.entity.FairyHouse.placed(p, h.getLevel(), h.absolutePos(HOUSE));
        h.setBlock(CHEST, Blocks.CHEST);
        return id;
    }

    private static FairyHouseBlockEntity be(GameTestHelper h) { return (FairyHouseBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(HOUSE)); }
    private static ChestBlockEntity chest(GameTestHelper h) { return (ChestBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(CHEST)); }
    private static WildFairyEntity standIn(GameTestHelper h) {
        return h.getLevel().getEntitiesOfClass(WildFairyEntity.class, new AABB(h.absolutePos(HOUSE)).inflate(16), e -> e.getRole() == WildFairyEntity.Role.HOUSE).get(0);
    }

    @GameTest(template = ARENA, timeoutTicks = 60)
    public static void jobsFollowTheTraitAndSneakClickGivesTheNextOne(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 4, 0, 4);
        UUID id = home(h, p, null);
        h.runAfterDelay(2, () -> {
            be(h).refresh(h.getLevel());
            FairyProfile q = p.getData(FairyCompanion.FAIRY_DATA).profile(id);
            FairyHomeLife.Job before = FairyHomeLife.job(q);
            h.assertTrue(before != FairyHomeLife.Job.COOK && before != FairyHomeLife.Job.HELPER, "a job that suits her trait, never the cook: " + before);
            h.assertTrue(be(h).clicked(p, standIn(h)), "she says hello");
            h.assertTrue(FairyHomeLife.job(p.getData(FairyCompanion.FAIRY_DATA).profile(id)) == before, "a plain click keeps her job");
            p.setShiftKeyDown(true);
            h.assertTrue(be(h).clicked(p, standIn(h)), "sneak-click");
            h.assertTrue(FairyHomeLife.job(p.getData(FairyCompanion.FAIRY_DATA).profile(id)) == before.next(), "the next job");
            p.setShiftKeyDown(false);
            done(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 60)
    public static void theGardenerGrowsCropsAndPlantsFlowersFromThePantry(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 2, 0, 2);
        home(h, p, FairyHomeLife.Job.GARDENER);
        h.setBlock(new BlockPos(6, -1, 5), Blocks.FARMLAND);
        h.setBlock(new BlockPos(6, 0, 5), Blocks.WHEAT);
        h.runAfterDelay(2, () -> {
            be(h).refresh(h.getLevel());
            be(h).chore(h.getLevel());
            h.assertTrue(h.getLevel().getBlockState(h.absolutePos(new BlockPos(6, 0, 5))).getValue(CropBlock.AGE) > 0, "the wheat grew");
            h.assertTrue(be(h).today(FairyHomeLife.GROWN) == 1, "counted");
            h.setBlock(new BlockPos(6, 0, 5), Blocks.AIR);
            h.setBlock(new BlockPos(6, -1, 5), Blocks.GRASS_BLOCK);
            chest(h).setItem(0, new ItemStack(Items.POPPY, 2));
            be(h).chore(h.getLevel());
            h.assertTrue(chest(h).countItem(Items.POPPY) == 1, "a poppy from the pantry");
            h.assertTrue(h.getLevel().getBlockState(h.absolutePos(new BlockPos(6, 0, 5))).is(Blocks.POPPY), "planted on the grass");
            done(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 60)
    public static void theDecoratorFillsEmptyPotsAndLightsCandles(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 2, 0, 2);
        home(h, p, FairyHomeLife.Job.DECORATOR);
        h.setBlock(new BlockPos(6, 0, 6), Blocks.FLOWER_POT);
        h.setBlock(new BlockPos(10, 0, 10), Blocks.CANDLE);
        for (int x = 9; x <= 11; x++) for (int z = 9; z <= 11; z++) h.setBlock(new BlockPos(x, 2, z), Blocks.STONE); // 1.3.2: a roof, so it's a dark spot
        h.runAfterDelay(5, () -> {
            be(h).refresh(h.getLevel());
            chest(h).setItem(0, new ItemStack(Items.DANDELION));
            be(h).chore(h.getLevel());
            h.assertTrue(h.getLevel().getBlockState(h.absolutePos(new BlockPos(6, 0, 6))).is(Blocks.POTTED_DANDELION), "the pot has a dandelion");
            h.assertTrue(chest(h).countItem(Items.DANDELION) == 0, "from the pantry");
            be(h).chore(h.getLevel());
            h.assertTrue(h.getLevel().getBlockState(h.absolutePos(new BlockPos(10, 0, 10))).getValue(net.minecraft.world.level.block.CandleBlock.LIT), "the candle is lit");
            h.assertTrue(be(h).today(FairyHomeLife.DECORATED) == 2, "two things made pretty");
            done(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 60)
    public static void theCookNeedsAStoveCooksMeatAndBakesButLeavesWheat(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 2, 0, 2);
        home(h, p, FairyHomeLife.Job.COOK);
        h.runAfterDelay(2, () -> {
            be(h).refresh(h.getLevel());
            chest(h).setItem(0, new ItemStack(Items.BEEF, 6));
            chest(h).setItem(1, new ItemStack(Items.WHEAT, 20));
            be(h).chore(h.getLevel());
            h.assertTrue(chest(h).countItem(Items.BEEF) == 6, "no stove, no cooking");
            h.setBlock(new BlockPos(10, 0, 6), Blocks.SMOKER);
            be(h).chore(h.getLevel());
            h.assertTrue(chest(h).countItem(Items.COOKED_BEEF) == FairyHomeLife.BATCH && chest(h).countItem(Items.BEEF) == 6 - FairyHomeLife.BATCH, "a batch of steak: " + chest(h).countItem(Items.COOKED_BEEF));
            be(h).chore(h.getLevel());
            be(h).chore(h.getLevel());
            for (int i = 0; i < 4; i++) be(h).chore(h.getLevel());
            h.assertTrue(chest(h).countItem(Items.BEEF) == 0, "all the beef");
            h.assertTrue(chest(h).countItem(Items.WHEAT) == FairyHomeLife.KEEP_WHEAT, "wheat left for the animals: " + chest(h).countItem(Items.WHEAT));
            h.assertTrue(chest(h).countItem(Items.BREAD) == 4, "bread: " + chest(h).countItem(Items.BREAD));
            done(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 60)
    public static void comingHomeAfterAWhileGetsAWelcomeAndAReport(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 2, 0, 2);
        home(h, p, FairyHomeLife.Job.FARMER);
        h.setBlock(new BlockPos(6, -1, 5), Blocks.FARMLAND);
        h.setBlock(new BlockPos(6, 0, 5), Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 7));
        h.runAfterDelay(2, () -> {
            be(h).refresh(h.getLevel());
            be(h).chore(h.getLevel());
            h.assertTrue(be(h).today(FairyHomeLife.HARVESTED) == 1, "a crop harvested");
            h.assertTrue(!be(h).welcome(h.getLevel()), "first look: you were here all along");
            h.assertTrue(!be(h).welcome(h.getLevel()), "still no welcome");
            be(h).forgetLastNear(h.getLevel().getGameTime() - FairyHouseBlockEntity.AWAY_TICKS - 20);
            h.assertTrue(be(h).welcome(h.getLevel()), "back after a while: welcome home");
            h.assertTrue(!be(h).welcome(h.getLevel()), "only once");
            done(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 60)
    public static void busyworkFindsStationsNearHome(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 2, 0, 2);
        home(h, p, null);
        h.setBlock(new BlockPos(6, 0, 10), Blocks.LECTERN);
        h.setBlock(new BlockPos(10, 0, 10), Blocks.COMPOSTER);
        h.runAfterDelay(2, () -> {
            h.assertTrue(FairyHomeLife.isStation(Blocks.LECTERN.defaultBlockState()) && !FairyHomeLife.isStation(Blocks.STONE.defaultBlockState()), "stations");
            be(h).refresh(h.getLevel());
            for (int i = 0; i < 6; i++) be(h).busywork(h.getLevel()); // nothing found yet: nothing happens, no error
            done(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 60)
    public static void theRingTakesYourPetsAndSneakingFriendsOnly(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        ServerPlayer friend = player(h, 10, 0, 8), stranger = player(h, 8, 0, 11);
        friend.setShiftKeyDown(true);
        var dog = h.spawn(EntityType.WOLF, new BlockPos(6, 0, 8));
        dog.tame(p);
        var sitting = h.spawn(EntityType.WOLF, new BlockPos(6, 0, 6));
        sitting.tame(p);
        sitting.setOrderedToSit(true);
        var wild = h.spawn(EntityType.WOLF, new BlockPos(10, 0, 10));
        var l = cubicdreams.fairycompanion.entity.FairyExplorer.ringCompanions(p);
        h.assertTrue(l.contains(dog) && l.contains(friend), "your dog and the sneaking friend come along");
        h.assertTrue(!l.contains(sitting) && !l.contains(wild) && !l.contains(stranger) && !l.contains(p), "not the sitting dog, a wild wolf, someone standing or you");
        friend.setShiftKeyDown(false);
        h.getLevel().removePlayerImmediately(friend, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
        h.getLevel().removePlayerImmediately(stranger, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
        done(h, p);
    }

    @GameTest(template = ARENA, timeoutTicks = 60)
    public static void theGuardLightsUpAMonsterNearHomeEvenWithoutAChest(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 2, 0, 2);
        home(h, p, FairyHomeLife.Job.GUARD);
        h.setBlock(CHEST, Blocks.AIR);
        var z = h.spawn(EntityType.ZOMBIE, new BlockPos(14, 0, 14));
        z.setNoAi(true);
        h.runAfterDelay(2, () -> {
            be(h).refresh(h.getLevel());
            be(h).chore(h.getLevel());
            h.assertTrue(z.hasEffect(net.minecraft.world.effect.MobEffects.GLOWING), "the zombie glows");
            h.assertTrue(be(h).today(FairyHomeLife.GUARDED) == 1, "counted");
            z.discard();
            done(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 60)
    public static void theTinkererMendsAWornToolAtABench(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 2, 0, 2);
        home(h, p, FairyHomeLife.Job.TINKERER);
        h.runAfterDelay(2, () -> {
            be(h).refresh(h.getLevel());
            ItemStack pick = new ItemStack(Items.IRON_PICKAXE);
            pick.setDamageValue(100);
            chest(h).setItem(0, pick);
            be(h).chore(h.getLevel());
            h.assertTrue(chest(h).getItem(0).getDamageValue() == 100, "no bench, no mending");
            h.setBlock(new BlockPos(6, 0, 10), Blocks.CRAFTING_TABLE);
            be(h).chore(h.getLevel());
            h.assertTrue(chest(h).getItem(0).getDamageValue() == 100 - Items.IRON_PICKAXE.getDefaultInstance().getMaxDamage() / FairyHomeLife.MEND_PARTS, "mended a little: " + chest(h).getItem(0).getDamageValue());
            done(h, p);
        });
    }

    // ------------------------------------------------------------------ quests

    // Apply overrides only for the synchronous spawn. Other arenas run during delayed callbacks.
    private static boolean startNearby(ServerPlayer p, boolean thief, int duration) {
        int bmin=FairyQuests.BOTTLE_MIN, bmax=FairyQuests.BOTTLE_MAX;
        int nmin=FairyQuests.NEMESIS_MIN, nmax=FairyQuests.NEMESIS_MAX;
        boolean shy=FairyQuests.LIGHT_SHY;
        int ticks=FairyQuests.TICKS;
        try {
            FairyQuests.BOTTLE_MIN=FairyQuests.NEMESIS_MIN=3;
            FairyQuests.BOTTLE_MAX=FairyQuests.NEMESIS_MAX=6;
            if (thief) FairyQuests.LIGHT_SHY=false;
            if (duration>0) FairyQuests.TICKS=duration;
            return thief ? FairyQuests.startNemesis(p,FairyManager.get(p)) : FairyQuests.startBottle(p,FairyManager.get(p));
        } finally {
            FairyQuests.BOTTLE_MIN=bmin;
            FairyQuests.BOTTLE_MAX=bmax;
            FairyQuests.NEMESIS_MIN=nmin;
            FairyQuests.NEMESIS_MAX=nmax;
            FairyQuests.LIGHT_SHY=shy;
            FairyQuests.TICKS=ticks;
        }
    }

    @GameTest(template = ARENA, timeoutTicks = 80)
    public static void aFriendInABottleIsLetOutBySneakingNextToIt(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        h.runAfterDelay(2, () -> {
            boolean ok = startNearby(p,false,0);
            h.assertTrue(ok, "she asks");
            var q = cubicdreams.fairycompanion.entity.FairyQuests.of(p);
            h.assertTrue(q != null && q.kind.equals("bottle"), "a bottle quest");
            var bottle = (net.minecraft.world.entity.item.ItemEntity) h.getLevel().getEntity(q.target);
            h.assertTrue(bottle != null && bottle.getTags().contains(cubicdreams.fairycompanion.entity.FairyQuests.TAG) && bottle.getItem().is(FairyCompanion.FAIRY_JAR.get()), "a corked bottle on the ground");
            cubicdreams.fairycompanion.entity.FairyQuests.tickSecond(p);
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyQuests.of(p) != null, "walking past isn't enough");
            p.moveTo(bottle.getX(), bottle.getY(), bottle.getZ());
            p.setShiftKeyDown(true);
            cubicdreams.fairycompanion.entity.FairyQuests.tickSecond(p);
            p.setShiftKeyDown(false);
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyQuests.of(p) == null && !bottle.isAlive(), "the cork is out");
            h.assertTrue(p.getInventory().countItem(FairyCompanion.FAIRY_TREAT.get()) == 2, "two Fairy Treats");
            h.assertTrue(!h.getLevel().getEntitiesOfClass(WildFairyEntity.class, new AABB(p.blockPosition()).inflate(4), w -> w.isFree()).isEmpty(), "and a wild fairy to befriend");
            h.getLevel().getEntitiesOfClass(WildFairyEntity.class, new AABB(p.blockPosition()).inflate(8), w -> w.isFree()).forEach(net.minecraft.world.entity.Entity::discard);
            done(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 80)
    public static void herNemesisDropsHerFavouriteThingHoweverItGoes(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        UUID id = fairy(p).id();
        FairyManager.updateFairy(p, id, q -> q.withExtra("enemy", "minecraft:zombie").withExtra("favourite", "minecraft:apple"));
        int points = fairy(p).bonusPoints(), joy = fairy(p).happiness();
        h.runAfterDelay(2, () -> {
            BlockPos open = h.absolutePos(new BlockPos(8, 0, 8));
            boolean sunny = h.getLevel().isDay() && h.getLevel().getBrightness(net.minecraft.world.level.LightLayer.SKY, open) > 7;
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyQuests.canStay(h.getLevel(), open) != sunny, "safeguard 1: never out in the sun");
            boolean ok = startNearby(p,true,0);
            h.assertTrue(ok, "she asks (difficulty " + h.getLevel().getDifficulty() + ")");
            var q = cubicdreams.fairycompanion.entity.FairyQuests.of(p);
            var thief = (net.minecraft.world.entity.monster.Zombie) h.getLevel().getEntity(q.target);
            h.assertTrue(thief != null && thief.getMainHandItem().is(Items.APPLE) && thief.isPersistenceRequired(), "a zombie with her apple, and it stays");
            thief.setNoAi(true);
            thief.discard(); // gone without a fight (burnt up, say)
            cubicdreams.fairycompanion.entity.FairyQuests.tickSecond(p);
            h.assertTrue(q.dropped, "the apple drops where it was");
            var apple = (net.minecraft.world.entity.item.ItemEntity) h.getLevel().getEntity(q.target);
            h.assertTrue(apple != null && apple.getItem().is(Items.APPLE), "there it is");
            apple.setNoPickUpDelay();
            apple.playerTouch(p);
            cubicdreams.fairycompanion.entity.FairyQuests.tickSecond(p);
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyQuests.of(p) == null, "she has it back");
            h.assertTrue(p.getInventory().countItem(Items.APPLE) == 0, "it's hers, not yours");
            h.assertTrue(fairy(p).bonusPoints() == points + 1 && fairy(p).happiness() > joy, "a skill point and much happier");
            done(h, p);
        });
    }

    /** 2.0.2: another mod may change or re-equip a monster as it joins the world. Whoever carries her thing must really show it. */
    @GameTest(template = ARENA, timeoutTicks = 200)
    public static void everyThiefShowsHerThing(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        UUID id = fairy(p).id();
        FairyManager.updateFairy(p, id, q -> q.withExtra("enemy", "minecraft:zombie").withExtra("favourite", "minecraft:apple"));
        h.runAfterDelay(2, () -> {
            java.util.Map<String, Integer> wrong = new java.util.TreeMap<>();
            int asked = 0;
            for (int i = 0; i < 60; i++) {
                if (!startNearby(p, true, 0)) { wrong.merge("not asked", 1, Integer::sum); continue; }
                asked++;
                var e = h.getLevel().getEntity(cubicdreams.fairycompanion.entity.FairyQuests.of(p).target);
                if (!(e instanceof net.minecraft.world.entity.Mob m)) wrong.merge("gone: " + e, 1, Integer::sum);
                else {
                    if (!m.getMainHandItem().is(Items.APPLE)) wrong.merge(m.getType().toShortString() + " holds " + m.getMainHandItem() + " offhand " + m.getOffhandItem(), 1, Integer::sum);
                    if (!m.isPersistenceRequired()) wrong.merge("may despawn", 1, Integer::sum);
                }
                cubicdreams.fairycompanion.entity.FairyQuests.end(p, false);
            }
            h.assertTrue(wrong.isEmpty(), asked + " thieves, wrong: " + wrong);
            done(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 80)
    public static void anIgnoredQuestCleansUpAfterItself(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        h.runAfterDelay(2, () -> {
            boolean ok = startNearby(p,false,20);
            h.assertTrue(ok, "she asks");
            var bottle = h.getLevel().getEntity(cubicdreams.fairycompanion.entity.FairyQuests.of(p).target);
            h.assertTrue(bottle!=null && bottle.isAlive(),"bottle exists before timeout");
            h.runAfterDelay(30, () -> {
                cubicdreams.fairycompanion.entity.FairyQuests.tickSecond(p);
                h.assertTrue(cubicdreams.fairycompanion.entity.FairyQuests.of(p) == null && !bottle.isAlive(), "too late: the bottle is gone, no harm done");
                done(h, p);
            });
        });
    }

    // ------------------------------------------------------------------ pranks

    @GameTest(template = ARENA, timeoutTicks = 500)
    public static void thePumpkinPrankComesOffByItselfAndNeverTakesYourHelmet(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        boolean[] on = {false};
        h.runAfterDelay(5, () -> {
            p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyTraining.prank(p, FairyManager.get(p), cubicdreams.fairycompanion.entity.FairyTraining.Prank.PUMPKIN) == null, "not with a helmet on");
            p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, ItemStack.EMPTY);
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyTraining.prank(p, FairyManager.get(p), cubicdreams.fairycompanion.entity.FairyTraining.Prank.PUMPKIN) != null, "a pumpkin prank");
        });
        h.onEachTick(() -> {
            cubicdreams.fairycompanion.entity.FairyPranks.tick(p);
            if (cubicdreams.fairycompanion.entity.FairyPranks.isPrankPumpkin(p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD))) on[0] = true;
        });
        h.runAfterDelay(480, () -> {
            h.assertTrue(on[0], "it was on her head... your head");
            h.assertTrue(p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).isEmpty() && p.getInventory().countItem(Items.CARVED_PUMPKIN) == 0, "and came off");
            done(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 300)
    public static void sparklyStepsAndASerenade(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        h.runAfterDelay(5, () -> h.assertTrue(cubicdreams.fairycompanion.entity.FairyTraining.prank(p, FairyManager.get(p), cubicdreams.fairycompanion.entity.FairyTraining.Prank.SPARKLE) != null, "sparkles"));
        h.onEachTick(() -> cubicdreams.fairycompanion.entity.FairyPranks.tick(p));
        h.runAfterDelay(140, () -> {
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyPranks.sparkling(p), "your steps sparkle");
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyTraining.prank(p, FairyManager.get(p), cubicdreams.fairycompanion.entity.FairyTraining.Prank.SERENADE) != null, "and a song");
        });
        h.runAfterDelay(280, () -> done(h, p));
    }

    /** Every job, quest and prank line has its three wordings. */
    @GameTest(template = ARENA, timeoutTicks = 20)
    public static void everyNewLineHasThreeWordings(GameTestHelper h) {
        var l = net.minecraft.locale.Language.getInstance();
        java.util.List<String> keys = new java.util.ArrayList<>();
        for (FairyHomeLife.Job j : FairyHomeLife.Job.values()) {
            h.assertTrue(l.has("job.cubicdreams_fairy_companion." + j.key()), "job name " + j.key());
            keys.add("job_set." + j.key()); keys.add("home_hello." + j.key());
        }
        for (String k : FairyHomeLife.COUNTS) h.assertTrue(l.has("note.cubicdreams_fairy_companion." + k) && l.has("report.cubicdreams_fairy_companion." + k), "note and report " + k);
        keys.addAll(java.util.List.of("welcome_home", "welcome_home_all", "welcome_quiet", "guard_spotted", "ring_along", "ring_pets",
                "quest_bottle_ask", "quest_bottle_near", "quest_bottle_freed", "quest_bottle_friend", "quest_bottle_late",
                "quest_nemesis_ask", "quest_nemesis_remind", "quest_nemesis_pick", "quest_nemesis_dropped", "quest_nemesis_back", "quest_nemesis_gone",
                "prank.laces", "prank.pumpkin", "prank.pumpkin_off", "prank.raincloud", "prank.doodle", "prank.sparkle", "prank.serenade"));
        for (String k : keys) h.assertTrue(cubicdreams.fairycompanion.entity.FairyVoice.count("message.cubicdreams_fairy_companion." + k) == 3, "three wordings: " + k);
        h.succeed();
    }
}
