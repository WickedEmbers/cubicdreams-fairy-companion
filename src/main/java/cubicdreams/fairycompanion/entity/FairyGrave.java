package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.Config;
import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.FairyData;
import cubicdreams.fairycompanion.data.FairyLights;
import cubicdreams.fairycompanion.data.FairyProfile;
import cubicdreams.fairycompanion.data.FairyWorldData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Grave watch. When nothing saved you, every fairy you had out stays where you died (over a Corail Tombstone
 * grave if there is one nearby) and guards your things: she zaps monsters that come near, keeps dropped items from
 * despawning and pushes monsters off them, and her light stops monsters appearing there. You walk back alone, following
 * a sparkle trail. When you arrive they all pile onto you, overjoyed, and for a while every ability is free and cooldowns
 * are halved ("welcome back", at most once per 30 minutes).
 * <ul>
 *   <li>The spot is saved with the world, so a restart doesn't lose it; the guards themselves are stand-ins shown only
 *       while the spot is loaded and you're online.</li>
 *   <li>Dying again before you get back keeps the first spot. In the void nothing is left to guard, so they come with you.
 *       In lava they wait at the nearest safe spot.</li>
 * </ul>
 */
public final class FairyGrave {
    private static final Map<UUID, List<UUID>> GUARDS = new HashMap<>();
    private static final Map<UUID, Long> RECOVERY_UNTIL = new HashMap<>(), LAST_RECOVERY = new HashMap<>();
    private static final Map<UUID, Long> TOLD = new HashMap<>();
    private static final int REUNION = 6;

    private FairyGrave() {}

    @Nullable
    public static GlobalPos grave(ServerPlayer p) { return FairyWorldData.get(p.server).graves.get(p.getUUID()); }

    public static boolean watching(ServerPlayer p) { return grave(p) != null; }

    /** Death recovery: every ability free and cooldowns halved for a while after the reunion. */
    public static boolean recoveryActive(ServerPlayer p) {
        Long until = RECOVERY_UNTIL.get(p.getUUID());
        return until != null && p.server.overworld().getGameTime() < until;
    }

    /** Nothing saved the player (no totem, no Rekindle): the fairies out stay to guard the spot. */
    public static void died(ServerPlayer p, DamageSource source) {
        FairyData d = p.getData(FairyCompanion.FAIRY_DATA);
        if (watching(p) || d.outIds().isEmpty() || !d.summoned()) return; // a second death: they stay at the first spot
        if (d.outProfiles().stream().noneMatch(q -> q.has(cubicdreams.fairycompanion.data.FairyTree.Ability.GRAVE_WATCH))) return; // switched off on every fairy out
        ServerLevel level = p.serverLevel();
        if (p.getY() < level.getMinBuildHeight()) return; // the void: nothing to guard, they come with you
        BlockPos at = p.blockPosition();
        if (p.isInLava() || level.getFluidState(at).is(net.minecraft.tags.FluidTags.LAVA)) at = FairyExplorer.safeLanding(level, at, 0);
        if (at == null) return;
        BlockPos grave = tombstoneNear(level, at);
        if (grave != null) at = grave.above();
        FairyWorldData w = FairyWorldData.get(p.server);
        w.graves.put(p.getUUID(), GlobalPos.of(level.dimension(), at.immutable()));
        w.setDirty();
        FairyWaypoints.send(p);
        TOLD.remove(p.getUUID());
    }

    /**
     * The nearest Corail Tombstone player grave within 6 blocks, looked up by its block ids (checked against Tombstone 9.5.6:
     * grave_cross, grave_normal, grave_original, grave_simple, subaraki_grave; decorative and abandoned graves don't count),
     * so there's no hard dependency.
 */
    @Nullable
    static BlockPos tombstoneNear(ServerLevel level, BlockPos at) { return tombstoneNear(level, at, 6); }

    /** 1.0.0: the same within {@code r} blocks (3 up and down at 6, half of r otherwise). */
    @Nullable
    static BlockPos tombstoneNear(ServerLevel level, BlockPos at, int r) {
        int h = Math.max(3, r / 2);
        BlockPos best = null;
        double bestD = Double.MAX_VALUE;
        for (BlockPos q : BlockPos.betweenClosed(at.offset(-r, -h, -r), at.offset(r, h, r))) {
            if (!isTombstone(level, q)) continue;
            double d = q.distSqr(at);
            if (d < bestD) { best = q.immutable(); bestD = d; }
        }
        return best;
    }

    /** Whether this block is a Corail Tombstone player grave (see above). Public for the tests. */
    public static boolean isTombstone(ServerLevel level, BlockPos q) {
        if (TOMBSTONE_FOR_TESTS != null) return TOMBSTONE_FOR_TESTS.test(q);
        var id = BuiltInRegistries.BLOCK.getKey(level.getBlockState(q).getBlock());
        return "tombstone".equals(id.getNamespace()) && (id.getPath().startsWith("grave_") || id.getPath().equals("subaraki_grave"))
                && level.getBlockEntity(q) != null;
    }

