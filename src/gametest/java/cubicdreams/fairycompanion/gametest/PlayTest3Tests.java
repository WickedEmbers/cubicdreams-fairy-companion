package cubicdreams.fairycompanion.gametest;

import cubicdreams.fairycompanion.Config;
import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.entity.FairyGrave;
import cubicdreams.fairycompanion.entity.FairyManager;
import cubicdreams.fairycompanion.entity.WildFairyEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

import static cubicdreams.fairycompanion.gametest.FairyGameTests.*;

/** 1.0.0: fixes from the third play test (the grave fairy, clearer requests, more fairies). */
@GameTestHolder(FairyCompanion.MODID)
@PrefixGameTestTemplate(false)
public final class PlayTest3Tests {
    private static final String ARENA = "arena";

    private static List<WildFairyEntity> guards(GameTestHelper h, BlockPos at, int r) {
        return h.getLevel().getEntitiesOfClass(WildFairyEntity.class, new AABB(at).inflate(r), e -> e.getRole() == WildFairyEntity.Role.GRAVE);
    }

    @GameTest(template = ARENA, timeoutTicks = 20)
    public static void fiveOutAndSixtyFourFriends(GameTestHelper h) {
        h.assertTrue(Config.MAX_OUT.getDefault() == 5 && cubicdreams.fairycompanion.data.FairyData.MAX_OUT == 8, "five out by default, up to eight");
        h.assertTrue(cubicdreams.fairycompanion.data.FairyData.MAX_ROSTER == 64, "up to 64 fairy friends");
        h.succeed();
    }

    @GameTest(template = ARENA, timeoutTicks = 60, batch = "grave3")
    public static void theWatchMovesOntoTheGraveAndCollectingItIsTheReunion(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 3, 0, 8);
        summon(p);
        h.runAfterDelay(2, () -> {
            BlockPos fell = p.blockPosition();
            BlockPos grave = fell.offset(8, 0, 0); // Tombstone put the grave 8 blocks away: out of the old 6-block look
            boolean[] there = {true};
            FairyGrave.TOMBSTONE_FOR_TESTS = q -> there[0] && q.equals(grave);
            FairyGrave.died(p, h.getLevel().damageSources().generic());
            h.assertTrue(FairyGrave.watching(p) && FairyGrave.grave(p).pos().equals(fell), "at first they watch where you fell");
            p.moveTo(fell.getX() + 40, fell.getY(), fell.getZ(), 0, 0);
            FairyGrave.tickSecond(p);
            h.assertTrue(FairyGrave.grave(p).pos().equals(grave.above()), "then they move onto the grave: " + FairyGrave.grave(p).pos());
            FairyGrave.tickSecond(p);
            h.assertTrue(!guards(h, grave.above(), 3).isEmpty(), "a guard hovers over the grave");
            p.moveTo(grave.getX() + 3.5, grave.getY(), grave.getZ() + 0.5, 0, 0); // close, but not standing on it
            there[0] = false; // you collected it
            FairyGrave.tickSecond(p);
            h.assertTrue(!FairyGrave.watching(p) && FairyManager.all(p).size() == 1, "grave collected: the reunion, she's back");
            h.assertTrue(guards(h, grave.above(), 8).isEmpty(), "no stand-in left behind");
            FairyGrave.TOMBSTONE_FOR_TESTS = null;
            done(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 60, batch = "grave3b")
    public static void touchingYourGraveFairyBringsHerBack(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        h.runAfterDelay(2, () -> {
            FairyGrave.died(p, h.getLevel().damageSources().generic());
            Vec3 spot = p.position();
            p.moveTo(spot.x + 7, spot.y, spot.z, 0, 0);
            FairyGrave.tickSecond(p);
            var g = guards(h, BlockPos.containing(spot), 4);
            h.assertTrue(!g.isEmpty(), "a guard at the spot");
            p.setItemInHand(InteractionHand.MAIN_HAND, net.minecraft.world.item.ItemStack.EMPTY);
            p.interactOn(g.get(0), InteractionHand.MAIN_HAND);
            h.assertTrue(!FairyGrave.watching(p) && FairyManager.all(p).size() == 1, "touch her: the watch ends and she's back");
            h.assertTrue(guards(h, BlockPos.containing(spot), 8).isEmpty(), "no stand-in left");
            done(h, p);
        });
    }

    /** 1.0.1 (after each Nether trip, frozen copies of her fairies at the portal). */
    @GameTest(template = ARENA, timeoutTicks = 80)
    public static void fairiesDontUsePortalsAndStrayCopiesGo(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        var wild = h.spawn(FairyCompanion.WILD_FAIRY.get(), new BlockPos(4, 1, 4));
        h.runAfterDelay(2, () -> {
            var mine = FairyManager.get(p);
            h.assertTrue(!mine.canUsePortal(false) && !wild.canUsePortal(false), "neither kind of fairy goes through a portal");
            // a copy like the one a portal used to make: same kind, nobody's record points to it
            var copy = FairyCompanion.FAIRY.get().create(h.getLevel());
            Vec3 at = mine.position().add(2, 0, 0);
            copy.moveTo(at.x, at.y, at.z, 0, 0);
            h.getLevel().addFreshEntity(copy);
            h.runAfterDelay(45, () -> {
                h.assertTrue(copy.isRemoved(), "the stray copy is gone");
                h.assertTrue(!mine.isRemoved() && FairyManager.get(p) == mine, "your own fairy stays");
                wild.discard();
                done(h, p);
            });
        });
    }
}
