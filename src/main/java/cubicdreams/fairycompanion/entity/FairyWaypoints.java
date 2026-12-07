package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.FairyWorldData;
import cubicdreams.fairycompanion.net.WaypointsPayload;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Feeds map mods: your marked places, the grave-watch spot and the last thing a fairy found are sent to your
 * client, which shows them as JourneyMap waypoints when JourneyMap is installed (and ignores them otherwise).
 */
public final class FairyWaypoints {
    private FairyWaypoints() {}

    private record Find(GlobalPos at, Component name) {}
    private static final Map<UUID, Find> LAST_FIND = new HashMap<>();

    /** A fairy found something far away (a biome, a structure, a block): it becomes the "find" waypoint. */
    public static void found(ServerPlayer p, GlobalPos at, Component name) {
        LAST_FIND.put(p.getUUID(), new Find(at, name));
        send(p);
    }

    public static void send(ServerPlayer p) { PacketDistributor.sendToPlayer(p, new WaypointsPayload(entries(p))); }

    public static List<WaypointsPayload.Entry> entries(ServerPlayer p) {
        List<WaypointsPayload.Entry> out = new ArrayList<>();
        p.getData(FairyCompanion.FAIRY_DATA).marks().entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(e -> {
            if (out.size() < WaypointsPayload.MAX - 2)
                out.add(new WaypointsPayload.Entry("place", Component.literal(e.getKey()), e.getValue().dimension().location(), e.getValue().pos()));
        });
        GlobalPos grave = FairyWorldData.get(p.server).graves.get(p.getUUID());
        if (grave != null) out.add(new WaypointsPayload.Entry("grave", Component.translatable("waypoint.cubicdreams_fairy_companion.grave"), grave.dimension().location(), grave.pos()));
        Find f = LAST_FIND.get(p.getUUID());
        if (f != null) out.add(new WaypointsPayload.Entry("find", Component.translatable("waypoint.cubicdreams_fairy_companion.find", f.name()), f.at().dimension().location(), f.at().pos()));
        return out;
    }

    public static void forget(ServerPlayer p) { LAST_FIND.remove(p.getUUID()); }

    public static void forgetAll() { LAST_FIND.clear(); }
}
