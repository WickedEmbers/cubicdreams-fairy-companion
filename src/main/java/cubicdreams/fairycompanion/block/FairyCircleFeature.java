package cubicdreams.fairycompanion.block;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider;
import net.minecraft.world.level.material.Fluids;

/**
 * A natural fairy circle: a heart stone with a ring of blocks around it that suit the biome (mushrooms,
 * flowers, ice, dripstone, amethyst, petals, lily pads, standing stones, bamboo, dead bushes...). Only in chunks
 * generated after the mod is added. Each ring is a configured feature in the data pack; this code only places it.
 *
 * @param ring   what the ring is made of
 * @param radius ring radius in blocks
 * @param height how tall each ring piece is (standing stones are 2 or 3)
 * @param water  ring pieces go on still water (lily pads) where there's water
 * @param spaced 0.32.1 (F6): surface circles keep apart. The world is cut into regions of {@link #SPACING} by {@link #SPACING}
 *               chunks, and each region has one chunk (picked from the world seed, away from the region's far edges) where a
 *               circle may appear, so two circles are always at least {@code SPACING - SEPARATION + 1} chunks apart. That
 *               chunk replaced the old 1-in-128 chance per chunk, so circles are about as common as before. Cave circles
 *               (dripstone, lush, amethyst) keep their old chance.
 */
public class FairyCircleFeature extends Feature<FairyCircleFeature.Config> {
    public record Config(BlockStateProvider ring, int radius, int height, boolean water, boolean spaced) implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockStateProvider.CODEC.fieldOf("ring").forGetter(Config::ring),
                Codec.intRange(2, 6).optionalFieldOf("radius", 3).forGetter(Config::radius),
                Codec.intRange(1, 3).optionalFieldOf("height", 1).forGetter(Config::height),
                Codec.BOOL.optionalFieldOf("water", false).forGetter(Config::water),
                Codec.BOOL.optionalFieldOf("spaced", true).forGetter(Config::spaced)
        ).apply(i, Config::new));
    }

    public FairyCircleFeature(Codec<Config> codec) { super(codec); }

    public static final int SPACING = 12, SEPARATION = 6;
    /** Test hook: game tests place circles where they like. */
    public static boolean spacingOff;

    /** Whether this chunk is its region's one chunk for a surface circle (see {@code spaced}). */
    public static boolean circleChunk(long seed, int chunkX, int chunkZ) {
        int rx = Math.floorDiv(chunkX, SPACING), rz = Math.floorDiv(chunkZ, SPACING);
        net.minecraft.world.level.levelgen.WorldgenRandom r = new net.minecraft.world.level.levelgen.WorldgenRandom(new net.minecraft.world.level.levelgen.LegacyRandomSource(0L));
        r.setLargeFeatureWithSalt(seed, rx, rz, 0x5FA1C0DE);
        return chunkX == rx * SPACING + r.nextInt(SPACING - SEPARATION) && chunkZ == rz * SPACING + r.nextInt(SPACING - SEPARATION);
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        WorldGenLevel level = ctx.level();
        RandomSource rnd = ctx.random();
        Config cfg = ctx.config();
        if (cfg.spaced() && !spacingOff && !circleChunk(level.getSeed(), ctx.origin().getX() >> 4, ctx.origin().getZ() >> 4)) return false;
        BlockPos centre = floor(level, ctx.origin(), false);
        if (centre == null) return false;
        level.setBlock(centre, FairyBlocks.HEART_STONE.get().defaultBlockState(), 2);
        if (level.getBlockEntity(centre) instanceof HeartStoneBlockEntity be) be.setNatural(true);
        int n = Math.max(8, (int) Math.round(Math.PI * 2 * cfg.radius()));
        if (cfg.height() > 1) n = Math.max(6, n / 2); // standing stones stand apart
        for (int i = 0; i < n; i++) {
            double a = i * Math.PI * 2 / n;
            BlockPos at = BlockPos.containing(centre.getX() + 0.5 + Math.cos(a) * cfg.radius(), centre.getY(), centre.getZ() + 0.5 + Math.sin(a) * cfg.radius());
            BlockPos spot = floor(level, at, cfg.water());
            if (spot == null) continue;
            BlockState s = cfg.ring().getState(rnd, spot);
            if (cfg.water() && level.getFluidState(spot.below()).is(Fluids.WATER)) s = Blocks.LILY_PAD.defaultBlockState();
            // mushrooms only live on grass in the shade: give each one a patch of podzol so the ring survives daylight
            if (s.getBlock() instanceof net.minecraft.world.level.block.MushroomBlock && level.getBlockState(spot.below()).is(net.minecraft.tags.BlockTags.DIRT))
                level.setBlock(spot.below(), Blocks.PODZOL.defaultBlockState(), 2);
            if (cfg.height() == 1 && !s.canSurvive(level, spot)) continue; // never a piece that would pop off
            for (int h = 0; h < cfg.height(); h++) {
                if (!level.getBlockState(spot.above(h)).canBeReplaced()) break;
                level.setBlock(spot.above(h), s, 2);
            }
        }
        return true;
    }

    /** The nearest spot within 4 blocks up or down that is free with solid ground (or, for lily pads, still water) below. */
    private static BlockPos floor(WorldGenLevel level, BlockPos at, boolean water) {
        for (int dy = 4; dy >= -4; dy--) {
            BlockPos p = at.above(dy);
            BlockState here = level.getBlockState(p);
            if (!here.canBeReplaced() || !here.getFluidState().isEmpty()) continue;
            BlockPos below = p.below();
            BlockState b = level.getBlockState(below);
            if (b.isFaceSturdy(level, below, Direction.UP) && b.getFluidState().isEmpty()) return p;
            if (water && level.getFluidState(below).is(Fluids.WATER) && level.getFluidState(below).isSource()) return p;
        }
        return null;
    }
}
