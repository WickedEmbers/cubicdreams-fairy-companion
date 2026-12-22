package cubicdreams.fairycompanion.client;

import cubicdreams.fairycompanion.net.JournalPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.List;

/** Client-side pagination uses the actual font, including the player's resource pack. */
public final class JournalScreen extends Screen {
    // Size of the book in pixels, and how many lines fit on a page.
    private static final int W=306, H=208, ROWS=12;
    private static final String[] TABS={"bonds","stories","diary","letters"};
    private final JournalPayload data;
    private final Screen parent;
    private int x,y,tab,page;
    private List<List<FormattedCharSequence>> pages;

    private static Component label(String id) {
        return Component.translatable("journal.cubicdreams_fairy_companion."+id);
    }
    private JournalScreen(JournalPayload data,Screen parent) {
        super(label("title"));
        this.data=data;
        this.parent=parent;
    }
    /** Opens over the game, the fairy menu or the chat, but never over anything else. Closing returns to the fairy menu. */
    public static void open(JournalPayload data) {
        var mc=Minecraft.getInstance();
        if (mc.player==null || !mc.player.isAlive()) return;
        if (mc.screen==null || mc.screen instanceof FairyScreen || mc.screen instanceof net.minecraft.client.gui.screens.ChatScreen)
            mc.setScreen(new JournalScreen(data,mc.screen instanceof FairyScreen ? mc.screen : null));
    }

    @Override public boolean isPauseScreen() { return false; }
    @Override public void onClose() { minecraft.setScreen(parent); }
    @Override public void tick() {
        if (minecraft.player==null || !minecraft.player.isAlive() || minecraft.player.hurtTime>0)
            minecraft.setScreen(null);
    }

    private void chapter(int i) { tab=i; page=0; rebuildWidgets(); }
    private void turn(int by) {
        int next=Math.clamp(page+by,0,pages.size()-1);
        if (page!=next) { page=next; rebuildWidgets(); }
    }
    /** Splits the chapter into pages. Tales and letters each start on a new page; diary lines share one if they fit whole. */
    private void paginate() {
        List<String> entries=switch(tab) {
            case 0 -> data.friends();
            case 1 -> data.tales();
            case 2 -> data.entries();
            default -> data.letters();
        };
        pages=new ArrayList<>();
        var sheet=new ArrayList<FormattedCharSequence>();
        pages.add(sheet);
        if (entries.isEmpty()) entries=List.of(label("empty."+TABS[tab]).getString());
        for (var entry:entries) {
            var lines=font.split(Component.literal(entry),174);
            if (!sheet.isEmpty() && (tab==1 || tab==3 || sheet.size()+lines.size()+1>ROWS)) {
                sheet=new ArrayList<>();
                pages.add(sheet);
            }
            if (!sheet.isEmpty()) sheet.add(FormattedCharSequence.EMPTY);
            for (var line:lines) {
                // longer than a page: carry on on the next
                if (sheet.size()==ROWS) { sheet=new ArrayList<>(); pages.add(sheet); }
                sheet.add(line);
            }
        }
        page=Math.min(page,pages.size()-1);
    }
    @Override protected void init() {
        x=(width-W)/2;
        y=(height-H)/2;
        paginate();
        for(int i=0;i<TABS.length;i++) {
            int section=i;
            var button=Button.builder(label(TABS[i]),b->chapter(section)).bounds(x+12,y+97+i*19,80,17).build();
            button.active=i!=tab;
            addRenderableWidget(button);
        }
        var prev=Button.builder(Component.literal("<"),b->turn(-1)).bounds(x+118,y+176,26,18).build();
        var next=Button.builder(Component.literal(">"),b->turn(1)).bounds(x+266,y+176,26,18).build();
        prev.active=page>0;
        next.active=page+1<pages.size();
        addRenderableWidget(prev);
        addRenderableWidget(next);
        addRenderableWidget(Button.builder(label("close"),b->onClose()).bounds(x+12,y+176,80,18).build());
    }
    @Override public boolean mouseScrolled(double mx,double my,double horizontal,double vertical) {
        if (vertical==0) return super.mouseScrolled(mx,my,horizontal,vertical);
        turn(vertical>0 ? -1 : 1);
        return true;
    }
    @Override public boolean keyPressed(int key,int scan,int mods) {
        // 263 and 262 are the left and right arrow keys, 49 to 52 the keys 1 to 4
        if (key==263 || key==262) { turn(key==263 ? -1 : 1); return true; }
        if (key>=49 && key<=52) { chapter(key-49); return true; }
        return super.keyPressed(key,scan,mods);
    }
    @Override public void renderBackground(GuiGraphics g,int mx,int my,float pt) {
        // From back to front: dark background, purple cover, spine, page, bookmark.
        g.fill(0,0,width,height,0x800E101B);
        g.fill(x-2,y-2,x+W+2,y+H+2,0xFF231827);
        g.fillGradient(x,y,x+W,y+H,0xFF4B305D,0xFF222239);
        g.renderOutline(x+3,y+3,W-6,H-6,0xFFC5966B);
        g.fill(x+102,y+6,x+W-6,y+H-6,0xFFAE8566);
        g.fillGradient(x+106,y+6,x+W-6,y+H-8,0xFFFFF5D8,0xFFF4DEAF);
        g.fill(x+110,y+6,x+111,y+H-8,0xFFDDC293);
        g.fill(x+119,y+29,x+291,y+30,0xFFD1AB78);
        g.fill(x+271,y+5,x+282,y+22,0xFF9D4356);
        g.fill(x+275,y+17,x+278,y+22,0xFFFFF5D8);
        g.drawCenteredString(font,title,x+52,y+11,0xFFFFDA9D);
        FairyRenderer.drawPreview(g,x+52,y+43,86,data.color(),minecraft.player.tickCount+pt);
        g.drawCenteredString(font,font.plainSubstrByWidth(data.name(),86),x+52,y+67,0xFFFFFFFF);
        g.drawCenteredString(font,Component.translatable("trait.cubicdreams_fairy_companion."+data.trait()),x+52,y+80,0xFFE2C6E7);
        g.drawString(font,label(TABS[tab]),x+119,y+16,0xFF823850,false);
        int top=y+38;
        for (var line:pages.get(page)) {
            g.drawString(font,line,x+119,top,0xFF422F38,false);
            top+=11;
        }
        String count=(page+1)+" / "+pages.size();
        g.drawString(font,count,x+205-font.width(count)/2,y+181,0xFF784254,false);
    }
}
