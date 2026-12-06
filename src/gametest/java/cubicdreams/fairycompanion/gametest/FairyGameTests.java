package cubicdreams.fairycompanion.gametest;

import cubicdreams.fairycompanion.Config;
import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.FairyData;
import cubicdreams.fairycompanion.data.FairyLights;
import cubicdreams.fairycompanion.data.FairyProfile;
import cubicdreams.fairycompanion.data.FairyTree;
import cubicdreams.fairycompanion.entity.FairyEntity;
import cubicdreams.fairycompanion.entity.FairyManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ObserverBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.Vec3;
import com.mojang.authlib.GameProfile;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;

/** Server-side tests for Fairy Companion. Run with: ./gradlew runGameTestServer */
@GameTestHolder(FairyCompanion.MODID)
@PrefixGameTestTemplate(false)
public final class FairyGameTests {
    private static final String ARENA = "arena";

    /**
     * A test player that is really in the level (so the fairy can find its owner) but has no network connection.
     * NeoForge's FakePlayer drops every packet, which keeps big modpacks (which sync data on join) happy.
 */
    private static ServerPlayer player(GameTestHelper h, int x, int y, int z) {
        FakePlayer p = new FakePlayer(h.getLevel(), new GameProfile(UUID.randomUUID(), "fairy-test"));
        move(h, p, Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(x, y, z))));
        h.getLevel().addNewPlayer(p);
        Config.RELIABILITY.set(java.util.List.of(1.0, 1.0, 1.0, 1.0, 1.0)); // spells always work, except in the "fizzle" batch
        Config.REVIVE_CHANCE.set(1.0);
        return p;
    }

    /** Gives the player a fairy (if needed) that has learned this branch up to this tier. */
    private static void teach(ServerPlayer p, FairyTree.Branch b, int tier) {
        FairyData d = p.getData(FairyCompanion.FAIRY_DATA);
        if (d.leaderProfile() == null) d = d.withFairy(p.getRandom());
        p.setData(FairyCompanion.FAIRY_DATA, d.withLeader(q -> {
            while (q.tier(b) < tier) q = q.addBonusPoints(1).learn(b);
            return q;
        }));
        FairyEntity f = FairyManager.get(p);
        if (f != null) f.syncProfile(p.getData(FairyCompanion.FAIRY_DATA).leaderProfile());
    }

    private static FairyProfile fairy(ServerPlayer p) { return p.getData(FairyCompanion.FAIRY_DATA).leaderProfile(); }

    private static void setSparkle(ServerPlayer p, float v) { FairyManager.updateLeader(p, q -> q.withSparkle(v)); }

    private static void move(GameTestHelper h, ServerPlayer p, Vec3 v) {
        p.moveTo(v.x, v.y, v.z, 0, 0);
    }

    private static void summon(ServerPlayer p) {
        FairyData d = p.getData(FairyCompanion.FAIRY_DATA);
        if (d.leaderProfile() == null) d = d.withFairy(p.getRandom());
        p.setData(FairyCompanion.FAIRY_DATA, d.withSummoned(true));
        FairyManager.ensure(p);
    }

    private static void done(GameTestHelper h, ServerPlayer p) {
        FairyManager.remove(p);
        h.getLevel().removePlayerImmediately(p, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
        h.succeed();
    }

    private static int countLights(ServerLevel level, BlockPos center, int r) {
        int n = 0;
        for (BlockPos q : BlockPos.betweenClosed(center.offset(-r, -r, -r), center.offset(r, r, r)))
            if (level.getBlockState(q).is(Blocks.LIGHT)) n++;
        return n;
    }

    private static int command(ServerPlayer p, String cmd) {
        p.getServer().getCommands().performPrefixedCommand(p.createCommandSourceStack(), cmd);
        return 0;
    }

    @GameTest(template = ARENA, timeoutTicks = 100)
    public static void summonPlacesTrackedLightAndDismissRemovesIt(GameTestHelper h) {
        ServerPlayer p = player(h, 8, 1, 8);
        summon(p);
        h.runAfterDelay(10, () -> {
            FairyEntity f = FairyManager.get(p);
            h.assertTrue(f != null, "fairy should exist after summon");
            h.assertTrue(!f.shouldBeSaved(), "fairy must never be saved to the world");
            BlockPos lp = f.getLightPos();
            h.assertTrue(lp != null && h.getLevel().getBlockState(lp).is(Blocks.LIGHT), "fairy should have a light block, got " + lp);
            h.assertTrue(h.getLevel().getBlockState(lp).getValue(net.minecraft.world.level.block.LightBlock.LEVEL) == 14, "light level should be 14");
            h.assertTrue(FairyLights.isTracked(h.getLevel(), lp), "light should be recorded");
            p.setData(FairyCompanion.FAIRY_DATA, p.getData(FairyCompanion.FAIRY_DATA).withSummoned(false));
            FairyManager.ensure(p);
            h.assertTrue(f.isRemoved(), "fairy should be gone after dismiss");
            h.assertTrue(!h.getLevel().getBlockState(lp).is(Blocks.LIGHT), "light should be removed after dismiss");
            h.assertTrue(!FairyLights.isTracked(h.getLevel(), lp), "light should no longer be recorded");
            done(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 120, batch = "far")
    public static void teleportsWhenOwnerIsFarAndLeavesNoLight(GameTestHelper h) {
        ServerPlayer p = player(h, 2, 1, 2);
        summon(p);
        h.runAfterDelay(5, () -> {
            BlockPos oldLight = FairyManager.get(p).getLightPos();
            Vec3 far = Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(2, 1, 2))).add(0, 0, 16);
            move(h, p, far);
            h.runAfterDelay(40, () -> {
                FairyEntity f = FairyManager.get(p);
                h.assertTrue(f != null && f.distanceTo(p) < 6, "fairy should have caught up, distance " + (f == null ? -1 : f.distanceTo(p)));
                h.assertTrue(oldLight == null || !h.getLevel().getBlockState(oldLight).is(Blocks.LIGHT), "old light should be gone");
                // count only around this test's own path: a wider box reaches into the neighbouring test area of the same batch
                h.assertTrue(countLights(h.getLevel(), h.absolutePos(new BlockPos(2, 2, 2)), 4) == 0, "no light may stay behind at the start");
                h.assertTrue(countLights(h.getLevel(), p.blockPosition(), 6) <= 1, "only one light may exist near the owner");
                done(h, p);
            });
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 100)
    public static void commandsChangeColourNameLightAndMode(GameTestHelper h) {
        ServerPlayer p = player(h, 8, 1, 8);
        command(p, "fairy summon");
        h.runAfterDelay(5, () -> {
            FairyEntity f = FairyManager.get(p);
            h.assertTrue(f != null, "summon command should create a fairy");
            command(p, "fairy color red");
            int red = DyeColor.RED.getTextureDiffuseColor() & 0xFFFFFF;
            h.assertTrue(f.getColor() == red && p.getData(FairyCompanion.FAIRY_DATA).color() == red, "colour should be red");
            command(p, "fairy color #12AB34");
            h.assertTrue(f.getColor() == 0x12AB34, "hex colour should apply");
            command(p, "fairy color notacolour");
            h.assertTrue(f.getColor() == 0x12AB34, "bad colour must not change anything");
            command(p, "fairy name Pip the Bright");
            h.assertTrue(f.getCustomName() != null && f.getCustomName().getString().equals("Pip the Bright"), "name should apply");
            h.assertTrue(p.getData(FairyCompanion.FAIRY_DATA).name().equals("Pip the Bright"), "name should be stored on the player");
            command(p, "fairy stay");
            h.assertTrue(f.getState() == FairyEntity.State.STAY, "stay should switch to lantern mode");
            command(p, "fairy follow");
            h.assertTrue(f.getState() == FairyEntity.State.FOLLOW, "follow should end lantern mode");
            command(p, "fairy light off");
            h.runAfterDelay(3, () -> {
                h.assertTrue(f.getLightPos() == null && countLights(h.getLevel(), f.blockPosition(), 3) == 0, "light off should remove the light");
                command(p, "fairy light on");
                h.runAfterDelay(3, () -> {
                    h.assertTrue(f.getLightPos() != null, "light on should bring the light back");
                    command(p, "fairy dismiss");
                    h.assertTrue(FairyManager.get(p) == null, "dismiss should remove the fairy");
                    h.assertTrue(countLights(h.getLevel(), h.absolutePos(new BlockPos(8, 3, 8)), 8) == 0, "no light after dismiss");
                    done(h, p);
                });
            });
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 60)
    public static void lightNeverTriggersObservers(GameTestHelper h) {
        BlockPos obs = new BlockPos(8, 3, 10);
        h.setBlock(obs, Blocks.OBSERVER.defaultBlockState().setValue(ObserverBlock.FACING, Direction.NORTH)); // watches (8,3,9)
        boolean[] armed = {false};
        // registered up front: adding tick tasks from inside a running task makes the harness re-run tasks
        h.onEachTick(() -> { if (armed[0]) h.assertBlockState(obs, s -> !s.getValue(ObserverBlock.POWERED), () -> "observer fired"); });
        h.runAfterDelay(6, () -> {
            ServerPlayer p = player(h, 8, 1, 4);
            summon(p);
            FairyEntity f = FairyManager.get(p);
            f.setNoAi(true);
            armed[0] = true;
            Vec3 spot = Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(8, 3, 9))).add(0, 0.05, 0);
            f.moveTo(spot.x, spot.y, spot.z, 0, 0);
            f.updateLight();
            h.assertTrue(h.absolutePos(new BlockPos(8, 3, 9)).equals(f.getLightPos()), "light should be in front of the observer, got " + f.getLightPos());
            h.runAfterDelay(8, () -> {
                f.moveTo(spot.x + 3, spot.y, spot.z, 0, 0); // move away: light removed in front of the observer
                f.updateLight();
                h.assertTrue(!h.getLevel().getBlockState(h.absolutePos(new BlockPos(8, 3, 9))).is(Blocks.LIGHT), "old light should be gone");
                h.runAfterDelay(8, () -> done(h, p));
            });
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 60)
    public static void logoutRemovesFairyAndLight(GameTestHelper h) {
        ServerPlayer p = player(h, 8, 1, 8);
        summon(p);
        h.runAfterDelay(8, () -> {
            FairyEntity f = FairyManager.get(p);
            BlockPos lp = f.getLightPos();
            FairyManager.remove(p); // what the logout event does
            h.assertTrue(f.isRemoved(), "fairy should be removed on logout");
            h.assertTrue(lp == null || !h.getLevel().getBlockState(lp).is(Blocks.LIGHT), "light should be removed on logout");
            h.getLevel().removePlayerImmediately(p, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
            h.succeed();
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 40, batch = "cleanup")
    public static void startupCleanupRemovesLeftoverLights(GameTestHelper h) {
        BlockPos pos = h.absolutePos(new BlockPos(3, 2, 3));
        h.assertTrue(FairyLights.place(h.getLevel(), pos, 14), "should place a light in air");
        h.setBlock(new BlockPos(4, 1, 4), Blocks.STONE);
        BlockPos stone = h.absolutePos(new BlockPos(4, 1, 4));
        h.assertTrue(!FairyLights.place(h.getLevel(), stone, 14), "must never replace a solid block; block was " + h.getLevel().getBlockState(stone));
        h.assertTrue(h.getLevel().getBlockState(stone).is(Blocks.STONE), "stone untouched");
        int removed = FairyLights.cleanup(h.getLevel());
        h.assertTrue(removed >= 1 && h.getLevel().getBlockState(pos).isAir(), "cleanup should remove the leftover light");
        h.succeed();
    }

    /** Two simulated minutes next to a chest full of diamonds, flowers, a lantern and chickens. */
    @GameTest(template = ARENA, timeoutTicks = 2600, batch = "soak")
    public static void soakMinuteOfPersonality(GameTestHelper h) {
        double oldCuriosity = Config.CURIOSITY.get();
        Config.CURIOSITY.set(4.0);
        BlockPos chestRel = new BlockPos(5, 1, 5);
        h.setBlock(chestRel, Blocks.CHEST);
        ChestBlockEntity chest = (ChestBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(chestRel));
        chest.setItem(0, new ItemStack(Items.DIAMOND, 3));
        h.setBlock(new BlockPos(11, 0, 11), Blocks.GRASS_BLOCK);
        h.setBlock(new BlockPos(11, 1, 11), Blocks.POPPY);
        h.setBlock(new BlockPos(4, 1, 11), Blocks.LANTERN);
        h.setBlock(new BlockPos(12, 1, 6), Blocks.OAK_FENCE);
        h.spawn(EntityType.CHICKEN, 10, 1, 4);
        h.spawn(EntityType.CHICKEN, 6, 1, 12);
        ServerPlayer p = player(h, 8, 1, 8);
        summon(p);
        Set<FairyEntity.State> seen = EnumSet.noneOf(FairyEntity.State.class);
        BlockPos center = h.absolutePos(new BlockPos(8, 3, 8));
        h.onEachTick(() -> {
            FairyEntity f = FairyManager.get(p);
            if (f == null) return;
            seen.add(f.getState());
            BlockPos lp = f.getLightPos();
            if (lp != null) h.assertTrue(h.getLevel().getBlockState(lp).is(Blocks.LIGHT), "tracked light missing at " + lp);
            int lights = countLights(h.getLevel(), center, 11);
            h.assertTrue(lights <= 1, "more than one light block: " + lights + " (state " + f.getState() + ")");
            h.assertTrue(f.distanceTo(p) <= Config.TELEPORT_DISTANCE.get() + 2, "fairy strayed too far: " + f.distanceTo(p));
        });
        h.runAfterDelay(2400, () -> {
            Config.CURIOSITY.set(oldCuriosity);
            ItemStack s = chest.getItem(0);
            h.assertTrue(s.is(Items.DIAMOND) && s.getCount() == 3, "chest contents changed: " + s);
            h.assertTrue(ChestBlockEntity.getOpenCount(h.getLevel(), h.absolutePos(chestRel)) == 0, "chest open count changed");
            org.slf4j.LoggerFactory.getLogger("cubicdreams_fairy_companion_test").info("Soak test saw states: {}", seen);
            h.assertTrue(seen.contains(FairyEntity.State.CURIOUS), "fairy never got curious; saw " + seen);
            h.assertTrue(seen.contains(FairyEntity.State.PERCH_SHOULDER) || seen.contains(FairyEntity.State.PERCH_BLOCK), "fairy never perched; saw " + seen);
            done(h, p);
        });
    }

    // ------------------------------------------------------------------ stage 2

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void learningSpendsPointsAndTimeEarnsMore(GameTestHelper h) {
        ServerPlayer p = player(h, 8, 1, 8);
        summon(p);
        h.assertTrue(fairy(p).availablePoints() == Config.STARTING_POINTS.get(), "a new fairy starts with the starting points");
        command(p, "fairy learn explorer");
        h.assertTrue(fairy(p).tier(FairyTree.Branch.EXPLORER) == 1 && fairy(p).availablePoints() == 0, "learning spends a point");
        command(p, "fairy learn explorer");
        h.assertTrue(fairy(p).tier(FairyTree.Branch.EXPLORER) == 1, "no points, nothing learned");
        FairyManager.addXp(p, FairyTree.costOfPoint(1));
        h.assertTrue(fairy(p).availablePoints() == 1, "fairy XP earns points, has " + fairy(p).availablePoints());
        float before = fairy(p).maxSparkle();
        command(p, "fairy learn healing");
        h.assertTrue(fairy(p).maxSparkle() > before, "the sparkle pool grows with every node");
        command(p, "fairy forget");
        h.assertTrue(fairy(p).spentPoints() == 0 && fairy(p).availablePoints() == 2, "forgetting gives the points back");
        done(h, p);
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void abilitiesCanBeSwitchedOff(GameTestHelper h) {
        ServerPlayer p = player(h, 8, 1, 8);
        teach(p, FairyTree.Branch.TRAINING, 1);
        summon(p);
        h.assertTrue(fairy(p).has(FairyTree.Ability.FETCH), "learned and on");
        command(p, "fairy toggle fetch");
        h.assertTrue(!fairy(p).has(FairyTree.Ability.FETCH) && fairy(p).knows(FairyTree.Ability.FETCH), "switched off but still learned");
        command(p, "fairy toggle fetch");
        h.assertTrue(fairy(p).has(FairyTree.Ability.FETCH), "back on");
        done(h, p);
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void oldFairyBecomesFirstOfTheRoster(GameTestHelper h) {
        net.minecraft.nbt.CompoundTag old = new net.minecraft.nbt.CompoundTag();
        old.putBoolean("summoned", true);
        old.putString("name", "moo");
        old.putInt("color", 0x123456);
        old.putInt("xp", 2500); // level 6 in 0.7.0
        old.putBoolean("fetch", false);
        FairyData d = FairyData.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE, old).getOrThrow();
        FairyProfile f = d.leaderProfile();
        h.assertTrue(d.roster().size() == 1 && f != null, "one fairy in the roster, leading");
        h.assertTrue(f.name().equals("moo") && f.color() == 0x123456, "same name and colour");
        h.assertTrue(f.availablePoints() == 6, "level 6 becomes 6 points to spend, has " + f.availablePoints());
        h.assertTrue(f.disabled().contains("fetch"), "fetch off stays off");
        var again = FairyData.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE,
                FairyData.CODEC.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE, d).getOrThrow()).getOrThrow();
        h.assertTrue(again.leaderProfile().id().equals(f.id()) && again.roster().size() == 1, "saves and loads in the new form");
        h.succeed();
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void treatsRefillSparkleAndPettingCheersUp(GameTestHelper h) {
        ServerPlayer p = player(h, 8, 1, 8);
        summon(p);
        FairyEntity f = FairyManager.get(p);
        setSparkle(p, 10);
        int happy = fairy(p).happiness();
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.POPPY, 2));
        p.interactOn(f, net.minecraft.world.InteractionHand.MAIN_HAND);
        h.assertTrue(Math.round(fairy(p).currentSparkle()) == 10 + Config.SPARKLE_TREAT.get(), "a flower gives sparkle, has " + fairy(p).currentSparkle());
        h.assertTrue(p.getMainHandItem().getCount() == 1, "one flower eaten");
        h.assertTrue(fairy(p).happiness() > happy, "treats make it happier");
        FairyManager.updateLeader(p, q -> q.withHappiness(10));
        f.syncProfile(fairy(p));
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        p.interactOn(f, net.minecraft.world.InteractionHand.MAIN_HAND);
        h.assertTrue(fairy(p).happiness() > 10, "petting cheers it up");
        done(h, p);
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void sparkleRefillsEverySecond(GameTestHelper h) {
        ServerPlayer p = player(h, 8, 1, 8);
        summon(p);
        // Diligent: a Dreamy fairy refills slower by day, which made this test fail now and then (set after summoning, which creates the fairy)
        p.setData(FairyCompanion.FAIRY_DATA, p.getData(FairyCompanion.FAIRY_DATA).withLeader(q -> q.withTrait(cubicdreams.fairycompanion.data.FairyProfile.Trait.DILIGENT)));
        setSparkle(p, 10);
        FairyManager.tickSecond(p);
        float now = fairy(p).currentSparkle();
        h.assertTrue(Math.abs(now - 10 - Config.SPARKLE_REFILL.get()) < 0.01, "refills about 1 a second, has " + now);
        h.assertTrue(FairyManager.get(p).getSparkle() < 0.2F, "the client sees it low");
        done(h, p);
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void stopKeyStopsSpells(GameTestHelper h) {
        ServerPlayer p = player(h, 8, 0, 8);
        teach(p, FairyTree.Branch.HEALING, 1);
        summon(p);
        FairyEntity f = FairyManager.get(p);
        f.stop(p);
        p.setHealth(5);
        cubicdreams.fairycompanion.entity.FairySpells.check(p);
        h.assertTrue(f.isStopped() && p.getHealth() == 5, "a stopped fairy does nothing");
        done(h, p);
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void fairyBottleLetsOutAndCallsBack(GameTestHelper h) {
        ServerPlayer p = player(h, 8, 1, 8);
        p.setData(FairyCompanion.FAIRY_DATA, p.getData(FairyCompanion.FAIRY_DATA).withFairy(p.getRandom())); // befriended earlier
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(FairyCompanion.FAIRY_BOTTLE.get()));
        FairyCompanion.FAIRY_BOTTLE.get().use(h.getLevel(), p, net.minecraft.world.InteractionHand.MAIN_HAND);
        h.assertTrue(FairyManager.get(p) != null, "bottle should let the fairy out");
        p.getCooldowns().removeCooldown(FairyCompanion.FAIRY_BOTTLE.get());
        FairyCompanion.FAIRY_BOTTLE.get().use(h.getLevel(), p, net.minecraft.world.InteractionHand.MAIN_HAND);
        h.assertTrue(FairyManager.get(p) == null, "bottle should call the fairy back");
        h.assertTrue(p.getMainHandItem().is(FairyCompanion.FAIRY_BOTTLE.get()), "bottle must not be used up");
        done(h, p);
    }

    @GameTest(template = ARENA, timeoutTicks = 500)
    public static void treasureSensePointsAtBuriedDiamonds(GameTestHelper h) {
        for (BlockPos q : BlockPos.betweenClosed(new BlockPos(6, 1, 12), new BlockPos(10, 4, 14))) h.setBlock(q, Blocks.STONE);
        BlockPos ore = new BlockPos(8, 2, 13);
        h.setBlock(ore, Blocks.DIAMOND_ORE);
        ServerPlayer p = player(h, 8, 1, 7);
        teach(p, FairyTree.Branch.EXPLORER, 3);
        summon(p);
        h.succeedWhen(() -> {
            FairyEntity f = FairyManager.get(p);
            h.assertTrue(f != null && f.getPointBlock().isPresent(), "not pointing yet");
            h.assertTrue(f.getPointBlock().get().equals(h.absolutePos(ore)), "pointing at the wrong block " + f.getPointBlock().get());
            FairyManager.remove(p);
            h.getLevel().removePlayerImmediately(p, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 500)
    public static void treasureSenseFindsUnopenedLootChest(GameTestHelper h) {
        BlockPos chestRel = new BlockPos(12, 1, 12);
        h.setBlock(chestRel, Blocks.CHEST);
        ((ChestBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(chestRel)))
                .setLootTable(net.minecraft.world.level.storage.loot.BuiltInLootTables.SIMPLE_DUNGEON, 42L);
        ServerPlayer p = player(h, 8, 1, 8);
        teach(p, FairyTree.Branch.EXPLORER, 3);
        summon(p);
        h.succeedWhen(() -> {
            FairyEntity f = FairyManager.get(p);
            h.assertTrue(f != null && f.getPointBlock().isPresent() && f.getPointBlock().get().equals(h.absolutePos(chestRel)), "not pointing at the loot chest");
            h.assertTrue(((ChestBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(chestRel))).getLootTable() != null, "pointing must not open the loot");
            FairyManager.remove(p);
            h.getLevel().removePlayerImmediately(p, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 420)
    public static void treasureSenseIsLockedBelowExplorerThree(GameTestHelper h) {
        h.setBlock(new BlockPos(8, 1, 12), Blocks.DIAMOND_ORE);
        ServerPlayer p = player(h, 8, 1, 8);
        teach(p, FairyTree.Branch.EXPLORER, 2);
        summon(p);
        h.onEachTick(() -> {
            FairyEntity f = FairyManager.get(p);
            if (f != null) h.assertTrue(f.getPointBlock().isEmpty(), "Explorer 2 must not use treasure sense");
        });
        h.runAfterDelay(400, () -> done(h, p));
    }

    @GameTest(template = ARENA, timeoutTicks = 200, batch = "far")
    public static void wayfinderGuidesToMarkAndStops(GameTestHelper h) {
        clearArena(h); // leftovers from earlier tests (walls, ledges) can block the way
        ServerPlayer p = player(h, 2, 1, 2);
        teach(p, FairyTree.Branch.EXPLORER, 1);
        summon(p);
        command(p, "fairy mark Home");
        h.assertTrue(p.getData(FairyCompanion.FAIRY_DATA).marks().containsKey("home"), "mark should be stored (lower case)");
        command(p, "fairy mark stop");
        h.assertTrue(!p.getData(FairyCompanion.FAIRY_DATA).marks().containsKey("stop"), "reserved names must be refused");
        // stay inside the test area: only real players keep chunks ticking
        Vec3 away = Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(14, 1, 14)));
        move(h, p, away);
        h.runAfterDelay(30, () -> {
            command(p, "fairy guide home");
            FairyEntity f = FairyManager.get(p);
            h.assertTrue(f.getState() == FairyEntity.State.GUIDE, "fairy should be guiding, is " + f.getState());
            h.runAfterDelay(40, () -> {
                h.assertTrue(f.getState() == FairyEntity.State.GUIDE, "still guiding while far away, is " + f.getState());
                Vec3 fairyDir = f.position().subtract(p.position());
                h.assertTrue(fairyDir.z < -2 && fairyDir.x < -2, "fairy should lead towards home, offset " + fairyDir);
                move(h, p, Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(2, 1, 3))));
                h.runAfterDelay(20, () -> {
                    h.assertTrue(f.getGuideTarget() == null, "guiding should end on arrival");
                    command(p, "fairy unmark home");
                    h.assertTrue(p.getData(FairyCompanion.FAIRY_DATA).marks().isEmpty(), "unmark should remove it");
                    done(h, p);
                });
            });
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void wayfinderIsLockedWithoutExplorer(GameTestHelper h) {
        ServerPlayer p = player(h, 8, 1, 8);
        summon(p);
        command(p, "fairy mark here");
        command(p, "fairy guide here");
        h.assertTrue(FairyManager.get(p).getState() != FairyEntity.State.GUIDE, "an untrained fairy must not guide");
        done(h, p);
    }

    @GameTest(template = ARENA, timeoutTicks = 60)
    public static void warnsAboutAlmostBrokenTool(GameTestHelper h) {
        ServerPlayer p = player(h, 8, 1, 8);
        summon(p);
        ItemStack pick = new ItemStack(Items.DIAMOND_PICKAXE);
        pick.setDamageValue(pick.getMaxDamage() - 3);
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, pick);
        h.runAfterDelay(5, () -> {
            FairyManager.checkWarnings(p);
            FairyEntity f = FairyManager.get(p);
            h.assertTrue(f.getState() == FairyEntity.State.ALERT, "fairy should alert, is " + f.getState());
            h.runAfterDelay(50, () -> {
                FairyManager.checkWarnings(p);
                h.assertTrue(f.getState() != FairyEntity.State.ALERT, "must warn only once per item");
                done(h, p);
            });
        });
    }

    /** Only meaningful when the Lootr mod is in run/mods (as in ATM10); passes trivially otherwise. */
    @GameTest(template = ARENA, timeoutTicks = 500)
    public static void treasureSenseFindsLootrChest(GameTestHelper h) {
        var id = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("lootr", "lootr_chest");
        if (!net.minecraft.core.registries.BuiltInRegistries.BLOCK.containsKey(id)) { h.succeed(); return; }
        BlockPos chestRel = new BlockPos(12, 1, 12);
        h.setBlock(chestRel, net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(id));
        ServerPlayer p = player(h, 8, 1, 8);
        teach(p, FairyTree.Branch.EXPLORER, 3);
        summon(p);
        h.succeedWhen(() -> {
            FairyEntity f = FairyManager.get(p);
            h.assertTrue(f != null && f.getPointBlock().isPresent() && f.getPointBlock().get().equals(h.absolutePos(chestRel)), "not pointing at the Lootr chest");
            FairyManager.remove(p);
            h.getLevel().removePlayerImmediately(p, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
        });
    }

    // ------------------------------------------------------------------ stage 3

    private static void finish(GameTestHelper h, ServerPlayer p) {
        FairyManager.remove(p);
        h.getLevel().removePlayerImmediately(p, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
    }

    @GameTest(template = ARENA, timeoutTicks = 60)
    public static void warnsAboutLavaRightBeside(GameTestHelper h) {
        clearArena(h); // other tests build in this spot; lava under a leftover block wouldn't count as a danger
        h.setBlock(new BlockPos(9, -1, 8), Blocks.STONE);
        h.setBlock(new BlockPos(9, 0, 8), Blocks.LAVA); // a lava pit in the floor, next to the player
        ServerPlayer p = player(h, 8, 1, 8);
        p.setOnGround(true);
        teach(p, FairyTree.Branch.HAZARDS, 1);
        summon(p);
        h.runAfterDelay(5, () -> {
            FairyManager.checkHazards(p); // first call only learns where the player is
            FairyManager.checkHazards(p);
            FairyEntity f = FairyManager.get(p);
            h.assertTrue(f.getState() == FairyEntity.State.HAZARD, "fairy should warn about lava, is " + f.getState());
            h.assertTrue(h.absolutePos(new BlockPos(9, 0, 8)).equals(f.getHazardBlock()), "should hover over the lava, not " + f.getHazardBlock());
            keepChecking(h, p, 30);
            h.runAfterDelay(30, () -> {
                h.assertTrue(f.distanceToSqr(Vec3.atCenterOf(h.absolutePos(new BlockPos(9, 1, 8)))) < 2.5 * 2.5, "fairy should be over the lava");
                p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.FIRE_RESISTANCE, 200));
                done(h, p);
            });
        });
    }

    /** Runs the hazard check every 5 ticks, as the player tick does (FakePlayers don't tick). */
    private static void keepChecking(GameTestHelper h, ServerPlayer p, int ticks) {
        for (int k = 5; k <= ticks; k += 5) h.runAfterDelay(k, () -> FairyManager.checkHazards(p));
    }

    /** The warning lasts while you stay near the lava (play-test: it used to end after a second or two), and ends when you walk off. */
    @GameTest(template = ARENA, timeoutTicks = 180)
    public static void lavaWarningHoldsWhileNearThenReleases(GameTestHelper h) {
        clearArena(h); // other tests build in this spot; lava under a leftover block wouldn't count as a danger
        h.setBlock(new BlockPos(9, -1, 8), Blocks.STONE);
        h.setBlock(new BlockPos(9, 0, 8), Blocks.LAVA);
        ServerPlayer p = player(h, 8, 1, 8);
        p.setOnGround(true);
        teach(p, FairyTree.Branch.HAZARDS, 1);
        summon(p);
        h.runAfterDelay(5, () -> {
            FairyManager.checkHazards(p);
            FairyManager.checkHazards(p);
            FairyEntity f = FairyManager.get(p);
            h.assertTrue(f.getState() == FairyEntity.State.HAZARD, "fairy should warn about lava, is " + f.getState());
            keepChecking(h, p, 80);
            h.runAfterDelay(85, () -> {
                h.assertTrue(f.getState() == FairyEntity.State.HAZARD, "still beside the lava after 4 s, the warning should hold, is " + f.getState());
                for (int i = 1; i <= 5; i++) { // walk away in the structure's -x, 1.5 blocks a step
                    move(h, p, h.absoluteVec(new Vec3(8.5 - 1.5 * i, 1, 8.5)));
                    FairyManager.checkHazards(p);
                }
                h.runAfterDelay(25, () -> {
                    h.assertTrue(f.getState() != FairyEntity.State.HAZARD, "walked 8 blocks away, the warning should end, is " + f.getState());
                    p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.FIRE_RESISTANCE, 200));
                    done(h, p);
                });
            });
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 60)
    public static void warnsAboutDeepDropUnlessSneaking(GameTestHelper h) {
        for (BlockPos q : BlockPos.betweenClosed(new BlockPos(3, 0, 7), new BlockPos(8, 9, 9))) h.setBlock(q, Blocks.STONE);
        for (BlockPos q : BlockPos.betweenClosed(new BlockPos(9, 0, 7), new BlockPos(11, 11, 9))) h.setBlock(q, Blocks.AIR);
        ServerPlayer p = player(h, 7, 10, 8); // on a ledge 11 blocks above the arena floor (y = -1); the edge is at x = 9
        p.setOnGround(true);
        teach(p, FairyTree.Branch.HAZARDS, 1);
        summon(p);
        h.runAfterDelay(5, () -> {
            FairyEntity f = FairyManager.get(p);
            // test structures may be rotated: always move in the structure's own +x
            FairyManager.checkHazards(p);
            p.setShiftKeyDown(true);
            move(h, p, h.absoluteVec(new Vec3(8.1, 10, 8.5)));
            p.setOnGround(true);
            FairyManager.checkHazards(p);
            h.assertTrue(f.getState() != FairyEntity.State.HAZARD, "sneaking keeps you on the edge, no warning expected");
            p.setShiftKeyDown(false);
            move(h, p, h.absoluteVec(new Vec3(8.6, 10, 8.5)));
            p.setOnGround(true);
            FairyManager.checkHazards(p);
            h.assertTrue(f.getState() == FairyEntity.State.HAZARD, "fairy should warn about the drop, is " + f.getState() + " onGround=" + p.onGround() + " pos=" + p.position()
                    + " ahead=" + h.getLevel().getBlockState(h.absolutePos(new BlockPos(9, 9, 8))) + " under=" + h.getLevel().getBlockState(p.blockPosition().below())
                    + " floor0=" + h.getLevel().getBlockState(h.absolutePos(new BlockPos(9, 0, 8))) + " floorM1=" + h.getLevel().getBlockState(h.absolutePos(new BlockPos(9, -1, 8))));
            h.assertTrue(f.getHazardBlock() != null && f.getHazardBlock().getX() == h.absolutePos(new BlockPos(9, 10, 8)).getX(), "should mark the edge, not " + f.getHazardBlock());
            done(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 60)
    public static void warnsAboutADeepHoleBesideThePath(GameTestHelper h) {
        for (BlockPos q : BlockPos.betweenClosed(new BlockPos(2, 0, 5), new BlockPos(13, 9, 11))) h.setBlock(q, Blocks.STONE);
        for (int y = 0; y <= 11; y++) h.setBlock(new BlockPos(9, y, 9), Blocks.AIR); // a one-block hole, 10 deep, a step to the side
        ServerPlayer p = player(h, 6, 10, 8);
        p.setOnGround(true);
        teach(p, FairyTree.Branch.HAZARDS, 1);
        summon(p);
        h.runAfterDelay(5, () -> {
            FairyEntity f = FairyManager.get(p);
            FairyManager.checkHazards(p);
            move(h, p, h.absoluteVec(new Vec3(7.6, 10, 8.5)));
            p.setOnGround(true);
            FairyManager.checkHazards(p);
            h.assertTrue(f.getState() == FairyEntity.State.HAZARD && h.absolutePos(new BlockPos(9, 10, 9)).equals(f.getHazardBlock()),
                    "the hole should be pointed out, state " + f.getState() + " at " + f.getHazardBlock());
            for (BlockPos q : BlockPos.betweenClosed(new BlockPos(2, 0, 5), new BlockPos(13, 11, 11))) h.setBlock(q, Blocks.AIR);
            done(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 60)
    public static void warnsAboutALavaPitBelowTheEdge(GameTestHelper h) {
        for (BlockPos q : BlockPos.betweenClosed(new BlockPos(3, 0, 5), new BlockPos(13, 1, 11))) h.setBlock(q, Blocks.STONE);
        h.setBlock(new BlockPos(11, 1, 8), Blocks.AIR);
        h.setBlock(new BlockPos(11, 0, 8), Blocks.LAVA); // a pit sunk two blocks below where you walk
        h.setBlock(new BlockPos(6, 0, 8), Blocks.LAVA); // and lava under the floor, which is no danger
        ServerPlayer p = player(h, 8, 2, 8);
        p.setOnGround(true);
        teach(p, FairyTree.Branch.HAZARDS, 1);
        summon(p);
        h.runAfterDelay(5, () -> {
            FairyEntity f = FairyManager.get(p);
            FairyManager.checkHazards(p);
            move(h, p, h.absoluteVec(new Vec3(9.3, 2, 8.5)));
            p.setOnGround(true);
            FairyManager.checkHazards(p);
            h.assertTrue(f.getState() == FairyEntity.State.HAZARD && h.absolutePos(new BlockPos(11, 0, 8)).equals(f.getHazardBlock()),
                    "the sunken lava pit should be pointed out, state " + f.getState() + " at " + f.getHazardBlock());
            // leave the arena empty for the next test that uses this spot
            for (BlockPos q : BlockPos.betweenClosed(new BlockPos(3, 0, 5), new BlockPos(13, 1, 11))) h.setBlock(q, Blocks.AIR);
            done(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 20)
    public static void fairiesWorkEvenWithMobGriefingOff(GameTestHelper h) {
        ServerPlayer p = player(h, 8, 1, 8);
        summon(p);
        var rule = h.getLevel().getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING);
        boolean was = rule.get();
        rule.set(false, h.getLevel().getServer());
        try {
            h.assertTrue(FairyManager.mayGrief(h.getLevel(), FairyManager.get(p)), "fairies work everywhere unless no-grief mode is on");
        } finally {
            rule.set(was, h.getLevel().getServer());
        }
        done(h, p);
    }

    @GameTest(template = ARENA, timeoutTicks = 60)
    public static void pointsOutTntNearby(GameTestHelper h) {
        clearArena(h);
        for (BlockPos q : BlockPos.betweenClosed(new BlockPos(2, 0, 2), new BlockPos(14, 0, 14))) h.setBlock(q, Blocks.STONE);
        h.setBlock(new BlockPos(13, 1, 8), Blocks.TNT); // 5 blocks away
        ServerPlayer p = player(h, 8, 1, 8);
        p.setOnGround(true);
        teach(p, FairyTree.Branch.HAZARDS, 1);
        summon(p);
        h.runAfterDelay(5, () -> {
            FairyEntity f = FairyManager.get(p);
            FairyManager.checkHazards(p); // the first check only learns where you are
            p.tickCount = 20; // a test player doesn't tick; the explosives check runs once a second
            FairyManager.checkHazards(p);
            h.assertTrue(f.getState() == FairyEntity.State.HAZARD && h.absolutePos(new BlockPos(13, 1, 8)).equals(f.getHazardBlock()),
                    "the TNT should be pointed out, state " + f.getState() + " at " + f.getHazardBlock());
            clearArena(h);
            done(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 60)
    public static void noDropWarningOnFlatGroundOrSmallStep(GameTestHelper h) {
        h.setBlock(new BlockPos(9, 1, 8), Blocks.STONE); // a step up ahead
        ServerPlayer p = player(h, 5, 1, 8);
        p.setOnGround(true);
        teach(p, FairyTree.Branch.HAZARDS, 1);
        summon(p);
        h.runAfterDelay(5, () -> {
            FairyEntity f = FairyManager.get(p);
            FairyManager.checkHazards(p);
            for (int i = 1; i <= 6; i++) {
                move(h, p, h.absoluteVec(new Vec3(5.5 + 0.5 * i, 1, 8.5)));
                p.setOnGround(true);
                FairyManager.checkHazards(p);
                h.assertTrue(f.getState() != FairyEntity.State.HAZARD, "no hazard here, but the fairy warned at step " + i);
            }
            done(h, p);
        });
    }

    /** A sealed stone room: inside, the only light is what we add. */
    private static void darkRoom(GameTestHelper h) {
        for (BlockPos q : BlockPos.betweenClosed(new BlockPos(3, 0, 3), new BlockPos(13, 5, 13))) {
            boolean shell = q.getX() == 3 || q.getX() == 13 || q.getZ() == 3 || q.getZ() == 13 || q.getY() == 5; // the arena floor is at y = -1
            h.setBlock(q, shell ? Blocks.STONE : Blocks.AIR);
        }
    }

    @GameTest(template = ARENA, timeoutTicks = 300)
    public static void darkSpotFinderShowsSpawnableSpotsAndDimsItsLight(GameTestHelper h) {
        darkRoom(h);
        ServerPlayer p = player(h, 8, 1, 8);
        teach(p, FairyTree.Branch.EXPLORER, 1);
        summon(p);
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.TORCH));
        BlockPos lo = h.absolutePos(new BlockPos(4, 0, 4)), hi = h.absolutePos(new BlockPos(12, 0, 12));
        int[] phase = {0};
        h.onEachTick(() -> {
            FairyEntity f = FairyManager.get(p);
            if (f == null) return;
            if (phase[0] == 0 && f.getState() == FairyEntity.State.DARK && !f.getDarkSpots().isEmpty()) {
                for (BlockPos s : f.getDarkSpots())
                    h.assertTrue(s.getX() >= lo.getX() && s.getX() <= hi.getX() && s.getZ() >= lo.getZ() && s.getZ() <= hi.getZ() && s.getY() == lo.getY(),
                            "dark spot outside the room floor: " + s + " lo=" + lo + " hi=" + hi + " floor0=" + h.getLevel().getBlockState(h.absolutePos(new BlockPos(8, 0, 8))));
                h.assertTrue(f.getLightPos() == null, "the fairy must dim its own light while showing dark spots");
                // light the room: a glowstone ceiling
                for (BlockPos q : BlockPos.betweenClosed(new BlockPos(4, 5, 4), new BlockPos(12, 5, 12))) h.setBlock(q, Blocks.GLOWSTONE);
                phase[0] = 1;
            } else if (phase[0] == 1 && f.getState() == FairyEntity.State.DARK && f.getDarkSpots().isEmpty()) {
                p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                phase[0] = 2;
            } else if (phase[0] == 2 && f.getState() != FairyEntity.State.DARK) {
                phase[0] = 3;
                h.runAfterDelay(5, () -> {
                    h.assertTrue(f.getLightPos() != null, "the light should come back after putting the torch away");
                    done(h, p);
                });
            }
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 120)
    public static void darkSpotFinderIsLockedWithoutExplorer(GameTestHelper h) {
        darkRoom(h);
        ServerPlayer p = player(h, 8, 1, 8);
        summon(p);
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.TORCH));
        h.onEachTick(() -> {
            FairyEntity f = FairyManager.get(p);
            if (f != null) h.assertTrue(f.getState() != FairyEntity.State.DARK, "an untrained fairy must not look for dark spots");
        });
        h.runAfterDelay(100, () -> done(h, p));
    }

    /** Horizontal distance squared (dropped items may settle a little lower). */
    private static double flat(Vec3 v, BlockPos b) {
        double dx = v.x - (b.getX() + 0.5), dz = v.z - (b.getZ() + 0.5);
        return dx * dx + dz * dz;
    }

    private static net.minecraft.world.entity.item.ItemEntity dropItem(GameTestHelper h, BlockPos rel, net.minecraft.world.item.Item item) {
        Vec3 v = Vec3.atBottomCenterOf(h.absolutePos(rel));
        var e = new net.minecraft.world.entity.item.ItemEntity(h.getLevel(), v.x, v.y, v.z, new ItemStack(item), 0, 0, 0);
        e.setNoPickUpDelay();
        h.getLevel().addFreshEntity(e);
        return e;
    }

    private static java.util.List<net.minecraft.world.entity.item.ItemEntity> itemsNear(GameTestHelper h, Vec3 at, double r, net.minecraft.world.item.Item item) {
        return h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(at, at).inflate(r),
                e -> e.isAlive() && e.getItem().is(item));
    }

    @GameTest(template = ARENA, timeoutTicks = 400)
    public static void fetchesDroppedItemsButNotThrownOrIgnoredOnes(GameTestHelper h) {
        ServerPlayer p = player(h, 4, 1, 8);
        teach(p, FairyTree.Branch.TRAINING, 1);
        summon(p);
        command(p, "fairy fetch ignore minecraft:dirt");
        h.assertTrue(p.getData(FairyCompanion.FAIRY_DATA).ignore().contains("minecraft:dirt"), "dirt should be on the ignore list");
        dropItem(h, new BlockPos(12, 1, 8), Items.DIAMOND);
        var dirt = dropItem(h, new BlockPos(12, 1, 11), Items.DIRT);
        var thrown = dropItem(h, new BlockPos(12, 1, 5), Items.COBBLESTONE);
        thrown.setThrower(p);
        h.succeedWhen(() -> {
            var got = itemsNear(h, p.position(), 1.5, Items.DIAMOND);
            FairyEntity ff = FairyManager.get(p);
            h.assertTrue(!got.isEmpty(), "the diamond has not been brought yet: state=" + (ff == null ? "-" : ff.getState() + " carried=" + ff.getCarried() + " at " + ff.position())
                    + " player " + p.position() + " diamonds " + itemsNear(h, p.position(), 20, Items.DIAMOND).stream().map(e -> e.position() + " ground=" + e.onGround() + " v=" + e.getDeltaMovement() + " age=" + e.getAge() + " target=" + e.getTarget()).toList());
            h.assertTrue(p.getUUID().equals(got.get(0).getTarget()), "a fetched item should be meant for its owner");
            h.assertTrue(dirt.isAlive() && dirt.distanceToSqr(p) > 4 * 4, "ignored dirt must stay: " + dirt.isAlive() + " at " + dirt.position() + " carried=" + (FairyManager.get(p) == null ? "-" : FairyManager.get(p).getCarried()));
            h.assertTrue(thrown.isAlive() && thrown.distanceToSqr(p) > 4 * 4, "a thrown item must stay");
            finish(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 400)
    public static void fetchesFromStillWaterButNotFromAStream(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 4, 1, 8);
        teach(p, FairyTree.Branch.TRAINING, 1);
        summon(p);
        // a pond: one still water block in a stone basin; a stream: water running along a stone channel
        for (BlockPos q : BlockPos.betweenClosed(new BlockPos(11, 0, 7), new BlockPos(13, 1, 9))) h.setBlock(q, Blocks.STONE);
        h.setBlock(new BlockPos(12, 1, 8), Blocks.WATER);
        for (BlockPos q : BlockPos.betweenClosed(new BlockPos(10, 0, 12), new BlockPos(14, 1, 14))) h.setBlock(q, Blocks.STONE);
        for (int x = 11; x <= 13; x++) h.setBlock(new BlockPos(x, 1, 13), Blocks.AIR);
        h.setBlock(new BlockPos(11, 1, 13), Blocks.WATER);
        var pond = dropItem(h, new BlockPos(12, 2, 8), Items.DIAMOND);
        dropItem(h, new BlockPos(13, 2, 13), Items.EMERALD);
        h.succeedWhen(() -> {
            h.assertTrue(!itemsNear(h, p.position(), 1.5, Items.DIAMOND).isEmpty(), "the diamond in the pond has not been brought yet: " + pond.position() + " fluid=" + h.getLevel().getFluidState(pond.blockPosition()));
            h.assertTrue(itemsNear(h, p.position(), 4, Items.EMERALD).isEmpty(), "an item in running water must stay");
            clearArena(h);
            for (var e : itemsNear(h, p.position(), 20, Items.EMERALD)) e.discard();
            finish(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 400)
    public static void wildFairiesFlyAround(GameTestHelper h) {
        clearArena(h);
        var w = h.spawn(FairyCompanion.WILD_FAIRY.get(), new BlockPos(8, 3, 8));
        var start = w.position();
        double[] far = {0}, fastest = {0};
        net.minecraft.world.phys.Vec3[] last = {start};
        h.onEachTick(() -> {
            far[0] = Math.max(far[0], w.position().distanceTo(start));
            fastest[0] = Math.max(fastest[0], w.position().distanceTo(last[0]));
            last[0] = w.position();
        });
        h.runAfterDelay(300, () -> {
            h.assertTrue(far[0] > 3, "a wild fairy should roam, got only " + String.format("%.2f", far[0]) + " blocks from where it appeared in 15 s");
            h.assertTrue(fastest[0] < 0.3, "and drift gently, not dart: fastest " + String.format("%.2f", fastest[0]) + " blocks a tick");
            w.discard();
            h.succeed();
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 400)
    public static void fetchOffAndDismissNeverLoseItems(GameTestHelper h) {
        ServerPlayer p = player(h, 4, 1, 8);
        teach(p, FairyTree.Branch.TRAINING, 1);
        summon(p);
        command(p, "fairy fetch off");
        var gem = dropItem(h, new BlockPos(12, 1, 8), Items.EMERALD);
        boolean[] armed = {false}, dismissed = {false};
        h.runAfterDelay(100, () -> {
            h.assertTrue(gem.isAlive(), "with fetching off, the item must stay");
            command(p, "fairy fetch on");
            armed[0] = true;
        });
        h.onEachTick(() -> {
            FairyEntity f = FairyManager.get(p);
            if (armed[0] && !dismissed[0] && f != null && !f.getCarried().isEmpty()) {
                dismissed[0] = true;
                command(p, "fairy dismiss");
                h.assertTrue(!itemsNear(h, p.position(), 16, Items.EMERALD).isEmpty(), "the carried emerald must be dropped when dismissed");
                finish(h, p);
                h.succeed();
            }
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 600)
    public static void highlightCoversTheWholeVein(GameTestHelper h) {
        for (BlockPos q : BlockPos.betweenClosed(new BlockPos(6, 1, 12), new BlockPos(10, 4, 14))) h.setBlock(q, Blocks.STONE);
        BlockPos a = new BlockPos(8, 2, 13), b = new BlockPos(9, 2, 13);
        h.setBlock(a, Blocks.DIAMOND_ORE);
        h.setBlock(b, Blocks.DIAMOND_ORE);
        ServerPlayer p = player(h, 8, 1, 7);
        teach(p, FairyTree.Branch.EXPLORER, 3);
        summon(p);
        Set<BlockPos> pointed = new java.util.HashSet<>();
        h.onEachTick(() -> {
            FairyEntity f = FairyManager.get(p);
            if (f != null) f.getPointBlock().ifPresent(pointed::add);
        });
        h.runAfterDelay(560, () -> {
            h.assertTrue(pointed.size() == 1, "one vein should be announced once, got " + pointed);
            done(h, p);
        });
    }

    // ------------------------------------------------------------------ stage 4

    private static String hitInfo(GameTestHelper h, ServerPlayer p, net.minecraft.world.entity.Entity z) {
        var r = h.getLevel().clip(new net.minecraft.world.level.ClipContext(p.getEyePosition(), z.getEyePosition(), net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, p));
        return r.getType() + " " + r.getBlockPos() + " " + h.getLevel().getBlockState(r.getBlockPos()) + " rel " + h.relativePos(r.getBlockPos());
    }

    /** Earlier tests in the same spot can leave blocks behind (the arena only stores its floor), so start from empty air. */
    private static void clearArena(GameTestHelper h) {
        for (BlockPos q : BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(16, 8, 16))) h.setBlock(q, Blocks.AIR);
    }

    private static net.minecraft.world.entity.monster.Zombie hunter(GameTestHelper h, BlockPos rel, ServerPlayer target) {
        h.getLevel().getServer().setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
        var z = h.spawnWithNoFreeWill(EntityType.ZOMBIE, rel);
        z.setTarget(target);
        return z;
    }

    @GameTest(template = ARENA, timeoutTicks = 80)
    public static void warnsAboutMonsterBehindOnce(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        teach(p, FairyTree.Branch.COMBAT, 1);
        summon(p);
        // the player looks along the structure's +z; put the zombie on the other side
        p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, h.absoluteVec(new Vec3(8.5, 1.6, 15.5)));
        var z = hunter(h, new BlockPos(8, 0, 3), p);
        h.runAfterDelay(5, () -> {
            FairyManager.checkMonsters(p);
            FairyEntity f = FairyManager.get(p);
            h.assertTrue(f.getState() == FairyEntity.State.MONSTER && f.getMonster() == z, "fairy should warn about the zombie behind, is " + f.getState());
            h.runAfterDelay(60, () -> {
                FairyManager.checkMonsters(p);
                h.assertTrue(f.getState() != FairyEntity.State.MONSTER, "the same zombie must not be announced again right away");
                z.discard();
                done(h, p);
            });
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void noMonsterWarningForOneYouCanSee(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 3);
        teach(p, FairyTree.Branch.COMBAT, 1);
        summon(p);
        p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, h.absoluteVec(new Vec3(8.5, 1.6, 12.5)));
        var z = hunter(h, new BlockPos(8, 0, 12), p);
        h.runAfterDelay(5, () -> {
            FairyManager.checkMonsters(p);
            h.assertTrue(FairyManager.get(p).getState() != FairyEntity.State.MONSTER, "a monster in plain sight needs no warning: los=" + p.hasLineOfSight(z) + " look=" + p.getLookAngle() + " to=" + z.position().subtract(p.position()) + " mob=" + FairyManager.get(p).getMonster() + " hit=" + hitInfo(h, p, z));
            z.discard();
            done(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void warnsAboutMonsterBehindAWall(GameTestHelper h) {
        clearArena(h);
        for (BlockPos q : BlockPos.betweenClosed(new BlockPos(4, 0, 8), new BlockPos(12, 4, 8))) h.setBlock(q, Blocks.STONE);
        ServerPlayer p = player(h, 8, 0, 4);
        teach(p, FairyTree.Branch.COMBAT, 1);
        summon(p);
        p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, h.absoluteVec(new Vec3(8.5, 1.6, 12.5)));
        var z = hunter(h, new BlockPos(8, 0, 12), p);
        h.runAfterDelay(5, () -> {
            FairyManager.checkMonsters(p);
            h.assertTrue(FairyManager.get(p).getMonster() == z, "a monster behind a wall should be announced");
            z.discard();
            done(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void monsterWarningsLockedWithoutCombat(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        teach(p, FairyTree.Branch.EXPLORER, 3);
        summon(p);
        p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, h.absoluteVec(new Vec3(8.5, 1.6, 15.5)));
        var z = hunter(h, new BlockPos(8, 0, 3), p);
        h.runAfterDelay(5, () -> {
            FairyManager.checkMonsters(p);
            h.assertTrue(FairyManager.get(p).getState() != FairyEntity.State.MONSTER, "without Combat it must not pester monsters");
            z.discard();
            done(h, p);
        });
    }

    // ------------------------------------------------------------------ stage 5

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void dewdropIsFreeAndPetalBalmCostsSparkle(GameTestHelper h) {
        ServerPlayer p = player(h, 8, 0, 8);
        teach(p, FairyTree.Branch.HEALING, 1);
        summon(p);
        setSparkle(p, 0);
        p.setHealth(5);
        cubicdreams.fairycompanion.entity.FairySpells.check(p);
        h.assertTrue(p.getHealth() == 5 + Config.HEAL_SMALL.get().floatValue(), "Dewdrop heals a little for free, health " + p.getHealth());
        cubicdreams.fairycompanion.entity.FairySpells.forget(p.getUUID());
        teach(p, FairyTree.Branch.HEALING, 2);
        setSparkle(p, 100);
        p.setHealth(6);
        float spark = fairy(p).currentSparkle();
        cubicdreams.fairycompanion.entity.FairySpells.check(p);
        float expected = 6 + p.getMaxHealth() * Config.HEAL_SHARE.get().floatValue();
        h.assertTrue(Math.abs(p.getHealth() - expected) < 0.01, "Petal Balm heals a quarter, health " + p.getHealth());
        h.assertTrue(Math.abs(fairy(p).currentSparkle() - (spark - Config.HEAL_COST.get())) < 0.01, "and costs sparkle, has " + fairy(p).currentSparkle());
        p.setHealth(6);
        cubicdreams.fairycompanion.entity.FairySpells.check(p);
        h.assertTrue(p.getHealth() == 6, "then waits for its cooldown");
        done(h, p);
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void noBalmWithoutSparkleAndNoHealWhenSwitchedOff(GameTestHelper h) {
        ServerPlayer p = player(h, 8, 0, 8);
        teach(p, FairyTree.Branch.HEALING, 2);
        summon(p);
        setSparkle(p, 0);
        p.setHealth(7); // below the balm line, above Dewdrop's
        cubicdreams.fairycompanion.entity.FairySpells.check(p);
        h.assertTrue(p.getHealth() == 7, "no sparkle, no balm");
        setSparkle(p, 100);
        command(p, "fairy toggle heal");
        cubicdreams.fairycompanion.entity.FairySpells.check(p);
        h.assertTrue(p.getHealth() == 7 && fairy(p).currentSparkle() == 100, "switched off: no healing and nothing spent");
        done(h, p);
    }

    @GameTest(template = ARENA, timeoutTicks = 40, batch = "fizzle")
    public static void unreliableSpellsFizzleAndCostLess(GameTestHelper h) {
        ServerPlayer p = player(h, 8, 0, 8);
        Config.RELIABILITY.set(java.util.List.of(0.0, 0.0, 0.0, 0.0, 0.0));
        Config.REVIVE_CHANCE.set(0.0);
        try {
            teach(p, FairyTree.Branch.HEALING, 5);
            summon(p);
            p.setHealth(6);
            cubicdreams.fairycompanion.entity.FairySpells.check(p);
            h.assertTrue(p.getHealth() == 6, "a failed spell does nothing");
            float left = fairy(p).currentSparkle();
            h.assertTrue(left < fairy(p).maxSparkle() && left > fairy(p).maxSparkle() - Config.HEAL_COST.get(), "a fizzle costs a little, has " + left);
            setSparkle(p, 100);
            int happy = fairy(p).happiness();
            h.assertTrue(!cubicdreams.fairycompanion.entity.FairySpells.tryRevive(p, h.getLevel().damageSources().generic()), "Rekindle can fail");
            h.assertTrue(fairy(p).currentSparkle() == 0 && fairy(p).happiness() == Math.max(0, happy - 25), "it gave all and is sad");
        } finally {
            Config.RELIABILITY.set(java.util.List.of(1.0, 1.0, 1.0, 1.0, 1.0));
            Config.REVIVE_CHANCE.set(1.0);
        }
        done(h, p);
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void zapsTheMonsterAttackingYouButNotACow(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        teach(p, FairyTree.Branch.COMBAT, 4);
        summon(p);
        var cow = h.spawnWithNoFreeWill(EntityType.COW, new BlockPos(10, 0, 8));
        p.setLastHurtByMob(cow);
        cubicdreams.fairycompanion.entity.FairySpells.check(p);
        h.assertTrue(cow.getHealth() == cow.getMaxHealth(), "a cow must never be zapped");
        var z = hunter(h, new BlockPos(6, 0, 8), p);
        p.setLastHurtByMob(z);
        cubicdreams.fairycompanion.entity.FairySpells.check(p);
        h.assertTrue(z.getHealth() < z.getMaxHealth(), "the attacking zombie should be zapped");
        h.assertTrue(Math.abs(fairy(p).currentSparkle() - (fairy(p).maxSparkle() - Config.ZAP_COST.get())) < 0.01, "a zap costs sparkle, has " + fairy(p).currentSparkle());
        z.discard();
        cow.discard();
        done(h, p);
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void healsYourHurtPet(GameTestHelper h) {
        ServerPlayer p = player(h, 8, 0, 8);
        teach(p, FairyTree.Branch.HEALING, 3);
        summon(p);
        var wolf = h.spawnWithNoFreeWill(EntityType.WOLF, new BlockPos(11, 0, 8));
        wolf.tame(p);
        wolf.setHealth(4);
        cubicdreams.fairycompanion.entity.FairySpells.check(p);
        h.assertTrue(wolf.getHealth() == 10, "the wolf should be healed by 6, has " + wolf.getHealth());
        wolf.discard();
        done(h, p);
    }

    @GameTest(template = ARENA, timeoutTicks = 300)
    public static void harvestsAndReplantsWhenLearnedAndSwitchedOn(GameTestHelper h) {
        clearArena(h);
        BlockPos crop = new BlockPos(11, 0, 8);
        h.setBlock(crop.below(), Blocks.FARMLAND);
        h.setBlock(crop, Blocks.WHEAT.defaultBlockState().setValue(net.minecraft.world.level.block.CropBlock.AGE, 7));
        ServerPlayer p = player(h, 8, 0, 8);
        Config.HARVEST.set(true); // the server-wide switch
        teach(p, FairyTree.Branch.TRAINING, 3);
        command(p, "fairy toggle harvest");
        summon(p);
        boolean[] on = {false};
        h.runAfterDelay(100, () -> {
            h.assertTrue(h.getBlockState(crop).getValue(net.minecraft.world.level.block.CropBlock.AGE) == 7, "switched off: no harvesting");
            command(p, "fairy toggle harvest");
            on[0] = true;
        });
        h.onEachTick(() -> {
            if (!on[0]) return;
            var st = h.getBlockState(crop);
            if (st.is(Blocks.WHEAT) && st.getValue(net.minecraft.world.level.block.CropBlock.AGE) == 0) {
                h.assertTrue(!itemsNear(h, Vec3.atCenterOf(h.absolutePos(crop)), 3, Items.WHEAT).isEmpty(), "the wheat should drop");
                finish(h, p);
                h.succeed();
            }
        });
    }

    // ------------------------------------------------------------------ stage 6

    @GameTest(template = ARENA, timeoutTicks = 100)
    public static void rekindleCastsThenSacrificesOnASecondDeath(GameTestHelper h) {
        ServerPlayer p = player(h, 8, 0, 8);
        teach(p, FairyTree.Branch.HEALING, 5);
        summon(p);
        var src = h.getLevel().damageSources().generic();
        p.setHealth(0);
        // FakePlayer.die() does nothing, so fire the same hook ServerPlayer.die() fires first
        h.assertTrue(net.neoforged.neoforge.common.CommonHooks.onLivingDeath(p, src), "the death should be cancelled");
        h.assertTrue(!p.isDeadOrDying() && p.getHealth() == p.getMaxHealth() / 2, "should be back at half health, has " + p.getHealth());
        h.assertTrue(fairy(p).currentSparkle() == 0, "it drains all sparkle");
        h.assertTrue(p.hasEffect(net.minecraft.world.effect.MobEffects.REGENERATION), "should get regeneration");
        h.assertTrue(FairyManager.get(p) != null, "with enough sparkle it stays out");
        h.assertTrue(!cubicdreams.fairycompanion.entity.FairySpells.tryRevive(p, src), "not twice from the same blow");
        h.runAfterDelay(45, () -> {
            // no long cooldown: right after, with its sparkle drained, it sacrifices itself instead
            h.assertTrue(cubicdreams.fairycompanion.entity.FairySpells.tryRevive(p, src), "a second death soon after is saved by the sacrifice");
            h.assertTrue(FairyManager.restingMinutes(p) == Config.SACRIFICE_MINUTES.get(), "and it rests in its jar");
            done(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void rekindleSacrificeWithLowSparkle(GameTestHelper h) {
        ServerPlayer p = player(h, 8, 0, 8);
        teach(p, FairyTree.Branch.HEALING, 5);
        summon(p);
        setSparkle(p, 10);
        h.assertTrue(cubicdreams.fairycompanion.entity.FairySpells.tryRevive(p, h.getLevel().damageSources().generic()), "the sacrifice always works");
        h.assertTrue(FairyManager.get(p) == null && FairyManager.restingMinutes(p) == Config.SACRIFICE_MINUTES.get(), "it rests in its jar, " + FairyManager.restingMinutes(p));
        command(p, "fairy summon");
        h.assertTrue(FairyManager.get(p) == null, "a resting fairy can't be summoned");
        p.setData(FairyCompanion.FAIRY_DATA, p.getData(FairyCompanion.FAIRY_DATA).withRestTicks(20));
        FairyManager.tickSecond(p);
        h.assertTrue(FairyManager.get(p) != null, "after resting it comes back by itself");
        done(h, p);
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void noRekindleForKillOrBelowTierFive(GameTestHelper h) {
        ServerPlayer p = player(h, 8, 0, 8);
        teach(p, FairyTree.Branch.HEALING, 5);
        summon(p);
        h.assertTrue(!cubicdreams.fairycompanion.entity.FairySpells.tryRevive(p, h.getLevel().damageSources().genericKill()), "/kill must not be prevented");
        ServerPlayer q = player(h, 4, 0, 4);
        teach(q, FairyTree.Branch.HEALING, 4);
        summon(q);
        h.assertTrue(!cubicdreams.fairycompanion.entity.FairySpells.tryRevive(q, h.getLevel().damageSources().generic()), "locked below tier 5");
        FairyManager.remove(q);
        h.getLevel().removePlayerImmediately(q, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
        done(h, p);
    }

    // ------------------------------------------------------------------ stage 7

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void catchWildFairyThenHealOrRelease(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        var wild = h.spawn(FairyCompanion.WILD_FAIRY.get(), new BlockPos(10, 2, 8));
        wild.setColor(0xC9FFB3);
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.GLASS_BOTTLE));
        wild.interact(p, net.minecraft.world.InteractionHand.MAIN_HAND);
        h.assertTrue(wild.isRemoved(), "the fairy should be caught");
        ItemStack jar = p.getInventory().items.stream().filter(st -> st.is(FairyCompanion.FAIRY_JAR.get())).findFirst().orElse(ItemStack.EMPTY);
        h.assertTrue(!jar.isEmpty() && cubicdreams.fairycompanion.item.FairyJarItem.getColor(jar) == 0xC9FFB3, "a jar with the fairy's colour should be in the inventory");
        p.getInventory().clearContent();
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, jar.copy());
        p.setHealth(6);
        var r = FairyCompanion.FAIRY_JAR.get().use(h.getLevel(), p, net.minecraft.world.InteractionHand.MAIN_HAND);
        h.assertTrue(p.getHealth() == 14 && r.getObject().is(Items.GLASS_BOTTLE), "using the jar heals 4 hearts and gives the bottle back");
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, jar.copy());
        p.setShiftKeyDown(true);
        FairyCompanion.FAIRY_JAR.get().use(h.getLevel(), p, net.minecraft.world.InteractionHand.MAIN_HAND);
        var freed = h.getLevel().getEntitiesOfClass(cubicdreams.fairycompanion.entity.WildFairyEntity.class, p.getBoundingBox().inflate(4));
        h.assertTrue(freed.size() == 1 && freed.get(0).getColor() == 0xC9FFB3 && freed.get(0).isPersistenceRequired(), "sneak-use should set the same fairy free");
        freed.get(0).discard();
        done(h, p);
    }

    @GameTest(template = ARENA, timeoutTicks = 120)
    public static void wildFairyHealsOnceOnTouchAndLeaves(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        p.setHealth(10);
        var wild = h.spawn(FairyCompanion.WILD_FAIRY.get(), new BlockPos(8, 1, 9));
        wild.setNoAi(false);
        h.succeedWhen(() -> {
            h.assertTrue(p.getHealth() == 18, "should be healed by 4 hearts, has " + p.getHealth());
            h.assertTrue(wild.isRemoved(), "should fly off and vanish afterwards");
            h.getLevel().removePlayerImmediately(p, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void companionCantBeHurt(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        var z = hunter(h, new BlockPos(4, 0, 4), p);
        FairyEntity f = FairyManager.get(p);
        f.hurt(h.getLevel().damageSources().mobAttack(z), 100);
        f.hurt(h.getLevel().damageSources().playerAttack(p), 100);
        h.assertTrue(f.isAlive() && FairyManager.get(p) == f && f.getHealth() == f.getMaxHealth(), "the companion can never be hurt");
        z.discard();
        done(h, p);
    }

    // ------------------------------------------------------------------ phase 2: combat

    private static net.minecraft.world.entity.monster.Zombie calmZombie(GameTestHelper h, BlockPos rel) {
        h.getLevel().getServer().setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
        return h.spawnWithNoFreeWill(EntityType.ZOMBIE, rel);
    }

    private static void finishMobs(GameTestHelper h, ServerPlayer p, net.minecraft.world.entity.Entity... mobs) {
        for (var e : mobs) e.discard();
        cubicdreams.fairycompanion.entity.FairyCombat.forget(p);
        done(h, p);
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void pesterReachGrowsWithTier(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        teach(p, FairyTree.Branch.COMBAT, 1);
        // a Diligent fairy: no trait scaling of the reach
        p.setData(FairyCompanion.FAIRY_DATA, p.getData(FairyCompanion.FAIRY_DATA).withLeader(q -> q.withTrait(cubicdreams.fairycompanion.data.FairyProfile.Trait.DILIGENT)));
        summon(p);
        var z = calmZombie(h, new BlockPos(1, 0, 8)); // 7 blocks away, not after you
        h.runAfterDelay(2, () -> {
            cubicdreams.fairycompanion.entity.FairyCombat.check(p);
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyCombat.currentTarget(p) == null, "tier 1 reaches 4 blocks, the zombie is 7 away");
            teach(p, FairyTree.Branch.COMBAT, 2);
            cubicdreams.fairycompanion.entity.FairyCombat.check(p);
            h.assertTrue(z.getUUID().equals(cubicdreams.fairycompanion.entity.FairyCombat.currentTarget(p)), "tier 2 reaches 8 blocks");
            FairyEntity f = FairyManager.get(p);
            h.assertTrue(f.getState() == FairyEntity.State.MONSTER && f.getMonster() == z, "it should hover over the zombie, is " + f.getState());
            finishMobs(h, p, z);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void switchesToACloserMonsterAfterYou(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        teach(p, FairyTree.Branch.COMBAT, 2);
        p.setData(FairyCompanion.FAIRY_DATA, p.getData(FairyCompanion.FAIRY_DATA).withLeader(q -> q.withTrait(cubicdreams.fairycompanion.data.FairyProfile.Trait.DILIGENT)));
        summon(p);
        var far = calmZombie(h, new BlockPos(1, 0, 8)); // 7 blocks away
        h.runAfterDelay(2, () -> {
            far.setTarget(p);
            cubicdreams.fairycompanion.entity.FairyCombat.check(p);
            h.assertTrue(far.getUUID().equals(cubicdreams.fairycompanion.entity.FairyCombat.currentTarget(p)), "the only monster after you");
            var near = calmZombie(h, new BlockPos(10, 0, 8)); // 2 blocks away
            near.setTarget(p);
            cubicdreams.fairycompanion.entity.FairyCombat.check(p);
            h.assertTrue(near.getUUID().equals(cubicdreams.fairycompanion.entity.FairyCombat.currentTarget(p)), "a much closer monster after you comes first");
            finishMobs(h, p, far, near);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void pesterSwitchedOffStaysHome(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        teach(p, FairyTree.Branch.COMBAT, 1);
        summon(p);
        FairyManager.updateLeader(p, q -> q.withEnabled(FairyTree.Ability.MONSTERS, false));
        var z = hunter(h, new BlockPos(6, 0, 8), p);
        h.runAfterDelay(2, () -> {
            cubicdreams.fairycompanion.entity.FairyCombat.check(p);
            h.assertTrue(FairyManager.get(p).getState() != FairyEntity.State.MONSTER, "Pester is off in the menu");
            finishMobs(h, p, z);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void markOutlinesAndThistledownLifts(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        teach(p, FairyTree.Branch.COMBAT, 2);
        summon(p);
        var z = hunter(h, new BlockPos(4, 0, 8), p);
        h.runAfterDelay(3, () -> {
            cubicdreams.fairycompanion.entity.FairyCombat.check(p);
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyCombat.isMarked(p, z), "the zombie should be marked");
            h.assertTrue(z.hasEffect(net.minecraft.world.effect.MobEffects.LEVITATION), "Thistledown should lift it");
            h.assertTrue(!z.hasEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN), "fairy dust comes at tier 3");
            finishMobs(h, p, z);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 80)
    public static void meddleFizzlesAHissingCreeper(GameTestHelper h) {
        clearArena(h);
        h.getLevel().getServer().setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
        ServerPlayer p = player(h, 8, 0, 8);
        teach(p, FairyTree.Branch.COMBAT, 3);
        summon(p);
        var c = h.spawnWithNoFreeWill(EntityType.CREEPER, new BlockPos(10, 0, 8));
        c.setTarget(p);
        c.setSwellDir(1);
        h.runAfterDelay(5, () -> {
            h.assertTrue(c.getSwelling(1F) > 0, "the creeper should be hissing");
            cubicdreams.fairycompanion.entity.FairyCombat.check(p);
            h.assertTrue(c.getSwellDir() < 0 && c.getSwelling(1F) == 0, "the fuse should be reset, swelling " + c.getSwelling(1F));
            h.runAfterDelay(40, () -> {
                h.assertTrue(c.isAlive(), "a fizzled creeper doesn't explode");
                finishMobs(h, p, c);
            });
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void meddlePushesAndMagelightSlowsAndLights(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        teach(p, FairyTree.Branch.COMBAT, 4);
        summon(p);
        var z = hunter(h, new BlockPos(9, 0, 8), p);
        h.runAfterDelay(3, () -> {
            cubicdreams.fairycompanion.entity.FairyCombat.check(p);
            h.assertTrue(z.getDeltaMovement().horizontalDistanceSqr() > 0.05, "the zombie right next to you should be pushed back");
            h.assertTrue(z.hasEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN), "fairy dust slows marked monsters");
            h.assertTrue(z.hasEffect(net.minecraft.world.effect.MobEffects.WEAKNESS), "at Sting, marked monsters are weakened");
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyCombat.lightCount(p) == 1, "Magelight: the marked zombie gives off light");
            cubicdreams.fairycompanion.entity.FairyCombat.forget(p);
            h.assertTrue(countLights(h.getLevel(), z.blockPosition(), 3) <= 1, "forgetting removes the monster's light (the fairy's own may remain)");
            finishMobs(h, p, z);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void wildMagicWhisksACreeperAway(GameTestHelper h) {
        clearArena(h);
        h.getLevel().getServer().setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
        ServerPlayer p = player(h, 8, 0, 8);
        teach(p, FairyTree.Branch.COMBAT, 5);
        summon(p);
        var c = h.spawnWithNoFreeWill(EntityType.CREEPER, new BlockPos(10, 0, 8));
        c.setTarget(p);
        h.runAfterDelay(3, () -> {
            cubicdreams.fairycompanion.entity.FairyCombat.check(p);
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyCombat.lastWild(p) == cubicdreams.fairycompanion.entity.FairyCombat.Wild.WHISK,
                    "a creeper close by should be whisked away, cast " + cubicdreams.fairycompanion.entity.FairyCombat.lastWild(p));
            finishMobs(h, p, c);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void wildMagicRingWhenSurroundedAndGlamourForTwo(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        teach(p, FairyTree.Branch.COMBAT, 5);
        summon(p);
        var a = hunter(h, new BlockPos(4, 0, 8), p);
        var b = hunter(h, new BlockPos(12, 0, 8), p);
        var c = hunter(h, new BlockPos(8, 0, 13), p);
        h.runAfterDelay(3, () -> {
            cubicdreams.fairycompanion.entity.FairyCombat.check(p);
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyCombat.lastWild(p) == cubicdreams.fairycompanion.entity.FairyCombat.Wild.RING,
                    "three monsters around you: a fairy ring, cast " + cubicdreams.fairycompanion.entity.FairyCombat.lastWild(p));
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyCombat.ringActive(p), "the ring should last a while");
            c.discard();
            cubicdreams.fairycompanion.entity.FairyCombat.forget(p); // forget the cooldown and the last spell
            cubicdreams.fairycompanion.entity.FairyCombat.check(p);
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyCombat.lastWild(p) == cubicdreams.fairycompanion.entity.FairyCombat.Wild.GLAMOUR,
                    "two monsters: Glamour, cast " + cubicdreams.fairycompanion.entity.FairyCombat.lastWild(p));
            h.assertTrue(a.getTarget() == b || b.getTarget() == a, "glamoured, they should turn on each other");
            finishMobs(h, p, a, b);
        });
    }

    // ------------------------------------------------------------------ phase 2: healing

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void petalHeartsAsAFightStarts(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        teach(p, FairyTree.Branch.HEALING, 3);
        summon(p);
        var z = hunter(h, new BlockPos(4, 0, 8), p);
        h.runAfterDelay(2, () -> {
            cubicdreams.fairycompanion.entity.FairySpells.check(p);
            h.assertTrue(p.getAbsorptionAmount() > 0, "Petal hearts should give absorption");
            finishMobs(h, p, z);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void heartsongHealsOverTime(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        teach(p, FairyTree.Branch.HEALING, 4);
        summon(p);
        p.setHealth(6);
        cubicdreams.fairycompanion.entity.FairySpells.check(p);
        h.assertTrue(p.getHealth() > 6, "Petal Balm should heal");
        h.assertTrue(p.hasEffect(net.minecraft.world.effect.MobEffects.REGENERATION), "Heartsong adds healing over time");
        done(h, p);
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void petalWardIsStrongerAtRekindle(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        teach(p, FairyTree.Branch.HEALING, 5);
        summon(p);
        var z = hunter(h, new BlockPos(6, 0, 8), p);
        p.setHealth(12);
        p.setLastHurtByMob(z);
        cubicdreams.fairycompanion.entity.FairySpells.check(p);
        var res = p.getEffect(net.minecraft.world.effect.MobEffects.DAMAGE_RESISTANCE);
        h.assertTrue(res != null && res.getAmplifier() == 1, "the ward should be Resistance II at tier 5, is " + res);
        finishMobs(h, p, z);
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void kindredGlowHealsAnotherPlayer(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        ServerPlayer friend = player(h, 10, 0, 8);
        teach(p, FairyTree.Branch.HEALING, 3);
        summon(p);
        friend.setHealth(6);
        cubicdreams.fairycompanion.entity.FairySpells.check(p);
        h.assertTrue(friend.getHealth() > 6, "a hurt player nearby should be healed, has " + friend.getHealth());
        h.getLevel().removePlayerImmediately(friend, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
        done(h, p);
    }

    // ------------------------------------------------------------------ phase 3: training

    /** Game test servers count as multiplayer, so pranks need a home: a mark where the player stands. */
    private static void markHome(ServerPlayer p) {
        p.setData(FairyCompanion.FAIRY_DATA, p.getData(FairyCompanion.FAIRY_DATA).withMark("home",
                net.minecraft.core.GlobalPos.of(p.level().dimension(), p.blockPosition())));
    }

    private static void keepTraining(GameTestHelper h, ServerPlayer p) {
        h.onEachTick(() -> { if (h.getTick() % 10 == 0 && p.isAlive() && !p.isRemoved()) cubicdreams.fairycompanion.entity.FairyTraining.check(p); });
    }

    @GameTest(template = ARENA, timeoutTicks = 300)
    public static void untrainedFairyFlipsADoorThenShutsIt(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        markHome(p);
        BlockPos door = new BlockPos(10, 0, 8);
        h.setBlock(door, Blocks.OAK_DOOR.defaultBlockState());
        h.setBlock(door.above(), Blocks.OAK_DOOR.defaultBlockState().setValue(net.minecraft.world.level.block.DoorBlock.HALF,
                net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER));
        h.runAfterDelay(2, () -> {
            var pr = cubicdreams.fairycompanion.entity.FairyTraining.prank(p, FairyManager.get(p), cubicdreams.fairycompanion.entity.FairyTraining.Prank.DOOR);
            h.assertTrue(pr == cubicdreams.fairycompanion.entity.FairyTraining.Prank.DOOR, "a door prank should start, got " + pr);
        });
        boolean[] opened = {false};
        h.onEachTick(() -> { if (h.getBlockState(door).getValue(net.minecraft.world.level.block.DoorBlock.OPEN)) opened[0] = true; });
        keepTraining(h, p);
        h.runAfterDelay(260, () -> {
            h.assertTrue(opened[0], "the fairy should have opened the door");
            h.assertTrue(!h.getBlockState(door).getValue(net.minecraft.world.level.block.DoorBlock.OPEN), "and shut it again");
            done(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 400)
    public static void rummagedJunkNeverDespawnsAndTidyPutsItBack(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        markHome(p);
        BlockPos chest = new BlockPos(10, 0, 8);
        h.setBlock(chest, Blocks.CHEST);
        var be = (net.minecraft.world.level.block.entity.ChestBlockEntity) h.getBlockEntity(chest);
        be.setItem(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND));
        be.setItem(1, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ROTTEN_FLESH, 3));
        h.runAfterDelay(2, () -> cubicdreams.fairycompanion.entity.FairyTraining.prank(p, FairyManager.get(p), cubicdreams.fairycompanion.entity.FairyTraining.Prank.RUMMAGE));
        keepTraining(h, p);
        h.runAfterDelay(150, () -> {
            h.assertTrue(be.getItem(1).getCount() == 2 && be.getItem(0).getCount() == 1, "one rotten flesh tossed, the diamond untouched: " + be.getItem(0) + " " + be.getItem(1));
            var tossed = h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(h.absolutePos(chest)).inflate(4));
            h.assertTrue(tossed.size() == 1 && tossed.get(0).getAge() < -1000, "the junk should lie there and never despawn");
            teach(p, FairyTree.Branch.TRAINING, 4);
            FairyManager.updateLeader(p, q -> q.withEnabled(FairyTree.Ability.ON_DUTY, false)); // cleaning up its mess needs no duty
        });
        h.runAfterDelay(380, () -> {
            h.assertTrue(be.getItem(1).getCount() == 3 || countIn(be, net.minecraft.world.item.Items.ROTTEN_FLESH) == 3,
                    "Tidy should put its mess back, chest has " + countIn(be, net.minecraft.world.item.Items.ROTTEN_FLESH));
            done(h, p);
        });
    }

    private static int countIn(net.minecraft.world.Container c, net.minecraft.world.item.Item item) {
        int n = 0;
        for (int i = 0; i < c.getContainerSize(); i++) if (c.getItem(i).is(item)) n += c.getItem(i).getCount();
        return n;
    }

    @GameTest(template = ARENA, timeoutTicks = 200)
    public static void nibblesAnAppleAndPokes(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        p.getInventory().add(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.APPLE, 2));
        h.runAfterDelay(2, () -> cubicdreams.fairycompanion.entity.FairyTraining.prank(p, FairyManager.get(p), cubicdreams.fairycompanion.entity.FairyTraining.Prank.NIBBLE));
        h.runAfterDelay(150, () -> {
            h.assertTrue(countIn(p.getInventory(), net.minecraft.world.item.Items.APPLE) == 1, "it should have nibbled one apple");
            done(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void noPranksOnTrappedChests(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        markHome(p);
        h.setBlock(new BlockPos(10, 0, 8), Blocks.TRAPPED_CHEST);
        var pr = cubicdreams.fairycompanion.entity.FairyTraining.prank(p, FairyManager.get(p), cubicdreams.fairycompanion.entity.FairyTraining.Prank.RUMMAGE);
        h.assertTrue(pr == null, "a trapped chest must never be pranked");
        done(h, p);
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void dutyTiresThenComesBack(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        teach(p, FairyTree.Branch.TRAINING, 2);
        summon(p);
        cubicdreams.fairycompanion.entity.FairyTraining.check(p);
        h.assertTrue(cubicdreams.fairycompanion.entity.FairyTraining.onDuty(p), "on duty once learned");
        setSparkle(p, fairy(p).maxSparkle() * 0.2F);
        cubicdreams.fairycompanion.entity.FairyTraining.check(p);
        h.assertTrue(!cubicdreams.fairycompanion.entity.FairyTraining.onDuty(p), "low on sparkle: off duty to refill");
        setSparkle(p, fairy(p).maxSparkle() * 0.95F);
        cubicdreams.fairycompanion.entity.FairyTraining.check(p);
        h.assertTrue(cubicdreams.fairycompanion.entity.FairyTraining.onDuty(p), "refilled: back on duty by itself");
        teach(p, FairyTree.Branch.TRAINING, 5);
        cubicdreams.fairycompanion.entity.FairyTraining.check(p);
        h.assertTrue(p.hasEffect(net.minecraft.world.effect.MobEffects.LUCK), "Devoted gives Luck");
        h.assertTrue(cubicdreams.fairycompanion.entity.FairyTraining.drain(5) == 0, "Devoted duty is free");
        done(h, p);
    }

    @GameTest(template = ARENA, timeoutTicks = 300)
    public static void shearsSheepOnDuty(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        teach(p, FairyTree.Branch.TRAINING, 2);
        summon(p);
        var sheep = h.spawnWithNoFreeWill(EntityType.SHEEP, new BlockPos(11, 0, 8));
        keepTraining(h, p);
        h.succeedWhen(() -> {
            h.assertTrue(sheep.isSheared(), "the sheep should be sheared");
            sheep.discard();
            FairyManager.remove(p);
            h.getLevel().removePlayerImmediately(p, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 400)
    public static void tidyPutsAThrownItemAway(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        teach(p, FairyTree.Branch.TRAINING, 4);
        summon(p);
        BlockPos chest = new BlockPos(11, 0, 11);
        h.setBlock(chest, Blocks.CHEST);
        var be = (net.minecraft.world.level.block.entity.ChestBlockEntity) h.getBlockEntity(chest);
        be.setItem(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COBBLESTONE, 1));
        var thrown = new net.minecraft.world.entity.item.ItemEntity(h.getLevel(), h.absoluteVec(new Vec3(9.5, 0.2, 10.5)).x, h.absoluteVec(new Vec3(9.5, 0.2, 10.5)).y,
                h.absoluteVec(new Vec3(9.5, 0.2, 10.5)).z, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COBBLESTONE, 5));
        thrown.setThrower(p);
        thrown.setPickUpDelay(32767); // the test player can't pick it up first
        h.getLevel().addFreshEntity(thrown);
        keepTraining(h, p);
        h.succeedWhen(() -> {
            h.assertTrue(countIn(be, net.minecraft.world.item.Items.COBBLESTONE) == 6, "the thrown cobblestone should be in the chest, has " + countIn(be, net.minecraft.world.item.Items.COBBLESTONE));
            FairyManager.remove(p);
            h.getLevel().removePlayerImmediately(p, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
        });
    }

    // ------------------------------------------------------------------ phase 4: hazards

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void featherfallAndSnacks(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        teach(p, FairyTree.Branch.HAZARDS, 2);
        summon(p);
        p.setOnGround(false);
        p.fallDistance = 4;
        p.setDeltaMovement(Vec3.ZERO); // like a real player on a server: the server doesn't see the client's fall speed
        p.getFoodData().setFoodLevel(4);
        cubicdreams.fairycompanion.entity.FairyGuard.check(p);
        h.assertTrue(p.hasEffect(net.minecraft.world.effect.MobEffects.SLOW_FALLING), "Featherfall should slow the fall");
        var food = h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, p.getBoundingBox().inflate(2));
        h.assertTrue(food.size() == 1 && food.get(0).getItem().has(net.minecraft.core.component.DataComponents.FOOD), "a snack should land at your feet: " + food);
        food.forEach(net.minecraft.world.entity.Entity::discard);
        done(h, p);
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void emberVeilAndAntidote(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        teach(p, FairyTree.Branch.HAZARDS, 4);
        summon(p);
        p.setRemainingFireTicks(200);
        p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.POISON, 200));
        p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.BLINDNESS, 200));
        cubicdreams.fairycompanion.entity.FairyGuard.check(p);
        h.assertTrue(!p.isOnFire() && p.hasEffect(net.minecraft.world.effect.MobEffects.FIRE_RESISTANCE), "Ember veil puts you out");
        h.assertTrue(!p.hasEffect(net.minecraft.world.effect.MobEffects.POISON) && !p.hasEffect(net.minecraft.world.effect.MobEffects.BLINDNESS), "Antidote clears them");
        done(h, p);
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void safeHavenCatchesAFallIntoTheVoid(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        teach(p, FairyTree.Branch.HAZARDS, 5);
        summon(p);
        p.setOnGround(true);
        cubicdreams.fairycompanion.entity.FairyGuard.check(p); // remembers the safe ground
        Vec3 safe = p.position();
        p.setOnGround(false);
        p.moveTo(safe.x, h.getLevel().getMinBuildHeight() - 10, safe.z);
        cubicdreams.fairycompanion.entity.FairyGuard.check(p);
        h.assertTrue(p.position().distanceTo(safe) < 0.5, "Safe haven should bring you back, you are at " + p.position());
        done(h, p);
    }

    // ------------------------------------------------------------------ phase 4: explorer

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void findTabSearchGrowsWithTier(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        teach(p, FairyTree.Branch.EXPLORER, 2);
        summon(p);
        var r = cubicdreams.fairycompanion.entity.FairyExplorer.search(p, "diamond");
        h.assertTrue(r.isEmpty(), "Biomes only at tier 2: " + r);
        h.assertTrue(cubicdreams.fairycompanion.entity.FairyExplorer.search(p, "plains").contains("biome\tminecraft:plains"), "plains is a biome");
        teach(p, FairyTree.Branch.EXPLORER, 5);
        r = cubicdreams.fairycompanion.entity.FairyExplorer.search(p, "diamond");
        h.assertTrue(r.contains("ore\tminecraft:diamond_ore") && r.contains("block\tminecraft:diamond_block"), "ores and blocks at tier 5: " + r);
        done(h, p);
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void findsANearbyBlockAndSpawner(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        teach(p, FairyTree.Branch.EXPLORER, 5);
        summon(p);
        h.setBlock(new BlockPos(13, 0, 8), Blocks.DIAMOND_BLOCK);
        var err = cubicdreams.fairycompanion.entity.FairyExplorer.find(p, "block", "minecraft:diamond_block");
        h.assertTrue(err == null, "it should find the diamond block: " + (err == null ? "" : err.getString()));
        h.assertTrue(FairyManager.get(p).getPointBlock().map(b -> b.equals(h.absolutePos(new BlockPos(13, 0, 8)))).orElse(false), "and point at it");
        h.setBlock(new BlockPos(3, 0, 3), Blocks.SPAWNER);
        err = cubicdreams.fairycompanion.entity.FairyExplorer.spawner(p);
        h.assertTrue(err == null, "it should find the spawner: " + (err == null ? "" : err.getString()));
        h.setBlock(new BlockPos(13, 0, 8), Blocks.AIR);
        h.setBlock(new BlockPos(3, 0, 3), Blocks.AIR);
        done(h, p);
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void errandTakesTheFairyAwayAndBringsABundle(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        teach(p, FairyTree.Branch.EXPLORER, 5);
        summon(p);
        var err = cubicdreams.fairycompanion.entity.FairyExplorer.errand(p);
        h.assertTrue(err == null, "the errand should start: " + (err == null ? "" : err.getString()));
        h.assertTrue(FairyManager.get(p) == null && p.getData(FairyCompanion.FAIRY_DATA).onErrand(), "it should be away");
        h.assertTrue(cubicdreams.fairycompanion.entity.FairyExplorer.errand(p) != null, "no second errand while it's away");
        p.setData(FairyCompanion.FAIRY_DATA, p.getData(FairyCompanion.FAIRY_DATA).withRestTicks(20)); // skip the waiting
        FairyManager.tickSecond(p);
        h.assertTrue(FairyManager.get(p) != null, "it should be back");
        var bundle = h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, p.getBoundingBox().inflate(2));
        h.assertTrue(bundle.size() == 1 && bundle.get(0).getItem().getCount() > 1, "with a bundle: " + bundle);
        bundle.forEach(net.minecraft.world.entity.Entity::discard);
        done(h, p);
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void errandCanBeChosenAndCalledBack(GameTestHelper h) {
        clearArena(h);
        cubicdreams.fairycompanion.entity.FairyExplorer.forgetAll();
        ServerPlayer p = player(h, 8, 0, 8);
        teach(p, FairyTree.Branch.EXPLORER, 5);
        summon(p);
        var choices = cubicdreams.fairycompanion.entity.FairyExplorer.errandChoices();
        String wish = choices.get(choices.size() - 1);
        h.assertTrue(cubicdreams.fairycompanion.entity.FairyExplorer.errand(p, wish) == null && wish.equals(p.getData(FairyCompanion.FAIRY_DATA).errand()), "it looks for what you asked");
        long total = cubicdreams.fairycompanion.Config.ERRAND_MINUTES.get() * 1200L;
        p.setData(FairyCompanion.FAIRY_DATA, p.getData(FairyCompanion.FAIRY_DATA).withRestTicks(total / 2)); // half way
        cubicdreams.fairycompanion.entity.FairyExplorer.callBack(p);
        h.assertTrue(FairyManager.get(p) != null && !p.getData(FairyCompanion.FAIRY_DATA).onErrand(), "called back, it's here again");
        var bundle = h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, p.getBoundingBox().inflate(2));
        int full = cubicdreams.fairycompanion.entity.FairyExplorer.parse(wish).getCount();
        h.assertTrue(bundle.size() == (full / 2 > 0 ? 1 : 0) && (bundle.isEmpty() || bundle.get(0).getItem().getCount() == full / 2), "half the bundle: " + bundle);
        bundle.forEach(net.minecraft.world.entity.Entity::discard);
        cubicdreams.fairycompanion.entity.FairyExplorer.forgetAll();
        done(h, p);
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void wayfinderFindsALostPet(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 1, 0, 1);
        teach(p, FairyTree.Branch.EXPLORER, 1);
        summon(p);
        var wolf = h.spawnWithNoFreeWill(EntityType.WOLF, new BlockPos(15, 0, 15));
        wolf.tame(p);
        p.moveTo(p.getX() - 10, p.getY(), p.getZ() - 10); // over 16 blocks from the wolf
        var pets = cubicdreams.fairycompanion.entity.FairyPlaces.lostPets(p);
        h.assertTrue(pets.size() == 1 && pets.get(0).startsWith(wolf.getUUID().toString()), "the wolf should be listed: " + pets);
        var err = cubicdreams.fairycompanion.entity.FairyPlaces.guide(p, "pet:" + wolf.getUUID());
        h.assertTrue(err == null, "it should guide to the wolf: " + (err == null ? "" : err.getString()));
        wolf.discard();
        done(h, p);
    }

    // ------------------------------------------------------------------ phase 5: befriending and several fairies

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void emptyBottleExplainsBefriending(GameTestHelper h) {
        ServerPlayer p = player(h, 8, 1, 8);
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(FairyCompanion.FAIRY_BOTTLE.get()));
        FairyCompanion.FAIRY_BOTTLE.get().use(h.getLevel(), p, net.minecraft.world.InteractionHand.MAIN_HAND);
        h.assertTrue(FairyManager.get(p) == null && fairy(p) == null, "no fairy until one is befriended");
        done(h, p);
    }

    @GameTest(template = ARENA, timeoutTicks = 60)
    public static void fiveFlowerWishesMakeAFriend(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        var wild = h.spawn(FairyCompanion.WILD_FAIRY.get(), new BlockPos(9, 1, 8));
        wild.setColor(0xFFB3E6);
        wild.befriendBy(p);
        h.assertTrue(!wild.getWish().isEmpty(), "it should wish for a flower");
        // a wrong item: a pout, and the item is kept
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.DIRT, 1));
        wild.interact(p, net.minecraft.world.InteractionHand.MAIN_HAND);
        h.assertTrue(wild.getGranted() == 0 && p.getMainHandItem().getCount() == 1, "dirt is not a flower");
        for (int i = 1; i <= cubicdreams.fairycompanion.entity.WildFairyEntity.WISHES; i++) {
            p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, wild.getWish().copyWithCount(1));
            wild.interact(p, net.minecraft.world.InteractionHand.MAIN_HAND);
            // the fifth wish puts a Fairy Bottle in the now empty hand, so check for the flower
            h.assertTrue(!p.getMainHandItem().is(net.minecraft.tags.ItemTags.SMALL_FLOWERS), "the wished flower is taken (wish " + i + ")");
        }
        h.assertTrue(wild.isRemoved(), "after five wishes the wild fairy is gone...");
        h.assertTrue(fairy(p) != null && fairy(p).color() == 0xFFB3E6 && FairyManager.get(p) != null, "...and it's your companion, in its colour");
        h.assertTrue(p.getInventory().hasAnyMatching(st -> st.is(FairyCompanion.FAIRY_BOTTLE.get())), "with a Fairy Bottle to call it");
        done(h, p);
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void moreFairiesHelpAndTheMostTrainedLeads(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        var first = fairy(p).id();
        FairyManager.befriend(p, 0x8AF0E6);
        var d = p.getData(FairyCompanion.FAIRY_DATA);
        h.assertTrue(d.roster().size() == 2 && d.helperProfiles().size() == 1, "the new fairy comes out as a helper");
        h.assertTrue(FairyManager.helpers(p).size() == 1 && FairyManager.helperBoost(p) > 1.0, "a helper fairy flies along and boosts the leader");
        var second = d.helperProfiles().get(0).id();
        // train the helper beyond the leader: when the group changes, it takes the lead
        p.setData(FairyCompanion.FAIRY_DATA, d.withProfile(second, q -> q.addBonusPoints(3).learn(FairyTree.Branch.HEALING).learn(FairyTree.Branch.HEALING).learn(FairyTree.Branch.HEALING)));
        FairyManager.befriend(p, 0xFFD38A);
        d = p.getData(FairyCompanion.FAIRY_DATA);
        h.assertTrue(d.outIds().size() == 3, "three out: " + d.outIds());
        h.assertTrue(d.leaderProfile().id().equals(second), "the most trained one leads");
        p.setData(FairyCompanion.FAIRY_DATA, d.withOut(first, false));
        FairyManager.ensure(p);
        h.assertTrue(FairyManager.helpers(p).size() == 1, "resting one leaves one helper");
        FairyManager.befriend(p, 0xFFFFFF);
        h.assertTrue(p.getData(FairyCompanion.FAIRY_DATA).outIds().size() == 3, "room again: the newest comes out");
        FairyManager.befriend(p, 0xFFFFFF);
        h.assertTrue(p.getData(FairyCompanion.FAIRY_DATA).outIds().size() == 3, "never more than three out");
        done(h, p);
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void eachFairyHasItsOwnMenuPage(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        var lead = fairy(p).id();
        FairyManager.befriend(p, 0x8AF0E6);
        var helper = p.getData(FairyCompanion.FAIRY_DATA).helperProfiles().get(0).id();
        // sneak + right-click on the helper opens its page: renaming and learning go to it, not to the leader
        cubicdreams.fairycompanion.net.FairyMenuPayload.view(p, helper);
        cubicdreams.fairycompanion.net.FairyActionPayload.handle(new cubicdreams.fairycompanion.net.FairyActionPayload(cubicdreams.fairycompanion.net.FairyActionPayload.RENAME, "Bramble"), p);
        var d = p.getData(FairyCompanion.FAIRY_DATA);
        h.assertTrue("Bramble".equals(d.profile(helper).name()) && !"Bramble".equals(d.profile(lead).name()), "the helper is renamed, not the leader");
        var e = FairyManager.entityOf(p, helper);
        h.assertTrue(e != null && e.getCustomName() != null && "Bramble".equals(e.getCustomName().getString()), "the helper shows its new name");
        p.setData(FairyCompanion.FAIRY_DATA, d.withProfile(helper, q -> q.addBonusPoints(2)));
        cubicdreams.fairycompanion.net.FairyActionPayload.handle(new cubicdreams.fairycompanion.net.FairyActionPayload(cubicdreams.fairycompanion.net.FairyActionPayload.LEARN, "combat"), p);
        cubicdreams.fairycompanion.net.FairyActionPayload.handle(new cubicdreams.fairycompanion.net.FairyActionPayload(cubicdreams.fairycompanion.net.FairyActionPayload.LEARN, "combat"), p);
        d = p.getData(FairyCompanion.FAIRY_DATA);
        h.assertTrue(d.profile(helper).tier(FairyTree.Branch.COMBAT) == 2 && d.profile(lead).tier(FairyTree.Branch.COMBAT) == 0, "the helper learned, not the leader");
        h.assertTrue(d.leaderProfile().id().equals(helper), "now more trained, it takes the lead");
        cubicdreams.fairycompanion.net.FairyMenuPayload.forget(p);
        done(h, p);
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void aHappyFairyHasGiftsToGive(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        for (int i = 0; i < 20; i++) {
            ItemStack g = cubicdreams.fairycompanion.entity.FairyLife.pickGift(p, FairyManager.get(p), fairy(p), p.getData(FairyCompanion.FAIRY_DATA));
            h.assertTrue(!g.isEmpty(), "a gift should never be empty");
        }
        done(h, p);
    }
}
