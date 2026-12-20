package cubicdreams.fairycompanion.block;

import cubicdreams.fairycompanion.FairyCompanion;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import java.util.List;

@GameTestHolder(FairyCompanion.MODID)
@PrefixGameTestTemplate(false)
public final class HarvestCommitTests {
    @GameTest(template="arena", batch="stability")
    public static void refusedReplantKeepsChestUnchanged(GameTestHelper h) {
        var chest = new SimpleContainer(2);
        chest.setItem(0, new ItemStack(Items.WHEAT, 32));
        var drops = List.of(new ItemStack(Items.WHEAT), new ItemStack(Items.WHEAT_SEEDS, 3));
        int[] attempts = {0};
        boolean stored = HarvestStorage.insert(chest, drops, Items.WHEAT_SEEDS, () -> {
            attempts[0]++;
            return false;
        });
        h.assertTrue(!stored && attempts[0]==1 && chest.getItem(0).getCount()==32 && chest.getItem(1).isEmpty(),
                "world edit refused but chest was changed");
        h.assertTrue(!HarvestStorage.insert(chest, drops, Items.BEETROOT_SEEDS, () -> {
            attempts[0]++;
            return true;
        }) && attempts[0]==1, "mismatched seed must not replace crop");
        h.succeed();
    }
}
