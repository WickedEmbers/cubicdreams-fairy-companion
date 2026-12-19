package cubicdreams.fairycompanion.client;

import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.net.FairyActionPayload;
import cubicdreams.fairycompanion.net.InvitationPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid = FairyCompanion.MODID, value = Dist.CLIENT)
public final class InvitationScreen extends Screen {
    private static InvitationPayload marker;
    private final InvitationPayload card;
    private int x, y, w, h;
    private final java.util.List<Button> choices = new java.util.ArrayList<>();
    private java.util.List<net.minecraft.util.FormattedCharSequence> lines;
    private static final String KEY = "story.cubicdreams_fairy_companion.";

    private InvitationScreen(InvitationPayload p) { super(p.name()); card = p; }

    static void send(String action) {
        PacketDistributor.sendToServer(new FairyActionPayload(FairyActionPayload.TALK, action));
    }

    public static void receive(InvitationPayload p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        switch (p.page()) {
            case "marker", "rare", "animal" -> {
                marker = p;
                mc.player.displayClientMessage(Component.translatable(KEY+"prompt", p.name(), ClientKeys.TALK.getTranslatedKeyMessage()), true);
            }
            case "clear" -> {
                if (marker != null && marker.token().equals(p.token())) marker = null;
                if (mc.screen instanceof InvitationScreen s && s.card.token().equals(p.token())) s.onClose();
            }
            default -> {
                if (mc.player.hurtTime == 0 && (mc.screen == null || mc.screen instanceof InvitationScreen || mc.screen instanceof FairyScreen))
                    mc.setScreen(new InvitationScreen(p));
            }
        }
    }

    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut e) { marker = null; }

    @SubscribeEvent public static void label(RenderNameTagEvent e) {
        if (marker == null || marker.entity() != e.getEntity().getId() || Minecraft.getInstance().options.hideGui) return;
        boolean rare = marker.page().equals("rare");
        int ink = rare ? 0xE7A5FF : e.getEntity().tickCount % 32 < 16 ? 0xFFE373 : 0xFFBC43;
        e.setCanRender(TriState.TRUE);
        e.setContent(Component.literal(rare ? "✦ " : "? ").withColor(ink).append(marker.name().copy().withColor(0xFFEDCE)));
    }

    @Override public boolean isPauseScreen() { return false; }
    @Override public void tick() {
        if (minecraft.player == null || !minecraft.player.isAlive() || minecraft.player.hurtTime > 0) onClose();
    }

    @Override protected void init() {
        choices.clear();
        String[] actions = switch (card.page()) {
            case "greet" -> new String[]{"listen","later","no","prefs"};
            case "greetOnce" -> new String[]{"listen","no","prefs"};
            case "ask" -> new String[]{"yes","later","no","prefs"};
            case "askOnce" -> new String[]{"yes","no","prefs"};
            case "active" -> new String[]{"close","abandon","prefs"};
            case "confirm" -> new String[]{"open","stop"};
            default -> new String[]{"normal","busy","quiet","eager","busy15","busy30","busy60","close"};
        };
        w = Math.min(342, width - 12);
        lines = font.split(card.text(), w - 24);
        int rows = (actions.length + 1) / 2;
        h = Math.min(height - 6, 44 + Math.max(2, lines.size()) * 10 + rows * 21);
        x = (width - w) / 2;
        y = height - h - 5;
        for (int i=0; i<actions.length; i++) {
            String action = actions[i];
            int bw = (w-24)/2;
            int bx = x+10+(i%2)*(bw+4), by = y+h-8-(rows-i/2)*21;
            Button b = Button.builder(Component.translatable(KEY+action), ignored -> {
                if (!action.equals("close")) send(action+"|"+card.token());
                onClose();
            }).bounds(bx, by, i == actions.length-1 && i%2==0 ? w-20 : bw, 18).build();
            choices.add(addRenderableWidget(b));
        }
    }

    @Override public boolean keyPressed(int key, int scan, int mods) {
        if (key >= 49 && key < 49+choices.size()) { choices.get(key-49).onPress(); return true; }
        return super.keyPressed(key, scan, mods);
    }

    @Override public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
        g.fillGradient(x, y, x+w, y+h, 0xF3221B32, 0xF5101724);
        g.renderOutline(x, y, w, h, 0xFF856585);
        g.fill(x+5, y+2, x+w-5, y+3, 0xFFE9C687);
        int tx = x+12;
        if (card.color() >= 0) {
            FairyRenderer.drawPreview(g,x+23,y+17,44,card.color(),minecraft.player.tickCount+pt);
            tx += 32;
        }
        g.drawString(font, font.plainSubstrByWidth(title.getString(), w-60),tx,y+13,0xFFFFD789);
        int at = y+31;
        for (var line : lines) {
            if (at+9 > choices.getFirst().getY()) break;
            g.drawString(font,line,x+12,at,0xFFFFF1F7,false);
            at+=10;
        }
    }
}
