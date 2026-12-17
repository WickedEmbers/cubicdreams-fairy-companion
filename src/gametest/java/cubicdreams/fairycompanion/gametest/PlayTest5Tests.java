package cubicdreams.fairycompanion.gametest;

import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.FairyProfile;
import cubicdreams.fairycompanion.entity.FairyEntity;
import cubicdreams.fairycompanion.entity.FairyFarewell;
import cubicdreams.fairycompanion.entity.FairyManager;
import cubicdreams.fairycompanion.entity.FairyMemories;
import cubicdreams.fairycompanion.entity.WildFairyEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

import static cubicdreams.fairycompanion.gametest.FairyGameTests.*;

/** 1.1.0: saying goodbye, reunions and the wild fairies' flying height (sections A and J). */
@GameTestHolder(FairyCompanion.MODID)
@PrefixGameTestTemplate(false)
public final class PlayTest5Tests {
    private static final String ARENA = "arena";

    /** A second fairy who has been your friend for this many days. @return her id. */
    private static UUID friendFor(ServerPlayer p, long days) {
        summon(p);
        UUID lead = fairy(p).id();
        FairyManager.befriend(p, 0x8AF0E6);
        FairyManager.ensure(p);
        UUID id = p.getData(FairyCompanion.FAIRY_DATA).roster().stream().map(FairyProfile::id).filter(x -> !x.equals(lead)).findFirst().orElseThrow();
        long met = p.server.overworld().getGameTime() - days * 24000L;
        FairyManager.updateFairy(p, id, q -> q.withExtra(FairyMemories.MET_TIME, Long.toString(met)).withExtra("favourite", "minecraft:apple").withName("Pip"));
        return id;
    }

    private static int count(ServerPlayer p, net.minecraft.world.item.Item i) {
        int n = 0;
        for (ItemStack s : p.getInventory().items) if (s.is(i)) n += s.getCount();
        return n;
    }

