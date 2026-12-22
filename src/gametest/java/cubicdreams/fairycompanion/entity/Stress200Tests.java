package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.Config;
import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.*;
import cubicdreams.fairycompanion.net.JournalPayload;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.*;
import java.util.*;
import static cubicdreams.fairycompanion.gametest.FairyGameTests.*;
import static cubicdreams.fairycompanion.FairyCompanion.FAIRY_DATA;

@GameTestHolder(FairyCompanion.MODID)
@PrefixGameTestTemplate(false)
public class Stress200Tests {
    static void log(String msg) { System.out.println("FC-QA "+msg); }
    static double ms(long t) { return (System.nanoTime()-t)/1000000.0; }
    static void remove(ServerPlayer p) {
        FairySwarm.forget(p);
        FairyExplorer.forget(p.getUUID());
        Adventures.forget(p);
        FairyManager.remove(p);
        p.serverLevel().removePlayerImmediately(p, Entity.RemovalReason.DISCARDED);
    }
    static int loose(ServerPlayer p,Item item) {
        return p.serverLevel().getEntitiesOfClass(ItemEntity.class,p.getBoundingBox().inflate(3),
                e->e.isAlive() && e.getItem().is(item)).stream().mapToInt(e->e.getItem().getCount()).sum();
    }

    // Run the actual Fetch transaction. Advance only the remaining travel time.
    static void delivery(GameTestHelper h,int mode) {
        clearArena(h);
        var p=player(h,8,0,8);
        teach(p,FairyTree.Branch.EXPLORER,5);
        summon(p);
        var id=fairy(p).id();
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,new ItemStack(Items.GOLD_INGOT));
        var err=FairyTrips.start(p,id,"fetch");
        h.assertTrue(err==null && p.getMainHandItem().isEmpty(),"sample not borrowed");
        // 2.0.3: Fetch gambles again. These tests are about the delivery, so replace whatever she rolled with three ingots.
        FairyManager.updateFairy(p,id,q->q.withFinds(List.of(new ItemStack(Items.GOLD_INGOT,3))).withExtra("trip_roll","3"));
        var away=p.getData(FAIRY_DATA).profile(id);
        int promised=away.finds().getFirst().getCount();
        var ops=p.registryAccess().createSerializationContext(NbtOps.INSTANCE);
        var tag=FairyData.CODEC.encodeStart(ops,p.getData(FAIRY_DATA)).getOrThrow();
        p.setData(FAIRY_DATA,FairyData.CODEC.parse(ops,tag).getOrThrow());
        FairyManager.updateFairy(p,id,q->q.withAway("fetch",20));
        FairyManager.tickSecond(p);
        var f=FairyManager.entityOf(p,id);
        h.assertTrue(f!=null && !p.getData(FAIRY_DATA).profile(id).isAway(),"did not return");
        for(int i=0;i<(mode==1?5:1);i++){
            FairyTrips.tickSecond(p);
            h.assertTrue(f.getCarried().isEmpty() && f.displayedItem().is(Items.GOLD_INGOT),"preview must be separate");
            if(mode==1) f.stop(p);
            if(mode==2) {
                p.setData(FAIRY_DATA,p.getData(FAIRY_DATA).withSummoned(false));
                FairyManager.ensure(p);
                p.setData(FAIRY_DATA,p.getData(FAIRY_DATA).withSummoned(true));
                FairyManager.ensure(p);
                f=FairyManager.entityOf(p,id);
            }
        }
        if(mode==3) for(int i=0;i<36;i++) p.getInventory().setItem(i,new ItemStack(Items.DIRT,64));
        boolean gave=FairyTrips.giveFinds(p,f);
        int floor=loose(p,Items.GOLD_INGOT);
        int inv=p.getInventory().countItem(Items.GOLD_INGOT);
        log("fetch mode="+List.of("normal","stop5","dismiss","full").get(mode)+" promised="+promised+" inventory="+inv+" floor="+floor+" delta="+(floor+inv-promised));
        h.assertTrue(f.displayedItem().isEmpty(),"stale preview after handoff");
        boolean again=FairyTrips.giveFinds(p,f);
        remove(p);
        h.assertTrue(gave && !again && floor+inv==promised,"Fetch did not conserve promised total");
        h.succeed();
    }
    /** 2.0.3: she lost it. She comes back with empty hands, a little sad, ready to be sent again after the cooldown. */
    @GameTest(template="arena",batch="stressDelivery") public static void lostFetch(GameTestHelper h) {
        clearArena(h);
        var p=player(h,8,0,8);
        teach(p,FairyTree.Branch.EXPLORER,5);
        summon(p);
        var id=fairy(p).id();
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,new ItemStack(Items.GOLD_INGOT));
        h.assertTrue(FairyTrips.start(p,id,"fetch")==null,"off she goes");
        FairyManager.updateFairy(p,id,q->q.withFinds(List.of()).withExtra("trip_roll","0").withHappiness(70).withAway("fetch",20));
        FairyManager.tickSecond(p);
        FairyTrips.tickSecond(p);
        var f=FairyManager.entityOf(p,id);
        var q=p.getData(FAIRY_DATA).profile(id);
        h.assertTrue(f!=null && !q.isAway() && q.finds().isEmpty() && f.displayedItem().isEmpty(),"back with nothing");
        h.assertTrue(q.happiness()==60,"a little sad about it: "+q.happiness());
        h.assertFalse(FairyTrips.giveFinds(p,f),"nothing to collect");
        h.assertTrue(p.getInventory().countItem(Items.GOLD_INGOT)+loose(p,Items.GOLD_INGOT)==0,"the ingot is gone");
        remove(p);
        h.succeed();
    }
    @GameTest(template="arena",batch="stressDelivery") public static void normalFetch(GameTestHelper h){delivery(h,0);}
    @GameTest(template="arena",batch="stressDelivery") public static void stopFetch(GameTestHelper h){delivery(h,1);}
    @GameTest(template="arena",batch="stressDelivery") public static void dismissFetch(GameTestHelper h){delivery(h,2);}
    @GameTest(template="arena",batch="stressDelivery") public static void fullFetch(GameTestHelper h){delivery(h,3);}

    @GameTest(template="arena",batch="stressRing")
    public static void bigPack(GameTestHelper h){
        clearArena(h);
        var p=player(h,8,0,8);
        var owners=new ArrayList<ServerPlayer>();
        var dogs=new ArrayList<Wolf>();
        owners.add(p);
        for(int i=1;i<12;i++){
            var guest=player(h,2+i,0,3);
            guest.setShiftKeyDown(true);
            owners.add(guest);
        }
        for(var owner:owners) for(int i=0;i<4;i++){
            var dog=h.spawn(EntityType.WOLF,new BlockPos(3+i*2,0,4));
            dog.tame(owner);
            dogs.add(dog);
        }
        var outsider=player(h,6,0,8);
        var wrong=h.spawn(EntityType.WOLF,new BlockPos(5,0,4));
        wrong.tame(outsider);
        teach(p,FairyTree.Branch.EXPLORER,5);
        summon(p);
        var end=h.absolutePos(new BlockPos(8,0,11));
        p.setData(FAIRY_DATA,p.getData(FAIRY_DATA).withMark("base",GlobalPos.of(p.level().dimension(),end)));
        long t=System.nanoTime();
        var group=FairyExplorer.ringCompanions(p);
        var plan=FairyExplorer.seats(p.serverLevel(),end,group);
        double planTime=ms(t);
        t=System.nanoTime();
        var err=FairyExplorer.ring(p,"place:mark:base");
        double castTime=ms(t);
        long arrived=dogs.stream().filter(w->plan!=null && plan.contains(w.blockPosition())).count();
        log("ring group="+group.size()+" planned="+(plan==null?0:new HashSet<>(plan).size())+" dogsOnSeats="+arrived+" outsider="+group.contains(wrong)+" planningMs="+planTime+" totalCastMs="+castTime);
        boolean ok=group.size()==59 && group.containsAll(dogs) && !group.contains(wrong) && err==null
                && plan!=null && new HashSet<>(plan).size()==59 && arrived==48;
        owners.forEach(Stress200Tests::remove);
        remove(outsider);
        h.assertTrue(ok,"large pack lost a seat or a dog");
        h.succeed();
    }

    @GameTest(template="arena",batch="stressSafety")
    public static void harmfulPlant(GameTestHelper h){
        clearArena(h);
        var p=new BlockPos(8,0,8);
        h.setBlock(p.below(),Blocks.DIRT);
        h.setBlock(p,Blocks.WITHER_ROSE);
        var target=h.absolutePos(p);
        var land=FairyExplorer.safeLanding(h.getLevel(),target,0);
        boolean rose=h.getLevel().getBlockState(target).is(Blocks.WITHER_ROSE);
        log("landing witherRosePresent="+rose+" choseRose="+target.equals(land));
        h.assertTrue(rose && land != null && target.distSqr(land) >= 4,"ring accepted a wither rose as safe");
        h.succeed();
    }

    @GameTest(template="arena",batch="stressTravel")
    public static void passengerDestination(GameTestHelper h){
        clearArena(h);
        var p=player(h,8,0,8);
        var dog=h.spawn(EntityType.WOLF,new BlockPos(6,0,8)); dog.tame(p);
        var land=h.absolutePos(new BlockPos(8,0,8));
        var list=List.<Entity>of(dog);
        var seat=FairyExplorer.seats(p.serverLevel(),land,list).getFirst();
        var other=h.spawn(EntityType.COW,new BlockPos(3,0,3));
        other.moveTo(seat.getX()+.5,seat.getY(),seat.getZ()+.5);
        var retry=FairyExplorer.seats(p.serverLevel(),land,list).getFirst();
        log("landing occupiedByCow reused="+seat.equals(retry));
        h.assertTrue(!seat.equals(retry),"passenger shares space with a cow");
        done(h,p);
    }

    @GameTest(template="arena",batch="stressJournal",timeoutTicks=300)
    public static void sixtyFourJournals(GameTestHelper h){
        clearArena(h);
        var p=player(h,8,0,8);
        var d=FairyData.DEFAULT;
        for(int i=0;i<64;i++) {
            String name="F"+i+"✨".repeat(28);
            var q=FairyProfile.create(p.getRandom()).withName(name).withExtra("pet_name","Pup "+i)
                .withExtra("diary",String.join("\n",Collections.nCopies(60,"100|beloved|"+name)))
                .withExtra("milestone","365").withTimer("duet",123456789L)
                .withFinds(List.of(new ItemStack(Items.DIAMOND,3))).withAway("fetch",42);
            for(String hero:List.of("spud","star","knight")) for(String end:List.of("00","01","10","11"))
                q=Playtime.archive(q,hero+end);
            d=d.withNewFairy(q);
        }
        var ops=p.registryAccess().createSerializationContext(NbtOps.INSTANCE);
        var original=d;
        long t=System.nanoTime();
        int bytes=0;
        for(int round=0;round<10;round++){
            var tag=FairyData.CODEC.encodeStart(ops,d).getOrThrow();
            bytes=tag.sizeInBytes();
            d=FairyData.CODEC.parse(ops,tag).getOrThrow();
        }
        double reload=ms(t);
        p.setData(FAIRY_DATA,d);
        int largest=0;
        t=System.nanoTime();
        for(int i=0;i<64;i++){
            var q=d.roster().get(i);
            var orig=original.roster().get(i);
            h.assertTrue(orig.id().equals(q.id()) && orig.extra().equals(q.extra()) && q.timer("duet")==123456789L
                && q.finds().getFirst().getCount()==3 && q.awayTicks()==42,"persistence at "+i);
            var book=JournalPayload.snapshot(p,q);
            var buf=new FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
            try {
                JournalPayload.CODEC.encode(buf,book);
                largest=Math.max(largest,buf.readableBytes());
                h.assertTrue(book.equals(JournalPayload.CODEC.decode(buf)) && book.tales().size()==12 && book.letters().size()==5
                        && book.entries().size()==60 && book.friends().toString().contains("Pup "+i),"journal "+i);
            } finally {buf.release();}
        }
        log("roster=64 nbtRounds=10 nbtEstimatedBytes="+bytes+" codecMs="+reload+" journal64Ms="+ms(t)+" maxWire="+largest);
        done(h,p);
    }

    @GameTest(template="arena",batch="stressClock")
    public static void simultaneousInvites(GameTestHelper h){
        clearArena(h);
        var players=new ArrayList<ServerPlayer>();
        for(int i=0;i<24;i++) players.add(player(h,3+i%10,0,3+i/10));
        int n=0;
        for(var p:players) if(AdventureClock.eligible(p,"baby")){
            AdventureClock.reserve(p,"baby");
            n++;
        }
        var last=players.getLast();
        var first=players.getFirst();
        int range=Config.STORY_RANGE.get();
        last.moveTo(first.getX()+range,first.getY(),first.getZ());
        boolean boundary=AdventureClock.eligible(last,"baby");
        last.moveTo(first.getX()+range+1,first.getY(),first.getZ());
        boolean outside=AdventureClock.eligible(last,"baby");
        log("reservations=24 accepted="+n+" eligibleAtEdge="+boundary+" eligibleOutside="+outside);
        players.forEach(Stress200Tests::remove);
        h.assertTrue(n==1 && !boundary && outside,"reservation radius");
        h.succeed();
    }

    @GameTest(template="arena",batch="stressSwarm",timeoutTicks=250)
    public static void twelveSwarms(GameTestHelper h){
        clearArena(h);
        var group=new ArrayList<ServerPlayer>();
        var bodies=new ArrayList<WildFairyEntity>();
        var enemy=h.spawn(EntityType.HUSK,new BlockPos(5,0,6));
        for(int i=0;i<12;i++){
            var p=player(h,3+i,0,8);
            teach(p,FairyTree.Branch.COMBAT,5);
            summon(p);group.add(p);
        }
        long t=System.nanoTime();
        int first=0,repeats=0;
        for(var p:group) {
            if(FairySwarm.request(p)) first++;
            for(int i=0;i<10;i++) if(FairySwarm.request(p)) repeats++;
            bodies.addAll(FairySwarm.bodies(p));
        }
        double create=ms(t);
        t=System.nanoTime();
        for(int i=0;i<20;i++) for(var p:group) FairySwarm.tick(p);
        double work=ms(t);
        for(var p:group) {
            FairySwarm.forget(p);
            if(FairySwarm.request(p)) repeats++;
        }
        long live=bodies.stream().filter(Entity::isAlive).count();
        log("swarm accepted="+first+" repeats="+repeats+" bodies="+bodies.size()+" leaked="+live+" startAndRepeatMs="+create+" 240stepMs="+work);
        group.forEach(Stress200Tests::remove);
        h.assertTrue(first==12 && repeats==0 && bodies.size()==144 && live==0,"swarm accounting");
        h.succeed();
    }
}
