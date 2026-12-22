package cubicdreams.fairycompanion.block;

import cubicdreams.fairycompanion.Config;
import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.entity.FairyManager;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static cubicdreams.fairycompanion.gametest.FairyGameTests.*;

/** 2.0.2: a farmer with a full pantry gives up after a few plants, and still finds the ones she can harvest. */
@GameTestHolder(FairyCompanion.MODID)
@PrefixGameTestTemplate(false)
public final class PantryFullTests {
    private static final BlockPos HOUSE = new BlockPos(8, 1, 8), CHEST = new BlockPos(9, 1, 8);

    @GameTest(template = "arena", batch = "pantryFull", timeoutTicks = 100)
    public static void aFullPantryIsCheap(GameTestHelper h) {
        clearArena(h);
        var p = player(h, 8, 1, 6);
        summon(p);
        FairyManager.befriend(p, 0x8AF0E6);
        var d = p.getData(FairyCompanion.FAIRY_DATA);
        p.setData(FairyCompanion.FAIRY_DATA, d.withOut(d.roster().getLast().id(), false));
        FairyManager.ensure(p);
        h.setBlock(HOUSE, FairyBlocks.FAIRY_HOUSE.get());
        var house = (FairyHouseBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(HOUSE));
        house.setOwner(p.getUUID());
        cubicdreams.fairycompanion.entity.FairyHouse.placed(p, h.getLevel(), h.absolutePos(HOUSE));
        h.setBlock(CHEST, Blocks.CHEST);
        var chest = (ChestBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(CHEST));
        int radius = Config.HOUSE_MIN_RADIUS.get(), tries = FairyHouseBlockEntity.HARVEST_TRIES;
        try {
            Config.HOUSE_MIN_RADIUS.set(7);
            house.refresh(h.getLevel());
            var ripe = ((CropBlock) Blocks.WHEAT).getStateForAge(7);
            int plots = 0;
            for (int x = 1; x < 16; x++) for (int z = 1; z < 16; z++) {
                BlockPos at = new BlockPos(x, 1, z);
                if (at.equals(HOUSE) || at.equals(CHEST) || !FairyHomeLife.inside(HOUSE, at, 7)) continue;
                h.setBlock(at.below(), Blocks.FARMLAND);
                h.setBlock(at, ripe);
                plots++;
            }
            for (int i = 0; i < chest.getContainerSize(); i++) chest.setItem(i, new ItemStack(Items.COBBLESTONE, 64));
            var helper = house.helpers(h.getLevel()).getFirst();
            long[] time = new long[2];
            for (int round = 0; round < 40; round++) for (int k = 0; k < 2; k++) {
                FairyHouseBlockEntity.HARVEST_TRIES = k == 0 ? Integer.MAX_VALUE : tries;
                long t = System.nanoTime();
                h.assertTrue(!house.harvest(h.getLevel(), chest, helper), "nothing fits, nothing harvested");
                if (round >= 10) time[k] += System.nanoTime() - t;
            }
            System.out.printf("FC-QA full pantry: %d ripe plots, every plant %.2f ms, capped %.2f ms per chore%n", plots, time[0] / 30e6, time[1] / 30e6);
            chest.clearContent();
            h.assertTrue(house.harvest(h.getLevel(), chest, helper) && chest.countItem(Items.WHEAT) == 1, "with room she harvests again");
        } finally {
            Config.HOUSE_MIN_RADIUS.set(radius);
            FairyHouseBlockEntity.HARVEST_TRIES = tries;
        }
        done(h, p);
    }
}
