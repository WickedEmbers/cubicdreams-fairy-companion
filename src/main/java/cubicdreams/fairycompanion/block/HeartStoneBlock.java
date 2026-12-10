package cubicdreams.fairycompanion.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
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

/** The fairy heart stone: the centre of a fairy circle. All the work is done by {@link HeartStoneBlockEntity}. */
public class HeartStoneBlock extends BaseEntityBlock {
    public static final MapCodec<HeartStoneBlock> CODEC = simpleCodec(HeartStoneBlock::new);
    private static final VoxelShape SHAPE = box(4, 0, 4, 12, 10, 12);

    public HeartStoneBlock(Properties p) { super(p); }

    @Override protected MapCodec<? extends BaseEntityBlock> codec() { return CODEC; }
    @Override protected RenderShape getRenderShape(BlockState s) { return RenderShape.MODEL; }
    @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return SHAPE; }

    @Nullable @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new HeartStoneBlockEntity(pos, state); }

    @Nullable @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, FairyBlocks.HEART_STONE_BE.get(), HeartStoneBlockEntity::serverTick);
    }

    /** A natural circle's stone crumbles (0.28.0): a few amethyst shards and glowstone dust. A built one drops itself. */
    @Override
    protected java.util.List<net.minecraft.world.item.ItemStack> getDrops(BlockState state, net.minecraft.world.level.storage.loot.LootParams.Builder params) {
        if (params.getOptionalParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.BLOCK_ENTITY) instanceof HeartStoneBlockEntity be && be.isNatural()) {
            var r = params.getLevel().random;
            return java.util.List.of(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.AMETHYST_SHARD, 2 + r.nextInt(3)),
                    new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.GLOWSTONE_DUST, 2 + r.nextInt(3)));
        }
        return super.getDrops(state, params);
    }

    /** 0.40.2: a circle that's gone leaves the map waypoints of everyone online. */
    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!level.isClientSide && !state.is(newState.getBlock()) && level.getServer() != null)
            cubicdreams.fairycompanion.entity.FairyWaypoints.circleGone(level.getServer(), net.minecraft.core.GlobalPos.of(level.dimension(), pos.immutable()));
        super.onRemove(state, level, pos, newState, moved);
    }

    /** 0.31.0 (W3): a Fairy Treat for the circle, or (empty-handed) where you stand with it. */
    @Override
    protected net.minecraft.world.ItemInteractionResult useItemOn(net.minecraft.world.item.ItemStack stack, BlockState state, Level level, BlockPos pos,
                                                                   net.minecraft.world.entity.player.Player player, net.minecraft.world.InteractionHand hand, net.minecraft.world.phys.BlockHitResult hit) {
        if (!stack.is(cubicdreams.fairycompanion.FairyCompanion.FAIRY_TREAT.get()) || cubicdreams.fairycompanion.Machines.is(player)) return net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION; // 0.40.4: no machines
        if (!level.isClientSide && player instanceof net.minecraft.server.level.ServerPlayer sp && level.getBlockEntity(pos) instanceof HeartStoneBlockEntity be) be.use(sp, stack);
        return net.minecraft.world.ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected net.minecraft.world.InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, net.minecraft.world.entity.player.Player player, net.minecraft.world.phys.BlockHitResult hit) {
        if (!cubicdreams.fairycompanion.Config.CIRCLE_STANDING.get() || cubicdreams.fairycompanion.Machines.is(player)) return net.minecraft.world.InteractionResult.PASS; // 0.40.4: no machines
        if (!level.isClientSide && player instanceof net.minecraft.server.level.ServerPlayer sp && level.getBlockEntity(pos) instanceof HeartStoneBlockEntity be) be.use(sp, net.minecraft.world.item.ItemStack.EMPTY);
        return net.minecraft.world.InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, net.minecraft.util.RandomSource r) {
        if (r.nextInt(cubicdreams.fairycompanion.entity.FairyEntity.FEWER_PARTICLES ? 12 : 3) == 0) level.addParticle(net.minecraft.core.particles.ParticleTypes.END_ROD,
                pos.getX() + 0.5 + (r.nextDouble() - 0.5) * 0.6, pos.getY() + 0.7, pos.getZ() + 0.5 + (r.nextDouble() - 0.5) * 0.6, 0, 0.02, 0);
    }
}
