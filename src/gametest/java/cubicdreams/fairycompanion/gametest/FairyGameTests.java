package cubicdreams.fairycompanion.gametest;

import cubicdreams.fairycompanion.Config;
import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.FairyLights;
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
        return p;
    }

    private static void move(GameTestHelper h, ServerPlayer p, Vec3 v) {
        p.moveTo(v.x, v.y, v.z, 0, 0);
    }

    private static void summon(ServerPlayer p) {
        p.setData(FairyCompanion.FAIRY_DATA, p.getData(FairyCompanion.FAIRY_DATA).withSummoned(true));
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
                h.assertTrue(countLights(h.getLevel(), h.absolutePos(new BlockPos(2, 2, 10)), 12) <= 1, "only one light may exist");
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
}
