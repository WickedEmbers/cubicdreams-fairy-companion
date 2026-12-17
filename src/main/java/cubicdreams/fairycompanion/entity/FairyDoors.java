package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.Config;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.PathType;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * 1.1.0 (): a fairy
 * opens a wooden door or trapdoor on her path the way a villager does, flies through and closes it behind her. Never iron
 * ones, never where her owner may not change blocks (claims), off with {@code movement.fairiesOpenDoors}.
 */
public final class FairyDoors {
    private FairyDoors() {}

    /** Doors she opened: entity id → (door → game time opened). */
    private static final Map<Integer, Map<BlockPos, Long>> OPENED = new HashMap<>();

    /** Her pathfinding may go through closed wooden doors only while she can open them. */
    public static void allowPaths(Mob m) {
        m.setPathfindingMalus(PathType.DOOR_WOOD_CLOSED, Config.OPEN_DOORS.get() ? 0F : -1F);
    }

    public static boolean openable(BlockState s) {
        return (DoorBlock.isWoodenDoor(s) || s.is(BlockTags.WOODEN_TRAPDOORS)) && s.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.OPEN);
    }

    /** Every 2 ticks: open what's on the next steps of her path, close what she has passed. */
    public static void tick(Mob m, ServerPlayer owner) {
        if (!(m.level() instanceof ServerLevel lv)) return;
        long now = lv.getGameTime();
        Map<BlockPos, Long> mine = OPENED.get(m.getId());
        if (mine != null) closePassed(m, lv, mine, now);
        if (!Config.OPEN_DOORS.get()) return;
        if (!m.horizontalCollision && !m.verticalCollision) return; // like a villager: only when the door is actually in her way
        Path path = m.getNavigation().getPath();
        if (path == null || path.isDone()) return;
        for (int i = path.getNextNodeIndex(); i < Math.min(path.getNextNodeIndex() + 2, path.getNodeCount()); i++) {
            Node n = path.getNode(i);
            for (int dy = 0; dy <= 1; dy++) tryOpen(m, owner, lv, new BlockPos(n.x, n.y + dy, n.z), now);
        }
    }

    /** Opens this door for her if she's close and it's closed. @return whether she opened it. */
    public static boolean tryOpen(Mob m, @javax.annotation.Nullable ServerPlayer owner, ServerLevel lv, BlockPos at, long now) {
        BlockState s = lv.getBlockState(at);
        if (!openable(s) || s.getValue(DoorBlock.OPEN)) return false;
        if (m.distanceToSqr(at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5) > 2.6 * 2.6) return false;
        if (owner != null && !FairyClaims.mayChange(owner, at)) return false;
        set(m, lv, at, s, true);
        OPENED.computeIfAbsent(m.getId(), k -> new HashMap<>()).put(at.immutable(), now);
        return true;
    }

    private static void closePassed(Mob m, ServerLevel lv, Map<BlockPos, Long> mine, long now) { closePassed(m, lv, mine, now, false); }

    private static void closePassed(Mob m, ServerLevel lv, Map<BlockPos, Long> mine, long now, boolean play) {
        for (Iterator<Map.Entry<BlockPos, Long>> it = mine.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            BlockPos at = e.getKey();
            BlockState s = lv.getBlockState(at);
            if (!openable(s) || !s.getValue(DoorBlock.OPEN)) { it.remove(); continue; } // someone closed it, or it's gone
            boolean away = m.isRemoved() || m.distanceToSqr(at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5) > 2.2 * 2.2;
            if (play ? now - e.getValue() < 30 : now - e.getValue() < 15 || !away) continue; // playing: open for 1.5 s, then shut
            // nobody standing in the doorway
            if (!lv.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, new net.minecraft.world.phys.AABB(at).inflate(0.3), x -> x != m).isEmpty()) continue;
            set(m, lv, at, s, false);
            it.remove();
        }
        if (mine.isEmpty()) OPENED.remove(m.getId());
    }

    private static void set(Mob m, ServerLevel lv, BlockPos at, BlockState s, boolean open) {
        if (s.getBlock() instanceof DoorBlock door) { door.setOpen(m, lv, s, at, open); return; }
        if (s.getBlock() instanceof TrapDoorBlock) {
            lv.setBlock(at, s.setValue(TrapDoorBlock.OPEN, open), 2);
            lv.playSound(null, at, open ? SoundEvents.WOODEN_TRAPDOOR_OPEN : SoundEvents.WOODEN_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 0.8F, lv.getRandom().nextFloat() * 0.1F + 1.1F);
            lv.gameEvent(m, open ? GameEvent.BLOCK_OPEN : GameEvent.BLOCK_CLOSE, at);
        }
    }

    /** A door or trapdoor within {@code r} blocks of {@code c}, for a fairy at home to play with; or null. */
    @javax.annotation.Nullable
    public static BlockPos nearDoor(ServerLevel lv, BlockPos c, int r, net.minecraft.util.RandomSource rnd) {
        java.util.List<BlockPos> l = new java.util.ArrayList<>();
        for (BlockPos q : BlockPos.betweenClosed(c.offset(-r, -2, -r), c.offset(r, 2, r))) {
            BlockState s = lv.getBlockState(q);
            if (openable(s) && !s.getValue(DoorBlock.OPEN) && !(s.getBlock() instanceof DoorBlock && s.getValue(DoorBlock.HALF) == net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER)) l.add(q.immutable());
        }
        return l.isEmpty() ? null : l.get(rnd.nextInt(l.size()));
    }

    /** Every tick for a home fairy playing with a door: close it once the time is up. */
    public static void tickPlay(Mob m) {
        if (m.level() instanceof ServerLevel lv) { Map<BlockPos, Long> mine = OPENED.get(m.getId()); if (mine != null) closePassed(m, lv, mine, lv.getGameTime(), true); }
    }

    /** She's gone (put away, removed): close what she left open right away. */
    public static void forget(Mob m) {
        Map<BlockPos, Long> mine = OPENED.remove(m.getId());
        if (mine == null || !(m.level() instanceof ServerLevel lv)) return;
        for (BlockPos at : mine.keySet()) {
            BlockState s = lv.getBlockState(at);
            if (openable(s) && s.getValue(DoorBlock.OPEN)) set(m, lv, at, s, false);
        }
    }

    public static void forgetAll() { OPENED.clear(); }
}
