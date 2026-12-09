package cubicdreams.fairycompanion.gametest;

import cubicdreams.fairycompanion.FairyCompanion;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/** 0.32.1: fixes from the 0.30.0 play-test (F1 to F6). */
@GameTestHolder(FairyCompanion.MODID)
@PrefixGameTestTemplate(false)
public final class FixTests {
    private static final String ARENA = "arena";
    private static final Pattern KEY = Pattern.compile("\"((?:message|screen|chatter|commands|item|block|ability|tooltip)\\.cubicdreams_fairy_companion\\.[a-z0-9_.]*[a-z0-9])\"");

    /**
     * F1: every message key written in the code has English text. A key may stand for a family of wordings (.0 to .2, or
     * .calm/.urgent) only where the line hands it to {@code FairyVoice}, which picks one; anything else shows as raw text in
     * the game, as the four Forethought lines did in 0.30.0. Reads the sources, so it only runs in the dev workspace.
 */
    @GameTest(template = ARENA, timeoutTicks = 20)
    public static void everyMessageKeyInTheCodeHasText(GameTestHelper h) throws IOException {
        Path src = Path.of("..", "src", "main", "java");
        if (!Files.isDirectory(src)) { h.succeed(); return; } // not in the dev workspace
        var lang = net.minecraft.locale.Language.getInstance();
        List<String> bad = new ArrayList<>();
        int seen = 0;
        try (Stream<Path> files = Files.walk(src)) {
            for (Path f : (Iterable<Path>) files.filter(p -> p.toString().endsWith(".java"))::iterator) {
                List<String> lines = Files.readAllLines(f);
                for (int i = 0; i < lines.size(); i++) {
                    String line = lines.get(i);
                    Matcher m = KEY.matcher(line);
                    while (m.find()) {
                        String k = m.group(1);
                        seen++;
                        if (lang.has(k)) continue;
                        boolean family = lang.has(k + ".0") || lang.has(k + ".calm.0") || lang.has(k + ".urgent.0");
                        if (family && (line.contains("FairyVoice") || k.endsWith(".tooltip"))) continue;
                        bad.add(f.getFileName() + ":" + (i + 1) + " " + k);
                    }
                }
            }
        }
        h.assertTrue(seen > 200, "the scan found the code's keys: " + seen);
        h.assertTrue(bad.isEmpty(), "keys with no text (or a family not picked by FairyVoice): " + bad);
        h.succeed();
    }
    /** F2: growth dust only on farm plants; never mushrooms (giant mushrooms near circles), saplings, moss or grass. */
    @GameTest(template = ARENA, timeoutTicks = 20)
    public static void growthDustOnlyHelpsCrops(GameTestHelper h) {
        java.util.function.Predicate<net.minecraft.world.level.block.Block> g = b -> cubicdreams.fairycompanion.entity.FairyTraining.growable(b.defaultBlockState());
        h.assertTrue(g.test(net.minecraft.world.level.block.Blocks.WHEAT) && g.test(net.minecraft.world.level.block.Blocks.CARROTS)
                && g.test(net.minecraft.world.level.block.Blocks.PUMPKIN_STEM) && g.test(net.minecraft.world.level.block.Blocks.SWEET_BERRY_BUSH)
                && g.test(net.minecraft.world.level.block.Blocks.COCOA), "crops, stems, berries and cocoa grow");
        h.assertFalse(g.test(net.minecraft.world.level.block.Blocks.RED_MUSHROOM) || g.test(net.minecraft.world.level.block.Blocks.BROWN_MUSHROOM)
                || g.test(net.minecraft.world.level.block.Blocks.OAK_SAPLING) || g.test(net.minecraft.world.level.block.Blocks.MOSS_BLOCK)
                || g.test(net.minecraft.world.level.block.Blocks.GRASS_BLOCK), "mushrooms, saplings, moss and grass don't");
        h.succeed();
    }

