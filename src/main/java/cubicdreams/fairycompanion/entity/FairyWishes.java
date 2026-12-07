package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.FairyCompanion;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.MushroomBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Taming wishes from nearby plants: a released wild fairy wishes for something that grows close by, so every wish
 * can be found and fits the biome. She looks at the ground surface of the 5×5 chunks around her (loaded ones), every
 * column, and counts flowers, mushrooms and anything in the block tag {@code cubicdreams_fairy_companion:wish_plants} (berry bushes, wild
 * crops). She asks for what the plant gives you when you break it by hand (carrots from wild carrots). When that's nothing,
 * a berry bush or vine from {@code wish_plants} still counts with its fruit (berries from an unripe bush: wait and pick them);
 * any other plant that gives nothing by hand is skipped, so every wish can be picked without tools. Her last wish,
 * or any wish when nothing new grows nearby, is a treat from the item tag {@code cubicdreams_fairy_companion:wish_treats}.
 */
public final class FairyWishes {
    public static final TagKey<Block> WISH_PLANTS = TagKey.create(Registries.BLOCK, FairyCompanion.id("wish_plants"));
    private FairyWishes() {}

    /** Every different item the plants around {@code centre} give, in the order found. */
    public static List<ItemStack> nearby(ServerLevel level, BlockPos centre) {
        Set<Item> seen = new LinkedHashSet<>();
        Set<Block> checked = new java.util.HashSet<>(); // each kind of plant only once: a flower forest has hundreds
        List<ItemStack> out = new ArrayList<>();
        int cx = centre.getX() >> 4, cz = centre.getZ() >> 4;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int x = (cx - 2) << 4; x < (cx + 3) << 4; x++)
            for (int z = (cz - 2) << 4; z < (cz + 3) << 4; z++) {
                if (!level.hasChunk(x >> 4, z >> 4)) continue;
                int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                for (int y = top - 1; y <= top + 1; y++) {
                    m.set(x, y, z);
                    BlockState s = level.getBlockState(m);
                    if (!counts(s) || !checked.add(s.getBlock())) continue;
                    ItemStack give = gives(level, m, s);
                    if (!give.isEmpty() && seen.add(give.getItem())) out.add(give);
                }
            }
        return out;
    }

    static boolean counts(BlockState s) {
        if (s.isAir() || s.is(BlockTags.LEAVES)) return false;
        return s.is(BlockTags.FLOWERS) || s.getBlock() instanceof MushroomBlock || s.is(WISH_PLANTS);
    }

    /** What breaking it by hand gives (the first drop); for an unripe {@code wish_plants} bush its fruit; else empty. */
    static ItemStack gives(ServerLevel level, BlockPos pos, BlockState s) {
        for (ItemStack d : Block.getDrops(s, level, pos, level.getBlockEntity(pos))) if (!d.isEmpty()) return new ItemStack(d.getItem());
        if (!s.is(WISH_PLANTS)) return ItemStack.EMPTY;
        ItemStack fruit = s.getBlock().getCloneItemStack(level, pos, s);
        return fruit.isEmpty() ? ItemStack.EMPTY : new ItemStack(fruit.getItem());
    }


    /** A wish from nearby that she hasn't asked for yet in this taming; empty when there's none. */
    public static ItemStack pick(ServerLevel level, BlockPos centre, List<Item> asked, RandomSource random) {
        List<ItemStack> fresh = nearby(level, centre).stream().filter(i -> !asked.contains(i.getItem())).toList();
        return fresh.isEmpty() ? ItemStack.EMPTY : fresh.get(random.nextInt(fresh.size())).copy();
    }

    /** A treat from {@code wish_treats}, one not asked for yet when there's a choice (a sugar if the tag is empty). */
    public static ItemStack treat(List<Item> asked, RandomSource random) {
        List<Item> all = BuiltInRegistries.ITEM.getTag(WildFairyEntity.WISH_TREATS).map(t -> t.stream().map(h -> h.value()).toList()).orElse(List.of());
        List<Item> fresh = all.stream().filter(i -> !asked.contains(i)).toList();
        List<Item> from = fresh.isEmpty() ? all : fresh;
        return from.isEmpty() ? new ItemStack(Items.SUGAR) : new ItemStack(from.get(random.nextInt(from.size())));
    }

}
