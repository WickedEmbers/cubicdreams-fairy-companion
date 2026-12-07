package cubicdreams.fairycompanion.block;

import cubicdreams.fairycompanion.FairyCompanion;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** The mod's blocks (heart stone and fairy house), their items, block entities and the fairy-circle feature. */
public final class FairyBlocks {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(FairyCompanion.MODID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(FairyCompanion.MODID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, FairyCompanion.MODID);
    private static final DeferredRegister<Feature<?>> FEATURES = DeferredRegister.create(Registries.FEATURE, FairyCompanion.MODID);

    public static final DeferredBlock<HeartStoneBlock> HEART_STONE = BLOCKS.register("heart_stone", () -> new HeartStoneBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_PINK).strength(1.5F, 6F).sound(SoundType.AMETHYST)
                    .lightLevel(s -> 10).noOcclusion().pushReaction(PushReaction.BLOCK)));
    public static final DeferredBlock<FairyHouseBlock> FAIRY_HOUSE = BLOCKS.register("fairy_house", () -> new FairyHouseBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(1.5F, 3F).sound(SoundType.WOOD)
                    .lightLevel(s -> 7).noOcclusion().pushReaction(PushReaction.BLOCK)));

    public static final DeferredItem<BlockItem> HEART_STONE_ITEM = ITEMS.registerSimpleBlockItem("heart_stone", HEART_STONE, new Item.Properties());
    public static final DeferredItem<BlockItem> FAIRY_HOUSE_ITEM = ITEMS.registerSimpleBlockItem("fairy_house", FAIRY_HOUSE, new Item.Properties());

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<HeartStoneBlockEntity>> HEART_STONE_BE = BLOCK_ENTITIES.register("heart_stone",
            () -> BlockEntityType.Builder.of(HeartStoneBlockEntity::new, HEART_STONE.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FairyHouseBlockEntity>> FAIRY_HOUSE_BE = BLOCK_ENTITIES.register("fairy_house",
            () -> BlockEntityType.Builder.of(FairyHouseBlockEntity::new, FAIRY_HOUSE.get()).build(null));

    public static final DeferredHolder<Feature<?>, FairyCircleFeature> FAIRY_CIRCLE = FEATURES.register("fairy_circle",
            () -> new FairyCircleFeature(FairyCircleFeature.Config.CODEC));

    private FairyBlocks() {}

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        FEATURES.register(modBus);
    }
}
