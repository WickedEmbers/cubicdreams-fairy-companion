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
    private String notes = "", answer = "";
    private int clock, lit = -1, fade;
    private boolean submitted;
    private static boolean playing(String page) {
        return page.startsWith("bells") || page.startsWith("path") || page.startsWith("play")
                || page.equals("hero") || page.equals("turn") || page.equals("read");
    }
    @Override public void removed() {
        if (!submitted && playing(card.page()) && minecraft.getConnection()!=null) send("bye|"+card.token());
        super.removed();
    }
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
                else if (playing(p.page())) send("bye|"+p.token());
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
        if (minecraft.player == null || !minecraft.player.isAlive() || minecraft.player.hurtTime > 0) { onClose(); return; }
        if (!notes.isEmpty()) {
            if (fade>0 && --fade==0) lit=-1;
            int beat=++clock-12;
            if (beat>=0 && beat%14==0 && beat/14<notes.length()) ring(notes.charAt(beat/14)-'0');
            if (beat==notes.length()*14) for (int i=0;i<3;i++) choices.get(i).active=true;
        }
    }

    private void ring(int i) {
        lit=i;
        fade=9;
        minecraft.player.playSound(net.minecraft.sounds.SoundEvents.NOTE_BLOCK_BELL.value(),.52f,
                switch(i) { case 0 -> .75f; case 1 -> 1f; default -> 1.5f; });
    }
    private void replay() {
        answer="";
        clock=fade=0;
        lit=-1;
        for (int i=0;i<3;i++) choices.get(i).active=false;
    }
    private void choose(String action,int i) {
        if (submitted) return;
        if (!notes.isEmpty()) {
            if (i<3) {
                ring(i);
                answer+=i;
                if (answer.length()<notes.length()) return;
                action="notes"+answer;
            } else if (action.equals("replay")) { replay(); return; }
        }
        submitted=true;
        if (!action.equals("close")) send(action+"|"+card.token());
        onClose();
    }

    @Override protected void init() {
        choices.clear();
        if (card.page().matches("bells[012]{2,4}")) notes=card.page().substring(5);
        String[] actions = switch (notes.isEmpty()?card.page():"bells") {
            case "idle" -> new String[]{"normal","busy","quiet","eager","busy15","busy30","busy60","close","play"};
            case "playGroup" -> new String[]{"bells","tale","reread","nextPal","bye"};
            case "playSolo" -> new String[]{"bells","tale","reread","bye"};
            case "hero" -> new String[]{"knight","star","spud","bye"};
            case "pathknight","pathstar","pathspud" -> new String[]{card.page().substring(4)+"0",card.page().substring(4)+"1","again","bye"};
            case "turn" -> new String[]{"hug","trick","again","bye"};
            case "read" -> new String[]{"again","bye"};
            case "bells" -> new String[]{"leaf","drop","sun","replay","again","bye"};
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
        h = Math.min(height - 6, (notes.isEmpty()?44:65) + Math.max(2, lines.size()) * 10 + rows * 21);
        x = (width - w) / 2;
        y = height - h - 5;
        for (int i=0; i<actions.length; i++) {
            String action = actions[i];
            int bw = (w-24)/2;
            int bx = x+10+(i%2)*(bw+4), by = y+h-8-(rows-i/2)*21;
            int index=i;
            Button b = Button.builder(Component.translatable(KEY+action), ignored -> choose(action,index)).bounds(bx, by, i == actions.length-1 && i%2==0 ? w-20 : bw, 18).build();
            choices.add(addRenderableWidget(b));
        }
        if (!notes.isEmpty()) replay();
    }

    @Override public boolean keyPressed(int key, int scan, int mods) {
        if (key >= 49 && key < 49+choices.size()) { if (choices.get(key-49).active) choices.get(key-49).onPress(); return true; }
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
        if (!notes.isEmpty()) {
            boolean listening=!choices.getFirst().active;
            int row=choices.getFirst().getY()-17;
            g.drawString(font,Component.translatable(KEY+(listening?"watch":"echo")),x+12,row,0xFFFFD789,false);
            for (int j=0;j<notes.length();j++) {
                int left=x+w-14-20*(notes.length()-j);
                int value=listening ? (clock>=12 && (clock-12)/14==j ? lit : -1)
                        : j<answer.length()?answer.charAt(j)-'0':-1;
                int color=switch(value) { case 0 -> 0xFF97EFA6; case 1 -> 0xFF82CDFB; case 2 -> 0xFFFFD47B; default -> 0xFF605777; };
                g.fill(left,row+8,left+16,row+10,color);
                if (value>=0) g.drawString(font,Integer.toString(value+1),left+5,row-2,color,false);
            }
            if (lit>=0) {
                var b=choices.get(lit);
                g.renderOutline(b.getX()-1,b.getY()-1,b.getWidth()+2,b.getHeight()+2,0xFFFFE993);
            }
        }
    }
}
