package cubicdreams.fairycompanion.gametest;

import cubicdreams.fairycompanion.Config;
import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.FairyTree;
import cubicdreams.fairycompanion.entity.FairyEntity;
import cubicdreams.fairycompanion.entity.FairyManager;
import cubicdreams.fairycompanion.entity.FairyPranks;
import cubicdreams.fairycompanion.entity.FairyTraining;
import cubicdreams.fairycompanion.entity.FairyTraining.Prank;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

import static cubicdreams.fairycompanion.gametest.FairyGameTests.*;

/** 0.30.0: pranks (P1 to P7) and bond (B1 to B7). */
@GameTestHolder(FairyCompanion.MODID)
@PrefixGameTestTemplate(false)
public final class PrankBondTests {
    private static final String ARENA = "arena";

    /** Tries the prank every tick until it starts (she may be busy for a moment), up to tick {@code until}. */
    private static boolean[] force(GameTestHelper h, ServerPlayer p, Prank pr, int until) {
        boolean[] started = {false};
        h.onEachTick(() -> {
            if (!started[0] && h.getTick() >= 2 && h.getTick() < until && FairyManager.get(p) != null)
                started[0] = FairyTraining.prank(p, FairyManager.get(p), pr) == pr;
        });
        return started;
    }

    private static final Item[] HOTBAR = {Items.STONE, Items.DIRT, Items.OAK_LOG, Items.TORCH, Items.DIAMOND_SWORD, Items.BREAD, Items.COBBLESTONE, Items.SAND, Items.GLASS};

    private static void fillHotbar(ServerPlayer p) {
        for (int i = 0; i < 9; i++) p.getInventory().setItem(i, new ItemStack(HOTBAR[i]));
        p.getInventory().selected = 4;
    }

    private static int moved(ServerPlayer p) {
        int n = 0;
        for (int i = 0; i < 9; i++) if (!p.getInventory().getItem(i).is(HOTBAR[i])) n++;
        return n;
    }

    // ------------------------------------------------------------------ P1 hotbar shuffle

