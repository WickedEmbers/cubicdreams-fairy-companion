package cubicdreams.fairycompanion.selftest;

import cubicdreams.fairycompanion.FairyCompanion;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestBatchFactory;
import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.gametest.framework.GameTestRegistry;
import net.minecraft.gametest.framework.GameTestRunner;
import net.minecraft.gametest.framework.MultipleTestTracker;
import net.minecraft.gametest.framework.StructureGridSpawner;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Method;
import java.util.Collection;
import java.util.Set;

/**
 * Test builds only (never in the release jar): runs every Fairy Companion game test inside a normal dedicated server, so
 * they run with a whole modpack loaded. NeoForge switches game tests off in production, so this registers and starts
 * them itself. Turned on with {@code -Dcubicdreams_fairy_companion.selftest=true}; it runs once, logs "FAIRY SELFTEST" lines and
 * stops the server. Use a throwaway world: tests build structures and change this mod's server settings while they run.
 */
@EventBusSubscriber(modid = FairyCompanion.MODID)
public final class SelfTest {
    private SelfTest() {}

    private static final Logger LOG = LoggerFactory.getLogger("FairySelfTest");
    private static final boolean ON = Boolean.getBoolean("cubicdreams_fairy_companion.selftest");
    /** Optional: only test classes whose simple name contains this, or one of these separated by commas (for a quick run). */
    private static final String ONLY = System.getProperty("cubicdreams_fairy_companion.selftest.only", "");
    /** Every class marked {@code @GameTestHolder} in this jar, from NeoForge's own scan, so a new test class can't be forgotten here. */
    private static java.util.List<Class<?>> testClasses() {
        var marker = org.objectweb.asm.Type.getType(net.neoforged.neoforge.gametest.GameTestHolder.class);
        var names = new java.util.TreeSet<String>();
        for (var a : net.neoforged.fml.ModList.get().getModFileById(FairyCompanion.MODID).getFile().getScanResult().getAnnotations())
            if (a.annotationType().equals(marker)) names.add(a.clazz().getClassName());
        var classes = new java.util.ArrayList<Class<?>>();
        for (String name : names) {
            try { classes.add(Class.forName(name)); }
            catch (ClassNotFoundException e) { throw new IllegalStateException(name, e); }
        }
        return classes;
    }

    private static MultipleTestTracker tracker;
    private static long started;
    private static int waitTicks = 200; // let the world settle first

    @SubscribeEvent
    public static void started(ServerStartedEvent e) {
        if (!ON) return;
        int n = 0;
        for (Class<?> c : testClasses()) {
            if (!ONLY.isEmpty() && java.util.Arrays.stream(ONLY.split(",")).noneMatch(c.getSimpleName()::contains)) continue;
            for (Method m : c.getDeclaredMethods()) if (m.isAnnotationPresent(net.minecraft.gametest.framework.GameTest.class)) { GameTestRegistry.register(m, Set.of(FairyCompanion.MODID)); n++; }
        }
        LOG.info("FAIRY SELFTEST registered {} methods, {} test functions", n, GameTestRegistry.getAllTestFunctions().size());
    }

    @SubscribeEvent
    public static void tick(ServerTickEvent.Post e) {
        if (!ON) return;
        MinecraftServer server = e.getServer();
        ServerLevel level = server.overworld();
        if (tracker == null) {
            if (--waitTicks > 0) return;
            level.setWeatherParameters(20000000, 20000000, false, false);
            // like the dev test server: no natural monsters wandering into the tests (1.3.1)
            level.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DOMOBSPAWNING).set(false, server);
            BlockPos spawn = level.getSharedSpawnPos();
            BlockPos at = new BlockPos(spawn.getX() + 20000, 120, spawn.getZ() + 20000); // far from anything you built; below 150, where fairies call it mountains
            var batches = GameTestBatchFactory.fromTestFunction(GameTestRegistry.getAllTestFunctions(), level);
            GameTestRunner runner = GameTestRunner.Builder.fromBatches(batches, level).newStructureSpawner(new StructureGridSpawner(at, 8, false)).build();
            Collection<GameTestInfo> infos = runner.getTestInfos();
            tracker = new MultipleTestTracker(infos);
            started = System.currentTimeMillis();
            LOG.info("FAIRY SELFTEST {} tests starting at {}", tracker.getTotalCount(), at.toShortString());
            runner.start();
            return;
        }
        // NeoForge only ticks game tests when they are enabled, which they never are outside the dev setup: tick them here
        if (!net.neoforged.neoforge.gametest.GameTestHooks.isGametestEnabled()) net.minecraft.gametest.framework.GameTestTicker.SINGLETON.tick();
        if (level.getGameTime() % 200 == 0 && !tracker.isDone()) LOG.info("FAIRY SELFTEST progress {}", tracker.getProgressBar());
        if (tracker.isDone() && waitTicks != -999) {
            waitTicks = -999;
            LOG.info("FAIRY SELFTEST done: {} tests, {} failed (required), {} s", tracker.getTotalCount(), tracker.getFailedRequiredCount(),
                    (System.currentTimeMillis() - started) / 1000);
            tracker.getFailedRequired().forEach(t -> LOG.info("FAIRY SELFTEST failed: {} : {}", t.getTestName(), t.getError() == null ? "?" : t.getError().getMessage()));
            server.halt(false);
        }
    }
}
