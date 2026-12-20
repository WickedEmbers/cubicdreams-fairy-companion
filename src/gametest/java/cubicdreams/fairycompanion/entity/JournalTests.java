package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.FairyProfile;
import cubicdreams.fairycompanion.data.FairyTree.Ability;
import cubicdreams.fairycompanion.data.FairyTree.Branch;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static cubicdreams.fairycompanion.gametest.FairyGameTests.*;

@GameTestHolder(FairyCompanion.MODID)
@PrefixGameTestTemplate(false)
public class JournalTests {
    public static void demo(ServerPlayer p) {
        summon(p);
        FairyManager.updateLeader(p,q->Playtime.archive(Playtime.archive(q,"spud10"),"star01")
                .withName("Pip").withColor(0xF19AAB).withTrait(FairyProfile.Trait.CHEEKY)
                .withExtra("pet_name","Crumpet").withExtra("favourite_game","bells").withExtra("duet_haven","1"));
        FairyDiary.add(p,fairy(p).id(),"beloved","Crumpet");
        FairyDiary.add(p,fairy(p).id(),"duet_haven","Tinka");
        cubicdreams.fairycompanion.net.FairyMenuPayload.open(p,fairy(p).id());
    }

    @GameTest(template="arena")
    public static void journalCarriesOldTaleAndKeepsUniqueEndings(GameTestHelper h) {
        var p=player(h,8,0,8);
        summon(p);
        var q=fairy(p).withExtra("last_tale","spud00");
        q=Playtime.archive(Playtime.archive(q,"knight11"),"knight11");
        var book=cubicdreams.fairycompanion.net.JournalPayload.snapshot(p,q);
        h.assertTrue(book.tales().size()==2 && book.tales().stream().noneMatch(s->s.contains("story.fairy_")),"last story and new ending");
        var buf=new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        try {
            cubicdreams.fairycompanion.net.JournalPayload.CODEC.encode(buf,book);
            h.assertTrue(book.equals(cubicdreams.fairycompanion.net.JournalPayload.CODEC.decode(buf)),"wire round-trip");
        } finally { buf.release(); }
        done(h,p);
    }

    @GameTest(template="arena")
    public static void journalIsPrivateAndReadOnly(GameTestHelper h) {
        var p=DuetTests.pair(h,Branch.COMBAT,Branch.EXPLORER,false);
        var d=p.getData(FairyCompanion.FAIRY_DATA);
        var id=d.roster().get(1).id();
        FairyManager.updateFairy(p,id,q->q.withExtra("pet_name","Crumpet"));
        d=p.getData(FairyCompanion.FAIRY_DATA);
        var a=cubicdreams.fairycompanion.net.JournalPayload.snapshot(p,d.roster().get(0));
        var b=cubicdreams.fairycompanion.net.JournalPayload.snapshot(p,d.roster().get(1));
        h.assertTrue(!a.friends().toString().contains("Crumpet") && b.friends().toString().contains("Crumpet"),"per fairy");
        h.assertTrue(p.getData(FairyCompanion.FAIRY_DATA).equals(d),"no changes while reading");
        done(h,p);
    }
}
