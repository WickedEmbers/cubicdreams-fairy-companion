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
        GlobalPos grave = FairyWorldData.get(p.server).graves.get(p.getUUID());
        if (grave != null) out.add(new WaypointsPayload.Entry("grave", Component.translatable("waypoint.cubicdreams_fairy_companion.grave"), grave.dimension().location(), grave.pos()));
        Find f = LAST_FIND.get(p.getUUID());
        if (f != null) out.add(new WaypointsPayload.Entry("find", Component.translatable("waypoint.cubicdreams_fairy_companion.find", f.name()), f.at().dimension().location(), f.at().pos()));
        // 0.40.2 (the map icons): your fairy house(s) and the natural fairy circles you've been near
        for (GlobalPos h : FairyHouse.houses(p)) out.add(new WaypointsPayload.Entry("house", Component.translatable("waypoint.cubicdreams_fairy_companion.house"), h.dimension().location(), h.pos()));
        List<GlobalPos> known = circles(p);
        if (known.removeIf(c -> p.server.getLevel(c.dimension()) instanceof net.minecraft.server.level.ServerLevel lv && lv.isLoaded(c.pos())
                && !(lv.getBlockEntity(c.pos()) instanceof cubicdreams.fairycompanion.block.HeartStoneBlockEntity))) saveCircles(p, known); // broken while you were away
        for (GlobalPos c : known) out.add(new WaypointsPayload.Entry("circle", Component.translatable("waypoint.cubicdreams_fairy_companion.circle"), c.dimension().location(), c.pos()));
        List<WaypointsPayload.Entry> places = new ArrayList<>();
        p.getData(FairyCompanion.FAIRY_DATA).marks().entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(e ->
                places.add(new WaypointsPayload.Entry("place", Component.literal(e.getKey()), e.getValue().dimension().location(), e.getValue().pos())));
        List<WaypointsPayload.Entry> all = new ArrayList<>(places.subList(0, Math.min(places.size(), Math.max(0, WaypointsPayload.MAX - out.size()))));
        all.addAll(out);
        return all.subList(0, Math.min(all.size(), WaypointsPayload.MAX));
    }

    /** 0.40.2: the natural fairy circles a player has been near (newest last, at most {@link #MAX_CIRCLES}), in persisted NBT. */
    private static final String CIRCLES = FairyCompanion.MODID + "_circles";
    public static final int MAX_CIRCLES = 16;

    public static List<GlobalPos> circles(ServerPlayer p) {
        List<GlobalPos> out = new ArrayList<>();
        for (var t : p.getPersistentData().getCompound(net.minecraft.world.entity.player.Player.PERSISTED_NBT_TAG).getList(CIRCLES, net.minecraft.nbt.Tag.TAG_STRING)) {
            String[] parts = t.getAsString().split("\\|");
            var dim = parts.length == 2 ? net.minecraft.resources.ResourceLocation.tryParse(parts[0]) : null;
            if (dim == null) continue;
            try { out.add(GlobalPos.of(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION, dim), net.minecraft.core.BlockPos.of(Long.parseLong(parts[1])))); }
            catch (NumberFormatException ignored) {}
        }
        return out;
    }

    private static void saveCircles(ServerPlayer p, List<GlobalPos> l) {
        var keep = p.getPersistentData().getCompound(net.minecraft.world.entity.player.Player.PERSISTED_NBT_TAG);
        var tag = new net.minecraft.nbt.ListTag();
        for (GlobalPos g : l) tag.add(net.minecraft.nbt.StringTag.valueOf(g.dimension().location() + "|" + g.pos().asLong()));
        keep.put(CIRCLES, tag);
        p.getPersistentData().put(net.minecraft.world.entity.player.Player.PERSISTED_NBT_TAG, keep);
    }

    /** A player came near a natural circle: it becomes a waypoint (once). */
    public static void circleSeen(ServerPlayer p, GlobalPos at) {
        List<GlobalPos> l = circles(p);
        if (l.contains(at)) return;
        l.add(at);
        while (l.size() > MAX_CIRCLES) l.remove(0);
        saveCircles(p, l);
        send(p);
    }

    /** A natural circle's heart stone was broken: its waypoint goes for everyone online. */
    public static void circleGone(net.minecraft.server.MinecraftServer server, GlobalPos at) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            List<GlobalPos> l = circles(p);
            if (l.remove(at)) { saveCircles(p, l); send(p); }
        }
    }

    public static void forget(ServerPlayer p) { LAST_FIND.remove(p.getUUID()); }

    public static void forgetAll() { LAST_FIND.clear(); }
}