    @GameTest(template = ARENA, timeoutTicks = 200)
    public static void aShortGoodbyeLeavesAFlower(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        UUID id = friendFor(p, 0);
        h.assertTrue(FairyFarewell.release(p, id), "she says goodbye");
        h.assertTrue(p.getData(FairyCompanion.FAIRY_DATA).profile(id) == null && p.getData(FairyCompanion.FAIRY_DATA).roster().size() == 1, "she left the roster");
        h.assertTrue(FairyFarewell.of(p).find(id) != null, "and is kept for a reunion");
        h.succeedWhen(() -> {
            h.assertTrue(p.getInventory().items.stream().anyMatch(s -> s.is(net.minecraft.tags.ItemTags.SMALL_FLOWERS)), "a flower");
            h.assertTrue(count(p, FairyCompanion.PRESSED_FLOWER.get()) == 0, "no keepsake under 3 days");
            done(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 400)
    public static void aLongGoodbyeLeavesKeepsakeFavouriteAndLocket(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        UUID id = friendFor(p, 31);
        h.assertTrue(FairyFarewell.release(p, id), "she says goodbye");
        h.succeedWhen(() -> {
            h.assertTrue(count(p, FairyCompanion.PRESSED_FLOWER.get()) == 1 && count(p, FairyCompanion.FAIRY_LOCKET.get()) == 1 && count(p, Items.APPLE) == 1,
                    "keepsake, locket and her favourite thing");
            ItemStack k = p.getInventory().items.stream().filter(s -> s.is(FairyCompanion.FAIRY_LOCKET.get())).findFirst().orElseThrow();
            var tag = k.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA).copyTag();
            h.assertTrue(tag.getString("Fairy").equals("Pip") && tag.getLong("Days") == 31, "it remembers her: " + tag);
            done(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 20)
    public static void yourOnlyFairyStays(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        h.assertTrue(!FairyFarewell.release(p, fairy(p).id()) && p.getData(FairyCompanion.FAIRY_DATA).roster().size() == 1, "the only fairy stays");
        done(h, p);
    }

    @GameTest(template = ARENA, timeoutTicks = 60)
    public static void aReunionBringsHerBackExactlyAsSheWas(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        UUID id = friendFor(p, 5);
        FairyManager.updateFairy(p, id, q -> q.addBonusPoints(1).learn(cubicdreams.fairycompanion.data.FairyTree.Branch.HEALING).withHappiness(83));
        FairyProfile before = p.getData(FairyCompanion.FAIRY_DATA).profile(id);
        FairyFarewell.release(p, id);
        WildFairyEntity.reunion(p, FairyFarewell.of(p).find(id), WildFairyEntity.HEY);
        var near = h.getLevel().getEntitiesOfClass(WildFairyEntity.class, p.getBoundingBox().inflate(20), w -> w.actorKind() == WildFairyEntity.HEY);
        h.assertTrue(near.size() == 1, "she comes: " + near.size());
        ServerPlayer other = player(h, 9, 0, 9);
        h.assertTrue(!near.get(0).broadcastToPlayer(other) && near.get(0).broadcastToPlayer(p), "only her former owner sees her");
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        near.get(0).interact(p, InteractionHand.MAIN_HAND);
        FairyProfile after = p.getData(FairyCompanion.FAIRY_DATA).profile(id);
        h.assertTrue(after != null && after.name().equals("Pip") && after.tiers().equals(before.tiers()) && after.happiness() == 83 && after.color() == before.color()
                && after.trait().equals(before.trait()) && after.extra().equals(before.extra()), "exactly as she was");
        h.assertTrue(FairyFarewell.of(p).find(id) == null && near.get(0).isRemoved(), "and no longer waiting");
        FairyManager.remove(other);
        h.getLevel().removePlayerImmediately(other, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
        done(h, p);
    }

    @GameTest(template = ARENA, timeoutTicks = 20)
    public static void aLocketMeansOneWishFewer(GameTestHelper h) {
        ServerPlayer p = player(h, 8, 0, 8);
        h.assertTrue(FairyFarewell.locketWishes(p, 3) == 3, "three without");
        p.getInventory().add(new ItemStack(FairyCompanion.FAIRY_LOCKET.get()));
        h.assertTrue(FairyFarewell.locketWishes(p, 3) == 2 && FairyFarewell.locketWishes(p, 1) == 1, "one fewer with it, never none");
        done(h, p);
    }

    @GameTest(template = ARENA, timeoutTicks = 20)
    public static void wildFairiesFlyAboveTheGroundAndNoticeYou(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        WildFairyEntity w = FairyCompanion.WILD_FAIRY.get().create(h.getLevel());
        BlockPos at = h.absolutePos(new BlockPos(4, 1, 4));
        int top = h.getLevel().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, at.getX(), at.getZ());
        w.moveTo(at.getX() + 0.5, top + 2.5, at.getZ() + 0.5, 0, 0); // out in the open, above whatever is below
        h.getLevel().addFreshEntity(w);
        for (int i = 0; i < 50; i++) {
            double y = w.flightY(at.getX() + 0.5, at.getZ() + 0.5, false);
            h.assertTrue(y >= top + 1 && y <= top + 8, "1 to 8 blocks above the ground: " + (y - top));
        }
        w.moveTo(p.getX() + 3, p.getY() + 2, p.getZ(), 0, 0); // now near you
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        h.assertTrue(w.noticer() == null, "an empty hand isn't noticed");
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.GLASS_BOTTLE));
        h.assertTrue(w.noticer() == p, "a bottle is");
        w.discard();
        done(h, p);
    }
    private static WildFairyEntity befriending(GameTestHelper h, ServerPlayer p, int wishes) {
        forgetGifts(p);
        cubicdreams.fairycompanion.Config.WILD_WISHES_MIN.set(wishes);
        cubicdreams.fairycompanion.Config.WILD_WISHES_MAX.set(wishes);
        cubicdreams.fairycompanion.Config.WILD_ROUND_MINUTES.set(5);
        var wild = h.spawn(FairyCompanion.WILD_FAIRY.get(), new BlockPos(9, 1, 8));
        wild.setColor(0xFFB3E6);
        wild.befriendBy(p);
        return wild;
    }

    @GameTest(template = ARENA, timeoutTicks = 300)
    public static void aRiddleAnsweredRightCountsAsAWish(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        var wild = befriending(h, p, 3);
        var r = cubicdreams.fairycompanion.entity.FairyRiddles.pick(p.getRandom());
        wild.setRiddle(r);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.POPPY));
        wild.interact(p, InteractionHand.MAIN_HAND);
        h.assertTrue(!wild.isPondering() && p.getMainHandItem().getCount() == 1, "a gift doesn't answer a riddle");
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        boolean[] clicked = {false};
        h.succeedWhen(() -> {
            if (!clicked[0]) {
                if (wild.shownAnswer() != r.right() || wild.tickCount % 60 < 10) throw new net.minecraft.gametest.framework.GameTestAssertException("waiting for the right answer");
                wild.interact(p, InteractionHand.MAIN_HAND);
                clicked[0] = true;
                h.assertTrue(wild.isPondering() && wild.getRiddle() == null, "the right answer");
                throw new net.minecraft.gametest.framework.GameTestAssertException("pondering");
            }
            h.assertTrue(wild.getGranted() == 1 && wild.getGroup() != null, "one wish granted: " + wild.getGranted());
            h.assertTrue(!cubicdreams.fairycompanion.entity.WildFairyEntity.gifts(p).contains(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(r.shown().get(r.right())).toString()), "not remembered as a gift");
            wild.discard();
            done(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 300)
    public static void twoWrongAnswersTurnTheRiddleIntoAWish(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        var wild = befriending(h, p, 3);
        var r = cubicdreams.fairycompanion.entity.FairyRiddles.pick(p.getRandom());
        wild.setRiddle(r);
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        int[] wrong = {0};
        long[] last = {-100};
        h.succeedWhen(() -> {
            if (wrong[0] < 2) {
                int now = wild.tickCount;
                int prev = (wild.shownAnswer() + 2) % 3;
                if (wild.shownAnswer() == r.right() || (now % 60 < 10 && prev == r.right()) || now - last[0] < 5)
                    throw new net.minecraft.gametest.framework.GameTestAssertException("waiting for a wrong answer");
                wild.interact(p, InteractionHand.MAIN_HAND);
                last[0] = now;
                wrong[0]++;
                throw new net.minecraft.gametest.framework.GameTestAssertException("clicked wrong " + wrong[0]);
            }
            h.assertTrue(wild.getRiddle() == null && wild.getGranted() == 0 && wild.getStrikes() == 0 && wild.getFriend() != null && !wild.getWishList().isEmpty(),
                    "an ordinary wish now, no harm done");
            wild.discard();
            done(h, p);
        });
    }

    private static ItemStack sword(GameTestHelper h) {
        ItemStack s = new ItemStack(Items.DIAMOND_SWORD);
        var reg = h.getLevel().registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT);
        s.enchant(reg.getOrThrow(net.minecraft.world.item.enchantment.Enchantments.SHARPNESS), 3);
        return s;
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void givingYourPreciousThingBefriendsHerAndItComesBack(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        ItemStack s = sword(h);
        h.assertTrue(cubicdreams.fairycompanion.entity.FairyPrecious.score(s) > 0 && cubicdreams.fairycompanion.entity.FairyPrecious.score(new ItemStack(Items.IRON_SWORD)) == 0
                && cubicdreams.fairycompanion.entity.FairyPrecious.score(new ItemStack(Items.DIRT)) == 0, "an enchanted diamond sword is precious; iron and dirt aren't");
        var wild = befriending(h, p, 3);
        wild.setPrecious(s);
        p.setItemInHand(InteractionHand.MAIN_HAND, s.copy());
        int before = p.getData(FairyCompanion.FAIRY_DATA).roster().size();
        wild.interact(p, InteractionHand.MAIN_HAND);
        var d = p.getData(FairyCompanion.FAIRY_DATA);
        h.assertTrue(wild.isRemoved() && d.roster().size() == before + 1 && !p.getInventory().items.stream().anyMatch(x -> x.is(Items.DIAMOND_SWORD)), "befriended at once, and she has it: removed " + wild.isRemoved() + ", roster " + d.roster().size() + "/" + before + ", hand " + p.getMainHandItem() + ", precious " + wild.getPrecious() + ", friend " + wild.getFriend());
        var loans = p.getData(FairyCompanion.BORROWED).loans();
        h.assertTrue(loans.size() == 1 && loans.get(0).fairy().equals(d.roster().get(d.roster().size() - 1).id()) && ItemStack.isSameItemSameComponents(loans.get(0).item(), s),
                "kept safe in your data: " + loans);
        cubicdreams.fairycompanion.entity.FairyPrecious.tickSecond(p);
        h.assertTrue(p.getData(FairyCompanion.BORROWED).loans().size() == 1, "not back yet");
        var l = loans.get(0);
        p.setData(FairyCompanion.BORROWED, new cubicdreams.fairycompanion.data.FairyBorrowed(java.util.List.of(new cubicdreams.fairycompanion.data.FairyBorrowed.Loan(l.fairy(), l.name(), l.trait(), l.item(), 0))));
        cubicdreams.fairycompanion.entity.FairyPrecious.tickSecond(p);
        h.assertTrue(p.getData(FairyCompanion.BORROWED).loans().isEmpty() && p.getInventory().items.stream().anyMatch(x -> ItemStack.isSameItemSameComponents(x, s)), "a day later it's back");
        done(h, p);
    }

    @GameTest(template = ARENA, timeoutTicks = 200)
    public static void showingYourPreciousThingCountsAsTwoWishes(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        ItemStack s = sword(h);
        var wild = befriending(h, p, 3);
        wild.setPrecious(s);
        p.setItemInHand(InteractionHand.MAIN_HAND, s.copy());
        h.succeedWhen(() -> {
            h.assertTrue(wild.getGranted() == 2 && wild.getPrecious().isEmpty() && !wild.isRemoved(), "two wishes for showing it: " + wild.getGranted());
            h.assertTrue(p.getMainHandItem().is(Items.DIAMOND_SWORD), "and you keep it");
            wild.discard();
            done(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 120)
    public static void fairiesOpenWoodenDoorsAndCloseThemBehind(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        FairyEntity f = FairyManager.get(p);
        BlockPos door = h.absolutePos(new BlockPos(3, 1, 3));
        h.getLevel().setBlockAndUpdate(door, net.minecraft.world.level.block.Blocks.OAK_DOOR.defaultBlockState());
        h.getLevel().setBlockAndUpdate(door.above(), net.minecraft.world.level.block.Blocks.OAK_DOOR.defaultBlockState().setValue(net.minecraft.world.level.block.DoorBlock.HALF, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER));
        BlockPos iron = h.absolutePos(new BlockPos(4, 1, 3));
        h.getLevel().setBlockAndUpdate(iron, net.minecraft.world.level.block.Blocks.IRON_TRAPDOOR.defaultBlockState());
        f.moveTo(door.getX() + 0.5, door.getY() + 1, door.getZ() + 1.2, 0, 0);
        long now = h.getLevel().getGameTime();
        h.assertTrue(cubicdreams.fairycompanion.entity.FairyDoors.tryOpen(f, p, h.getLevel(), door, now), "she opens the wooden door");
        h.assertTrue(h.getLevel().getBlockState(door).getValue(net.minecraft.world.level.block.DoorBlock.OPEN), "it's open");
        h.assertTrue(!cubicdreams.fairycompanion.entity.FairyDoors.tryOpen(f, p, h.getLevel(), iron, now), "never an iron one");
        f.moveTo(p.getX(), p.getY() + 1.5, p.getZ(), 0, 0); // she flew on
        h.succeedWhen(() -> {
            h.assertTrue(!h.getLevel().getBlockState(door).getValue(net.minecraft.world.level.block.DoorBlock.OPEN), "and closes it behind her");
            done(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 20)
    public static void thePortalHomeIsNamedForItsDimension(GameTestHelper h) {
        h.assertTrue(cubicdreams.fairycompanion.entity.FairyWaypoints.portalKey(net.minecraft.world.level.Level.NETHER).equals("Portal home: Nether"),
                cubicdreams.fairycompanion.entity.FairyWaypoints.portalKey(net.minecraft.world.level.Level.NETHER));
        h.assertTrue(cubicdreams.fairycompanion.entity.FairyWaypoints.portalKey(net.minecraft.world.level.Level.END).equals("Portal home: End"), "End");
        h.succeed();
    }
}
