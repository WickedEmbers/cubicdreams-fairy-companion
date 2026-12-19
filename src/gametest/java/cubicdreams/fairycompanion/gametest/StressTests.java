package cubicdreams.fairycompanion.gametest;

import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.entity.FairyEvents;
import cubicdreams.fairycompanion.entity.FairyManager;
import cubicdreams.fairycompanion.entity.FairyQuests;
import cubicdreams.fairycompanion.entity.WildFairyEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static cubicdreams.fairycompanion.gametest.FairyGameTests.*;

/**
 * Stress and awkward-case tests (1.3.1): lots of players and fairies at once, logging out halfway through things,
 * leaving for another world mid-quest, and nothing left behind in memory afterwards. Timings go to the log as
 * "FAIRY STRESS" lines; the limits are generous, so a slow machine doesn't fail them, only a real problem does.
 */
@GameTestHolder(FairyCompanion.MODID)
@PrefixGameTestTemplate(false)
public final class StressTests {
    private static final String ARENA = "arena";
    private static final Logger LOG = LoggerFactory.getLogger("FairyStress");

    /** Every static map in the mod's server classes that still holds one of these ids. */
    static List<String> leftovers(Collection<UUID> ids) {
        List<String> found = new ArrayList<>();
        String[] classes = {"FairyManager", "FairyQuests", "FairyEvents", "FairyTrails", "FairyCombat", "FairySwarm", "FairyShun", "FairyXp",
                "FairyHelpers", "FairyChatter", "FairyMoments", "FairyBond", "FairyPersonality", "FairyWaypoints", "FairyGrave", "FairyPranks",
                "FairyTraining", "FairyFx", "FairyFarewell", "FairyPrecious", "FairyFocus", "FairyArch", "FairyKnacks", "FairySpells", "FairyGuard",
                "FairyExplorer", "FairyRequests", "FairyCircleWrath", "FairyVoice", "FairyPouch", "FairyTrips"};
        for (String n : classes) {
            Class<?> c;
            try { c = Class.forName("cubicdreams.fairycompanion.entity." + n); } catch (ClassNotFoundException e) { continue; }
            for (Field f : c.getDeclaredFields()) {
                if (!Modifier.isStatic(f.getModifiers()) || !Map.class.isAssignableFrom(f.getType())) continue;
                try {
                    f.setAccessible(true);
                    Map<?, ?> m = (Map<?, ?>) f.get(null);
                    if (m == null) continue;
                    synchronized (m) { for (UUID id : ids) if (m.containsKey(id)) found.add(n + "." + f.getName()); }
                } catch (ReflectiveOperationException | RuntimeException ignored) {}
            }
        }
        return found;
    }

    private static void logOut(ServerPlayer p) { NeoForge.EVENT_BUS.post(new PlayerEvent.PlayerLoggedOutEvent(p)); }