    /** F3: a long edge is marked as a whole, along a step down too, not just the block she measured. */
    @GameTest(template = ARENA, timeoutTicks = 20)
    public static void theWholeEdgeOfADropIsMarked(GameTestHelper h) {
        FairyGameTests.clearArena(h);
        var stone = net.minecraft.world.level.block.Blocks.STONE;
        for (BlockPos q : BlockPos.betweenClosed(new BlockPos(3, 0, 0), new BlockPos(8, 9, 11))) h.setBlock(q, stone); // stand at y 10
        for (BlockPos q : BlockPos.betweenClosed(new BlockPos(3, 0, 12), new BlockPos(8, 8, 16))) h.setBlock(q, stone); // a step down: y 9
        for (BlockPos q : BlockPos.betweenClosed(new BlockPos(9, 0, 0), new BlockPos(12, 12, 16))) h.setBlock(q, net.minecraft.world.level.block.Blocks.AIR);
        for (BlockPos q : BlockPos.betweenClosed(new BlockPos(3, 10, 12), new BlockPos(8, 12, 16))) h.setBlock(q, net.minecraft.world.level.block.Blocks.AIR);
        var edge = cubicdreams.fairycompanion.entity.FairyManager.dropEdge(h.getLevel(), h.absolutePos(new BlockPos(9, 10, 2)), 16);
        BlockPos o = h.absolutePos(BlockPos.ZERO);
        long upper = edge.stream().filter(q -> q.getY() - o.getY() == 10).count(), lower = edge.stream().filter(q -> q.getY() - o.getY() == 9).count();
        h.assertTrue(edge.size() >= 14 && upper >= 10 && lower >= 3, "the edge is followed both ways and down the step: " + edge.size() + " (" + upper + " + " + lower + ")");
        h.assertTrue(edge.stream().allMatch(q -> h.getLevel().getBlockState(q.below()).isAir()), "only spots over the drop are marked");
        h.succeed();
    }

    /** F4: Big job rest is one minute per started 4 blocks, at least 1, at most 15. */
    @GameTest(template = ARENA, timeoutTicks = 20)
    public static void bigJobRestGrowsWithTheWork(GameTestHelper h) {
        java.util.function.IntUnaryOperator r = cubicdreams.fairycompanion.entity.FairyTraining::restMinutes;
        h.assertTrue(r.applyAsInt(0) == 1 && r.applyAsInt(1) == 1 && r.applyAsInt(4) == 1 && r.applyAsInt(5) == 2 && r.applyAsInt(16) == 4
                && r.applyAsInt(60) == 15 && r.applyAsInt(64) == 15, "1, 1, 1, 2, 4, 15, 15: " + r.applyAsInt(5) + " " + r.applyAsInt(64));
        h.succeed();
    }

    /** F6, 0.35.0: circles keep apart: one chunk per 24 by 24 chunk region (the default), and any two at least 13 chunks apart. */
    @GameTest(template = ARENA, timeoutTicks = 20)
    public static void naturalCirclesKeepApart(GameTestHelper h) {
        List<int[]> chosen = new ArrayList<>();
        h.assertTrue(cubicdreams.fairycompanion.block.FairyCircleFeature.spacing() == 24, "24 by 24 chunks by default");
        for (int x = -72; x < 72; x++) for (int z = -72; z < 72; z++)
            if (cubicdreams.fairycompanion.block.FairyCircleFeature.circleChunk(12345L, x, z, 24)) chosen.add(new int[]{x, z});
        h.assertTrue(chosen.size() == 36, "one chunk in each of the 36 regions: " + chosen.size());
        for (int[] a : chosen) for (int[] b : chosen)
            if (a != b) h.assertTrue(Math.max(Math.abs(a[0] - b[0]), Math.abs(a[1] - b[1])) >= 13, "two circle chunks too close: " + a[0] + "," + a[1] + " and " + b[0] + "," + b[1]);
        h.succeed();
    }

    /** F5: the teleport button reads "Fairy ring" and its tooltip says it teleports you. */
    @GameTest(template = ARENA, timeoutTicks = 20)
    public static void fairyRingButtonSaysWhatItDoes(GameTestHelper h) {
        var lang = net.minecraft.locale.Language.getInstance();
        h.assertTrue(lang.getOrDefault("screen.cubicdreams_fairy_companion.ring").equals("Fairy ring") && lang.getOrDefault("screen.cubicdreams_fairy_companion.ring_tip").contains("teleports"), "label and tooltip");
        h.succeed();
    }
}
