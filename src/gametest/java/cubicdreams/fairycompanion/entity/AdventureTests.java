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
        if ("play".equals(System.getenv("FAIRY_TALK_SHOT"))) return;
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

    private static void choose(ServerPlayer p,String action) {
        reply(p,action+"|"+Playtime.of(p).token);
    }

    @GameTest(template="arena",timeoutTicks=60)
    public static void allTwelveEndingsAndPersonalRecall(GameTestHelper h) {
        var p=setup(h);
        reply(p,"quiet");
        long next=data(p).getLong("quest");
        int joy=fairy(p).happiness();
        reply(p,"play");
        var g=Playtime.of(p);
        h.assertTrue(g!=null && g.page.equals("playSolo"),"voluntary play is available in Quiet");
        var language=net.minecraft.locale.Language.getInstance();
        for (String hero:java.util.List.of("knight","star","spud")) for (int path=0;path<2;path++) for (int end=0;end<2;end++) {
            choose(p,"tale");
            choose(p,hero);
            choose(p,hero+path);
            choose(p,end==0?"hug":"trick");
            String id=hero+path+end;
            h.assertTrue(g.page.equals("read") && fairy(p).extra("last_tale").equals(id),"individual ending "+id);
            h.assertTrue(language.has("story.cubicdreams_fairy_companion.start."+hero)
                    && language.has("story.cubicdreams_fairy_companion.middle."+hero+path)
                    && language.has("story.cubicdreams_fairy_companion.end."+id),"complete wording "+id);
            choose(p,"again");
        }
        choose(p,"bye");
        h.assertTrue(!Playtime.active(p) && fairy(p).happiness()==joy && next==data(p).getLong("quest")
                && !data(p).contains("ended"),"no need, cost or request cooldown");
        reply(p,"play");
        choose(p,"reread");
        h.assertTrue(Playtime.of(p).page.equals("read") && fairy(p).extra("last_tale").equals("spud11"),"last tale survives reopening");
        h.assertTrue(FairyDiary.entries(fairy(p)).stream().filter(e->e.contains("|tale|")).count()==1,"one diary entry during replay");
        choose(p,"bye");
        done(h,p);
    }

    @GameTest(template="arena",timeoutTicks=60)
    public static void bellsRetryAndOneCelebrationPerPair(GameTestHelper h) {
        var p=setup(h);
        FairyManager.befriend(p,0xFF88AA);
        FairyManager.ensure(p);
        var group=FairyTeam.nearby(p);
        var a=group.get(0).getProfileId();
        var b=group.get(1).getProfileId();
        reply(p,"play");
        var game=Playtime.of(p);
        h.assertTrue(game.page.equals("playGroup"),"duet");
        choose(p,"nextPal");
        for (int run=0;run<2;run++) {
            choose(p,"bells");
            String initial=game.notes;
            String old=game.token;
            choose(p,"notes999");
            h.assertTrue(game.notes.equals(initial) && !old.equals(game.token),"mistakes keep the tune");
            reply(p,"notes"+initial+"|"+old);
            h.assertTrue(game.notes.length()==2,"old page cannot skip a turn");
            for (int n=2;n<=4;n++) {
                h.assertTrue(game.notes.startsWith(initial) && game.notes.length()==n,"extend one note");
                choose(p,"notes"+game.notes);
            }
            h.assertTrue(game.page.equals("read"),"last round");
            choose(p,"again");
            choose(p,"nextPal");
        }
        var d=p.getData(FairyCompanion.FAIRY_DATA);
        h.assertTrue(d.profile(a).extra(FairyPals.TOGETHER+b).equals("5")
                && d.profile(b).extra(FairyPals.TOGETHER+a).equals("5"),"switching leaders cannot farm the duet");
        choose(p,"bye");
        done(h,p);
    }

    @GameTest(template="arena",timeoutTicks=60)
    public static void playStopsOnDangerAndNeverOverlapsARequest(GameTestHelper h) {
        var p=setup(h);
        reply(p,"play");
        var a=story(p,"together");
        h.assertFalse(invite(p,a),"no interruption");
        p.hurtTime=5;
        tick(p);
        h.assertFalse(Playtime.active(p),"damage ends play");
        p.hurtTime=0;
        h.assertTrue(invite(p,a),"ordinary invitation still possible");
        reply(p,"play");
        h.assertFalse(Playtime.active(p),"no second scene");
        reply(p,"no|"+a.token);
        reply(p,"play");
        h.assertTrue(Playtime.active(p),"a decline is not a play penalty");
        forget(p);
        h.assertFalse(Playtime.active(p),"logout ends play");
        done(h,p);
    }

    @GameTest(template="arena",timeoutTicks=60)
    public static void eachFairyKeepsHerOwnEnding(GameTestHelper h) {
        var p=setup(h);
        FairyManager.befriend(p,0xFF88AA);
        FairyManager.ensure(p);
        reply(p,"play");
        for (String hero:java.util.List.of("star","spud")) {
            choose(p,"tale");
            choose(p,hero);
            choose(p,hero+"1");
            choose(p,"trick");
            choose(p,"again");
            choose(p,"nextPal");
        }
        var d=p.getData(FairyCompanion.FAIRY_DATA);
        var stories=FairyTeam.nearby(p).stream().map(f->d.profile(f.getProfileId()).extra("last_tale")).toList();
        h.assertTrue(stories.contains("star11") && stories.contains("spud11"),"independent memories");
        choose(p,"bye");
        done(h,p);
    }

    @GameTest(template="arena",timeoutTicks=60)
    public static void houseRaceCountsTheTurnAtTheOuterEdge(GameTestHelper h) {
        var p=setup(h);
        var l=h.getLevel();
        var home=new BlockPos(8,0,8);
        FairyManager.befriend(p,0xFFA8A0);
        var d=p.getData(FairyCompanion.FAIRY_DATA);
        var id=d.roster().getLast().id();
        p.setData(FairyCompanion.FAIRY_DATA,d.withOut(id,false));
        FairyManager.ensure(p);
        h.setBlock(home,cubicdreams.fairycompanion.block.FairyBlocks.FAIRY_HOUSE.get());
        var house=(cubicdreams.fairycompanion.block.FairyHouseBlockEntity)h.getBlockEntity(home);
        house.setOwner(p.getUUID());
        FairyHouse.placed(p,l,house.getBlockPos());
        house.refresh(l);
        var resident=l.getEntitiesOfClass(WildFairyEntity.class,new net.minecraft.world.phys.AABB(house.getBlockPos()).inflate(5),
                w->house.profileOf(l,w)!=null).getFirst();
        var a=new Adventure(p,Adventure.Source.QUEST,"race",resident,id);
        a.home=house.getBlockPos();
        h.assertTrue(Storybook.prepare(p,a) && invite(p,a),"two companions and an occupied home");
        // Deterministic turn, with the player just beyond the normal house task limit.
        a.accepted=true;
        a.at=a.home.east(14);
        var turn=a.home.east(17);
        p.moveTo(turn.getX()+.5,turn.getY(),turn.getZ()+.5,0,0);
        tick(p);
        h.assertTrue(a.stage==1 && a.home.equals(a.at),"counts the turn and points home");
        p.moveTo(a.home.getX()-1.5,a.home.getY(),a.home.getZ()+.5,0,0);
        tick(p);
        h.assertFalse(live.containsKey(p.getUUID()),"the return finishes");
        h.assertTrue(p.getData(FairyCompanion.FAIRY_DATA).profile(id).extra("diary").contains("done.race"),"winner remembered");
        done(h,p);
    }
}
