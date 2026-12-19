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
        if (t==20) {
            var id=mc.player.getUUID();
            var server=mc.getSingleplayerServer();
            server.execute(()-> cubicdreams.fairycompanion.entity.AdventureTests.demo(server.getPlayerList().getPlayer(id)));
        }
        if (t==60 || t==150) PacketDistributor.sendToServer(new FairyActionPayload(FairyActionPayload.TALK,"open"));
        if (t==50 || t==85 || t==115 || t==170)
            Screenshot.grab(mc.gameDirectory,"story_"+t+".png",mc.getMainRenderTarget(),m->System.out.println(m.getString()));
        if ((t==90 || t==120) && mc.screen instanceof InvitationScreen s) s.keyPressed(t==90?49:52,0,0);
        if (t==140 && mc.screen instanceof InvitationScreen s) s.onClose();
        if (t==190) mc.stop();
    }
}
