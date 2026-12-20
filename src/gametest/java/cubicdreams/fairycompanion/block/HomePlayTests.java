package cubicdreams.fairycompanion.block;

import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.entity.FairyManager;
import cubicdreams.fairycompanion.entity.FairyHouse;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static cubicdreams.fairycompanion.gametest.FairyGameTests.*;

@GameTestHolder(FairyCompanion.MODID)
@PrefixGameTestTemplate(false)
public class HomePlayTests {
    @GameTest(template="arena")
    public static void quietScenesStayLocal(GameTestHelper h) {
        h.assertTrue(HomePlay.choose(true,true,false,false,0)==HomePlay.Scene.SPAR,"rivals");
        h.assertTrue(HomePlay.choose(true,false,false,false,0)==HomePlay.Scene.CHASE,"friends");
        h.assertTrue(HomePlay.choose(false,false,false,false,0)==HomePlay.Scene.FIREFLY,"solo");
        for (var scene:HomePlay.Scene.values())
            for (int t=0;t<7;t++) for (int i=0;i<2;i++)
                h.assertTrue(HomePlay.point(scene,Vec3.ZERO,t,i).length()<3,"small scene");
        h.succeed();
    }

    @GameTest(template="arena")
    public static void singBesideSleepingDogWithoutMovingIt(GameTestHelper h) {
        clearArena(h);
        var p=player(h,5,0,6);
        summon(p);
        FairyManager.befriend(p,0xAABBCC);
        var d=p.getData(FairyCompanion.FAIRY_DATA);
        p.setData(FairyCompanion.FAIRY_DATA,d.withOut(d.roster().get(1).id(),false));
        FairyManager.ensure(p);
        var at=new BlockPos(8,0,8);
        h.setBlock(at,FairyBlocks.FAIRY_HOUSE.get());
        var house=(FairyHouseBlockEntity)h.getLevel().getBlockEntity(h.absolutePos(at));
        house.setOwner(p.getUUID());
        FairyHouse.placed(p,h.getLevel(),h.absolutePos(at));
        house.refresh(h.getLevel());
        var dog=h.spawn(EntityType.WOLF,at.east());
        dog.tame(p);
        dog.setInSittingPose(true);
        var here=dog.position();
        h.assertTrue(house.performPlay(h.getLevel(),0,0)==HomePlay.Scene.LULLABY,"choose lullaby");
        h.assertTrue(dog.position().equals(here) && dog.isInSittingPose(),"pet remains in place");
        p.moveTo(here.x+40,here.y,here.z);
        h.assertTrue(house.performPlay(h.getLevel(),1,0)==null,"owner away");
        done(h,p);
    }
}
