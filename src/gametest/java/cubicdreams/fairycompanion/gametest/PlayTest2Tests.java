package cubicdreams.fairycompanion.gametest;

import cubicdreams.fairycompanion.Config;
import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.entity.FairyEntity;
import cubicdreams.fairycompanion.entity.FairyManager;
import cubicdreams.fairycompanion.entity.FairyPersonality;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static cubicdreams.fairycompanion.gametest.FairyGameTests.*;

/** 0.41.0: fixes from the second play test (happiness cooldowns, the company cap, rarer hum duets and playdates). */
@GameTestHolder(FairyCompanion.MODID)
@PrefixGameTestTemplate(false)
public final class PlayTest2Tests {
    private static final String ARENA = "arena";
    private static final InteractionHand MAIN = InteractionHand.MAIN_HAND;

    private static void set(ServerPlayer p, FairyEntity f, int happiness, float sparkle) {
        FairyManager.updateLeader(p, q -> q.withHappiness(happiness).withSparkle(sparkle).withExtra("favourite", "minecraft:diamond")); // her love must not be the test snack
        f.syncProfile(fairy(p));
    }

    private static long now(GameTestHelper h) { return h.getLevel().getServer().overworld().getGameTime(); }

    @GameTest(template = ARENA, timeoutTicks = 20)
    public static void newDefaults(GameTestHelper h) {
        h.assertTrue(Config.SNACK_JOY_MINUTES.getDefault() == 1 && Config.PET_JOY_MINUTES.getDefault() == 3 && Config.COMPANY_JOY_CAP.getDefault() == 75,
                "snack joy once a minute, petting every 3 minutes, company up to 75");
        h.assertTrue(Config.HUM_MINUTES.getDefault() == 5 && Config.PLAYDATE_MINUTES.getDefault() == 5 && FairyPersonality.HUM_EVERY == 160,
                "one hum duet and one playdate every 5 minutes, the tune every 8 s");
        h.succeed();
    }

