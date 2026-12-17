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

    /**
     * 1.1.0 (): you came into another dimension through a portal (a block with "portal" in its name within 2 blocks), with
     * a fairy out: she marks it as "Portal home: <dimension>", one per dimension, replaced when you arrive through another.
     * It's an ordinary place: on the Places tab, in JourneyMap, and you can delete it.
 */
    public static void arrived(ServerPlayer p, net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> from) {
        if (!cubicdreams.fairycompanion.Config.PORTAL_WAYPOINTS.get() || p.level().dimension() == net.minecraft.world.level.Level.OVERWORLD) return;
        FairyEntity f = FairyManager.get(p);
        if (f == null) return;
        net.minecraft.core.BlockPos portal = portalNear(p.serverLevel(), p.blockPosition());
        if (portal == null) return;
        String key = portalKey(p.level().dimension());
        var d = p.getData(FairyCompanion.FAIRY_DATA);
        GlobalPos at = GlobalPos.of(p.level().dimension(), portal);
        if (at.equals(d.marks().get(key))) return; // the same portal as last time: nothing new to say
        if (!d.marks().containsKey(key) && d.marks().size() >= cubicdreams.fairycompanion.data.FairyData.MAX_MARKS) {
            p.displayClientMessage(FairyVoice.msg(f, "message.cubicdreams_fairy_companion.portal_full", f.getDisplayName()), false);
            return;
        }
        p.setData(FairyCompanion.FAIRY_DATA, d.withMark(key, at));
        p.displayClientMessage(FairyVoice.msg(f, "message.cubicdreams_fairy_companion.portal_home", f.getDisplayName()), false);
        send(p);
    }

    /** "Portal home: Nether", from the dimension's id (at most 24 characters, the longest a place name may be). */
    public static String portalKey(net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dim) {
        String path = dim.location().getPath().replaceFirst("^the_", "");
        StringBuilder b = new StringBuilder();
        for (String w : path.split("[_/]")) if (!w.isEmpty()) b.append(b.length() > 0 ? " " : "").append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        String s = Component.translatable("place.cubicdreams_fairy_companion.portal_home", b.toString()).getString();
        return s.length() > FairyPlaces.MAX_NAME ? s.substring(0, FairyPlaces.MAX_NAME) : s;
    }

    @javax.annotation.Nullable
    static net.minecraft.core.BlockPos portalNear(net.minecraft.server.level.ServerLevel lv, net.minecraft.core.BlockPos at) {
        for (net.minecraft.core.BlockPos q : net.minecraft.core.BlockPos.betweenClosed(at.offset(-2, -1, -2), at.offset(2, 2, 2))) {
            var id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(lv.getBlockState(q).getBlock());
            if (id.getPath().contains("portal")) return q.immutable();
        }
        return null;
    }

    public static void forget(ServerPlayer p) { LAST_FIND.remove(p.getUUID()); }

    public static void forgetAll() { LAST_FIND.clear(); }
}
