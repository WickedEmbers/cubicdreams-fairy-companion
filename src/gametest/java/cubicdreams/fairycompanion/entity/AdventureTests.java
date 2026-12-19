package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.Config;
import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.FairyProfile;
import cubicdreams.fairycompanion.data.FairyTree;
import cubicdreams.fairycompanion.data.FairyWorldData;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static cubicdreams.fairycompanion.gametest.FairyGameTests.*;
import static cubicdreams.fairycompanion.entity.AdventureClock.*;
import static cubicdreams.fairycompanion.entity.Adventures.*;

@GameTestHolder(FairyCompanion.MODID)
@PrefixGameTestTemplate(false)
public class AdventureTests {
    public static void demo(ServerPlayer p) {
        if (p==null) return;
        p.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
        summon(p);
        FairyManager.updateLeader(p,q->q.withName("Pip").withTrait(FairyProfile.Trait.CHEEKY));
        var a=story(p,"together");
        Storybook.prepare(p,a);
        System.out.println("TALK demo offered="+invite(p,a));
    }
    private static Adventure acceptFamily(GameTestHelper h,ServerPlayer p,EntityType<? extends net.minecraft.world.entity.animal.Animal> type) {
        boolean enabled=Config.EVENTS.get();
        int radius=Config.STORY_RANGE.get();
        try {
            Config.EVENTS.set(true);
            Config.STORY_RANGE.set(0); // isolated arena, other tests may be less than 256 blocks away
            h.assertTrue(WildVisits.offerAt(p,"baby",type,h.absolutePos(new BlockPos(3,0,3)),h.absolutePos(new BlockPos(14,0,14))),"lost visitor");
            var a=live.get(p.getUUID());
            h.assertTrue(a.speaker(p) instanceof net.minecraft.world.entity.animal.Animal animal && animal.isBaby(),"baby awaits consent");
            reply(p,"yes|"+a.token);
            h.assertTrue(a.accepted && a.guests.size()==2,"the family appeared");
            return a;
        } finally { Config.EVENTS.set(enabled); Config.STORY_RANGE.set(radius); }
    }

    public static void reunite(GameTestHelper h, ServerPlayer p) {
        var a=acceptFamily(h,p,EntityType.SHEEP);
        tick(p);
        h.assertTrue(live.get(p.getUUID())==a,"still lost");
        a.speaker(p).moveTo(a.at.getX()-2,a.at.getY(),a.at.getZ());
        for (int i=0;i<7;i++) tick(p);
        h.assertTrue(!live.containsKey(p.getUUID()),"home");
        h.assertTrue(p.getInventory().countItem(FairyCompanion.FAIRY_TREAT.get())==1,"a Fairy Treat");
        for (var id:a.guests) h.assertTrue(h.getLevel().getEntity(id)==null,"visitors returned home");
    }

    public static void depart(GameTestHelper h,ServerPlayer p,ServerPlayer away) {
        var a=acceptFamily(h,p,EntityType.PIG);
        if (away!=null) tick(away); else forget(p);
        h.assertTrue(!live.containsKey(p.getUUID()),"the event ends");
        for (var id:a.guests) h.assertTrue(h.getLevel().getEntity(id)==null,"cleanup in original dimension");
    }

    private static ServerPlayer setup(GameTestHelper h) {
        clearArena(h);
        var p=player(h,6,0,8);
        summon(p);
        FairyWorldData.get(p.server).adventures.remove("nearby");
        return p;
    }
    private static void remove(ServerPlayer p) {
        forget(p);
        FairyManager.remove(p);
        p.serverLevel().removePlayerImmediately(p, Entity.RemovalReason.DISCARDED);
    }
    private static Adventure story(ServerPlayer p,String kind) {
        return new Adventure(p, Adventure.Source.QUEST,kind,FairyManager.get(p),fairy(p).id());
    }

    @GameTest(template="arena",timeoutTicks=50)
    public static void twoEligiblePlayersTickTogetherButOnlyOneGetsAnInvitation(GameTestHelper h) {
        var first=setup(h);
        var second=player(h,8,0,8);
        summon(second);
        int chance=Config.QUEST_CHANCE.get();
        boolean enabled=Config.QUESTS.get();
        try {
            Config.QUESTS.set(true);
            Config.QUEST_CHANCE.set(1);
            for (var p:java.util.List.of(first,second)) {
                FairyManager.updateLeader(p,q->q.withHappiness(100));
                data(p).putLong("quest",0);
                // Leave a single valid choice so the test covers the dispatcher without random terrain.
                for (var group:java.util.List.of(Storybook.PERSONAL,Storybook.EXPLORE,Storybook.LEGACY))
                    for (String kind:group) if (!kind.equals("together")) delay(p,"again."+kind,MINUTE);
            }
            h.assertTrue(eligible(second,"together"),"both can ask initially");
            tick(first);
            tick(second);
            var a=live.get(first.getUUID());
            h.assertTrue(a!=null && a.kind.equals("together") && !a.accepted,"first roll offers without starting");
            h.assertTrue(!live.containsKey(second.getUUID()) && data(second).getLong("quest")>now(second),
                    "second roll runs and is deferred");
            reply(first,"no|"+a.token);
            h.assertFalse(eligible(second,"together"),"no handoff after a decline");
        } finally {
            Config.QUEST_CHANCE.set(chance);
            Config.QUESTS.set(enabled);
            remove(second);
            forget(first);
        }
        done(h,first);
    }

