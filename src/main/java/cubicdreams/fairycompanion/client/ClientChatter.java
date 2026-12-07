package cubicdreams.fairycompanion.client;

import cubicdreams.fairycompanion.net.ChatterPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** What each fairy is saying right now, split into short lines for drawing above her head. */
public final class ClientChatter {
    private ClientChatter() {}

    private record Line(List<Component> lines, long until) {}
    private static final Map<Integer, Line> SAYING = new HashMap<>();
    private static final int WRAP = 34;

    public static void accept(ChatterPayload p) {
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        SAYING.put(p.entity(), new Line(wrap(p.text().getString()), level.getGameTime() + p.ticks()));
    }

    /** The lines to draw for this entity, or an empty list. */
    public static List<Component> lines(int entity) {
        Line l = SAYING.get(entity);
        var level = Minecraft.getInstance().level;
        if (l == null || level == null) return List.of();
        if (level.getGameTime() > l.until()) { SAYING.remove(entity); return List.of(); }
        return l.lines();
    }

    static List<Component> wrap(String s) {
        List<Component> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (String w : s.split(" ")) {
            if (cur.length() > 0 && cur.length() + 1 + w.length() > WRAP) { out.add(Component.literal(cur.toString())); cur.setLength(0); }
            if (cur.length() > 0) cur.append(' ');
            cur.append(w);
        }
        if (cur.length() > 0) out.add(Component.literal(cur.toString()));
        return out;
    }

    public static void clear() { SAYING.clear(); }
}