    /**
     * 1.0.0 (play test 3: a fairy stayed behind at the grave after it was picked up). Tombstone may place its grave after
     * this mod has looked, or a few blocks away (out of lava, onto ground), so the watch could stay on the spot where you fell:
     * picking up the grave never came within reunion range and her stand-in stayed. Now the watch moves onto a grave that
     * appears within {@link #FIND_RANGE} blocks, and once it's on a grave, collecting that grave is the reunion. Players who
     * have seen a grave at their spot are kept in {@code SETTLED}.
 */
    public static final int FIND_RANGE = 12;
    /** Tests only (Tombstone isn't installed there): which positions count as a grave; also searches every second. */
    @Nullable public static java.util.function.Predicate<BlockPos> TOMBSTONE_FOR_TESTS;
    private static final java.util.Set<UUID> SETTLED = new java.util.HashSet<>();

    /** Moves the watch to a new spot (the guards follow on the next tick). */
    static void moveTo(ServerPlayer p, ServerLevel level, BlockPos at) {
        FairyWorldData w = FairyWorldData.get(p.server);
        GlobalPos old = w.graves.get(p.getUUID());
        if (old != null && level.isLoaded(old.pos()) && FairyLights.isTracked(level, old.pos().above())) FairyLights.remove(level, old.pos().above());
        w.graves.put(p.getUUID(), GlobalPos.of(level.dimension(), at.immutable()));
        w.setDirty();
        removeGuards(p);
        FairyWaypoints.send(p);
    }

    /** Back from a real death: they're guarding your things (follow the sparkles), or they're just overjoyed. */
    static void respawned(ServerPlayer sp) {
        GlobalPos g = grave(sp);
        if (g != null) {
            boolean here = g.dimension() == sp.level().dimension();
            sp.displayClientMessage(here ? FairyVoice.msg("message.cubicdreams_fairy_companion.grave_watch")
                    : FairyVoice.msg("message.cubicdreams_fairy_companion.grave_watch_far", dimensionName(g)), false);
            return;
        }
        FairyEntity f = FairyManager.get(sp);
        if (f == null) return;
        for (FairyEntity e : FairyManager.all(sp)) e.react(FairyEntity.Reaction.LEVEL_UP);
        boolean way = sp.getData(FairyCompanion.FAIRY_DATA).bestTier(cubicdreams.fairycompanion.data.FairyTree.Branch.EXPLORER) >= 1 && sp.getLastDeathLocation().isPresent();
        sp.displayClientMessage(FairyVoice.msg(f, way ? "message.cubicdreams_fairy_companion.respawn_joy_guide" : "message.cubicdreams_fairy_companion.respawn_joy",
                f.getDisplayName()), false);
    }

    private static Component dimensionName(GlobalPos g) {
        String path = g.dimension().location().getPath();
        return Component.translatableWithFallback("message.cubicdreams_fairy_companion.dim." + path, path.replace('_', ' '));
    }

