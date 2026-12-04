package cubicdreams.fairycompanion.data;

import cubicdreams.fairycompanion.FairyCompanion;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;

/**
 * Tracks every invisible light block a fairy has placed in a dimension, so none are ever left behind.
 * Normally a fairy removes its own light as it moves or disappears; this record covers crashes.
 * Leftovers are removed when the server starts.
 */
public final class FairyLights extends SavedData {
    private static final String NAME = FairyCompanion.MODID + "_lights";
    /** Flags: send to clients, but no neighbour/shape updates, so observers and redstone never notice. */
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    private final LongOpenHashSet positions = new LongOpenHashSet();

    public static FairyLights get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new SavedData.Factory<>(FairyLights::new, FairyLights::load, null), NAME);
    }

    private static FairyLights load(CompoundTag tag, HolderLookup.Provider registries) {
        FairyLights d = new FairyLights();
        for (long p : tag.getLongArray("positions")) d.positions.add(p);
        return d;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.put("positions", new LongArrayTag(positions.toLongArray()));
        return tag;
    }

    /** Places a light at pos if the block there is empty air. Returns true if placed. */
    public static boolean place(ServerLevel level, BlockPos pos, int lightLevel) {
        if (!level.isLoaded(pos) || !level.getBlockState(pos).isAir()) return false;
        BlockState light = Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, lightLevel);
        if (!level.setBlock(pos, light, FLAGS)) return false;
        FairyLights d = get(level);
        d.positions.add(pos.asLong());
        d.setDirty();
        return true;
    }

    /** Removes a light previously placed at pos (only if it is still a light block). */
    public static void remove(ServerLevel level, BlockPos pos) {
        if (!level.isLoaded(pos)) return; // keep it recorded; the start-up cleanup removes it
        if (level.getBlockState(pos).is(Blocks.LIGHT)) level.setBlock(pos, Blocks.AIR.defaultBlockState(), FLAGS);
        FairyLights d = get(level);
        if (d.positions.remove(pos.asLong())) d.setDirty();
    }

    /** Removes every recorded light in this dimension (loads the chunks if needed). Returns how many were removed. */
    public static int cleanup(ServerLevel level) {
        FairyLights d = get(level);
        if (d.positions.isEmpty()) return 0;
        int removed = 0;
        for (long p : d.positions.toLongArray()) {
            BlockPos pos = BlockPos.of(p);
            if (level.getBlockState(pos).is(Blocks.LIGHT)) { // getBlockState loads the chunk if necessary
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), FLAGS);
                removed++;
            }
        }
        d.positions.clear();
        d.setDirty();
        return removed;
    }

    public static boolean isTracked(ServerLevel level, BlockPos pos) {
        return get(level).positions.contains(pos.asLong());
    }

    public static void registerEvents(IEventBus bus) {
        bus.addListener((ServerStartedEvent e) -> {
            for (ServerLevel level : e.getServer().getAllLevels()) {
                int n = cleanup(level);
                if (n > 0) org.slf4j.LoggerFactory.getLogger(FairyCompanion.MODID)
                        .info("Removed {} leftover fairy light block(s) in {}", n, level.dimension().location());
            }
        });
    }
}
