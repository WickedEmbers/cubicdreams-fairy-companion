package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.FairyCompanion;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static cubicdreams.fairycompanion.gametest.FairyGameTests.*;

/** 2.0.2: quests that keep their promise next to other mods. */
@GameTestHolder(FairyCompanion.MODID)
@PrefixGameTestTemplate(false)
public final class Quests202Tests {
    /** Another mod hands the thief a sword later on (a chunk loads again, for example): within a second he holds her thing again. */
    @GameTest(template = "arena", batch = "quests202", timeoutTicks = 60)
    public static void theThiefTakesHerThingBack(GameTestHelper h) {
        clearArena(h);
        var p = player(h, 8, 0, 8);
        summon(p);
        FairyManager.updateLeader(p, q -> q.withExtra("enemy", "minecraft:zombie").withExtra("favourite", "minecraft:apple"));
        int min = FairyQuests.NEMESIS_MIN, max = FairyQuests.NEMESIS_MAX;
        boolean shy = FairyQuests.LIGHT_SHY;
        h.runAfterDelay(2, () -> {
            try {
                FairyQuests.NEMESIS_MIN = 3; FairyQuests.NEMESIS_MAX = 6; FairyQuests.LIGHT_SHY = false;
                h.assertTrue(FairyQuests.startNemesis(p, FairyManager.get(p)), "she asks");
            } finally { FairyQuests.NEMESIS_MIN = min; FairyQuests.NEMESIS_MAX = max; FairyQuests.LIGHT_SHY = shy; }
            var thief = (Mob) h.getLevel().getEntity(FairyQuests.of(p).target);
            thief.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.DIAMOND_SWORD));
            FairyQuests.tickSecond(p);
            h.assertTrue(thief.getMainHandItem().is(Items.APPLE), "holds " + thief.getMainHandItem());
            FairyQuests.end(p, false);
            done(h, p);
        });
    }

    /** 2.0.3: she loses a little happiness when her thing stays gone, by time or by giving up, but not when the quest just ends. */
    @GameTest(template = "arena", batch = "quests202", timeoutTicks = 60)
    public static void sheSulksOverHerLostThing(GameTestHelper h) {
        clearArena(h);
        var p = player(h, 8, 0, 8);
        summon(p);
        int min = FairyQuests.NEMESIS_MIN, max = FairyQuests.NEMESIS_MAX;
        boolean shy = FairyQuests.LIGHT_SHY;
        h.runAfterDelay(2, () -> {
            try {
                FairyQuests.NEMESIS_MIN = 3; FairyQuests.NEMESIS_MAX = 6; FairyQuests.LIGHT_SHY = false;
                for (String how : java.util.List.of("time", "give up", "log out")) {
                    FairyManager.updateLeader(p, q -> q.withExtra("enemy", "minecraft:zombie").withExtra("favourite", "minecraft:apple").withHappiness(60));
                    h.assertTrue(FairyQuests.startNemesis(p, FairyManager.get(p)), "she asks: " + how);
                    switch (how) {
                        case "time" -> { FairyQuests.of(p).until = 0; FairyQuests.tickSecond(p); }
                        case "give up" -> FairyQuests.giveUp(p);
                        default -> FairyQuests.forget(p);
                    }
                    h.assertTrue(FairyQuests.of(p) == null, "over: " + how);
                    int want = how.equals("log out") ? 60 : 55;
                    h.assertTrue(fairy(p).happiness() == want, how + ": " + fairy(p).happiness() + ", expected " + want);
                }
            } finally { FairyQuests.NEMESIS_MIN = min; FairyQuests.NEMESIS_MAX = max; FairyQuests.LIGHT_SHY = shy; }
            done(h, p);
        });
    }

    /** She only offers "fetch me three things" where three things can be found. */
    @GameTest(template = "arena", batch = "quests202", timeoutTicks = 60)
    public static void noFetchInvitationShePromisesInVain(GameTestHelper h) {
        clearArena(h);
        var p = player(h, 8, 1, 8);
        summon(p);
        int range = FairyQuests.FETCH_RANGE;
        try {
            FairyQuests.FETCH_RANGE = 2;
            for (int x = 6; x <= 10; x++) for (int z = 6; z <= 10; z++) h.setBlock(x, 0, z, Blocks.OAK_PLANKS);
            var a = new Adventure(p, Adventure.Source.QUEST, "fetch", FairyManager.get(p), FairyManager.get(p).getProfileId());
            boolean bare = Storybook.prepare(p, a);
            h.setBlock(6, 0, 6, Blocks.SAND); h.setBlock(7, 0, 6, Blocks.CLAY); h.setBlock(8, 0, 6, Blocks.PUMPKIN);
            h.assertTrue(!bare, "nothing here to ask for");
            h.assertTrue(Storybook.prepare(p, a), "sand, clay and a pumpkin");
        } finally { FairyQuests.FETCH_RANGE = range; }
        done(h, p);
    }
}
