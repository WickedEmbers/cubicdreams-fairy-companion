package cubicdreams.fairycompanion.client;

import cubicdreams.fairycompanion.block.FairyHomeLife;
import cubicdreams.fairycompanion.net.FairyActionPayload;
import cubicdreams.fairycompanion.net.HouseMenuPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;

/**
 * 1.3.0: the fairy house menu (right-click your house). Every fairy, where she is, her job (click to change it; sneak-click
 * goes back one; the star is her favourite, the one she does best) and a button to take her out or send her home. Below,
 * what they did today. The server checks every click.
 */
public class HouseScreen extends Screen {
    private static final int W = 330, H = 214, ROW = 18, ROWS = 7, LIST_TOP = 30;
    private HouseMenuPayload s;
    private int left, top, scroll;

    private record Row(String id, String name, int color, String state, String job, String fav, int happy, String residence) {}
    private final List<Row> rows = new ArrayList<>();

    public HouseScreen(HouseMenuPayload p) { super(Component.translatable("screen.cubicdreams_fairy_companion.house.title")); take(p); }

    /** Network entry point (client thread). */
    public static void accept(HouseMenuPayload p) {
        Minecraft mc = Minecraft.getInstance();
        if (p.open()) mc.setScreen(new HouseScreen(p));
        else if (mc.screen instanceof HouseScreen hs && hs.s.pos() == p.pos()) { hs.take(p); hs.rebuildWidgets(); }
    }

    private void take(HouseMenuPayload p) {
        s = p;
        rows.clear();
        for (String line : p.rows()) {
            String[] a = line.split("\t", -1);
            if (a.length < 8) continue;
            int c, h;
            try { c = Integer.parseInt(a[2], 16); h = Integer.parseInt(a[6]); } catch (NumberFormatException e) { continue; }
            rows.add(new Row(a[0], a[1], c, a[3], a[4], a[5], h, a[7]));
        }
        scroll = Math.max(0, Math.min(scroll, rows.size() - ROWS));
    }

    private void send(String what, String id, String value) {
        PacketDistributor.sendToServer(new FairyActionPayload(FairyActionPayload.HOUSE, s.pos() + "|" + what + "|" + id + "|" + value));
    }

    @Override public boolean isPauseScreen() { return false; }

    private static Component jobName(String key) {
        String t = Component.translatable("job.cubicdreams_fairy_companion." + key).getString();
        return Component.literal(t.isEmpty() ? t : Character.toUpperCase(t.charAt(0)) + t.substring(1));
    }

    private static String step(String key, boolean back) {
        var all = FairyHomeLife.Job.values();
        FairyHomeLife.Job j = FairyHomeLife.Job.byKey(key);
        int i = j == null ? 0 : j.ordinal();
        return all[(i + (back ? all.length - 1 : 1)) % all.length].key();
    }

