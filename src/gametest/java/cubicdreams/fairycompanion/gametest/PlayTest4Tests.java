package cubicdreams.fairycompanion.gametest;

import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.FairyProfile;
import cubicdreams.fairycompanion.data.FairyTree;
import cubicdreams.fairycompanion.entity.FairyEntity;
import cubicdreams.fairycompanion.entity.FairyExplorer;
import cubicdreams.fairycompanion.entity.FairyManager;
import cubicdreams.fairycompanion.entity.FairyTraining;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

import static cubicdreams.fairycompanion.gametest.FairyGameTests.*;

/** 1.0.2: abilities with several fairies, the Big job leash and the happiness floor (the notes after play test 3). */
@GameTestHolder(FairyCompanion.MODID)
@PrefixGameTestTemplate(false)
public final class PlayTest4Tests {
    private static final String ARENA = "arena";

    /** Befriends a second fairy (she comes out) and teaches her this branch up to this tier. @return her profile id. */
    private static UUID second(ServerPlayer p, FairyTree.Branch b, int tier) {
        UUID lead = fairy(p).id();
        FairyManager.befriend(p, 0x8AF0E6);
        FairyManager.ensure(p);
        UUID id = FairyManager.all(p).stream().map(FairyEntity::getProfileId).filter(x -> !x.equals(lead)).findFirst().orElseThrow();
        FairyManager.updateFairy(p, id, q -> { while (q.tier(b) < tier) q = q.addBonusPoints(1).learn(b); return q; });
        return id;
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void eachRingFairyHasHerOwnRest(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        teach(p, FairyTree.Branch.EXPLORER, 3);
        summon(p);
        UUID other = second(p, FairyTree.Branch.EXPLORER, 3);
        h.assertTrue(FairyManager.all(p).size() == 2, "both out: " + FairyManager.all(p).size());
        BlockPos spot = h.absolutePos(new BlockPos(3, 0, 3));
        p.setData(FairyCompanion.FAIRY_DATA, p.getData(FairyCompanion.FAIRY_DATA).withMark("glade", net.minecraft.core.GlobalPos.of(h.getLevel().dimension(), spot)));
        var err = FairyExplorer.ring(p, "place:mark:glade");
        h.assertTrue(err == null, "the first ring works: " + (err == null ? "" : err.getString()));
        h.assertTrue(FairyExplorer.ringWaitMinutes(p) == 0, "the other fairy is still ready");
        err = FairyExplorer.ring(p, "place:mark:glade");
        h.assertTrue(err == null, "so a second ring works with her: " + (err == null ? "" : err.getString()));
        long now = p.server.overworld().getGameTime();
        var d = p.getData(FairyCompanion.FAIRY_DATA);
        h.assertTrue(!d.profile(other).ready("ring", now) && !d.leaderProfile().ready("ring", now), "now both rest");
        h.assertTrue(FairyExplorer.ring(p, "place:mark:glade") != null && FairyExplorer.ringWaitMinutes(p) == 60, "and a third has to wait");
        done(h, p);
    }

    @GameTest(template = ARENA, timeoutTicks = 400)
    public static void onlyTheBigJobLeadRests(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        teach(p, FairyTree.Branch.COMPANION, 5);
        summon(p);
        UUID first = fairy(p).id(), other = second(p, FairyTree.Branch.COMPANION, 5);
        UUID lead = FairyTraining.bigJobLead(p);
        h.assertTrue(lead != null, "a rested Big-job fairy leads");
        h.setBlock(new BlockPos(10, 0, 10), Blocks.ANDESITE);
        h.assertTrue(FairyTraining.startBigJob(p, h.absolutePos(new BlockPos(10, 0, 10)), lead) == 1, "a one-block job");
        keepTraining(h, p);
        h.succeedWhen(() -> {
            h.assertTrue(!FairyTraining.bigJobRunning(p), "the job is finished");
            long now = p.server.overworld().getGameTime();
            var d = p.getData(FairyCompanion.FAIRY_DATA);
            FairyProfile l = d.profile(lead), o = d.profile(lead.equals(other) ? first : other);
            h.assertTrue(!l.ready("bigjob", now), "the lead rests");
            h.assertTrue(o.ready("bigjob", now), "the helper doesn't");
            h.assertTrue(o.id().equals(FairyTraining.bigJobLead(p)), "so she can lead the next one");
            itemsNear(h, p.position(), 3, net.minecraft.world.item.Items.ANDESITE).forEach(net.minecraft.world.entity.Entity::discard);
            FairyManager.remove(p);
            h.getLevel().removePlayerImmediately(p, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 20)
    public static void bigJobLeashAndHappinessFloor(GameTestHelper h) {
        h.assertTrue(FairyEntity.BIG_JOB_LEASH == 64, "during a Big job she may work 64 blocks from you");
        h.assertTrue(FairyManager.weatherLoss(80, 5) == 75, "losses count as before above the floor");
        h.assertTrue(FairyManager.weatherLoss(27, 5) == 25, "but stop at 25");
        h.assertTrue(FairyManager.weatherLoss(25, 5) == 25 && FairyManager.weatherLoss(10, 5) == 10, "and never take her lower");
        h.succeed();
    }

    /** 1.0.4: fire protection near lava is once per lava visit for the whole group (it used to come back from fairy to fairy). */
    @GameTest(template = ARENA, timeoutTicks = 300)
    public static void forethoughtFireIsOncePerLavaVisit(GameTestHelper h) {
        clearArena(h);
        h.setBlock(new BlockPos(10, -1, 8), Blocks.STONE);
        h.setBlock(new BlockPos(10, 0, 8), Blocks.LAVA);
        ServerPlayer p = player(h, 8, 1, 8);
        teach(p, FairyTree.Branch.HAZARDS, 4);
        summon(p);
        second(p, FairyTree.Branch.HAZARDS, 4);
        var fire = net.minecraft.world.effect.MobEffects.FIRE_RESISTANCE;
        FairyManager.forEachOut(p, f -> cubicdreams.fairycompanion.entity.FairyGuard.check(p));
        h.assertTrue(p.hasEffect(fire) && cubicdreams.fairycompanion.entity.FairyGuard.usedForTests(p)[2], "fire protection near lava, once");
        p.removeEffect(fire);
        FairyManager.forEachOut(p, f -> cubicdreams.fairycompanion.entity.FairyGuard.check(p));
        h.assertTrue(!p.hasEffect(fire), "the second fairy doesn't cast it again on the same visit");
        h.setBlock(new BlockPos(10, 0, 8), Blocks.AIR);
        h.runAfterDelay(cubicdreams.fairycompanion.entity.FairyGuard.AWAY_FROM_LAVA_SECONDS * 20 + 5, () -> {
            FairyManager.forEachOut(p, f -> cubicdreams.fairycompanion.entity.FairyGuard.check(p));
            h.assertTrue(!cubicdreams.fairycompanion.entity.FairyGuard.usedForTests(p)[2], "ten seconds away from lava: ready again");
            h.setBlock(new BlockPos(10, 0, 8), Blocks.LAVA);
            FairyManager.forEachOut(p, f -> cubicdreams.fairycompanion.entity.FairyGuard.check(p));
            h.assertTrue(p.hasEffect(fire), "and protects you on the next lava visit");
            h.setBlock(new BlockPos(10, 0, 8), Blocks.AIR);
            p.removeAllEffects();
            done(h, p);
        });
    }

    /** 1.0.4: a fairy left far behind (after a long teleport) is replaced by a fresh one at your side. */
    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void aFairyLeftFarBehindComesBack(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        FairyEntity old = FairyManager.get(p);
        h.assertTrue(old != null, "she's out");
        old.moveTo(old.getX() + FairyManager.LOST_DISTANCE + 20, old.getY(), old.getZ(), 0, 0);
        FairyManager.ensure(p);
        FairyEntity now = FairyManager.get(p);
        h.assertTrue(now != null && now != old && now.distanceTo(p) < 8, "a fresh fairy at your side");
        h.assertTrue(old.isRemoved(), "and the one left behind is gone");
        done(h, p);
    }

    /** 1.0.5: the fairy from the jar pops out in her own colour when a heart stone is crafted, then flies off. */
    @GameTest(template = ARENA, timeoutTicks = 200)
    public static void theJarFairyHelpsBuildTheHeartStone(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        var grid = new net.minecraft.world.SimpleContainer(9);
        var jar = new net.minecraft.world.item.ItemStack(FairyCompanion.FAIRY_JAR.get());
        cubicdreams.fairycompanion.item.FairyJarItem.setColor(jar, 0x9B4DFF);
        grid.setItem(4, jar);
        FairyTraining.heartStoneHelper(p, grid);
        var near = h.getLevel().getEntitiesOfClass(cubicdreams.fairycompanion.entity.WildFairyEntity.class, p.getBoundingBox().inflate(4));
        h.assertTrue(near.size() == 1 && near.get(0).getColor() == 0x9B4DFF, "she pops out in her own colour: " + near.size());
        var w = near.get(0);
        h.succeedWhen(() -> {
            h.assertTrue(w.isRemoved(), "and flies off after circling the stone");
            done(h, p);
        });
    }

    /** 1.0.5: the Big job may take apart Allthemodium's ores, which the game calls unbreakable. */
    @GameTest(template = ARENA, timeoutTicks = 20)
    public static void bigJobMayTakeApartAtmOres(GameTestHelper h) {
        h.assertTrue(FairyTraining.UNBREAKABLE_OK.location().getPath().equals("big_job_unbreakable_ok"), "the tag exists");
        h.assertTrue(!net.minecraft.world.level.block.Blocks.BEDROCK.defaultBlockState().is(FairyTraining.UNBREAKABLE_OK), "never bedrock");
        h.assertTrue(cubicdreams.fairycompanion.Config.SENSE_HEIGHT.getDefault() == 16, "nemesis and dreads: 16 blocks above or below");
        h.succeed();
    }
}