    @GameTest(template = ARENA, timeoutTicks = 400)
    public static void manyPlayersWithManyFairiesStayQuick(GameTestHelper h) {
        clearArena(h);
        List<ServerPlayer> ps = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            ServerPlayer p = player(h, 2 + (i % 4) * 4, 0, 2 + (i / 4) * 8);
            summon(p);
            for (int k = 0; k < 15; k++) FairyManager.befriend(p, 0x8AF0E6 + k);
            var d = p.getData(FairyCompanion.FAIRY_DATA);
            for (var q : d.roster()) if (d.outIds().size() < 5) d = d.withOut(q.id(), true);
            p.setData(FairyCompanion.FAIRY_DATA, d);
            FairyManager.ensure(p);
            ps.add(p);
        }
        h.runAfterDelay(20, () -> {
            int out = 0;
            for (ServerPlayer p : ps) out += FairyManager.all(p).size();
            long t0 = System.nanoTime();
            int rounds = 60;
            for (int r = 0; r < rounds; r++) for (ServerPlayer p : ps) FairyManager.tickSecond(p);
            double ms = (System.nanoTime() - t0) / 1e6 / rounds / ps.size();
            LOG.info("FAIRY STRESS {} players, {} fairies out: {} ms per player per second (server-side checks)", ps.size(), out, String.format("%.3f", ms));
            h.assertTrue(out >= 8 * 3, "fairies are out: " + out);
            h.assertTrue(ms < 20, "the once-a-second checks stay quick: " + ms + " ms per player");
            h.runAfterDelay(100, () -> { // let them fly about for 5 s with 40 fairies, then tidy up
                for (ServerPlayer p : ps) { FairyManager.remove(p); h.getLevel().removePlayerImmediately(p, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED); }
                h.succeed();
            });
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 120)
    public static void manyHousesFullOfFairiesStayQuick(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        for (int k = 0; k < 20; k++) FairyManager.befriend(p, 0x8AF0E6 + k);
        var d = p.getData(FairyCompanion.FAIRY_DATA);
        for (var q : d.roster()) if (!q.id().equals(d.leaderProfile().id())) d = d.withOut(q.id(), false);
        p.setData(FairyCompanion.FAIRY_DATA, d);
        FairyManager.ensure(p);
        BlockPos rel = new BlockPos(4, 0, 4);
        h.setBlock(rel, cubicdreams.fairycompanion.block.FairyBlocks.FAIRY_HOUSE.get());
        var be = (cubicdreams.fairycompanion.block.FairyHouseBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(rel));
        be.setOwner(p.getUUID());
        cubicdreams.fairycompanion.entity.FairyHouse.placed(p, h.getLevel(), h.absolutePos(rel));
        be.jobsForTests = true;
        h.setBlock(new BlockPos(5, 0, 4), net.minecraft.world.level.block.Blocks.CHEST);
        h.runAfterDelay(2, () -> {
            be.refresh(h.getLevel());
            long t0 = System.nanoTime();
            int rounds = 40;
            for (int r = 0; r < rounds; r++) {
                be.refresh(h.getLevel());
                be.chore(h.getLevel());
                be.busywork(h.getLevel());
                be.welcome(h.getLevel());
                be.moments(h.getLevel());
            }
            double ms = (System.nanoTime() - t0) / 1e6 / rounds;
            LOG.info("FAIRY STRESS a house with {} fairies at home: {} ms per round of every house check", be.shownCount(), String.format("%.3f", ms));
            h.assertTrue(be.shownCount() >= 16, "the house is full: " + be.shownCount());
            h.assertTrue(ms < 25, "a full house stays quick: " + ms + " ms");
            h.setBlock(rel, net.minecraft.world.level.block.Blocks.AIR);
            h.assertTrue(h.getLevel().getEntitiesOfClass(WildFairyEntity.class, new AABB(h.absolutePos(rel)).inflate(24), w -> w.getRole() == WildFairyEntity.Role.HOUSE).isEmpty(), "breaking the house takes the stand-ins away");
            done(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 120)
    public static void loggingOutHalfwayThroughAQuestOrEventLeavesNothingBehind(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        UUID fairy = fairy(p).id();
        h.runAfterDelay(2, () -> {
            int bmin = FairyQuests.BOTTLE_MIN, bmax = FairyQuests.BOTTLE_MAX;
            FairyQuests.BOTTLE_MIN = 3; FairyQuests.BOTTLE_MAX = 6;
            boolean ok = FairyQuests.startBottle(p, FairyManager.get(p));
            FairyQuests.BOTTLE_MIN = bmin; FairyQuests.BOTTLE_MAX = bmax;
            h.assertTrue(ok, "a bottle quest");
            var bottle = h.getLevel().getEntity(FairyQuests.of(p).target);
            logOut(p);
            h.assertTrue(FairyQuests.of(p) == null && (bottle == null || !bottle.isAlive()), "logging out takes the bottle away");
            // and a tea party
            h.assertTrue(FairyEvents.startPartyAt(p, h.absolutePos(new BlockPos(12, 0, 12))), "a tea party");
            List<UUID> party = new ArrayList<>(FairyEvents.of(p).ents);
            logOut(p);
            for (UUID id : party) { var w = h.getLevel().getEntity(id); h.assertTrue(w == null || !w.isAlive(), "the party fairies go when you log out"); }
            List<String> left = leftovers(List.of(p.getUUID(), fairy));
            LOG.info("FAIRY STRESS after logout, maps still holding the player or her fairy: {}", left);
            h.assertTrue(FairyEvents.of(p) == null, "no event left");
            h.assertTrue(left.stream().noneMatch(s -> s.startsWith("FairyQuests") || s.startsWith("FairyEvents") || s.startsWith("FairyTrails")), "nothing kept: " + left);
            done(h, p);
        });
    }

    /** The same player, as seen from the Nether (a stand-in object with the same id; never added to a world). */
    private static ServerPlayer inNether(GameTestHelper h, ServerPlayer p) {
        var nether = h.getLevel().getServer().getLevel(net.minecraft.world.level.Level.NETHER);
        if (nether == null) return null;
        var x = new net.neoforged.neoforge.common.util.FakePlayer(nether, new com.mojang.authlib.GameProfile(p.getUUID(), "fairy-test"));
        x.moveTo(p.getX(), 64, p.getZ());
        return x;
    }

    private static boolean thief(GameTestHelper h, ServerPlayer p) {
        FairyManager.updateFairy(p, fairy(p).id(), q -> q.withExtra("enemy", "minecraft:zombie").withExtra("favourite", "minecraft:apple"));
        h.getLevel().getServer().setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
        int nmin = FairyQuests.NEMESIS_MIN, nmax = FairyQuests.NEMESIS_MAX;
        FairyQuests.NEMESIS_MIN = 3; FairyQuests.NEMESIS_MAX = 6;
        FairyQuests.LIGHT_SHY = false;
        boolean ok = FairyQuests.startNemesis(p, FairyManager.get(p));
        FairyQuests.LIGHT_SHY = true;
        FairyQuests.NEMESIS_MIN = nmin; FairyQuests.NEMESIS_MAX = nmax;
        return ok;
    }

    @GameTest(template = ARENA, timeoutTicks = 120)
    public static void leavingForAnotherWorldEndsAQuestAndTidiesUp(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 8, 0, 8);
        summon(p);
        h.runAfterDelay(2, () -> {
            h.assertTrue(thief(h, p), "a thief");
            var q = FairyQuests.of(p);
            var thief = h.getLevel().getEntity(q.target);
            ServerPlayer away = inNether(h, p);
            if (away == null) { FairyQuests.end(p, false); done(h, p); return; }
            FairyQuests.tickSecond(away); // a second later you're in the Nether
            h.assertTrue(FairyQuests.of(p) == null, "the quest ends quietly");
            h.assertTrue(!q.dropped, "her thing isn't dropped anywhere");
            h.assertTrue(thief == null || !thief.isAlive(), "the thief is taken away in its own world");
            var nether = away.serverLevel();
            h.assertTrue(nether.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new AABB(BlockPos.containing(q.lastPos)).inflate(6), e -> e.getTags().contains(FairyQuests.TAG)).isEmpty(), "no apple in the Nether");
            done(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 120)
    public static void leavingForAnotherWorldEndsAnEventAndTidiesUp(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 2, 0, 2);
        summon(p);
        h.runAfterDelay(2, () -> {
            h.assertTrue(FairyEvents.startBabyAt(p, net.minecraft.world.entity.EntityType.PIG, h.absolutePos(new BlockPos(3, 0, 3)), h.absolutePos(new BlockPos(14, 0, 14))), "a lost piglet");
            List<UUID> ents = new ArrayList<>(FairyEvents.of(p).ents);
            ServerPlayer away = inNether(h, p);
            if (away == null) { FairyEvents.end(p, false); done(h, p); return; }
            FairyEvents.tickSecond(away);
            h.assertTrue(FairyEvents.of(p) == null, "the event ends");
            for (UUID id : ents) {
                var a = h.getLevel().getEntity(id);
                h.assertTrue(a != null && !a.getTags().contains(FairyEvents.TAG), "the animals stay, as ordinary animals, in their own world");
                a.discard();
            }
            done(h, p);
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 200)
    public static void manyQuestsAndEventsAtOnce(GameTestHelper h) {
        clearArena(h);
        List<ServerPlayer> ps = new ArrayList<>();
        for (int i = 0; i < 4; i++) { ServerPlayer p = player(h, 3 + i * 3, 0, 8); summon(p); ps.add(p); }
        h.runAfterDelay(2, () -> {
            int bmin = FairyQuests.BOTTLE_MIN, bmax = FairyQuests.BOTTLE_MAX;
            FairyQuests.BOTTLE_MIN = 3; FairyQuests.BOTTLE_MAX = 6;
            for (ServerPlayer p : ps) h.assertTrue(FairyQuests.startBottle(p, FairyManager.get(p)), "a quest each");
            FairyQuests.BOTTLE_MIN = bmin; FairyQuests.BOTTLE_MAX = bmax;
            for (int i = 0; i < ps.size(); i++) h.assertTrue(FairyEvents.startPartyAt(ps.get(i), h.absolutePos(new BlockPos(2 + i * 4, 0, 14))), "a party each");
            long t0 = System.nanoTime();
            for (int r = 0; r < 30; r++) for (ServerPlayer p : ps) { FairyQuests.tickSecond(p); FairyEvents.tickSecond(p); }
            double ms = (System.nanoTime() - t0) / 1e6 / 30 / ps.size();
            LOG.info("FAIRY STRESS {} players each with a quest and an event: {} ms per player per second", ps.size(), String.format("%.3f", ms));
            h.assertTrue(ms < 10, "quick: " + ms);
            for (ServerPlayer p : ps) {
                h.assertTrue(FairyQuests.of(p) != null && FairyEvents.of(p) != null, "each keeps its own");
                FairyQuests.end(p, false);
                FairyEvents.end(p, false);
            }
            h.getLevel().getEntitiesOfClass(WildFairyEntity.class, new AABB(h.absolutePos(new BlockPos(8, 0, 8))).inflate(24), WildFairyEntity::isFree).forEach(net.minecraft.world.entity.Entity::discard);
            h.assertTrue(h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new AABB(h.absolutePos(new BlockPos(8, 0, 8))).inflate(24), e -> e.getTags().contains(FairyQuests.TAG)).isEmpty(), "every bottle is gone");
            for (ServerPlayer p : ps) { FairyManager.remove(p); h.getLevel().removePlayerImmediately(p, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED); }
            h.succeed();
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 60)
    public static void theHouseMenuShrugsOffJunk(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p = player(h, 4, 0, 4);
        summon(p);
        String[] junk = {"", "|", "||||", "x|job", "99999999999999999999|job|a|b", "0|out|" + UUID.randomUUID() + "|", "0|look", "-1|job||",
                "1|job|" + fairy(p).id() + "|" + "z".repeat(200), "\u0000|\u0000|\u0000|\u0000"};
        for (String j : junk) cubicdreams.fairycompanion.net.HouseMenuPayload.handle(p, j); // nothing happens, nothing breaks
        for (String j : junk) cubicdreams.fairycompanion.net.FairyActionPayload.handle(new cubicdreams.fairycompanion.net.FairyActionPayload(cubicdreams.fairycompanion.net.FairyActionPayload.HOUSE, j), p);
        done(h, p);
    }
}
