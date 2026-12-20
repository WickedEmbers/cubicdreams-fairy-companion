package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.FairyCompanion;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import static cubicdreams.fairycompanion.gametest.FairyGameTests.*;

@GameTestHolder(FairyCompanion.MODID)
@PrefixGameTestTemplate(false)
public final class StabilityTests {
    @GameTest(template="arena", batch="stability")
    public static void onlyOverflowFallsToGround(GameTestHelper h) {
        clearArena(h);
        var p = player(h,8,0,8);
        summon(p);
        var f = FairyManager.get(p);
        for (int i=0; i<36; i++) p.getInventory().setItem(i,new ItemStack(Items.STONE,64));
        p.getInventory().setItem(2,new ItemStack(Items.GOLD_INGOT,63));
        FairyManager.updateLeader(p,q -> q.withFinds(List.of(
                new ItemStack(Items.GOLD_INGOT,3), new ItemStack(Items.APPLE,4))));
        FairyTrips.tickSecond(p);
        h.assertTrue(FairyTrips.giveFinds(p,f) && !FairyTrips.giveFinds(p,f),"reward paid once");
        h.assertTrue(p.getInventory().countItem(Items.GOLD_INGOT)==64
                && Stress200Tests.loose(p,Items.GOLD_INGOT)==2 && Stress200Tests.loose(p,Items.APPLE)==4,
                "only the overflow and apples should drop");
        done(h,p);
    }

    @GameTest(template="arena", batch="stability")
    public static void sameItemCargoAndPreview(GameTestHelper h) {
        clearArena(h);
        var p = player(h,8,0,8);
        summon(p);
        var f = FairyManager.get(p);
        Interactions200Tests.pending(p);
        f.setCarried(new ItemStack(Items.GOLD_INGOT,17));
        FairyTrips.tickSecond(p);
        h.assertTrue(f.displayedItem().getCount()==17,"real cargo has priority");
        h.assertTrue(FairyTrips.giveFinds(p,f) && f.getCarried().getCount()==17,"same item must remain separate");
        f.stop(p);
        FairyTrips.tickSecond(p);
        h.assertTrue(f.displayedItem().isEmpty() && p.getInventory().countItem(Items.GOLD_INGOT)
                + Stress200Tests.loose(p,Items.GOLD_INGOT)==20,"all cargo and the reward accounted for");
        done(h,p);
    }

    @GameTest(template="arena", batch="stability")
    public static void passengerAvoidsRose(GameTestHelper h) {
        clearArena(h);
        var level = h.getLevel();
        var target = h.absolutePos(new BlockPos(8,0,8));
        var dog = h.spawn(EntityType.WOLF,new BlockPos(2,0,2));
        var first = FairyExplorer.seats(level,target,List.of(dog)).getFirst();
        level.setBlockAndUpdate(first.below(),Blocks.DIRT.defaultBlockState());
        level.setBlockAndUpdate(first,Blocks.WITHER_ROSE.defaultBlockState());
        var next = FairyExplorer.seats(level,target,List.of(dog));
        h.assertTrue(level.getBlockState(first).is(Blocks.WITHER_ROSE)
                && next!=null && next.getFirst().distSqr(first)>=4,"reserve another seat");
        h.succeed();
    }

    @GameTest(template="arena", batch="stability")
    public static void oneSamplePerTick(GameTestHelper h) {
        clearArena(h);
        var p = player(h,8,0,8);
        summon(p);
        int budget=FairyExplorer.SAMPLES_PER_TICK;
        int[] finished={0};
        try {
            FairyExplorer.SAMPLES_PER_TICK=1;
            var absent=ResourceLocation.withDefaultNamespace("the_end");
            h.assertTrue(FairyExplorer.searchBiome(p,FairyManager.get(p),absent,32,pos -> finished[0]++),"started");
            for (int i=0;i<10;i++) FairyExplorer.tickSearch(p);
            h.assertTrue(finished[0]==0,"a one-sample budget must not process an entire column");
            for (int i=0;i<100;i++) FairyExplorer.tickSearch(p);
            h.assertTrue(finished[0]==1 && !FairyExplorer.searching(p),"partial columns finish once");
        } finally {
            FairyExplorer.SAMPLES_PER_TICK=budget;
            FairyExplorer.forget(p.getUUID());
        }
        done(h,p);
    }
}
