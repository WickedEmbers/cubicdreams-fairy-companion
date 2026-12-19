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
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import cubicdreams.fairycompanion.FairyCompanion;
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

    /**
     * Keep existing valid assignments, then fill vacancies in placement order. Legacy saves give
     * parked companions first choice. Travelling never releases an assigned bed. No chunk lookups.
 */
    public static Map<UUID, GlobalPos> residences(ServerPlayer p) {
        var world = FairyWorldData.get(p.server);
        var houses = houses(p);
        if (houses.isEmpty()) return Map.of();
        var old = world.residences.getOrDefault(p.getUUID(), Map.of());
        var data = p.getData(FairyCompanion.FAIRY_DATA);
        int cap = Config.HOUSE_CAPACITY.get();
        Map<GlobalPos, Integer> free = new LinkedHashMap<>();
        for (var house : houses) free.put(house, cap);
        Map<UUID, GlobalPos> result = new HashMap<>();
        for (var q : data.roster()) {
            var pos = old.get(q.id());
            if (pos != null && free.getOrDefault(pos, 0) > 0) {
                result.put(q.id(), pos);
                free.put(pos, free.get(pos) - 1);
            }
        }
        if (result.size() < data.roster().size() && result.size() < cap * houses.size()) {
            var out = data.outIds();
            for (int pass = 0; pass < 2; pass++) for (var q : data.roster()) {
                if (result.containsKey(q.id()) || (out.contains(q.id()) || q.isAway()) != (pass == 1)) continue;
                for (var room : free.entrySet()) if (room.getValue() > 0) {
                    result.put(q.id(), room.getKey());
                    room.setValue(room.getValue() - 1);
                    break;
                }
            }
        }
        if (!result.equals(old)) {
            world.residences.put(p.getUUID(), result);
            world.setDirty();
        }
        return Map.copyOf(result);
    }

    /** Called only after the house menu has checked proximity and ownership. */
    public static boolean moveIn(ServerPlayer p, UUID id, FairyHouseBlockEntity destination) {
        var target = GlobalPos.of(p.level().dimension(), destination.getBlockPos());
        if (destination.getLevel() != p.level() || !p.getUUID().equals(destination.owner())
                || !houses(p).contains(target) || p.getData(FairyCompanion.FAIRY_DATA).profile(id) == null) return false;
        var current = residences(p);
        GlobalPos previous = current.get(id);
        if (target.equals(previous)) return true;
        if (java.util.Collections.frequency(current.values(), target) >= Config.HOUSE_CAPACITY.get()) return false;
        var w = FairyWorldData.get(p.server);
        w.residences.computeIfAbsent(p.getUUID(), k -> new HashMap<>()).put(id, target);
        w.setDirty();
        // Retire the previous stand-in before spawning another. Never load a remote chunk.
        if (previous != null) {
            var level = p.server.getLevel(previous.dimension());
            if (level != null && level.isLoaded(previous.pos())
                    && level.getBlockEntity(previous.pos()) instanceof FairyHouseBlockEntity be
                    && p.getUUID().equals(be.owner())) be.refresh(level);
        }
        destination.refresh(p.serverLevel());
        return true;
    }

    public static int comfortAt(ServerPlayer p, GlobalPos at) {
        if (!Config.HOUSE_DECORATIONS.get() || at == null) return 0;
        var level = p.server.getLevel(at.dimension());
        return level != null && level.isLoaded(at.pos()) && level.getBlockEntity(at.pos()) instanceof FairyHouseBlockEntity be
                && p.getUUID().equals(be.owner()) ? be.comfort() : 0;
    }

    /** Placing another house: allowed below the limit. Records of houses that are gone are cleared first. */
    public static boolean mayPlace(ServerPlayer p) {
        FairyWorldData w = FairyWorldData.get(p.server);
        List<GlobalPos> l = new ArrayList<>(w.houses.getOrDefault(p.getUUID(), List.of()));
        l.removeIf(g -> {
            ServerLevel lv = p.server.getLevel(g.dimension());
            return lv == null || lv.isLoaded(g.pos()) && (!(lv.getBlockEntity(g.pos()) instanceof FairyHouseBlockEntity be)
                    || !p.getUUID().equals(be.owner()));
        });
        w.houses.put(p.getUUID(), l);
        w.setDirty();
        var registered = w.residences.get(p.getUUID());
        if (registered != null) registered.values().removeIf(pos -> !l.contains(pos));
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
        var at = GlobalPos.of(level.dimension(), pos.immutable());
        if (l.contains(at)) return;
        l.add(at);
        w.houses.put(p.getUUID(), l);
        w.setDirty();
        residences(p);
        p.displayClientMessage(FairyVoice.msg("message.cubicdreams_fairy_companion.house_placed"), true);
        FairyWaypoints.send(p); // 0.40.2: a map waypoint
    }

    public static void removed(ServerLevel level, UUID owner, BlockPos pos) {
        FairyWorldData w = FairyWorldData.get(level.getServer());
        List<GlobalPos> l = new ArrayList<>(w.houses.getOrDefault(owner, List.of()));
        if (l.removeIf(g -> g.dimension() == level.dimension() && g.pos().equals(pos))) {
            w.houses.put(owner, l);
            var group = w.residences.get(owner);
            if (group != null) {
                group.values().removeIf(home -> home.equals(GlobalPos.of(level.dimension(), pos)));
                if (group.isEmpty()) w.residences.remove(owner);
            }
            w.setDirty();
            if (level.getServer().getPlayerList().getPlayer(owner) instanceof ServerPlayer p) FairyWaypoints.send(p);
        }
    }
}
