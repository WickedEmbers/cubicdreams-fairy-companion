package cubicdreams.fairycompanion.client;

import cubicdreams.fairycompanion.net.WaypointsPayload;

import java.util.List;
import java.util.function.Consumer;

/** The waypoints the server last sent. A map-mod link (JourneyMap) sets {@link #listener} when it loads. */
public final class ClientWaypoints {
    private ClientWaypoints() {}

    public static volatile List<WaypointsPayload.Entry> current = List.of();
    public static volatile Consumer<List<WaypointsPayload.Entry>> listener;

    public static void accept(WaypointsPayload p) {
        current = List.copyOf(p.entries());
        var l = listener;
        if (l != null) l.accept(current);
    }
}
