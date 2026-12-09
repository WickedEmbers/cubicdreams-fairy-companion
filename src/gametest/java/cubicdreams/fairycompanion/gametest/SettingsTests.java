package cubicdreams.fairycompanion.gametest;

import cubicdreams.fairycompanion.Config;
import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.AlertColors;
import cubicdreams.fairycompanion.entity.FairyEntity;
import cubicdreams.fairycompanion.entity.FairyFx;
import cubicdreams.fairycompanion.entity.FairyManager;
import cubicdreams.fairycompanion.entity.FairyScan;
import cubicdreams.fairycompanion.entity.FairyTraining;
import cubicdreams.fairycompanion.entity.FairyTraining.Prank;
import cubicdreams.fairycompanion.net.PrefsPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import static cubicdreams.fairycompanion.gametest.FairyGameTests.*;

/** 0.32.0: land claims and cheaper block searches (X1), presets (X4), alert colours (X5), fewer particles (X6). */
@GameTestHolder(FairyCompanion.MODID)
@PrefixGameTestTemplate(false)
public final class SettingsTests {
    private static final String ARENA = "arena";

    /** Positions a pretend claim mod protects: it cancels the break event there, as FTB Chunks does in someone else's claim. */
    private static final Set<BlockPos> CLAIMED = ConcurrentHashMap.newKeySet();
    private static boolean listening;

    private static void claim(BlockPos pos) {
        if (!listening) { listening = true; NeoForge.EVENT_BUS.addListener((BlockEvent.BreakEvent e) -> { if (CLAIMED.contains(e.getPos())) e.setCanceled(true); }); }
        CLAIMED.add(pos.immutable());
    }

    // ------------------------------------------------------------------ X1