    @GameTest(template = ARENA, timeoutTicks = 200)
    public static void hotbarShuffleSwapsTwoButNeverTheHeldOneAndCaughtPutsThemBack(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        fillHotbar(p);
        boolean[] started = force(h, p, Prank.SHUFFLE, 40);
        boolean[] checked = {false};
        h.onEachTick(() -> {
            if (checked[0] || moved(p) == 0) return;
            checked[0] = true;
            h.assertTrue(moved(p) == 2, "exactly two hotbar slots swapped, not " + moved(p));
            h.assertTrue(p.getInventory().getItem(4).is(Items.DIAMOND_SWORD), "never the item in your hand");
            for (FairyEntity e : FairyManager.all(p)) e.stop(p); // what the stop key does
            FairyTraining.stop(p);
            h.assertTrue(moved(p) == 0, "caught: everything back in place");
        });
        h.runAfterDelay(180, () -> {
            h.assertTrue(started[0], "the shuffle should start");
            h.assertTrue(checked[0], "she should have swapped two items");
            done(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 60)
    public static void noHotbarShuffleInAFight(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        fillHotbar(p);
        hunter(h, new BlockPos(12, 0, 8), p);
        h.runAfterDelay(5, () -> {
            h.assertTrue(FairyTraining.prank(p, FairyManager.get(p), Prank.SHUFFLE) == null, "no shuffle while a monster is after you");
            h.assertTrue(!FairyPranks.seekSafe(p), "and no hide-and-seek either");
            h.killAllEntitiesOfClass(net.minecraft.world.entity.monster.Zombie.class);
            done(h, p);
        });
    }

    // ------------------------------------------------------------------ P2 flower pot

    @GameTest(template = ARENA, timeoutTicks = 200)
    public static void emptyFlowerPotGetsAFlower(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        markHome(p);
        BlockPos pot = new BlockPos(10, 0, 9);
        h.setBlock(pot, Blocks.FLOWER_POT);
        boolean[] started = force(h, p, Prank.POT, 40);
        h.runAfterDelay(180, () -> {
            h.assertTrue(started[0], "the flower pot prank should start");
            var s = h.getBlockState(pot);
            h.assertTrue(s.getBlock() instanceof FlowerPotBlock fp && fp.getPotted() != Blocks.AIR, "the pot should hold a flower now: " + s);
            done(h, p);
        });
    }

    // ------------------------------------------------------------------ P3 hide-and-seek

    /** She hides 4 to 6 blocks away in tests, inside the test's own area (other tests clear theirs). Both seek tests set the same. */
    private static void nearSeek() { FairyPranks.SEEK_MIN = 5; FairyPranks.SEEK_MAX = 6; }

    @GameTest(template = ARENA, timeoutTicks = 200)
    public static void hideAndSeekFoundWhenYouLookAtHerUpClose(GameTestHelper h) {
        clearArena(h);
        nearSeek();
        ServerPlayer p = player(h, 8, 0, 8);
        p.setXRot(-90); // looking at the sky: she can't be found by accident
        summon(p);
        FairyManager.updateLeader(p, q -> q.withHappiness(50));
        boolean[] started = force(h, p, Prank.SEEK, 40);
        int[] before = {-1};
        h.runAfterDelay(50, () -> {
            h.assertTrue(started[0], "hide-and-seek should start under open sky with no danger near");
            FairyEntity f = FairyManager.get(p);
            h.assertTrue(f.isInvisible() && f.isPlaying(), "she's hidden (last game ended: " + FairyPranks.lastSeekEnd + ")");
            double d = f.position().distanceTo(p.position());
            h.assertTrue(d >= 2 && d <= FairyPranks.SEEK_MAX + 3, "she hides a few blocks away, not " + d);
            before[0] = fairy(p).happiness();
            // walk up to her and look right at her
            var at = f.position();
            p.moveTo(at.x + 2.5, at.y - 1, at.z, 0, 0);
            p.lookAt(EntityAnchorArgument.Anchor.EYES, at);
        });
        h.runAfterDelay(80, () -> {
            FairyEntity f = FairyManager.get(p);
            h.assertTrue(!f.isInvisible() && !f.isPlaying(), "found: she shows herself");
            h.assertTrue(fairy(p).happiness() == Math.min(100, before[0] + FairyPranks.SEEK_JOY), "+10 happiness, got " + before[0] + " -> " + fairy(p).happiness());
            done(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 120)
    public static void hideAndSeekStopKeyGivesUpAndNeverInCaves(GameTestHelper h) {
        clearArena(h);
        nearSeek();
        ServerPlayer p = player(h, 8, 0, 8);
        p.setXRot(-90); // looking at the sky: she can't be found by accident
        summon(p);
        FairyManager.updateLeader(p, q -> q.withHappiness(50));
        boolean[] started = force(h, p, Prank.SEEK, 40);
        h.runAfterDelay(50, () -> {
            h.assertTrue(started[0], "hide-and-seek should start");
            for (FairyEntity e : FairyManager.all(p)) e.stop(p);
            FairyTraining.stop(p);
            FairyEntity f = FairyManager.get(p);
            h.assertTrue(!f.isInvisible() && !f.isPlaying(), "the stop key: she gives up and shows herself");
            h.assertTrue(!f.isSulking(), "giving up isn't being caught");
            h.assertTrue(fairy(p).happiness() == 50, "no happiness for giving up");
            // a roof over your head counts as a cave
            for (int x = 5; x <= 11; x++) for (int z = 5; z <= 11; z++) h.setBlock(new BlockPos(x, 4, z), Blocks.STONE);
        });
        // The light engine may still be processing the new roof on a busy test server.
        // Wait for the fixture, then run both original assertions exactly once.
        h.startSequence().thenWaitUntil(() -> {
            h.assertTrue(h.getTick() >= 60 && !p.level().canSeeSky(p.blockPosition().above()), "roof blocks skylight");
        }).thenExecute(() -> {
            h.assertTrue(!FairyPranks.seekSafe(p), "never under a roof");
            h.assertTrue(FairyTraining.prank(p, FairyManager.get(p), Prank.SEEK) == null, "no hide-and-seek in a cave");
            done(h, p);
        });
    }

    // ------------------------------------------------------------------ P4 copycat

    @GameTest(template = ARENA, timeoutTicks = 260)
    public static void copycatDipsWhenYouSneak(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        boolean[] started = force(h, p, Prank.COPYCAT, 40);
        double[] y = {Double.NaN};
        int[] sneakAt = {-1};
        boolean[] dipped = {false};
        h.onEachTick(() -> {
            FairyEntity f = FairyManager.get(p);
            if (!started[0] || f == null) return;
            if (sneakAt[0] < 0) { // wait until she's settled in front of you
                if (f.isPlaying() && Math.abs(f.getY() - FairyPranks.copySpot(p, false).y) < 0.3 && f.position().distanceTo(FairyPranks.copySpot(p, false)) < 0.6) {
                    y[0] = f.getY();
                    sneakAt[0] = (int) h.getTick();
                    p.setShiftKeyDown(true);
                }
                return;
            }
            if (!dipped[0] && f.getY() < y[0] - 0.3) dipped[0] = true;
        });
        h.runAfterDelay(240, () -> {
            h.assertTrue(started[0], "copycat should start");
            h.assertTrue(sneakAt[0] >= 0, "she hovers at your eye height in front of you");
            h.assertTrue(dipped[0], "she dips when you sneak, from " + y[0] + " to " + FairyManager.get(p).getY());
            p.setShiftKeyDown(false);
            h.assertTrue(FairyPranks.copySpot(p, true).y > FairyPranks.copySpot(p, false).y, "and the jump spot is higher");
            done(h, p);
        });
    }

    // ------------------------------------------------------------------ P5 sheep dye

    @GameTest(template = ARENA, timeoutTicks = 260)
    public static void sheepDyeAndCaughtTurnsItWhiteAgain(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        markHome(p);
        Sheep sheep = h.spawnWithNoFreeWill(EntityType.SHEEP, new BlockPos(11, 0, 8));
        sheep.setColor(DyeColor.WHITE);
        boolean[] started = force(h, p, Prank.DYE, 40);
        boolean[] dyed = {false};
        h.onEachTick(() -> {
            if (dyed[0] || sheep.getColor() == DyeColor.WHITE) return;
            dyed[0] = true;
            for (FairyEntity e : FairyManager.all(p)) e.stop(p);
            FairyTraining.stop(p);
            h.assertTrue(sheep.getColor() == DyeColor.WHITE, "caught: the sheep is white again");
        });
        h.runAfterDelay(240, () -> {
            h.assertTrue(started[0] && dyed[0], "she should have dyed the sheep");
            sheep.discard();
            done(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 60)
    public static void noSheepDyeWithNoGriefAndDisabledPranksNeverPlay(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        markHome(p);
        Sheep sheep = h.spawnWithNoFreeWill(EntityType.SHEEP, new BlockPos(11, 0, 8));
        sheep.setColor(DyeColor.WHITE);
        h.runAfterDelay(3, () -> {
            boolean grief = h.getLevel().getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING);
            Config.NO_GRIEF.set(true);
            h.getLevel().getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING).set(false, h.getLevel().getServer());
            try {
                h.assertTrue(FairyTraining.prank(p, FairyManager.get(p), Prank.DYE) == null, "noGrief: sheep stay white");
            } finally {
                Config.NO_GRIEF.set(false);
                h.getLevel().getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING).set(grief, h.getLevel().getServer());
            }
            Config.DISABLED_PRANKS.set(List.of("poke"));
            try {
                h.assertTrue(FairyTraining.prank(p, FairyManager.get(p), Prank.POKE) == null, "a switched-off prank is never played");
            } finally {
                Config.DISABLED_PRANKS.set(List.of());
            }
            sheep.discard();
            done(h, p);
        });
    }

    // ------------------------------------------------------------------ P6 chest shuffle

    @GameTest(template = ARENA, timeoutTicks = 400)
    public static void chestShuffleAndTidyPutsItBack(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        markHome(p);
        BlockPos chest = new BlockPos(10, 0, 8);
        h.setBlock(chest, Blocks.CHEST);
        var be = (ChestBlockEntity) h.getBlockEntity(chest);
        Item[] items = {Items.DIAMOND, Items.COAL, Items.IRON_INGOT, Items.GOLD_INGOT, Items.EMERALD, Items.REDSTONE};
        for (int i = 0; i < items.length; i++) be.setItem(i, new ItemStack(items[i], i + 1));
        boolean[] started = force(h, p, Prank.CHEST, 40);
        boolean[] shuffled = {false};
        h.onEachTick(() -> {
            if (shuffled[0]) return;
            for (int i = 0; i < items.length; i++) if (!be.getItem(i).is(items[i])) { shuffled[0] = true; break; }
        });
        h.runAfterDelay(150, () -> {
            h.assertTrue(started[0] && shuffled[0], "she should have muddled the chest");
            for (int i = 0; i < items.length; i++) h.assertTrue(countIn(be, items[i]) == i + 1, "nothing lost or added: " + items[i]);
            h.assertTrue(FairyPranks.hasSwaps(fairy(p).id()), "she remembers what she swapped");
            FairyManager.updateLeader(p, q -> q.withHappiness(80).withTimer("noprank", now(p) + 99999)); // no new prank in the way of tidying
            teach(p, FairyTree.Branch.COMPANION, 4);
        });
        keepTraining(h, p);
        h.runAfterDelay(380, () -> {
            for (int i = 0; i < items.length; i++)
                h.assertTrue(be.getItem(i).is(items[i]) && be.getItem(i).getCount() == i + 1, "Tidy sorted slot " + i + " back: " + be.getItem(i));
            h.assertTrue(!FairyPranks.hasSwaps(fairy(p).id()), "nothing left to sort");
            done(h, p);
        });
    }

    // ------------------------------------------------------------------ P7 hints

    @GameTest(template = ARENA, timeoutTicks = 60)
    public static void grumpyHintNamesTheCause(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        h.runAfterDelay(3, () -> {
            FairyEntity f = FairyManager.get(p);
            h.assertTrue(FairyPranks.hintCause(p, f).equals("hint_treats"), "just petted, no iron, no broken stone: " + FairyPranks.hintCause(p, f));
            p.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
            p.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
            h.assertTrue(FairyPranks.hintCause(p, f).equals("hint_iron"), "iron: " + FairyPranks.hintCause(p, f));
            h.assertTrue(FairyPranks.hint(p, f), "she says it");
            h.assertTrue(lastSaid(p).contains("hint_iron"), "a line from the iron hints: " + lastSaid(p));
            for (String pool : new String[]{"hint_stone", "hint_iron", "hint_petting", "hint_treats"})
                h.assertTrue(cubicdreams.fairycompanion.entity.FairyChatter.size(pool) >= 3, pool + " needs at least 3 lines");
            done(h, p);
        });
    }

    // ------------------------------------------------------------------ bond helpers

    private static long now(ServerPlayer p) { return p.server.overworld().getGameTime(); }

    private static void metDaysAgo(ServerPlayer p, long days) {
        long at = now(p) - days * 24000L - 10;
        FairyManager.updateLeader(p, q -> q.withExtra(cubicdreams.fairycompanion.entity.FairyMemories.MET_TIME, Long.toString(at)));
    }

    private static List<String> diary(ServerPlayer p) { return cubicdreams.fairycompanion.entity.FairyDiary.entries(fairy(p)); }

    // ------------------------------------------------------------------ B1 milestones

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void milestonesGiveOnePointEachOnceAndGoInTheDiary(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        h.runAfterDelay(3, () -> {
            int bonus = fairy(p).bonusPoints();
            metDaysAgo(p, 8);
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyBond.checkMilestones(p, fairy(p)) == 7, "a week: the 7-day milestone");
            h.assertTrue(fairy(p).bonusPoints() == bonus + 1, "+1 skill point");
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyBond.checkMilestones(p, fairy(p)) == 0, "only once");
            h.assertTrue(diary(p).stream().anyMatch(e -> e.endsWith("|milestone|7")), "in her diary: " + diary(p));
            h.assertTrue(lastSaid(p).contains("milestone_7"), "and she says so: " + lastSaid(p));
            metDaysAgo(p, 400);
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyBond.checkMilestones(p, fairy(p)) == 365, "a fairy long past the rest gets them all at once");
            h.assertTrue(fairy(p).bonusPoints() == bonus + 4, "one point per milestone: " + fairy(p).bonusPoints());
            done(h, p);
        });
    }

    // ------------------------------------------------------------------ B2 likes

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void likesAreHerOwnMakeHerHappierAndShowInTheMenu(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        h.runAfterDelay(3, () -> {
            var id = fairy(p).id();
            String[] a = cubicdreams.fairycompanion.entity.FairyBond.pickLikes(id), b = cubicdreams.fairycompanion.entity.FairyBond.pickLikes(id);
            h.assertTrue(java.util.Arrays.equals(a, b), "the same likes every time for her");
            String[] l = cubicdreams.fairycompanion.entity.FairyBond.likes(p, fairy(p));
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyBond.PLACES.containsKey(l[0]) && cubicdreams.fairycompanion.entity.FairyBond.TIMES.contains(l[1])
                    && cubicdreams.fairycompanion.entity.FairyBond.grossType(l[2]) != null, "a place, a time and a mob: " + String.join(",", l));
            h.assertTrue(fairy(p).extra("like_place").equals(l[0]), "saved in her profile");
            // her favourite time is now, her favourite place is somewhere else
            String time = cubicdreams.fairycompanion.entity.FairyBond.timeOfDay(p.level());
            FairyManager.updateLeader(p, q -> q.withExtra("like_time", time).withExtra("like_place", "mushroom").withHappiness(50)
                    .withTimer("like_said", now(p) + 99999));
            cubicdreams.fairycompanion.entity.FairyBond.tickSecond(p);
            h.assertTrue(fairy(p).happiness() == 51, "+1 at her favourite time of day, got " + fairy(p).happiness());
            String[] bond = cubicdreams.fairycompanion.net.FairyMenuPayload.bond(p, fairy(p)).split("\t", -1);
            h.assertTrue(bond.length == 7 && bond[1].equals("mushroom") && bond[2].equals(time) && !bond[3].isEmpty(), "the menu shows it: " + String.join("|", bond));
            for (String k : cubicdreams.fairycompanion.entity.FairyBond.PLACES.keySet())
                h.assertTrue(net.minecraft.locale.Language.getInstance().has("like.cubicdreams_fairy_companion.place." + k), "place name: " + k);
            done(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void sheSaysEwNearHerGrossMob(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        var mob = h.spawnWithNoFreeWill(EntityType.SILVERFISH, new BlockPos(11, 0, 8));
        h.runAfterDelay(3, () -> {
            FairyManager.updateLeader(p, q -> q.withExtra("like_place", "mushroom").withExtra("like_time", "x").withExtra("gross", "minecraft:silverfish"));
            cubicdreams.fairycompanion.entity.FairyBond.tickSecond(p);
            h.assertTrue(lastSaid(p).contains(".gross."), "ew: " + lastSaid(p));
            h.assertTrue(!fairy(p).ready("gross_said", now(p)), "not again for a while");
            mob.discard();
            done(h, p);
        });
    }

    // ------------------------------------------------------------------ B3 diary

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void diaryCopiesIntoAWrittenBook(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        h.runAfterDelay(3, () -> {
            var id = fairy(p).id();
            for (int i = 0; i < 70; i++) cubicdreams.fairycompanion.entity.FairyDiary.add(p, id, "seek");
            h.assertTrue(diary(p).size() == cubicdreams.fairycompanion.entity.FairyDiary.MAX, "at most " + cubicdreams.fairycompanion.entity.FairyDiary.MAX + " entries: " + diary(p).size());
            h.assertTrue(diary(p).get(0).contains("|start") || diary(p).get(0).contains("|met"), "the first entry stays: " + diary(p).get(0));
            var msg = cubicdreams.fairycompanion.entity.FairyDiary.copy(p, fairy(p));
            h.assertTrue(msg.getString().contains("book and quill"), "no book and quill: " + msg.getString());
            p.getInventory().setItem(3, new ItemStack(Items.WRITABLE_BOOK));
            cubicdreams.fairycompanion.entity.FairyDiary.copy(p, fairy(p));
            ItemStack book = p.getInventory().getItem(3);
            h.assertTrue(book.is(Items.WRITTEN_BOOK), "the book and quill became her diary: " + book);
            var content = book.get(net.minecraft.core.component.DataComponents.WRITTEN_BOOK_CONTENT);
            h.assertTrue(content != null && content.pages().size() >= 20, "pages: " + (content == null ? 0 : content.pages().size()));
            String first = content.pages().get(1).raw().getString();
            h.assertTrue(first.startsWith("Day ") && !first.contains("diary.cubicdreams_fairy_companion"), "written out in words: " + first);
            for (String k : cubicdreams.fairycompanion.entity.FairyDiary.KINDS)
                h.assertTrue(net.minecraft.locale.Language.getInstance().has("diary.cubicdreams_fairy_companion." + k), "diary line: " + k);
            done(h, p);
        });
    }

    // ------------------------------------------------------------------ B4 pals

    @GameTest(template = ARENA, timeoutTicks = 320)
    public static void palsBecomeFriendsOrRivalsAndRivalsRace(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        FairyManager.befriend(p, 0x8AF0E6);
        int form = cubicdreams.fairycompanion.entity.FairyPals.FORM_MINUTES;
        net.minecraft.world.entity.item.ItemEntity[] drop = {null};
        h.runAfterDelay(3, () -> {
            var all = FairyManager.all(p);
            h.assertTrue(all.size() == 2, "two fairies out");
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyPals.rivals(cubicdreams.fairycompanion.data.FairyProfile.Trait.BOLD, cubicdreams.fairycompanion.data.FairyProfile.Trait.BOLD), "two Bold fairies are rivals");
            h.assertTrue(!cubicdreams.fairycompanion.entity.FairyPals.rivals(cubicdreams.fairycompanion.data.FairyProfile.Trait.SHY, cubicdreams.fairycompanion.data.FairyProfile.Trait.DREAMY), "Shy and Dreamy get along");
            for (FairyEntity e : all) FairyManager.updateFairy(p, e.getProfileId(), q -> q.withTrait(cubicdreams.fairycompanion.data.FairyProfile.Trait.BOLD));
            cubicdreams.fairycompanion.entity.FairyPals.FORM_MINUTES = 1;
            try { cubicdreams.fairycompanion.entity.FairyPals.minute(p); } finally { cubicdreams.fairycompanion.entity.FairyPals.FORM_MINUTES = form; }
            var d = p.getData(FairyCompanion.FAIRY_DATA);
            var a = d.profile(all.get(0).getProfileId());
            h.assertTrue(all.get(1).getProfileId().equals(cubicdreams.fairycompanion.entity.FairyPals.rival(a)), "they became rivals");
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyPals.friend(a) == null, "not best friends too");
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyDiary.entries(a).stream().anyMatch(e -> e.contains("|rival|")), "in her diary");
            cubicdreams.fairycompanion.entity.FairyPals.lastWinner = null;
            drop[0] = new net.minecraft.world.entity.item.ItemEntity(h.getLevel(), p.getX() + 3, p.getY(), p.getZ() + 2, new ItemStack(Items.APPLE));
            drop[0].setNoGravity(true);
            drop[0].setPickUpDelay(32767);
            h.getLevel().addFreshEntity(drop[0]);
        });
        boolean[] raced = {false};
        h.onEachTick(() -> { // once both are free; again if something cut the race short (a monster from a neighbouring test)
            var all = FairyManager.all(p);
            if (drop[0] == null || h.getTick() >= 240 || all.size() != 2 || cubicdreams.fairycompanion.entity.FairyPals.lastWinner != null) return;
            if (!all.get(0).isPlaying() && !all.get(1).isPlaying() && cubicdreams.fairycompanion.entity.FairyPals.race(p, all.get(0), all.get(1))) raced[0] = true;
        });
        h.runAfterDelay(290, () -> {
            h.assertTrue(raced[0], "a race to the apple");
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyPals.lastWinner != null, "someone won the race");
            h.assertTrue(drop[0].isAlive(), "and left the apple for you");
            drop[0].discard();
            done(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 100)
    public static void bestFriendsFlyALoopTogether(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        FairyManager.befriend(p, 0x8AF0E6);
        boolean[] friends = {false}, looped = {false};
        h.runAfterDelay(3, () -> {
            var all = FairyManager.all(p);
            FairyManager.updateFairy(p, all.get(0).getProfileId(), q -> q.withTrait(cubicdreams.fairycompanion.data.FairyProfile.Trait.SHY));
            FairyManager.updateFairy(p, all.get(1).getProfileId(), q -> q.withTrait(cubicdreams.fairycompanion.data.FairyProfile.Trait.DREAMY));
            var d = p.getData(FairyCompanion.FAIRY_DATA);
            h.assertTrue("friend".equals(cubicdreams.fairycompanion.entity.FairyPals.form(p, d.profile(all.get(0).getProfileId()), d.profile(all.get(1).getProfileId()))), "best friends");
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyPals.partner(p, all.get(0), all) == all.get(1), "she talks to her best friend first");
            friends[0] = true;
        });
        h.onEachTick(() -> { // once both are free
            if (!friends[0] || looped[0] || h.getTick() >= 60) return;
            var all = FairyManager.all(p);
            looped[0] = cubicdreams.fairycompanion.entity.FairyPals.loop(p, all.get(0), all.get(1));
            if (looped[0]) h.assertTrue(all.get(0).isPlaying() && all.get(1).isPlaying(), "both fly it");
        });
        h.runAfterDelay(70, () -> {
            h.assertTrue(looped[0], "a loop together");
            done(h, p);
        });
    }

    // ------------------------------------------------------------------ B5 dreams

    @GameTest(template = ARENA, timeoutTicks = 200)
    public static void dreamToldAfterSleepingThrough(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        h.runAfterDelay(3, () -> cubicdreams.fairycompanion.entity.FairyBond.sleptThrough(p));
        h.runAfterDelay(60, () -> {
            cubicdreams.fairycompanion.entity.FairyBond.tickSecond(p);
            h.assertTrue(!lastSaid(p).contains(".dream"), "not straight away");
        });
        h.runAfterDelay(120, () -> {
            cubicdreams.fairycompanion.entity.FairyBond.tickSecond(p);
            h.assertTrue(lastSaid(p).contains(".dream"), "a dream: " + lastSaid(p));
            h.assertTrue(diary(p).stream().anyMatch(e -> e.contains("|dream|")), "and it goes in her diary");
            done(h, p);
        });
    }

    // ------------------------------------------------------------------ B6 weather moods

    @GameTest(template = ARENA, timeoutTicks = 20)
    public static void weatherMoodsByTrait(GameTestHelper h) {
        var T = cubicdreams.fairycompanion.data.FairyProfile.Trait.values();
        for (var t : T) for (String w : new String[]{"rain", "thunder", "snow"}) {
            int j = cubicdreams.fairycompanion.entity.FairyBond.weatherJoy(t, w);
            h.assertTrue(Math.abs(j) <= 1, "at most 1: " + t + " " + w);
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyChatter.size("weather_" + w + "_" + t.key()) >= 3, "lines for " + t + " in " + w);
        }
        h.assertTrue(cubicdreams.fairycompanion.entity.FairyBond.weatherJoy(cubicdreams.fairycompanion.data.FairyProfile.Trait.DREAMY, "rain") == 1, "Dreamy loves rain");
        h.assertTrue(cubicdreams.fairycompanion.entity.FairyBond.weatherJoy(cubicdreams.fairycompanion.data.FairyProfile.Trait.SHY, "thunder") == -1, "Shy fears thunder");
        h.assertTrue(cubicdreams.fairycompanion.entity.FairyBond.weatherJoy(cubicdreams.fairycompanion.data.FairyProfile.Trait.BOLD, "thunder") == 1, "Bold loves it");
        var q = cubicdreams.fairycompanion.data.FairyProfile.create(net.minecraft.util.RandomSource.create(1));
        h.assertTrue(cubicdreams.fairycompanion.entity.FairyBond.lovesRain(q.withTrait(cubicdreams.fairycompanion.data.FairyProfile.Trait.DREAMY)), "rain doesn't make a Dreamy fairy unhappy");
        h.assertTrue(!cubicdreams.fairycompanion.entity.FairyBond.lovesRain(q.withTrait(cubicdreams.fairycompanion.data.FairyProfile.Trait.BOLD)), "it still does for the others");
        h.succeed();
    }

    @GameTest(template = ARENA, timeoutTicks = 20)
    public static void everyBondPoolHasAtLeastThreeLines(GameTestHelper h) {
        java.util.List<String> thin = new java.util.ArrayList<>();
        java.util.List<String> pools = new java.util.ArrayList<>(List.of("like_place", "gross", "dream", "dream_place", "dream_boss", "date_newyear", "date_halloween",
                "date_midwinter", "date_anniversary", "date_anniversary_more", "pal_new_friend", "pal_new_rival", "pal_friend", "pal_rival", "pal_race_win"));
        for (int m : cubicdreams.fairycompanion.entity.FairyBond.MILESTONES) pools.add("milestone_" + m);
        for (String t : cubicdreams.fairycompanion.entity.FairyBond.TIMES) pools.add("like_time_" + t);
        for (String pool : pools) if (cubicdreams.fairycompanion.entity.FairyChatter.size(pool) < 3) thin.add(pool);
        h.assertTrue(thin.isEmpty(), "pools with fewer than 3 lines: " + thin);
        h.succeed();
    }

    // ------------------------------------------------------------------ B7 special dates

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void specialDatesOncePerDay(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        var real = cubicdreams.fairycompanion.entity.FairyBond.TODAY;
        h.runAfterDelay(3, () -> {
            try {
                var q = fairy(p).withExtra("met_date", "2025-03-04");
                h.assertTrue("anniversary".equals(cubicdreams.fairycompanion.entity.FairyBond.specialDate(q, java.time.LocalDate.of(2026, 3, 4))), "a year after we met");
                h.assertTrue(cubicdreams.fairycompanion.entity.FairyBond.specialDate(q, java.time.LocalDate.of(2025, 3, 4)) == null, "not on the day itself");
                h.assertTrue("newyear".equals(cubicdreams.fairycompanion.entity.FairyBond.specialDate(q, java.time.LocalDate.of(2027, 1, 1))), "New Year");
                h.assertTrue("midwinter".equals(cubicdreams.fairycompanion.entity.FairyBond.specialDate(q, java.time.LocalDate.of(2026, 12, 21))), "midwinter");
                h.assertTrue(cubicdreams.fairycompanion.entity.FairyBond.specialDate(q, java.time.LocalDate.of(2026, 7, 1)) == null, "an ordinary day");
                cubicdreams.fairycompanion.entity.FairyBond.TODAY = () -> java.time.LocalDate.of(2026, 10, 31);
                FairyManager.updateLeader(p, x -> x.withExtra("met_date", "2026-01-15").withExtra("like_place", "mushroom").withExtra("like_time", "x"));
                cubicdreams.fairycompanion.entity.FairyBond.tickSecond(p);
                h.assertTrue(lastSaid(p).contains("date_halloween"), "Halloween: " + lastSaid(p));
                h.assertTrue(fairy(p).extra("date_said").equals("2026-10-31"), "said today");
                cubicdreams.fairycompanion.entity.FairyBond.tickSecond(p);
                h.assertTrue(said(p).stream().filter(s -> s.contains("date_")).count() == 1, "only once a day");
                cubicdreams.fairycompanion.entity.FairyBond.TODAY = () -> java.time.LocalDate.of(2028, 1, 15);
                cubicdreams.fairycompanion.entity.FairyBond.tickSecond(p);
                h.assertTrue(lastSaid(p).contains("date_anniversary_more"), "two years: " + lastSaid(p));
            } finally {
                cubicdreams.fairycompanion.entity.FairyBond.TODAY = real;
            }
            done(h, p);
        });
    }
}