    @GameTest(template = ARENA, timeoutTicks = 100)
    public static void snacksCheerHerOnlyOnceAMinuteButStillFeedHer(GameTestHelper h) {
        ServerPlayer p = player(h, 8, 1, 8);
        summon(p);
        FairyEntity f = FairyManager.get(p);
        set(p, f, 50, 10);
        p.setItemInHand(MAIN, new ItemStack(Items.WHEAT_SEEDS, 64));
        p.interactOn(f, MAIN);
        h.assertTrue(fairy(p).happiness() == 53, "the first seed: +3, got " + fairy(p).happiness());
        h.runAfterDelay(25, () -> { // past the 1-second eating guard
            float before = fairy(p).currentSparkle();
            p.interactOn(f, MAIN);
            h.assertTrue(fairy(p).happiness() == 53, "a second seed within the minute: no happiness, got " + fairy(p).happiness());
            h.assertTrue(fairy(p).currentSparkle() > before && p.getMainHandItem().getCount() == 62, "but she eats it and it refills sparkle");
            FairyManager.updateLeader(p, q -> q.withSparkle(q.maxSparkle()));
            f.syncProfile(fairy(p));
            h.runAfterDelay(25, () -> {
                p.interactOn(f, MAIN);
                h.assertTrue(p.getMainHandItem().getCount() == 62 && fairy(p).happiness() == 53, "full of sparkle and in the minute: a polite no, nothing eaten");
                FairyManager.updateLeader(p, q -> q.withTimer(FairyEntity.SNACK_JOY, 0));
                f.syncProfile(fairy(p));
                h.runAfterDelay(25, () -> {
                    p.interactOn(f, MAIN);
                    h.assertTrue(fairy(p).happiness() == 56 && p.getMainHandItem().getCount() == 61, "the minute is over: +3 again, got " + fairy(p).happiness());
                    done(h, p);
                });
            });
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 100)
    public static void theFairyTreatSharesTheSnackMinute(GameTestHelper h) {
        ServerPlayer p = player(h, 8, 1, 8);
        summon(p);
        FairyEntity f = FairyManager.get(p);
        set(p, f, 50, 10);
        p.setItemInHand(MAIN, new ItemStack(Items.POPPY, 1));
        p.interactOn(f, MAIN);
        h.assertTrue(fairy(p).happiness() == 53, "a flower: +3");
        h.runAfterDelay(25, () -> {
            set(p, f, 53, 10);
            p.setItemInHand(MAIN, new ItemStack(FairyCompanion.FAIRY_TREAT.get(), 2));
            p.interactOn(f, MAIN);
            h.assertTrue(fairy(p).happiness() == 53 && p.getMainHandItem().getCount() == 1, "a Fairy Treat in the same minute: eaten, no happiness");
            h.assertTrue(fairy(p).currentSparkle() >= fairy(p).maxSparkle() - 0.01F, "but her sparkle is full");
            h.runAfterDelay(25, () -> {
                p.interactOn(f, MAIN);
                h.assertTrue(p.getMainHandItem().getCount() == 1, "full and in the minute: she hands the next one back");
                FairyManager.updateLeader(p, q -> q.withTimer(FairyEntity.SNACK_JOY, 0).withSparkle(10));
                f.syncProfile(fairy(p));
                h.runAfterDelay(25, () -> {
                    p.interactOn(f, MAIN);
                    h.assertTrue(fairy(p).happiness() == 83 && p.getMainHandItem().isEmpty(), "after the minute: +30, got " + fairy(p).happiness());
                    done(h, p);
                });
            });
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void pettingCheersHerOnlyEveryThreeMinutes(GameTestHelper h) {
        ServerPlayer p = player(h, 8, 1, 8);
        summon(p);
        FairyEntity f = FairyManager.get(p);
        set(p, f, 50, 10);
        p.setItemInHand(MAIN, ItemStack.EMPTY);
        long t = now(h);
        f.pet(p);
        h.assertTrue(fairy(p).happiness() == 54, "a pet: +4, got " + fairy(p).happiness());
        h.assertTrue(fairy(p).timer(FairyEntity.PET_JOY) == t + 3 * 1200L, "the next one counts in 3 minutes");
        f.pet(p);
        f.pet(p);
        h.assertTrue(fairy(p).happiness() == 54, "more pets in between: no happiness, got " + fairy(p).happiness());
        FairyManager.updateLeader(p, q -> q.withTimer(FairyEntity.PET_JOY, 0));
        f.pet(p);
        h.assertTrue(fairy(p).happiness() == 58, "after 3 minutes: +4 again");
        done(h, p);
    }

    /** The once-a-minute drift runs when the server tick is in the first second of a minute: wait for it. */
    @GameTest(template = ARENA, timeoutTicks = 1400)
    public static void companyLiftsHerOnlyTo75(GameTestHelper h) {
        ServerPlayer p = player(h, 8, 1, 8);
        summon(p);
        FairyEntity f = FairyManager.get(p);
        f.pet(p); // petted just now, so she isn't "ignored"
        boolean[] ran = {false};
        h.onEachTick(() -> {
            if (ran[0] || h.getLevel().getServer().getTickCount() % 1200 >= 10) return;
            ran[0] = true;
            set(p, f, 74, 10);
            p.setYRot(p.getYRot() + 30); // active
            FairyManager.tickSecond(p);
            int below = fairy(p).happiness() - 74;
            set(p, f, 75, 10);
            p.setYRot(p.getYRot() + 30);
            FairyManager.tickSecond(p);
            int at = fairy(p).happiness() - 75;
            h.assertTrue(below == at + 1, "company adds +1 below 75 but not at 75: " + below + " vs " + at);
            done(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void humDuetsAndPlaydatesShareOneClock(GameTestHelper h) {
        ServerPlayer p = player(h, 8, 1, 8);
        ServerPlayer other = player(h, 2, 1, 2);
        summon(p);
        h.runAfterDelay(2, () -> {
            FairyEntity f = FairyManager.get(p);
            FairyPersonality.forgetClocks();
            long t = now(h);
            Vec3 near = f.position().add(6, 0, 0), far = f.position().add(40, 0, 0);
            h.assertTrue(FairyPersonality.humFree(p, f.position(), t) && FairyPersonality.playdateFree(p, f.position(), t), "free at first");
            FairyPersonality.noteHum(p, f, t);
            h.assertTrue(!FairyPersonality.humFree(p, far, t + 100), "the same player: no second duet, even far away");
            h.assertTrue(!FairyPersonality.humFree(other, near, t + 100), "another player's fairy within 16 blocks: none either");
            h.assertTrue(FairyPersonality.humFree(other, far, t + 100), "another player far away may");
            h.assertTrue(FairyPersonality.playdateFree(p, f.position(), t + 100), "a hum doesn't use up the playdate clock");
            h.assertTrue(!FairyPersonality.humFree(p, f.position(), t + 5 * 1200 - 1) && FairyPersonality.humFree(p, f.position(), t + 5 * 1200), "free again after 5 minutes");
            FairyPersonality.notePlaydate(p, f, t);
            h.assertTrue(!FairyPersonality.playdateFree(p, far, t + 100) && !FairyPersonality.playdateFree(other, near, t + 100), "playdates: the same rules");
            FairyPersonality.forgetClocks();
            h.getLevel().removePlayerImmediately(other, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
            done(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 20)
    public static void theSoundButtonMutesFairySoundsOnly(GameTestHelper h) {
        var all = cubicdreams.fairycompanion.ClientConfig.Sounds.ALL;
        var alerts = cubicdreams.fairycompanion.ClientConfig.Sounds.ALERTS;
        var off = cubicdreams.fairycompanion.ClientConfig.Sounds.OFF;
        h.assertTrue(cubicdreams.fairycompanion.ClientConfig.SOUNDS.getDefault() == all, "everything audible by default");
        h.assertTrue(!cubicdreams.fairycompanion.ClientConfig.muted("cubicdreams_fairy_companion", "fairy.hum", all), "All: the hum plays");
        h.assertTrue(cubicdreams.fairycompanion.ClientConfig.muted("cubicdreams_fairy_companion", "fairy.hum", alerts) && cubicdreams.fairycompanion.ClientConfig.muted("cubicdreams_fairy_companion", "fairy.giggle", alerts), "Alerts: no hum, no giggle");
        h.assertTrue(!cubicdreams.fairycompanion.ClientConfig.muted("cubicdreams_fairy_companion", "fairy.alert", alerts) && !cubicdreams.fairycompanion.ClientConfig.muted("cubicdreams_fairy_companion", "fx.chime", alerts), "Alerts: warnings and their notes stay");
        h.assertTrue(cubicdreams.fairycompanion.ClientConfig.muted("cubicdreams_fairy_companion", "fairy.alert", off) && cubicdreams.fairycompanion.ClientConfig.muted("cubicdreams_fairy_companion", "fx.chime", off), "Off: everything of hers is muted");
        h.assertTrue(!cubicdreams.fairycompanion.ClientConfig.muted("minecraft", "entity.allay.ambient_without_item", off), "never another mod's or vanilla sounds");
        h.succeed();
    }
}
