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
public class HeartTests {
    @GameTest(template="arena")
    public static void firstGameSticks(GameTestHelper h) {
        var p=player(h,8,0,8);
        summon(p);
        var id=fairy(p).id();
        for(int i=0;i<2;i++) FairyHeart.game(p,id,"bells");
        h.assertTrue(FairyHeart.memories(fairy(p)).isEmpty(),"no premature favourite");
        for(int i=0;i<3;i++) FairyHeart.game(p,id,"tale");
        FairyHeart.game(p,id,"bells");
        FairyHeart.rescue(p,id);
        h.assertTrue(fairy(p).extra("favourite_game").equals("tale") && FairyHeart.memories(fairy(p)).size()==2,"game and rescue");
        h.assertTrue(FairyHeart.thoughts(p)==1,"one voice");
        done(h,p);
    }

    @GameTest(template="arena")
    public static void onlyMyNamedPet(GameTestHelper h) {
        var p=player(h,8,0,8);
        summon(p);
        var id=fairy(p).id();
        var pet=h.spawn(EntityType.WOLF,new BlockPos(8,0,7));
        pet.setCustomName(net.minecraft.network.chat.Component.literal("Toast"));
        FairyHeart.healed(p,id,pet);
        h.assertTrue(fairy(p).extra("pet_name").isEmpty(),"no wild pet");
        pet.tame(p);
        FairyHeart.healed(p,id,pet);
        h.assertTrue(fairy(p).extra("pet_name").equals("Toast"),"cherished pet");
        pet.setCustomName(net.minecraft.network.chat.Component.literal("Crumb"));
        FairyHeart.healed(p,id,pet);
        h.assertTrue(fairy(p).extra("pet_name").equals("Crumb"),"updated name");
        done(h,p);
    }

    @GameTest(template="arena")
    public static void exhaustedPartnerRests(GameTestHelper h) {
        var p=DuetTests.pair(h,Branch.HEALING,Branch.HEALING,false);
        teach(p,Branch.HEALING,5);
        FairyManager.updateLeader(p,q->q.withReviveReadyAt(AdventureClock.now(p)+600));
        h.assertTrue(FairyDuets.find(p,null,Ability.HEARTSONG,Ability.DEWDROP)==null,"no team casting");
        done(h,p);
    }
}
