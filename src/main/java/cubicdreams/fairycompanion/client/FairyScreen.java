package cubicdreams.fairycompanion.client;

import cubicdreams.fairycompanion.data.FairyTree;
import cubicdreams.fairycompanion.net.FairyActionPayload;
import cubicdreams.fairycompanion.net.FairyMenuPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The fairy menu (sneak + right-click the fairy, or the menu key): five tabs, Fairy (name, colour, light, stay, stats), Behaviour
 * (switch learned abilities on or off), Places (Wayfinder: guide to bed, spawn, death, a lost pet or a mark; mark and delete
 * places), Find (Explorer: biomes, ores, buildings, any block, spawners, the Errand), Fetch (items it leaves on the ground) and
 * Tree (5 branches of 5 tiers). Each tab has a help line at the bottom. Every change goes to
 * the server, which answers with a fresh snapshot, so the player never needs a command.
 */
public class FairyScreen extends Screen {
    private static final int W = 360, H = 222;
    private static final int TAB_FAIRY = 0, TAB_ROSTER = 1, TAB_BEHAVIOUR = 2, TAB_PLACES = 3, TAB_FIND = 4, TAB_FETCH = 5, TAB_TREE = 6;
    private static final String[] TABS = {"fairy", "fairies", "behaviour", "places", "find", "fetch", "tree"};
    private static int lastTab = TAB_FAIRY;

    private FairyMenuPayload s;
    private int tab = lastTab;
    private int left, top;
    private EditBox nameBox, hexBox, markBox, findBox;
    private int scroll; // first row shown in the Places and Fetch lists

    public FairyScreen(FairyMenuPayload state) {
        super(Component.translatable("screen.cubicdreams_fairy_companion.menu"));
        this.s = state;
    }

    /** Network entry point (client thread). */
    public static void accept(FairyMenuPayload p) {
        Minecraft mc = Minecraft.getInstance();
        if (p.open()) mc.setScreen(new FairyScreen(p));
        else if (mc.screen instanceof FairyScreen fs) fs.update(p);
    }

    private void update(FairyMenuPayload p) {
        String typedName = nameBox != null && nameBox.isFocused() ? nameBox.getValue() : null;
        String typedMark = markBox != null ? markBox.getValue() : null;
        if (findBox != null) findQuery = findBox.getValue();
        boolean findFocused = findBox != null && findBox.isFocused();
        boolean markFocused = markBox != null && markBox.isFocused();
        this.s = p;
        rebuildWidgets();
        if (typedName != null && nameBox != null) { nameBox.setValue(typedName); setFocused(nameBox); nameBox.setFocused(true); }
        if (findFocused && findBox != null) { setFocused(findBox); findBox.setFocused(true); }
        if (typedMark != null && markBox != null && !s.marks().stream().anyMatch(m -> m.startsWith(clean(typedMark) + "\t"))) {
            markBox.setValue(typedMark);
            if (markFocused) { setFocused(markBox); markBox.setFocused(true); }
        }
    }

