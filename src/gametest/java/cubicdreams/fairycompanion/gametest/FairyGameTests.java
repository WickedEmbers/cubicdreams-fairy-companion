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
            h.runAfterDelay(30, () -> {
                h.assertTrue(f.distanceToSqr(Vec3.atCenterOf(h.absolutePos(new BlockPos(9, 1, 8)))) < 2.5 * 2.5, "fairy should be over the lava");
                p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.FIRE_RESISTANCE, 200));
                done(h, p);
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

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void rekindleCastsWithSparkleThenRests(GameTestHelper h) {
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
        setSparkle(p, 100);
        h.assertTrue(!cubicdreams.fairycompanion.entity.FairySpells.tryRevive(p, src), "must rest before doing it again");
        done(h, p);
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
}
