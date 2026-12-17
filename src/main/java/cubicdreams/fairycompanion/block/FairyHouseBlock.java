package cubicdreams.fairycompanion.block;

import com.mojang.serialization.MapCodec;
import cubicdreams.fairycompanion.entity.FairyHouse;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;

/** The fairy house: where your fairies who aren't out live. One per player (config). */
public class FairyHouseBlock extends BaseEntityBlock {
    public static final MapCodec<FairyHouseBlock> CODEC = simpleCodec(FairyHouseBlock::new);
    private static final VoxelShape SHAPE = box(2, 0, 2, 14, 14, 14);

    public FairyHouseBlock(Properties p) { super(p); }

    @Override protected MapCodec<? extends BaseEntityBlock> codec() { return CODEC; }
    @Override protected RenderShape getRenderShape(BlockState s) { return RenderShape.MODEL; }
    @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return SHAPE; }

    /** Refused (no block placed) when the player already has as many houses as allowed. */
    @Nullable @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        if (ctx.getPlayer() instanceof ServerPlayer sp && !FairyHouse.mayPlace(sp)) return null;
        return super.getStateForPlacement(ctx);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (placer instanceof ServerPlayer sp && level.getBlockEntity(pos) instanceof FairyHouseBlockEntity be) {
            be.setOwner(sp.getUUID());
            FairyHouse.placed(sp, level, pos);
        }
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof FairyHouseBlockEntity be) be.removed();
        super.onRemove(state, level, pos, newState, moved);
    }

    /** 1.3.0: right-click opens the house menu (yours only): who lives here, their jobs, today's work. */
    @Override
    protected net.minecraft.world.InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, net.minecraft.world.entity.player.Player player, net.minecraft.world.phys.BlockHitResult hit) {
        if (cubicdreams.fairycompanion.Machines.is(player)) return net.minecraft.world.InteractionResult.PASS;
        if (!level.isClientSide && player instanceof ServerPlayer sp && level.getBlockEntity(pos) instanceof FairyHouseBlockEntity be) {
            if (sp.getUUID().equals(be.owner())) cubicdreams.fairycompanion.net.HouseMenuPayload.send(sp, be, true);
            else sp.displayClientMessage(cubicdreams.fairycompanion.entity.FairyVoice.msg("message.cubicdreams_fairy_companion.house_not_yours"), true);
        }
        return net.minecraft.world.InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Nullable @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new FairyHouseBlockEntity(pos, state); }

    @Nullable @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, FairyBlocks.FAIRY_HOUSE_BE.get(), FairyHouseBlockEntity::serverTick);
    }
}
