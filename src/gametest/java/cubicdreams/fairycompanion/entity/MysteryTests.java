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
public class MysteryTests {
    static Adventure make(ServerPlayer p,String kind) {
        return new Adventure(p,Adventure.Source.QUEST,kind,FairyManager.get(p),fairy(p).id());
    }

    @GameTest(template="arena")
    public static void letterReturnsAndFlowerStays(GameTestHelper h) {
        clearArena(h);
        var p=player(h,4,0,4);
        summon(p);
        var a=make(p,"post");
        a.origin=p.blockPosition();
        a.at=a.origin.east(10);
        a.guided=true;
        a.accepted=true;
        a.expires=AdventureClock.now(p)+1200;
        Adventures.live.put(p.getUUID(),a);
        p.moveTo(a.at.getX()+.5,a.at.getY(),a.at.getZ()+.5);
        Storybook.tick(p,a);
        h.assertTrue(a.stage==1,"read letter");
        p.setShiftKeyDown(true);
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,new net.minecraft.world.item.ItemStack(Items.POPPY));
        Storybook.tick(p,a);
        h.assertTrue(a.at.equals(a.origin) && a.stage==2 && p.getMainHandItem().is(Items.POPPY),"return with flower");
        p.moveTo(a.at.getX()+.5,a.at.getY(),a.at.getZ()+.5);
        Storybook.tick(p,a);
        h.assertTrue(!Adventures.live.containsKey(p.getUUID()) && fairy(p).extra("diary").contains("post.garden"),"record chosen ending");
        done(h,p);
    }

    @GameTest(template="arena")
    public static void followCompassInOrder(GameTestHelper h) {
        clearArena(h);
        var p=player(h,8,0,8);
        summon(p);
        var a=make(p,"compass");
        p.setXRot(90);
        LittleMysteries.tick(p,a,false);
        h.assertTrue(a.stage==0,"out of order");
        p.setXRot(-90);
        LittleMysteries.tick(p,a,false);
        p.setXRot(90);
        LittleMysteries.tick(p,a,false);
        p.setXRot(0);
        p.setYRot(90);
        h.assertTrue(LittleMysteries.tick(p,a,false) && LittleMysteries.ending(a).equals("compass.west"),"west");
        done(h,p);
    }

    @GameTest(template="arena")
    public static void portraitNeedsSteadyAttention(GameTestHelper h) {
        clearArena(h);
        var p=player(h,8,0,4);
        summon(p);
        var cow=h.spawn(EntityType.COW,new BlockPos(8,0,8));
        var a=make(p,"portrait");
        p.setShiftKeyDown(true);
        p.setYRot(0);
        p.setXRot(12);
        LittleMysteries.tick(p,a,false);
        h.assertTrue(a.progress==1,"looking at cow");
        p.setShiftKeyDown(false);
        LittleMysteries.tick(p,a,false);
        h.assertTrue(a.progress==0,"reset");
        p.setShiftKeyDown(true);
        for(int i=1;i<=3;i++) h.assertTrue(LittleMysteries.tick(p,a,false)==(i==3),"three counts");
        h.assertTrue(cow.isAlive() && cow.getHealth()==cow.getMaxHealth(),"no harm");
        done(h,p);
    }
}
