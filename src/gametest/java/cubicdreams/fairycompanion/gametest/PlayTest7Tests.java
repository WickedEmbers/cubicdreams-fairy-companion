package cubicdreams.fairycompanion.gametest;

import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.block.FairyHomeLife;
import cubicdreams.fairycompanion.block.FairyHouseBlockEntity;
import cubicdreams.fairycompanion.data.FairyProfile;
import cubicdreams.fairycompanion.data.FairyTree;
import cubicdreams.fairycompanion.entity.FairyEvents;
import cubicdreams.fairycompanion.entity.FairyManager;
import cubicdreams.fairycompanion.entity.FairyQuests;
import cubicdreams.fairycompanion.entity.WildFairyEntity;
import cubicdreams.fairycompanion.net.HouseMenuPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

import static cubicdreams.fairycompanion.gametest.FairyGameTests.*;

/** 1.3.0: favourite jobs, the brewer, musician and scholar, Fairy Pie and Tea, home moments, the house menu, the fetch quest and random events. */
@GameTestHolder(FairyCompanion.MODID)
@PrefixGameTestTemplate(false)
public final class PlayTest7Tests {
    private static final String ARENA = "arena";
    private static final BlockPos HOUSE = new BlockPos(8, 0, 8), CHEST = new BlockPos(9, 0, 8);

    /** A house with one parked fairy (job given, or her favourite), a chest beside it. @return her id. */
    private static UUID home(GameTestHelper h, ServerPlayer p, FairyHomeLife.Job job, FairyProfile.Trait trait) {
        summon(p);
        FairyManager.befriend(p, 0x8AF0E6);
        var d = p.getData(FairyCompanion.FAIRY_DATA);
        UUID id = d.outIds().size() > 1 ? d.outIds().get(1) : d.roster().get(d.roster().size() - 1).id();
        p.setData(FairyCompanion.FAIRY_DATA, d.withOut(id, false));
        FairyManager.ensure(p);
        FairyManager.updateFairy(p, id, q -> {
            FairyProfile r = q.withTrait(trait);
            return job == null ? r : r.withExtra("job", job.key());
        });
        h.setBlock(HOUSE, cubicdreams.fairycompanion.block.FairyBlocks.FAIRY_HOUSE.get());
        be(h).setOwner(p.getUUID());
        be(h).jobsForTests = true;
        cubicdreams.fairycompanion.entity.FairyHouse.placed(p, h.getLevel(), h.absolutePos(HOUSE));
        h.setBlock(CHEST, Blocks.CHEST);
        return id;
    }

    private static FairyHouseBlockEntity be(GameTestHelper h) { return (FairyHouseBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(HOUSE)); }
    private static ChestBlockEntity chest(GameTestHelper h) { return (ChestBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(CHEST)); }
    private static FairyProfile prof(ServerPlayer p, UUID id) { return p.getData(FairyCompanion.FAIRY_DATA).profile(id); }
    private static String pos(GameTestHelper h) { return Long.toString(h.absolutePos(HOUSE).asLong()); }

    // ------------------------------------------------------------------ jobs

