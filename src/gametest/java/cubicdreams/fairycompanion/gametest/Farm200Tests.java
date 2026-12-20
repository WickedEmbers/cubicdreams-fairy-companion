package cubicdreams.fairycompanion.gametest;

import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.block.FairyHomeLife;
import cubicdreams.fairycompanion.block.FairyHouseBlockEntity;
import cubicdreams.fairycompanion.data.FairyProfile;
import cubicdreams.fairycompanion.data.FairyTree;
import cubicdreams.fairycompanion.entity.FairyEvents;
import cubicdreams.fairycompanion.entity.FairyManager;
import cubicdreams.fairycompanion.entity.FairyQuests;
import cubicdreams.fairycompanion.entity.WildFairyEntity;
import cubicdreams.fairycompanion.net.HouseMenuPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

import static cubicdreams.fairycompanion.gametest.FairyGameTests.*;

@GameTestHolder(FairyCompanion.MODID)
@PrefixGameTestTemplate(false)
public final class Farm200Tests {
    private static final String ARENA = "arena";
    private static final BlockPos HOUSE = new BlockPos(8, 0, 8), CHEST = new BlockPos(9, 0, 8);

    /** A house with one parked fairy (job given, or her favourite), a chest beside it. @return her id. */
    private static UUID home(GameTestHelper h, ServerPlayer p, FairyHomeLife.Job job, FairyProfile.Trait trait) {
        summon(p);
        FairyManager.befriend(p, 0x8AF0E6);
        var d = p.getData(FairyCompanion.FAIRY_DATA);
        UUID id = d.outIds().size() > 1 ? d.outIds().get(1) : d.roster().get(d.roster().size() - 1).id();
        p.setData(FairyCompanion.FAIRY_DATA, d.withOut(id, false));
        FairyManager.ensure(p);
        FairyManager.updateFairy(p, id, q -> {
            FairyProfile r = q.withTrait(trait);
            return job == null ? r : r.withExtra("job", job.key());
        });
        h.setBlock(HOUSE, cubicdreams.fairycompanion.block.FairyBlocks.FAIRY_HOUSE.get());
        be(h).setOwner(p.getUUID());
        be(h).jobsForTests = true;
        cubicdreams.fairycompanion.entity.FairyHouse.placed(p, h.getLevel(), h.absolutePos(HOUSE));
        h.setBlock(CHEST, Blocks.CHEST);
        return id;
    }

    private static FairyHouseBlockEntity be(GameTestHelper h) { return (FairyHouseBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(HOUSE)); }
    private static ChestBlockEntity chest(GameTestHelper h) { return (ChestBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(CHEST)); }

    private static final BlockPos PLOT = new BlockPos(6,0,8);
    private static void plant(GameTestHelper h, CropBlock crop, int moisture) {
        h.setBlock(PLOT.below(), Blocks.FARMLAND.defaultBlockState().setValue(net.minecraft.world.level.block.FarmBlock.MOISTURE,moisture));
        h.setBlock(PLOT, crop.getStateForAge(crop.getMaxAge()));
    }

