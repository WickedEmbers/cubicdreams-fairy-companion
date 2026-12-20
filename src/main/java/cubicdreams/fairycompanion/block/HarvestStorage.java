package cubicdreams.fairycompanion.block;

import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Plan one crop on the server thread. Each changed slot is shared by every drop in this harvest. */
public final class HarvestStorage {
    private HarvestStorage() {}

    public static boolean insert(Container chest, List<ItemStack> drops, Item seed) {
        return insert(chest, drops, seed, () -> true);
    }

    static boolean insert(Container chest, List<ItemStack> drops, Item seed, java.util.function.BooleanSupplier replant) {
        Map<Integer, ItemStack> plan = new LinkedHashMap<>();
        boolean replanted = false;
        for (ItemStack drop : drops) {
            if (drop.isEmpty()) continue;
            int remaining = drop.getCount();
            if (!replanted && drop.is(seed)) {
                remaining--;
                replanted = true;
            }
            // Top up compatible stacks before claiming empty slots.
            for (int pass = 0; pass < 2 && remaining > 0; pass++) {
                for (int i = 0; i < chest.getContainerSize() && remaining > 0; i++) {
                    ItemStack in = plan.getOrDefault(i, chest.getItem(i));
                    if (in.isEmpty() != (pass == 1) || !chest.canPlaceItem(i, drop)) continue;
                    if (!in.isEmpty() && !ItemStack.isSameItemSameComponents(in, drop)) continue;
                    int n = Math.min(remaining, chest.getMaxStackSize(drop) - in.getCount());
                    if (n <= 0) continue;
                    plan.put(i, drop.copyWithCount(in.getCount() + n));
                    remaining -= n;
                }
            }
            if (remaining > 0) return false;
        }
        if (!replanted || !replant.getAsBoolean()) return false;
        plan.forEach(chest::setItem);
        chest.setChanged();
        return true;
    }
}
