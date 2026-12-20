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
public class Interactions200Tests {
    static void pending(ServerPlayer p) {
        FairyManager.updateLeader(p,q->q.withFinds(List.of(new ItemStack(Items.GOLD_INGOT,3))));
        FairyTrips.tickSecond(p);
    }
    static void tidy(GameTestHelper h, boolean reward) {
        clearArena(h);
        var p=player(h,8,0,8);
        teach(p,COMPANION,4);
        summon(p);
        var f=FairyManager.get(p);
        if(reward) pending(p);
        var chest=new BlockPos(11,0,11);
        h.setBlock(chest, Blocks.CHEST);
        var be=(net.minecraft.world.level.block.entity.ChestBlockEntity) h.getBlockEntity(chest);
        be.setItem(0,new ItemStack(Items.DIAMOND,1));
        var pos=h.absoluteVec(new net.minecraft.world.phys.Vec3(9.5,0.2,10.5));
        var it=new ItemEntity(p.level(),pos.x,pos.y,pos.z,new ItemStack(Items.DIAMOND,17));
        it.setThrower(p);
        it.setPickUpDelay(32767);
        h.getLevel().addFreshEntity(it);
        h.onEachTick(()->{
            if(h.getTick()%10==0 && p.isAlive() && !p.isRemoved()) FairyTraining.check(p);
            if (!f.getCarried().is(Items.DIAMOND)) return;
            p.interactOn(f,net.minecraft.world.InteractionHand.MAIN_HAND);
            int held=f.getCarried().is(Items.DIAMOND)?f.getCarried().getCount():0;
            int sum=held+p.getInventory().countItem(Items.DIAMOND)+be.getItem(0).getCount()-1+
                p.serverLevel().getEntitiesOfClass(ItemEntity.class,p.getBoundingBox().inflate(8),
                e->e.isAlive() && e.getItem().is(Items.DIAMOND)).stream().mapToInt(e->e.getItem().getCount()).sum();
            int gold=p.getInventory().countItem(Items.GOLD_INGOT);
            log("tidy pending="+reward+" gold="+gold+" diamondsAfterClick="+sum+" held="+held+" originalRemoved="+it.isRemoved());
            remove(p);
            h.assertTrue(sum==17 && gold==(reward?3:0),"Tidy cargo or reward missing");
            h.succeed();
        });
    }
    @GameTest(template="arena",batch="qaInteractions",timeoutTicks=400)
    public static void tidyPending(GameTestHelper h){tidy(h,true);}
    @GameTest(template="arena",batch="qaInteractions",timeoutTicks=400)
    public static void tidyControl(GameTestHelper h){tidy(h,false);}
    static void interrupt(GameTestHelper h,boolean fight) {
        clearArena(h);
        var p=player(h,8,0,8);
        teach(p,COMBAT,1);
        summon(p);
        var f=FairyManager.get(p);
        pending(p);
        if(fight) f.engage(h.spawn(EntityType.HUSK,new BlockPos(9,0,8)));
        else f.stopFetching();
        boolean gave=FairyTrips.giveFinds(p,f);
        int total=p.getInventory().countItem(Items.GOLD_INGOT)+loose(p,Items.GOLD_INGOT);
        log("interrupt="+(fight?"engage":"stopFetching")+" total="+total+" expected=3");
        remove(p);
        h.assertTrue(gave && total==3,"reward count changed");
        h.succeed();
    }
    @GameTest(template="arena",batch="qaInteractions")
    public static void fightPreview(GameTestHelper h){interrupt(h,true);}
    @GameTest(template="arena",batch="qaInteractions")
    public static void stopFetchingPreview(GameTestHelper h){interrupt(h,false);}
}