    @GameTest(template = ARENA, timeoutTicks = 60)
    public static void herFavouriteJobComesFromHerTraitAndGetsAnExtraGo(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 2, 0, 2);
        UUID id = home(h, p, null, FairyProfile.Trait.DREAMY);
        for (int x = 6; x <= 8; x++) {
            h.setBlock(new BlockPos(x, -1, 5), Blocks.FARMLAND);
            h.setBlock(new BlockPos(x, 0, 5), Blocks.WHEAT);
        }
        h.runAfterDelay(2, () -> {
            h.assertTrue(FairyHomeLife.job(prof(p, id)) == FairyHomeLife.Job.GARDENER && FairyHomeLife.favourite(prof(p, id)) == FairyHomeLife.Job.GARDENER, "dreamy: a gardener");
            for (FairyProfile.Trait t : FairyProfile.Trait.values()) h.assertTrue(FairyHomeLife.favourite(prof(p, id).withTrait(t)) != FairyHomeLife.Job.COOK, "never the cook");
            be(h).refresh(h.getLevel());
            be(h).chore(h.getLevel());
            h.assertTrue(be(h).today(FairyHomeLife.GROWN) == 2, "two goes at her favourite: " + be(h).today(FairyHomeLife.GROWN));
            done(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 60)
    public static void companionThreeDoesOneMoreChore(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 2, 0, 2);
        UUID id = home(h, p, FairyHomeLife.Job.FARMER, FairyProfile.Trait.SHY);
        FairyManager.updateFairy(p, id, q -> { while (q.tier(FairyTree.Branch.COMPANION) < 3) q = q.addBonusPoints(1).learn(FairyTree.Branch.COMPANION); return q; });
        for (int x = 6; x <= 8; x++) {
            h.setBlock(new BlockPos(x, -1, 5), Blocks.FARMLAND);
            h.setBlock(new BlockPos(x, 0, 5), Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 7));
        }
        h.runAfterDelay(2, () -> {
            be(h).refresh(h.getLevel());
            be(h).chore(h.getLevel());
            h.assertTrue(be(h).today(FairyHomeLife.HARVESTED) == 2, "her job and one more: " + be(h).today(FairyHomeLife.HARVESTED));
            done(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 60)
    public static void theBrewerMakesFairyTeaFromThePantry(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 2, 0, 2);
        home(h, p, FairyHomeLife.Job.BREWER, FairyProfile.Trait.SHY);
        h.runAfterDelay(2, () -> {
            be(h).refresh(h.getLevel());
            chest(h).setItem(0, new ItemStack(Items.POPPY));
            chest(h).setItem(1, new ItemStack(Items.SWEET_BERRIES));
            chest(h).setItem(2, new ItemStack(Items.GLASS_BOTTLE));
            be(h).chore(h.getLevel());
            h.assertTrue(chest(h).countItem(FairyCompanion.FAIRY_TEA.get()) == 0, "no brewing stand or cauldron, no tea");
            h.setBlock(new BlockPos(6, 0, 10), Blocks.BREWING_STAND);
            be(h).chore(h.getLevel());
            h.assertTrue(chest(h).countItem(FairyCompanion.FAIRY_TEA.get()) == 1 && chest(h).countItem(Items.GLASS_BOTTLE) == 0
                    && chest(h).countItem(Items.POPPY) == 0 && chest(h).countItem(Items.SWEET_BERRIES) == 0, "a cup of Fairy Tea");
            h.assertTrue(be(h).today(FairyHomeLife.BREWED) == 1, "counted");
            done(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 60)
    public static void theMusicianPlaysADiscAndPutsItBack(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 2, 0, 2);
        home(h, p, FairyHomeLife.Job.MUSICIAN, FairyProfile.Trait.SHY);
        BlockPos jb = new BlockPos(6, 0, 10);
        h.setBlock(jb, Blocks.JUKEBOX);
        h.runAfterDelay(2, () -> {
            be(h).refresh(h.getLevel());
            chest(h).setItem(0, new ItemStack(Items.MUSIC_DISC_CAT));
            be(h).chore(h.getLevel());
            var j = (JukeboxBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(jb));
            h.assertTrue(j.getTheItem().is(Items.MUSIC_DISC_CAT) && chest(h).countItem(Items.MUSIC_DISC_CAT) == 0, "the disc is in the jukebox");
            h.assertTrue(be(h).today(FairyHomeLife.PLAYED) == 1, "counted");
            be(h).chore(h.getLevel());
            h.assertTrue(be(h).today(FairyHomeLife.PLAYED) == 1, "she waits while it plays");
            j.getSongPlayer().stop(h.getLevel(), j.getBlockState()); // the song is over
            be(h).chore(h.getLevel());
            h.assertTrue(be(h).today(FairyHomeLife.PLAYED) == 1 && j.getTheItem().isEmpty() && chest(h).countItem(Items.MUSIC_DISC_CAT) == 1, "back in the pantry, and a long pause (1.3.2)");
            be(h).songDueForTests(); // half an hour later
            be(h).chore(h.getLevel());
            h.assertTrue(be(h).today(FairyHomeLife.PLAYED) == 2 && j.getTheItem().is(Items.MUSIC_DISC_CAT), "then she plays again");
            j.setTheItem(ItemStack.EMPTY); // you took it
            be(h).chore(h.getLevel());
            h.assertTrue(chest(h).countItem(Items.MUSIC_DISC_CAT) == 0, "nothing made up out of thin air");
            done(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 60)
    public static void theScholarLeavesOneNoteADay(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 2, 0, 2);
        home(h, p, FairyHomeLife.Job.SCHOLAR, FairyProfile.Trait.SHY);
        h.setBlock(new BlockPos(6, 0, 10), Blocks.LECTERN);
        h.runAfterDelay(2, () -> {
            be(h).refresh(h.getLevel());
            be(h).chore(h.getLevel());
            be(h).chore(h.getLevel());
            ItemStack note = ItemStack.EMPTY;
            int notes = 0;
            for (int i = 0; i < chest(h).getContainerSize(); i++) { // the house's own daily note is paper too
                ItemStack s = chest(h).getItem(i);
                if (s.is(Items.PAPER) && !FairyHouseBlockEntity.isNote(s)) { note = s; notes += s.getCount(); }
            }
            h.assertTrue(notes == 1 && be(h).today(FairyHomeLife.NOTES) == 1, "one scholar's note today: " + notes);
            var lore = note.get(net.minecraft.core.component.DataComponents.LORE);
            h.assertTrue(lore != null && lore.lines().size() == 2, "with something she heard, and her name");
            done(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 60)
    public static void theCookBakesFairyPieAndItIsATreat(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 2, 0, 2);
        home(h, p, FairyHomeLife.Job.COOK, FairyProfile.Trait.SHY);
        h.setBlock(new BlockPos(10, 0, 6), Blocks.SMOKER);
        h.runAfterDelay(2, () -> {
            be(h).refresh(h.getLevel());
            chest(h).setItem(0, new ItemStack(Items.SWEET_BERRIES));
            chest(h).setItem(1, new ItemStack(Items.SUGAR));
            chest(h).setItem(2, new ItemStack(Items.EGG));
            chest(h).setItem(3, new ItemStack(Items.WHEAT, FairyHomeLife.KEEP_WHEAT + 1));
            be(h).chore(h.getLevel());
            h.assertTrue(chest(h).countItem(FairyCompanion.FAIRY_PIE.get()) == 1, "a Fairy Pie");
            h.assertTrue(chest(h).countItem(Items.WHEAT) == FairyHomeLife.KEEP_WHEAT, "and the animals' wheat is left");
            ItemStack pie = new ItemStack(FairyCompanion.FAIRY_PIE.get());
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyEntity.isTreat(pie), "your fairy takes it as a treat");
            h.assertTrue(pie.get(net.minecraft.core.component.DataComponents.FOOD) != null, "and you can eat it");
            done(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void fairyTeaHealsAndGivesTheBottleBack(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 4, 0, 4);
        ItemStack tea = new ItemStack(FairyCompanion.FAIRY_TEA.get());
        ItemStack left = tea.getItem().finishUsingItem(tea, h.getLevel(), p);
        h.assertTrue(p.hasEffect(net.minecraft.world.effect.MobEffects.REGENERATION), "Regeneration");
        h.assertTrue(left.is(Items.GLASS_BOTTLE), "an empty bottle back");
        done(h, p);
    }

    // ------------------------------------------------------------------ home moments and the skills at home

    @GameTest(template = ARENA, timeoutTicks = 60)
    public static void atDuskTheyLightCandlesAndLeaveAFlowerOnYourBed(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 2, 0, 2);
        home(h, p, FairyHomeLife.Job.HELPER, FairyProfile.Trait.SHY);
        h.setBlock(new BlockPos(6, 0, 6), Blocks.CANDLE);
        BlockPos bed = h.absolutePos(new BlockPos(12, 0, 12));
        h.setBlock(new BlockPos(12, 0, 12), Blocks.RED_BED);
        p.setRespawnPosition(h.getLevel().dimension(), bed, 0, true, false);
        h.runAfterDelay(2, () -> {
            be(h).refresh(h.getLevel());
            int lit = be(h).dusk(h.getLevel(), 1);
            h.assertTrue(lit >= 1 && h.getLevel().getBlockState(h.absolutePos(new BlockPos(6, 0, 6))).getValue(net.minecraft.world.level.block.CandleBlock.LIT), "the candle is lit (a neighbouring test may add one): " + lit + ", lamp " + FairyHomeLife.lampAt(h.getLevel(), h.absolutePos(new BlockPos(6, 0, 6))));
            var flowers = h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new AABB(bed).inflate(2), e -> e.getTags().contains(FairyHomeLife.BED_FLOWER));
            h.assertTrue(flowers.size() == 1, "a flower on your bed");
            be(h).dusk(h.getLevel(), 2);
            flowers = h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new AABB(bed).inflate(2), e -> e.getTags().contains(FairyHomeLife.BED_FLOWER) && e.isAlive());
            h.assertTrue(flowers.size() == 1, "yesterday's flower makes way for today's");
            be(h).party(h.getLevel(), 2); // the full-moon dance runs without trouble
            flowers.forEach(net.minecraft.world.entity.Entity::discard);
            done(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 60)
    public static void healingThreeAtHomeGivesAWelcomeRegeneration(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 2, 0, 2);
        UUID id = home(h, p, FairyHomeLife.Job.HELPER, FairyProfile.Trait.SHY);
        FairyManager.updateFairy(p, id, q -> { while (q.tier(FairyTree.Branch.HEALING) < 3) q = q.addBonusPoints(1).learn(FairyTree.Branch.HEALING); return q; });
        h.runAfterDelay(2, () -> {
            be(h).refresh(h.getLevel());
            be(h).welcome(h.getLevel());
            be(h).forgetLastNear(h.getLevel().getGameTime() - FairyHouseBlockEntity.AWAY_TICKS - 20);
            h.assertTrue(be(h).welcome(h.getLevel()), "welcome home");
            h.assertTrue(p.hasEffect(net.minecraft.world.effect.MobEffects.REGENERATION), "with a little Regeneration");
            done(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void theHouseIsAPlaceToGuideYouTo(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 2, 0, 2);
        home(h, p, null, FairyProfile.Trait.SHY);
        var g = cubicdreams.fairycompanion.entity.FairyPlaces.resolve(p, "house");
        h.assertTrue(g != null && g.pos().equals(h.absolutePos(HOUSE)), "Home: your fairy house");
        done(h, p);
    }

    // ------------------------------------------------------------------ the house menu

    @GameTest(template = ARENA, timeoutTicks = 60)
    public static void theHouseMenuChangesJobsAndTakesFairiesOutAndHome(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 4, 0, 4);
        UUID id = home(h, p, null, FairyProfile.Trait.BOLD);
        h.runAfterDelay(2, () -> {
            var rows = HouseMenuPayload.rows(p, h.absolutePos(HOUSE));
            String mine = rows.stream().filter(r -> r.startsWith(id + "\t")).findFirst().orElse("");
            String[] a = mine.split("\t");
            h.assertTrue(a.length == 8 && a[7].equals("here") && a[3].equals("home") && a[4].equals("guard") && a[5].equals("guard"), "at home, a guard by nature: " + mine);
            HouseMenuPayload.handle(p, pos(h) + "|job|" + id + "|scholar");
            h.assertTrue(FairyHomeLife.job(prof(p, id)) == FairyHomeLife.Job.SCHOLAR, "now a scholar");
            HouseMenuPayload.handle(p, pos(h) + "|job|" + id + "|dragon");
            h.assertTrue(FairyHomeLife.job(prof(p, id)) == FairyHomeLife.Job.SCHOLAR, "no such job: nothing changes");
            HouseMenuPayload.handle(p, pos(h) + "|out|" + id + "|");
            h.assertTrue(p.getData(FairyCompanion.FAIRY_DATA).outIds().contains(id), "taken out");
            HouseMenuPayload.handle(p, pos(h) + "|home|" + id + "|");
            h.assertTrue(!p.getData(FairyCompanion.FAIRY_DATA).outIds().contains(id), "sent home");
            move(h, p, net.minecraft.world.phys.Vec3.atCenterOf(h.absolutePos(new BlockPos(8, 0, 8))).add(30, 0, 0));
            HouseMenuPayload.handle(p, pos(h) + "|job|" + id + "|farmer");
            h.assertTrue(FairyHomeLife.job(prof(p, id)) == FairyHomeLife.Job.SCHOLAR, "only from up close");
            h.assertTrue(HouseMenuPayload.mine(p, h.absolutePos(HOUSE)) == null, "too far");
            move(h, p, net.minecraft.world.phys.Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(4, 0, 4))));
            be(h).setOwner(UUID.randomUUID());
            HouseMenuPayload.handle(p, pos(h) + "|job|" + id + "|farmer");
            h.assertTrue(FairyHomeLife.job(prof(p, id)) == FairyHomeLife.Job.SCHOLAR, "only your own house");
            HouseMenuPayload.handle(p, "garbage");
            HouseMenuPayload.handle(p, pos(h) + "|job|not-a-uuid|farmer");
            done(h, p);
        });
    }

    // ------------------------------------------------------------------ fetch me three things

    @GameTest(template = ARENA, timeoutTicks = 80)
    public static void fetchMeThreeThingsWantsNewOnesAndPaysATreat(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        h.setBlock(new BlockPos(3, 0, 3), Blocks.SAND);
        h.setBlock(new BlockPos(13, 0, 3), Blocks.GRAVEL);
        h.setBlock(new BlockPos(3, 0, 13), Blocks.CLAY);
        h.runAfterDelay(2, () -> {
            int range = FairyQuests.FETCH_RANGE;
            FairyQuests.FETCH_RANGE = 8; // just the arena
            boolean ok = FairyQuests.startFetch(p, FairyManager.get(p));
            FairyQuests.FETCH_RANGE = range;
            h.assertTrue(ok, "she asks");
            var q = FairyQuests.of(p);
            h.assertTrue(q != null && q.kind.equals("fetch") && q.wants.size() == 3 && q.wants.stream().distinct().count() == 3, "three different things");
            FairyQuests.tickSecond(p);
            h.assertTrue(FairyQuests.of(p) != null, "not yet");
            for (int i = 0; i < 2; i++) p.getInventory().add(new ItemStack(q.wants.get(i)));
            FairyQuests.tickSecond(p);
            h.assertTrue(FairyQuests.of(p) != null && q.got[0] && q.got[1] && !q.got[2], "two of three");
            p.getInventory().add(new ItemStack(q.wants.get(2), 2));
            FairyQuests.tickSecond(p);
            h.assertTrue(FairyQuests.of(p) == null, "all three: done");
            h.assertTrue(p.getInventory().countItem(FairyCompanion.FAIRY_TREAT.get()) == 1, "a Fairy Treat");
            h.assertTrue(p.getInventory().countItem(q.wants.get(0)) == 0 && p.getInventory().countItem(q.wants.get(2)) == 1, "she took one of each");
            done(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 80)
    public static void thingsYouAlreadyHadDontCountForTheFetchQuest(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        h.setBlock(new BlockPos(3, 0, 3), Blocks.SAND);
        h.setBlock(new BlockPos(13, 0, 3), Blocks.GRAVEL);
        h.setBlock(new BlockPos(3, 0, 13), Blocks.CLAY);
        for (var it : java.util.List.of(Items.SAND, Items.FLINT, Items.CLAY_BALL, Items.COBBLESTONE)) p.getInventory().add(new ItemStack(it, 5));
        h.runAfterDelay(2, () -> {
            int range = FairyQuests.FETCH_RANGE;
            FairyQuests.FETCH_RANGE = 8;
            boolean ok = FairyQuests.startFetch(p, FairyManager.get(p));
            FairyQuests.FETCH_RANGE = range;
            h.assertTrue(ok, "she asks");
            FairyQuests.tickSecond(p);
            h.assertTrue(FairyQuests.of(p) != null, "she wants new ones");
            FairyQuests.end(p, false);
            done(h, p);
        });
    }

    // ------------------------------------------------------------------ random events

    @GameTest(template = ARENA, timeoutTicks = 80)
    public static void sneakingUpOnATeaPartyGetsYouACup(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 4, 0, 4);
        summon(p);
        BlockPos at = h.absolutePos(new BlockPos(10, 0, 10));
        h.runAfterDelay(2, () -> {
            h.assertTrue(FairyEvents.startPartyAt(p, at), "a tea party");
            var e = FairyEvents.of(p);
            h.assertTrue(e != null && e.ents.size() == 4, "four fairies");
            FairyEvents.tickSecond(p);
            h.assertTrue(FairyEvents.of(p) != null, "you're not there yet");
            move(h, p, net.minecraft.world.phys.Vec3.atBottomCenterOf(at).add(1.5, 0, 0));
            p.setShiftKeyDown(true);
            for (int i = 0; i < FairyEvents.JOIN_SECONDS; i++) FairyEvents.tickSecond(p);
            p.setShiftKeyDown(false);
            h.assertTrue(FairyEvents.of(p) == null, "you joined");
            h.assertTrue(p.getInventory().countItem(FairyCompanion.FAIRY_TEA.get()) == 1, "a cup of Fairy Tea");
            for (UUID id : e.ents) {
                var w = h.getLevel().getEntity(id);
                h.assertTrue(w == null || !w.getTags().contains(FairyEvents.TAG), "the fairies are ordinary wild fairies again");
                if (w != null) w.discard();
            }
            done(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 80)
    public static void fireflyNightNeedsTreesAndEndsByItself(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        h.runAfterDelay(2, () -> {
            if (!h.getLevel().getBiome(p.blockPosition()).is(net.minecraft.tags.BiomeTags.IS_FOREST))
                h.assertTrue(!FairyEvents.startFireflies(p, true), "no trees, no fireflies");
            for (int x = 5; x <= 11; x++) for (int z = 5; z <= 11; z++) h.setBlock(new BlockPos(x, 3, z), Blocks.OAK_LEAVES.defaultBlockState().setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true));
            int was = FairyEvents.FIREFLY_TICKS;
            FairyEvents.FIREFLY_TICKS = 10;
            boolean ok = FairyEvents.startFireflies(p, true);
            FairyEvents.FIREFLY_TICKS = was;
            h.assertTrue(ok && FairyEvents.of(p) != null, "fireflies in the trees");
            h.runAfterDelay(15, () -> {
                FairyEvents.tickSecond(p);
                h.assertTrue(FairyEvents.of(p) == null, "and then they're gone");
                done(h, p);
            });
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 80)
    public static void aLostBabyFindsItsFamily(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 2, 0, 2);
        summon(p);
        h.runAfterDelay(2, () -> {
            h.assertTrue(FairyEvents.startBabyAt(p, EntityType.SHEEP, h.absolutePos(new BlockPos(3, 0, 3)), h.absolutePos(new BlockPos(14, 0, 14))), "a lost lamb");
            var e = FairyEvents.of(p);
            var baby = (Animal) h.getLevel().getEntity(e.ents.get(0));
            h.assertTrue(baby != null && baby.isBaby() && e.ents.size() == 3, "a baby and two parents");
            FairyEvents.tickSecond(p);
            h.assertTrue(FairyEvents.of(p) != null, "still lost");
            baby.moveTo(h.absolutePos(new BlockPos(12, 0, 13)).getX() + 0.5, h.absolutePos(new BlockPos(12, 0, 13)).getY(), h.absolutePos(new BlockPos(12, 0, 13)).getZ() + 0.5);
            FairyEvents.tickSecond(p);
            h.assertTrue(FairyEvents.of(p) == null, "home");
            h.assertTrue(p.getInventory().countItem(FairyCompanion.FAIRY_TREAT.get()) == 1, "a Fairy Treat");
            for (UUID id : e.ents) {
                var a = h.getLevel().getEntity(id);
                h.assertTrue(a != null && a.isAlive() && !a.getTags().contains(FairyEvents.TAG), "they stay, as ordinary animals");
                a.discard();
            }
            done(h, p);
        });
    }

    // ------------------------------------------------------------------ words

    @GameTest(template = ARENA, timeoutTicks = 20)
    public static void everyNewLineHasThreeWordings(GameTestHelper h) {
        var l = net.minecraft.locale.Language.getInstance();
        java.util.List<String> keys = new java.util.ArrayList<>(java.util.List.of("house_not_yours", "bed_flower", "moon_party",
                "quest_fetch_ask", "quest_fetch_got", "quest_fetch_remind", "quest_fetch_done", "quest_fetch_late",
                "event_party", "event_party_joined", "event_party_over", "event_fireflies", "event_fireflies_over",
                "event_baby", "event_baby_remind", "event_baby_home", "event_baby_late"));
        for (FairyHomeLife.Job j : FairyHomeLife.Job.values()) { keys.add("job_set." + j.key()); keys.add("home_hello." + j.key()); }
        for (String k : keys) h.assertTrue(cubicdreams.fairycompanion.entity.FairyVoice.count("message.cubicdreams_fairy_companion." + k) == 3, "three wordings: " + k);
        for (String k : java.util.List.of("title", "cosy", "empty", "state.home", "state.resting", "state.out", "state.away", "job_tip", "take_out", "send_home", "happy", "today", "today_none"))
            h.assertTrue(l.has("screen.cubicdreams_fairy_companion.house." + k), "house menu: " + k);
        h.assertTrue(l.has("item.cubicdreams_fairy_companion.fairy_tea") && l.has("item.cubicdreams_fairy_companion.fairy_pie") && l.has("place.cubicdreams_fairy_companion.house"), "names");
        h.assertTrue(cubicdreams.fairycompanion.entity.FairyVoice.count("note.cubicdreams_fairy_companion.scholar_fact") == 10, "ten fairy facts");
        h.succeed();
    }

    // ------------------------------------------------------------------ 1.3.1: a pause between adventures, and a happy glow

    @GameTest(template = ARENA, timeoutTicks = 80)
    public static void aFinishedQuestPausesTheNextAndMakesHerGlow(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        h.setBlock(new BlockPos(3, 0, 3), Blocks.SAND);
        h.setBlock(new BlockPos(13, 0, 3), Blocks.GRAVEL);
        h.setBlock(new BlockPos(3, 0, 13), Blocks.CLAY);
        h.runAfterDelay(2, () -> {
            h.assertTrue(FairyQuests.gapOver(p), "no pause before the first one");
            int range = FairyQuests.FETCH_RANGE;
            FairyQuests.FETCH_RANGE = 8;
            boolean ok = FairyQuests.startFetch(p, FairyManager.get(p));
            FairyQuests.FETCH_RANGE = range;
            h.assertTrue(ok, "she asks");
            var q = FairyQuests.of(p);
            for (int i = 0; i < 3; i++) p.getInventory().add(new ItemStack(q.wants.get(i)));
            FairyQuests.tickSecond(p);
            h.assertTrue(FairyQuests.of(p) == null, "done");
            h.assertFalse(FairyQuests.gapOver(p), "the next quest or event waits");
            long now = p.server.overworld().getGameTime();
            FairyProfile me = p.getData(FairyCompanion.FAIRY_DATA).profile(q.fairy);
            h.assertTrue(!me.ready(FairyQuests.GLOW, now) && me.timer(FairyQuests.GLOW) <= now + FairyQuests.GLOW_MINUTES * 1200L, "she glows for 5 minutes");
            FairyQuests.end(p, false);
            done(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 80)
    public static void aQuestThatRunsOutGivesNoGlowButStillPauses(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        h.setBlock(new BlockPos(3, 0, 3), Blocks.SAND);
        h.setBlock(new BlockPos(13, 0, 3), Blocks.GRAVEL);
        h.setBlock(new BlockPos(3, 0, 13), Blocks.CLAY);
        h.runAfterDelay(2, () -> {
            int range = FairyQuests.FETCH_RANGE;
            FairyQuests.FETCH_RANGE = 8;
            h.assertTrue(FairyQuests.startFetch(p, FairyManager.get(p)), "she asks");
            FairyQuests.FETCH_RANGE = range;
            UUID id = FairyQuests.of(p).fairy;
            FairyQuests.end(p, false);
            h.assertFalse(FairyQuests.gapOver(p), "a pause all the same");
            h.assertTrue(p.getData(FairyCompanion.FAIRY_DATA).profile(id).ready(FairyQuests.GLOW, p.server.overworld().getGameTime()), "no glow");
            done(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void anEndedEventPausesTheNextQuest(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 4, 0, 4);
        summon(p);
        BlockPos at = h.absolutePos(new BlockPos(10, 0, 10));
        h.runAfterDelay(2, () -> {
            h.assertTrue(FairyEvents.startPartyAt(p, at), "a tea party");
            FairyEvents.end(p, false);
            h.assertFalse(FairyQuests.gapOver(p), "the next quest waits too");
            done(h, p);
        });
    }

    /** The once-a-minute drift runs in the first second of a minute: wait for it. */
    @GameTest(template = ARENA, timeoutTicks = 1400)
    public static void theGlowAddsTwoHappinessAMinute(GameTestHelper h) {
        ServerPlayer p = player(h, 8, 1, 8);
        summon(p);
        var f = FairyManager.get(p);
        f.pet(p);
        boolean[] ran = {false};
        h.onEachTick(() -> {
            if (ran[0] || h.getLevel().getServer().getTickCount() % 1200 >= 10) return;
            ran[0] = true;
            UUID id = f.getProfileId();
            long now = p.server.overworld().getGameTime();
            FairyManager.updateFairy(p, id, x -> x.withHappiness(40).withTimer(FairyQuests.GLOW, 0));
            FairyManager.tickSecond(p);
            int plain = p.getData(FairyCompanion.FAIRY_DATA).profile(id).happiness() - 40;
            FairyManager.updateFairy(p, id, x -> x.withHappiness(40).withTimer(FairyQuests.GLOW, now + 6000));
            FairyManager.tickSecond(p);
            int glow = p.getData(FairyCompanion.FAIRY_DATA).profile(id).happiness() - 40;
            h.assertTrue(glow == plain + FairyQuests.GLOW_JOY, "glow adds 2: " + glow + " vs " + plain);
            done(h, p);
        });
    }

    // ------------------------------------------------------------------ 1.3.2: fewer reminders, candles by the light

    @GameTest(template = ARENA, timeoutTicks = 80)
    public static void aQuestRemindsYouTwiceAtMost(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        h.setBlock(new BlockPos(3, 0, 3), Blocks.SAND);
        h.setBlock(new BlockPos(13, 0, 3), Blocks.GRAVEL);
        h.setBlock(new BlockPos(3, 0, 13), Blocks.CLAY);
        h.runAfterDelay(2, () -> {
            int range = FairyQuests.FETCH_RANGE;
            FairyQuests.FETCH_RANGE = 8;
            h.assertTrue(FairyQuests.startFetch(p, FairyManager.get(p)), "she asks");
            FairyQuests.FETCH_RANGE = range;
            var q = FairyQuests.of(p);
            long start = q.until - FairyQuests.FETCH_TICKS;
            java.util.List<Long> at = new java.util.ArrayList<>();
            for (long t = start; t <= q.until + 40; t += 20) if (FairyQuests.remindDue(q, t, FairyQuests.FETCH_TICKS)) at.add(t - start);
            h.assertTrue(at.size() == FairyQuests.MAX_REMINDERS, "two reminders: " + at);
            h.assertTrue(at.get(0) >= FairyQuests.FETCH_TICKS / 3 && at.get(1) >= FairyQuests.FETCH_TICKS * 2 / 3 && at.get(1) < FairyQuests.FETCH_TICKS, "at a third and two thirds: " + at);
            FairyQuests.end(p, false);
            done(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 60)
    public static void candlesBurnInTheDarkAndGoOutInBrightDaylight(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 2, 0, 2);
        home(h, p, FairyHomeLife.Job.DECORATOR, FairyProfile.Trait.SHY);
        BlockPos open = new BlockPos(6, 0, 10), roofed = new BlockPos(10, 0, 10);
        h.setBlock(open, Blocks.CANDLE.defaultBlockState().setValue(net.minecraft.world.level.block.CandleBlock.LIT, true));
        h.setBlock(roofed, Blocks.CANDLE);
        for (int x = 9; x <= 11; x++) for (int z = 9; z <= 11; z++) h.setBlock(new BlockPos(x, 2, z), Blocks.STONE);
        BlockPos byLamp = new BlockPos(8, 0, 4); // 1.3.3: a lamp-lit spot counts as bright, day or night
        h.setBlock(byLamp, Blocks.CANDLE.defaultBlockState().setValue(net.minecraft.world.level.block.CandleBlock.LIT, true));
        h.setBlock(new BlockPos(8, 1, 2), Blocks.GLOWSTONE);
        h.runAfterDelay(5, () -> {
            be(h).refresh(h.getLevel());
            var level = h.getLevel();
            h.assertFalse(FairyHomeLife.shouldBeLit(level, h.absolutePos(byLamp)), "a lamp nearby: no candle needed");
            boolean openShould = FairyHomeLife.shouldBeLit(level, h.absolutePos(open));
            h.assertTrue(FairyHomeLife.shouldBeLit(level, h.absolutePos(roofed)), "under a roof a candle should burn, day or night");
            for (int i = 0; i < 6; i++) be(h).chore(level);
            h.assertTrue(level.getBlockState(h.absolutePos(roofed)).getValue(net.minecraft.world.level.block.CandleBlock.LIT), "the roofed one is lit");
            h.assertTrue(level.getBlockState(h.absolutePos(open)).getValue(net.minecraft.world.level.block.CandleBlock.LIT) == openShould,
                    "the open one follows the daylight (day here: " + level.isDay() + ")");
            h.assertFalse(level.getBlockState(h.absolutePos(byLamp)).getValue(net.minecraft.world.level.block.CandleBlock.LIT), "the one by the lamp is put out; lamp " + FairyHomeLife.lampAt(level, h.absolutePos(byLamp)) + ", should " + FairyHomeLife.shouldBeLit(level, h.absolutePos(byLamp)));
            done(h, p);
        });
    }

    // ------------------------------------------------------------------ 1.3.3: no monsters spawn near the house

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void noMonstersSpawnNearTheFairyHouse(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 2, 0, 2);
        home(h, p, FairyHomeLife.Job.HELPER, FairyProfile.Trait.SHY);
        h.runAfterDelay(3, () -> { // the house has ticked once
            var level = h.getLevel();
            BlockPos house = h.absolutePos(HOUSE);
            int r = cubicdreams.fairycompanion.Config.HOUSE_NO_SPAWN_RADIUS.get();
            h.assertTrue(r == 32 && be(h).choreRange() == 4, "two assigned residents, default cap 32");
            h.assertTrue(FairyHouseBlockEntity.guards(level, house.offset(4, 16, 0)), "inclusive top rim");
            h.assertTrue(FairyHouseBlockEntity.guards(level, house.offset(0, -16, -4)), "inclusive bottom rim");
            h.assertFalse(FairyHouseBlockEntity.guards(level, house.offset(0, -17, 0)), "deep cave");
            h.assertFalse(FairyHouseBlockEntity.guards(level, house.offset(0, 17, 0)), "above the house");
            h.assertFalse(FairyHouseBlockEntity.guards(level, house.offset(4, 0, 1)), "outside circle");
            try {
                cubicdreams.fairycompanion.Config.HOUSE_NO_SPAWN_RADIUS.set(0);
                h.assertFalse(FairyHouseBlockEntity.guards(level, house), "0 disables protection");
                h.assertTrue(be(h).choreRange() == 4, "chores still work");
            } finally {
                cubicdreams.fairycompanion.Config.HOUSE_NO_SPAWN_RADIUS.set(r);
            }
            done(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 60)
    public static void cropAndSpawnBoundaryGrowTogether(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 2, 0, 2);
        home(h, p, FairyHomeLife.Job.FARMER, FairyProfile.Trait.SHY);
        var rim = HOUSE.offset(-4, 0, 0);
        var corner = HOUSE.offset(-4, 0, -4);
        for (var q : java.util.List.of(rim, corner)) {
            h.setBlock(q.below(), Blocks.FARMLAND);
            h.setBlock(q, Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 7));
        }
        h.runAfterDelay(2, () -> {
            var level = h.getLevel();
            var house = be(h);
            house.refresh(level);
            house.chore(level);
            house.chore(level);
            h.assertTrue(FairyHouseBlockEntity.guards(level, h.absolutePos(rim))
                    && level.getBlockState(h.absolutePos(rim)).getValue(CropBlock.AGE) == 0, "protected rim harvested");
            h.assertTrue(!FairyHouseBlockEntity.guards(level, h.absolutePos(corner))
                    && level.getBlockState(h.absolutePos(corner)).getValue(CropBlock.AGE) == 7, "unprotected corner left alone");
            FairyManager.befriend(p, 0xFA90F1);
            house.refresh(level);
            house.chore(level);
            h.assertTrue(house.choreRange() == 6 && FairyHouseBlockEntity.guards(level, h.absolutePos(corner))
                    && level.getBlockState(h.absolutePos(corner)).getValue(CropBlock.AGE) == 0, "third resident expands both");
            done(h, p);
        });
    }

    // 1.3.4 regression cases
    @GameTest(template = ARENA, timeoutTicks = 60)
    public static void harvestReservesEveryDropBeforeTouchingChest(GameTestHelper h) {
        var c = new net.minecraft.world.SimpleContainer(3);
        var drops = java.util.List.of(new ItemStack(Items.WHEAT), new ItemStack(Items.WHEAT_SEEDS, 3));
        c.setItem(0, new ItemStack(Items.STONE, 64));
        c.setItem(1, new ItemStack(Items.STONE, 64));
        h.assertFalse(cubicdreams.fairycompanion.block.HarvestStorage.insert(c, drops, Items.WHEAT_SEEDS), "one slot cannot hold both");
        h.assertTrue(c.getItem(2).isEmpty() && drops.get(1).getCount() == 3, "failed plan changed nothing");
        c.setItem(2, new ItemStack(Items.WHEAT_SEEDS, 62));
        h.assertFalse(cubicdreams.fairycompanion.block.HarvestStorage.insert(c, drops, Items.WHEAT_SEEDS), "no slot for wheat");
        c.removeItemNoUpdate(0);
        h.assertTrue(cubicdreams.fairycompanion.block.HarvestStorage.insert(c, drops, Items.WHEAT_SEEDS), "space for both");
        h.assertTrue(c.countItem(Items.WHEAT) == 1 && c.countItem(Items.WHEAT_SEEDS) == 64, "one seed replanted, no loss");
        h.assertFalse(cubicdreams.fairycompanion.block.HarvestStorage.insert(c, drops, Items.WHEAT_SEEDS), "no room for more seeds");
        h.assertTrue(c.countItem(Items.WHEAT) == 1, "no partial wheat inserted");
        h.succeed();
    }

    @GameTest(template = ARENA, timeoutTicks = 60)
    public static void loanWaitsThroughSaveAndReturnsOnce(GameTestHelper h) {
        ServerPlayer p = player(h, 3, 0, 3);
        summon(p);
        ItemStack tool = new ItemStack(Items.DIAMOND_PICKAXE);
        tool.setDamageValue(123);
        var inv = p.getInventory();
        for (int i = 0; i < 36; i++) inv.setItem(i, new ItemStack(Items.STONE,64));
        var loan = new cubicdreams.fairycompanion.data.FairyBorrowed.Loan(fairy(p).id(),"Pip","bold",tool,0);
        var key = FairyCompanion.BORROWED;
        p.setData(key, cubicdreams.fairycompanion.data.FairyBorrowed.EMPTY.with(loan));
        cubicdreams.fairycompanion.entity.FairyPrecious.tickSecond(p);
        var ops = p.registryAccess().createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE);
        var codec = cubicdreams.fairycompanion.data.FairyBorrowed.CODEC;
        p.setData(key, codec.parse(ops,codec.encodeStart(ops,p.getData(key)).getOrThrow()).getOrThrow());
        var pending = p.getData(key).loans().getFirst();
        h.assertTrue(pending.waiting() && pending.returnAt() == p.server.overworld().getGameTime()+600, "retry saved");
        h.assertTrue(h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                p.getBoundingBox().inflate(4), it -> it.getItem().is(Items.DIAMOND_PICKAXE)).isEmpty(), "no ground drop");
        inv.setItem(0,ItemStack.EMPTY);
        cubicdreams.fairycompanion.entity.FairyPrecious.tickSecond(p);
        h.assertTrue(inv.getItem(0).isEmpty(), "no early return");
        p.setData(key, cubicdreams.fairycompanion.data.FairyBorrowed.EMPTY.with(
                new cubicdreams.fairycompanion.data.FairyBorrowed.Loan(pending.fairy(),"Pip","bold",pending.item(),0,true)));
        cubicdreams.fairycompanion.entity.FairyPrecious.tickSecond(p);
        cubicdreams.fairycompanion.entity.FairyPrecious.tickSecond(p);
        h.assertTrue(p.getData(key).loans().isEmpty() && inv.countItem(Items.DIAMOND_PICKAXE)==1
                && ItemStack.isSameItemSameComponents(tool,inv.getItem(0)), "one intact return");
        done(h,p);
    }

    @GameTest(template = ARENA, timeoutTicks = 60)
    public static void reportsAndScholarSurviveReload(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 2, 0, 2);
        home(h,p,FairyHomeLife.Job.SCHOLAR,FairyProfile.Trait.SHY);
        h.setBlock(new BlockPos(6,0,10),Blocks.LECTERN);
        h.runAfterDelay(2, () -> {
            var b = be(h);
            var l = h.getLevel();
            b.refresh(l);
            b.chore(l);
            var tag = b.saveWithFullMetadata(l.registryAccess());
            var copy = new FairyHouseBlockEntity(b.getBlockPos(),b.getBlockState());
            copy.setLevel(l);
            copy.loadWithComponents(tag,l.registryAccess());
            int n = FairyHomeLife.NOTES;
            h.assertTrue(copy.today(n)==1 && tag.getIntArray("SinceWelcome")[n]==1, "saved both totals");
            tag.putLong("ChoreDay",l.getDayTime()/24000L-1);
            b.loadWithComponents(tag,l.registryAccess());
            b.chore(l);
            h.assertTrue(b.today(n)==0 && b.saveWithFullMetadata(l.registryAccess()).getIntArray("SinceWelcome")[n]==1,
                    "rollover keeps report, scholar day prevents duplicate");
            var legacy = new net.minecraft.nbt.CompoundTag();
            legacy.putUUID("Owner",p.getUUID());
            copy.loadWithComponents(legacy,l.registryAccess());
            h.assertTrue(copy.today(n)==0 && p.getUUID().equals(copy.owner()), "pre-update house");
            done(h,p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 60)
    public static void restAndHidingThresholdsAtHome(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h,2,0,2);
        UUID id = home(h,p,FairyHomeLife.Job.FARMER,FairyProfile.Trait.SHY);
        var crop = new BlockPos(6,0,6);
        h.setBlock(crop.below(),Blocks.FARMLAND);
        h.setBlock(crop,Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE,7));
        h.runAfterDelay(2, () -> {
            var b=be(h);
            var l=h.getLevel();
            FairyManager.updateFairy(p,id,q->q.withExtra("hiding","1"));
            for (int joy : new int[]{0,9,10,24,25}) {
                FairyManager.updateFairy(p,id,q -> q.withHappiness(joy));
                if (joy == 10) FairyManager.tickSecond(p);
                b.refresh(l);
                b.chore(l);
                h.assertTrue(b.shownCount()==(joy<10?0:1), "visibility at "+joy);
                h.assertTrue(b.today(FairyHomeLife.HARVESTED)==(joy<25?0:1), "work at "+joy);
            }
            FairyManager.updateFairy(p,id,q -> q.withHappiness(24));
            FairyManager.befriend(p,0xFFAA00);
            var data = p.getData(FairyCompanion.FAIRY_DATA);
            UUID other = data.roster().getLast().id();
            p.setData(FairyCompanion.FAIRY_DATA, data.withOut(other,false));
            FairyManager.updateFairy(p,other,q -> q.withExtra("job","farmer"));
            b.refresh(l);
            h.setBlock(crop,Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE,7));
            b.chore(l);
            h.assertTrue(b.shownCount()==2 && b.today(FairyHomeLife.HARVESTED)==2, "resting neighbour does not block worker");
            done(h,p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 60)
    public static void togetherWindowSurvivesLogoutAndExpires(GameTestHelper h) {
        ServerPlayer p=player(h,2,0,2);
        summon(p);
        FairyManager.befriend(p,0xAABBCC);
        var key = FairyCompanion.FAIRY_DATA;
        var first = fairy(p).id();
        var second = p.getData(key).roster().get(1).id();
        var activity = cubicdreams.fairycompanion.entity.FairyXp.Source.ACTIVITY;
        int cap = cubicdreams.fairycompanion.Config.TOGETHER_XP_CAP.get();
        cubicdreams.fairycompanion.entity.FairyXp.earn(p,first,activity,cap);
        int before = fairy(p).xp();
        cubicdreams.fairycompanion.entity.FairyXp.forget(p);
        var ops = p.registryAccess().createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE);
        var codec = cubicdreams.fairycompanion.data.FairyData.CODEC;
        p.setData(key,codec.parse(ops,codec.encodeStart(ops,p.getData(key)).getOrThrow()).getOrThrow());
        cubicdreams.fairycompanion.entity.FairyXp.earn(p,first,activity,cap);
        cubicdreams.fairycompanion.entity.FairyXp.earn(p,second,activity,cap);
        h.assertTrue(fairy(p).xp()==before && prof(p,second).xp()>0,"separate windows after logout");
        FairyManager.updateFairy(p,first,q->q.withTogetherXp(p.server.overworld().getGameTime(),cap*100L));
        cubicdreams.fairycompanion.entity.FairyXp.earn(p,first,activity,cap);
        h.assertTrue(fairy(p).xp()>before,"expiry opens a new window");
        done(h,p);
    }
}
