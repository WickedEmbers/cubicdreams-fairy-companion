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

import static cubicdreams.fairycompanion.entity.Stress200Tests.*;
import static cubicdreams.fairycompanion.data.FairyTree.Branch.*;
import net.minecraft.world.effect.MobEffects;

@GameTestHolder(FairyCompanion.MODID)
@PrefixGameTestTemplate(false)
public class Edge200Tests {
    @GameTest(template="arena",batch="qaHealthSwitch")
    public static void serverHealOff(GameTestHelper h) {
        var p=DuetTests.pair(h,HEALING,HEALING,false);
        var dog=h.spawn(EntityType.WOLF,new BlockPos(7,0,8));
        dog.tame(p);
        dog.setHealth(3);
        p.setHealth(4);
        var saved=Config.HEAL.get();
        try {
            Config.HEAL.set(false);
            FairyDuets.rescue(p);
        } finally {Config.HEAL.set(saved);}
        boolean regen=p.hasEffect(MobEffects.REGENERATION);
        log("spells.heal=false regen="+regen+" wolfBefore=3 wolfAfter="+dog.getHealth());
        remove(p);
        h.assertTrue(!regen && dog.getHealth()==3,"healing despite server disabled");
        h.succeed();
    }

    @GameTest(template="arena",batch="qaReturn")
    public static void ringStopInconsistency(GameTestHelper h) {
        clearArena(h);
        var p=player(h,2,0,2);
        teach(p,EXPLORER,5);
        summon(p);
        var f=FairyManager.get(p);
        var end=h.absolutePos(new BlockPos(12,0,12));
        p.setData(FAIRY_DATA,p.getData(FAIRY_DATA).withMark("return",GlobalPos.of(p.level().dimension(),end)));
        f.stop(p);
        long before=fairy(p).timer("ring");
        var delayed=FairyExplorer.completeBiomeRing(p,f,p.serverLevel(),end,Component.literal("d"));
        var direct=FairyExplorer.ring(p,"place:mark:return");
        h.assertTrue(delayed!=null && direct!=null && before==fairy(p).timer("ring"),"Stop must pause both paths");
        log("stopped="+f.isStopped()+" delayedRingRejected="+(delayed!=null)+" directRingRejected="+(direct!=null)
                +" cooldown="+(fairy(p).timer("ring")-AdventureClock.now(p)));
        remove(p);
        h.succeed();
    }

    @GameTest(template="arena",batch="qaMaterial")
    public static void randomizedRefills(GameTestHelper h){
        clearArena(h);
        var p=player(h,8,0,8);
        teach(p,COMPANION,4);
        summon(p);
        FairyTraining.toggleRefill(p);
        var r=new Random(200);
        var inv=p.getInventory();
        int changes=0;
        for(int i=0;i<2000;i++){
            int size=r.nextInt(65);
            inv.setItem(0,new ItemStack(Items.STONE,size));
            inv.setItem(1,new ItemStack(Items.STONE,17));
            inv.setItem(40,new ItemStack(Items.STONE,19));
            var named=new ItemStack(Items.STONE,27);
            named.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,Component.literal("A"));
            inv.setItem(9,named);
            int spare=0;
            for(int j=10;j<36;j++) {
                boolean match=r.nextInt(9)==0;
                int n=1+r.nextInt(64);
                if(match) spare+=n;
                inv.setItem(j,new ItemStack(match ? Items.STONE : Items.DIRT,n));
            }
            int total=inv.countItem(Items.STONE);
            int moved=FairyTraining.refill(p,fairy(p));
            if(moved>0)changes++;
            int expected=size>0 && size<=16 ? Math.min(64-size,spare) : 0;
            h.assertTrue(moved==expected && inv.getItem(0).getCount()==size+expected && inv.countItem(Items.STONE)==total
                    && inv.getItem(9).getCount()==27 && inv.getItem(1).getCount()==17 && inv.getItem(40).getCount()==19,"refill case "+i);
        }
        log("refills cases=2000 movedIn="+changes+" conservation=true");
        done(h,p);
    }

    @GameTest(template="arena",batch="qaSafety")
    public static void refuseWhenNoRoom(GameTestHelper h){
        clearArena(h);
        var p=player(h,1,0,1);
        teach(p,EXPLORER,5);
        summon(p);
        var dog=h.spawn(EntityType.WOLF,new BlockPos(2,0,2));dog.tame(p);
        var dest=h.absolutePos(new BlockPos(8,0,8));
        for(int x=0;x<=16;x++) for(int z=0;z<=16;z++)
            if(x!=8 || z!=8) h.setBlock(new BlockPos(x,0,z),Blocks.MAGMA_BLOCK);
        p.setData(FAIRY_DATA,p.getData(FAIRY_DATA).withMark("island",GlobalPos.of(p.level().dimension(),dest)));
        var here=dog.position();
        var old=fairy(p).timer("ring");
        var err=FairyExplorer.ring(p,"place:mark:island");
        log("island refused="+(err!=null)+" dogStayed="+dog.position().equals(here)+" noCooldown="+(fairy(p).timer("ring")==old));
        h.assertTrue(err!=null && dog.position().equals(here) && fairy(p).timer("ring")==old,"safe refusal");
        done(h,p);
    }

    @GameTest(template="arena",batch="qaParallelSearch",timeoutTicks=500)
    public static void manySearches(GameTestHelper h){
        clearArena(h);
        var ps=new ArrayList<ServerPlayer>();
        var target=ResourceLocation.withDefaultNamespace("the_end");
        int[] finished={0};
        for(int i=0;i<12;i++) {
            var p=player(h,2+i,0,8);
            summon(p);ps.add(p);
            h.assertTrue(FairyExplorer.searchBiome(p,FairyManager.get(p),target,16000,b->finished[0]++),"start");
            h.assertFalse(FairyExplorer.searchBiome(p,FairyManager.get(p),target,16000,b->{}),"double start");
        }
        for(int i=0;i<4;i++) FairyExplorer.forget(ps.get(i).getUUID());
        long t=System.nanoTime();
        int steps=0;
        while(finished[0]<8 && steps<18000){
            for(var p:ps)FairyExplorer.tickSearch(p);
            steps++;
        }
        log("search radius=16000 start=12 cancelled=4 completed="+finished[0]+" budgetSteps="+steps+" projectedGameSeconds="+(steps/20d)+" flatCpuWallMs="+ms(t));
        boolean clean=ps.stream().noneMatch(FairyExplorer::searching);
        ps.forEach(Stress200Tests::remove);
        h.assertTrue(finished[0]==8 && clean,"all callbacks once");
        h.succeed();
    }

    @GameTest(template="arena",batch="qaHeight")
    public static void altitude(GameTestHelper h){
        var p=player(h,2,0,2);
        summon(p);
        var full=p.serverLevel();
        var key=full.getBiome(p.blockPosition()).unwrapKey().get().location();
        var atGround=FairyExplorer.searchNow(p,key,16000);
        p.moveTo(p.getX(),full.getMaxBuildHeight()+40,p.getZ());
        long t=System.nanoTime();
        var high=FairyExplorer.searchNow(p,key,16000);
        p.moveTo(p.getX(),full.getMinBuildHeight()-40,p.getZ());
        h.assertTrue(FairyExplorer.searchNow(p,key,16000)!=null,"same biome from below the world");
        log("altitude target="+key+" ground="+(atGround!=null)+" above="+(high!=null)+" ms="+ms(t));
        remove(p);
        h.assertTrue(atGround!=null && high!=null,"same biome directly below");
        h.succeed();
    }
}