    @GameTest(template = ARENA, timeoutTicks = 200)
    public static void prankSkipsAClaimedPotAndUsesAFreeOne(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        markHome(p);
        BlockPos near = new BlockPos(9, 0, 8), far = new BlockPos(12, 0, 12);
        h.setBlock(near, Blocks.FLOWER_POT);
        h.setBlock(far, Blocks.FLOWER_POT);
        claim(h.absolutePos(near));
        boolean[] started = {false};
        h.onEachTick(() -> {
            if (!started[0] && h.getTick() >= 2 && h.getTick() < 40 && FairyManager.get(p) != null)
                started[0] = FairyTraining.prank(p, FairyManager.get(p), Prank.POT) == Prank.POT;
        });
        h.runAfterDelay(180, () -> {
            CLAIMED.remove(h.absolutePos(near));
            h.assertTrue(started[0], "the pot prank should start on the free pot");
            h.assertTrue(h.getBlockState(near).is(Blocks.FLOWER_POT), "the claimed pot stays empty (and isn't broken): " + h.getBlockState(near));
            h.assertTrue(h.getBlockState(far).getBlock() instanceof FlowerPotBlock fp && fp.getPotted() != Blocks.AIR, "the free pot gets a flower: " + h.getBlockState(far));
            done(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 200)
    public static void noPrankWhenEveryPotIsClaimed(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        markHome(p);
        BlockPos pot = new BlockPos(10, 0, 9);
        h.setBlock(pot, Blocks.FLOWER_POT);
        claim(h.absolutePos(pot));
        boolean[] started = {false};
        h.onEachTick(() -> {
            if (!started[0] && h.getTick() >= 2 && h.getTick() < 40 && FairyManager.get(p) != null)
                started[0] = FairyTraining.prank(p, FairyManager.get(p), Prank.POT) != null;
        });
        h.runAfterDelay(60, () -> {
            CLAIMED.remove(h.absolutePos(pot));
            h.assertFalse(started[0], "no pot prank in a claim");
            h.assertTrue(h.getBlockState(pot).is(Blocks.FLOWER_POT), "the pot is untouched: " + h.getBlockState(pot));
            done(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 20)
    public static void sectionScanFindsTheSameBlocksAsALoop(GameTestHelper h) {
        clearArena(h);
        BlockPos[] put = {new BlockPos(1, 0, 1), new BlockPos(15, 7, 15), new BlockPos(8, 3, 2), new BlockPos(0, 6, 16)};
        for (BlockPos q : put) h.setBlock(q, Blocks.GOLD_BLOCK);
        h.setBlock(new BlockPos(5, 5, 5), Blocks.IRON_BLOCK);
        BlockPos a = h.absolutePos(new BlockPos(0, 0, 0)), b = h.absolutePos(new BlockPos(16, 8, 16));
        List<BlockPos> scan = new ArrayList<>(), loop = new ArrayList<>();
        FairyScan.box(h.getLevel(), a, b, s -> s.is(Blocks.GOLD_BLOCK), (q, s) -> scan.add(q.immutable()));
        for (BlockPos q : BlockPos.betweenClosed(a, b)) if (h.getLevel().getBlockState(q).is(Blocks.GOLD_BLOCK)) loop.add(q.immutable());
        h.assertTrue(scan.size() == 4 && Set.copyOf(scan).equals(Set.copyOf(loop)), "the scan finds all four gold blocks and nothing else: " + scan);
        h.assertTrue(FairyScan.any(h.getLevel(), a, b, s -> s.is(Blocks.IRON_BLOCK)), "any() finds the iron block");
        h.assertFalse(FairyScan.any(h.getLevel(), a, b, s -> s.is(Blocks.DIAMOND_BLOCK)), "any() finds no diamond block");
        h.succeed();
    }

    // ------------------------------------------------------------------ X4

    @GameTest(template = ARENA, timeoutTicks = 20)
    public static void presetScalesOnlySettingsLeftAtTheirDefault(GameTestHelper h) {
        Config.Preset was = Config.PRESET.get();
        double prank = Config.PRANK_MINUTES.get(), cur = Config.CURIOSITY.get();
        int chat = Config.CHATTER_MINUTES.get();
        try {
            Config.PRANK_MINUTES.set(Config.PRANK_MINUTES.getDefault());
            Config.CURIOSITY.set(Config.CURIOSITY.getDefault());
            Config.CHATTER_MINUTES.set(Config.CHATTER_MINUTES.getDefault());
            Config.PRESET.set(Config.Preset.CALM);
            h.assertTrue(Config.prankMinutes() == 12.0 && Config.chatterMinutes() == 10 && Config.curiosity() == 0.5,
                    "calm: pranks every 12 min, chatter every 10, curiosity 0.5: " + Config.prankMinutes() + " " + Config.chatterMinutes() + " " + Config.curiosity());
            Config.PRESET.set(Config.Preset.CHAOTIC);
            h.assertTrue(Config.prankMinutes() == 2.0 && Config.chatterMinutes() == 3 && Config.curiosity() == 1.5,
                    "chaotic: 2, 3, 1.5: " + Config.prankMinutes() + " " + Config.chatterMinutes() + " " + Config.curiosity());
            Config.PRANK_MINUTES.set(7.0);
            h.assertTrue(Config.prankMinutes() == 7.0, "a value you set yourself wins over the preset: " + Config.prankMinutes());
            Config.PRESET.set(Config.Preset.NORMAL);
            Config.PRANK_MINUTES.set(Config.PRANK_MINUTES.getDefault());
            h.assertTrue(Config.prankMinutes() == 4.0 && Config.chatterMinutes() == 5 && Config.curiosity() == 1.0, "normal: the defaults");
        } finally {
            Config.PRESET.set(was); Config.PRANK_MINUTES.set(prank); Config.CURIOSITY.set(cur); Config.CHATTER_MINUTES.set(chat);
        }
        h.succeed();
    }

    // ------------------------------------------------------------------ X5, X6

    @GameTest(template = ARENA, timeoutTicks = 20)
    public static void colourBlindPaletteSwapsOnlyTheAlertColours(GameTestHelper h) {
        var cb = AlertColors.Palette.COLORBLIND;
        h.assertTrue(AlertColors.map(FairyEntity.ALERT_MONSTER, cb, null) == 0xD55E00, "monster red becomes vermillion");
        h.assertTrue(AlertColors.map(0x1000000 | FairyEntity.ALERT_HAZARD, cb, null) == (0x1000000 | 0xF0E442), "hazard yellow keeps its flag bits");
        h.assertTrue(AlertColors.map(FairyEntity.ALERT_FIND, cb, null) == 0x56B4E9, "find teal becomes sky blue");
        h.assertTrue(AlertColors.map(0x123456, cb, null) == 0x123456, "her own colour stays");
        h.assertTrue(AlertColors.map(FairyEntity.ALERT_FIND, AlertColors.Palette.DEFAULT, null) == FairyEntity.ALERT_FIND, "default changes nothing");
        int[] mine = {AlertColors.parse("#FF00FF"), AlertColors.parse("00FF00"), AlertColors.parse("nonsense")};
        h.assertTrue(AlertColors.map(FairyEntity.ALERT_MONSTER, AlertColors.Palette.CUSTOM, mine) == 0xFF00FF
                && AlertColors.map(FairyEntity.ALERT_FIND, AlertColors.Palette.CUSTOM, mine) == 0xFFFFFF, "custom colours, a bad one shows white");
        h.succeed();
    }

    @GameTest(template = ARENA, timeoutTicks = 20)
    public static void playersWhoAskForFewerParticlesGetAQuarter(GameTestHelper h) {
        ServerPlayer p = player(h, 8, 0, 8);
        try {
            h.assertTrue(FairyFx.count(p, 12) == 12 && FairyFx.color(p, FairyEntity.ALERT_MONSTER) == FairyEntity.ALERT_MONSTER, "no settings sent: as before");
            FairyFx.set(p, new PrefsPayload((byte) AlertColors.Palette.COLORBLIND.ordinal(), 0, 0, 0, true));
            h.assertTrue(FairyFx.count(p, 12) == 3 && FairyFx.count(p, 4) == 1 && FairyFx.count(p, 40) == 10, "a quarter: " + FairyFx.count(p, 12));
            h.assertTrue(FairyFx.count(p, 0) == 0 && FairyFx.count(p, 1) == 1, "a single particle with a set direction stays as it is");
            h.assertTrue(FairyFx.color(p, FairyEntity.ALERT_MONSTER) == 0xD55E00, "trail dots in their colours");
        } finally { FairyFx.forget(p); }
        h.assertTrue(FairyFx.count(p, 12) == 12, "forgotten when they leave");
        done(h, p);
    }
}
