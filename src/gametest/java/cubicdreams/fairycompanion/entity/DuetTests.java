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
public class DuetTests {
    static ServerPlayer pair(GameTestHelper h, Branch a, Branch b, boolean rivals) {
        clearArena(h);
        var p = player(h,8,0,8);
        teach(p,a,3);
        summon(p);
        var trait = rivals ? FairyProfile.Trait.BOLD : FairyProfile.Trait.SHY;
        FairyManager.updateLeader(p,q -> q.withTrait(trait));
        FairyManager.befriend(p,0xAA2299,"",trait);
        var partner = p.getData(FairyCompanion.FAIRY_DATA).roster().get(1);
        FairyManager.updateFairy(p,partner.id(),q -> {
            for (int i=0;i<3;i++) q=q.addBonusPoints(1).learn(b);
            return q;
        });
        var d = p.getData(FairyCompanion.FAIRY_DATA);
        FairyPals.form(p,d.roster().get(0),d.roster().get(1));
        return p;
    }

    @GameTest(template="arena")
    public static void sanctuaryHealsOwnerAndWolfOnce(GameTestHelper h) {
        var p = pair(h,Branch.HEALING,Branch.HEALING,false);
        var dog = h.spawn(EntityType.WOLF,new BlockPos(7,0,8));
        dog.tame(p);
        dog.setHealth(3);
        p.setHealth(4);
        FairyDuets.rescue(p);
        h.assertTrue(p.hasEffect(MobEffects.REGENERATION) && dog.getHealth()==5,"shared healing");
        p.removeEffect(MobEffects.REGENERATION);
        FairyDuets.rescue(p);
        h.assertTrue(dog.getHealth()==5 && p.getData(FairyCompanion.FAIRY_DATA).roster().stream()
                .allMatch(q->!q.ready("duet",AdventureClock.now(p)) && q.extra("duet_haven").equals("1")),"both resting");
        done(h,p);
    }

    @GameTest(template="arena")
    public static void rivalsCatchTheSameTarget(GameTestHelper h) {
        var p = pair(h,Branch.COMBAT,Branch.COMBAT,true);
        var mob = h.spawn(EntityType.HUSK,new BlockPos(9,0,9));
        FairyDuets.flank(p,FairyManager.get(p),mob);
        var slow = mob.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
        h.assertTrue(slow!=null && slow.getAmplifier()==1 && slow.getDuration()==40,"rivals race");
        done(h,p);
    }

    @GameTest(template="arena")
    public static void respectAbilitySwitchAndStop(GameTestHelper h) {
        var p = pair(h,Branch.HAZARDS,Branch.HEALING,false);
        var pair = FairyDuets.find(p,null,Ability.LAVA,Ability.WARD);
        h.assertTrue(pair!=null,"ready");
        FairyManager.updateLeader(p,q->q.withEnabled(Ability.LAVA,false));
        h.assertTrue(FairyDuets.find(p,null,Ability.LAVA,Ability.WARD)==null,"disabled");
        FairyManager.updateLeader(p,q->q.withEnabled(Ability.LAVA,true));
        FairyManager.entityOf(p,pair.partner().id()).stop(p);
        h.assertTrue(FairyDuets.find(p,null,Ability.LAVA,Ability.WARD)==null,"stopped");
        done(h,p);
    }

    @GameTest(template="arena")
    public static void picnicTravelsWithScout(GameTestHelper h) {
        var p = pair(h,Branch.EXPLORER,Branch.COMPANION,false);
        var id = fairy(p).id();
        h.assertTrue(FairyTrips.start(p,id,"treasure")==null,"sent");
        var scout = p.getData(FairyCompanion.FAIRY_DATA).profile(id);
        h.assertTrue(scout.isAway() && scout.finds().stream().anyMatch(s->s.is(Items.GOLDEN_CARROT) && s.getCount()>=3)
                && scout.extra("duet_picnic").equals("1"),"scout kept finds");
        done(h,p);
    }
}
