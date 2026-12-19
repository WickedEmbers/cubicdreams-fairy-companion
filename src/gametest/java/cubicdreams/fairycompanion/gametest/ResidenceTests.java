package cubicdreams.fairycompanion.gametest;

import cubicdreams.fairycompanion.Config;
import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.block.FairyBlocks;
import cubicdreams.fairycompanion.block.FairyHouseBlockEntity;
import cubicdreams.fairycompanion.data.FairyWorldData;
import cubicdreams.fairycompanion.entity.FairyHouse;
import cubicdreams.fairycompanion.entity.FairyManager;
import cubicdreams.fairycompanion.net.HouseMenuPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import java.util.UUID;

import static cubicdreams.fairycompanion.gametest.FairyGameTests.*;

@GameTestHolder(FairyCompanion.MODID)
@PrefixGameTestTemplate(false)
public final class ResidenceTests {
    private static final BlockPos A = new BlockPos(6,0,8), B = new BlockPos(10,0,8);

    private static FairyHouseBlockEntity place(GameTestHelper h, ServerPlayer player, BlockPos rel) {
        h.setBlock(rel, FairyBlocks.FAIRY_HOUSE.get());
        var level = h.getLevel();
        var house = (FairyHouseBlockEntity) level.getBlockEntity(h.absolutePos(rel));
        house.setOwner(player.getUUID());
        FairyHouse.placed(player, level, house.getBlockPos());
        return house;
    }

    private static void command(ServerPlayer p, int permission, String line) {
        p.server.getCommands().performPrefixedCommand(p.createCommandSourceStack().withPermission(permission), "fairy " + line);
    }

    @GameTest(template="arena", timeoutTicks=60)
    public static void recoveryNeverCreatesAndSummonIsACheat(GameTestHelper h) {
        ServerPlayer p = player(h,8,0,8);
        boolean old = Config.ALLOW_SUMMON_COMMAND.get();
        try {
            Config.ALLOW_SUMMON_COMMAND.set(false);
            command(p,0,"recall");
            command(p,0,"summon");
            h.assertTrue(fairy(p)==null,"survival cannot create a fairy");
            command(p,2,"summon");
            UUID first = fairy(p).id();
            command(p,2,"summon");
            h.assertTrue(p.getData(FairyCompanion.FAIRY_DATA).roster().size()==1,"cheat grants only a first fairy");
            command(p,0,"dismiss");
            command(p,0,"recall");
            h.assertTrue(FairyManager.get(p)!=null && first.equals(FairyManager.get(p).getProfileId()),"recover original party");
            FairyManager.get(p).discard();
            command(p,0,"recall");
            h.assertTrue(FairyManager.all(p).size()==1 && first.equals(FairyManager.get(p).getProfileId()),"replace missing entity");
            var entity=FairyManager.get(p);
            entity.setPos(p.getX()+6,p.getY(),p.getZ());
            command(p,0,"recall");
            h.assertTrue(entity.distanceTo(p)<4 && entity==FairyManager.get(p),"move existing fairy without cloning");
        } finally {
            Config.ALLOW_SUMMON_COMMAND.set(old);
        }
        done(h,p);
    }

    @GameTest(template="arena", timeoutTicks=60)
    public static void recallHonoursAbsenceAndGraveWatch(GameTestHelper h) {
        ServerPlayer p = player(h,8,0,8);
        summon(p);
        FairyManager.updateLeader(p,q->q.withAway("treasure",500));
        command(p,0,"dismiss");
        command(p,0,"recall");
        h.assertTrue(FairyManager.get(p)==null && fairy(p).awayTicks()==500,"no shortcut for trips");
        FairyManager.updateLeader(p,q->q.withAway("",0).withExtra("hiding","1"));
        command(p,0,"recall");
        h.assertTrue(FairyManager.get(p)==null,"keep hiding");
        FairyManager.updateLeader(p,q->q.withExtra("hiding",""));
        var graves=FairyWorldData.get(p.server).graves;
        graves.put(p.getUUID(),GlobalPos.of(p.level().dimension(),p.blockPosition()));
        command(p,0,"recall");
        h.assertTrue(FairyManager.get(p)==null && !p.getData(FairyCompanion.FAIRY_DATA).summoned(),"grave watch preserved");
        graves.remove(p.getUUID());
        done(h,p);
    }

