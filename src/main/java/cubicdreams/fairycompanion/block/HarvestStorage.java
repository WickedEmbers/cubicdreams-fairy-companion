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

    /** Stores a harvest without replanting. The seed is still taken out, as if it had been used. */
    public static boolean insert(Container chest, List<ItemStack> drops, Item seed) {
        return insert(chest, drops, seed, () -> true);
    }

    /**
     * Stores a harvest in a chest: everything or nothing. One seed is kept out for replanting. First it only plans, then
     * replants, and only then fills the chest. If the harvest doesn't fit, has no seed or can't be replanted, nothing changes.
 */
    static boolean insert(Container chest, List<ItemStack> drops, Item seed, java.util.function.BooleanSupplier replant) {
        Map<Integer, ItemStack> plan = new LinkedHashMap<>();
        boolean replanted = false;
        for (ItemStack drop : drops) {
            if (drop.isEmpty()) continue;
            int remaining = drop.getCount();
            // this one goes back into the ground
            if (!replanted && drop.is(seed)) {
                remaining--;
                replanted = true;
            }
            // Top up compatible stacks before claiming empty slots.
            for (int pass = 0; pass < 2 && remaining > 0; pass++) {
                for (int i = 0; i < chest.getContainerSize() && remaining > 0; i++) {
                    ItemStack in = plan.getOrDefault(i, chest.getItem(i));
                    // first pass: only stacks that have room; second pass: only empty slots
                    if (in.isEmpty() != (pass == 1) || !chest.canPlaceItem(i, drop)) continue;
                    if (!in.isEmpty() && !ItemStack.isSameItemSameComponents(in, drop)) continue;
                    int n = Math.min(remaining, chest.getMaxStackSize(drop) - in.getCount());
                    if (n <= 0) continue;
                    plan.put(i, drop.copyWithCount(in.getCount() + n));
                    remaining -= n;
                }
            }
            // no room: nothing has been touched yet
            if (remaining > 0) return false;
        }
        if (!replanted || !replant.getAsBoolean()) return false;
        plan.forEach(chest::setItem);
        chest.setChanged();
        return true;
    }
}