    // Neither soil moisture nor a second fairy should cause an empty plot.
    private static void field(GameTestHelper h, net.minecraft.world.level.block.Block kind, boolean house) {
        clearArena(h);
        CropBlock crop=(CropBlock)kind;
        var p=player(h, 8,0,6);
        if(house) home(h,p,FairyHomeLife.Job.FARMER,FairyProfile.Trait.SHY);
        else {
            teach(p,FairyTree.Branch.COMPANION,3);
            summon(p);
            FairyManager.befriend(p,0xFA90F1);
            FairyManager.ensure(p);
        }
        h.runAfterDelay(3,()->{
            var level=h.getLevel();
            var pos=h.absolutePos(PLOT);
            var f=FairyManager.get(p);
            if(house) be(h).refresh(level);
            int n=house?128:256;
            int[] holes={0,0};
            int young=0,ripe=0,other=0;
            int calls=0;
            for(int i=0;i<n;i++) {
                int m=i%2;
                plant(h,crop,m*7);
                if(house) {
                    chest(h).clearContent();
                    be(h).chore(level);
                } else {
                    f.harvest(pos);
                    calls++;
                    for(var g:FairyManager.all(p)) if(g!=f) {g.harvest(pos);calls++;}
                }
                var s=level.getBlockState(pos);
                if(s.isAir()) holes[m]++;
                else if(s.is(crop) && crop.getAge(s)==0) young++;
                else if(s.is(crop) && crop.isMaxAge(s)) ripe++;
                else other++;
                if(i%16==15) for(var e:level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,new AABB(pos).inflate(2))) e.discard();
            }
            System.out.println("FC-QA farm route="+(house?"Home":"companion")+" kind="+crop+" plots="+n+" companionCalls="+calls+
                " age0="+young+" mature="+ripe+" dryHoles="+holes[0]+" wetHoles="+holes[1]+" other="+other);
            h.assertTrue(holes[0]+holes[1]+other==0,"harvest left holes or changed crop type");
            h.assertTrue(young==n || (kind==Blocks.BEETROOTS && young+ripe==n),"did not harvest or preserve");
            done(h,p);
        });
    }
    @GameTest(template=ARENA,batch="qaFields") public static void travellingWheat(GameTestHelper h){field(h,Blocks.WHEAT,false);}
    @GameTest(template=ARENA,batch="qaFields") public static void travellingBeets(GameTestHelper h){field(h,Blocks.BEETROOTS,false);}
    @GameTest(template=ARENA,batch="qaFields") public static void travellingPotato(GameTestHelper h){field(h,Blocks.POTATOES,false);}
    @GameTest(template=ARENA,batch="qaFields") public static void travellingCarrot(GameTestHelper h){field(h,Blocks.CARROTS,false);}
    @GameTest(template=ARENA,batch="qaFarmers") public static void residentWheat(GameTestHelper h){field(h,Blocks.WHEAT,true);}
    @GameTest(template=ARENA,batch="qaFarmers") public static void residentBeets(GameTestHelper h){field(h,Blocks.BEETROOTS,true);}
    @GameTest(template=ARENA,batch="qaFarmers") public static void residentPotato(GameTestHelper h){field(h,Blocks.POTATOES,true);}
    @GameTest(template=ARENA,batch="qaFarmers") public static void residentCarrot(GameTestHelper h){field(h,Blocks.CARROTS,true);}

    @GameTest(template=ARENA,batch="qaFarmAI",timeoutTicks=300)
    public static void farmHelpWithSpareSeed(GameTestHelper h){
        clearArena(h);
        var p=player(h,8,0,8);
        teach(p,FairyTree.Branch.COMPANION,3);
        summon(p);
        p.getInventory().setItem(13,new ItemStack(Items.BEETROOT_SEEDS,32));
        plant(h,(CropBlock)Blocks.BEETROOTS,7);
        keepTraining(h,p);
        var second=PLOT.west(2);
        h.setBlock(second.below(),Blocks.FARMLAND);
        h.setBlock(second,((CropBlock)Blocks.WHEAT).getStateForAge(7));
        h.runAfterDelay(180,()->{
            var later=h.getBlockState(PLOT);
            int spare=p.getInventory().countItem(Items.BEETROOT_SEEDS);
            var wheat=h.getBlockState(second);
            System.out.println("FC-QA farm AI after180="+later+" spareSeeds="+spare+" secondPlot="+wheat);
            h.assertTrue(later.is(Blocks.BEETROOTS) && spare==32,"lost the crop or spent player seeds");
            h.assertTrue(wheat.is(Blocks.WHEAT) && wheat.getValue(CropBlock.AGE)<7,"second plot never harvested");
            done(h,p);
        });
    }
    // Vanilla checks crop survival on a neighbour update. Compare a lit and an unlit plot.
    static void shadow(GameTestHelper h, boolean keepLight) {
        clearArena(h);
        var p=player(h,13,0,8);
        summon(p);
        var f=FairyManager.get(p);
        f.setLightOn(false);
        var level=h.getLevel();
        var target=h.absolutePos(PLOT);
        var lamp=PLOT.above(2);
        for(int x=-2;x<=2;x++) for(int z=-2;z<=2;z++) for(int y=0;y<=3;y++) {
            if(Math.abs(x)==2 || Math.abs(z)==2 || y==3) h.setBlock(PLOT.offset(x,y,z),Blocks.STONE);
        }
        h.setBlock(lamp,Blocks.GLOWSTONE);
        // Lighting is asynchronous. Wait for the lamp and the roof, then for any darkening.
        int[] plantedAt = {-1};
        h.onEachTick(()->{
            int light=level.getRawBrightness(target,0);
            if(plantedAt[0]<0){
                if(light!=13 || level.getBrightness(net.minecraft.world.level.LightLayer.SKY,target)>0) return;
                plant(h,(CropBlock)Blocks.WHEAT,7);
                h.assertTrue(f.harvest(target),"lit wheat could not be harvested");
                var first=h.getBlockState(PLOT);
                h.assertTrue(first.is(Blocks.WHEAT) && first.getValue(CropBlock.AGE)==0,"missing initial replant");
                plantedAt[0]=(int)h.getTick();
                if(!keepLight)h.setBlock(lamp,Blocks.AIR);
                return;
            }
            if(h.getTick()<plantedAt[0]+10 || light!=(keepLight?13:0)) return;
            var before=h.getBlockState(PLOT);
            h.assertTrue(before.is(Blocks.WHEAT),"lost crop before neighbour update");
            h.setBlock(PLOT.east(),Blocks.STONE);
            var result=h.getBlockState(PLOT);
            System.out.println("FC-QA light initial=13 after="+light+" beforeUpdate="+before+" afterUpdate="+result+" farmland="+h.getBlockState(PLOT.below()).is(Blocks.FARMLAND));
            h.assertTrue(result.is(Blocks.WHEAT)==keepLight,"light control");
            done(h,p);
        });
    }
    @GameTest(template=ARENA,batch="qaShadow",timeoutTicks=240) public static void lampStays(GameTestHelper h){shadow(h,true);}
    @GameTest(template=ARENA,batch="qaShadow",timeoutTicks=240) public static void lampLeaves(GameTestHelper h){shadow(h,false);}
}
