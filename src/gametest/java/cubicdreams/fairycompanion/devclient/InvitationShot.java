package cubicdreams.fairycompanion.devclient;

import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.client.InvitationScreen;
import cubicdreams.fairycompanion.net.FairyActionPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Development only. Run with FAIRY_TALK_SHOT in a disposable quick-play world. */
@EventBusSubscriber(modid=FairyCompanion.MODID,value=Dist.CLIENT)
public final class InvitationShot {
    private static int t;
    @SubscribeEvent public static void tick(ClientTickEvent.Post e) {
        if (System.getenv("FAIRY_TALK_SHOT")==null) return;
        Minecraft mc=Minecraft.getInstance();
        if (mc.player==null || mc.level==null || mc.getSingleplayerServer()==null || mc.getOverlay()!=null) return;
        t++;
        if ("journal".equals(System.getenv("FAIRY_TALK_SHOT"))) {
            if (t==36) {
                var id=mc.player.getUUID();
                var server=mc.getSingleplayerServer();
                server.execute(()-> cubicdreams.fairycompanion.entity.JournalTests.demo(server.getPlayerList().getPlayer(id)));
            }
            if (t==65) PacketDistributor.sendToServer(new FairyActionPayload(FairyActionPayload.JOURNAL,""));
            if ((t==100 || t==130 || t==158) && mc.screen instanceof cubicdreams.fairycompanion.client.JournalScreen s)
                s.keyPressed(t==100 ? 50 : t==130 ? 262 : 51,0,0);
            if (t==180 && mc.screen instanceof cubicdreams.fairycompanion.client.JournalScreen s) s.keyPressed(52,0,0);
            if (t==58 || t==90 || t==120 || t==150 || t==175 || t==196)
                Screenshot.grab(mc.gameDirectory,"journal_"+t+".png",mc.getMainRenderTarget(),m->System.out.println(m.getString()));
            if (t==208) mc.stop();
            return;
        }
        if ("swarm".equals(System.getenv("FAIRY_TALK_SHOT"))) {
            mc.player.setXRot(t<82?-55F:t<93?-24F:0F);
            mc.options.hideGui=t>=65 && t<140;
            if (t==50) {
                var id=mc.player.getUUID();
                var server=mc.getSingleplayerServer();
                server.execute(()-> cubicdreams.fairycompanion.entity.SkillTests.swarmDemo(server.getPlayerList().getPlayer(id)));
            }
            if (t==61 || t==69 || t==78 || t==88 || t==93 || t==109 || t==126)
                Screenshot.grab(mc.gameDirectory,"swarm_"+t+".png",mc.getMainRenderTarget(),m->System.out.println(m.getString()));
            if (t==155) mc.stop();
            return;
        }
        if (t==20) {
            var id=mc.player.getUUID();
            var server=mc.getSingleplayerServer();
            server.execute(()-> cubicdreams.fairycompanion.entity.AdventureTests.demo(server.getPlayerList().getPlayer(id)));
        }
        if ("play".equals(System.getenv("FAIRY_TALK_SHOT"))) {
            if (t==55) PacketDistributor.sendToServer(new FairyActionPayload(FairyActionPayload.TALK,"open"));
            int key=switch(t) {
                case 85 -> 9;
                case 110,185 -> 2;
                case 135 -> 3;
                case 160,210,235 -> 1;
                default -> 0;
            };
            if (key>0 && mc.screen instanceof InvitationScreen s) s.keyPressed(48+key,0,0);
            if (t==70 || t==100 || t==150 || t==200 || t==253 || t==288)
                Screenshot.grab(mc.gameDirectory,"play_"+t+".png",mc.getMainRenderTarget(),m->System.out.println(m.getString()));
            if (t==305) mc.stop();
            return;
        }
        if (t==60 || t==150) PacketDistributor.sendToServer(new FairyActionPayload(FairyActionPayload.TALK,"open"));
        if (t==50 || t==85 || t==115 || t==170)
            Screenshot.grab(mc.gameDirectory,"story_"+t+".png",mc.getMainRenderTarget(),m->System.out.println(m.getString()));
        if ((t==90 || t==120) && mc.screen instanceof InvitationScreen s) s.keyPressed(t==90?49:52,0,0);
        if (t==140 && mc.screen instanceof InvitationScreen s) s.onClose();
        if (t==190) mc.stop();
    }
}
