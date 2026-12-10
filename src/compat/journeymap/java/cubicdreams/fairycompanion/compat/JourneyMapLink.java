package cubicdreams.fairycompanion.compat;

import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.client.ClientWaypoints;
import cubicdreams.fairycompanion.net.WaypointsPayload;
import journeymap.api.v2.client.IClientAPI;
import journeymap.api.v2.client.IClientPlugin;
import journeymap.api.v2.common.JourneyMapPlugin;
import journeymap.api.v2.common.waypoint.Waypoint;
import journeymap.api.v2.common.waypoint.WaypointFactory;
import journeymap.api.v2.common.waypoint.WaypointGroup;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;

import java.util.List;

/**
 * JourneyMap link, built against the JourneyMap API 2.0.0-1.21.1 bundled in JourneyMap 6.0.9 (ATM10 8.6).
 * JourneyMap finds this class by its annotation and only when it's installed; nothing else in the mod refers to it.
 * Waypoints are temporary (not saved by JourneyMap): the server sends them again on every login and change.
 */
@JourneyMapPlugin(apiVersion = "2.0.0")
public class JourneyMapLink implements IClientPlugin {
    private IClientAPI api;
    private WaypointGroup group;

    @Override public String getModId() { return FairyCompanion.MODID; }

    @Override
    public void initialize(IClientAPI api) {
        this.api = api;
        ClientWaypoints.listener = this::sync;
        sync(ClientWaypoints.current);
    }

    private void sync(List<WaypointsPayload.Entry> entries) {
        try {
            api.removeAllWaypoints(FairyCompanion.MODID);
            if (group == null) {
                group = api.getWaypointGroupByName(FairyCompanion.MODID, "CubicDreams - Fairy Companion");
                if (group == null) {
                    group = WaypointFactory.createWaypointGroup(FairyCompanion.MODID, "CubicDreams - Fairy Companion");
                    group.setPersistent(false);
                    api.addWaypointGroup(group);
                }
            }
            for (WaypointsPayload.Entry e : entries) {
                Waypoint w = WaypointFactory.createClientWaypoint(FairyCompanion.MODID, e.pos(), e.name().getString(),
                        ResourceKey.create(Registries.DIMENSION, e.dimension()), false);
                w.setColor(switch (e.kind()) { case "grave" -> 0xE0574F; case "find" -> 0x3FD0C0; case "house" -> 0xC9A0F0; case "circle" -> 0x8FD46A; default -> 0xF2A6E0; });
                group.addWaypoint(w);
                api.addWaypoint(FairyCompanion.MODID, w);
            }
        } catch (Throwable t) { // a JourneyMap change must never break the game: drop the link for this session
            ClientWaypoints.listener = null;
            com.mojang.logging.LogUtils.getLogger().warn("CubicDreams - Fairy Companion: JourneyMap waypoints failed, link switched off: {}", t.toString());
        }
    }
}