    @GameTest(template="arena",timeoutTicks=50)
    public static void noSimultaneousLostAnimals(GameTestHelper h) {
        var p=setup(h);
        var q=player(h,8,0,8);
        var at=h.absolutePos(new BlockPos(9,0,8));
        var home=h.absolutePos(new BlockPos(14,0,8));
        h.assertTrue(WildVisits.offerAt(p,"baby",EntityType.COW,at,home),"one calf");
        var a=live.get(p.getUUID());
        h.assertTrue(a.guests.size()==1 && !a.accepted,"no parents or quest before consent");
        h.assertFalse(WildVisits.offerAt(q,"baby",EntityType.SHEEP,at.east(),home),"same family blocked despite species");
        h.assertFalse(eligible(q,"gift"),"space for first adventure");
        reply(q,"yes|"+a.token);
        h.assertFalse(a.accepted,"private offer");
        reply(p,"no|"+a.token);
        h.assertTrue(live.get(p.getUUID())==null && h.getLevel().getEntity(a.actor)==null,"decline clears visitor");
        h.assertFalse(eligible(q,"baby"),"no immediate handoff");
        remove(q);
        done(h,p);
    }

    @GameTest(template="arena",timeoutTicks=50)
    public static void adventureClockSurvivesReloadAndKeepsDimensionsSeparate(GameTestHelper h) {
        var p=setup(h);
        var q=player(h,8,0,8);
        long first=data(p).getLong("quest")-now(p);
        h.assertTrue(first>=10*MINUTE && first<=40*MINUTE,"initial quest delay");
        reserve(p,"baby");
        var d=FairyWorldData.get(p.server);
        var copy=FairyWorldData.load(d.save(new CompoundTag(),h.getLevel().registryAccess()),h.getLevel().registryAccess());
        h.assertTrue(copy.adventures.equals(d.adventures),"full NBT round trip");
        FairyEvents.forget(p);
        FairyQuests.forget(p);
        h.assertFalse(eligible(p,"baby") || FairyQuests.gapOver(p),"logout keeps pause and history");
        var entry=d.adventures.getList("nearby",Tag.TAG_COMPOUND).getCompound(0);
        entry.putLong("at",now(p)-5*MINUTE);
        h.assertTrue(eligible(q,"gift") && !eligible(q,"baby"),"distinct cooldowns");
        entry.putString("dim",Level.NETHER.location().toString());
        h.assertTrue(eligible(q,"baby"),"other dimension unaffected");
        entry.putString("dim",p.level().dimension().location().toString());
        entry.putLong("pos",q.blockPosition().east(257).asLong());
        h.assertTrue(eligible(q,"baby"),"outside range");
        entry.putLong("pos",q.blockPosition().east(256).asLong());
        h.assertFalse(eligible(q,"baby"),"inclusive edge");
        entry.putLong("at",now(p)-30*MINUTE);
        h.assertTrue(eligible(q,"baby"),"time boundary");
        for (int i=0;i<13;i++) reserve(p,"quest"+i);
        h.assertTrue(data(p).getList("history",Tag.TAG_COMPOUND).size()==10,"bounded history");
        remove(q);
        done(h,p);
    }

    @GameTest(template="arena",timeoutTicks=50)
    public static void privateConversationWaitsOnceAndNeverPunishes(GameTestHelper h) {
        var p=setup(h);
        var a=story(p,"bottle");
        int joy=fairy(p).happiness();
        h.assertTrue(invite(p,a),"offer");
        reply(p,"listen|"+a.token);
        h.assertTrue(FairyQuests.of(p)==null,"listening does not spawn a quest");
        reply(p,"yes|old");
        h.assertFalse(a.accepted,"stale card ignored");
        reply(p,"later|"+a.token);
        h.assertTrue(a.later>=now(p)+10*MINUTE && a.later<=now(p)+20*MINUTE,"defer once");
        a.later=now(p)-1;
        tick(p);
        reply(p,"later|"+a.token);
        h.assertTrue(a.later==0,"no loop");
        reply(p,"no|"+a.token);
        reply(p,"yes|"+a.token);
        h.assertTrue(fairy(p).happiness()==joy && FairyQuests.of(p)==null && !live.containsKey(p.getUUID()),"no penalty or replay");
        done(h,p);
    }

