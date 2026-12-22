package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.Config;
import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.FairyProfile;
import cubicdreams.fairycompanion.data.FairyTree;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static cubicdreams.fairycompanion.gametest.FairyGameTests.*;

@GameTestHolder(FairyCompanion.MODID)
@PrefixGameTestTemplate(false)
public class SkillTests {
    @GameTest(template="arena",timeoutTicks=60,batch="groupTravel")
    public static void ringMovesBothOwnersAndAllFourDogs(GameTestHelper h) {
        clearArena(h);
        var p=player(h,1,0,1);
        var friend=player(h,13,0,1);
        friend.setShiftKeyDown(true);
        teach(p,FairyTree.Branch.EXPLORER,3);
        summon(p);
        var landing=h.absolutePos(new BlockPos(8,0,14));
        p.setData(FairyCompanion.FAIRY_DATA,p.getData(FairyCompanion.FAIRY_DATA)
                .withMark("glade",net.minecraft.core.GlobalPos.of(h.getLevel().dimension(),landing)));
        var dogs=new java.util.ArrayList<net.minecraft.world.entity.animal.Wolf>();
        for (int i=0;i<4;i++) {
            var dog=h.spawn(EntityType.WOLF,new BlockPos(2+4*i,0,4));
            dog.tame(i<2?friend:p);
            dogs.add(dog);
        }
        var sitting=h.spawn(EntityType.WOLF,new BlockPos(8,0,4));
        sitting.tame(friend);
        sitting.setOrderedToSit(true);
        var party=FairyExplorer.ringCompanions(p);
        h.assertTrue(party.containsAll(dogs) && party.contains(friend) && !party.contains(sitting),"four followers and a friend");
        boolean seated=Config.RING_SITTING.get();
        try {
            Config.RING_SITTING.set(true);
            h.assertTrue(FairyExplorer.ringCompanions(p).contains(sitting),"opt in to seated pets");
        } finally { Config.RING_SITTING.set(seated); }
        // FakePlayer ignores the connection teleport. Assert both player seats and actual movement of every real wolf.
        var plan=FairyExplorer.seats(h.getLevel(),landing,party);
        h.assertTrue(plan!=null && plan.size()==5 && new java.util.HashSet<>(plan).size()==5 && !plan.contains(landing),"six distinct seats");
        var error=FairyExplorer.ring(p,"place:mark:glade");
        h.assertTrue(error==null,"trip should succeed: "+(error==null?"":error.getString()));
        var spots=new java.util.HashSet<BlockPos>();
        spots.add(landing);
        spots.add(plan.get(party.indexOf(friend)));
        for (var e:dogs) {
            h.assertTrue(e.blockPosition().distSqr(landing)<=36 && spots.add(e.blockPosition()),"distinct wolf landing "+e.blockPosition()+" toward "+landing);
        }
        h.assertTrue(spots.size()==6 && sitting.blockPosition().distSqr(landing)>36,"no lost or unwanted passengers");
        h.getLevel().removePlayerImmediately(friend,Entity.RemovalReason.DISCARDED);
        done(h,p);
    }

    @GameTest(template="arena",timeoutTicks=60,batch="groupTravel")
    public static void petsFollowTheirOwnTravelersOnly(GameTestHelper h) {
        clearArena(h);
        var p=player(h,1,0,8);
        var friend=player(h,15,0,8);
        var dog=h.spawn(EntityType.WOLF,new BlockPos(14,0,8));
        dog.tame(friend);
        h.assertFalse(FairyExplorer.ringCompanions(p).contains(dog),"standing owner stays");
        friend.setShiftKeyDown(true);
        var here=friend.position();
        dog.moveTo(here.x+28,here.y,here.z);
        h.assertTrue(FairyExplorer.ringCompanions(p).contains(dog),"pet around guest, outside caster radius");
        dog.moveTo(here.x+33,here.y,here.z);
        h.assertFalse(FairyExplorer.ringCompanions(p).contains(dog),"outside guest radius");
        dog.discard();
        h.getLevel().removePlayerImmediately(friend,Entity.RemovalReason.DISCARDED);
        done(h,p);
    }