    @Override
    protected void init() {
        left = (width - W) / 2;
        top = (height - H) / 2;
        for (int i = 0; i < ROWS && scroll + i < rows.size(); i++) {
            Row r = rows.get(scroll + i);
            int y = top + LIST_TOP + i * ROW;
            if (!r.residence.equals("here")) {
                Component origin = r.residence.equals("none") ? Component.translatable("screen.cubicdreams_fairy_companion.house.unassigned")
                        : Component.literal(r.residence);
                addRenderableWidget(Button.builder(Component.translatable("screen.cubicdreams_fairy_companion.house.move"),
                        b -> send("move", r.id, "")).bounds(left + 160, y, 84, 16)
                        .tooltip(net.minecraft.client.gui.components.Tooltip.create(
                                Component.translatable("screen.cubicdreams_fairy_companion.house.move_tip", origin))).build());
            } else if (r.state.equals("home") || r.state.equals("resting")) {
                Component jl = Component.empty().append(jobName(r.job)).append(r.job.equals(r.fav) ? " \u2605" : "");
                addRenderableWidget(Button.builder(jl, b -> send("job", r.id, step(r.job, hasShiftDown())))
                        .bounds(left + 160, y, 84, 16)
                        .tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("screen.cubicdreams_fairy_companion.house.job_tip", jobName(r.fav))))
                        .build());
            }
            if (!r.state.equals("away") && !r.state.equals("hiding")) {
                boolean out = r.state.equals("out");
                addRenderableWidget(Button.builder(Component.translatable(out ? "screen.cubicdreams_fairy_companion.house.send_home" : "screen.cubicdreams_fairy_companion.house.take_out"),
                        b -> send(out ? "home" : "out", r.id, "")).bounds(left + 248, y, 76, 16).build());
            }
        }
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose()).bounds(left + W - 56, top + H - 22, 50, 16).build());
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        int max = Math.max(0, rows.size() - ROWS);
        int n = Math.max(0, Math.min(max, scroll - (int) Math.signum(dy)));
        if (n != scroll) { scroll = n; rebuildWidgets(); }
        return true;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
        super.renderBackground(g, mx, my, pt);
        g.fill(left - 1, top - 1, left + W + 1, top + H + 1, 0xFFE8B4CF);
        g.fill(left, top, left + W, top + H, 0xF0161620);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        super.render(g, mx, my, pt);
        g.drawString(font, title, left + 8, top + 7, 0xFFF2C6DA, false);
        Component cosy = Component.translatable("screen.cubicdreams_fairy_companion.house.cosy", s.comfort());
        g.drawString(font, cosy, left + W - 8 - font.width(cosy), top + 7, 0xFFA0A0A0, false);
        if (rows.isEmpty()) g.drawString(font, Component.translatable("screen.cubicdreams_fairy_companion.house.empty"), left + 8, top + LIST_TOP + 4, 0xFFA0A0A0, false);
        for (int i = 0; i < ROWS && scroll + i < rows.size(); i++) {
            Row r = rows.get(scroll + i);
            int y = top + LIST_TOP + i * ROW;
            g.fill(left + 8, y + 3, left + 18, y + 13, 0xFF000000 | r.color);
            Component nm = r.name.isEmpty() ? Component.translatable("entity.cubicdreams_fairy_companion.fairy") : Component.literal(r.name);
            g.drawString(font, font.plainSubstrByWidth(nm.getString(), 76), left + 22, y + 4, 0xFF000000 | r.color, false);
            g.drawString(font, Component.translatable("screen.cubicdreams_fairy_companion.house.state." + r.state), left + 100, y + 4, 0xFFA0A0A0, false);
            String heart = "\u2665" + r.happy;
            if (r.residence.equals("here") && !r.state.equals("home") && !r.state.equals("resting")) g.drawString(font, heart, left + 160, y + 4, 0xFFF2C6DA, false);
            else if (mx >= left + 8 && mx < left + 100 && my >= y && my < y + ROW) g.renderTooltip(font, Component.translatable("screen.cubicdreams_fairy_companion.house.happy", r.happy), mx, my);
        }
        if (rows.size() > ROWS) g.drawString(font, (scroll + 1) + "-" + Math.min(rows.size(), scroll + ROWS) + " / " + rows.size(), left + 8, top + LIST_TOP + ROWS * ROW + 1, 0xFF8A8A9A, false);
        // today's work
        int ty = top + LIST_TOP + ROWS * ROW + 12;
        g.drawString(font, Component.translatable("screen.cubicdreams_fairy_companion.house.today"), left + 8, ty, 0xFFE0E0E0, false);
        Component work = Component.empty();
        boolean any = false;
        for (int i = 0; i < FairyHomeLife.COUNTS.length && i < s.today().size(); i++) {
            if (s.today().get(i) <= 0) continue;
            if (any) work = work.copy().append(Component.translatable("report.cubicdreams_fairy_companion.and"));
            work = work.copy().append(Component.translatable("report.cubicdreams_fairy_companion." + FairyHomeLife.COUNTS[i], s.today().get(i)));
            any = true;
        }
        if (!any) work = Component.translatable("screen.cubicdreams_fairy_companion.house.today_none");
        var lines = font.split(work, W - 72);
        for (int i = 0; i < Math.min(3, lines.size()); i++) g.drawString(font, lines.get(i), left + 8, ty + 11 + i * 9, 0xFFA0A0A0, false);
    }
}
