package cubicdreams.fairycompanion.gametest;

import cubicdreams.fairycompanion.Config;
import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.FairyProfile.Trait;
import cubicdreams.fairycompanion.entity.FairyWishes;
import cubicdreams.fairycompanion.entity.WildFairyEntity;
import cubicdreams.fairycompanion.item.FairyJarItem;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

import static cubicdreams.fairycompanion.gametest.FairyGameTests.*;

/** 0.31.0: wild fairies (W1 to W4), house (W5, W6), combat and focus (T1, T2, T3, T5). */
@GameTestHolder(FairyCompanion.MODID)
@PrefixGameTestTemplate(false)
public final class WildTests {
    private static final String ARENA = "arena";
    private static final InteractionHand MAIN = InteractionHand.MAIN_HAND;

    private static WildFairyEntity wild(GameTestHelper h, ServerPlayer p, Trait t, int x, int z) {
        var w = h.spawn(FairyCompanion.WILD_FAIRY.get(), new BlockPos(x, 1, z));
        w.setTrait(t);
        return w;
    }

    // ------------------------------------------------------------------ W1 traits

    @GameTest(template = ARENA, timeoutTicks = 80)
    public static void wildTraitGoesInTheJarAndStaysWithHer(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        forgetGifts(p);
        var w = wild(h, p, Trait.SHY, 9, 8);
        p.setItemInHand(MAIN, new ItemStack(Items.GLASS_BOTTLE));
        w.interact(p, MAIN);
        ItemStack jar = p.getInventory().items.stream().filter(s -> s.is(FairyCompanion.FAIRY_JAR.get())).findFirst().orElse(ItemStack.EMPTY);
        h.assertTrue(w.isRemoved() && FairyJarItem.getTrait(jar).equals("shy"), "caught, and the jar knows she's shy: " + FairyJarItem.getTrait(jar));
        var b = wild(h, p, Trait.BOLD, 9, 9);
        b.befriendBy(p);
        b.setRound(FairyWishes.Group.FLOWERS, List.of("minecraft:poppy", "minecraft:dandelion"), "minecraft:poppy");
        offer(p, b, new ItemStack(Items.POPPY));
        h.runAfterDelay(35, () -> {
            h.assertTrue(b.isRemoved() && fairy(p) != null && fairy(p).traitEnum() == Trait.BOLD, "befriended, and still Bold: " + (fairy(p) == null ? "none" : fairy(p).trait()));
            done(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void boldRoundsLastLongerAndDiligentShowsOneWishAtATime(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        forgetGifts(p);
        Config.WILD_ROUND_MINUTES.set(5);
        var b = wild(h, p, Trait.BOLD, 9, 8);
        var s = wild(h, p, Trait.SHY, 9, 9);
        h.assertTrue(b.roundTicks() == 7200 && s.roundTicks() == 6000, "Bold 6 minutes, others 5: " + b.roundTicks() + " / " + s.roundTicks());
        var d = wild(h, p, Trait.DILIGENT, 8, 9);
        d.befriendBy(p);
        h.assertTrue(d.getWishList().size() == 5 && d.revealed() == 1, "Diligent: five wishes, one showing at first: " + d.revealed());
        s.befriendBy(p);
        h.assertTrue(s.revealed() == 5, "others show all five");
        // an unshown wish still counts
        var last = d.getWishList().get(4);
        h.assertTrue(d.verdict(p, new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse(last)))) != WildFairyEntity.Verdict.NEUTRAL,
                "a wish she hasn't shown yet still counts");
        List.of(b, s, d).forEach(net.minecraft.world.entity.Entity::discard);
        done(h, p);
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void cheekyFakesOneWishAndHandsItBack(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        forgetGifts(p);
        Config.WILD_WISHES_MIN.set(1);
        Config.WILD_WISHES_MAX.set(1);
        try {
            var c = wild(h, p, Trait.CHEEKY, 9, 8);
            c.befriendBy(p);
            String fake = c.getFake();
            h.assertTrue(!fake.isEmpty() && c.getWishList().contains(fake) && !fake.equals(c.getLove()), "one wish on her list is a trick, never her love: " + fake);
            var item = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse(fake));
            h.assertTrue(c.verdict(p, new ItemStack(item)) == WildFairyEntity.Verdict.FAKE, "it's the fake");
            offer(p, c, new ItemStack(item));
            var back = h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, p.getBoundingBox().inflate(3), e -> e.getItem().is(item));
            h.assertTrue(back.size() == 1 && c.getStrikes() == 0 && !c.isPondering() && c.getFriend() != null, "handed back at your feet, no wrong gift: " + back.size() + ", strikes " + c.getStrikes());
            h.assertTrue(!c.getWishList().contains(fake) && c.getFake().isEmpty() && c.getWishList().size() == 4, "the trick is off her list, and only once");
            back.forEach(net.minecraft.world.entity.Entity::discard);
            c.discard();
        } finally {
            Config.WILD_WISHES_MIN.set(3);
            Config.WILD_WISHES_MAX.set(3);
        }
        done(h, p);
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void dreamyForgetsHerWishOnceAndKeepsHerLove(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        forgetGifts(p);
        Config.WILD_WISHES_MIN.set(3);
        Config.WILD_WISHES_MAX.set(3);
        for (int i = 0; i < 10; i++) { // over many fairies: her love is never lost by forgetting
            var d = wild(h, p, Trait.DREAMY, 9, 8);
            d.befriendBy(p);
            var g = d.getGroup();
            boolean loveHere = !d.getLove().isEmpty();
            d.forget(p);
            h.assertTrue(d.hasForgotten() && d.getGroup() != g && d.getGranted() == 0, "a new wish, and it isn't a round won");
            if (loveHere) h.assertTrue(!d.getLove().isEmpty() && d.getWishList().contains(d.getLove()), "her love moved to the new list");
            d.discard();
        }
        done(h, p);
    }

    @GameTest(template = ARENA, timeoutTicks = 60)
    public static void shyDartsAwayFromARunner(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        forgetGifts(p);
        var s = wild(h, p, Trait.SHY, 10, 8);
        s.befriendBy(p);
        s.setRound(FairyWishes.Group.FLOWERS, List.of("minecraft:poppy", "minecraft:dandelion"), "minecraft:air");
        double before = s.distanceTo(p);
        p.setSprinting(true);
        h.runAfterDelay(20, () -> {
            boolean ran = p.isSprinting();
            p.setSprinting(false);
            // 2.0.2: failed in 2 of 3 full runs in the ATM10 pack, cause unknown; the message says what she was doing
            h.assertTrue(s.isStartled(), "she's startled (runner still running " + ran + ", ticks " + s.tickCount + ", trait " + s.getTrait() + ", role " + s.getRole()
                    + ", playing " + s.isPlaying() + ", invisible " + s.isInvisible() + ", " + before + " -> " + s.distanceTo(p) + " blocks)");
            h.assertTrue(s.distanceTo(p) > before + 1, "and darted away: " + before + " -> " + s.distanceTo(p));
            offer(p, s, new ItemStack(Items.POPPY));
            h.assertTrue(!s.isPondering() && p.getMainHandItem().is(Items.POPPY), "too startled to take a gift");
            s.discard();
            done(h, p);
        });
    }

    // ------------------------------------------------------------------ W2 to W4 circles

    private static cubicdreams.fairycompanion.block.HeartStoneBlockEntity stone(GameTestHelper h, boolean natural) {
        BlockPos at = new BlockPos(8, 0, 8);
        h.setBlock(at, cubicdreams.fairycompanion.block.FairyBlocks.HEART_STONE.get());
        var be = (cubicdreams.fairycompanion.block.HeartStoneBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(at));
        be.setNatural(natural);
        return be;
    }

    private static void cleanCircle(GameTestHelper h) {
        BlockPos c = h.absolutePos(new BlockPos(8, 0, 8)); // only this test's fairies: the ones of this stone, or inside this arena
        for (var w : h.getLevel().getEntitiesOfClass(WildFairyEntity.class, new net.minecraft.world.phys.AABB(c).inflate(40),
                wf -> wf.getFriend() == null && (c.equals(wf.getHome()) || wf.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(c)) < 8 * 8))) w.discard();
        h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(h.absolutePos(new BlockPos(8, 0, 8))).inflate(7)).forEach(net.minecraft.world.entity.Entity::discard);
        clearArena(h);
    }