    /** Once a second per online player. */
    public static void tickSecond(ServerPlayer p) {
        GlobalPos g = grave(p);
        if (g == null) return;
        ServerLevel level = p.server.getLevel(g.dimension());
        if (level == null) { end(p, false); return; }
        BlockPos at = g.pos();
        boolean loaded = level.isLoaded(at);
        List<UUID> guards = GUARDS.computeIfAbsent(p.getUUID(), k -> new ArrayList<>());
        guards.removeIf(id -> !(level.getEntity(id) instanceof WildFairyEntity w) || !w.isAlive());
        if (loaded) {
            // 1.0.0: follow the grave, and collecting it is the reunion
            boolean onGrave = isTombstone(level, at.below()) || isTombstone(level, at);
            if (onGrave) SETTLED.add(p.getUUID());
            else if (SETTLED.contains(p.getUUID())) {
                end(p, p.level() == level && p.position().distanceTo(Vec3.atCenterOf(at)) < 16);
                return;
            } else if (p.server.getTickCount() % 100 < 20 || TOMBSTONE_FOR_TESTS != null) {
                BlockPos found = tombstoneNear(level, at, FIND_RANGE);
                if (found != null) { moveTo(p, level, found.above()); SETTLED.add(p.getUUID()); return; }
            }
            FairyData d = p.getData(FairyCompanion.FAIRY_DATA);
            if (guards.isEmpty()) for (UUID id : d.outIds()) {
                FairyProfile q = d.profile(id);
                WildFairyEntity w = FairyCompanion.WILD_FAIRY.get().create(level);
                if (w == null || q == null) continue;
                w.moveTo(at.getX() + 0.5, at.getY() + 1.2, at.getZ() + 0.5, 0, 0);
                w.finalizeSpawn(level, level.getCurrentDifficultyAt(at), MobSpawnType.MOB_SUMMONED, null);
                w.setRole(WildFairyEntity.Role.GRAVE, at, p.getUUID());
                w.setColor(q.color());
                level.addFreshEntity(w);
                guards.add(w.getUUID());
            }
            if (!FairyLights.isTracked(level, at.above())) FairyLights.place(level, at.above(), 12);
            FairyMischief.guardItems(level, at);
        }
        if (p.level() != level) {
            long now = p.server.overworld().getGameTime();
            Long told = TOLD.get(p.getUUID());
            if (told == null || now - told > 1200) {
                TOLD.put(p.getUUID(), now);
                p.displayClientMessage(FairyVoice.msg("message.cubicdreams_fairy_companion.grave_watch_far", dimensionName(g)), true);
            }
            return;
        }
        Vec3 to = Vec3.atCenterOf(at);
        double dist = p.position().distanceTo(to);
        if (dist < REUNION && p.isAlive()) { end(p, true); return; }
        // the sparkle trail: a line of sparkles from you towards your things, only you see it
        Vec3 dir = to.subtract(p.position()).normalize();
        for (int i = 2; i <= Math.min(14, (int) dist); i++) {
            Vec3 q = p.position().add(dir.scale(i)).add(0, 0.6 + Math.sin((p.tickCount + i) * 0.4) * 0.15, 0);
            level.sendParticles(p, new DustParticleOptions(new Vector3f(1F, 0.85F, 0.95F), 0.9F), true, q.x, q.y, q.z, 1, 0.05, 0.05, 0.05, 0);
        }
    }

    /** Ends the watch. On a reunion they all pile onto you and the welcome back starts. */
    public static void end(ServerPlayer p, boolean reunion) {
        GlobalPos g = grave(p);
        FairyWorldData w = FairyWorldData.get(p.server);
        w.graves.remove(p.getUUID());
        SETTLED.remove(p.getUUID());
        FairyWaypoints.send(p);
        w.setDirty();
        removeGuards(p);
        if (g != null) {
            ServerLevel level = p.server.getLevel(g.dimension());
            if (level != null && level.isLoaded(g.pos()) && FairyLights.isTracked(level, g.pos().above())) FairyLights.remove(level, g.pos().above());
        }
        FairyManager.ensure(p);
        if (!reunion) return;
        for (FairyEntity f : FairyManager.all(p)) {
            f.react(FairyEntity.Reaction.LEVEL_UP);
            f.playSound(FairyCompanion.SOUND_HAPPY.get(), 0.9F, 1.1F + p.getRandom().nextFloat() * 0.5F);
        }
        p.level().playSound(null, p.blockPosition(), FairyCompanion.SOUND_CHIME.get(), SoundSource.NEUTRAL, 1.0F, 1.6F);
        FairyEntity first = FairyManager.get(p);
        if (first != null) for (int i = 0; i < 3; i++)
            p.displayClientMessage(FairyVoice.msg(first, "message.cubicdreams_fairy_companion.reunion", first.getDisplayName()), false);
        long now = p.server.overworld().getGameTime();
        Long last = LAST_RECOVERY.get(p.getUUID());
        if (Config.RECOVERY_MINUTES.get() > 0 && (last == null || now - last >= Config.RECOVERY_EVERY.get() * 1200L)) {
            LAST_RECOVERY.put(p.getUUID(), now);
            RECOVERY_UNTIL.put(p.getUUID(), now + Config.RECOVERY_MINUTES.get() * 1200L);
            p.displayClientMessage(FairyVoice.msg("message.cubicdreams_fairy_companion.welcome_back", Config.RECOVERY_MINUTES.get()), true);
        }
    }

    private static void removeGuards(ServerPlayer p) {
        List<UUID> l = GUARDS.remove(p.getUUID());
        if (l == null) return;
        for (ServerLevel lv : p.server.getAllLevels()) for (UUID id : l) { var e = lv.getEntity(id); if (e != null) e.discard(); }
    }

    static void loggedOut(ServerPlayer p) { removeGuards(p); }

    /** Tests only: start the after-reunion recovery now. */
    public static void startRecoveryForTest(ServerPlayer p) { RECOVERY_UNTIL.put(p.getUUID(), p.server.overworld().getGameTime() + Config.RECOVERY_MINUTES.get() * 1200L); }

    public static void forgetAll() { GUARDS.clear(); RECOVERY_UNTIL.clear(); LAST_RECOVERY.clear(); TOLD.clear(); SETTLED.clear(); }
}
