package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.Config;
import cubicdreams.fairycompanion.block.FairyHouseBlockEntity;
import cubicdreams.fairycompanion.data.FairyWorldData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The fairy house: one per player (config {@code house.perPlayer}). Parked fairies (not out, not away) live
 * there: sparkle refills twice as fast and happiness rises (FairyManager), exhaustion after Rekindle is
 * shorter (FairySpells), and they are shown and guard the house while its area is loaded ({@link FairyHouseBlockEntity}).
 * Helps, never required.
 */
public final class FairyHouse {
    private FairyHouse() {}

    /** Whether this player has a fairy house placed (as far as the mod knows; a vanished one is cleared on the next placing). */
    public static boolean hasHouse(ServerPlayer p) {
        List<GlobalPos> l = FairyWorldData.get(p.server).houses.get(p.getUUID());
        return l != null && !l.isEmpty();
    }

    /** 0.31.0 (W6): the cosiest of this player's loaded houses (kinds of decoration around it, 0 to 5). */
    public static int comfort(ServerPlayer p) {
        if (!Config.HOUSE_DECORATIONS.get()) return 0;
        int best = 0;
        for (GlobalPos g : houses(p)) {
            ServerLevel lv = p.server.getLevel(g.dimension());
            if (lv != null && lv.isLoaded(g.pos()) && lv.getBlockEntity(g.pos()) instanceof FairyHouseBlockEntity be) best = Math.max(best, be.comfort());
        }
        return best;
    }

    public static List<GlobalPos> houses(ServerPlayer p) {
        return FairyWorldData.get(p.server).houses.getOrDefault(p.getUUID(), List.of());
    }

    /** Placing another house: allowed below the limit. Records of houses that are gone are cleared first. */
    public static boolean mayPlace(ServerPlayer p) {
        FairyWorldData w = FairyWorldData.get(p.server);
        List<GlobalPos> l = new ArrayList<>(w.houses.getOrDefault(p.getUUID(), List.of()));
        l.removeIf(g -> {
            ServerLevel lv = p.server.getLevel(g.dimension());
            return lv == null || lv.isLoaded(g.pos()) && !(lv.getBlockEntity(g.pos()) instanceof FairyHouseBlockEntity);
        });
        w.houses.put(p.getUUID(), l);
        w.setDirty();
        if (l.size() < Config.HOUSES_PER_PLAYER.get()) return true;
        if (l.isEmpty()) { // 0.26.2: house.perPlayer = 0 switches houses off (this crashed before)
            p.displayClientMessage(FairyVoice.msg("message.cubicdreams_fairy_companion.house_off"), true);
            return false;
        }
        GlobalPos g = l.get(0);
        p.displayClientMessage(FairyVoice.msg("message.cubicdreams_fairy_companion.house_one", g.pos().getX(), g.pos().getY(), g.pos().getZ(),
                g.dimension().location().getPath()), true);
        return false;
    }

    public static void placed(ServerPlayer p, Level level, BlockPos pos) {
        FairyWorldData w = FairyWorldData.get(p.server);
        List<GlobalPos> l = new ArrayList<>(w.houses.getOrDefault(p.getUUID(), List.of()));
        l.add(GlobalPos.of(level.dimension(), pos.immutable()));
        w.houses.put(p.getUUID(), l);
        w.setDirty();
        p.displayClientMessage(FairyVoice.msg("message.cubicdreams_fairy_companion.house_placed"), true);
        FairyWaypoints.send(p); // 0.40.2: a map waypoint
    }

    public static void removed(ServerLevel level, UUID owner, BlockPos pos) {
        FairyWorldData w = FairyWorldData.get(level.getServer());
        List<GlobalPos> l = new ArrayList<>(w.houses.getOrDefault(owner, List.of()));
        if (l.removeIf(g -> g.dimension() == level.dimension() && g.pos().equals(pos))) {
            w.houses.put(owner, l);
            w.setDirty();
            if (level.getServer().getPlayerList().getPlayer(owner) instanceof ServerPlayer p) FairyWaypoints.send(p);
        }
    }
}