    @GameTest(template="arena",timeoutTicks=50)
    public static void quietAndTemporaryBusyRespectPreferences(GameTestHelper h) {
        var p=setup(h);
        reply(p,"quiet");
        h.assertTrue(hush(p) && !invite(p,story(p,"together")),"quiet");
        reply(p,"eager");
        reply(p,"busy15");
        h.assertTrue(busy(p) && data(p).getLong("busyUntil")==now(p)+15*MINUTE,"temporary");
        data(p).putLong("busyUntil",now(p));
        h.assertTrue(mode(p).equals("eager"),"restore preference");
        var a=story(p,"together");
        h.assertTrue(invite(p,a),"free");
        a.expires=now(p);
        tick(p);
        h.assertFalse(live.containsKey(p.getUUID()),"ignored request vanishes");
        done(h,p);
    }

    @GameTest(template="arena",timeoutTicks=50)
    public static void babyReunionCleansOnlyVisitors(GameTestHelper h) {
        var p=setup(h);
        var local=h.spawn(EntityType.COW,new BlockPos(1,0,2));
        var at=h.absolutePos(new BlockPos(9,0,8));
        var home=h.absolutePos(new BlockPos(14,0,8));
        Config.EVENTS.set(true);
        try {
            h.assertTrue(WildVisits.offerAt(p,"baby",EntityType.COW,at,home),"visitor");
            var a=live.get(p.getUUID());
            reply(p,"yes|"+a.token);
            h.assertTrue(a.accepted && a.guests.size()==2,"one parent after acceptance");
            a.speaker(p).moveTo(home.getX()+2,home.getY(),home.getZ());
            for (int i=0;i<7;i++) tick(p);
            h.assertTrue(local.isAlive() && !live.containsKey(p.getUUID()),"local animal untouched");
            for (var id:a.guests) h.assertTrue(h.getLevel().getEntity(id)==null,"temporary actor removed");
        } finally { Config.EVENTS.set(false); }
        local.discard();
        done(h,p);
    }

    @GameTest(template="arena",timeoutTicks=50)
    public static void teamSharesSparkleAndRemembersHelping(GameTestHelper h) {
        var p=setup(h);
        FairyManager.befriend(p,0xF2AF10);
        FairyManager.ensure(p);
        var group=FairyTeam.nearby(p);
        h.assertTrue(group.size()==2,"two teammates");
        var a=group.get(0).getProfileId();
        var b=group.get(1).getProfileId();
        FairyManager.updateFairy(p,a,q->q.withSparkle(20));
        FairyTeam.minute(p);
        FairyTeam.minute(p);
        h.assertTrue(p.getData(FairyCompanion.FAIRY_DATA).profile(a).currentSparkle()==22,"one boost per minute");
        FairyTeam.share(p,a,b);
        h.assertTrue(p.getData(FairyCompanion.FAIRY_DATA).profile(b).extra(FairyPals.TOGETHER+a).equals("5"),"time together");
        done(h,p);
    }

    @GameTest(template="arena",timeoutTicks=50)
    public static void healerCanRescueAndOnlyPaysOnce(GameTestHelper h) {
        var p=setup(h);
        teach(p,FairyTree.Branch.HEALING,1);
        FairyManager.updateLeader(p,q->q.withSparkle(20));
        Config.EVENTS.set(true);
        try {
            var at=h.absolutePos(new BlockPos(8,0,8));
            h.assertTrue(WildVisits.offerAt(p,"injured",EntityType.SHEEP,at,null),"sheep");
            var a=live.get(p.getUUID());
            reply(p,"yes|"+a.token);
            WildVisits.interact(p,a);
            WildVisits.interact(p,a);
            h.assertTrue(a.stage==1 && fairy(p).currentSparkle()==16,"four sparkle, once");
            forget(p);
            h.assertTrue(h.getLevel().getEntity(a.actor)==null,"offline cleanup");
        } finally { Config.EVENTS.set(false); }
        done(h,p);
    }

    @GameTest(template="arena",timeoutTicks=50)
    public static void quietMomentGoesInDiaryOnce(GameTestHelper h) {
        var p=setup(h);
        var a=story(p,"together");
        h.assertTrue(Storybook.prepare(p,a) && invite(p,a),"invitation");
        reply(p,"yes|"+a.token);
        h.assertTrue(a.accepted && a.goal>=30 && a.goal<=90,"rest time");
        a.progress=a.goal-1;
        tick(p);
        int count=FairyDiary.entries(fairy(p)).size();
        finish(p,a,true);
        h.assertTrue(FairyDiary.entries(fairy(p)).size()==count && fairy(p).extra("diary").contains("done.together"),"one memory");
        done(h,p);
    }
}