    private static void send(byte action, String arg) {
        PacketDistributor.sendToServer(new FairyActionPayload(action, arg));
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override
    protected void init() {
        left = (width - W) / 2;
        top = (height - H) / 2;
        for (int i = 0; i < TABS.length; i++) {
            int t = i;
            Button b = Button.builder(Component.translatable("screen.cubicdreams_fairy_companion.tab." + TABS[i]), x -> { tab = lastTab = t; scroll = 0; rebuildWidgets(); })
                    .bounds(left + 5 + i * 50, top + 6, 48, 18).build();
            b.active = tab != i;
            addRenderableWidget(b);
        }
        nameBox = null; hexBox = null; markBox = null; findBox = null;
        switch (tab) {
            case TAB_FAIRY -> initFairy();
            case TAB_ROSTER -> initRoster();
            case TAB_BEHAVIOUR -> initBehaviour();
            case TAB_PLACES -> initPlaces();
            case TAB_FIND -> initFind();
            case TAB_FETCH -> initFetch();
            default -> initTree();
        }
    }

    // ------------------------------------------------------------------ Fairy tab

    private void initFairy() {
        int x = left + 10, y = top + 44;
        nameBox = new EditBox(font, x, y, 150, 18, Component.translatable("screen.cubicdreams_fairy_companion.name"));
        nameBox.setMaxLength(FairyActionPayload.MAX_NAME);
        nameBox.setValue(s.name());
        nameBox.setHint(Component.translatable("screen.cubicdreams_fairy_companion.name_hint"));
        addRenderableWidget(nameBox);
        addRenderableWidget(Button.builder(Component.translatable("screen.cubicdreams_fairy_companion.save"), b -> send(FairyActionPayload.RENAME, nameBox.getValue()))
                .bounds(x + 154, y, 50, 18).build());

        // colour: the 16 dye colours, plus a hex box
        int sy = y + 36;
        for (int i = 0; i < 16; i++) {
            DyeColor dye = DyeColor.byId(i);
            int c = dye.getTextureDiffuseColor() & 0xFFFFFF;
            addRenderableWidget(new Swatch(x + (i % 8) * 18, sy + (i / 8) * 18, c, dye.getName()));
        }
        hexBox = new EditBox(font, x + 150, sy, 54, 16, Component.translatable("screen.cubicdreams_fairy_companion.hex"));
        hexBox.setMaxLength(7);
        hexBox.setValue(String.format(Locale.ROOT, "#%06X", s.color()));
        hexBox.setFilter(v -> v.matches("#?[0-9a-fA-F]{0,6}"));
        addRenderableWidget(hexBox);
        addRenderableWidget(Button.builder(Component.translatable("screen.cubicdreams_fairy_companion.apply"), b -> {
                    String v = hexBox.getValue().replace("#", "");
                    if (v.length() == 6) send(FairyActionPayload.COLOR, v);
                }).bounds(x + 150, sy + 18, 54, 16).build());

        int by = top + H - 40;
        addRenderableWidget(Button.builder(Component.translatable(s.light() ? "screen.cubicdreams_fairy_companion.light_on" : "screen.cubicdreams_fairy_companion.light_off"),
                b -> send(FairyActionPayload.LIGHT, "")).bounds(x, by, 90, 20).build());
        Button stay = Button.builder(Component.translatable(s.staying() ? "screen.cubicdreams_fairy_companion.follow" : "screen.cubicdreams_fairy_companion.stay"),
                b -> send(FairyActionPayload.STAY, "")).bounds(x + 94, by, 90, 20).build();
        stay.active = s.out();
        addRenderableWidget(stay);
        Button stop = Button.builder(Component.translatable("screen.cubicdreams_fairy_companion.stop"), b -> { send(FairyActionPayload.STOP, ""); onClose(); })
                .bounds(x + 188, by, 90, 20).build();
        stop.active = s.out();
        addRenderableWidget(stop);
    }

    private class Swatch extends Button {
        final int color;
        Swatch(int x, int y, int color, String name) {
            super(x, y, 16, 16, Component.empty(), b -> send(FairyActionPayload.COLOR, String.format(Locale.ROOT, "%06X", color)), DEFAULT_NARRATION);
            this.color = color;
            setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("color.minecraft." + name)));
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mx, int my, float pt) {
            boolean sel = (s.color() & 0xFFFFFF) == color;
            g.fill(getX(), getY(), getX() + 16, getY() + 16, sel || isHovered() ? 0xFFFFFFFF : 0xFF202020);
            g.fill(getX() + 1, getY() + 1, getX() + 15, getY() + 15, 0xFF000000 | color);
        }
    }

    private void renderFairy(GuiGraphics g, int mx, int my) {
        int x = left + 10;
        g.drawString(font, Component.translatable("screen.cubicdreams_fairy_companion.name"), x, top + 34, 0xFFE0E0E0, false);
        String st = viewedStatus();
        if (s.roster().size() > 1)
            g.drawString(font, Component.translatable("screen.cubicdreams_fairy_companion.viewing." + st), x + 40, top + 34,
                    st.equals("L") ? 0xFFF0E0A0 : st.equals("H") ? 0xFF9FE8FF : 0xFF909090, false);
        g.drawString(font, Component.translatable("screen.cubicdreams_fairy_companion.color"), x, top + 70, 0xFFE0E0E0, false);
        int y = top + 116;
        Component traitLine = Component.translatable("screen.cubicdreams_fairy_companion.trait", Component.translatable("trait.cubicdreams_fairy_companion." + s.trait()));
        g.drawString(font, traitLine, x, y, 0xFFE0E0E0, false);
        g.drawString(font, "?", x + font.width(traitLine) + 4, y, 0xFF8A8A9A, false);
        boolean traitHover = mx >= x && mx < x + font.width(traitLine) + 10 && my >= y - 1 && my < y + 9;
        y += 12;
        bar(g, x, y, Component.translatable("screen.cubicdreams_fairy_companion.sparkle", Math.round(s.sparkle()), Math.round(s.maxSparkle())),
                s.maxSparkle() <= 0 ? 0 : s.sparkle() / s.maxSparkle(), 0xFF9FE8FF);
        y += 12;
        bar(g, x, y, Component.translatable("screen.cubicdreams_fairy_companion.happiness", s.happiness()), s.happiness() / 100F, 0xFFF27C9B);
        y += 12;
        g.drawString(font, Component.translatable("screen.cubicdreams_fairy_companion.points", s.points(), s.earned(), FairyTree.NODES), x, y, 0xFFE0E0E0, false);
        if (s.xpToNext() >= 0 && s.earned() < FairyTree.NODES)
            g.drawString(font, Component.translatable("screen.cubicdreams_fairy_companion.next_point", s.xpToNext()), x, y + 10, 0xFFA0A0A0, false);
        if (traitHover) g.renderTooltip(font, font.split(Component.translatable("trait.cubicdreams_fairy_companion." + s.trait() + ".desc"), 200), mx, my);
        // a preview dot in its colour
        int px = left + W - 40, py = top + 50;
        g.fill(px - 9, py - 9, px + 9, py + 9, 0x40000000 | (s.color() & 0xFFFFFF));
        g.fill(px - 5, py - 5, px + 5, py + 5, 0xFF000000 | s.color());
    }

    private void bar(GuiGraphics g, int x, int y, Component label, float frac, int color) {
        int w = 120;
        g.fill(x, y + 1, x + w, y + 8, 0xFF303030);
        g.fill(x, y + 1, x + (int) (w * Mth.clamp(frac, 0, 1)), y + 8, color);
        g.drawString(font, label, x + w + 6, y, 0xFFE0E0E0, false);
    }

    // ------------------------------------------------------------------ Fairies tab (the roster)

    private static final int ROSTER_ROWS = 6, ROSTER_ROW_H = 20;

    private int rosterY(int row) { return top + 34 + row * ROSTER_ROW_H; }

    private void initRoster() {
        List<String> r = s.roster();
        scroll = Mth.clamp(scroll, 0, Math.max(0, r.size() - ROSTER_ROWS));
        for (int row = 0; row < ROSTER_ROWS && scroll + row < r.size(); row++) {
            String[] f = r.get(scroll + row).split("\t", -1);
            if (f.length < 8) continue;
            boolean resting = f[6].equals("R");
            // click a fairy's name (colour, name, trait, points) to show its own page in the Fairy, Toggles and Tree tabs
            addRenderableWidget(new RowButton(left + 8, rosterY(row), 258, 18, f[0]));
            Button b = Button.builder(Component.translatable(resting ? "screen.cubicdreams_fairy_companion.bring_out" : "screen.cubicdreams_fairy_companion.rest"),
                    x -> send(resting ? FairyActionPayload.OUT : FairyActionPayload.REST, f[0])).bounds(left + W - 90, rosterY(row), 70, 18).build();
            b.active = s.out() && (resting ? outCount() < 3 : outCount() > 1);
            if (!s.out()) b.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("screen.cubicdreams_fairy_companion.needs_out")));
            else if (resting && outCount() >= 3) b.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("screen.cubicdreams_fairy_companion.three_out")));
            addRenderableWidget(b);
        }
        scrollButtons(left + W - 16, rosterY(0), ROSTER_ROWS * ROSTER_ROW_H - 2);
    }

    private class RowButton extends Button {
        final String id;
        RowButton(int x, int y, int w, int h, String id) {
            super(x, y, w, h, Component.empty(), b -> { send(FairyActionPayload.VIEW, id); tab = lastTab = TAB_FAIRY; scroll = 0; }, DEFAULT_NARRATION);
            this.id = id;
            setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("screen.cubicdreams_fairy_companion.roster_open")));
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mx, int my, float pt) {
            boolean sel = id.equals(s.viewing());
            if (sel || isHovered()) g.fill(getX(), getY(), getX() + width, getY() + height, sel ? 0x30FFFFFF : 0x18FFFFFF);
        }
    }

    /** The status letter (L, H or R) of the fairy the menu shows. */
    private String viewedStatus() {
        for (String l : s.roster()) { String[] f = l.split("\t", -1); if (f.length >= 8 && f[0].equals(s.viewing())) return f[6]; }
        return "L";
    }

    private int outCount() {
        int n = 0;
        for (String l : s.roster()) { String[] f = l.split("\t", -1); if (f.length >= 8 && !f[6].equals("R")) n++; }
        return n;
    }

    private void renderRoster(GuiGraphics g) {
        int x = left + 10;
        List<String> r = s.roster();
        for (int row = 0; row < ROSTER_ROWS && scroll + row < r.size(); row++) {
            String[] f = r.get(scroll + row).split("\t", -1);
            if (f.length < 8) continue;
            int y = rosterY(row), color;
            try { color = Integer.parseInt(f[2]); } catch (NumberFormatException e) { color = 0xFFFFFF; }
            g.fill(x, y + 4, x + 10, y + 14, 0xFF000000 | color);
            Component name = f[1].isEmpty() ? Component.translatable("screen.cubicdreams_fairy_companion.unnamed") : Component.literal(f[1]);
            g.drawString(font, net.minecraft.locale.Language.getInstance().getVisualOrder(font.substrByWidth(name, 80)), x + 14, y + 5, 0xFFE0E0E0, false);
            g.drawString(font, Component.translatable("trait.cubicdreams_fairy_companion." + f[3]), x + 98, y + 5, 0xFFA0A0B0, false);
            g.drawString(font, Component.translatable("screen.cubicdreams_fairy_companion.roster_points", f[4], f[5]), x + 160, y + 5, 0xFF8A8A9A, false);
            Component st = Component.translatable("screen.cubicdreams_fairy_companion.status." + f[6]);
            g.drawString(font, st, x + 218, y + 5, f[6].equals("L") ? 0xFFF0E0A0 : f[6].equals("H") ? 0xFF9FE8FF : 0xFF707070, false);
        }
        int ty = rosterY(Math.min(ROSTER_ROWS, r.size())) + 6;
        g.drawWordWrap(font, Component.translatable(r.size() <= 1 ? "screen.cubicdreams_fairy_companion.roster_one" : "screen.cubicdreams_fairy_companion.roster_many"),
                x, ty, W - 20, 0xFF8A8A9A);
    }

    // ------------------------------------------------------------------ Behaviour tab

    private final List<FairyTree.Ability> shownAbilities = new ArrayList<>();
    /** The branch whose switches are shown (one branch at a time, so a fully trained fairy still fits). */
    @javax.annotation.Nullable private static FairyTree.Branch behaviourBranch;

    private boolean knowsAny(FairyTree.Branch b) {
        for (FairyTree.Ability a : FairyTree.Ability.values()) if (a.branch == b && s.known().contains(a.key())) return true;
        return false;
    }

    private void initBehaviour() {
        if (behaviourBranch == null || !knowsAny(behaviourBranch))
            for (FairyTree.Branch b : FairyTree.Branch.values()) if (knowsAny(b)) { behaviourBranch = b; break; }
        int bw = (W - 20) / 5;
        for (FairyTree.Branch b : FairyTree.Branch.values()) {
            Button tabB = Button.builder(b.shortName(), x -> { behaviourBranch = b; rebuildWidgets(); })
                    .bounds(left + 10 + b.ordinal() * bw, top + 28, bw - 2, 16)
                    .tooltip(net.minecraft.client.gui.components.Tooltip.create(knowsAny(b) ? b.displayName()
                            : Component.translatable("screen.cubicdreams_fairy_companion.branch_unlearned", b.displayName()))).build();
            tabB.active = knowsAny(b) && b != behaviourBranch;
            addRenderableWidget(tabB);
        }
        shownAbilities.clear();
        for (FairyTree.Ability a : FairyTree.Ability.values())
            if (a.branch == behaviourBranch && s.known().contains(a.key())) shownAbilities.add(a);
        for (int i = 0; i < shownAbilities.size(); i++) {
            FairyTree.Ability a = shownAbilities.get(i);
            boolean on = !s.disabled().contains(a.key());
            addRenderableWidget(Button.builder(Component.translatable(on ? "screen.cubicdreams_fairy_companion.on" : "screen.cubicdreams_fairy_companion.off"),
                    b -> send(FairyActionPayload.TOGGLE, a.key())).bounds(rowX(i) + colW() - 40, rowY(i), 36, 18).build());
        }
    }

    /** One column while it fits, then two (names are shortened to fit). */
    private int cols() { return shownAbilities.size() <= 7 ? 1 : 2; }
    private int colW() { return (W - 20) / cols(); }
    private int rowX(int i) { return left + 10 + (i / perCol()) * colW(); }
    private int rowY(int i) { return top + 50 + (i % perCol()) * 20; }
    private int perCol() { return (shownAbilities.size() + cols() - 1) / cols(); }

    private void renderBehaviour(GuiGraphics g) {
        int x = left + 10, y = top + 50;
        if (shownAbilities.isEmpty()) {
            g.drawWordWrap(font, Component.translatable("screen.cubicdreams_fairy_companion.nothing_learned"), x, y + 4, W - 20, 0xFFA0A0A0);
            return;
        }
        for (int i = 0; i < shownAbilities.size(); i++) {
            FairyTree.Ability a = shownAbilities.get(i);
            boolean on = !s.disabled().contains(a.key());
            var text = font.substrByWidth(a.displayName(), colW() - 46);
            g.drawString(font, net.minecraft.locale.Language.getInstance().getVisualOrder(text), rowX(i), rowY(i) + 5, on ? 0xFFE0E0E0 : 0xFF808080, false);
        }
    }

    // ------------------------------------------------------------------ Tree tab

    private static final int NODE = 22, COL_W = 56, ROW_H = 28;

    private void initTree() {}

    private int treeX(int col) { return left + (W - 5 * COL_W) / 2 + col * COL_W + (COL_W - NODE) / 2; }
    private int treeY(int tier) { return top + 54 + (tier - 1) * ROW_H; }

    private void renderTree(GuiGraphics g, int mx, int my) {
        g.drawString(font, Component.translatable("screen.cubicdreams_fairy_companion.points", s.points(), s.earned(), FairyTree.NODES), left + 10, top + 30, 0xFFE0E0E0, false);
        List<Component> tip = null;
        for (FairyTree.Branch b : FairyTree.Branch.values()) {
            int col = b.ordinal(), learned = s.tier(b);
            int cx = left + (W - 5 * COL_W) / 2 + col * COL_W + COL_W / 2;
            g.renderItem(new ItemStack(b.icon), cx - 8, top + 40 - 2);
            if (mx >= cx - 8 && mx < cx + 8 && my >= top + 38 && my < top + 54) tip = List.of(b.displayName());
            for (int t = 1; t <= FairyTree.TIERS; t++) {
                int x = treeX(col), y = treeY(t);
                boolean has = t <= learned, next = t == learned + 1, can = next && s.points() > 0;
                if (t > 1) g.fill(x + NODE / 2 - 1, y - (ROW_H - NODE), x + NODE / 2 + 1, y, has ? 0xFF000000 | b.color : 0xFF404040);
                int border = has ? 0xFF000000 | b.color : can ? 0xFFFFFFFF : 0xFF505050;
                g.fill(x, y, x + NODE, y + NODE, border);
                g.fill(x + 2, y + 2, x + NODE - 2, y + NODE - 2, has ? 0xFF000000 | darken(b.color) : 0xFF1A1A1A);
                String label = String.valueOf(t);
                g.drawString(font, label, x + (NODE - font.width(label)) / 2, y + 7, has ? 0xFFFFFFFF : can ? 0xFFE0E0E0 : 0xFF707070, false);
                if (!FairyTree.implemented(b, t)) soonCorner(g, x + NODE - 2, y + 2); // "coming soon" corner
                if (mx >= x && mx < x + NODE && my >= y && my < y + NODE) tip = nodeTooltip(b, t, has, next);
            }
        }
        if (tip != null) g.renderComponentTooltip(font, tip, mx, my);
    }

    /** A small gold triangle in a node's top-right corner: the node can be learned, but does nothing yet. */
    private static void soonCorner(GuiGraphics g, int right, int y) {
        for (int i = 0; i < 6; i++) g.fill(right - 6 + i, y + i, right, y + i + 1, SOON);
    }

    private static final int SOON = 0xFFE0A030;

    private static int darken(int c) {
        return (((c >> 16) & 255) * 3 / 5) << 16 | (((c >> 8) & 255) * 3 / 5) << 8 | (c & 255) * 3 / 5;
    }

    private List<Component> nodeTooltip(FairyTree.Branch b, int t, boolean has, boolean next) {
        List<Component> l = new ArrayList<>();
        l.add(Component.translatable("screen.cubicdreams_fairy_companion.node_title", b.displayName(), t, b.tierName(t)).withStyle(s -> s.withColor(b.color)));
        l.add(b.tierDescription(t).copy().withStyle(net.minecraft.ChatFormatting.GRAY));
        l.add(Component.translatable("screen.cubicdreams_fairy_companion.reliability", Math.round(FairyTree.reliability(t) * 100)).withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
        if (!FairyTree.implemented(b, t)) l.add(Component.translatable("screen.cubicdreams_fairy_companion.later").withStyle(net.minecraft.ChatFormatting.GOLD));
        if (has) l.add(Component.translatable("screen.cubicdreams_fairy_companion.learned").withStyle(net.minecraft.ChatFormatting.GREEN));
        else if (next && s.points() > 0) l.add(Component.translatable("screen.cubicdreams_fairy_companion.click_to_learn").withStyle(net.minecraft.ChatFormatting.YELLOW));
        else if (next) l.add(Component.translatable("screen.cubicdreams_fairy_companion.no_points").withStyle(net.minecraft.ChatFormatting.RED));
        else l.add(Component.translatable("screen.cubicdreams_fairy_companion.learn_lower_first").withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
        return l;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (tab == TAB_TREE && button == 0 && s.points() > 0) {
            for (FairyTree.Branch b : FairyTree.Branch.values()) {
                int t = s.tier(b) + 1;
                if (t > FairyTree.TIERS) continue;
                int x = treeX(b.ordinal()), y = treeY(t);
                if (mx >= x && mx < x + NODE && my >= y && my < y + NODE) {
                    send(FairyActionPayload.LEARN, b.key());
                    Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                            net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1.0F));
                    return true;
                }
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        boolean enter = key == org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER || key == org.lwjgl.glfw.GLFW.GLFW_KEY_KP_ENTER;
        if (nameBox != null && nameBox.isFocused() && enter) { send(FairyActionPayload.RENAME, nameBox.getValue()); return true; }
        if (markBox != null && markBox.isFocused() && enter) { markHere(); return true; }
        if (findBox != null && findBox.isFocused() && enter) { search(); return true; }
        // typing in a box must not close the menu with the inventory key
        if ((nameBox != null && nameBox.isFocused() || hexBox != null && hexBox.isFocused() || markBox != null && markBox.isFocused() || findBox != null && findBox.isFocused())
                && key != org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE)
            return getFocused() != null && getFocused().keyPressed(key, scan, mods) || true;
        if (Minecraft.getInstance().options.keyInventory.matches(key, scan)) { onClose(); return true; }
        return super.keyPressed(key, scan, mods);
    }

    // ------------------------------------------------------------------ frame

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        super.render(g, mx, my, pt); // background, then widgets
        switch (tab) {
            case TAB_FAIRY -> renderFairy(g, mx, my);
            case TAB_ROSTER -> renderRoster(g);
            case TAB_BEHAVIOUR -> renderBehaviour(g);
            case TAB_PLACES -> renderPlaces(g);
            case TAB_FIND -> renderFind(g);
            case TAB_FETCH -> renderFetch(g, mx, my);
            default -> renderTree(g, mx, my);
        }
        // help line: what this tab is for, in one line at the bottom of the panel
        boolean soon = tab == TAB_TREE && anyLater();
        Component help = Component.translatable("screen.cubicdreams_fairy_companion.help." + TABS[tab] + (tab == TAB_TREE && !soon ? "_all" : ""));
        int hx = left + (soon ? 18 : 8), hy = top + H - 19;
        if (soon) soonCorner(g, left + 14, hy);
        var lines = font.split(help, left + W - 8 - hx);
        for (int i = 0; i < Math.min(2, lines.size()); i++) g.drawString(font, lines.get(i), hx, hy + i * 9, 0xFF8A8A9A, false);
    }

    private static boolean anyLater() {
        for (FairyTree.Branch b : FairyTree.Branch.values()) for (int t = 1; t <= FairyTree.TIERS; t++) if (!FairyTree.implemented(b, t)) return true;
        return false;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        if ((tab == TAB_PLACES || tab == TAB_FETCH || tab == TAB_FIND || tab == TAB_ROSTER) && dy != 0) { scrollBy(dy > 0 ? -1 : 1); return true; }
        return super.mouseScrolled(mx, my, dx, dy);
    }

    private void scrollBy(int d) {
        int max = Math.max(0, listSize() - listRows());
        int n = Mth.clamp(scroll + d, 0, max);
        if (n != scroll) { scroll = n; update(s); }
    }

    private int listSize() { return tab == TAB_PLACES ? places().size() : tab == TAB_FIND ? findResults.size() : tab == TAB_ROSTER ? s.roster().size() : s.ignore().size(); }
    private int listRows() { return tab == TAB_PLACES ? PLACE_ROWS : tab == TAB_FIND ? FIND_ROWS : tab == TAB_ROSTER ? ROSTER_ROWS : FETCH_ROWS * 2; }

    /** Small up/down buttons beside a list, when it's longer than the space. */
    private void scrollButtons(int x, int y, int h) {
        if (listSize() <= listRows()) return;
        Button up = Button.builder(Component.literal("\u25B2"), b -> scrollBy(-1)).bounds(x, y, 14, 14).build();
        up.active = scroll > 0;
        addRenderableWidget(up);
        Button down = Button.builder(Component.literal("\u25BC"), b -> scrollBy(1)).bounds(x, y + h - 14, 14, 14).build();
        down.active = scroll < listSize() - listRows();
        addRenderableWidget(down);
    }

    // ------------------------------------------------------------------ Places tab

    private static final int PLACE_ROWS = 7, PLACE_ROW_H = 18;

    /** One row of the Places list: a key the server understands, a label, and coordinates (empty when unknown). */
    private record Place(String key, Component label, String where, boolean known, boolean mark) {}

    private List<Place> places() {
        List<Place> l = new ArrayList<>();
        l.add(new Place("bed", Component.translatable("screen.cubicdreams_fairy_companion.place.bed"), "", s.hasBed(), false));
        l.add(new Place("spawn", Component.translatable("screen.cubicdreams_fairy_companion.place.spawn"), "", true, false));
        l.add(new Place("death", Component.translatable("screen.cubicdreams_fairy_companion.place.death"), "", s.hasDeath(), false));
        for (String pet : s.pets()) {
            String[] p = pet.split("\t", 3);
            if (p.length == 3) l.add(new Place("pet:" + p[0], Component.translatable("screen.cubicdreams_fairy_companion.place.lost_pet", p[1]), p[2], true, false));
        }
        for (String m : s.marks()) {
            String[] p = m.split("\t", 3);
            String dim = p.length > 2 ? p[2] : "";
            String where = (p.length > 1 ? p[1] : "") + (dim.equals("minecraft:overworld") || dim.isEmpty() ? "" : "  " + dim.substring(dim.indexOf(':') + 1));
            l.add(new Place("mark:" + p[0], Component.literal(p[0]), where, true, true));
        }
        return l;
    }

    private int placeY(int row) { return top + 46 + row * PLACE_ROW_H; }

    private void initPlaces() {
        int x = left + 10;
        List<Place> l = places();
        scroll = Mth.clamp(scroll, 0, Math.max(0, l.size() - PLACE_ROWS));
        if (!s.guiding().isEmpty())
            addRenderableWidget(Button.builder(Component.translatable("screen.cubicdreams_fairy_companion.stop_guiding"), b -> send(FairyActionPayload.GUIDE_STOP, ""))
                    .bounds(left + W - 90, top + 27, 80, 16).build());
        for (int row = 0; row < PLACE_ROWS && scroll + row < l.size(); row++) {
            Place pl = l.get(scroll + row);
            int y = placeY(row);
            Button guide = Button.builder(Component.translatable("screen.cubicdreams_fairy_companion.guide"), b -> send(FairyActionPayload.GUIDE, pl.key()))
                    .bounds(left + W - 84, y, 50, 16).build();
            guide.active = s.wayfinder() && s.out() && pl.known();
            if (!s.wayfinder()) guide.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("screen.cubicdreams_fairy_companion.needs_wayfinder")));
            else if (!s.out()) guide.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("screen.cubicdreams_fairy_companion.needs_out")));
            addRenderableWidget(guide);
            if (pl.mark()) {
                Button del = Button.builder(Component.literal("\u2715"), b -> send(FairyActionPayload.UNMARK, pl.key().substring(5)))
                        .bounds(left + W - 32, y, 16, 16).build();
                del.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("screen.cubicdreams_fairy_companion.delete_mark")));
                addRenderableWidget(del);
            }
        }
        scrollButtons(left + W - 14, placeY(0), PLACE_ROWS * PLACE_ROW_H - 2);
        int by = top + H - 40;
        markBox = new EditBox(font, x, by + 1, 150, 18, Component.translatable("screen.cubicdreams_fairy_companion.mark_name"));
        markBox.setMaxLength(24);
        markBox.setHint(Component.translatable("screen.cubicdreams_fairy_companion.mark_hint"));
        markBox.setFilter(v -> v.matches("[A-Za-z0-9 _-]*"));
        addRenderableWidget(markBox);
        addRenderableWidget(Button.builder(Component.translatable("screen.cubicdreams_fairy_companion.mark_here"), b -> markHere()).bounds(x + 154, by, 90, 20).build());
    }

    private void markHere() {
        if (markBox == null) return;
        String n = clean(markBox.getValue());
        if (n.isEmpty()) return;
        send(FairyActionPayload.MARK, n);
        markBox.setValue("");
    }

    /** The same cleaning the server does, so the box can tell whether its name was saved. */
    private static String clean(String raw) {
        String n = raw.strip().toLowerCase(Locale.ROOT).replace(' ', '-').replaceAll("[^a-z0-9_-]", "");
        return n.length() > 24 ? n.substring(0, 24) : n;
    }

    private void renderPlaces(GuiGraphics g) {
        int x = left + 10;
        Component status = s.guiding().isEmpty() ? Component.translatable("screen.cubicdreams_fairy_companion.not_guiding")
                : Component.translatable("screen.cubicdreams_fairy_companion.guiding", s.guiding().startsWith("#")
                        ? Component.translatable(s.guiding().substring(1)) : Component.literal(s.guiding()));
        g.drawString(font, status, x, top + 31, s.guiding().isEmpty() ? 0xFFA0A0A0 : 0xFF9FE8FF, false);
        List<Place> l = places();
        for (int row = 0; row < PLACE_ROWS && scroll + row < l.size(); row++) {
            Place pl = l.get(scroll + row);
            int y = placeY(row);
            int color = pl.known() ? (pl.mark() ? 0xFFE0E0E0 : 0xFFF0E0A0) : 0xFF707070;
            int nameW = pl.where().isEmpty() ? W - 100 : 104;
            g.drawString(font, net.minecraft.locale.Language.getInstance().getVisualOrder(font.substrByWidth(pl.label(), nameW)), x, y + 4, color, false);
            if (!pl.where().isEmpty()) g.drawString(font, font.plainSubstrByWidth(pl.where(), W - 206), x + 110, y + 4, 0xFF8A8A9A, false);
            else if (!pl.known()) g.drawString(font, Component.translatable("screen.cubicdreams_fairy_companion.place_unknown"), x + 110, y + 4, 0xFF606060, false);
        }
        if (!s.wayfinder())
            g.drawString(font, Component.translatable("screen.cubicdreams_fairy_companion.needs_wayfinder"), x, top + H - 51, 0xFFE0A030, false);
    }

    // ------------------------------------------------------------------ Find tab (Explorer)

    private static final int FIND_ROWS = 6, FIND_ROW_H = 18;
    private static String findQuery = "";
    private static List<String> findResults = List.of();
    private static String findFor = "";

    /** Network entry point (client thread): results for the Find tab. */
    public static void acceptFind(cubicdreams.fairycompanion.net.FairyFindPayload p) {
        findResults = p.results();
        findFor = p.query();
        if (Minecraft.getInstance().screen instanceof FairyScreen fs) { fs.scroll = 0; fs.update(fs.s); }
    }

    private int explorer() { return s.tier(FairyTree.Branch.EXPLORER); }

    private void search() {
        if (findBox == null) return;
        findQuery = findBox.getValue();
        if (findQuery.strip().length() >= 2) send(FairyActionPayload.FIND_QUERY, findQuery.strip());
    }

    private int findY(int row) { return top + 70 + row * FIND_ROW_H; }

    private void initFind() {
        int x = left + 10;
        findBox = new EditBox(font, x, top + 44, 220, 18, Component.translatable("screen.cubicdreams_fairy_companion.find_box"));
        findBox.setMaxLength(48);
        findBox.setValue(findQuery);
        findBox.setHint(Component.translatable("screen.cubicdreams_fairy_companion.find_hint"));
        findBox.active = explorer() >= 2;
        findBox.setEditable(explorer() >= 2);
        addRenderableWidget(findBox);
        Button go = Button.builder(Component.translatable("screen.cubicdreams_fairy_companion.search"), b -> search()).bounds(x + 224, top + 43, 70, 20).build();
        go.active = explorer() >= 2;
        addRenderableWidget(go);
        scroll = Mth.clamp(scroll, 0, Math.max(0, findResults.size() - FIND_ROWS));
        for (int row = 0; row < FIND_ROWS && scroll + row < findResults.size(); row++) {
            String line = findResults.get(scroll + row);
            Button b = Button.builder(Component.translatable("screen.cubicdreams_fairy_companion.find"), x2 -> send(FairyActionPayload.FIND, line))
                    .bounds(left + W - 76, findY(row), 50, 16).build();
            b.active = s.out();
            addRenderableWidget(b);
        }
        scrollButtons(left + W - 20, findY(0), FIND_ROWS * FIND_ROW_H - 2);
        int by = top + H - 40;
        Button sp = Button.builder(Component.translatable("screen.cubicdreams_fairy_companion.spawner"), b -> send(FairyActionPayload.SPAWNER, ""))
                .bounds(x, by, 100, 20).build();
        sp.active = explorer() >= 4 && s.out();
        if (explorer() < 4) sp.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("screen.cubicdreams_fairy_companion.needs_explorer", 4)));
        addRenderableWidget(sp);
        if (s.errandWait() < 0) { // away on an errand: call it back early
            Button cb = Button.builder(Component.translatable("screen.cubicdreams_fairy_companion.call_back", -s.errandWait()), b -> send(FairyActionPayload.CALL_BACK, ""))
                    .bounds(x + 104, by, 230, 20).build();
            cb.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("screen.cubicdreams_fairy_companion.call_back_tip")));
            addRenderableWidget(cb);
            return;
        }
        // what to bring: cycles through the errand list from the config, starting with "whatever it finds"
        List<String> choices = cubicdreams.fairycompanion.entity.FairyExplorer.errandChoices();
        if (errandPick >= choices.size()) errandPick = -1;
        Component what = errandPick < 0 ? Component.translatable("screen.cubicdreams_fairy_companion.errand_any") : errandLabel(choices.get(errandPick));
        Button pick = Button.builder(what, b -> { errandPick = errandPick + 1 >= choices.size() ? -1 : errandPick + 1; rebuildWidgets(); })
                .bounds(x + 104, by, 126, 20).build();
        pick.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("screen.cubicdreams_fairy_companion.errand_pick")));
        pick.active = explorer() >= 5;
        addRenderableWidget(pick);
        Button er = Button.builder(s.errandWait() > 0 ? Component.translatable("screen.cubicdreams_fairy_companion.errand_wait", s.errandWait())
                : Component.translatable("screen.cubicdreams_fairy_companion.errand"), b -> { send(FairyActionPayload.ERRAND, errandPick < 0 ? "" : choices.get(errandPick)); onClose(); })
                .bounds(x + 234, by, 100, 20).build();
        er.active = explorer() >= 5 && s.out() && s.errandWait() <= 0;
        er.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable(explorer() < 5 ? "screen.cubicdreams_fairy_companion.needs_explorer_errand"
                : "screen.cubicdreams_fairy_companion.errand_tip")));
        addRenderableWidget(er);
    }

    /** Remembered while the game runs, so the errand button keeps your last choice. -1 = whatever it finds. */
    private static int errandPick = -1;

    private static Component errandLabel(String entry) {
        var st = cubicdreams.fairycompanion.entity.FairyExplorer.parse(entry);
        return st == null ? Component.literal(entry) : Component.literal(st.getCount() + "× ").append(st.getHoverName());
    }

    /** How a search result reads: the kind in its colour, then the name in the player's language. */
    private static Component resultName(String kind, String id) {
        var rl = net.minecraft.resources.ResourceLocation.tryParse(id);
        if (rl == null) return Component.literal(id);
        return switch (kind) {
            case "biome" -> Component.translatableWithFallback("biome." + rl.getNamespace() + "." + rl.getPath(), cubicdreams.fairycompanion.entity.FairyExplorer.pretty(rl));
            case "ore", "block" -> net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(rl).getName();
            default -> Component.literal(cubicdreams.fairycompanion.entity.FairyExplorer.pretty(rl));
        };
    }

    private static int kindColor(String kind) {
        return switch (kind) { case "biome" -> 0xFF7FD67F; case "ore" -> 0xFF9FE8FF; case "structure" -> 0xFFF0C070; default -> 0xFFC0A0F0; };
    }

    private void renderFind(GuiGraphics g) {
        int x = left + 10;
        // which kinds it can look for, lit by tier
        String[] kinds = {"biome", "ore", "structure", "block"};
        int kx = x;
        for (int i = 0; i < kinds.length; i++) {
            Component k = Component.translatable("screen.cubicdreams_fairy_companion.kind." + kinds[i] + "s");
            g.drawString(font, k, kx, top + 31, explorer() >= i + 2 ? kindColor(kinds[i]) : 0xFF555555, false);
            kx += font.width(k) + 10;
        }
        if (explorer() < 2) {
            g.drawWordWrap(font, Component.translatable("screen.cubicdreams_fairy_companion.find_locked"), x, top + 74, W - 20, 0xFFE0A030);
            return;
        }
        if (findResults.isEmpty()) {
            Component msg = findFor.isEmpty() ? Component.translatable("screen.cubicdreams_fairy_companion.find_intro")
                    : Component.translatable("screen.cubicdreams_fairy_companion.find_nothing", findFor);
            g.drawWordWrap(font, msg, x, top + 74, W - 20, 0xFFA0A0A0);
            return;
        }
        for (int row = 0; row < FIND_ROWS && scroll + row < findResults.size(); row++) {
            String[] kv = findResults.get(scroll + row).split("\t", 2);
            if (kv.length < 2) continue;
            int y = findY(row);
            Component kind = Component.translatable("screen.cubicdreams_fairy_companion.kind." + kv[0]);
            g.drawString(font, kind, x, y + 4, kindColor(kv[0]), false);
            g.drawString(font, net.minecraft.locale.Language.getInstance().getVisualOrder(font.substrByWidth(resultName(kv[0], kv[1]), W - 170)),
                    x + 60, y + 4, 0xFFE0E0E0, false);
        }
    }

    // ------------------------------------------------------------------ Fetch tab

    private static final int FETCH_ROWS = 6, FETCH_ROW_H = 20;

    private int fetchX(int i) { return left + 10 + (i / FETCH_ROWS) * ((W - 34) / 2); }
    private int fetchY(int i) { return top + 50 + (i % FETCH_ROWS) * FETCH_ROW_H; }

    private void initFetch() {
        addRenderableWidget(Button.builder(Component.translatable("screen.cubicdreams_fairy_companion.ignore_held"), b -> send(FairyActionPayload.IGNORE_HELD, ""))
                .bounds(left + 10, top + 28, 140, 18).build());
        List<String> l = s.ignore();
        int per = FETCH_ROWS * 2;
        scroll = Mth.clamp(scroll, 0, Math.max(0, l.size() - per));
        for (int i = 0; i < per && scroll + i < l.size(); i++) {
            String id = l.get(scroll + i);
            Button del = Button.builder(Component.literal("\u2715"), b -> send(FairyActionPayload.UNIGNORE, id))
                    .bounds(fetchX(i) + (W - 34) / 2 - 20, fetchY(i), 16, 16).build();
            del.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("screen.cubicdreams_fairy_companion.unignore")));
            addRenderableWidget(del);
        }
        scrollButtons(left + W - 20, fetchY(0), FETCH_ROWS * FETCH_ROW_H - 4);
    }

    private static ItemStack stackOf(String id) {
        var rl = net.minecraft.resources.ResourceLocation.tryParse(id);
        if (rl == null) return ItemStack.EMPTY;
        return net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(rl).map(ItemStack::new).orElse(ItemStack.EMPTY);
    }

    private void renderFetch(GuiGraphics g, int mx, int my) {
        List<String> l = s.ignore();
        if (l.isEmpty()) {
            g.drawWordWrap(font, Component.translatable("screen.cubicdreams_fairy_companion.ignore_empty"), left + 10, top + 54, W - 20, 0xFFA0A0A0);
            return;
        }
        g.drawString(font, Component.translatable("screen.cubicdreams_fairy_companion.ignore_count", l.size(), cubicdreams.fairycompanion.data.FairyData.MAX_IGNORE),
                left + 156, top + 33, 0xFF8A8A9A, false);
        int per = FETCH_ROWS * 2;
        for (int i = 0; i < per && scroll + i < l.size(); i++) {
            String id = l.get(scroll + i);
            ItemStack st = stackOf(id);
            int x = fetchX(i), y = fetchY(i);
            Component name = st.isEmpty() ? Component.literal(id) : st.getHoverName();
            if (!st.isEmpty()) g.renderItem(st, x, y);
            g.drawString(font, net.minecraft.locale.Language.getInstance().getVisualOrder(font.substrByWidth(name, (W - 34) / 2 - 46)), x + 20, y + 4, 0xFFE0E0E0, false);
            if (mx >= x && mx < x + (W - 34) / 2 - 22 && my >= y && my < y + 16) g.renderTooltip(font, List.of(net.minecraft.locale.Language.getInstance().getVisualOrder(Component.literal(id))), mx, my);
        }
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
        super.renderBackground(g, mx, my, pt);
        g.fill(left - 1, top - 1, left + W + 1, top + H + 1, 0xFF000000 | (s.color() & 0xFFFFFF));
        g.fill(left, top, left + W, top + H, 0xF0161620);
        Component title = s.name().isEmpty() ? Component.translatable("entity.cubicdreams_fairy_companion.fairy") : Component.literal(s.name());
        if (top >= 12) g.drawString(font, title, left + 2, top - 11, 0xFF000000 | s.color(), true);
    }
}
