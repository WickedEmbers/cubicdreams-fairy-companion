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
    /** 1.3.1 (self-test in a full pack): a fake player has no network channel, and mods such as JourneyMap that greet every
     *  joining player then crash. An empty test channel lets them see that she has no mod channels at all. */
    private static void giveChannel(FakePlayer p) {
        net.minecraft.network.Connection c = p.connection.getConnection();
        if (c.channel() != null) return;
        try {
            var f = net.minecraft.network.Connection.class.getDeclaredField("channel");
            f.setAccessible(true);
            f.set(c, new io.netty.channel.embedded.EmbeddedChannel());
        } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
    }

    public static ServerPlayer player(GameTestHelper h, int x, int y, int z) {
        cubicdreams.fairycompanion.Machines.allowFakePlayersForTests = true; // 0.40.4: test players are fake players too
        FakePlayer p = new FakePlayer(h.getLevel(), new GameProfile(UUID.randomUUID(), "fairy-test"));
        move(h, p, Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(x, y, z))));
        giveChannel(p);
        h.getLevel().addNewPlayer(p);
        Config.RELIABILITY.set(java.util.List.of(1.0, 1.0, 1.0, 1.0, 1.0)); // spells always work, except in the "fizzle" batch
        Config.WILD_FAIRIES.set(false); // naturally spawned wild fairies would meddle with the monsters of other tests
        Config.RIDDLES.set(false); // 1.1.0: riddles and precious wishes only where a test asks for them
        Config.PRECIOUS_CHANCE.set(0.0);
        Config.HOUSE_JOBS.set(false); // 1.2.0: home jobs, busywork and welcomes only where a test asks for them
        Config.HOUSE_BUSYWORK.set(false);
        Config.HOUSE_WELCOME.set(false);
        Config.HOUSE_MOMENTS.set(false);
        Config.EVENTS.set(false); // 1.3.0
        cubicdreams.fairycompanion.block.HeartStoneBlockEntity.DRAW_RANGE = 8; // 0.31.0 (X2): a circle only draws in the fairies of its own test
        return p;
    }

    /** Gives the player a fairy (if needed) that has learned this branch up to this tier. */
    public static void teach(ServerPlayer p, FairyTree.Branch b, int tier) {
        FairyData d = p.getData(FairyCompanion.FAIRY_DATA);
        if (d.leaderProfile() == null) d = d.withFairy(p.getRandom());
        p.setData(FairyCompanion.FAIRY_DATA, d.withLeader(q -> {
            while (q.tier(b) < tier) q = q.addBonusPoints(1).learn(b);
            // 0.32.0 (X2): a random arch enemy that happens to be the test's monster changed the routine (about 1 run in 10)
            return b == FairyTree.Branch.COMBAT ? q.withExtra("enemy", "minecraft:enderman") : q;
        }));
        FairyEntity f = FairyManager.get(p);
        if (f != null) f.syncProfile(p.getData(FairyCompanion.FAIRY_DATA).leaderProfile());
    }

    public static FairyProfile fairy(ServerPlayer p) { return p.getData(FairyCompanion.FAIRY_DATA).leaderProfile(); }

    private static void setSparkle(ServerPlayer p, float v) { FairyManager.updateLeader(p, q -> q.withSparkle(v)); }

    static void move(GameTestHelper h, ServerPlayer p, Vec3 v) {
        p.moveTo(v.x, v.y, v.z, 0, 0);
    }

    public static void summon(ServerPlayer p) {
        FairyData d = p.getData(FairyCompanion.FAIRY_DATA);
        if (d.leaderProfile() == null) d = d.withFairy(p.getRandom());
        p.setData(FairyCompanion.FAIRY_DATA, d.withSummoned(true));
        FairyManager.ensure(p);
    }

    public static void done(GameTestHelper h, ServerPlayer p) {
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
        p.getServer().getCommands().performPrefixedCommand(p.createCommandSourceStack().withPermission(2), "fairy summon");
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
        // 0.27.0: a fixed, middle-of-the-road trait; a random one (Diligent is half as curious, Shy perches more) made this flaky
        FairyManager.updateLeader(p, q -> q.withTrait(FairyProfile.Trait.BOLD));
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
        h.assertTrue(Config.STARTING_POINTS.getDefault() == 0 && fairy(p).availablePoints() == Config.STARTING_POINTS.get(), "0.38.0: a new fairy starts with no points");
        FairyManager.updateLeader(p, q -> q.addBonusPoints(1 - q.availablePoints()));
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
        teach(p, FairyTree.Branch.COMPANION, 1);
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
        h.assertTrue(Math.abs(now - 10 - Config.SPARKLE_REFILL.get() * FairyManager.moonlight(p)) < 0.01, "refill including moonlight, has " + now);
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
        teach(p, FairyTree.Branch.EXPLORER, 4);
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
        teach(p, FairyTree.Branch.EXPLORER, 4);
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
    public static void treasureSenseIsLockedBelowExplorerFour(GameTestHelper h) {
        h.setBlock(new BlockPos(8, 1, 12), Blocks.DIAMOND_ORE);
        ServerPlayer p = player(h, 8, 1, 8);
        teach(p, FairyTree.Branch.EXPLORER, 3);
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
        teach(p, FairyTree.Branch.EXPLORER, 4);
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
        teach(p, FairyTree.Branch.HAZARDS, 2); // 0.38.0: lava from Hazards 2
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
        teach(p, FairyTree.Branch.HAZARDS, 2); // 0.38.0: lava from Hazards 2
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
        teach(p, FairyTree.Branch.HAZARDS, 2); // 0.38.0: lava from Hazards 2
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
        teach(p, FairyTree.Branch.HAZARDS, 3); // the TNT warning comes with Watchful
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
        teach(p, FairyTree.Branch.HAZARDS, 1); // 0.38.0: dark spots moved to Hazards 1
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

    static java.util.List<net.minecraft.world.entity.item.ItemEntity> itemsNear(GameTestHelper h, Vec3 at, double r, net.minecraft.world.item.Item item) {
        return h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(at, at).inflate(r),
                e -> e.isAlive() && e.getItem().is(item));
    }

    @GameTest(template = ARENA, timeoutTicks = 400)
    public static void fetchesDroppedItemsButNotThrownOrIgnoredOnes(GameTestHelper h) {
        ServerPlayer p = player(h, 4, 1, 8);
        teach(p, FairyTree.Branch.COMPANION, 3);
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
        teach(p, FairyTree.Branch.COMPANION, 3);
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
        teach(p, FairyTree.Branch.COMPANION, 3);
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
        teach(p, FairyTree.Branch.EXPLORER, 4);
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
    public static void clearArena(GameTestHelper h) {
        for (BlockPos q : BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(16, 8, 16))) h.setBlock(q, Blocks.AIR);
    }

    static net.minecraft.world.entity.monster.Zombie hunter(GameTestHelper h, BlockPos rel, ServerPlayer target) {
        h.getLevel().getServer().setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
        var z = h.spawnWithNoFreeWill(EntityType.ZOMBIE, rel);
        z.setTarget(target);
        return z;
    }

    @GameTest(template = ARENA, timeoutTicks = 140)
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
                // 0.24.0: she holds on until you look (at most 8 s), then lets go and doesn't announce it again
                h.assertTrue(f.getState() == FairyEntity.State.MONSTER, "still showing it while you haven't looked");
                p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, z.getEyePosition());
                h.runAfterDelay(30, () -> {
                    FairyManager.checkMonsters(p);
                    h.assertTrue(f.getState() != FairyEntity.State.MONSTER, "you looked: she lets go, and the same zombie isn't announced again");
                    z.discard();
                    done(h, p);
                });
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
        h.assertTrue(Math.abs(p.getHealth() - (5 + p.getMaxHealth() * 0.08F)) < 0.01, "Dewdrop heals 8% for free (1.3.0), health " + p.getHealth());
        cubicdreams.fairycompanion.entity.FairySpells.forget(fairy(p).id());
        teach(p, FairyTree.Branch.HEALING, 2);
        setSparkle(p, 100);
        p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.POISON, 200));
        float spark = fairy(p).currentSparkle();
        cubicdreams.fairycompanion.entity.FairySpells.check(p);
        h.assertTrue(!p.hasEffect(net.minecraft.world.effect.MobEffects.POISON), "Petal Balm cures poison");
        h.assertTrue(Math.abs(fairy(p).currentSparkle() - (spark - Config.BALM_SPARKLE.get())) < 0.01, "and costs sparkle, has " + fairy(p).currentSparkle());
        p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.POISON, 200));
        cubicdreams.fairycompanion.entity.FairySpells.check(p);
        h.assertTrue(p.hasEffect(net.minecraft.world.effect.MobEffects.POISON), "then waits for its cooldown");
        done(h, p);
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void noBalmWithoutSparkleAndNoHealWhenSwitchedOff(GameTestHelper h) {
        ServerPlayer p = player(h, 8, 0, 8);
        teach(p, FairyTree.Branch.HEALING, 2);
        summon(p);
        setSparkle(p, 0);
        p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.POISON, 200));
        cubicdreams.fairycompanion.entity.FairySpells.check(p);
        h.assertTrue(p.hasEffect(net.minecraft.world.effect.MobEffects.POISON), "no sparkle, no balm");
        cubicdreams.fairycompanion.entity.FairySpells.forget(fairy(p).id());
        setSparkle(p, 100);
        command(p, "fairy toggle balm");
        cubicdreams.fairycompanion.entity.FairySpells.check(p);
        h.assertTrue(p.hasEffect(net.minecraft.world.effect.MobEffects.POISON) && fairy(p).currentSparkle() == 100, "switched off: no balm and nothing spent");
        done(h, p);
    }

    @GameTest(template = ARENA, timeoutTicks = 40, batch = "fizzle")
    public static void unreliableSpellsFizzleAndCostLess(GameTestHelper h) {
        ServerPlayer p = player(h, 8, 0, 8);
        Config.RELIABILITY.set(java.util.List.of(0.0, 0.0, 0.0, 0.0, 0.0));
        try {
            teach(p, FairyTree.Branch.HEALING, 5);
            summon(p);
            p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.POISON, 200));
            float before = fairy(p).currentSparkle();
            cubicdreams.fairycompanion.entity.FairySpells.check(p);
            h.assertTrue(p.hasEffect(net.minecraft.world.effect.MobEffects.POISON), "a failed Balm does nothing");
            float left = fairy(p).currentSparkle();
            h.assertTrue(left < before && left > before - Config.BALM_SPARKLE.get(), "a fizzle costs a little, has " + left);
            h.assertTrue(cubicdreams.fairycompanion.entity.FairySpells.tryRevive(p, h.getLevel().damageSources().generic()), "Rekindle never fails, even when everything else does");
            h.assertTrue(fairy(p).currentSparkle() == 0 && FairyManager.get(p) != null, "she's exhausted, but stays out");
        } finally {
            Config.RELIABILITY.set(java.util.List.of(1.0, 1.0, 1.0, 1.0, 1.0));
        }
        done(h, p);
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void stingZapsTheMonsterAfterYouButNotACow(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        teach(p, FairyTree.Branch.COMBAT, 3);
        summon(p);
        var cow = h.spawnWithNoFreeWill(EntityType.COW, new BlockPos(10, 0, 8));
        p.setLastHurtByMob(cow);
        cubicdreams.fairycompanion.entity.FairyCombat.check(p);
        h.assertTrue(cow.getHealth() == cow.getMaxHealth(), "a cow must never be zapped");
        var z = hunter(h, new BlockPos(5, 0, 8), p);
        p.setLastHurtByMob(z);
        float before = fairy(p).currentSparkle();
        cubicdreams.fairycompanion.entity.FairyCombat.check(p);
        h.assertTrue(z.getHealth() < z.getMaxHealth(), "Sting should zap the zombie after you");
        h.assertTrue(fairy(p).currentSparkle() < before, "a zap costs sparkle");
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
        teach(p, FairyTree.Branch.COMPANION, 3);
        command(p, "fairy toggle farm_help");
        summon(p);
        keepTraining(h, p);
        boolean[] on = {false};
        h.runAfterDelay(100, () -> {
            h.assertTrue(h.getBlockState(crop).getValue(net.minecraft.world.level.block.CropBlock.AGE) == 7, "switched off: no harvesting");
            command(p, "fairy toggle farm_help");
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
    public static void rekindleRevivesThenSheIsExhausted(GameTestHelper h) {
        ServerPlayer p = player(h, 8, 0, 8);
        teach(p, FairyTree.Branch.HEALING, 5);
        summon(p);
        var src = h.getLevel().damageSources().generic();
        p.setHealth(0);
        // FakePlayer.die() does nothing, so fire the same hook ServerPlayer.die() fires first
        h.assertTrue(net.neoforged.neoforge.common.CommonHooks.onLivingDeath(p, src), "the death should be cancelled");
        h.assertTrue(!p.isDeadOrDying() && p.getHealth() == p.getMaxHealth() / 2, "should be back at half health, has " + p.getHealth());
        h.assertTrue(p.hasEffect(net.minecraft.world.effect.MobEffects.REGENERATION), "should get regeneration");
        h.assertTrue(p.hasEffect(cubicdreams.fairycompanion.effect.FairyEffects.ETHEREAL), "and be ethereal for a while");
        h.assertTrue(p.hasEffect(cubicdreams.fairycompanion.effect.FairyEffects.FAIRY_BLOOM), "shown as Fairy Bloom");
        // 0.24.0: she stays out, exhausted: no sparkle, no refill, no second Rekindle
        h.assertTrue(FairyManager.get(p) != null, "she stays out with you");
        h.assertTrue(fairy(p).currentSparkle() == 0, "all her sparkle is gone");
        FairyManager.tickSecond(p);
        h.assertTrue(fairy(p).currentSparkle() == 0, "and it doesn't refill while she's exhausted");
        h.runAfterDelay(5, () -> {
            h.assertTrue(!cubicdreams.fairycompanion.entity.FairySpells.tryRevive(p, src), "no second Rekindle while she's exhausted");
            done(h, p);
        });
    }

    /** 0.24.0: once her exhaustion is over, her sparkle refills and Rekindle is ready again. */
    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void anExhaustedFairyRecovers(GameTestHelper h) {
        ServerPlayer p = player(h, 8, 0, 8);
        teach(p, FairyTree.Branch.HEALING, 5);
        summon(p);
        h.assertTrue(cubicdreams.fairycompanion.entity.FairySpells.tryRevive(p, h.getLevel().damageSources().generic()), "Rekindle never fails");
        FairyManager.updateLeader(p, q -> q.withTimer("revive", p.server.overworld().getGameTime() - 1));
        FairyManager.tickSecond(p);
        h.assertTrue(fairy(p).currentSparkle() > 0, "recovered: her sparkle refills");
        h.assertTrue(!cubicdreams.fairycompanion.entity.FairySpells.tryRevive(p, h.getLevel().damageSources().generic()), "0.38.0: but not within 10 minutes of the last Rekindle");
        cubicdreams.fairycompanion.entity.FairySpells.clearLock(p);
        h.assertTrue(cubicdreams.fairycompanion.entity.FairySpells.tryRevive(p, h.getLevel().damageSources().generic()), "and she can Rekindle again");
        cubicdreams.fairycompanion.entity.FairySpells.clearLock(p);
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
        h.assertTrue(p.getHealth() == 6 + p.getMaxHealth() * 0.5F && r.getObject().is(Items.GLASS_BOTTLE), "using the jar heals half your health (0.38.0) and gives the bottle back");
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, jar.copy());
        p.setShiftKeyDown(true);
        FairyCompanion.FAIRY_JAR.get().use(h.getLevel(), p, net.minecraft.world.InteractionHand.MAIN_HAND);
        var freed = h.getLevel().getEntitiesOfClass(cubicdreams.fairycompanion.entity.WildFairyEntity.class, p.getBoundingBox().inflate(4));
        h.assertTrue(!freed.isEmpty() && freed.stream().allMatch(w -> w.getColor() == 0xC9FFB3 && w.getFriend() == null && w.isLeaving()), "0.38.0: sneak-use lets the same fairy go, no wishes");
        h.getLevel().getEntitiesOfClass(cubicdreams.fairycompanion.entity.WildFairyEntity.class, p.getBoundingBox().inflate(4)).forEach(net.minecraft.world.entity.Entity::discard);
        p.setShiftKeyDown(false);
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

    static void finishMobs(GameTestHelper h, ServerPlayer p, net.minecraft.world.entity.Entity... mobs) {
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
        FairyManager.updateLeader(p, q -> q.withEnabled(FairyTree.Ability.PESTER, false));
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
        teach(p, FairyTree.Branch.COMBAT, 3);
        summon(p);
        var z = hunter(h, new BlockPos(4, 0, 8), p);
        h.runAfterDelay(3, () -> {
            for (int i = 0; i < 3; i++) cubicdreams.fairycompanion.entity.FairyCombat.check(p); // the routine: warn, light, mark
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyCombat.isMarked(p, z), "the zombie should be marked");
            h.assertTrue(z.hasEffect(net.minecraft.world.effect.MobEffects.LEVITATION), "Thistledown should lift it");
            h.assertTrue(!z.hasEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN), "slowing comes with Hex at tier 4");
            finishMobs(h, p, z);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 80)
    public static void meddleFizzlesAHissingCreeper(GameTestHelper h) {
        clearArena(h);
        h.getLevel().getServer().setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
        ServerPlayer p = player(h, 8, 0, 8);
        teach(p, FairyTree.Branch.COMBAT, 4); // 0.36.0: Fizzle moved to Combat 4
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
    public static void routineLightsMarksThenOneDebuffAtATime(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        teach(p, FairyTree.Branch.COMBAT, 4);
        summon(p);
        var z = hunter(h, new BlockPos(9, 0, 8), p);
        h.runAfterDelay(3, () -> {
            cubicdreams.fairycompanion.entity.FairyCombat.check(p);
            h.assertTrue(z.getDeltaMovement().horizontalDistanceSqr() > 0.05, "the zombie right next to you should be pushed back");
            h.assertTrue(!cubicdreams.fairycompanion.entity.FairyCombat.isMarked(p, z) && cubicdreams.fairycompanion.entity.FairyCombat.lightCount(p) == 0, "step 1 only warns");
            cubicdreams.fairycompanion.entity.FairyCombat.check(p);
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyCombat.lightCount(p) == 1, "step 2 lights it up");
            cubicdreams.fairycompanion.entity.FairyCombat.check(p);
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyCombat.isMarked(p, z), "step 3 marks it");
            h.assertTrue(!z.hasEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN), "no debuff before step 4");
            cubicdreams.fairycompanion.entity.FairyCombat.check(p);
            h.assertTrue(z.hasEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN), "step 4: Hex slows it");
            cubicdreams.fairycompanion.entity.FairyCombat.check(p);
            h.assertTrue(!z.hasEffect(net.minecraft.world.effect.MobEffects.WEAKNESS), "one debuff per cast: weakness waits for the next Hex");
            cubicdreams.fairycompanion.entity.FairyCombat.forget(p);
            h.assertTrue(countLights(h.getLevel(), z.blockPosition(), 3) <= 1, "forgetting removes the monster's light (the fairy's own may remain)");
            finishMobs(h, p, z);
        });
    }

    /** Teaches one fairy (by id) Combat up to this tier, with a fixed arch enemy so it can't steer the test. */
    private static void teachCombat(ServerPlayer p, UUID id, int tier, String enemy) {
        FairyData d = p.getData(FairyCompanion.FAIRY_DATA);
        p.setData(FairyCompanion.FAIRY_DATA, d.withProfile(id, q -> {
            while (q.tier(FairyTree.Branch.COMBAT) < tier) q = q.addBonusPoints(1).learn(FairyTree.Branch.COMBAT);
            return q.withExtra("enemy", enemy).withTrait(FairyProfile.Trait.DILIGENT);
        }));
    }

    private static UUID targetOf(ServerPlayer p, UUID fairy) {
        return cubicdreams.fairycompanion.data.Acting.as(fairy, () -> cubicdreams.fairycompanion.entity.FairyCombat.currentTarget(p));
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void teamworkSplitsMonstersFromCombat3(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        FairyManager.befriend(p, 0x8AF0E6);
        var ids = p.getData(FairyCompanion.FAIRY_DATA).outIds();
        for (var id : ids) teachCombat(p, id, 1, "minecraft:enderman");
        FairyManager.ensure(p);
        var a = hunter(h, new BlockPos(6, 0, 8), p);
        var b = hunter(h, new BlockPos(12, 0, 8), p);
        h.runAfterDelay(3, () -> {
            FairyManager.forEachOut(p, f -> cubicdreams.fairycompanion.entity.FairyCombat.check(p));
            h.assertTrue(targetOf(p, ids.get(0)).equals(targetOf(p, ids.get(1))), "untrained, both chase the nearest one");
            cubicdreams.fairycompanion.entity.FairyCombat.forget(p);
            for (var id : ids) teachCombat(p, id, 3, "minecraft:enderman");
            FairyManager.forEachOut(p, f -> cubicdreams.fairycompanion.entity.FairyCombat.check(p));
            h.assertTrue(!targetOf(p, ids.get(0)).equals(targetOf(p, ids.get(1))), "from Combat 3 they take one each");
            finishMobs(h, p, a, b);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void archEnemyComesFirstAndItsDefeatMakesHerHappy(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        var id = fairy(p).id();
        teachCombat(p, id, 3, "minecraft:skeleton");
        FairyManager.updateLeader(p, q -> q.withHappiness(40));
        var z = hunter(h, new BlockPos(6, 0, 8), p);
        var sk = h.spawnWithNoFreeWill(EntityType.SKELETON, new BlockPos(8, 0, 12));
        var sk2 = h.spawnWithNoFreeWill(EntityType.SKELETON, new BlockPos(10, 0, 12));
        h.runAfterDelay(3, () -> {
            cubicdreams.fairycompanion.entity.FairyCombat.check(p);
            UUID t = cubicdreams.fairycompanion.entity.FairyCombat.currentTarget(p);
            h.assertTrue(sk.getUUID().equals(t) || sk2.getUUID().equals(t), "her arch enemy comes before the zombie after you");
            sk.setTarget(p);
            sk.kill();
            h.assertTrue(fairy(p).happiness() == 40 + Config.ARCH_JOY.get(), "a defeated arch enemy: big joy, has " + fairy(p).happiness());
            sk2.setTarget(p);
            sk2.kill();
            h.assertTrue(fairy(p).happiness() == 40 + Config.ARCH_JOY.get() + Config.ARCH_JOY_SMALL.get(), "the next one soon after: a little joy, has " + fairy(p).happiness());
            finishMobs(h, p, z);
        });
    }

    /** 0.28.0: rule 1, you're below 60% with a monster after you; three monsters alone aren't enough. The Swarm dazes them. */
    @GameTest(template = ARENA, timeoutTicks = 40, batch = "daze") // 0.38.0: alone, so no Swarm next door dazes its monsters again
    public static void swarmComesWhenYoureLowAndDazes(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        Config.SWARM_HEALTH.set(0.6);
        Config.SWARM_CROWD.set(6);
        Config.SWARM_DAZE.set(1);
        teachCombat(p, fairy(p).id(), 5, "minecraft:enderman");
        var a = hunter(h, new BlockPos(4, 0, 8), p);
        var b = hunter(h, new BlockPos(12, 0, 8), p);
        var c = hunter(h, new BlockPos(8, 0, 13), p);
        h.runAfterDelay(3, () -> {
            cubicdreams.fairycompanion.entity.FairyCombat.check(p);
            h.assertTrue(!cubicdreams.fairycompanion.entity.FairySwarm.active(p), "three monsters at full health: no Swarm yet");
            p.setHealth(p.getMaxHealth() * 0.5F);
            cubicdreams.fairycompanion.entity.FairyCombat.check(p);
            h.assertTrue(cubicdreams.fairycompanion.entity.FairySwarm.active(p), "below 60% with monsters after you: a Swarm");
            h.assertTrue(cubicdreams.fairycompanion.entity.FairySwarm.spirits(p) == Config.SWARM_SPIRITS.get(), "all the spirits came");
            h.assertTrue(cubicdreams.fairycompanion.entity.FairySwarm.dazed(a) && cubicdreams.fairycompanion.entity.FairySwarm.dazed(b) && cubicdreams.fairycompanion.entity.FairySwarm.dazed(c), "every monster is dazed");
            var pig = h.spawnWithNoFreeWill(EntityType.PIG, new BlockPos(5, 0, 8));
            float hp = pig.getHealth();
            pig.hurt(h.getLevel().damageSources().mobAttack(a), 4);
            h.assertTrue(pig.getHealth() == hp, "a dazed monster can't hurt anyone");
            pig.discard();
            for (int i = 0; i < 10; i++) cubicdreams.fairycompanion.entity.FairySwarm.tick(p);
            h.assertTrue(!cubicdreams.fairycompanion.entity.FairySwarm.call(p, FairyManager.get(p), fairy(p)), "one Swarm at a time, then a cooldown");
            cubicdreams.fairycompanion.entity.FairySwarm.forget(p);
            h.assertTrue(!cubicdreams.fairycompanion.entity.FairySwarm.call(p, FairyManager.get(p), fairy(p)), "still on cooldown");
            h.runAfterDelay(25, () -> {
                h.assertTrue(!cubicdreams.fairycompanion.entity.FairySwarm.dazed(a), "the daze wears off after a second");
                p.setHealth(p.getMaxHealth());
                finishMobs(h, p, a, b, c);
            });
        });
    }

    /** 0.28.0: rule 2, a crowd of six monsters after you within 8 blocks, at full health. */
    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void swarmComesForACrowd(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        Config.SWARM_CROWD.set(6);
        Config.SWARM_CROWD_RADIUS.set(8);
        teachCombat(p, fairy(p).id(), 5, "minecraft:enderman");
        var mobs = new java.util.ArrayList<net.minecraft.world.entity.Entity>();
        for (int i = 0; i < 5; i++) mobs.add(hunter(h, new BlockPos(4 + i * 2, 0, 4), p));
        h.runAfterDelay(3, () -> {
            h.assertTrue(!cubicdreams.fairycompanion.entity.FairyCombat.swarmFits(p, cubicdreams.fairycompanion.entity.FairyCombat.foes(p, 24)), "five: not yet");
            mobs.add(hunter(h, new BlockPos(8, 0, 12), p));
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyCombat.swarmFits(p, cubicdreams.fairycompanion.entity.FairyCombat.foes(p, 24)), "six after you: a Swarm, at full health");
            finishMobs(h, p, mobs.toArray(new net.minecraft.world.entity.Entity[0]));
        });
    }

    /** 0.28.0: rule 3, a boss waits a random swarmBossDelay first. */
    @GameTest(template = ARENA, timeoutTicks = 80)
    public static void swarmWaitsForABoss(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        Config.SWARM_BOSS_DELAY.set(java.util.List.of(1, 1));
        teachCombat(p, fairy(p).id(), 5, "minecraft:enderman");
        h.getLevel().getServer().setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
        var w = h.spawnWithNoFreeWill(EntityType.WITHER, new BlockPos(8, 0, 4));
        w.setTarget(p);
        var foes = cubicdreams.fairycompanion.entity.FairyCombat.foes(p, 24);
        h.assertTrue(foes.contains(w), "the boss counts");
        h.assertTrue(!cubicdreams.fairycompanion.entity.FairyCombat.swarmFits(p, foes), "a boss: not at once");
        h.runAfterDelay(25, () -> {
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyCombat.swarmFits(p, cubicdreams.fairycompanion.entity.FairyCombat.foes(p, 24)), "after its delay: yes");
            Config.SWARM_BOSS_DELAY.set(java.util.List.of(5, 20));
            w.discard();
            cubicdreams.fairycompanion.entity.FairyCombat.forget(p);
            done(h, p);
        });
    }

    /** 0.28.0: the check also runs the moment you're hurt, so the Swarm lands between two hits. */
    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void swarmComesTheMomentYoureHurt(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        Config.SWARM_HEALTH.set(0.6);
        teachCombat(p, fairy(p).id(), 5, "minecraft:enderman");
        var a = hunter(h, new BlockPos(6, 0, 8), p);
        h.runAfterDelay(3, () -> {
            p.setHealth(p.getMaxHealth());
            // a test player can't be hurt (FakePlayer), so do what the hurt event does: drop the health and run the check
            p.setHealth(p.getMaxHealth() * 0.5F);
            cubicdreams.fairycompanion.entity.FairyCombat.hurtCheck(p);
            h.assertTrue(cubicdreams.fairycompanion.entity.FairySwarm.active(p), "the hit took you below 60%: the Swarm comes at once (health " + p.getHealth()
                    + ", creative " + p.isCreative() + ", foes " + cubicdreams.fairycompanion.entity.FairyCombat.foes(p, 24).size() + ", fits " + cubicdreams.fairycompanion.entity.FairyCombat.swarmFits(p, cubicdreams.fairycompanion.entity.FairyCombat.foes(p, 24)) + ")");
            cubicdreams.fairycompanion.entity.FairySwarm.forget(p);
            p.setHealth(p.getMaxHealth());
            finishMobs(h, p, a);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void aGuardPushesFromFurtherThanAHunter(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        teachCombat(p, fairy(p).id(), 2, "minecraft:enderman");
        FairyManager.updateLeader(p, q -> q.withStyle(FairyProfile.Style.HUNTER));
        var z = hunter(h, new BlockPos(11, 0, 8), p); // 3 blocks away
        h.runAfterDelay(3, () -> {
            cubicdreams.fairycompanion.entity.FairyCombat.check(p);
            h.assertTrue(z.getDeltaMovement().horizontalDistanceSqr() < 0.01, "a Hunter only pushes what is right next to you");
            cubicdreams.fairycompanion.entity.FairyCombat.forget(p);
            FairyManager.updateLeader(p, q -> q.withStyle(FairyProfile.Style.GUARD));
            cubicdreams.fairycompanion.entity.FairyCombat.check(p);
            h.assertTrue(z.getDeltaMovement().horizontalDistanceSqr() > 0.05, "a Guard pushes it back from 3 blocks");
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
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyCombat.lastWild(p) == cubicdreams.fairycompanion.entity.FairyCombat.Wild.BRAMBLE,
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

    // ------------------------------------------------------------------ stage 4a: Treasure hunter and Fetch

    @GameTest(template = ARENA, timeoutTicks = 60)
    public static void treasureHunterBringsBackAChainOfFinds(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        teach(p, FairyTree.Branch.EXPLORER, 2);
        summon(p);
        var id = fairy(p).id();
        FairyManager.updateLeader(p, q -> q.withHappiness(70));
        for (int i = 0; i < 6; i++) h.setBlock(new BlockPos(2 + i, 0, 2), net.minecraft.world.level.block.Blocks.COAL_ORE);
        h.runAfterDelay(2, () -> {
            var err = cubicdreams.fairycompanion.entity.FairyTrips.start(p, id, "treasure");
            h.assertTrue(err == null, "she should go: " + (err == null ? "" : err.getString()));
            var q = p.getData(FairyCompanion.FAIRY_DATA).profile(id);
            h.assertTrue(q.isAway() && "treasure".equals(q.away()) && q.happiness() == 67, "away treasure hunting, 3 happiness spent");
            h.assertTrue(FairyManager.all(p).isEmpty(), "she's gone for now");
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyTrips.start(p, id, "treasure") != null, "one trip at a time");
            FairyManager.updateFairy(p, id, x -> x.withAway("treasure", 20));
            FairyManager.tickSecond(p);
            q = p.getData(FairyCompanion.FAIRY_DATA).profile(id);
            h.assertTrue(!q.isAway() && !q.finds().isEmpty(), "back with finds: " + q.finds().size());
            h.assertTrue(!q.ready("treasure", p.server.overworld().getGameTime()), "then a cooldown");
            FairyManager.ensure(p);
            int before = p.getInventory().items.stream().mapToInt(net.minecraft.world.item.ItemStack::getCount).sum();
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyTrips.giveFinds(p, FairyManager.get(p)), "right-click: she hands them over");
            int after = p.getInventory().items.stream().mapToInt(net.minecraft.world.item.ItemStack::getCount).sum();
            h.assertTrue(after > before, "the finds are in your inventory");
            done(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void fetchRefusesCraftedThingsAndTakesOneLog(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        teach(p, FairyTree.Branch.EXPLORER, 5);
        summon(p);
        var id = fairy(p).id();
        FairyManager.updateLeader(p, q -> q.withHappiness(70));
        h.runAfterDelay(2, () -> {
            p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.CRAFTING_TABLE));
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyTrips.start(p, id, "fetch") != null, "a crafting table isn't found in the wild");
            p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.OAK_LOG, 5));
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyTrips.start(p, id, "fetch") == null, "a log is fine");
            h.assertTrue(p.getMainHandItem().getCount() == 4, "she takes one");
            var q = p.getData(FairyCompanion.FAIRY_DATA).profile(id);
            int n = q.finds().stream().mapToInt(net.minecraft.world.item.ItemStack::getCount).sum();
            h.assertTrue("fetch".equals(q.away()) && n <= 4 && n != 1 || n == 1, "0 (lost), 1 (none found), 2, 3 or 4: " + n);
            done(h, p);
        });
    }

    // ------------------------------------------------------------------ stage 4: wild fairies, circles, house, grave watch

    private static cubicdreams.fairycompanion.entity.WildFairyEntity wild(GameTestHelper h, BlockPos rel) {
        var w = h.spawn(FairyCompanion.WILD_FAIRY.get(), rel);
        w.setColor(0xFFB3E6);
        return w;
    }

    @GameTest(template = ARENA, timeoutTicks = 60)
    public static void wildFairiesPesterAMonsterButNeverKillIt(GameTestHelper h) {
        clearArena(h);
        h.getLevel().getServer().setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
        var z = h.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(8, 0, 8));
        z.setHealth(z.getMaxHealth() * 0.3F);
        var w = wild(h, new BlockPos(8, 1, 8));
        h.runAfterDelay(2, () -> {
            for (int i = 0; i < 80; i++) cubicdreams.fairycompanion.entity.FairyMischief.tick(w);
            h.assertTrue(z.isAlive() && z.getHealth() >= z.getMaxHealth() * 0.25F - 0.01F, "wild fairies never take a monster below a quarter: " + z.getHealth());
            h.assertTrue(z.hasEffect(net.minecraft.world.effect.MobEffects.GLOWING), "they make it glow");
            z.discard(); w.discard();
            h.succeed();
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 60)
    public static void heartStoneDrawsFairiesInAndKeepsMonstersOut(GameTestHelper h) {
        clearArena(h);
        h.getLevel().getServer().setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
        BlockPos stone = new BlockPos(8, 0, 8);
        h.setBlock(stone, cubicdreams.fairycompanion.block.FairyBlocks.HEART_STONE.get());
        var w = wild(h, new BlockPos(12, 1, 8));
        for (int i = 0; i < 4; i++) wild(h, new BlockPos(5 + i, 1, 5)); // 0.38.0: the sanctuary is as wide as its residents
        ServerPlayer p = player(h, 8, 0, 10);
        var z = hunter(h, new BlockPos(8, 0, 12), p);
        h.runAfterDelay(2, () -> {
            var be = (cubicdreams.fairycompanion.block.HeartStoneBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(stone));
            be.runOnce(h.getLevel());
            h.assertTrue(w.getRole() == cubicdreams.fairycompanion.entity.WildFairyEntity.Role.CIRCLE, "a wild fairy nearby moves in");
            h.assertTrue(be.residents() >= 5, "and the others too: " + be.residents());
            h.assertTrue(be.radius() == be.residents(), "0.38.0: one block of sanctuary per resident: " + be.radius());
            h.assertTrue(cubicdreams.fairycompanion.block.HeartStoneBlockEntity.circleAt(h.getLevel(), h.absolutePos(new BlockPos(8, 0, 10))) == be, "you're inside its sanctuary");
            Vec3 before = z.position();
            for (int i = 0; i < 10; i++) be.runOnce(h.getLevel());
            h.assertTrue(z.getDeltaMovement().horizontalDistanceSqr() > 0.01 || z.position().distanceToSqr(before) > 0.01, "the monster is pushed out");
            h.assertTrue(z.getTarget() != p, "and stops chasing you");
            h.setBlock(stone, Blocks.AIR); // a stone left behind keeps spawning residents that meddle with other tests
            // 0.27.0: only the circle's own fairies, not one another test is taming nearby
            h.getLevel().getEntitiesOfClass(cubicdreams.fairycompanion.entity.WildFairyEntity.class, new net.minecraft.world.phys.AABB(h.absolutePos(stone)).inflate(8), wf -> wf.getFriend() == null).forEach(e -> e.discard());
            finishMobs(h, p, z);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void naturalFairyCirclesPlaceAStoneAndARing(GameTestHelper h) {
        clearArena(h);
        var reg = h.getLevel().registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.CONFIGURED_FEATURE);
        for (String kind : new String[]{"mushroom", "flower", "frost", "dripstone", "lush", "amethyst", "cherry", "lily", "stones", "bamboo", "desert"}) {
            var f = reg.get(FairyCompanion.id("fairy_circle_" + kind));
            h.assertTrue(f != null, "circle kind " + kind + " should load");
        }
        BlockPos c = h.absolutePos(new BlockPos(8, 0, 8));
        cubicdreams.fairycompanion.block.FairyCircleFeature.spacingOff = true; // circles only spawn in their region chunk in real worlds (0.32.1)
        reg.get(FairyCompanion.id("fairy_circle_stones")).place(h.getLevel(), h.getLevel().getChunkSource().getGenerator(), h.getLevel().random, c);
        cubicdreams.fairycompanion.block.FairyCircleFeature.spacingOff = false;
        h.assertTrue(h.getLevel().getBlockState(c).is(cubicdreams.fairycompanion.block.FairyBlocks.HEART_STONE.get()), "a heart stone in the middle");
        h.assertTrue(((cubicdreams.fairycompanion.block.HeartStoneBlockEntity) h.getLevel().getBlockEntity(c)) != null, "with its block entity");
        int ring = 0;
        for (BlockPos q : BlockPos.betweenClosed(c.offset(-5, 0, -5), c.offset(5, 1, 5)))
            if (h.getLevel().getBlockState(q).is(net.minecraft.world.level.block.Blocks.MOSSY_COBBLESTONE) || h.getLevel().getBlockState(q).is(net.minecraft.world.level.block.Blocks.COBBLESTONE)) ring++;
        h.assertTrue(ring >= 8, "and standing stones around it: " + ring);
        clearArena(h);
        h.succeed();
    }

    @GameTest(template = ARENA, timeoutTicks = 60)
    public static void fairyHouseShowsParkedFairiesOnePerPlayer(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        FairyManager.befriend(p, 0x8AF0E6);
        var d = p.getData(FairyCompanion.FAIRY_DATA);
        var second = d.outIds().get(1);
        p.setData(FairyCompanion.FAIRY_DATA, d.withOut(second, false));
        FairyManager.ensure(p);
        BlockPos at = new BlockPos(4, 0, 4);
        h.setBlock(at, cubicdreams.fairycompanion.block.FairyBlocks.FAIRY_HOUSE.get());
        var be = (cubicdreams.fairycompanion.block.FairyHouseBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(at));
        be.setOwner(p.getUUID());
        cubicdreams.fairycompanion.entity.FairyHouse.placed(p, h.getLevel(), h.absolutePos(at));
        h.runAfterDelay(2, () -> {
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyHouse.hasHouse(p), "the house is recorded");
            h.assertTrue(!cubicdreams.fairycompanion.entity.FairyHouse.mayPlace(p), "one house per player");
            be.refresh(h.getLevel());
            h.assertTrue(be.shownCount() == 1, "the parked fairy flies around the house: " + be.shownCount());
            h.setBlock(at, net.minecraft.world.level.block.Blocks.AIR);
            h.assertTrue(!cubicdreams.fairycompanion.entity.FairyHouse.hasHouse(p), "picking it up clears the record");
            h.assertTrue(h.getLevel().getEntitiesOfClass(cubicdreams.fairycompanion.entity.WildFairyEntity.class, new net.minecraft.world.phys.AABB(h.absolutePos(at)).inflate(16),
                    e -> e.getRole() == cubicdreams.fairycompanion.entity.WildFairyEntity.Role.HOUSE).isEmpty(), "and the stand-ins go");
            done(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 60)
    public static void graveWatchGuardsYourThingsThenAJoyfulReunion(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        h.runAfterDelay(2, () -> {
            cubicdreams.fairycompanion.entity.FairyGrave.died(p, h.getLevel().damageSources().generic());
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyGrave.watching(p), "they stay to guard the spot");
            FairyManager.ensure(p);
            h.assertTrue(FairyManager.all(p).isEmpty(), "none follow you while they guard");
            Vec3 spot = p.position();
            p.moveTo(spot.x + 20, spot.y, spot.z, 0, 0);
            cubicdreams.fairycompanion.entity.FairyGrave.tickSecond(p);
            h.assertTrue(!h.getLevel().getEntitiesOfClass(cubicdreams.fairycompanion.entity.WildFairyEntity.class, new net.minecraft.world.phys.AABB(BlockPos.containing(spot)).inflate(4),
                    e -> e.getRole() == cubicdreams.fairycompanion.entity.WildFairyEntity.Role.GRAVE).isEmpty(), "a guard hovers over the spot");
            p.moveTo(spot.x + 1, spot.y, spot.z, 0, 0);
            cubicdreams.fairycompanion.entity.FairyGrave.tickSecond(p);
            h.assertTrue(!cubicdreams.fairycompanion.entity.FairyGrave.watching(p), "back at the spot: the reunion");
            h.assertTrue(FairyManager.all(p).size() == 1, "she's back with you");
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyGrave.recoveryActive(p), "welcome back: free magic for a while");
            done(h, p);
        });
    }

    // ------------------------------------------------------------------ phase 2: healing

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void petalWardThenPetalHeartsWhenLow(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        teach(p, FairyTree.Branch.HEALING, 4);
        summon(p);
        var z = hunter(h, new BlockPos(4, 0, 8), p);
        h.runAfterDelay(2, () -> {
            cubicdreams.fairycompanion.entity.FairySpells.check(p);
            h.assertTrue(p.hasEffect(net.minecraft.world.effect.MobEffects.DAMAGE_RESISTANCE), "Petal ward: extra armour");
            h.assertTrue(p.getAbsorptionAmount() == 0, "0.38.0: no hearts at full health");
            p.setHealth(8);
            cubicdreams.fairycompanion.entity.FairySpells.check(p); // Balm and Heartsong have nothing to do; Dewdrop comes after hearts
            h.assertTrue(p.getAbsorptionAmount() >= 4, "0.38.0: Petal hearts below half health in a fight: " + p.getAbsorptionAmount());
            finishMobs(h, p, z);
        });
    }

    /** 0.38.0 (review topic 8): Rooted near lava in a fight; Blast guard when TNT is lit. */
    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void rootedNearLavaAndBlastGuardForTnt(GameTestHelper h) {
        clearArena(h);
        h.setBlock(new BlockPos(10, -1, 8), Blocks.STONE);
        h.setBlock(new BlockPos(10, 0, 8), Blocks.LAVA);
        ServerPlayer p = player(h, 8, 1, 8);
        teach(p, FairyTree.Branch.HEALING, 4);
        summon(p);
        p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.DAMAGE_RESISTANCE, 400)); // ward already up
        var z = hunter(h, new BlockPos(4, 1, 8), p);
        h.runAfterDelay(2, () -> {
            h.assertTrue(cubicdreams.fairycompanion.entity.FairySpells.riskyGround(p), "lava two blocks away is risky ground");
            cubicdreams.fairycompanion.entity.FairySpells.check(p);
            var st = p.getEffect(cubicdreams.fairycompanion.effect.FairyEffects.STEADY);
            h.assertTrue(st != null && st.getAmplifier() == 0, "Rooted: Steady I, is " + st);
            p.removeEffect(cubicdreams.fairycompanion.effect.FairyEffects.STEADY);
            var tnt = new net.minecraft.world.entity.item.PrimedTnt(h.getLevel(), p.getX() + 3, p.getY(), p.getZ(), null);
            tnt.setFuse(200);
            h.getLevel().addFreshEntity(tnt);
            h.assertTrue(cubicdreams.fairycompanion.entity.FairySpells.blastComing(p), "lit TNT 3 blocks away");
            cubicdreams.fairycompanion.entity.FairySpells.check(p);
            var bg = p.getEffect(cubicdreams.fairycompanion.effect.FairyEffects.STEADY);
            h.assertTrue(bg != null && bg.getAmplifier() == 1, "Blast guard: Steady II (half explosion damage), is " + bg);
            tnt.discard();
            p.removeAllEffects();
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
    public static void petalWardIsResistanceOneAtEveryTier(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        teach(p, FairyTree.Branch.HEALING, 5);
        summon(p);
        var z = hunter(h, new BlockPos(6, 0, 8), p);
        p.setHealth(12);
        p.setLastHurtByMob(z);
        cubicdreams.fairycompanion.entity.FairySpells.check(p);
        var res = p.getEffect(net.minecraft.world.effect.MobEffects.DAMAGE_RESISTANCE);
        h.assertTrue(res != null && res.getAmplifier() == 0 && res.getDuration() <= 15 * 20, "0.38.0: the ward is Resistance I for 15 s even at tier 5, is " + res);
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
    static void markHome(ServerPlayer p) {
        p.setData(FairyCompanion.FAIRY_DATA, p.getData(FairyCompanion.FAIRY_DATA).withMark("home",
                net.minecraft.core.GlobalPos.of(p.level().dimension(), p.blockPosition())));
    }

    /** Only the prank a test forces: random ones wait (forced pranks ignore this timer). */
    static void noRandomPranks(ServerPlayer p) {
        FairyManager.updateLeader(p, q -> q.withTimer("noprank", p.server.overworld().getGameTime() + 99999));
    }

    static void keepTraining(GameTestHelper h, ServerPlayer p) {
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
        noRandomPranks(p); // 0.32.0 (X2): a random prank right after kept her busy past the shutting
        boolean[] started = {false};
        h.onEachTick(() -> { // she may be off being curious for a moment (another test can raise curiosity): try until she's free
            if (!started[0] && h.getTick() >= 2 && h.getTick() < 60)
                started[0] = cubicdreams.fairycompanion.entity.FairyTraining.prank(p, FairyManager.get(p), cubicdreams.fairycompanion.entity.FairyTraining.Prank.DOOR) != null;
        });
        h.runAfterDelay(60, () -> h.assertTrue(started[0], "a door prank should start"));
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
        noRandomPranks(p); // 0.32.0 (X2): a random prank (a chest shuffle, a second rummage) got in the way about 1 run in 20
        boolean[] started = {false};
        h.onEachTick(() -> {
            if (!started[0] && h.getTick() >= 2 && h.getTick() < 40 && FairyManager.get(p) != null)
                started[0] = cubicdreams.fairycompanion.entity.FairyTraining.prank(p, FairyManager.get(p), cubicdreams.fairycompanion.entity.FairyTraining.Prank.RUMMAGE) != null;
        });
        keepTraining(h, p);
        h.runAfterDelay(150, () -> {
            h.assertTrue(be.getItem(1).getCount() == 2 && be.getItem(0).getCount() == 1, "one rotten flesh tossed, the diamond untouched: " + be.getItem(0) + " " + be.getItem(1));
            var tossed = h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(h.absolutePos(chest)).inflate(4));
            h.assertTrue(tossed.size() == 1 && tossed.get(0).getAge() < -1000, "the junk should lie there and never despawn");
            // As in the thrown-item test, keep the player from competing with Tidy for the random toss.
            tossed.getFirst().setPickUpDelay(32767);
            teach(p, FairyTree.Branch.COMPANION, 4);
        });
        h.runAfterDelay(380, () -> {
            h.assertTrue(be.getItem(1).getCount() == 3 || countIn(be, net.minecraft.world.item.Items.ROTTEN_FLESH) == 3,
                    "Tidy should put its mess back, chest has " + countIn(be, net.minecraft.world.item.Items.ROTTEN_FLESH)
                            + ", inventory has " + countIn(p.getInventory(), net.minecraft.world.item.Items.ROTTEN_FLESH)
                            + ", loose items " + h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                            new net.minecraft.world.phys.AABB(h.absolutePos(chest)).inflate(8)));
            done(h, p);
        });
    }

    static int countIn(net.minecraft.world.Container c, net.minecraft.world.item.Item item) {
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
    public static void pranksGetRarerWithTierAndFocusStopsThem(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        // 0.37.0: the prank rules are tested in NewTests.abilitiesMovedAndPrankRules; here an unhappy fairy pranks more
        FairyProfile q = fairy(p).withHappiness(50);
        h.assertTrue(cubicdreams.fairycompanion.entity.FairyTraining.prankMinutes(q.withHappiness(0)) < cubicdreams.fairycompanion.entity.FairyTraining.prankMinutes(q), "an unhappy fairy pranks more");
        teach(p, FairyTree.Branch.COMPANION, 2);
        cubicdreams.fairycompanion.entity.FairyFocus.toggle(p, fairy(p).id());
        h.assertTrue(cubicdreams.fairycompanion.entity.FairyFocus.on(fairy(p)), "Focus switches on from the menu");
        done(h, p);
    }
    @GameTest(template = ARENA, timeoutTicks = 300)
    public static void shearsSheepWithFarmHelp(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        Config.HARVEST.set(true);
        teach(p, FairyTree.Branch.COMPANION, 3);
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
        teach(p, FairyTree.Branch.COMPANION, 4);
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
        teach(p, FairyTree.Branch.HAZARDS, 3); // morsels come with Watchful
        summon(p);
        p.setOnGround(false);
        p.fallDistance = 4;
        p.setDeltaMovement(Vec3.ZERO); // like a real player on a server: the server doesn't see the client's fall speed
        p.getFoodData().setFoodLevel(4);
        cubicdreams.fairycompanion.entity.FairyGuard.check(p);
        h.assertTrue(p.hasEffect(net.minecraft.world.effect.MobEffects.SLOW_FALLING), "Featherfall should slow the fall");
        cubicdreams.fairycompanion.entity.FairyGuard.check(p); // one thing per check: the morsel comes next
        var food = h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, p.getBoundingBox().inflate(2));
        h.assertTrue(food.size() == 1 && food.get(0).getItem().has(net.minecraft.core.component.DataComponents.FOOD), "a snack should land at your feet: " + food);
        food.forEach(net.minecraft.world.entity.Entity::discard);
        done(h, p);
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void balmPutsOutFireAndCuresWhatHarmsYou(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        teach(p, FairyTree.Branch.HEALING, 4);
        summon(p);
        p.setRemainingFireTicks(200);
        p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.POISON, 200));
        p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.BLINDNESS, 200));
        cubicdreams.fairycompanion.entity.FairySpells.check(p);
        h.assertTrue(!p.isOnFire(), "Petal Balm puts you out");
        h.assertTrue(!p.hasEffect(net.minecraft.world.effect.MobEffects.POISON) && !p.hasEffect(net.minecraft.world.effect.MobEffects.BLINDNESS),
                "at Bloom it cures every harmful effect");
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
        var r = cubicdreams.fairycompanion.entity.FairyExplorer.search(p, "diamond").stream().filter(x -> !x.startsWith("item\t")).toList(); // 0.33.0: items for everyone
        h.assertTrue(r.isEmpty(), "Biomes only at tier 2: " + r);
        h.assertTrue(cubicdreams.fairycompanion.entity.FairyExplorer.search(p, "plains").contains("biome\tminecraft:plains"), "plains is a biome");
        teach(p, FairyTree.Branch.EXPLORER, 3);
        h.assertTrue(cubicdreams.fairycompanion.entity.FairyExplorer.search(p, "village_plains").contains("structure\tminecraft:village_plains"), "buildings at tier 3");
        h.assertTrue(cubicdreams.fairycompanion.entity.FairyExplorer.search(p, "diamond").stream().allMatch(x -> x.startsWith("item\t")), "no Sight yet");
        teach(p, FairyTree.Branch.EXPLORER, 4);
        r = cubicdreams.fairycompanion.entity.FairyExplorer.search(p, "diamond");
        h.assertTrue(r.contains("block\tminecraft:diamond_ore") && r.contains("block\tminecraft:diamond_block"), "Sight finds blocks at tier 4: " + r);
        h.assertTrue(cubicdreams.fairycompanion.entity.FairyExplorer.search(p, "ores").get(0).equals("group\tores"), "and groups, listed first");
        done(h, p);
    }
    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void findsANearbyBlockAndSpawner(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        teach(p, FairyTree.Branch.EXPLORER, 4);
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
    public static void sightHighlightsAGroupOfOres(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        teach(p, FairyTree.Branch.EXPLORER, 4);
        summon(p);
        h.setBlock(new BlockPos(12, 0, 8), Blocks.IRON_ORE);
        h.setBlock(new BlockPos(12, 0, 9), Blocks.COAL_ORE);
        var err = cubicdreams.fairycompanion.entity.FairyExplorer.find(p, "group", "ores");
        h.assertTrue(err == null, "Sight should find the ores: " + (err == null ? "" : err.getString()));
        h.assertTrue(FairyManager.get(p).getPointBlock().isPresent(), "and point at the nearest");
        h.setBlock(new BlockPos(12, 0, 8), Blocks.AIR);
        h.setBlock(new BlockPos(12, 0, 9), Blocks.AIR);
        done(h, p);
    }
    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void fairyRingTakesYouToAMarkOncePerHour(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        teach(p, FairyTree.Branch.EXPLORER, 2);
        summon(p);
        BlockPos spot = h.absolutePos(new BlockPos(3, 0, 3));
        p.setData(FairyCompanion.FAIRY_DATA, p.getData(FairyCompanion.FAIRY_DATA).withMark("glade", net.minecraft.core.GlobalPos.of(h.getLevel().dimension(), spot)));
        h.assertTrue(cubicdreams.fairycompanion.entity.FairyExplorer.ring(p, "place:mark:glade") != null, "the ring comes at tier 3");
        teach(p, FairyTree.Branch.EXPLORER, 3);
        h.assertTrue(cubicdreams.fairycompanion.entity.FairyExplorer.ring(p, "biome:minecraft:plains") != null, "biomes only from tier 4");
        var err = cubicdreams.fairycompanion.entity.FairyExplorer.ring(p, "place:mark:glade");
        h.assertTrue(err == null, "the ring should take you there: " + (err == null ? "" : err.getString()));
        BlockPos land = cubicdreams.fairycompanion.entity.FairyExplorer.safeLanding(h.getLevel(), spot, 0);
        h.assertTrue(land != null && land.distSqr(spot) < 6 * 6 && h.getLevel().getBlockState(land.below()).isSolid() && h.getLevel().getBlockState(land).isAir(),
                "you land on solid ground near the mark, at " + land); // a test player can't really be teleported
        h.assertTrue(cubicdreams.fairycompanion.entity.FairyExplorer.ringWaitMinutes(p) == 60, "then it rests an hour: " + cubicdreams.fairycompanion.entity.FairyExplorer.ringWaitMinutes(p));
        h.assertTrue(cubicdreams.fairycompanion.entity.FairyExplorer.ring(p, "place:mark:glade") != null, "not twice in an hour");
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

    private static final net.minecraft.world.InteractionHand MAIN = net.minecraft.world.InteractionHand.MAIN_HAND;

    /** Forget what this player gave fairies (the gossip), for a clean test. */
    static void forgetGifts(ServerPlayer p) {
        var keep = p.getPersistentData().getCompound(net.minecraft.world.entity.player.Player.PERSISTED_NBT_TAG);
        keep.remove("cubicdreams_fairy_companion_gifts");
        p.getPersistentData().put(net.minecraft.world.entity.player.Player.PERSISTED_NBT_TAG, keep);
    }

    static void offer(ServerPlayer p, cubicdreams.fairycompanion.entity.WildFairyEntity w, ItemStack s) {
        p.setItemInHand(MAIN, s);
        w.interact(p, MAIN);
    }

    static String id(net.minecraft.world.item.Item i) { return net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(i).toString(); }

    /** 0.28.0: a group a round, never twice, five exact wishes of it; only those win the round, each round has its own clock. */
    @GameTest(template = ARENA, timeoutTicks = 300)
    public static void roundsOfWishesMakeAFriend(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        forgetGifts(p);
        Config.WILD_WISHES_MIN.set(3);
        Config.WILD_WISHES_MAX.set(3); // the test run's config file may hold older values
        Config.WILD_GIFT_MEMORY.set(10);
        Config.WILD_ROUND_MINUTES.set(5);
        var wild = h.spawn(FairyCompanion.WILD_FAIRY.get(), new BlockPos(9, 1, 8));
        wild.setColor(0xFFB3E6);
        wild.befriendBy(p);
        var list = wild.getWishList();
        h.assertTrue(wild.getWishes() == 3 && wild.getGroup() != null && list.size() == 5 && new java.util.HashSet<>(list).size() == 5,
                "three rounds; five different wishes: " + list);
        h.assertTrue(list.stream().allMatch(w -> wild.getGroup().has(new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse(w))))),
                "all from her group");
        // something of her group that isn't on the list doesn't count: a wrong gift (dropped nearby)
        var other = wild.getGroup().items().stream().filter(i -> wild.wishFor(new ItemStack(i)) == null).findFirst(); // 0.39.1: another kind
        var wrongItem = other.isPresent() ? other.get() : Items.DIRT;
        var wrong = new ItemStack(wrongItem);
        h.assertTrue(wild.verdict(p, wrong) == cubicdreams.fairycompanion.entity.WildFairyEntity.Verdict.NEUTRAL, "not a kind on the list: no good, even from her group");
        offer(p, wild, wrong);
        var dropped = h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, p.getBoundingBox().inflate(6), e -> e.getItem().is(wrongItem));
        h.assertTrue(!wild.isPondering() && p.getMainHandItem().isEmpty() && dropped.size() == 1 && wild.getStrikes() == 1 && wild.getFriend() != null,
                "dropped nearby, one wrong gift: pondering " + wild.isPondering() + ", hand " + p.getMainHandItem() + ", dropped " + dropped.size() + ", strikes " + wild.getStrikes());
        dropped.forEach(net.minecraft.world.entity.Entity::discard);
        java.util.Set<cubicdreams.fairycompanion.entity.FairyWishes.Group> seen = new java.util.HashSet<>();
        int[] round = {0};
        Runnable[] give = new Runnable[1];
        give[0] = () -> {
            var g = wild.getGroup();
            h.assertTrue(seen.add(g), "no group twice: " + g);
            var wishes = wild.getWishList();
            wild.setRound(g, wishes, "minecraft:air"); // no love: this test plays every round
            h.assertTrue(round[0] == 0 || wild.getOutTicks() < 20, "each round starts its own clock: " + wild.getOutTicks());
            var gifts = cubicdreams.fairycompanion.entity.WildFairyEntity.gifts(p);
            h.assertTrue(wishes.stream().noneMatch(gifts::contains), "gifts that won a round are left out of new lists: " + wishes + " / " + gifts);
            var item = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse(wishes.get(0)));
            h.assertTrue(wild.verdict(p, item.getDefaultInstance()) == cubicdreams.fairycompanion.entity.WildFairyEntity.Verdict.LIKE, "she wants " + item);
            offer(p, wild, item.getDefaultInstance());
            h.assertTrue(wild.isPondering() && p.getMainHandItem().isEmpty(), "she takes it and ponders");
            h.runAfterDelay(35, () -> {
                h.assertTrue(cubicdreams.fairycompanion.entity.WildFairyEntity.gifts(p).contains(id(item)), "the gift is remembered");
                if (++round[0] < 3) {
                    h.assertTrue(wild.getGranted() == round[0], "round won: " + wild.getGranted());
                    give[0].run();
                    return;
                }
                h.assertTrue(wild.isRemoved(), "after the last round the wild fairy is gone...");
                h.assertTrue(fairy(p) != null && fairy(p).color() == 0xFFB3E6 && FairyManager.get(p) != null, "...and it's your companion, in its colour");
                done(h, p);
            });
        };
        give[0].run();
    }

    /** 0.28.0: one love per fairy, hidden in one of her lists; it befriends her on the spot. */
    @GameTest(template = ARENA, timeoutTicks = 80)
    public static void herLoveBefriendsHerAtOnce(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        forgetGifts(p);
        Config.WILD_WISHES_MIN.set(3);
        Config.WILD_WISHES_MAX.set(3);
        // over many fairies, exactly one love each, and it's on one of her lists
        for (int i = 0; i < 20; i++) {
            var w = h.spawn(FairyCompanion.WILD_FAIRY.get(), new BlockPos(9, 1, 8));
            w.befriendBy(p);
            boolean listed = w.getLove().isEmpty() || w.getWishList().contains(w.getLove());
            h.assertTrue(listed, "her love is one of her wishes");
            w.discard();
        }
        var wild = h.spawn(FairyCompanion.WILD_FAIRY.get(), new BlockPos(9, 1, 8));
        wild.befriendBy(p);
        wild.setRound(cubicdreams.fairycompanion.entity.FairyWishes.Group.FLOWERS, java.util.List.of("minecraft:poppy", "minecraft:dandelion"), "minecraft:poppy");
        h.assertTrue(wild.verdict(p, new ItemStack(Items.POPPY)) == cubicdreams.fairycompanion.entity.WildFairyEntity.Verdict.LOVE, "the poppy is her love");
        offer(p, wild, new ItemStack(Items.POPPY));
        h.runAfterDelay(35, () -> {
            h.assertTrue(wild.isRemoved() && fairy(p) != null, "first round, and she's yours");
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyFavourite.of(p, fairy(p)).equals("minecraft:poppy"), "and it stays her favourite");
            done(h, p);
        });
    }

    /** 0.28.0: iron (never touched) sends her off at once; three things not on her list and she leaves; no going back in a bottle. */
    @GameTest(template = ARENA, timeoutTicks = 120)
    public static void ironAndWrongGiftsSendHerOff(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        forgetGifts(p);
        Config.WILD_STRIKES.set(3);
        var a = h.spawn(FairyCompanion.WILD_FAIRY.get(), new BlockPos(9, 1, 8));
        a.befriendBy(p);
        a.setRound(cubicdreams.fairycompanion.entity.FairyWishes.Group.FLOWERS, java.util.List.of("minecraft:poppy"), "minecraft:air");
        h.assertTrue(a.verdict(p, new ItemStack(Items.IRON_NUGGET)) == cubicdreams.fairycompanion.entity.WildFairyEntity.Verdict.IRON, "iron is iron");
        p.setItemInHand(MAIN, new ItemStack(Items.GLASS_BOTTLE));
        a.interact(p, MAIN);
        h.assertTrue(!a.isRemoved() && a.getFriend() != null && p.getMainHandItem().is(Items.GLASS_BOTTLE), "once released she won't go back in the bottle");
        double before = a.distanceTo(p);
        offer(p, a, new ItemStack(Items.IRON_NUGGET));
        h.assertTrue(a.getFriend() == null && a.isLeaving() && p.getMainHandItem().is(Items.IRON_NUGGET), "iron: never touched, and she storms off at once");
        var c = h.spawn(FairyCompanion.WILD_FAIRY.get(), new BlockPos(8, 1, 10));
        c.befriendBy(p);
        c.setRound(cubicdreams.fairycompanion.entity.FairyWishes.Group.FLOWERS, java.util.List.of("minecraft:poppy"), "minecraft:air");
        for (var it : new net.minecraft.world.item.Item[]{Items.DIRT, Items.DANDELION}) offer(p, c, new ItemStack(it));
        h.assertTrue(c.getStrikes() == 2 && c.getFriend() != null, "two things not on her list (a dandelion too): still here");
        offer(p, c, new ItemStack(Items.COBBLESTONE));
        h.assertTrue(c.getFriend() == null && c.isLeaving(), "the third: she leaves");
        h.runAfterDelay(15, () -> {
            h.assertTrue(a.isRemoved() || a.distanceTo(p) > before + 2, "she flew away from you, fast: " + before + " -> " + (a.isRemoved() ? "gone" : a.distanceTo(p)));
            h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, p.getBoundingBox().inflate(16)).forEach(net.minecraft.world.entity.Entity::discard);
            done(h, p);
        });
    }

    /** 0.28.0: fairies gossip: the last gifts that won a round are left out of new wish lists. */
    @GameTest(template = ARENA, timeoutTicks = 100)
    public static void wonGiftsAreLeftOutOfNewLists(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        forgetGifts(p);
        Config.WILD_GIFT_MEMORY.set(2);
        for (String w : new String[]{"minecraft:dandelion", "minecraft:poppy", "minecraft:cornflower"}) cubicdreams.fairycompanion.entity.WildFairyEntity.remember(p, w);
        var gifts = cubicdreams.fairycompanion.entity.WildFairyEntity.gifts(p);
        h.assertTrue(gifts.equals(java.util.List.of("minecraft:poppy", "minecraft:cornflower")), "only the latest gifts are remembered: " + gifts);
        Config.WILD_GIFT_MEMORY.set(10);
        var rnd = net.minecraft.util.RandomSource.create(7);
        for (int i = 0; i < 30; i++) {
            var l = cubicdreams.fairycompanion.entity.FairyWishes.wishList(cubicdreams.fairycompanion.entity.FairyWishes.Group.FLOWERS, gifts, rnd);
            h.assertTrue(l.size() == 5 && !l.contains("minecraft:poppy") && !l.contains("minecraft:cornflower"), "never a remembered gift: " + l);
            h.assertTrue(l.stream().noneMatch(x -> x.equals("minecraft:wither_rose")), "no wither rose");
        }
        // variety: at most one wool colour while there are other kinds of soft things
        for (int i = 0; i < 30; i++) {
            var l = cubicdreams.fairycompanion.entity.FairyWishes.wishList(cubicdreams.fairycompanion.entity.FairyWishes.Group.SOFT, java.util.List.of(), rnd);
            h.assertTrue(l.stream().filter(x -> x.endsWith("_wool")).count() <= 2 && l.stream().filter(x -> x.endsWith("_carpet")).count() <= 2
                    && l.contains("minecraft:string") && l.contains("minecraft:feather"), "varied (one of each kind first): " + l);
        }
        // dyes are all one kind: the list still fills up with five
        var dyes = cubicdreams.fairycompanion.entity.FairyWishes.wishList(cubicdreams.fairycompanion.entity.FairyWishes.Group.COLOURFUL, java.util.List.of(), rnd);
        h.assertTrue(dyes.size() == 5, "five dyes: " + dyes);
        done(h, p);
    }

    /** 0.26.0: wild fairies keep 2 blocks plus 2 per iron piece away; none worn, no distance. */
    @GameTest(template = ARENA, timeoutTicks = 100)
    public static void wildFairiesKeepAwayFromIron(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        Config.IRON_BOTHERS.set(true);
        h.assertTrue(cubicdreams.fairycompanion.entity.FairyWishes.ironDistance(p) == 0, "no iron, no distance");
        p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
        p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
        p.setItemInHand(MAIN, new ItemStack(Items.IRON_PICKAXE));
        p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.FEET, new ItemStack(Items.DIAMOND_BOOTS));
        h.assertTrue(cubicdreams.fairycompanion.entity.FairyWishes.ironPieces(p) == 3 && cubicdreams.fairycompanion.entity.FairyWishes.ironDistance(p) == 8, "three iron pieces (diamond boots don't count): 8 blocks");
        var wild = h.spawn(FairyCompanion.WILD_FAIRY.get(), new BlockPos(10, 2, 8));
        h.runAfterDelay(60, () -> {
            double d = wild.distanceTo(p);
            h.assertTrue(d > 5, "she backed away from the iron: " + d);
            wild.discard();
            p.getInventory().clearContent();
            for (var slot : net.minecraft.world.entity.EquipmentSlot.values()) p.setItemSlot(slot, ItemStack.EMPTY);
            done(h, p);
        });
    }

    /** 0.26.2: house.perPlayer = 0 switches houses off; placing one is refused instead of crashing. */
    @GameTest(template = ARENA, timeoutTicks = 20)
    public static void housesSwitchedOffDontCrash(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        int was = Config.HOUSES_PER_PLAYER.get();
        Config.HOUSES_PER_PLAYER.set(0);
        try {
            h.assertTrue(!cubicdreams.fairycompanion.entity.FairyHouse.mayPlace(p), "no house while houses are off");
        } finally { Config.HOUSES_PER_PLAYER.set(was); }
        done(h, p);
    }

    /** 0.26.2: a fairy you're taming keeps away from your iron, but her taming time runs on at full speed. */
    @GameTest(template = ARENA, timeoutTicks = 160)
    public static void tamingRunsOnWhileSheKeepsAwayFromIron(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        Config.IRON_BOTHERS.set(true);
        p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
        var wild = h.spawn(FairyCompanion.WILD_FAIRY.get(), new BlockPos(9, 2, 8));
        wild.befriendBy(p);
        int start = wild.getOutTicks(), born = wild.tickCount;
        h.runAfterDelay(100, () -> {
            int ran = wild.getOutTicks() - start;
            double d = wild.distanceTo(p);
            String why = "alive " + wild.isAlive() + ", leaving " + wild.isLeaving() + ", friend " + (wild.getFriend() != null) + ", ticked " + (wild.tickCount - born)
                    + ", playing " + wild.isPlaying() + ", pondering " + wild.isPondering() + ", invisible " + wild.isInvisible() + ", distance " + String.format("%.1f", d);
            wild.discard();
            p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, ItemStack.EMPTY);
            h.assertTrue(ran >= 95, "her taming time ran on at full speed: " + ran + " of 100 ticks (" + why + ")");
            h.assertTrue(d > 3, "and she kept away from the iron: " + d);
            done(h, p);
        });
    }

    /** 0.26.2: Combat 2 warns 4 blocks earlier; Explorer 2 guides faster. */
    @GameTest(template = ARENA, timeoutTicks = 20)
    public static void combatTwoWarnsEarlierAndExplorerTwoGuidesFaster(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        teach(p, FairyTree.Branch.COMBAT, 1);
        int one = FairyManager.warnRadius(p.getData(FairyCompanion.FAIRY_DATA));
        teach(p, FairyTree.Branch.COMBAT, 2);
        int two = FairyManager.warnRadius(p.getData(FairyCompanion.FAIRY_DATA));
        h.assertTrue(two - one == 4, "Combat 2 warns 4 blocks earlier: " + one + " -> " + two);
        h.assertTrue(cubicdreams.fairycompanion.entity.FairyEntity.guideSpeed(2) > cubicdreams.fairycompanion.entity.FairyEntity.guideSpeed(1), "Explorer 2 guides faster");
        done(h, p);
    }

    /** 0.28.0: breaking a natural heart stone: it crumbles, the fairies turn on you, no befriending, jars empty, circles push you out. */
    @GameTest(template = ARENA, timeoutTicks = 120)
    public static void breakingANaturalHeartStone(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        cubicdreams.fairycompanion.entity.FairyShun.clear(p);
        Config.SHUN_MINUTES.set(15);
        p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        BlockPos at = new BlockPos(8, 0, 11);
        h.setBlock(at, cubicdreams.fairycompanion.block.FairyBlocks.HEART_STONE.get());
        var be = (cubicdreams.fairycompanion.block.HeartStoneBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(at));
        be.setNatural(true);
        var resident = h.spawn(FairyCompanion.WILD_FAIRY.get(), new BlockPos(9, 2, 11));
        resident.setRole(cubicdreams.fairycompanion.entity.WildFairyEntity.Role.CIRCLE, h.absolutePos(at), null);
        p.getInventory().clearContent();
        p.getInventory().add(jar(h, 100));
        int joy = fairy(p).happiness();
        p.gameMode.destroyBlock(h.absolutePos(at));
        h.assertTrue(h.getLevel().getBlockState(h.absolutePos(at)).isAir(), "the stone is gone");
        var drops = h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(h.absolutePos(at)).inflate(2));
        h.assertTrue(drops.stream().noneMatch(e -> e.getItem().is(cubicdreams.fairycompanion.block.FairyBlocks.HEART_STONE_ITEM.get()))
                && drops.stream().anyMatch(e -> e.getItem().is(Items.AMETHYST_SHARD)) && drops.stream().anyMatch(e -> e.getItem().is(Items.GLOWSTONE_DUST)),
                "it crumbles to amethyst and glowstone dust, no stone");
        drops.forEach(net.minecraft.world.entity.Entity::discard);
        h.assertTrue(cubicdreams.fairycompanion.entity.FairyShun.shunned(p) && cubicdreams.fairycompanion.entity.FairyShun.hostile(p), "shunned, and the fairies are hostile");
        h.assertTrue(resident.getRole() == cubicdreams.fairycompanion.entity.WildFairyEntity.Role.WILD, "its fairy left the circle");
        h.assertTrue(p.getInventory().countItem(FairyCompanion.FAIRY_JAR.get()) == 0, "the fairy in your jar popped out");
        h.assertTrue(fairy(p).happiness() == Math.max(0, joy - 40), "0.38.0: your fairy is very upset (-40): " + joy + " -> " + fairy(p).happiness());
        // no befriending for now, even straight from a jar
        p.setShiftKeyDown(true);
        p.setItemInHand(MAIN, jar(h, 100));
        p.getMainHandItem().use(h.getLevel(), p, MAIN);
        p.setShiftKeyDown(false);
        h.assertTrue(h.getLevel().getEntitiesOfClass(cubicdreams.fairycompanion.entity.WildFairyEntity.class, p.getBoundingBox().inflate(4), w -> w.getFriend() != null).isEmpty(),
                "no fairy befriends you right now");
        // their zaps hurt, but never below one heart
        p.setHealth(3);
        resident.moveTo(p.getX() + 1, p.getY() + 1, p.getZ());
        p.invulnerableTime = 0;
        cubicdreams.fairycompanion.entity.FairyShun.tickSecond(p);
        h.assertTrue(p.getHealth() >= 2.0F, "never below one heart: " + p.getHealth());
        // a built stone is yours to move
        BlockPos at2 = new BlockPos(4, 0, 4);
        h.setBlock(at2, cubicdreams.fairycompanion.block.FairyBlocks.HEART_STONE.get());
        cubicdreams.fairycompanion.entity.FairyShun.clear(p);
        p.gameMode.destroyBlock(h.absolutePos(at2));
        var back = h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(h.absolutePos(at2)).inflate(2));
        h.assertTrue(back.stream().anyMatch(e -> e.getItem().is(cubicdreams.fairycompanion.block.FairyBlocks.HEART_STONE_ITEM.get())) && !cubicdreams.fairycompanion.entity.FairyShun.shunned(p),
                "a crafted stone drops itself, no hard feelings");
        back.forEach(net.minecraft.world.entity.Entity::discard);
        h.getLevel().getEntitiesOfClass(cubicdreams.fairycompanion.entity.WildFairyEntity.class, p.getBoundingBox().inflate(16)).forEach(net.minecraft.world.entity.Entity::discard);
        p.setHealth(p.getMaxHealth());
        p.getInventory().clearContent();
        cubicdreams.fairycompanion.block.HeartStoneBlockEntity.forgetAnger(h.absolutePos(at));
        cubicdreams.fairycompanion.entity.FairyShun.clear(p);
        done(h, p);
    }

    /** 0.28.0: on a full-moon night one fairy brings a gift, once per full moon; never iron; new things first. */
    @GameTest(template = ARENA, timeoutTicks = 60)
    public static void aGiftEveryFullMoon(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        Config.MOON_GIFTS.set(true);
        p.getInventory().clearContent();
        var overworld = h.getLevel().getServer().overworld();
        long keep = overworld.getDayTime();
        h.runAfterDelay(2, () -> {
            overworld.setDayTime(8L * 24000L * 1000L + 18000L); // midnight, moon phase 0
        });
        h.runAfterDelay(5, () -> {
            h.assertTrue(cubicdreams.fairycompanion.entity.WildFairyEntity.fullMoonNight(overworld), "a full-moon night: phase " + overworld.getMoonPhase() + ", night " + overworld.isNight());
            cubicdreams.fairycompanion.entity.FairyMoonGift.tickSecond(p);
            int got = p.getInventory().items.stream().mapToInt(ItemStack::getCount).sum();
            h.assertTrue(got > 0, "a gift");
            h.assertTrue(p.getInventory().items.stream().noneMatch(cubicdreams.fairycompanion.entity.FairyWishes::isIron), "never iron");
            cubicdreams.fairycompanion.entity.FairyMoonGift.tickSecond(p);
            h.assertTrue(p.getInventory().items.stream().mapToInt(ItemStack::getCount).sum() == got, "once per full moon");
            overworld.setDayTime(keep);
            p.getInventory().clearContent();
            done(h, p);
        });
    }

    /** 0.28.0: sweets, fruit and seeds are treats for your own fairy; shiny, golden, colourful and soft things aren't. */
    @GameTest(template = ARENA, timeoutTicks = 20)
    public static void foodFromTheBefriendingGroupsIsATreat(GameTestHelper h) {
        h.assertTrue(FairyEntity.isTreat(new ItemStack(Items.COOKIE)) && FairyEntity.isTreat(new ItemStack(Items.APPLE)) && FairyEntity.isTreat(new ItemStack(Items.WHEAT_SEEDS))
                && FairyEntity.isTreat(new ItemStack(Items.MELON_SLICE)), "cookie, apple, seeds, melon");
        h.assertTrue(!FairyEntity.isTreat(new ItemStack(Items.DIAMOND)) && !FairyEntity.isTreat(new ItemStack(Items.GOLD_INGOT)) && !FairyEntity.isTreat(new ItemStack(Items.RED_DYE))
                && !FairyEntity.isTreat(new ItemStack(Items.WHITE_WOOL)) && !FairyEntity.isTreat(new ItemStack(Items.IRON_NUGGET)), "no gems, gold, dyes, wool or iron");
        h.assertTrue(cubicdreams.fairycompanion.entity.FairyChatter.size("circle_broken") >= 3 && cubicdreams.fairycompanion.entity.FairyChatter.size("moon_gift") == 3, "her new lines exist");
        h.succeed();
    }

    /** 0.27.0: what she loved while you tamed her stays her favourite thing. */
    @GameTest(template = ARENA, timeoutTicks = 20)
    public static void whatSheLovedStaysHerFavourite(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        Config.FAVOURITES.set(true);
        FairyManager.befriend(p, 0xFFB3E6, "minecraft:poppy");
        var roster = p.getData(FairyCompanion.FAIRY_DATA).roster();
        h.assertTrue(roster.size() == 1, "she's yours");
        h.assertTrue("minecraft:poppy".equals(roster.get(0).extra(cubicdreams.fairycompanion.entity.FairyFavourite.KEY)), "her favourite is the poppy she loved: " + roster.get(0).extra(cubicdreams.fairycompanion.entity.FairyFavourite.KEY));
        p.getInventory().clearContent();
        done(h, p);
    }

    /** 0.27.0: fairies from before get a favourite once, the same every time, and keep it. */
    @GameTest(template = ARENA, timeoutTicks = 20)
    public static void olderFairiesGetAFavouriteOnce(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        Config.FAVOURITES.set(true);
        teach(p, FairyTree.Branch.COMPANION, 1);
        h.assertTrue(fairy(p).extra(cubicdreams.fairycompanion.entity.FairyFavourite.KEY).isEmpty(), "none yet");
        String a = cubicdreams.fairycompanion.entity.FairyFavourite.of(p, fairy(p));
        h.assertTrue(!a.isEmpty() && a.equals(fairy(p).extra(cubicdreams.fairycompanion.entity.FairyFavourite.KEY)), "picked and saved: " + a);
        h.assertTrue(a.equals(cubicdreams.fairycompanion.entity.FairyFavourite.pickFor(fairy(p).id())), "the same pick every time");
        var item = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse(a));
        h.assertTrue(cubicdreams.fairycompanion.entity.FairyWishes.groupOf(new ItemStack(item)) != null, "something from a taming group: " + a);
        done(h, p);
    }

    /** 0.27.0: her favourite makes her much happier, at most once every 10 minutes; in between you keep it. */
    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void herFavouriteMakesHerHappier(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        Config.FAVOURITES.set(true);
        summon(p);
        FairyManager.updateLeader(p, q -> q.withExtra(cubicdreams.fairycompanion.entity.FairyFavourite.KEY, "minecraft:white_wool").withHappiness(50)); // 0.28.0: cookies are treats now
        var f = FairyManager.get(p);
        f.syncProfile(fairy(p));
        p.setItemInHand(MAIN, new ItemStack(Items.WHITE_WOOL, 2));
        f.interact(p, MAIN);
        h.assertTrue(fairy(p).happiness() == 50 + cubicdreams.fairycompanion.entity.FairyFavourite.JOY, "much happier: " + fairy(p).happiness());
        h.assertTrue(p.getMainHandItem().getCount() == 1, "she took one");
        f.interact(p, MAIN);
        h.assertTrue(fairy(p).happiness() == 50 + cubicdreams.fairycompanion.entity.FairyFavourite.JOY, "not again so soon: " + fairy(p).happiness());
        h.assertTrue(p.getMainHandItem().getCount() == 1, "and you keep it");
        Config.FAVOURITES.set(false);
        f.syncProfile(fairy(p));
        f.interact(p, MAIN);
        h.assertTrue(p.getMainHandItem().getCount() == 1, "favourites off: wool is just wool");
        Config.FAVOURITES.set(true);
        p.getInventory().clearContent();
        done(h, p);
    }

    /** 0.27.0: farm help also picks nether wart, cocoa and sweet berries, and replants or leaves the bush. */
    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void farmHelpPicksMoreCrops(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        Config.MORE_CROPS.set(true);
        summon(p);
        var f = FairyManager.get(p);
        BlockPos wart = new BlockPos(3, 1, 3), cocoa = new BlockPos(5, 1, 4), bush = new BlockPos(7, 1, 3);
        h.setBlock(wart.below(), Blocks.SOUL_SAND);
        h.setBlock(wart, Blocks.NETHER_WART.defaultBlockState().setValue(net.minecraft.world.level.block.NetherWartBlock.AGE, 3));
        h.setBlock(new BlockPos(5, 1, 5), Blocks.JUNGLE_LOG);
        h.setBlock(cocoa, Blocks.COCOA.defaultBlockState().setValue(net.minecraft.world.level.block.CocoaBlock.AGE, 2)
                .setValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING, net.minecraft.core.Direction.SOUTH));
        h.setBlock(bush.below(), Blocks.GRASS_BLOCK);
        h.setBlock(bush, Blocks.SWEET_BERRY_BUSH.defaultBlockState().setValue(net.minecraft.world.level.block.SweetBerryBushBlock.AGE, 3));
        for (BlockPos q : java.util.List.of(wart, cocoa, bush)) h.assertTrue(cubicdreams.fairycompanion.entity.FairyEntity.ripe(h.getBlockState(q)), "ripe: " + h.getBlockState(q));
        for (BlockPos q : java.util.List.of(wart, cocoa, bush)) f.harvest(h.absolutePos(q));
        h.assertTrue(h.getBlockState(wart).is(Blocks.NETHER_WART) && h.getBlockState(wart).getValue(net.minecraft.world.level.block.NetherWartBlock.AGE) == 0, "wart replanted");
        h.assertTrue(h.getBlockState(cocoa).is(Blocks.COCOA) && h.getBlockState(cocoa).getValue(net.minecraft.world.level.block.CocoaBlock.AGE) == 0
                && h.getBlockState(cocoa).getValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING) == net.minecraft.core.Direction.SOUTH, "cocoa replanted on its log");
        h.assertTrue(h.getBlockState(bush).is(Blocks.SWEET_BERRY_BUSH) && h.getBlockState(bush).getValue(net.minecraft.world.level.block.SweetBerryBushBlock.AGE) == 1, "bush picked, still there");
        var drops = h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(h.absolutePos(new BlockPos(0, 0, 0))).inflate(12));
        h.assertTrue(drops.stream().anyMatch(e -> e.getItem().is(Items.NETHER_WART)) && drops.stream().anyMatch(e -> e.getItem().is(Items.COCOA_BEANS))
                && drops.stream().anyMatch(e -> e.getItem().is(Items.SWEET_BERRIES)), "the harvest is on the ground");
        drops.forEach(net.minecraft.world.entity.Entity::discard);
        Config.MORE_CROPS.set(false);
        h.setBlock(bush, Blocks.SWEET_BERRY_BUSH.defaultBlockState().setValue(net.minecraft.world.level.block.SweetBerryBushBlock.AGE, 3));
        h.assertTrue(!cubicdreams.fairycompanion.entity.FairyEntity.ripe(h.getBlockState(bush)), "switched off: bushes are left alone");
        Config.MORE_CROPS.set(true);
        clearArena(h);
        done(h, p);
    }

    /** 0.27.0: every new line exists. */
    @GameTest(template = ARENA, timeoutTicks = 20)
    public static void favouriteLinesExist(GameTestHelper h) {
        var l = net.minecraft.locale.Language.getInstance();
        for (String k : java.util.List.of("favourite", "favourite_again")) for (int i = 0; i < cubicdreams.fairycompanion.entity.WildFairyEntity.LINES; i++)
            h.assertTrue(l.has("message.cubicdreams_fairy_companion." + k + "." + i), "missing " + k + "." + i);
        for (String k : java.util.List.of("screen.cubicdreams_fairy_companion.favourite", "screen.cubicdreams_fairy_companion.favourite_tip", "jade.cubicdreams_fairy_companion.favourite", "message.cubicdreams_fairy_companion.house_off"))
            h.assertTrue(l.has(k), "missing " + k);
        h.assertTrue(cubicdreams.fairycompanion.entity.FairyChatter.size("favourite") == 5, "five favourite chatter lines");
        h.succeed();
    }

    /** 0.24.0: a Fairy Treat always works while taming; your own fairy gets much happier and full of sparkle. 0.25.0: once per taming. */
    @GameTest(template = ARENA, timeoutTicks = 100)
    public static void aFairyTreatAlwaysWorks(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        forgetGifts(p);
        Config.WILD_WISHES_MIN.set(3);
        Config.WILD_WISHES_MAX.set(3);
        var wild = h.spawn(FairyCompanion.WILD_FAIRY.get(), new BlockPos(9, 1, 8));
        wild.befriendBy(p);
        offer(p, wild, new ItemStack(FairyCompanion.FAIRY_TREAT.get(), 2));
        h.runAfterDelay(35, () -> {
            h.assertTrue(wild.getGranted() == 1 && wild.isTreatUsed(), "the treat wins a round, whatever she asked for");
            wild.interact(p, MAIN);
            h.assertTrue(!wild.isPondering() && p.getMainHandItem().getCount() == 1 && wild.getStrikes() == 0, "a second treat is handed back, nothing held against you");
            h.assertTrue(wild.tamingData().getBoolean("TreatUsed"), "and it's saved");
            wild.discard();
            summon(p);
            FairyManager.updateLeader(p, q -> q.withSparkle(0).withHappiness(40));
            p.setItemInHand(MAIN, new ItemStack(FairyCompanion.FAIRY_TREAT.get()));
            FairyManager.get(p).interact(p, MAIN);
            h.assertTrue(fairy(p).happiness() == 70 && fairy(p).sparkleFraction() >= 0.999F, "your fairy: +30 happiness and full sparkle, " + fairy(p).happiness());
            done(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void upToFourFairiesOutEachHerOwnCompanion(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        var first = fairy(p).id();
        for (int i = 0; i < 5; i++) FairyManager.befriend(p, 0x8AF0E6 + i);
        var d = p.getData(FairyCompanion.FAIRY_DATA);
        h.assertTrue(d.roster().size() == 6, "six befriended: " + d.roster().size());
        h.assertTrue(d.outIds().size() == 5 && FairyManager.all(p).size() == 5, "1.0.0: five out, the others at home: " + d.outIds().size());
        var second = d.outIds().get(1);
        // each fairy has her own tree: teaching the second leaves the first untrained
        p.setData(FairyCompanion.FAIRY_DATA, d.withProfile(second, q -> q.addBonusPoints(2).learn(FairyTree.Branch.HEALING).learn(FairyTree.Branch.HEALING)));
        d = p.getData(FairyCompanion.FAIRY_DATA);
        h.assertTrue(d.profile(second).tier(FairyTree.Branch.HEALING) == 2 && d.profile(first).tier(FairyTree.Branch.HEALING) == 0, "trees are per fairy");
        h.assertTrue(d.outIds().get(0).equals(first), "the first one stays first (no leader takeover)");
        var best = FairyManager.best(p, FairyTree.Branch.HEALING, FairyTree.Ability.BALM);
        h.assertTrue(best != null && best.getProfileId().equals(second), "the one who knows Balm casts it");
        p.setData(FairyCompanion.FAIRY_DATA, d.withOut(second, false));
        FairyManager.ensure(p);
        h.assertTrue(FairyManager.all(p).size() == 4, "resting one leaves four out (1.0.0: five out by default)");
        done(h, p);
    }
    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void eachFairyHasItsOwnMenuPage(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        var lead = fairy(p).id();
        FairyManager.befriend(p, 0x8AF0E6);
        var helper = p.getData(FairyCompanion.FAIRY_DATA).outIds().get(1);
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
        long now = p.server.overworld().getGameTime();
        cubicdreams.fairycompanion.net.FairyActionPayload.handle(new cubicdreams.fairycompanion.net.FairyActionPayload(cubicdreams.fairycompanion.net.FairyActionPayload.RESET, ""), p);
        d = p.getData(FairyCompanion.FAIRY_DATA);
        h.assertTrue(d.profile(helper).spentPoints() == 0 && d.profile(helper).availablePoints() >= 2, "Reset gives her points back");
        h.assertTrue(!d.profile(helper).ready("reset", now), "and waits an hour before the next reset");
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

    // ------------------------------------------------------------------ 1.0: Companion, Focus, Blessing

    @GameTest(template = ARENA, timeoutTicks = 400)
    public static void bigJobTakesApartAConnectedGroup(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        teach(p, FairyTree.Branch.COMPANION, 5);
        summon(p);
        FairyManager.befriend(p, 0x8AF0E6); // two fairies share the work
        for (int x = 10; x <= 12; x++) h.setBlock(new BlockPos(x, 0, 10), Blocks.ANDESITE);
        h.setBlock(new BlockPos(12, 1, 11), Blocks.ANDESITE); // diagonal: still connected
        h.setBlock(new BlockPos(4, 0, 4), Blocks.ANDESITE);   // far apart: not part of it
        int n = cubicdreams.fairycompanion.entity.FairyTraining.startBigJob(p, h.absolutePos(new BlockPos(10, 0, 10)));
        h.assertTrue(n == 4, "four connected andesite blocks, got " + n);
        keepTraining(h, p);
        h.succeedWhen(() -> {
            for (int x = 10; x <= 12; x++) h.assertBlockNotPresent(Blocks.ANDESITE, new BlockPos(x, 0, 10));
            h.assertBlockNotPresent(Blocks.ANDESITE, new BlockPos(12, 1, 11));
            h.assertBlockPresent(Blocks.ANDESITE, new BlockPos(4, 0, 4));
            h.assertTrue(!cubicdreams.fairycompanion.entity.FairyTraining.bigJobRunning(p), "the job is finished");
            h.assertTrue(!fairy(p).ready("bigjob", p.server.overworld().getGameTime()), "and the 15-minute cooldown has started");
            var drops = itemsNear(h, p.position(), 2, Items.ANDESITE);
            h.assertTrue(!drops.isEmpty(), "plain drops at your feet");
            drops.forEach(net.minecraft.world.entity.Entity::discard);
            h.setBlock(new BlockPos(4, 0, 4), Blocks.AIR);
            FairyManager.remove(p);
            h.getLevel().removePlayerImmediately(p, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void helpingHandEnchantsHandCraftedGearWithoutCurses(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        var before = Config.HELPING_ENCHANT.get();
        Config.HELPING_ENCHANT.set(java.util.List.of(100.0));
        ItemStack sword = new ItemStack(Items.IRON_SWORD);
        h.assertTrue(!cubicdreams.fairycompanion.entity.FairyTraining.enchantCrafted(p, sword), "not before Companion 4");
        teach(p, FairyTree.Branch.COMPANION, 4);
        h.assertTrue(cubicdreams.fairycompanion.entity.FairyTraining.enchantCrafted(p, sword) && sword.isEnchanted(), "at Tidy a crafted sword can be enchanted");
        sword.getEnchantments().keySet().forEach(e -> h.assertTrue(!e.is(net.minecraft.tags.EnchantmentTags.CURSE), "never a curse"));
        h.assertTrue(!cubicdreams.fairycompanion.entity.FairyTraining.enchantCrafted(p, sword), "never twice");
        Config.HELPING_ENCHANT.set(before);
        done(h, p);
    }

    @GameTest(template = ARENA, timeoutTicks = 300)
    public static void tidyClosesADoorYouLeftOpen(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        teach(p, FairyTree.Branch.COMPANION, 4);
        summon(p);
        Config.DOOR_SECONDS.set(1);
        BlockPos door = new BlockPos(3, 0, 3);
        h.setBlock(door, Blocks.OAK_FENCE_GATE.defaultBlockState().setValue(net.minecraft.world.level.block.FenceGateBlock.OPEN, true));
        cubicdreams.fairycompanion.entity.FairyTraining.noteOpened(p, h.absolutePos(door));
        keepTraining(h, p);
        h.succeedWhen(() -> {
            h.assertTrue(!h.getBlockState(door).getValue(net.minecraft.world.level.block.FenceGateBlock.OPEN), "she should close the gate");
            Config.DOOR_SECONDS.set(8);
            FairyManager.remove(p);
            h.getLevel().removePlayerImmediately(p, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void focusDrainsHappinessAndSwitchesOffWhenTired(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        teach(p, FairyTree.Branch.COMPANION, 2);
        summon(p);
        FairyManager.updateLeader(p, q -> q.withHappiness(26));
        cubicdreams.fairycompanion.entity.FairyFocus.toggle(p, fairy(p).id());
        h.assertTrue(cubicdreams.fairycompanion.entity.FairyFocus.bonus(fairy(p)) > 0, "Focus is on and gives a bonus");
        for (int i = 0; i < 5 && cubicdreams.fairycompanion.entity.FairyFocus.on(fairy(p)); i++) FairyManager.tickSecond(p);
        h.assertTrue(!cubicdreams.fairycompanion.entity.FairyFocus.on(fairy(p)) && fairy(p).happiness() <= 25, "at 25% she's tired and stops, " + fairy(p).happiness());
        FairyManager.updateLeader(p, q -> q.withHappiness(0));
        FairyManager.tickSecond(p);
        h.assertTrue(cubicdreams.fairycompanion.entity.FairyFocus.hiding(fairy(p)), "at 0% she hides in her bottle");
        done(h, p);
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void eachFairyEffectShowsItsOwnMark(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        cubicdreams.fairycompanion.effect.FairyBlessing.give(p, net.minecraft.world.effect.MobEffects.NIGHT_VISION, 200, 0, FairyManager.get(p));
        var nv = p.getEffect(net.minecraft.world.effect.MobEffects.NIGHT_VISION);
        h.assertTrue(nv != null && !nv.showIcon() && !nv.isVisible(), "the effect itself has no icon or particles");
        var m = p.getEffect(cubicdreams.fairycompanion.effect.FairyEffects.FAIRY_NIGHT_VISION);
        h.assertTrue(m != null && m.showIcon() && m.getDuration() == nv.getDuration(), "its own Fairy Night Vision mark shows, as long");
        h.assertTrue(!p.hasEffect(cubicdreams.fairycompanion.effect.FairyEffects.BLESSING), "no bundled Blessing any more");
        cubicdreams.fairycompanion.effect.FairyBlessing.give(p, cubicdreams.fairycompanion.effect.FairyEffects.STEADY, 200, 0, FairyManager.get(p));
        h.assertTrue(p.getEffect(cubicdreams.fairycompanion.effect.FairyEffects.STEADY).showIcon(), "Steady shows itself");

        done(h, p);
    }

    // ------------------------------------------------------------------ 0.17.0: small helpers, hop, caught red-handed, sneezes

    @GameTest(template = ARENA, timeoutTicks = 200)
    public static void caughtRedHandedPutsItAllBackAndStopsPranks(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        markHome(p);
        BlockPos chest = new BlockPos(10, 0, 8);
        h.setBlock(chest, Blocks.CHEST);
        var be = (net.minecraft.world.level.block.entity.ChestBlockEntity) h.getBlockEntity(chest);
        be.setItem(1, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ROTTEN_FLESH, 3));
        noRandomPranks(p); // 0.33.0: a random second prank got in the way about 1 run in 10, as in the test above (0.32.0, X2)
        h.runAfterDelay(2, () -> cubicdreams.fairycompanion.entity.FairyTraining.prank(p, FairyManager.get(p), cubicdreams.fairycompanion.entity.FairyTraining.Prank.RUMMAGE));
        keepTraining(h, p);
        h.runAfterDelay(90, () -> {
            h.assertTrue(countIn(be, net.minecraft.world.item.Items.ROTTEN_FLESH) == 2, "one rotten flesh tossed first");
            for (FairyEntity e : FairyManager.all(p)) e.stop(p); // what the stop key does
            cubicdreams.fairycompanion.entity.FairyTraining.stop(p);
            h.assertTrue(countIn(be, net.minecraft.world.item.Items.ROTTEN_FLESH) == 3, "caught: she puts it back at once");
            var tossed = h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(h.absolutePos(chest)).inflate(4));
            h.assertTrue(tossed.isEmpty(), "nothing left lying around");
            h.assertTrue(FairyManager.get(p).isSulking(), "she sulks");
            h.assertTrue(!fairy(p).ready("noprank", p.server.overworld().getGameTime()), "and leaves you alone for a while");
            h.assertTrue(!cubicdreams.fairycompanion.entity.FairyTraining.caught(p, FairyManager.get(p)), "the stop key later is not a catch");
            done(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void fishBiteIsSignalledOncePerBite(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        h.runAfterDelay(2, () -> {
            var hook = new net.minecraft.world.entity.projectile.FishingHook(p, h.getLevel(), 0, 0); // sets p.fishing, never added to the world
            cubicdreams.fairycompanion.entity.FairyHelpers.fishBite(p);
            h.assertTrue(!cubicdreams.fairycompanion.entity.FairyHelpers.signalled(p), "no bite, no signal");
            ((cubicdreams.fairycompanion.mixin.FishingHookAccessor) hook).cubicdreams_fairy_companion$setNibble(30);
            cubicdreams.fairycompanion.entity.FairyHelpers.fishBite(p);
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyHelpers.signalled(p), "a bite is signalled");
            ((cubicdreams.fairycompanion.mixin.FishingHookAccessor) hook).cubicdreams_fairy_companion$setNibble(0);
            cubicdreams.fairycompanion.entity.FairyHelpers.fishBite(p);
            h.assertTrue(!cubicdreams.fairycompanion.entity.FairyHelpers.signalled(p), "ready for the next bite");
            p.fishing = null;
            done(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void phantomsAreShooedNotHurt(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        var ph = h.spawnWithNoFreeWill(EntityType.PHANTOM, new BlockPos(8, 4, 13));
        h.runAfterDelay(2, () -> {
            float hp = ph.getHealth();
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyHelpers.shooPhantoms(p) == 1, "the phantom is pushed");
            h.assertTrue(ph.hasEffect(net.minecraft.world.effect.MobEffects.GLOWING), "and glows");
            h.assertTrue(ph.getDeltaMovement().z > 0.5 && ph.getHealth() == hp, "pushed away from you, not hurt: " + ph.getDeltaMovement());
            finishMobs(h, p, ph);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void guardFairySwatsArrowsHunterDoesNot(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        teachCombat(p, fairy(p).id(), 3, "minecraft:enderman");
        var sk = h.spawnWithNoFreeWill(EntityType.SKELETON, new BlockPos(8, 0, 14));
        h.runAfterDelay(2, () -> {
            var arrow = new net.minecraft.world.entity.projectile.Arrow(h.getLevel(), sk, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ARROW), null);
            FairyManager.updateLeader(p, q -> q.withStyle(FairyProfile.Style.HUNTER));
            arrow.setDeltaMovement(0, 0, -2);
            boolean any = false;
            for (int i = 0; i < 40 && !any; i++) any = cubicdreams.fairycompanion.entity.FairyHelpers.swat(p, arrow);
            h.assertTrue(!any, "a Hunter never swats");
            FairyManager.updateLeader(p, q -> q.withStyle(FairyProfile.Style.GUARD));
            for (int i = 0; i < 80 && !any; i++) any = cubicdreams.fairycompanion.entity.FairyHelpers.swat(p, arrow);
            h.assertTrue(any, "a Guard swats now and then");
            h.assertTrue(Math.abs(arrow.getDeltaMovement().z) < 0.01, "knocked aside: " + arrow.getDeltaMovement());
            h.assertTrue(!cubicdreams.fairycompanion.entity.FairyHelpers.swat(p, arrow), "then a short wait");
            arrow.discard();
            finishMobs(h, p, sk);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void fairyHopGivesOneHopPerFairy(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 4, 8);
        summon(p);
        h.runAfterDelay(2, () -> {
            setSparkle(p, 50);
            p.setOnGround(false);
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyHelpers.hop(p), "one fairy: a double jump");
            h.assertTrue(Math.abs(p.getDeltaMovement().y - 0.42) < 0.001, "about one block up: " + p.getDeltaMovement().y);
            h.assertTrue(Math.abs(fairy(p).currentSparkle() - (50 - Config.HOP_SPARKLE.get())) < 0.01, "a little sparkle: " + fairy(p).currentSparkle());
            h.assertTrue(!cubicdreams.fairycompanion.entity.FairyHelpers.hop(p), "no second hop with one fairy");
            p.setOnGround(true);
            h.assertTrue(!cubicdreams.fairycompanion.entity.FairyHelpers.hop(p), "no hop from the ground");
            cubicdreams.fairycompanion.entity.FairyHelpers.forget(p); // landing resets the hops (the player tick does this)
            p.setOnGround(false);
            setSparkle(p, 0);
            h.assertTrue(!cubicdreams.fairycompanion.entity.FairyHelpers.hop(p), "no sparkle, no hop");
            done(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void ironSneezesAtMostOnceAMinute(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        h.runAfterDelay(2, () -> {
            FairyEntity f = FairyManager.get(p);
            BlockPos at = f.blockPosition().east();
            h.getLevel().setBlockAndUpdate(at, Blocks.IRON_BLOCK.defaultBlockState());
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyLife.sneeze(f), "iron next to her: a sneeze; fairy " + f.blockPosition() + " block " + h.getLevel().getBlockState(at));
            h.assertTrue(!cubicdreams.fairycompanion.entity.FairyLife.sneeze(f), "but not again right away");
            done(h, p);
        });
    }

    // ------------------------------------------------------------------ 0.18.0: chatter, comments, apologies, cheering up

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void chatterLinesLoadAndAFairySpeaks(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        h.runAfterDelay(2, () -> {
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyChatter.size("idle") == 50 && cubicdreams.fairycompanion.entity.FairyChatter.size("joke") == 50
                    && cubicdreams.fairycompanion.entity.FairyChatter.size("banter") == 15 && cubicdreams.fairycompanion.entity.FairyChatter.size("gibberish") == 20,
                    "the server sees all the lines: idle " + cubicdreams.fairycompanion.entity.FairyChatter.size("idle"));
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyChatter.size("place_nether") == 4 && cubicdreams.fairycompanion.entity.FairyChatter.size("cheer") == 5, "and the small pools");
            FairyEntity f = FairyManager.get(p);
            long before = cubicdreams.fairycompanion.entity.FairyChatter.lastLine(p);
            var none = net.minecraft.network.chat.Component.empty();
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyChatter.say(p, f, "idle", new net.minecraft.network.chat.Component[]{none, none, none, none, none, none, none}), "says a line");
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyChatter.lastLine(p) > before, "and remembers when");
            FairyManager.updateLeader(p, q -> q.withEnabled(FairyTree.Ability.CHATTER, false));
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyChatter.cheer(p) == false, "chatter switched off: no cheering either");
            FairyManager.updateLeader(p, q -> q.withEnabled(FairyTree.Ability.CHATTER, true));
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyChatter.cheer(p), "switched on: she comes to cheer you up");
            done(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void apologiesFollowTheChattinessSetting(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        h.runAfterDelay(2, () -> {
            FairyEntity f = FairyManager.get(p);
            long before = cubicdreams.fairycompanion.entity.FairyChatter.lastLine(p);
            Config.CHATTINESS.set(Config.Chattiness.OFF);
            cubicdreams.fairycompanion.entity.FairyChatter.sorry(p, f, true);
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyChatter.lastLine(p) == before, "off: not a word");
            Config.CHATTINESS.set(Config.Chattiness.IMPORTANT);
            cubicdreams.fairycompanion.entity.FairyChatter.sorry(p, f, true);
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyChatter.lastLine(p) > before, "important: she says sorry when caught");
            Config.CHATTINESS.set(Config.Chattiness.CHATTY);
            done(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void aHungryPlayerGetsFoodGifts(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        h.runAfterDelay(2, () -> {
            p.getFoodData().setFoodLevel(4);
            int food = 0;
            for (int i = 0; i < 40; i++)
                if (cubicdreams.fairycompanion.entity.FairyLife.pickGift(p, FairyManager.get(p), fairy(p), p.getData(FairyCompanion.FAIRY_DATA)).is(cubicdreams.fairycompanion.entity.FairyLife.GIFTS_FOOD)) food++;
            h.assertTrue(food >= 12, "mostly berries and apples when you're hungry: " + food + " of 40");
            done(h, p);
        });
    }

    // ------------------------------------------------------------------ 0.19.0: personality

    @GameTest(template = ARENA, timeoutTicks = 300) // 0.33.0: 200 ran out about 1 run in 4 when she was busy at the start
    public static void idleBehavioursFitWhatIsAround(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        h.setBlock(new BlockPos(10, 0, 8), Blocks.POPPY);
        var sheep = h.spawnWithNoFreeWill(EntityType.SHEEP, new BlockPos(6, 0, 8));
        // she may be busy for a moment (a warning about a neighbouring test's monster): wait until she's free.
        // 0.33.0: each retry is a new Runnable; the test framework keys its timers by the Runnable, so scheduling the same one
        // again from inside it was dropped when the framework then removed the entry, and the test timed out (1 run in 4).
        Runnable[] start = new Runnable[1];
        int[] tries = {0};
        start[0] = () -> {
            FairyEntity f = FairyManager.get(p);
            if (!f.canWork() && ++tries[0] < 60) { h.runAfterDelay(2, () -> start[0].run()); return; }
            h.assertTrue(!cubicdreams.fairycompanion.entity.FairyPersonality.idle(p, f, cubicdreams.fairycompanion.entity.FairyPersonality.Idle.BEE), "no bee, no bee chase");
            h.assertTrue(!cubicdreams.fairycompanion.entity.FairyPersonality.idle(p, f, cubicdreams.fairycompanion.entity.FairyPersonality.Idle.HUM), "humming needs a second fairy");
            // 0.32.0 (X2): play() can refuse for a tick while she finishes something of her own: try again
            if (!cubicdreams.fairycompanion.entity.FairyPersonality.idle(p, f, cubicdreams.fairycompanion.entity.FairyPersonality.Idle.SNIFF) && ++tries[0] < 60) { h.runAfterDelay(2, () -> start[0].run()); return; }
            h.assertTrue(f.isPlaying(), "she sniffs the poppy");
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyPersonality.idle(p, f, cubicdreams.fairycompanion.entity.FairyPersonality.Idle.RIDE), "she rides the sheep");
            h.runAfterDelay(48, () -> {
                h.assertTrue(f.position().subtract(sheep.position()).horizontalDistance() < 0.5 && Math.abs(f.getY() - sheep.getY() - sheep.getBbHeight()) < 0.8, "on its back: " + f.position() + " sheep " + sheep.position());
                f.stop(p);
                h.assertTrue(!f.isPlaying(), "the stop key ends it");
                finishMobs(h, p, sheep);
            });
        };
        h.runAfterDelay(2, start[0]);
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void aPlaydateWithAWildFairy(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        var w = wild(h, new BlockPos(11, 1, 8));
        h.runAfterDelay(2, () -> {
            FairyEntity f = FairyManager.get(p);
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyPersonality.playdate(h.getLevel(), f, h.getLevel().getGameTime(), e -> false), "a playdate starts");
            h.assertTrue(f.isPlaying() && w.isPlaying(), "both dance");
            h.assertTrue(!cubicdreams.fairycompanion.entity.FairyPersonality.playdate(h.getLevel(), f, h.getLevel().getGameTime(), e -> false), "not again right away");
            w.discard();
            done(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 500)
    public static void aFairyVisitsTheHouseAndComesOutSparkling(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        BlockPos at = new BlockPos(5, 0, 8);
        h.setBlock(at, cubicdreams.fairycompanion.block.FairyBlocks.FAIRY_HOUSE.get());
        ((cubicdreams.fairycompanion.block.FairyHouseBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(at))).setOwner(p.getUUID());
        cubicdreams.fairycompanion.entity.FairyHouse.placed(p, h.getLevel(), h.absolutePos(at));
        boolean[] inside = {false};
        float[] before = {0};
        h.runAfterDelay(2, () -> {
            setSparkle(p, 10);
            before[0] = fairy(p).currentSparkle();
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyPersonality.visitHouse(p, FairyManager.get(p), fairy(p)), "she flies over");
        });
        h.onEachTick(() -> { var f = FairyManager.get(p); if (f != null && f.isInvisible()) inside[0] = true; });
        h.runAfterDelay(480, () -> {
            h.assertTrue(inside[0], "she popped inside for a while");
            h.assertTrue(!FairyManager.get(p).isInvisible() && fairy(p).currentSparkle() > before[0] + 1, "and came out with more sparkle: " + fairy(p).currentSparkle());
            h.setBlock(at, Blocks.AIR);
            done(h, p);
        });
    }

    /** 0.24.0: a fairy house draws a wild fairy over; she circles it and slips inside now and then. */
    @GameTest(template = ARENA, timeoutTicks = 900)
    public static void aFairyHouseDrawsWildFairies(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 14, 0, 14);
        BlockPos at = new BlockPos(3, 0, 8);
        h.setBlock(at, cubicdreams.fairycompanion.block.FairyBlocks.FAIRY_HOUSE.get());
        ((cubicdreams.fairycompanion.block.FairyHouseBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(at))).setOwner(p.getUUID());
        cubicdreams.fairycompanion.entity.FairyHouse.placed(p, h.getLevel(), h.absolutePos(at));
        var wild = h.spawn(FairyCompanion.WILD_FAIRY.get(), new BlockPos(13, 2, 8));
        boolean[] near = {false};
        h.onEachTick(() -> {
            if (near[0]) return;
            if (wild.isInvisible() || wild.position().distanceToSqr(Vec3.atCenterOf(h.absolutePos(at))) < 4 * 4) {
                near[0] = true;
                wild.discard();
                h.setBlock(at, Blocks.AIR);
                cubicdreams.fairycompanion.entity.FairyHouse.removed(h.getLevel(), p.getUUID(), h.absolutePos(at));
                done(h, p);
            }
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 60)
    public static void bedtimeTheySleepWhenYouSleep(GameTestHelper h) {

        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        h.runAfterDelay(2, () -> {
            p.startSleeping(p.blockPosition());
            cubicdreams.fairycompanion.entity.FairyPersonality.bedtime(p);
            h.assertTrue(FairyManager.get(p).isPlaying(), "she settles down for the night");
            p.stopSleeping();
        });
        h.runAfterDelay(8, () -> {
            h.assertTrue(!FairyManager.get(p).isPlaying(), "you wake up, she comes back");
            done(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void aGrumpyFairyPokesYouAwake(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        h.runAfterDelay(2, () -> {
            FairyManager.updateLeader(p, q -> q.withHappiness(10));
            boolean woke = false;
            for (int i = 0; i < 40 && !woke; i++) {
                p.startSleeping(p.blockPosition());
                woke = cubicdreams.fairycompanion.entity.FairyTraining.pokeAwake(p, FairyManager.get(p));
            }
            h.assertTrue(woke && !p.isSleeping(), "an unhappy fairy pokes you awake");
            p.startSleeping(p.blockPosition());
            h.assertTrue(!cubicdreams.fairycompanion.entity.FairyTraining.pokeAwake(p, FairyManager.get(p)), "not twice in a row");
            p.stopSleeping();
            FairyManager.updateLeader(p, q -> q.withHappiness(90));
            done(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 260)
    public static void pranksBlowOutACandleAndPressAButton(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        markHome(p);
        BlockPos candle = new BlockPos(10, 0, 8), button = new BlockPos(8, 1, 6);
        h.setBlock(candle, Blocks.CANDLE.defaultBlockState().setValue(net.minecraft.world.level.block.CandleBlock.LIT, true));
        h.setBlock(new BlockPos(8, 1, 5), Blocks.STONE);
        h.setBlock(button, Blocks.STONE_BUTTON.defaultBlockState().setValue(net.minecraft.world.level.block.ButtonBlock.FACING, Direction.SOUTH));
        boolean[] pressed = {false};
        h.onEachTick(() -> { if (h.getBlockState(button).getBlock() instanceof net.minecraft.world.level.block.ButtonBlock && h.getBlockState(button).getValue(net.minecraft.world.level.block.ButtonBlock.POWERED)) pressed[0] = true; });
        h.runAfterDelay(2, () -> h.assertTrue(cubicdreams.fairycompanion.entity.FairyTraining.prank(p, FairyManager.get(p), cubicdreams.fairycompanion.entity.FairyTraining.Prank.BUTTON)
                == cubicdreams.fairycompanion.entity.FairyTraining.Prank.BUTTON, "she can't resist the button"));
        h.runAfterDelay(80, () -> {
            h.assertTrue(pressed[0], "the button was pressed");
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyTraining.prank(p, FairyManager.get(p), cubicdreams.fairycompanion.entity.FairyTraining.Prank.CANDLE)
                    == cubicdreams.fairycompanion.entity.FairyTraining.Prank.CANDLE, "she sets off for the candle");
        });
        h.runAfterDelay(160, () -> {
            h.assertTrue(!h.getBlockState(candle).getValue(net.minecraft.world.level.block.CandleBlock.LIT), "blown out");
            for (FairyEntity e : FairyManager.all(p)) e.stop(p);
            cubicdreams.fairycompanion.entity.FairyTraining.stop(p);
            h.assertTrue(h.getBlockState(candle).getValue(net.minecraft.world.level.block.CandleBlock.LIT), "caught: lit again at once");
            done(h, p);
        });
    }

    // ------------------------------------------------------------------ 0.20.0: mod links

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void waypointsListPlacesTheGraveAndTheLastFind(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        h.runAfterDelay(2, () -> {
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyPlaces.mark(p, "home") == null, "marked");
            cubicdreams.fairycompanion.entity.FairyWaypoints.found(p, net.minecraft.core.GlobalPos.of(h.getLevel().dimension(), p.blockPosition().offset(500, 0, 0)), net.minecraft.network.chat.Component.literal("Village"));
            var e = cubicdreams.fairycompanion.entity.FairyWaypoints.entries(p);
            h.assertTrue(e.size() == 2 && e.get(0).kind().equals("place") && e.get(0).name().getString().equals("home")
                    && e.get(1).kind().equals("find"), "a place and the last find: " + e);
            cubicdreams.fairycompanion.entity.FairyGrave.died(p, h.getLevel().damageSources().generic());
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyWaypoints.entries(p).stream().anyMatch(x -> x.kind().equals("grave")), "the grave-watch spot while they guard it");
            cubicdreams.fairycompanion.entity.FairyGrave.end(p, false);
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyWaypoints.entries(p).stream().noneMatch(x -> x.kind().equals("grave")), "and gone after");
            cubicdreams.fairycompanion.entity.FairyWaypoints.forget(p);
            done(h, p);
        });
    }

    /** Stage 7: every key the code builds from a name exists in the language file the server loads. */
    @GameTest(template = ARENA, timeoutTicks = 20)
    public static void languageFileHasEveryBuiltKey(GameTestHelper h) {
        var lang = net.minecraft.locale.Language.getInstance();
        java.util.List<String> keys = new java.util.ArrayList<>();
        for (var b : cubicdreams.fairycompanion.data.FairyTree.Branch.values()) {
            keys.add("branch.cubicdreams_fairy_companion." + b.key());
            for (int t = 1; t <= cubicdreams.fairycompanion.data.FairyTree.TIERS; t++) { keys.add("node.cubicdreams_fairy_companion." + b.key() + "." + t); keys.add("node.cubicdreams_fairy_companion." + b.key() + "." + t + ".desc"); }
        }
        for (var a : cubicdreams.fairycompanion.data.FairyTree.Ability.values()) keys.add("ability.cubicdreams_fairy_companion." + a.key());
        for (var t : cubicdreams.fairycompanion.data.FairyProfile.Trait.values()) { keys.add("trait.cubicdreams_fairy_companion." + t.key()); keys.add("trait.cubicdreams_fairy_companion." + t.key() + ".desc"); }
        for (var st : cubicdreams.fairycompanion.data.FairyProfile.Style.values()) { keys.add("style.cubicdreams_fairy_companion." + st.key()); keys.add("style.cubicdreams_fairy_companion." + st.key() + ".desc"); }
        for (var w : cubicdreams.fairycompanion.entity.FairyCombat.Wild.values()) keys.add("message.cubicdreams_fairy_companion.wild." + w.name().toLowerCase(java.util.Locale.ROOT));
        for (String g : cubicdreams.fairycompanion.entity.FairyExplorer.GROUPS.keySet()) keys.add("screen.cubicdreams_fairy_companion.group." + g);
        for (var m : cubicdreams.fairycompanion.ClientConfig.Sounds.values()) keys.add("screen.cubicdreams_fairy_companion.sounds." + m.name().toLowerCase(java.util.Locale.ROOT)); // 0.41.1
        for (String d : new String[]{"above", "below", "ahead", "behind", "left", "right", "near"}) keys.add("message.cubicdreams_fairy_companion.dir." + d);
        for (var hue : cubicdreams.fairycompanion.data.FairyColors.HUES) for (var sw : hue) keys.add("color.cubicdreams_fairy_companion." + sw.id());
        keys.add("color.cubicdreams_fairy_companion.white"); keys.add("color.cubicdreams_fairy_companion.black");
        for (var g : cubicdreams.fairycompanion.entity.FairyWishes.Group.values()) { keys.add("wish.cubicdreams_fairy_companion.group." + g.key()); keys.add("wish.cubicdreams_fairy_companion.ask." + g.key()); }
        for (String k : cubicdreams.fairycompanion.entity.WildFairyEntity.VOICE) for (int i = 0; i < cubicdreams.fairycompanion.entity.WildFairyEntity.LINES; i++) keys.add("message.cubicdreams_fairy_companion." + k + "." + i);

        for (var m : cubicdreams.fairycompanion.effect.FairyEffects.MARKS.values()) keys.add(m.get().getDescriptionId());

        for (int i = 0; i < 6; i++) keys.add("message.cubicdreams_fairy_companion.reunion." + i);
        for (int i = 0; i < 2; i++) keys.add("message.cubicdreams_fairy_companion.fetch_refused." + i);
        for (int i = 0; i < 3; i++) keys.add("message.cubicdreams_fairy_companion.fetch_back.lost." + i);
        for (int i = 1; i <= 4; i++) keys.add("message.cubicdreams_fairy_companion.fetch_back." + i);
        for (String k : new String[]{"treasure", "fetch"}) keys.add("message.cubicdreams_fairy_companion.trip_off." + k);
        for (String k : new String[]{"ability_off", "ability_on", "color", "dismiss", "fetch_off", "fetch_on", "forgot", "guide_stop", "ignore", "ignored",
                "ignored_none", "light_off", "light_on", "name", "name_cleared", "no_marks", "points_added", "summon", "unignore", "unmarked"})
            keys.add("commands.cubicdreams_fairy_companion." + k);
        // 0.30.0: likes, special dates, diary
        for (String k : cubicdreams.fairycompanion.entity.FairyBond.PLACES.keySet()) keys.add("like.cubicdreams_fairy_companion.place." + k);
        for (String k : cubicdreams.fairycompanion.entity.FairyBond.TIMES) keys.add("like.cubicdreams_fairy_companion.time." + k);
        for (String k : new String[]{"newyear", "halloween", "midwinter", "anniversary"}) keys.add("date.cubicdreams_fairy_companion." + k);
        for (String k : cubicdreams.fairycompanion.entity.FairyDiary.KINDS) keys.add("diary.cubicdreams_fairy_companion." + k);
        // 0.29.0: a message may have several wordings (key.0 ...), or calm and urgent ones (key.calm.0 ...)
        java.util.List<String> missing = keys.stream().filter(k -> !lang.has(k) && !lang.has(k + ".0") && !lang.has(k + ".calm.0") && !lang.has(k + ".urgent.0")).toList();
        h.assertTrue(missing.isEmpty(), "missing language keys: " + missing);
        h.succeed();
    }

    /** 0.22.0: mushroom rings get podzol under each mushroom, so they live in daylight; no piece is left that would pop off. */
    @GameTest(template = ARENA, timeoutTicks = 20)
    public static void mushroomCircleSurvivesDaylight(GameTestHelper h) {
        clearArena(h);
        for (BlockPos q : BlockPos.betweenClosed(new BlockPos(1, -1, 1), new BlockPos(15, -1, 15))) h.setBlock(q, Blocks.GRASS_BLOCK);
        var reg = h.getLevel().registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.CONFIGURED_FEATURE);
        BlockPos c = h.absolutePos(new BlockPos(8, 0, 8));
        cubicdreams.fairycompanion.block.FairyCircleFeature.spacingOff = true; // circles only spawn in their region chunk in real worlds (0.32.1)
        reg.get(FairyCompanion.id("fairy_circle_mushroom")).place(h.getLevel(), h.getLevel().getChunkSource().getGenerator(), h.getLevel().random, c);
        cubicdreams.fairycompanion.block.FairyCircleFeature.spacingOff = false;
        int ring = 0, bad = 0;
        for (BlockPos q : BlockPos.betweenClosed(c.offset(-5, 0, -5), c.offset(5, 0, 5))) {
            var st = h.getLevel().getBlockState(q);
            if (!(st.getBlock() instanceof net.minecraft.world.level.block.MushroomBlock)) continue;
            ring++;
            if (!h.getLevel().getBlockState(q.below()).is(Blocks.PODZOL) || !st.canSurvive(h.getLevel(), q)) bad++;
        }
        for (BlockPos q : BlockPos.betweenClosed(new BlockPos(1, -1, 1), new BlockPos(15, -1, 15))) h.setBlock(q, Blocks.STONE);
        clearArena(h);
        h.assertTrue(ring >= 12, "a full ring of mushrooms: " + ring);
        h.assertTrue(bad == 0, "every mushroom on podzol and able to live there: " + bad + " not");
        h.succeed();
    }

    /** 0.22.0, 0.35.0 (more): a natural circle already has a crowd the first time a player comes near; its sanctuary notices the player. */
    @GameTest(template = ARENA, timeoutTicks = 30)
    public static void naturalCircleStartsWithACrowd(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 9, 0, 8);
        BlockPos at = new BlockPos(8, 0, 8);
        h.setBlock(at, cubicdreams.fairycompanion.block.FairyBlocks.HEART_STONE.get());
        var be = (cubicdreams.fairycompanion.block.HeartStoneBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(at));
        be.setNatural(true);
        be.runOnce(h.getLevel());
        int first = be.residents();
        be.runOnce(h.getLevel());
        int second = be.residents();
        boolean in = be.isInside(p);
        double r = be.radius();
        for (var w : h.getLevel().getEntitiesOfClass(cubicdreams.fairycompanion.entity.WildFairyEntity.class, new net.minecraft.world.phys.AABB(h.absolutePos(at)).inflate(8), wf -> wf.getFriend() == null)) w.discard(); // 0.27.0: not one another test is taming
        clearArena(h);
        int max = cubicdreams.fairycompanion.block.HeartStoneBlockEntity.maxNatural();
        h.assertTrue(first >= max / 2 && first <= max / 2 + max / 6 + 1, "0.38.0: half the crowd to two thirds at once (plus the usual newcomer): " + first);
        h.assertTrue(second <= first + 1, "the crowd only comes once: " + first + " then " + second);
        h.assertTrue(in, "the player beside the stone is inside the sanctuary");
        h.assertTrue(r <= cubicdreams.fairycompanion.block.HeartStoneBlockEntity.MAX_RADIUS && r == Math.min(second, cubicdreams.fairycompanion.block.HeartStoneBlockEntity.MAX_RADIUS), "0.38.0: the sanctuary is as wide as its crowd: " + r);
        done(h, p);
    }

    /** 0.22.0: fairies are communal: a natural spawn brings a group along. */
    @GameTest(template = ARENA, timeoutTicks = 20)
    public static void wildFairiesSpawnInGroups(GameTestHelper h) {
        clearArena(h);
        Config.WILD_ALONE_CHANCE.set(0.0);
        int gMin = Config.WILD_GROUP_MIN.get(), gMax = Config.WILD_GROUP_MAX.get(); // a saved config may still hold 2 to 5
        Config.WILD_GROUP_MIN.set(1);
        Config.WILD_GROUP_MAX.set(2);
        var w = FairyCompanion.WILD_FAIRY.get().create(h.getLevel());
        BlockPos at = h.absolutePos(new BlockPos(8, 3, 8));
        w.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        w.finalizeSpawn(h.getLevel(), h.getLevel().getCurrentDifficultyAt(at), net.minecraft.world.entity.MobSpawnType.NATURAL, null);
        h.getLevel().addFreshEntity(w);
        var all = h.getLevel().getEntitiesOfClass(cubicdreams.fairycompanion.entity.WildFairyEntity.class, new net.minecraft.world.phys.AABB(at).inflate(6));
        int n = all.size();
        all.forEach(net.minecraft.world.entity.Entity::discard);
        Config.WILD_ALONE_CHANCE.set(0.15);
        Config.WILD_GROUP_MIN.set(gMin);
        Config.WILD_GROUP_MAX.set(gMax);
        h.assertTrue(Config.WILD_GROUP_MIN.getDefault() == 1 && Config.WILD_GROUP_MAX.getDefault() == 2, "0.38.0: defaults 1 to 2");
        h.assertTrue(n >= 1 && n <= 2, "0.38.0: strays come 1 or 2 at a time: " + n);
        h.succeed();
    }

    /** 0.36.0 (less bland colours): wild fairies take their colour from the fairy menu's 30, in more than one shade. */
    @GameTest(template = ARENA, timeoutTicks = 20)
    public static void wildFairyColoursAreVaried(GameTestHelper h) {
        var l = h.getLevel();
        java.util.Set<Integer> menu = new java.util.HashSet<>();
        for (var hue : cubicdreams.fairycompanion.data.FairyColors.HUES) for (var sw : hue) menu.add(sw.rgb());
        java.util.Set<Integer> seen = new java.util.HashSet<>();
        BlockPos at = h.absolutePos(new BlockPos(8, 3, 8));
        for (int i = 0; i < 40; i++) {
            var w = FairyCompanion.WILD_FAIRY.get().create(l);
            w.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
            w.finalizeSpawn(l, l.getCurrentDifficultyAt(at), net.minecraft.world.entity.MobSpawnType.MOB_SUMMONED, null);
            h.assertTrue(menu.contains(w.getColor()), "a menu colour: " + Integer.toHexString(w.getColor()));
            seen.add(w.getColor());
            w.discard();
        }
        h.assertTrue(seen.size() >= 4, "forty fairies in one spot aren't all alike: " + seen.size() + " colours");
        h.succeed();
    }

    /** 0.24.0: Combat 1 pokes a monster after you for free, a little, and never below a quarter of its health. */
    @GameTest(template = ARENA, timeoutTicks = 100)
    public static void pokesAreFreeAndNeverKill(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        teach(p, FairyTree.Branch.COMBAT, 1);
        summon(p);
        var z = hunter(h, new BlockPos(6, 0, 8), p);
        p.setLastHurtByMob(z);
        float before = fairy(p).currentSparkle();
        var f0 = FairyManager.get(p);
        // 0.26.2: she appears up to about 2 blocks from your eyes, so she could start just beyond poking reach (4 blocks); in a
        // real fight she flies over first. Start her beside the zombie so the test doesn't depend on where she popped up.
        if (f0 != null) f0.moveTo(z.getX() + 1, z.getY() + 1.5, z.getZ(), 0, 0);
        String why = "fairy " + (f0 == null ? "none" : String.format("%.1f blocks from it, state %s, stopped %s", Math.sqrt(f0.distanceToSqr(z)), f0.getState(), f0.isStopped()))
                + ", target " + (z.getTarget() == p) + ", difficulty " + h.getLevel().getDifficulty() + ", combat " + Config.COMBAT.get()
                + ", pester " + p.getData(FairyCompanion.FAIRY_DATA).has(FairyTree.Ability.PESTER) + ", invulnerable " + z.invulnerableTime;
        cubicdreams.fairycompanion.entity.FairyCombat.check(p);
        h.assertTrue(z.getHealth() < z.getMaxHealth(), "a poke hurts the zombie a little: " + z.getHealth() + " (" + why + ")");
        h.assertTrue(fairy(p).currentSparkle() >= before, "pokes are free");
        z.setHealth(z.getMaxHealth() * 0.25F + 0.2F);
        z.invulnerableTime = 0;
        cubicdreams.fairycompanion.entity.FairyCombat.forget(p); // the poke wait starts over
        cubicdreams.fairycompanion.entity.FairyCombat.check(p);
        // 2.0.2: another mod may add to the hit (in the ATM10 pack this last 0.2 was once 0.3, most likely an Apothic critical hit), so allow that much
        h.assertTrue(z.getHealth() >= z.getMaxHealth() * 0.25F - 0.2F, "never well below a quarter: " + z.getHealth());
        z.discard();
        done(h, p);

    }

    /** 0.24.0: the lava warning outlines the whole pool, and warnings say where: ahead, behind, left, right. */
    @GameTest(template = ARENA, timeoutTicks = 20)
    public static void hazardsOutlineThePoolAndSayWhere(GameTestHelper h) {
        clearArena(h);
        for (int x = 3; x <= 5; x++) for (int z = 3; z <= 5; z++) h.setBlock(new BlockPos(x, 0, z), Blocks.LAVA);
        var pool = cubicdreams.fairycompanion.entity.FairyManager.lavaPool(h.getLevel(), h.absolutePos(new BlockPos(4, 0, 4)), 16);
        for (int x = 3; x <= 5; x++) for (int z = 3; z <= 5; z++) h.setBlock(new BlockPos(x, 0, z), Blocks.AIR);
        h.assertTrue(pool.size() == 9, "the whole 3x3 pool: " + pool.size());
        ServerPlayer p = player(h, 8, 0, 8);
        p.setYRot(0); p.setXRot(0); p.setYHeadRot(0); // facing south (+z)
        var eye = p.getEyePosition();
        java.util.function.Function<net.minecraft.world.phys.Vec3, String> say = v -> cubicdreams.fairycompanion.entity.FairyTrails.where(p, eye.add(v)).getString();
        h.assertTrue(say.apply(new net.minecraft.world.phys.Vec3(0, 0, 5)).equals("ahead"), "ahead: " + say.apply(new net.minecraft.world.phys.Vec3(0, 0, 5)));
        h.assertTrue(say.apply(new net.minecraft.world.phys.Vec3(0, 0, -5)).equals("behind you"), "behind");
        h.assertTrue(say.apply(new net.minecraft.world.phys.Vec3(-5, 0, 0)).equals("to your right"), "west is right when facing south: " + say.apply(new net.minecraft.world.phys.Vec3(-5, 0, 0)));
        h.assertTrue(say.apply(new net.minecraft.world.phys.Vec3(5, 0, 0)).equals("to your left"), "east is left");
        h.assertTrue(say.apply(new net.minecraft.world.phys.Vec3(0, -6, 1)).equals("below you"), "below");
        done(h, p);
    }

    /** 0.24.0: in the dark her own glow no longer hides the darkness; lights go 6 to 10 blocks out, beyond her glow. */
    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void lightsInTheDarkFindSpotsBeyondHerGlow(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        BlockPos glow = h.absolutePos(new BlockPos(8, 2, 8));
        var spots = cubicdreams.fairycompanion.entity.FairyGuard.lightSpots(p, glow);
        h.assertTrue(!spots.isEmpty(), "somewhere in the dark arena to put a light");
        for (BlockPos q : spots) {
            double d = Math.sqrt(q.distSqr(p.blockPosition()));
            h.assertTrue(d >= 6 && d <= 10, "6 to 10 blocks out: " + d);
            h.assertTrue(q.distManhattan(glow) >= Config.LIGHT_LEVEL.get() - 4, "beyond her glow");
        }
        done(h, p);
    }

    /** 0.28.0: a saved fairy being befriended keeps her round, list and love; a fairy from before 0.28.0 gets a list. */
    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void befriendingIsSavedWithHer(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        var wild = h.spawn(FairyCompanion.WILD_FAIRY.get(), new BlockPos(10, 2, 8));
        wild.befriendBy(p);
        wild.setRound(cubicdreams.fairycompanion.entity.FairyWishes.Group.SHINY, java.util.List.of("minecraft:diamond", "minecraft:emerald"), "minecraft:diamond");
        var t = new net.minecraft.nbt.CompoundTag();
        wild.addAdditionalSaveData(t);
        var f = h.spawn(FairyCompanion.WILD_FAIRY.get(), new BlockPos(7, 2, 8));
        f.readAdditionalSaveData(t);
        h.assertTrue(f.getFriend() != null && f.getGroup() == cubicdreams.fairycompanion.entity.FairyWishes.Group.SHINY && f.getWishList().equals(java.util.List.of("minecraft:diamond", "minecraft:emerald"))
                && f.getLove().equals("minecraft:diamond"), "kept: " + f.getGroup() + " " + f.getWishList() + " " + f.getLove());
        var old = new net.minecraft.nbt.CompoundTag();
        old.putUUID("Friend", p.getUUID());
        old.putInt("Wishes", 3);
        old.putString("Group", "soft");
        old.putString("Love", "minecraft:white_wool");
        var g = h.spawn(FairyCompanion.WILD_FAIRY.get(), new BlockPos(5, 2, 8));
        g.readAdditionalSaveData(old);
        h.assertTrue(g.getGroup() != null && g.getWishList().size() == 5, "a 0.27 fairy: this round gets a list of five: " + g.getWishList());
        wild.discard(); f.discard(); g.discard();
        done(h, p);
    }

    /** 0.28.0: each round has its own clock (wild.roundMinutes); when it runs out she gives up and flies off. */
    @GameTest(template = ARENA, timeoutTicks = 100)
    public static void aRoundRunsOutOfTime(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        Config.WILD_ROUND_MINUTES.set(5);
        var wild = h.spawn(FairyCompanion.WILD_FAIRY.get(), new BlockPos(10, 2, 8));
        wild.setTrait(cubicdreams.fairycompanion.data.FairyProfile.Trait.DILIGENT); // 0.31.0: a Bold fairy's round is longer
        wild.befriendBy(p);
        var t = new net.minecraft.nbt.CompoundTag();
        wild.addAdditionalSaveData(t);
        t.putInt("OutTicks", 5 * 1200 - 5);
        wild.readAdditionalSaveData(t);
        h.runAfterDelay(20, () -> {
            h.assertTrue(wild.getFriend() == null && wild.getWish().isEmpty(), "she stopped wishing");
            h.assertTrue(wild.isLeaving() || wild.isRemoved(), "and flies off");
            if (!wild.isRemoved()) wild.discard();
            done(h, p);
        });
    }

    private static ItemStack jar(GameTestHelper h, long ageTicks) {
        ItemStack j = new ItemStack(FairyCompanion.FAIRY_JAR.get());
        cubicdreams.fairycompanion.item.FairyJarItem.setCaught(j, h.getLevel().getGameTime() - ageTicks);
        return j;
    }

    /** 0.38.0 (review): a jarred fairy is never befriended: let her out and she just flies off. */
    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void jarNeverBefriends(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        cubicdreams.fairycompanion.entity.FairyShun.clear(p);
        Config.JAR_MINUTES.set(15);
        p.setShiftKeyDown(true);
        p.setItemInHand(MAIN, jar(h, 200));
        p.getMainHandItem().use(h.getLevel(), p, MAIN);
        var fresh = h.getLevel().getEntitiesOfClass(cubicdreams.fairycompanion.entity.WildFairyEntity.class, p.getBoundingBox().inflate(4));
        h.assertTrue(fresh.size() == 1 && fresh.get(0).getFriend() == null && fresh.get(0).isLeaving(), "10 s in: she still just flies off");
        fresh.get(0).discard();
        p.setShiftKeyDown(false);
        done(h, p);
    }

    /** 0.38.0 (review): the jar heals half your max health, harmful effects and fire too, not hunger; she flies off happy. */
    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void jarHealsHalf(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        Config.JAR_MINUTES.set(15);
        p.setShiftKeyDown(false);
        p.setHealth(3);
        p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.POISON, 400));
        p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.DIG_SLOWDOWN, 400));
        p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.MOVEMENT_SPEED, 400));
        p.igniteForSeconds(5);
        p.getFoodData().setFoodLevel(6);
        p.setItemInHand(MAIN, jar(h, 6000));
        p.setItemInHand(MAIN, p.getMainHandItem().use(h.getLevel(), p, MAIN).getObject());
        h.assertTrue(Math.abs(p.getHealth() - (3 + p.getMaxHealth() * 0.5F)) < 0.01F && !p.hasEffect(net.minecraft.world.effect.MobEffects.POISON)
                && !p.hasEffect(net.minecraft.world.effect.MobEffects.DIG_SLOWDOWN) && !p.isOnFire(), "half health back, poison, fatigue and fire gone: " + p.getHealth());
        h.assertTrue(p.hasEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SPEED) && p.getFoodData().getFoodLevel() == 6, "good effects and hunger stay");
        h.assertTrue(p.getMainHandItem().is(Items.GLASS_BOTTLE), "the empty bottle back");
        h.getLevel().getEntitiesOfClass(cubicdreams.fairycompanion.entity.WildFairyEntity.class, p.getBoundingBox().inflate(4)).forEach(net.minecraft.world.entity.Entity::discard);
        p.removeAllEffects();
        done(h, p);
    }

    /** 0.28.0: after jarMinutes she pops out by herself; the tooltip counts down; a warning a minute before. */
    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void jarRunsOutAndSheEscapes(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        Config.JAR_MINUTES.set(15);
        p.getInventory().clearContent();
        ItemStack soon = jar(h, 15 * 1200 - 1100);
        var tip = new java.util.ArrayList<net.minecraft.network.chat.Component>();
        soon.getItem().appendHoverText(soon, net.minecraft.world.item.Item.TooltipContext.of(h.getLevel()), tip, net.minecraft.world.item.TooltipFlag.NORMAL);
        h.assertTrue(tip.stream().anyMatch(c -> c.getString().contains("restless") && c.getString().contains("0:55")), "tooltip counts down: " + tip);
        p.getInventory().add(soon);
        ItemStack old = jar(h, 15 * 1200 + 5);
        p.getInventory().add(old);
        float before = p.getHealth();
        p.getInventory().tick();
        h.runAfterDelay(3, () -> {
            h.assertTrue(p.getInventory().countItem(FairyCompanion.FAIRY_JAR.get()) == 1, "the old one escaped, the other is still in: " + p.getInventory().countItem(FairyCompanion.FAIRY_JAR.get()));
            h.assertTrue(p.getInventory().countItem(Items.GLASS_BOTTLE) == 1, "an empty bottle left");
            var w = h.getLevel().getEntitiesOfClass(cubicdreams.fairycompanion.entity.WildFairyEntity.class, p.getBoundingBox().inflate(4));
            h.assertTrue(w.size() == 1 && w.get(0).isLeaving(), "she pops out and flies off");
            w.forEach(net.minecraft.world.entity.Entity::discard);
            p.getInventory().clearContent();
            p.setHealth(p.getMaxHealth());
            done(h, p);
        });
    }

    /** 0.23.0: with a farm helper out, half the saplings are left a while for planting and the other half brought at once. */
    @GameTest(template = ARENA, timeoutTicks = 360)
    public static void fetchLeavesSaplingsForThePlanter(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        teach(p, FairyTree.Branch.COMPANION, 3);
        var sap = new net.minecraft.world.entity.item.ItemEntity(h.getLevel(), h.absolutePos(new BlockPos(3, 0, 8)).getX() + 0.5,
                h.absolutePos(new BlockPos(3, 0, 8)).getY(), h.absolutePos(new BlockPos(3, 0, 8)).getZ() + 0.5, new ItemStack(Items.OAK_SAPLING));
        sap.setDeltaMovement(0, 0, 0);
        sap.setUUID(new UUID(0x5A, 0x10)); // even: this one is left for planting
        h.getLevel().addFreshEntity(sap);
        var brought = new net.minecraft.world.entity.item.ItemEntity(h.getLevel(), sap.getX(), sap.getY(), sap.getZ() + 4, new ItemStack(Items.BIRCH_SAPLING));
        brought.setDeltaMovement(0, 0, 0);
        brought.setUUID(new UUID(0x5A, 0x11)); // odd: this one is brought to you
        h.getLevel().addFreshEntity(brought);
        h.assertTrue(FairyEntity.leftForPlanting(sap) && !FairyEntity.leftForPlanting(brought), "one of each");
        h.runAfterDelay(30, () -> {
            var f = FairyManager.get(p).findFetchable(p);
            h.assertTrue(sap.isAlive() && f != sap, "a fresh sapling on the planting side is left for planting");
            h.assertTrue(!brought.isAlive() || f == brought, "the other one is brought right away");
        });
        h.runAfterDelay(FairyEntity.SAPLING_WAIT - 20, () -> h.assertTrue(sap.isAlive(), "still left alone just before the wait is over"));
        h.runAfterDelay(FairyEntity.SAPLING_WAIT + 30, () -> {
            boolean taken = !sap.isAlive() || FairyManager.get(p).findFetchable(p) == sap;
            sap.discard();
            brought.discard();
            h.assertTrue(taken, "after a while she brings it if nobody planted it");
            done(h, p);
        });
    }

    // ------------------------------------------------------------------ 0.29.0: voice and sound

    private static final String[] TRAITS = {"cheeky", "shy", "bold", "dreamy", "diligent"};
    private static final String MSG = "message.cubicdreams_fairy_companion.";

    static java.util.List<String> said(ServerPlayer p) { return cubicdreams.fairycompanion.entity.FairyChatter.shown(p); }
    static String lastSaid(ServerPlayer p) { var l = said(p); return l.isEmpty() ? "" : l.get(l.size() - 1); }

    /** V1/V3: every narrated message has 3 wordings; every warning a calm and an urgent set, shared and per trait; greetings per trait. */
    @GameTest(template = ARENA, timeoutTicks = 20)
    public static void everyMessageHasThreeWordingsAndTraitVoices(GameTestHelper h) {
        var lang = net.minecraft.locale.Language.getInstance();
        java.util.List<String> missing = new java.util.ArrayList<>();
        for (String k : new String[]{"stay", "follow", "returned", "senses", "guide_arrived", "dark_spots", "all_lit", "revived", "recovered", "new_point",
                "stopped", "fizzled", "lured", "wild.glamour", "wild.whisk", "wild.swarm", "wild.bramble", "prank.door", "prank.door_shut", "prank.rummage",
                "prank.toss", "prank.nibble", "prank.poke", "prank.candle", "prank.tickle", "prank.bell", "prank.note", "prank.cookie", "prank.cookie_caught",
                "prank.button", "prank.button_resist", "prank.wake", "featherfall", "snack", "air_bubble", "safe_haven", "find_tired", "find_fizzled",
                "find_none", "treat_tired", "befriended_first", "befriended_more", "gift", "respawn_joy", "respawn_joy_guide", "dewdrop", "balm",
                "balm_other", "ward", "ward_hearts", "heartsong", "forethought_fire", "forethought_water", "forethought_drop", "forethought_dark",
                "focus_on", "focus_forced", "focus_off", "focus_tired", "focus_very_tired", "passed_out", "hiding", "coaxed_out", "helping_enchant",
                "ring", "ring_no_ground", "sight", "arch.defeated", "arch.flee", "arch.setback", "arch.stage.wary", "arch.stage.brave", "arch.stage.seasoned", "circle_broken", "house_placed", "grave_watch", "grave_watch_far",
                "trip_unhappy", "trip_off.treasure", "trip_off.fetch", "treasure_back", "treasure_back_big", "caught", "sanctuary_in", "sanctuary_out",
                "fetch_refused", "prank.shuffle", "prank.chest", "prank.chest_undo", "prank.pot", "prank.seek", "prank.seek_found", "prank.seek_timeout",
                "prank.seek_giveup", "prank.seek_danger", "prank.copycat", "prank.copycat_end", "prank.dye", "milestone", "diary_copied", "diary_no_book", "diary_empty"})
            for (int i = 0; i < 3; i++) if (!lang.has(MSG + k + "." + i)) missing.add(k + "." + i);
        for (String k : new String[]{"warn_durability", "warn_hunger", "warn_lava", "warn_drop", "warn_explosive", "warn_monster_behind",
                "warn_monster_hidden", "warn_creeper", "warn_health", "arch.sensed"})
            for (String u : new String[]{"calm", "urgent"}) {
                if (k.equals("warn_creeper") && u.equals("calm")) continue; // a hissing creeper is always urgent
                for (int i = 0; i < 3; i++) {
                    if (!lang.has(MSG + k + "." + u + "." + i)) missing.add(k + "." + u + "." + i);
                    for (String t : TRAITS) if (!lang.has(MSG + k + "." + u + "." + t + "." + i)) missing.add(k + "." + u + "." + t + "." + i);
                }
            }
        for (String u : new String[]{"calm", "urgent"}) for (int i = 0; i < 3; i++) if (!lang.has(MSG + "house_guard." + u + "." + i)) missing.add("house_guard." + u + "." + i);
        for (String k : new String[]{"returned", "follow", "stopped", "guide_arrived", "all_lit", "arch.defeated", "respawn_joy", "respawn_joy_guide",
                "reunion", "recovered", "focus_tired", "focus_very_tired", "coaxed_out", "gift", "fetch_refused"})
            for (String t : TRAITS) for (int i = 0; i < 3; i++) if (!lang.has(MSG + k + "." + t + "." + i)) missing.add(k + "." + t + "." + i);
        for (String k : new String[]{"warn_lava", "warn_monster_behind", "stay", "gift"}) if (lang.has(MSG + k)) missing.add("old single wording still there: " + k);
        h.assertTrue(missing.isEmpty(), "missing wordings: " + missing);
        h.succeed();
    }

    /** V1/V3: the voice picks one of the wordings; her trait's wording about two times in three; a key without wordings stays as it is. */
    @GameTest(template = ARENA, timeoutTicks = 20)
    public static void voicePicksWordingsAndTraitVoices(GameTestHelper h) {
        var V = cubicdreams.fairycompanion.entity.FairyVoice.class;
        int trait = 0, shared = 0;
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (int i = 0; i < 600; i++) {
            String k = cubicdreams.fairycompanion.entity.FairyVoice.pick(FairyProfile.Trait.BOLD, MSG + "gift");
            seen.add(k);
            if (k.startsWith(MSG + "gift.bold.")) trait++; else if (k.matches(java.util.regex.Pattern.quote(MSG) + "gift\\.[0-2]")) shared++;
            else h.fail("unexpected key " + k);
        }
        h.assertTrue(seen.size() == 6, "all 3 shared and 3 bold wordings show up: " + seen);
        h.assertTrue(trait > 330 && trait < 470, "her trait's wording about two times in three: " + trait + " of 600");
        for (int i = 0; i < 50; i++) h.assertTrue(!cubicdreams.fairycompanion.entity.FairyVoice.pick(null, MSG + "gift").contains(".bold."), "no trait, no trait wording");
        h.assertTrue(cubicdreams.fairycompanion.entity.FairyVoice.pick(FairyProfile.Trait.SHY, MSG + "big_job_point").equals(MSG + "big_job_point"), "a plain message stays as it is");
        var c = cubicdreams.fairycompanion.entity.FairyVoice.warn(FairyProfile.Trait.SHY, MSG + "warn_lava", false, "x");
        h.assertTrue(cubicdreams.fairycompanion.entity.FairyVoice.last.startsWith(MSG + "warn_lava.calm."), "calm: " + cubicdreams.fairycompanion.entity.FairyVoice.last);
        cubicdreams.fairycompanion.entity.FairyVoice.warn(FairyProfile.Trait.SHY, MSG + "warn_lava", true, "x");
        h.assertTrue(cubicdreams.fairycompanion.entity.FairyVoice.last.startsWith(MSG + "warn_lava.urgent."), "urgent: " + cubicdreams.fairycompanion.entity.FairyVoice.last);
        cubicdreams.fairycompanion.entity.FairyVoice.warn(FairyProfile.Trait.SHY, MSG + "warn_creeper", false, "x", "y");
        h.assertTrue(cubicdreams.fairycompanion.entity.FairyVoice.last.startsWith(MSG + "warn_creeper.urgent."), "a creeper has only urgent wordings, used even when 'calm' is asked: " + cubicdreams.fairycompanion.entity.FairyVoice.last);
        h.assertTrue(c.getString().length() > 0, "it reads as text");
        h.succeed();
    }

    /** V1: lava right beside you is an urgent warning. */
    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void lavaBesideYouIsUrgent(GameTestHelper h) {
        clearArena(h);
        h.setBlock(new BlockPos(9, -1, 8), Blocks.STONE);
        h.setBlock(new BlockPos(9, 0, 8), Blocks.LAVA);
        ServerPlayer p = player(h, 8, 1, 8);
        p.setOnGround(true);
        teach(p, FairyTree.Branch.HAZARDS, 2); // 0.38.0: lava from Hazards 2
        summon(p);
        h.runAfterDelay(5, () -> {
            cubicdreams.fairycompanion.entity.FairyVoice.last = "";
            FairyManager.checkHazards(p);
            FairyManager.checkHazards(p);
            String k = cubicdreams.fairycompanion.entity.FairyVoice.last;
            h.setBlock(new BlockPos(9, 0, 8), Blocks.AIR);
            h.assertTrue(k.startsWith(MSG + "warn_lava.urgent."), "urgent lava warning: " + k);
            p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.FIRE_RESISTANCE, 200));
            done(h, p);
        });
    }

    /** V1: a monster 5 blocks behind you is urgent, one 11 blocks behind is calm. */
    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void monsterWarningsAreCalmFarAndUrgentClose(GameTestHelper h) {
        clearArena(h);
        Config.MONSTER_RADIUS.set(16);
        ServerPlayer p = player(h, 8, 0, 13);
        teach(p, FairyTree.Branch.COMBAT, 1);
        summon(p);
        FairyManager.updateLeader(p, q -> q.withTrait(FairyProfile.Trait.DILIGENT)); // a Bold fairy warns 6 blocks later
        p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, h.absoluteVec(new Vec3(8.5, 1.6, 20.5)));
        var far = hunter(h, new BlockPos(8, 0, 2), p);
        h.runAfterDelay(5, () -> {
            cubicdreams.fairycompanion.entity.FairyVoice.last = "";
            FairyManager.checkMonsters(p);
            String calm = cubicdreams.fairycompanion.entity.FairyVoice.last;
            far.discard();
            var near = hunter(h, new BlockPos(8, 0, 9), p);
            h.runAfterDelay(3, () -> {
                cubicdreams.fairycompanion.entity.FairyVoice.last = "";
                FairyManager.checkMonsters(p);
                String urgent = cubicdreams.fairycompanion.entity.FairyVoice.last;
                near.discard();
                Config.MONSTER_RADIUS.set(Config.MONSTER_RADIUS.getDefault());
                h.assertTrue(calm.startsWith(MSG + "warn_monster_behind.calm."), "11 blocks behind: calm, got " + calm);
                h.assertTrue(urgent.startsWith(MSG + "warn_monster_behind.urgent."), "4 blocks behind: urgent, got " + urgent);
                done(h, p);
            });
        });
    }

    /** V2/V3/V4/V5/V7: the new chatter pools exist, with their trait versions. */
    @GameTest(template = ARENA, timeoutTicks = 20)
    public static void newChatterPoolsExist(GameTestHelper h) {
        java.util.List<String> bad = new java.util.ArrayList<>();
        for (String k : new String[]{"place_forest", "place_desert", "place_ocean", "place_snowy", "place_swamp", "place_jungle", "place_mountains",
                "place_mushroom", "place_cherry", "place_caves", "place_nether", "place_end", "place_dark_forest", "place_deep_dark", "place_lush_caves",
                "place_badlands", "place_savanna", "place_beach", "place_river", "place_meadow", "place_end_islands", "place_hot", "place_cold",
                "place_spooky", "place_lush", "place_magical", "animal_bee", "animal_fox", "animal_frog", "animal_cat", "animal_axolotl", "animal_parrot",
                "animal_allay", "moon_full", "moon_waning_gibbous", "moon_last_quarter", "moon_waning_crescent", "moon_thin", "moon_waxing_crescent",
                "moon_first_quarter", "moon_waxing_gibbous", "memory_met", "memory_days", "memory_boss", "memory_death_mob", "memory_death_fall",
                "memory_death_fire", "memory_death_drown", "memory_death"})
            if (cubicdreams.fairycompanion.entity.FairyChatter.size(k) < 4) bad.add(k + "=" + cubicdreams.fairycompanion.entity.FairyChatter.size(k));
        for (String k : new String[]{"boss_first", "swarm", "rekindle", "morning", "home", "still", "adv_any"})
            if (cubicdreams.fairycompanion.entity.FairyChatter.size(k) < 6) bad.add(k + "=" + cubicdreams.fairycompanion.entity.FairyChatter.size(k));
        for (String k : new String[]{"idle", "you", "self", "cheer", "sorry", "caught", "iron", "mood_happy", "mood_low", "boss_first", "swarm", "rekindle", "morning", "home", "still"})
            for (String t : TRAITS) if (cubicdreams.fairycompanion.entity.FairyChatter.size(k + "_" + t) < 4) bad.add(k + "_" + t);
        if (cubicdreams.fairycompanion.entity.FairyChatter.size("talk") != 20) bad.add("talk=" + cubicdreams.fairycompanion.entity.FairyChatter.size("talk"));
        if (cubicdreams.fairycompanion.entity.FairyChatter.size("time_morning") != 0) bad.add("time_morning moved into morning");
        h.assertTrue(bad.isEmpty(), "pools too small or missing: " + bad);
        h.succeed();
    }

    /** V6: every vanilla advancement (except the 5 tab roots) has its own line. */
    @GameTest(template = ARENA, timeoutTicks = 20)
    public static void everyVanillaAdvancementHasALine(GameTestHelper h) {
        java.util.List<String> missing = new java.util.ArrayList<>();
        int n = 0;
        for (var a : h.getLevel().getServer().getAdvancements().getAllAdvancements()) {
            if (!a.id().getNamespace().equals("minecraft") || a.value().display().isEmpty() || a.value().parent().isEmpty()) continue;
            // 1.3.1 (self-test in ATM10): some mods (Oritech) put theirs under "minecraft" too; only the 5 vanilla tabs count
            if (!java.util.Set.of("story", "nether", "end", "adventure", "husbandry").contains(a.id().getPath().split("/")[0])) continue;
            n++;
            String pool = "adv_" + a.id().getPath().replace('/', '_');
            if (cubicdreams.fairycompanion.entity.FairyChatter.size(pool) != 1) missing.add(pool);
        }
        h.assertTrue(n >= 110, "vanilla advancements found: " + n);
        h.assertTrue(missing.isEmpty(), "advancements without a line: " + missing);
        h.succeed();
    }

    /** V3: a Bold fairy uses the Bold pools about three times in five. */
    @GameTest(template = ARENA, timeoutTicks = 30)
    public static void chatterUsesHerTraitVoice(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        FairyManager.updateLeader(p, q -> q.withTrait(FairyProfile.Trait.BOLD));
        h.runAfterDelay(2, () -> {
            FairyEntity f = FairyManager.get(p);
            var none = net.minecraft.network.chat.Component.empty();
            int bold = 0;
            for (int i = 0; i < 100; i++) {
                cubicdreams.fairycompanion.entity.FairyChatter.say(p, f, "cheer", new net.minecraft.network.chat.Component[]{none, none, none, none, none, none, none});
                String k = lastSaid(p);
                if (k.contains(".cheer_bold.")) bold++;
                else h.assertTrue(k.contains(".cheer."), "a cheer line: " + k);
            }
            h.assertTrue(bold > 40 && bold < 80, "Bold lines about 60 of 100: " + bold);
            done(h, p);
        });
    }

    /** V4: two fairies hold a 2 to 4 line conversation, taking turns; then none for 10 minutes. */
    @GameTest(template = ARENA, timeoutTicks = 260)
    public static void twoFairiesTalkTakingTurns(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        FairyManager.befriend(p, 0x8AF0E6);
        h.runAfterDelay(3, () -> {
            var all = FairyManager.all(p);
            h.assertTrue(all.size() == 2, "two fairies out: " + all.size());
            FairyEntity a = all.get(0), b = all.get(1);
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyChatter.tryTalk(p, a, b), "they start talking");
            h.assertTrue(!cubicdreams.fairycompanion.entity.FairyChatter.tryTalk(p, a, b), "not another conversation right away");
            h.runAfterDelay(200, () -> {
                // the runPending step lives in tickSecond; FakePlayers aren't ticked, so call it here
                cubicdreams.fairycompanion.entity.FairyChatter.tickSecond(p);
                java.util.List<String> lines = said(p).stream().filter(s -> s.contains(".talk.")).toList();
                h.assertTrue(lines.size() >= 2 && lines.size() <= 4, "2 to 4 lines: " + lines);
                String n = lines.get(0).replaceAll(".*\\.talk\\.(\\d+)\\..*", "$1");
                for (int i = 0; i < lines.size(); i++) {
                    String line = lines.get(i);
                    h.assertTrue(line.endsWith(".talk." + n + "." + "abcd".charAt(i)), "in order: " + lines);
                    h.assertTrue(line.startsWith((i % 2 == 0 ? a : b).getProfileId().toString()), "taking turns: " + lines);
                }
                done(h, p);
            });
            // pending lines are shown from tickSecond: step it along
            for (int t = 20; t < 200; t += 20) h.runAfterDelay(t, () -> cubicdreams.fairycompanion.entity.FairyChatter.tickSecond(p));
        });
    }

    /** V5: she remembers where you met, the days, the boss you beat together and how you last died. */
    @GameTest(template = ARENA, timeoutTicks = 30)
    public static void sheRemembers(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        p.setData(FairyCompanion.FAIRY_DATA, FairyData.DEFAULT);
        FairyManager.befriend(p, 0x8AF0E6);
        h.runAfterDelay(2, () -> {
            FairyProfile q = fairy(p);
            h.assertTrue(!q.extra(cubicdreams.fairycompanion.entity.FairyMemories.MET_BIOME).isEmpty() && !q.extra(cubicdreams.fairycompanion.entity.FairyMemories.MET_TIME).isEmpty(), "where and when you met");
            long now = h.getLevel().getServer().overworld().getGameTime();
            FairyManager.updateLeader(p, x -> x.withExtra(cubicdreams.fairycompanion.entity.FairyMemories.MET_TIME, Long.toString(now - 3 * 24000L)));
            var zombie = EntityType.ZOMBIE.create(h.getLevel());
            cubicdreams.fairycompanion.entity.FairyMemories.playerDied(p, h.getLevel().damageSources().mobAttack(zombie));
            var wither = EntityType.WITHER.create(h.getLevel());
            wither.moveTo(p.getX() + 3, p.getY(), p.getZ());
            cubicdreams.fairycompanion.entity.FairyMemories.bossDied(wither);
            var mem = cubicdreams.fairycompanion.entity.FairyMemories.all(p, fairy(p));
            java.util.Map<String, String> m = new java.util.HashMap<>();
            for (var x : mem) m.put(x.pool(), x.subject().getString());
            h.assertTrue(m.containsKey("memory_met"), "where you met: " + m);
            h.assertTrue("3".equals(m.get("memory_days")), "3 days together: " + m);
            h.assertTrue(m.containsKey("memory_boss") && m.get("memory_boss").equals(EntityType.WITHER.getDescription().getString()), "the Wither: " + m);
            h.assertTrue(m.containsKey("memory_death_mob") && m.get("memory_death_mob").equals(EntityType.ZOMBIE.getDescription().getString()), "the zombie that got you: " + m);
            cubicdreams.fairycompanion.entity.FairyMemories.playerDied(p, h.getLevel().damageSources().fall());
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyMemories.all(p, fairy(p)).stream().anyMatch(x -> x.pool().equals("memory_death_fall")), "a fall is remembered as a fall");
            done(h, p);
        });
    }

    /** V7: the first sight of each kind of boss, once per fairy; Rekindle and the Swarm get a line; chatter OFF keeps her quiet. */
    @GameTest(template = ARENA, timeoutTicks = 160)
    public static void bossSwarmAndRekindleMoments(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        h.runAfterDelay(2, () -> {
            FairyEntity f = FairyManager.get(p);
            var wither = EntityType.WITHER.create(h.getLevel());
            wither.moveTo(p.getX() + 5, p.getY(), p.getZ());
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyMoments.seeBoss(p, wither), "a new kind of boss");
            h.assertTrue(lastSaid(p).contains(".boss_first"), "she says so: " + lastSaid(p));
            h.assertTrue(fairy(p).extra(cubicdreams.fairycompanion.entity.FairyMoments.SEEN).contains("minecraft:wither"), "and remembers it");
            h.assertTrue(!cubicdreams.fairycompanion.entity.FairyMoments.seeBoss(p, wither), "only the first time");
            Config.CHATTINESS.set(Config.Chattiness.OFF);
            String before = lastSaid(p);
            cubicdreams.fairycompanion.entity.FairyMoments.swarm(p, f);
            h.assertTrue(lastSaid(p).equals(before), "chatter off: not a word");
            Config.CHATTINESS.set(Config.Chattiness.CHATTY);
            cubicdreams.fairycompanion.entity.FairyMoments.swarm(p, f);
            h.assertTrue(lastSaid(p).contains(".swarm"), "the Swarm: " + lastSaid(p));
            cubicdreams.fairycompanion.entity.FairyMoments.rekindled(p, f);
            cubicdreams.fairycompanion.entity.FairyMoments.tickSecond(p);
            h.assertTrue(!lastSaid(p).contains(".rekindle"), "not right away");
            h.runAfterDelay(110, () -> {
                cubicdreams.fairycompanion.entity.FairyMoments.tickSecond(p);
                h.assertTrue(lastSaid(p).contains(".rekindle"), "a few seconds after Rekindle: " + lastSaid(p));
                done(h, p);
            });
        });
    }

    /** V7: morning once a day, standing still, and coming home after a long trip. */
    @GameTest(template = ARENA, timeoutTicks = 120)
    public static void morningStillAndHomeMoments(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        var overworld = h.getLevel().getServer().overworld();
        long keep = overworld.getDayTime();
        int stillKeep = cubicdreams.fairycompanion.entity.FairyMoments.STILL_TICKS, tripKeep = cubicdreams.fairycompanion.entity.FairyMoments.TRIP_TICKS;
        h.runAfterDelay(2, () -> {
            overworld.setDayTime((keep / 24000 + 5) * 24000 + 100);
            cubicdreams.fairycompanion.entity.FairyMoments.tickSecond(p);
            h.assertTrue(lastSaid(p).contains(".morning"), "good morning: " + lastSaid(p));
            cubicdreams.fairycompanion.entity.FairyMoments.forget(p);
            overworld.setDayTime((keep / 24000 + 5) * 24000 + 6000);
            cubicdreams.fairycompanion.entity.FairyMoments.STILL_TICKS = 20;
            cubicdreams.fairycompanion.entity.FairyMoments.tickSecond(p); // starts counting
        });
        h.runAfterDelay(30, () -> {
            cubicdreams.fairycompanion.entity.FairyMoments.tickSecond(p);
            h.assertTrue(lastSaid(p).contains(".still"), "you stood still: " + lastSaid(p));
            int n = said(p).size();
            cubicdreams.fairycompanion.entity.FairyMoments.tickSecond(p);
            h.assertTrue(said(p).size() == n, "once, until you move");
            cubicdreams.fairycompanion.entity.FairyMoments.STILL_TICKS = stillKeep;
            // home: a house here, a long trip, then back
            BlockPos house = h.absolutePos(new BlockPos(4, 0, 4));
            cubicdreams.fairycompanion.entity.FairyHouse.placed(p, h.getLevel(), house);
            cubicdreams.fairycompanion.entity.FairyMoments.TRIP_TICKS = 20;
            cubicdreams.fairycompanion.entity.FairyMoments.tickSecond(p); // at home
            move(h, p, Vec3.atCenterOf(house).add(400, 0, 0));
            cubicdreams.fairycompanion.entity.FairyMoments.tickSecond(p); // far away
        });
        h.runAfterDelay(60, () -> {
            move(h, p, h.absoluteVec(new Vec3(8.5, 0, 8.5)));
            cubicdreams.fairycompanion.entity.FairyMoments.tickSecond(p);
            cubicdreams.fairycompanion.entity.FairyMoments.TRIP_TICKS = tripKeep;
            cubicdreams.fairycompanion.entity.FairyHouse.removed(h.getLevel(), p.getUUID(), h.absolutePos(new BlockPos(4, 0, 4)));
            overworld.setDayTime(keep);
            h.assertTrue(lastSaid(p).contains(".home"), "home after a long trip: " + lastSaid(p));
            done(h, p);
        });
    }

    /** V6: a vanilla advancement gets its own line (or the general cheer), then a pause of 30 s. */
    @GameTest(template = ARENA, timeoutTicks = 30)
    public static void advancementsGetACheer(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        h.runAfterDelay(2, () -> {
            var adv = h.getLevel().getServer().getAdvancements().get(net.minecraft.resources.ResourceLocation.withDefaultNamespace("story/mine_diamond"));
            cubicdreams.fairycompanion.entity.FairyMoments.advancement(p, adv);
            String k = lastSaid(p);
            h.assertTrue(k.contains(".adv_story_mine_diamond.") || k.contains(".adv_any."), "a cheer for diamonds: " + k);
            int n = said(p).size();
            cubicdreams.fairycompanion.entity.FairyMoments.advancement(p, h.getLevel().getServer().getAdvancements().get(net.minecraft.resources.ResourceLocation.withDefaultNamespace("story/smelt_iron")));
            h.assertTrue(said(p).size() == n, "not another one within 30 s");
            var root = h.getLevel().getServer().getAdvancements().get(net.minecraft.resources.ResourceLocation.withDefaultNamespace("story/root"));
            cubicdreams.fairycompanion.entity.FairyMoments.forget(p);
            cubicdreams.fairycompanion.entity.FairyMoments.advancement(p, root);
            h.assertTrue(said(p).size() == n, "tab roots get no cheer");
            done(h, p);
        });
    }

    /** V2: new biomes and every moon phase have their own comments. */
    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void newBiomesAndMoonPhases(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        var server = h.getLevel().getServer();
        var overworld = server.overworld();
        long keep = overworld.getDayTime();
        BlockPos a = h.absolutePos(new BlockPos(0, -1, 0)), b = h.absolutePos(new BlockPos(16, 6, 16));
        java.util.function.Consumer<String> biome = id -> server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(),
                "fillbiome " + a.getX() + " " + a.getY() + " " + a.getZ() + " " + b.getX() + " " + b.getY() + " " + b.getZ() + " " + id);
        h.runAfterDelay(2, () -> {
            overworld.setWeatherParameters(6000, 0, false, false);
            java.util.List<String> bad = new java.util.ArrayList<>();
            overworld.setDayTime((keep / 24000) * 24000 + 6000); // noon
            String[][] cases = {{"minecraft:meadow", "place_meadow"}, {"minecraft:dark_forest", "place_dark_forest"}, {"minecraft:badlands", "place_badlands"},
                    {"minecraft:savanna", "place_savanna"}, {"minecraft:beach", "place_beach"}, {"minecraft:river", "place_river"},
                    {"minecraft:desert", "place_desert"}, {"minecraft:ocean", "place_ocean"}, {"minecraft:forest", "place_forest"}};
            for (String[] c : cases) {
                biome.accept(c[0]);
                String s = cubicdreams.fairycompanion.entity.FairyChatter.situation(p);
                if (!c[1].equals(s)) bad.add(c[0] + " -> " + s);
            }
            biome.accept("minecraft:plains");
            String[] moons = {"moon_full", "moon_waning_gibbous", "moon_last_quarter", "moon_waning_crescent", "moon_thin", "moon_waxing_crescent", "moon_first_quarter", "moon_waxing_gibbous"};
            for (int ph = 0; ph < 8; ph++) {
                overworld.setDayTime((8L * 1000 + ph) * 24000L + 18000L);
                String s = cubicdreams.fairycompanion.entity.FairyChatter.situation(p);
                if (!moons[ph].equals(s)) bad.add("phase " + ph + " -> " + s);
            }
            overworld.setDayTime((8L * 1000) * 24000L + 12500L);
            String dusk = cubicdreams.fairycompanion.entity.FairyChatter.situation(p);
            if (!"time_night".equals(dusk)) bad.add("sunset -> " + dusk);
            overworld.setDayTime(keep);
            h.assertTrue(bad.isEmpty(), "wrong situations: " + bad);
            done(h, p);
        });
    }
}
