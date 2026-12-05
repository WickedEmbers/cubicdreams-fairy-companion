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
 * The fairy menu (sneak + right-click the fairy): three tabs, Fairy (name, colour, light, stay, stats), Behaviour (switch learned
 * abilities on or off) and Tree (5 branches of 5 tiers). Every change goes to the server, which answers with a fresh snapshot.
 */
public class FairyScreen extends Screen {
    private static final int W = 300, H = 210;
    private static final int TAB_FAIRY = 0, TAB_BEHAVIOUR = 1, TAB_TREE = 2;
    private static int lastTab = TAB_FAIRY;

    private FairyMenuPayload s;
    private int tab = lastTab;
    private int left, top;
    private EditBox nameBox, hexBox;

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
        this.s = p;
        rebuildWidgets();
        if (typedName != null && nameBox != null) { nameBox.setValue(typedName); setFocused(nameBox); nameBox.setFocused(true); }
    }

    private static void send(byte action, String arg) {
        PacketDistributor.sendToServer(new FairyActionPayload(action, arg));
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override
    protected void init() {
        left = (width - W) / 2;
        top = (height - H) / 2;
        String[] tabs = {"fairy", "behaviour", "tree"};
        for (int i = 0; i < 3; i++) {
            int t = i;
            Button b = Button.builder(Component.translatable("screen.cubicdreams_fairy_companion.tab." + tabs[i]), x -> { tab = lastTab = t; rebuildWidgets(); })
                    .bounds(left + 6 + i * 74, top + 6, 72, 18).build();
            b.active = tab != i;
            addRenderableWidget(b);
        }
        nameBox = null; hexBox = null;
        switch (tab) {
            case TAB_FAIRY -> initFairy();
            case TAB_BEHAVIOUR -> initBehaviour();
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

        int by = top + H - 28;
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

    private void renderFairy(GuiGraphics g) {
        int x = left + 10;
        g.drawString(font, Component.translatable("screen.cubicdreams_fairy_companion.name"), x, top + 34, 0xFFE0E0E0, false);
        g.drawString(font, Component.translatable("screen.cubicdreams_fairy_companion.color"), x, top + 70, 0xFFE0E0E0, false);
        int y = top + 122;
        g.drawString(font, Component.translatable("screen.cubicdreams_fairy_companion.trait", Component.translatable("trait.cubicdreams_fairy_companion." + s.trait())), x, y, 0xFFE0E0E0, false);
        y += 13;
        bar(g, x, y, Component.translatable("screen.cubicdreams_fairy_companion.sparkle", Math.round(s.sparkle()), Math.round(s.maxSparkle())),
                s.maxSparkle() <= 0 ? 0 : s.sparkle() / s.maxSparkle(), 0xFF9FE8FF);
        y += 13;
        bar(g, x, y, Component.translatable("screen.cubicdreams_fairy_companion.happiness", s.happiness()), s.happiness() / 100F, 0xFFF27C9B);
        y += 13;
        g.drawString(font, Component.translatable("screen.cubicdreams_fairy_companion.points", s.points(), s.earned(), FairyTree.NODES), x, y, 0xFFE0E0E0, false);
        if (s.xpToNext() >= 0)
            g.drawString(font, Component.translatable("screen.cubicdreams_fairy_companion.next_point", s.xpToNext()), x, y + 11, 0xFFA0A0A0, false);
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

    // ------------------------------------------------------------------ Behaviour tab

    private final List<FairyTree.Ability> shownAbilities = new ArrayList<>();

    private void initBehaviour() {
        shownAbilities.clear();
        for (FairyTree.Ability a : FairyTree.Ability.values()) if (s.known().contains(a.key())) shownAbilities.add(a);
        for (int i = 0; i < shownAbilities.size(); i++) {
            FairyTree.Ability a = shownAbilities.get(i);
            boolean on = !s.disabled().contains(a.key());
            addRenderableWidget(Button.builder(Component.translatable(on ? "screen.cubicdreams_fairy_companion.on" : "screen.cubicdreams_fairy_companion.off"),
                    b -> send(FairyActionPayload.TOGGLE, a.key())).bounds(rowX(i) + colW() - 40, rowY(i), 36, 18).build());
        }
    }

    /** One column while it fits, then two (names are shortened to fit). */
    private int cols() { return shownAbilities.size() <= 8 ? 1 : 2; }
    private int colW() { return (W - 20) / cols(); }
    private int rowX(int i) { return left + 10 + (i / perCol()) * colW(); }
    private int rowY(int i) { return top + 34 + (i % perCol()) * 20; }
    private int perCol() { return (shownAbilities.size() + cols() - 1) / cols(); }

    private void renderBehaviour(GuiGraphics g) {
        int x = left + 10, y = top + 34;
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

    private int treeX(int col) { return left + 10 + col * COL_W + (COL_W - NODE) / 2; }
    private int treeY(int tier) { return top + 54 + (tier - 1) * ROW_H; }

    private void renderTree(GuiGraphics g, int mx, int my) {
        g.drawString(font, Component.translatable("screen.cubicdreams_fairy_companion.points", s.points(), s.earned(), FairyTree.NODES), left + 10, top + 30, 0xFFE0E0E0, false);
        List<Component> tip = null;
        for (FairyTree.Branch b : FairyTree.Branch.values()) {
            int col = b.ordinal(), learned = s.tier(b);
            int cx = left + 10 + col * COL_W + COL_W / 2;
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
                if (!FairyTree.implemented(b, t)) g.fill(x + NODE - 5, y + 2, x + NODE - 2, y + 5, 0xFF808080); // "later" corner
                if (mx >= x && mx < x + NODE && my >= y && my < y + NODE) tip = nodeTooltip(b, t, has, next);
            }
        }
        if (tip != null) g.renderComponentTooltip(font, tip, mx, my);
    }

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
        if (nameBox != null && nameBox.isFocused() && (key == org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER || key == org.lwjgl.glfw.GLFW.GLFW_KEY_KP_ENTER)) {
            send(FairyActionPayload.RENAME, nameBox.getValue());
            return true;
        }
        // typing in a box must not close the menu with the inventory key
        if ((nameBox != null && nameBox.isFocused() || hexBox != null && hexBox.isFocused()) && key != org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE)
            return getFocused() != null && getFocused().keyPressed(key, scan, mods) || true;
        if (Minecraft.getInstance().options.keyInventory.matches(key, scan)) { onClose(); return true; }
        return super.keyPressed(key, scan, mods);
    }

    // ------------------------------------------------------------------ frame

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        super.render(g, mx, my, pt); // background, then widgets
        switch (tab) {
            case TAB_FAIRY -> renderFairy(g);
            case TAB_BEHAVIOUR -> renderBehaviour(g);
            default -> renderTree(g, mx, my);
        }
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
        super.renderBackground(g, mx, my, pt);
        g.fill(left - 1, top - 1, left + W + 1, top + H + 1, 0xFF000000 | (s.color() & 0xFFFFFF));
        g.fill(left, top, left + W, top + H, 0xF0161620);
        Component title = s.name().isEmpty() ? Component.translatable("entity.cubicdreams_fairy_companion.fairy") : Component.literal(s.name());
        g.drawString(font, title, left + W - 8 - font.width(title), top + 11, 0xFF000000 | s.color(), false);
    }
}