    @GameTest(template="arena",timeoutTicks=50)
    public static void fetchGamblesAnyMaterialAndProtectsSpecialStacks(GameTestHelper h) {
        var p=player(h,8,0,8);
        teach(p,FairyTree.Branch.EXPLORER,5);
        summon(p);
        var id=fairy(p).id();
        var held=new ItemStack(Items.GOLD_INGOT,3);
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,held);
        held.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,net.minecraft.network.chat.Component.literal("Heirloom"));
        h.assertTrue(FairyTrips.start(p,id,"fetch")!=null && held.getCount()==3 && !fairy(p).isAway(),"modified sample untouched");
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,new ItemStack(Items.GOLD_INGOT,3));
        h.assertTrue(FairyTrips.start(p,id,"fetch")==null && p.getMainHandItem().getCount()==2,"borrow one ingot");
        int roll=Integer.parseInt(fairy(p).extra("trip_roll"));
        var finds=fairy(p).finds();
        h.assertTrue(roll==0 ? finds.isEmpty() : finds.size()==1 && finds.getFirst().is(Items.GOLD_INGOT) && finds.getFirst().getCount()==roll,
                "she carries what she rolled: "+roll+" "+finds);
        for (var item:java.util.List.of(Items.IRON_NUGGET,Items.REDSTONE,Items.DIAMOND,Items.RAW_COPPER,Items.QUARTZ,Items.ANCIENT_DEBRIS,Items.BLAZE_ROD,Items.NETHERITE_INGOT))
            h.assertTrue(FairyTrips.fetchable(h.getLevel(),p.blockPosition(),new ItemStack(item)),"any material, from any dimension: "+item);
        for (var item:java.util.List.of(Items.NETHER_STAR,Items.DRAGON_EGG,Items.DIAMOND_SWORD,Items.DIAMOND_BLOCK))
            h.assertFalse(FairyTrips.fetchable(h.getLevel(),p.blockPosition(),new ItemStack(item)),"not a plain material: "+item);
        for (String metal:java.util.List.of("allthemodium","vibranium","unobtainium"))
            h.assertTrue(FairyTrips.atmIngot(net.minecraft.resources.ResourceLocation.parse("allthemodium:"+metal+"_ingot")),"ATM path "+metal);
        h.assertFalse(FairyTrips.atmIngot(net.minecraft.resources.ResourceLocation.parse("allthemodium:teleport_pad")),"no equipment");
        for (String metal:java.util.List.of("allthemodium","vibranium","unobtainium")) { // only there in the pack
            var ingot=net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(net.minecraft.resources.ResourceLocation.parse("allthemodium:"+metal+"_ingot"));
            if (ingot.isPresent()) h.assertTrue(FairyTrips.fetchable(h.getLevel(),p.blockPosition(),new ItemStack(ingot.get())),"fetches "+metal);
        }
        int[] seen=new int[5];
        for (int i=0;i<1000;i++) seen[FairyTrips.fetchRoll(p.getRandom())]++;
        for (int n:seen) h.assertTrue(n>120 && n<280,"equal odds: "+java.util.Arrays.toString(seen));
        done(h,p);
    }

    @GameTest(template="arena",timeoutTicks=50)
    public static void everyTreasureTierHasUsefulSupplies(GameTestHelper h) {
        for (int tier=2;tier<=5;tier++) for (int i=0;i<24;i++) {
            var out=FairyTrips.supplies(new java.util.ArrayList<>(),tier,h.getLevel().random);
            h.assertTrue(out.size()==1 && !out.getFirst().isEmpty(),"bare terrain still pays");
            var item=out.getFirst();
            if (tier==5) h.assertTrue(item.is(Items.DIAMOND)||item.is(Items.GOLDEN_APPLE)||item.is(Items.EXPERIENCE_BOTTLE),"top tier");
        }
        h.succeed();
    }

    @GameTest(template="arena",timeoutTicks=60,batch="manualSwarm")
    public static void manualSwarmAtFullHealthSharesCooldown(GameTestHelper h) {
        clearArena(h);
        var p=player(h,8,0,8);
        summon(p);
        h.assertFalse(FairySwarm.request(p),"needs training");
        teach(p,FairyTree.Branch.COMBAT,5);
        h.assertFalse(FairySwarm.request(p),"no wasted cast");
        h.getLevel().getServer().setDifficulty(net.minecraft.world.Difficulty.NORMAL,true);
        var foe=h.spawnWithNoFreeWill(EntityType.ZOMBIE,new BlockPos(7,0,8));
        foe.setTarget(p);
        p.setHealth(p.getMaxHealth());
        h.assertTrue(FairySwarm.request(p) && FairySwarm.active(p),"one threat at full health");
        h.assertTrue(FairySwarm.bodies(p).size()==Config.SWARM_SPIRITS.get(),"only real fighters enter the server world");
        FairySwarm.finish(p);
        FairyManager.befriend(p,0x123456);
        FairyManager.ensure(p);
        h.assertFalse(FairySwarm.request(p),"a newly added fairy cannot skip party cooldown");
        foe.discard();
        done(h,p);
    }

    @GameTest(template="arena",timeoutTicks=50)
    public static void companionAndWardGrowWithTraining(GameTestHelper h) {
        var q=FairyProfile.create(h.getLevel().random).withHappiness(50).addBonusPoints(5);
        var companion=q.learn(FairyTree.Branch.COMPANION);
        var healer=q.learn(FairyTree.Branch.HEALING);
        h.assertTrue(FairyTraining.prankMinutes(companion)>FairyTraining.prankMinutes(healer),"extra Companion training");
        for (int i=3;i<=5;i++) h.assertTrue(FairySpells.wardSeconds(i)<FairySpells.wardSeconds(i-1),"shorter Ward wait");
        h.assertTrue(FairySpells.wardSeconds(2)==90 && Math.round(FairySpells.wardSeconds(5))==63,"Ward defaults");
        h.succeed();
    }

    @GameTest(template="arena",timeoutTicks=50)
    public static void detectDescentBeforeNormalFallThreshold(GameTestHelper h) {
        clearArena(h);
        var p=player(h,8,7,8);
        p.setDeltaMovement(0,-.24,0);
        h.assertTrue(FairyGuard.fallingIntoDrop(p) && p.fallDistance<2,"see an actual drop early");
        h.setBlock(new BlockPos(8,4,8),net.minecraft.world.level.block.Blocks.STONE);
        h.assertFalse(FairyGuard.fallingIntoDrop(p),"plenty of ground");
        h.setBlock(new BlockPos(8,4,8),net.minecraft.world.level.block.Blocks.AIR);
        p.setDeltaMovement(0,.1,0);
        h.assertFalse(FairyGuard.fallingIntoDrop(p),"leave upward jumps alone");
        done(h,p);
    }

    @GameTest(template="arena",timeoutTicks=50)
    public static void explorerRangeGrowsAndRespectsOverrides(GameTestHelper h) {
        var old=Config.FIND_BIOME_RADIUS.get();
        try {
            for (int i=2;i<=5;i++) h.assertTrue(FairyExplorer.biomeRadius(i)==6000+2000*i,"expanded range");
            Config.FIND_BIOME_RADIUS.set(java.util.List.of(10,20,30,40,50));
            h.assertTrue(FairyExplorer.biomeRadius(5)==50,"custom server limits take precedence");
        } finally { Config.FIND_BIOME_RADIUS.set(old); }
        h.succeed();
    }

    @GameTest(template="arena",timeoutTicks=50)
    public static void refillIsOptInAndConservesEveryBlock(GameTestHelper h) {
        var p=player(h,8,0,8);
        teach(p,FairyTree.Branch.COMPANION,4);
        summon(p);
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,new ItemStack(Items.STONE,10));
        var inv=p.getInventory();
        inv.setItem(1,new ItemStack(Items.STONE,23));
        inv.setItem(9,new ItemStack(Items.STONE,60));
        inv.setItem(10,new ItemStack(Items.OAK_LOG,20));
        h.assertTrue(FairyTraining.refill(p,fairy(p))==0,"default off");
        FairyTraining.toggleRefill(p);
        h.assertTrue(FairyTraining.refill(p,fairy(p))==54,"fill to 64");
        h.assertTrue(p.getMainHandItem().getCount()==64 && inv.getItem(1).getCount()==23
                && inv.getItem(9).getCount()==6 && inv.getItem(10).getCount()==20,"matching stacks, other hotbar slots unchanged");
        h.assertTrue(FairyTraining.refill(p,fairy(p))==0,"no overfill");
        done(h,p);
    }

    @GameTest(template="arena",timeoutTicks=50)
    public static void heartsongRescuesALoneInjuredPet(GameTestHelper h) {
        clearArena(h);
        var p=player(h,8,0,8);
        teach(p,FairyTree.Branch.HEALING,5);
        summon(p);
        var wolf=h.spawn(EntityType.WOLF,new BlockPos(9,0,8));
        wolf.tame(p);
        float initial=wolf.getMaxHealth()*.65F;
        wolf.setHealth(initial);
        FairySpells.check(p);
        h.assertTrue(wolf.getHealth()>initial,"tier five answers a single injured dog at 65 percent");
        done(h,p);
    }

    @GameTest(template="arena",timeoutTicks=50)
    public static void sightKeepsNearestMatchesOnly(GameTestHelper h) {
        clearArena(h);
        var c=h.absolutePos(new BlockPos(8,0,8));
        for (int x=1;x<=15;x++) h.setBlock(new BlockPos(x,0,8),net.minecraft.world.level.block.Blocks.EMERALD_ORE);
        var hits=FairyExplorer.blocksNear(h.getLevel(),c,s->s.is(net.minecraft.world.level.block.Blocks.EMERALD_ORE),10,3);
        h.assertTrue(hits.size()==3 && hits.getFirst().equals(c) && hits.getLast().distSqr(c)==1,"nearest three");
        h.assertTrue(FairyExplorer.sightRadius(4)==32 && FairyExplorer.sightRadius(5)==48,"longer Sight");
        h.succeed();
    }

    public static void swarmDemo(ServerPlayer p) {
        p.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
        teach(p,FairyTree.Branch.COMBAT,5);
        summon(p);
        var level=p.serverLevel();
        teach(p,FairyTree.Branch.EXPLORER,5);
        Config.RELIABILITY.set(java.util.List.of(1.0,1.0,1.0,1.0,1.0));
        var spot=p.blockPosition().east(56);
        var dogs=new java.util.ArrayList<net.minecraft.world.entity.animal.Wolf>();
        for (int i=0;i<4;i++) {
            var dog=EntityType.WOLF.create(level);
            dog.moveTo(p.getX()+4+i*7,p.getY(),p.getZ()+3,0,0);
            dog.tame(p);
            level.addFreshEntity(dog);
            dogs.add(dog);
        }
        p.setData(FairyCompanion.FAIRY_DATA,p.getData(FairyCompanion.FAIRY_DATA)
                .withMark("glade",net.minecraft.core.GlobalPos.of(level.dimension(),spot)));
        var ring=FairyExplorer.ring(p,"place:mark:glade");
        System.out.println("TRAVEL error="+(ring==null?"none":ring.getString())+" playerDistance="+p.blockPosition().distSqr(spot)
                +" dogs="+dogs.stream().filter(e->e.blockPosition().distSqr(spot)<36).count());
        var pos=p.position().add(p.getLookAngle().multiply(1,0,1).normalize().scale(7));
        var foe=EntityType.HUSK.create(level);
        foe.setNoAi(true);
        foe.moveTo(pos.x,pos.y,pos.z,0,0);
        level.addFreshEntity(foe);
        foe.setTarget(p);
        System.out.println("SWARM request="+FairySwarm.request(p)+" fighters="+FairySwarm.bodies(p).size());
    }

    @GameTest(template="arena",timeoutTicks=60)
    public static void ringRechecksItsCasterAndNeedsRoom(GameTestHelper h) {
        clearArena(h);
        var p=player(h,8,0,8);
        teach(p,FairyTree.Branch.EXPLORER,5);
        summon(p);
        var f=FairyManager.get(p);
        var l=h.getLevel();
        var goal=h.absolutePos(new BlockPos(6,0,6));
        var label=net.minecraft.network.chat.Component.literal("home");
        var dog=h.spawn(EntityType.WOLF,new BlockPos(7,0,8));
        dog.tame(p);
        h.assertTrue(FairyExplorer.seats(l,goal.above(6),java.util.List.of(dog))==null,"no unsafe fallback");
        long later=p.server.overworld().getGameTime()+800;
        FairyManager.updateLeader(p,q->q.withTimer("ring",later));
        h.assertTrue(FairyExplorer.completeBiomeRing(p,f,l,goal,label)!=null && fairy(p).timer("ring")==later,"cooldown rechecked");
        FairyManager.updateLeader(p,q->q.withTimer("ring",0));
        FairyManager.remove(p);
        h.assertTrue(FairyExplorer.completeBiomeRing(p,f,l,goal,label)!=null && fairy(p).timer("ring")==0,"dismissal cancels trip");
        done(h,p);
    }
}
