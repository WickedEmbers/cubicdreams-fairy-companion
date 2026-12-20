package cubicdreams.fairycompanion.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

import java.util.function.BiConsumer;
import java.util.function.Predicate;

/**
 * Block searches that skip what can't match (0.32.0, X1). The world is stored in 16×16×16 sections, each with a short
 * list (palette) of the block states in it. A section whose palette has nothing that matches is skipped without looking
 * at its 4,096 blocks, and so are sections that are all air and chunks that aren't loaded (nothing is loaded or generated
 * by a search). Most periodic searches look for rare blocks (TNT, lava, ripe crops), so most sections are skipped.
 */
public final class FairyScan {
    private FairyScan() {}

    /** Calls {@code visit} for every block in the box from {@code a} to {@code b} (inclusive) whose state matches. */
    public static void box(Level level, BlockPos a, BlockPos b, Predicate<BlockState> match, BiConsumer<BlockPos, BlockState> visit) {
        until(level,a,b,match,(q,s)->{ visit.accept(q,s); return false; });
    }

    /** Return as soon as the visitor accepts one result. The position is reused. */
    static boolean until(Level level,BlockPos a,BlockPos b,Predicate<BlockState> match,
                         java.util.function.BiPredicate<BlockPos,BlockState> visit) {
        int x0 = Math.min(a.getX(), b.getX()), x1 = Math.max(a.getX(), b.getX());
        int z0 = Math.min(a.getZ(), b.getZ()), z1 = Math.max(a.getZ(), b.getZ());
        int y0 = Math.max(level.getMinBuildHeight(), Math.min(a.getY(), b.getY())), y1 = Math.min(level.getMaxBuildHeight() - 1, Math.max(a.getY(), b.getY()));
        if (y0 > y1) return false;
        BlockPos.MutableBlockPos q = new BlockPos.MutableBlockPos();
        for (int cx = x0 >> 4; cx <= x1 >> 4; cx++) for (int cz = z0 >> 4; cz <= z1 >> 4; cz++) {
            if (!level.hasChunk(cx, cz)) continue;
            LevelChunk ch = level.getChunk(cx, cz);
            for (int sy = level.getSectionIndex(y0); sy <= level.getSectionIndex(y1); sy++) {
                LevelChunkSection sec = ch.getSection(sy);
                if (sec.hasOnlyAir() && !match.test(net.minecraft.world.level.block.Blocks.AIR.defaultBlockState())) continue;
                if (!sec.getStates().maybeHas(match)) continue;
                int baseY = level.getMinBuildHeight() + sy * 16;
                int lx0 = Math.max(x0, cx << 4) & 15, lx1 = Math.min(x1, (cx << 4) + 15) & 15;
                int lz0 = Math.max(z0, cz << 4) & 15, lz1 = Math.min(z1, (cz << 4) + 15) & 15;
                int ly0 = Math.max(y0, baseY) - baseY, ly1 = Math.min(y1, baseY + 15) - baseY;
                for (int y = ly0; y <= ly1; y++) for (int z = lz0; z <= lz1; z++) for (int x = lx0; x <= lx1; x++) {
                    BlockState s = sec.getBlockState(x, y, z);
                    if (match.test(s) && visit.test(q.set((cx << 4) + x, baseY + y, (cz << 4) + z), s)) return true;
                }
            }
        }
        return false;
    }

    /** Whether any block in the box matches. */
    public static boolean any(Level level, BlockPos a, BlockPos b, Predicate<BlockState> match) {
        return until(level,a,b,match,(q,s)->true);
    }
}