    private static void at(GameTestHelper h, ServerPlayer p, double x, double z) {
        move(h, p, h.absoluteVec(new net.minecraft.world.phys.Vec3(x, 0, z)));
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void steppingIntoTheMoonDanceSpoilsTheBlessing(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 14);
        cubicdreams.fairycompanion.block.HeartStoneBlockEntity.forgetBlessing(p);
        var be = stone(h, true);
        be.runOnce(h.getLevel());
        cubicdreams.fairycompanion.block.HeartStoneBlockEntity.FORCE_MOON = true;
        try {
            h.assertTrue(be.dancing(h.getLevel()), "a natural circle with " + be.residents() + " fairies dances under a full moon");
            be.danceOnce(h.getLevel());
            h.assertTrue(be.watched(p) == 20, "watching from outside the ring counts");
            at(h, p, 9.5, 8.5); // into the ring
            be.danceOnce(h.getLevel());
            at(h, p, 8.5, 14.5);
            for (int i = 0; i < 40; i++) be.danceOnce(h.getLevel());
            h.assertTrue(be.watched(p) == 0 && !cubicdreams.fairycompanion.block.HeartStoneBlockEntity.blessedTonight(h.getLevel(), p) && !p.hasEffect(net.minecraft.world.effect.MobEffects.NIGHT_VISION),
                    "stepped in: no blessing tonight, however long you watch: watched " + be.watched(p) + ", blessed " + cubicdreams.fairycompanion.block.HeartStoneBlockEntity.blessedTonight(h.getLevel(), p) + ", at " + p.position() + " stone " + h.absolutePos(new BlockPos(8, 0, 8)));
            long dancers = h.getLevel().getEntitiesOfClass(WildFairyEntity.class, new net.minecraft.world.phys.AABB(h.absolutePos(new BlockPos(8, 0, 8))).inflate(32), WildFairyEntity::isRingDancing).size();
            h.assertTrue(dancers == be.residents(), "every resident dances: " + dancers + " of " + be.residents());
        } finally { cubicdreams.fairycompanion.block.HeartStoneBlockEntity.FORCE_MOON = null; }
        cubicdreams.fairycompanion.block.HeartStoneBlockEntity.FORCE_MOON = false;
        h.assertTrue(!be.dancing(h.getLevel()), "no full moon, no dance");
        cubicdreams.fairycompanion.block.HeartStoneBlockEntity.FORCE_MOON = null;
        cleanCircle(h);
        done(h, p);
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void watchingTheMoonDanceBringsANightBlessing(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 14);
        cubicdreams.fairycompanion.block.HeartStoneBlockEntity.forgetBlessing(p);
        var be = stone(h, true);
        be.runOnce(h.getLevel());
        double old = Config.MOON_DANCE_BEFRIEND.get();
        cubicdreams.fairycompanion.block.HeartStoneBlockEntity.FORCE_MOON = true;
        Config.MOON_DANCE_BEFRIEND.set(1.0);
        try {
            int before = be.residents();
            for (int i = 0; i < 29; i++) be.danceOnce(h.getLevel());
            h.assertTrue(!cubicdreams.fairycompanion.block.HeartStoneBlockEntity.blessedTonight(h.getLevel(), p), "not before 30 seconds");
            be.danceOnce(h.getLevel());
            h.assertTrue(cubicdreams.fairycompanion.block.HeartStoneBlockEntity.blessedTonight(h.getLevel(), p), "blessed after 30 seconds of watching");
            h.assertTrue(p.hasEffect(net.minecraft.world.effect.MobEffects.NIGHT_VISION) && p.hasEffect(net.minecraft.world.effect.MobEffects.SLOW_FALLING), "night vision and slow falling");
            h.assertTrue(before < 4 || (fairy(p) != null && be.residents() == before - 1), "with 4 or more dancing (and chance 1), one of them befriends you: " + before);
        } finally {
            cubicdreams.fairycompanion.block.HeartStoneBlockEntity.FORCE_MOON = null;
            Config.MOON_DANCE_BEFRIEND.set(old);
        }
        cleanCircle(h);
        done(h, p);
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void circleStandingGrowsWithTreatsKillsAndFlowersAndHasADailyCap(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 3);
        var be = stone(h, false);
        be.runOnce(h.getLevel());
        h.assertTrue(be.residents() > 0, "a newcomer moved in");
        double base = be.radius();
        for (int i = 0; i < 4; i++) be.use(p, new ItemStack(FairyCompanion.FAIRY_TREAT.get(), 1));
        h.assertTrue(be.standing(p) == 15, "three treats count, the fourth is past today's cap: " + be.standing(p));
        be.addStanding(p, 10, false); // helping a fairy isn't capped
        h.assertTrue(be.standing(p) == 25 && be.radiusFor(p) == base && be.reach() == base, "0.38.0: standing no longer widens the sanctuary: " + be.radiusFor(p));
        be.addStanding(p, 30, false);
        h.assertTrue(cubicdreams.fairycompanion.block.HeartStoneBlockEntity.level(be.standing(p)) == 2, "a friend at 55");
        at(h, p, 8.5, 9.5); // step in: a greeting and the daily gift
        be.runOnce(h.getLevel());
        var gifts = h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(h.absolutePos(new BlockPos(8, 0, 8))).inflate(2));
        h.assertTrue(gifts.size() == 1, "a gift at the stone: " + gifts.size());
        at(h, p, 8.5, 2.5);
        be.runOnce(h.getLevel());
        at(h, p, 8.5, 9.5);
        be.runOnce(h.getLevel());
        h.assertTrue(h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(h.absolutePos(new BlockPos(8, 0, 8))).inflate(2)).size() == 1, "only once a day");
        be.resetStanding(p);
        h.assertTrue(be.standing(p) == 0, "shunned: forgotten");
        cleanCircle(h);
        done(h, p);
    }

    @GameTest(template = ARENA, timeoutTicks = 80)
    public static void fairyInTroubleLostKeepsakeAndTimeout(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 12);
        var be = stone(h, true);
        be.runOnce(h.getLevel());
        FairyRequests_spots(5, 6);
        try {
            var asker = cubicdreams.fairycompanion.entity.FairyRequests.start(h.getLevel(), be, p, "lost");
            h.assertTrue(asker != null && asker.getRequest().equals("lost"), "she asks");
            h.assertTrue(asker.hasGlowingTag(), "1.0.0: the fairy who asked glows, so you can tell her apart");
            var keep = h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(h.absolutePos(new BlockPos(8, 0, 8))).inflate(10),
                    e -> cubicdreams.fairycompanion.entity.FairyRequests.isKeepsakeFor(e.getItem(), asker));
            h.assertTrue(keep.size() == 1 && keep.get(0).hasGlowingTag(), "her keepsake lies near the circle, glowing");
            h.assertTrue(!cubicdreams.fairycompanion.entity.FairyRequests.mayAsk(p, h.getLevel().getGameTime()), "one request at a time per player");
            ItemStack it = keep.get(0).getItem().copy();
            keep.get(0).discard();
            int treats = p.getInventory().countItem(FairyCompanion.FAIRY_TREAT.get());
            offer(p, asker, it);
            h.assertTrue(asker.getRequest().isEmpty() && p.getInventory().countItem(FairyCompanion.FAIRY_TREAT.get()) == treats + 1 && be.standing(p) == cubicdreams.fairycompanion.block.HeartStoneBlockEntity.HELP_STANDING,
                    "given back: a treat and standing: " + be.standing(p));
            h.assertTrue(!asker.hasGlowingTag(), "1.0.0: done, she stops glowing");
            // a second one, left to time out: the keepsake disappears
            cubicdreams.fairycompanion.entity.FairyRequests.forgetAll();
            var a2 = cubicdreams.fairycompanion.entity.FairyRequests.start(h.getLevel(), be, p, "lost");
            cubicdreams.fairycompanion.entity.FairyRequests.expire(a2);
            h.runAfterDelay(20, () -> {
                var left = h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(h.absolutePos(new BlockPos(8, 0, 8))).inflate(12),
                        e -> cubicdreams.fairycompanion.entity.FairyRequests.isKeepsakeFor(e.getItem(), a2));
                h.assertTrue(a2.getRequest().isEmpty() && left.isEmpty(), "timed out: she gives up and the keepsake is gone");
                FairyRequests_spots(-1, -1);
                cubicdreams.fairycompanion.entity.FairyRequests.forgetAll();
                cleanCircle(h);
                done(h, p);
            });
        } catch (RuntimeException e) { FairyRequests_spots(-1, -1); throw e; }
    }

    @GameTest(template = ARENA, timeoutTicks = 80)
    public static void fairyInTroubleWebAndWalkHome(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 12);
        var be = stone(h, true);
        be.runOnce(h.getLevel());
        FairyRequests_spots(5, 6);
        var asker = cubicdreams.fairycompanion.entity.FairyRequests.start(h.getLevel(), be, p, "web");
        h.assertTrue(asker != null, "she asks");
        var stuck = h.getLevel().getEntitiesOfClass(WildFairyEntity.class, new net.minecraft.world.phys.AABB(h.absolutePos(new BlockPos(8, 0, 8))).inflate(12), WildFairyEntity::isStuck);
        h.assertTrue(stuck.size() == 1 && h.getLevel().getBlockState(stuck.get(0).getStuckAt()).is(net.minecraft.world.level.block.Blocks.COBWEB), "her friend is caught in a cobweb");
        BlockPos web = stuck.get(0).getStuckAt();
        h.getLevel().removeBlock(web, false); // cut free
        cubicdreams.fairycompanion.entity.FairyRequests.forgetAll();
        var lost = cubicdreams.fairycompanion.entity.FairyRequests.start(h.getLevel(), be, p, "home");
        h.assertTrue(lost != null && lost.getRole() == WildFairyEntity.Role.WILD && lost.getRequest().equals("home"), "a lost fairy asks to be walked home");
        h.runAfterDelay(20, () -> {
            h.assertTrue(!stuck.get(0).isStuck() && asker.getRequest().isEmpty() && be.standing(p) == cubicdreams.fairycompanion.block.HeartStoneBlockEntity.HELP_STANDING, "freed, and thanked: " + be.standing(p));
            var c = h.absoluteVec(new net.minecraft.world.phys.Vec3(8.5, 1.5, 9.5));
            lost.moveTo(c.x, c.y, c.z); // you walked her there
        });
        h.runAfterDelay(40, () -> {
            h.assertTrue(lost.getRequest().isEmpty() && lost.getRole() == WildFairyEntity.Role.CIRCLE && be.standing(p) == 2 * cubicdreams.fairycompanion.block.HeartStoneBlockEntity.HELP_STANDING,
                    "home: she moves into the circle, and you're thanked again: request " + lost.getRequest() + ", role " + lost.getRole() + ", standing " + be.standing(p) + ", removed " + lost.isRemoved() + ", at " + lost.position() + " stone " + h.absolutePos(new BlockPos(8, 0, 8)));
            FairyRequests_spots(-1, -1);
            cubicdreams.fairycompanion.entity.FairyRequests.forgetAll();
            cleanCircle(h);
            done(h, p);
        });
    }

    /** Small arena: the keepsake and the cobweb close to the stone (-1: back to the defaults). */
    private static void FairyRequests_spots(int min, int max) {
        cubicdreams.fairycompanion.entity.FairyRequests.LOST_MIN = min < 0 ? 8 : min;
        cubicdreams.fairycompanion.entity.FairyRequests.LOST_MAX = max < 0 ? 16 : max;
        cubicdreams.fairycompanion.entity.FairyRequests.WEB_MIN = min < 0 ? 6 : min;
        cubicdreams.fairycompanion.entity.FairyRequests.WEB_MAX = max < 0 ? 12 : max;
    }

    // ------------------------------------------------------------------ W5, W6 house

    private static cubicdreams.fairycompanion.block.FairyHouseBlockEntity house(GameTestHelper h, ServerPlayer p) {
        summon(p);
        FairyManager_park(p);
        BlockPos at = new BlockPos(8, 0, 8);
        h.setBlock(at, cubicdreams.fairycompanion.block.FairyBlocks.FAIRY_HOUSE.get());
        var be = (cubicdreams.fairycompanion.block.FairyHouseBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(at));
        be.setOwner(p.getUUID());
        cubicdreams.fairycompanion.entity.FairyHouse.placed(p, h.getLevel(), h.absolutePos(at));
        return be;
    }

    /** A second fairy, parked (not out). */
    private static void FairyManager_park(ServerPlayer p) {
        cubicdreams.fairycompanion.entity.FairyManager.befriend(p, 0x8AF0E6);
        var d = p.getData(FairyCompanion.FAIRY_DATA);
        if (d.outIds().size() > 1) p.setData(FairyCompanion.FAIRY_DATA, d.withOut(d.outIds().get(1), false));
        cubicdreams.fairycompanion.entity.FairyManager.ensure(p);
    }

    @GameTest(template = ARENA, timeoutTicks = 60)
    public static void houseChoresHarvestTidyAndFeedIntoTheChestWithANote(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 2, 0, 2);
        var be = house(h, p);
        h.setBlock(new BlockPos(9, 0, 8), net.minecraft.world.level.block.Blocks.CHEST);
        var chest = (net.minecraft.world.level.block.entity.ChestBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(new BlockPos(9, 0, 8)));
        h.setBlock(new BlockPos(6, -1, 5), net.minecraft.world.level.block.Blocks.FARMLAND);
        h.setBlock(new BlockPos(6, 0, 5), net.minecraft.world.level.block.Blocks.WHEAT.defaultBlockState().setValue(net.minecraft.world.level.block.CropBlock.AGE, 7));
        h.runAfterDelay(2, () -> {
            be.refresh(h.getLevel());
            h.assertTrue(be.shownCount() == 1, "the parked fairy is at home");
            be.chore(h.getLevel());
            var wheat = h.getLevel().getBlockState(h.absolutePos(new BlockPos(6, 0, 5)));
            h.assertTrue(wheat.is(net.minecraft.world.level.block.Blocks.WHEAT) && wheat.getValue(net.minecraft.world.level.block.CropBlock.AGE) == 0, "harvested and replanted");
            h.assertTrue(chest.countItem(Items.WHEAT) >= 1, "the wheat is in the chest");
            ItemStack note = ItemStack.EMPTY;
            for (int i = 0; i < chest.getContainerSize(); i++) if (cubicdreams.fairycompanion.block.FairyHouseBlockEntity.isNote(chest.getItem(i))) note = chest.getItem(i);
            h.assertTrue(!note.isEmpty() && note.get(net.minecraft.core.component.DataComponents.LORE).lines().size() == 2, "and a note: what they did, and a signature");
            // something left on the ground for a while
            var drop = new net.minecraft.world.entity.item.ItemEntity(h.getLevel(), h.absoluteVec(new net.minecraft.world.phys.Vec3(6.5, 1, 9.5)).x, h.absoluteVec(new net.minecraft.world.phys.Vec3(6.5, 1, 9.5)).y,
                    h.absoluteVec(new net.minecraft.world.phys.Vec3(6.5, 1, 9.5)).z, new ItemStack(Items.APPLE, 3));
            drop.setNoPickUpDelay();
            h.getLevel().addFreshEntity(drop);
            be.chore(h.getLevel());
            h.assertTrue(chest.countItem(Items.APPLE) == 0 && drop.isAlive(), "not something just dropped");
            for (int i = 0; i < 201; i++) drop.tick();
            be.chore(h.getLevel());
            h.assertTrue(chest.countItem(Items.APPLE) == 3 && !drop.isAlive(), "picked up after a while: " + chest.countItem(Items.APPLE));
            // a pair of sheep and wheat in the chest
            var a = h.spawn(net.minecraft.world.entity.EntityType.SHEEP, new BlockPos(10, 0, 10));
            var b = h.spawn(net.minecraft.world.entity.EntityType.SHEEP, new BlockPos(11, 0, 10));
            chest.setItem(5, new ItemStack(Items.WHEAT, 4));
            int before = chest.countItem(Items.WHEAT);
            be.chore(h.getLevel());
            h.assertTrue(a.isInLove() && b.isInLove() && chest.countItem(Items.WHEAT) == before - 2, "two sheep fed with wheat from the chest");
            a.discard(); b.discard();
            chest.clearContent();
            h.setBlock(new BlockPos(9, 0, 8), net.minecraft.world.level.block.Blocks.AIR);
            h.setBlock(new BlockPos(8, 0, 8), net.minecraft.world.level.block.Blocks.AIR);
            done(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void decorationsMakeTheHouseCosier(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 2, 0, 2);
        var be = house(h, p);
        be.measureComfort(h.getLevel());
        int bare = be.comfort();
        h.setBlock(new BlockPos(6, 0, 8), net.minecraft.world.level.block.Blocks.POPPY);
        h.setBlock(new BlockPos(7, 0, 6), net.minecraft.world.level.block.Blocks.LANTERN);
        h.setBlock(new BlockPos(10, 0, 8), net.minecraft.world.level.block.Blocks.BOOKSHELF);
        h.setBlock(new BlockPos(8, 0, 10), net.minecraft.world.level.block.Blocks.RED_CARPET);
        h.setBlock(new BlockPos(9, 0, 10), net.minecraft.world.level.block.Blocks.POPPY); // a second flower adds nothing
        be.measureComfort(h.getLevel());
        h.assertTrue(bare == 0 && be.comfort() == 4, "four kinds of decoration: " + bare + " -> " + be.comfort());
        h.assertTrue(cubicdreams.fairycompanion.entity.FairyHouse.comfort(p) == 4, "her house counts as cosy for you");
        h.setBlock(new BlockPos(8, 0, 8), net.minecraft.world.level.block.Blocks.AIR);
        done(h, p);
    }

    // ------------------------------------------------------------------ T1, T2, T3, T5

    @GameTest(template = ARENA, timeoutTicks = 60)
    public static void criticalHitGetsAFollowUpSparkHalfASecondLater(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        teach(p, cubicdreams.fairycompanion.data.FairyTree.Branch.COMBAT, 3);
        var z = h.spawn(net.minecraft.world.entity.EntityType.SPIDER, new BlockPos(10, 0, 8)); // a zombie would burn in daylight
        z.setNoAi(true);
        h.runAfterDelay(2, () -> {
            float full = z.getHealth();
            cubicdreams.fairycompanion.entity.FairyCombat.criticalHit(p, z);
            cubicdreams.fairycompanion.entity.FairyCombat.tickCrit(p);
            h.assertTrue(z.getHealth() == full, "not at once (the hit itself lands first)");
            h.runAfterDelay(12, () -> {
                cubicdreams.fairycompanion.entity.FairyCombat.tickCrit(p);
                h.assertTrue(z.getHealth() < full, "her spark follows: " + full + " -> " + z.getHealth());
                float after = z.getHealth();
                cubicdreams.fairycompanion.entity.FairyCombat.criticalHit(p, z); // too soon for another
                z.invulnerableTime = 0;
                h.runAfterDelay(12, () -> {
                    cubicdreams.fairycompanion.entity.FairyCombat.tickCrit(p);
                    h.assertTrue(z.getHealth() == after, "at most every 2 seconds");
                    z.discard();
                    done(h, p);
                });
            });
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 80)
    public static void swarmSpiritsRingAboveYouThenDive(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        teach(p, cubicdreams.fairycompanion.data.FairyTree.Branch.COMBAT, 5);
        var z = h.spawn(net.minecraft.world.entity.EntityType.ZOMBIE, new BlockPos(12, 0, 12));
        z.setNoAi(true);
        boolean[] called = {false};
        h.onEachTick(() -> {
            if (!called[0] && cubicdreams.fairycompanion.entity.FairyManager.get(p) != null)
                called[0] = cubicdreams.fairycompanion.entity.FairySwarm.call(p, cubicdreams.fairycompanion.entity.FairyManager.get(p), fairy(p));
            if (called[0]) cubicdreams.fairycompanion.entity.FairySwarm.tick(p);
        });
        h.runAfterDelay(22, () -> {
            h.assertTrue(called[0] && cubicdreams.fairycompanion.entity.FairySwarm.gathering(p), "the spirits gather first");
            var pos = cubicdreams.fairycompanion.entity.FairySwarm.spiritPositions(p);
            double above = pos.stream().mapToDouble(v -> v.y - p.getY()).average().orElse(0);
            double spread = pos.stream().mapToDouble(v -> Math.hypot(v.x - p.getX(), v.z - p.getZ())).average().orElse(0);
            h.assertTrue(above > 2.6 && spread > 1.5 && spread < 3, "in a ring above you: " + above + " up, " + spread + " out");
        });
        h.runAfterDelay(60, () -> {
            h.assertTrue(!cubicdreams.fairycompanion.entity.FairySwarm.gathering(p), "then they dive in");
            double near = cubicdreams.fairycompanion.entity.FairySwarm.spiritPositions(p).stream().filter(v -> v.distanceTo(z.position()) < 3).count();
            h.assertTrue(near > 0, "some are on the zombie");
            cubicdreams.fairycompanion.entity.FairySwarm.forget(p);
            z.discard();
            done(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void elytraFormationAndOneBoostAMinute(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        teach(p, cubicdreams.fairycompanion.data.FairyTree.Branch.HAZARDS, 2);
        h.runAfterDelay(2, () -> {
            var f = cubicdreams.fairycompanion.entity.FairyManager.get(p);
            h.assertTrue(cubicdreams.fairycompanion.entity.FairyFlight.slot(p, f) == null, "no formation on foot");
            p.setXRot(0);
            p.setYRot(0);
            p.startFallFlying();
            var slot = cubicdreams.fairycompanion.entity.FairyFlight.slot(p, f);
            h.assertTrue(slot != null && slot.subtract(p.position()).dot(p.getLookAngle()) < 0, "she flies behind you: " + slot);
            p.setDeltaMovement(0, 0, 0.3);
            cubicdreams.fairycompanion.entity.FairyFlight.tickSecond(p);
            double v = p.getDeltaMovement().z;
            h.assertTrue(v > 1.0, "a push forward when slow: " + v);
            p.setDeltaMovement(0, 0, 0.3);
            cubicdreams.fairycompanion.entity.FairyFlight.tickSecond(p);
            h.assertTrue(p.getDeltaMovement().z < 0.31, "once a minute");
            p.stopFallFlying();
            done(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void focusGlowsWithASlowPulseAndHushesIdleChatter(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        teach(p, cubicdreams.fairycompanion.data.FairyTree.Branch.COMPANION, 3);
        h.runAfterDelay(2, () -> {
            var f = cubicdreams.fairycompanion.entity.FairyManager.get(p);
            h.assertTrue(!f.isFocused() && cubicdreams.fairycompanion.entity.FairyChatter.talkers(p).contains(f), "before: no pulse, she may chatter");
            cubicdreams.fairycompanion.entity.FairyFocus.toggle(p, f.getProfileId());
            f.syncProfile(fairy(p));
            h.assertTrue(f.isFocused() && !cubicdreams.fairycompanion.entity.FairyChatter.talkers(p).contains(f), "Focus: the pulse, and no idle chatter");
            cubicdreams.fairycompanion.entity.FairyFocus.toggle(p, f.getProfileId());
            f.syncProfile(fairy(p));
            h.assertTrue(!f.isFocused(), "off again");
            done(h, p);
        });
    }
}
