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
public class CompanionTests {
    @GameTest(template="arena")
    public static void friendshipsLeaveLetters(GameTestHelper h) {
        var p=player(h,8,0,8);
        summon(p);
        var q=fairy(p).withName("Pip").withExtra("pet_name","Pickle");
        for (var trait:FairyProfile.Trait.values()) {
            var notes=cubicdreams.fairycompanion.net.JournalPayload.snapshot(p,q.withTrait(trait)).letters();
            h.assertTrue(notes.size()==1 && notes.getFirst().contains("Pickle") && notes.getFirst().contains("Pip")
                    && !notes.getFirst().contains("journal.cubicdreams_fairy_companion"),"personalised first page");
        }
        var book=cubicdreams.fairycompanion.net.JournalPayload.snapshot(p,q.withExtra(FairyBond.MILESTONE,"365"));
        h.assertTrue(book.letters().size()==5 && book.letters().getFirst().contains("year"),"all four milestones in order");
        done(h,p);
    }

    @GameTest(template="arena")
    public static void fullJournalFitsAndDoesNotMixStories(GameTestHelper h) {
        var p=player(h,8,0,8);
        summon(p);
        var q=fairy(p);
        for(String hero:java.util.List.of("spud","star","knight"))
            for(String path:java.util.List.of("00","01","10","11")) q=Playtime.archive(q,hero+path);
        String entry="1|beloved|"+"B".repeat(1500);
        q=q.withExtra("diary",String.join("\n",java.util.Collections.nCopies(60,entry)));
        var book=cubicdreams.fairycompanion.net.JournalPayload.snapshot(p,q);
        h.assertTrue(book.tales().size()==12 && book.entries().size()==60 && book.entries().getFirst().length()<=1024,"bounded");
        var buf=new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        try {
            cubicdreams.fairycompanion.net.JournalPayload.CODEC.encode(buf,book);
            h.assertTrue(buf.readableBytes()<256*1024 && book.equals(cubicdreams.fairycompanion.net.JournalPayload.CODEC.decode(buf)),"complete journal");
        } finally { buf.release(); }
        done(h,p);
    }

    @GameTest(template="arena")
    public static void firstMatchTerminatesSearch(GameTestHelper h) {
        clearArena(h);
        var a=h.absolutePos(new BlockPos(1,1,1));
        var b=h.absolutePos(new BlockPos(14,6,14));
        int[] hits={0};
        FairyScan.box(h.getLevel(),a,b,s->true,(q,s)->hits[0]++);
        h.assertTrue(hits[0]==1176,"complete region");
        hits[0]=0;
        boolean found=FairyScan.until(h.getLevel(),b,a,s->true,(q,s)->++hits[0]==1);
        h.assertTrue(found && hits[0]==1,"reverse order and first hit");
        h.succeed();
    }

    @GameTest(template="arena")
    public static void guardsCoverWoundedOwners(GameTestHelper h) {
        var p=DuetTests.pair(h,Branch.COMBAT,Branch.HEALING,false);
        var mob=h.spawn(EntityType.HUSK,new BlockPos(9,0,9));
        p.setHealth(12);
        FairyDuets.flank(p,FairyManager.get(p),mob);
        h.assertTrue(p.hasEffect(MobEffects.DAMAGE_RESISTANCE) && fairy(p).extra("duet_guard").equals("1"),"guard");
        done(h,p);
    }

    @GameTest(template="arena")
    public static void portraitRejectsChangingSubjects(GameTestHelper h) {
        clearArena(h);
        var p=player(h,8,0,4);
        summon(p);
        var cow=h.spawn(EntityType.COW,new BlockPos(8,0,8));
        var a=MysteryTests.make(p,"portrait");
        p.setShiftKeyDown(true);
        p.setYRot(0);
        p.setXRot(12);
        LittleMysteries.tick(p,a,false);
        LittleMysteries.tick(p,a,false);
        cow.discard();
        var other=h.spawn(EntityType.COW,new BlockPos(8,0,8));
        boolean won=LittleMysteries.tick(p,a,false);
        h.assertTrue(!won && other.getUUID().equals(a.subject) && a.progress==1,"new subject starts a fresh sketch");
        done(h,p);
    }
}