    @GameTest(template="arena", timeoutTicks=60)
    public static void oneResidenceAndMoveFromHouseMenu(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p=player(h,8,0,8);
        summon(p);
        UUID id=fairy(p).id();
        command(p,0,"dismiss");
        var a=place(h,p,A);
        var b=place(h,p,B);
        var level=h.getLevel();
        var key=GlobalPos.of(level.dimension(),b.getBlockPos());
        a.refresh(level);
        b.refresh(level);
        h.assertTrue(a.shownCount()==1 && b.shownCount()==0,"only the first house has her");
        String move = b.getBlockPos().asLong()+"|move|"+id+"|";
        b.setOwner(UUID.randomUUID());
        HouseMenuPayload.handle(p,move);
        h.assertFalse(key.equals(FairyHouse.residences(p).get(id)),"another owner's house");
        b.setOwner(p.getUUID());
        HouseMenuPayload.handle(p,move);
        h.assertTrue(a.shownCount()==0 && b.shownCount()==1,"only her new house has her");
        var world=FairyWorldData.get(p.server);
        var saved=world.save(new CompoundTag(),level.registryAccess());
        var reread=FairyWorldData.load(saved,level.registryAccess());
        h.assertTrue(key.equals(reread.residences.get(p.getUUID()).get(id)),"saved destination");
        command(p,0,"recall");
        b.refresh(level);
        h.assertTrue(b.shownCount()==0 && key.equals(FairyHouse.residences(p).get(id)),"place kept while out");
        command(p,0,"dismiss");
        h.setBlock(B,Blocks.AIR);
        a.refresh(level);
        h.assertTrue(a.shownCount()==1 && id.equals(fairy(p).id()),"automatic move after removal");
        h.setBlock(A,Blocks.AIR);
        h.assertTrue(FairyHouse.residences(p).isEmpty() && id.equals(fairy(p).id()),"no house, same fairy");
        done(h,p);
    }

    @GameTest(template="arena", timeoutTicks=60)
    public static void unloadedHouseKeepsPlaceAndFullHouseRefusesMove(GameTestHelper h) {
        clearArena(h);
        ServerPlayer p=player(h,8,0,8);
        summon(p);
        FairyManager.befriend(p,0xFFFFAA);
        var level=h.getLevel();
        int cap=Config.HOUSE_CAPACITY.get();
        var far=h.absolutePos(A).offset(8192,0,0);
        try {
            Config.HOUSE_CAPACITY.set(1);
            var a=place(h,p,A);
            FairyHouse.placed(p,level,far);
            var homes=FairyHouse.residences(p);
            h.assertTrue(homes.size()==2 && homes.containsValue(GlobalPos.of(level.dimension(),far)),"overflow fills second home");
            UUID remote=homes.entrySet().stream().filter(e->e.getValue().pos().equals(far)).findFirst().orElseThrow().getKey();
            HouseMenuPayload.handle(p,a.getBlockPos().asLong()+"|move|"+remote+"|");
            h.assertTrue(homes.equals(FairyHouse.residences(p)) && !level.isLoaded(far),"full house refused, distant chunk stays unloaded");
            FairyHouse.removed(level,p.getUUID(),far);
            h.assertTrue(FairyHouse.residences(p).size()==1 && p.getData(FairyCompanion.FAIRY_DATA).roster().size()==2,"overflow stays in roster");
            h.setBlock(A,Blocks.AIR);
        } finally {
            Config.HOUSE_CAPACITY.set(cap);
        }
        done(h,p);
    }
}
