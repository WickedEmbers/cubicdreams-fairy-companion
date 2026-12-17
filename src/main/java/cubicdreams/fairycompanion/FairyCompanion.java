package cubicdreams.fairycompanion;

import cubicdreams.fairycompanion.command.FairyCommand;
import cubicdreams.fairycompanion.data.FairyData;
import cubicdreams.fairycompanion.data.FairyLights;
import cubicdreams.fairycompanion.entity.FairyEntity;
import cubicdreams.fairycompanion.entity.FairyManager;
import cubicdreams.fairycompanion.item.FairyBottleItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredItem;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.function.Supplier;

/** Fairy Companion: a glowing fairy that follows its player, lights the area like a torch and has a little personality. */
@Mod(FairyCompanion.MODID)
public final class FairyCompanion {
    public static final String MODID = "cubicdreams_fairy_companion";

    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, MODID);
    private static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, MODID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, MODID);

    public static final DeferredHolder<EntityType<?>, EntityType<FairyEntity>> FAIRY = ENTITIES.register("fairy",
            () -> EntityType.Builder.of(FairyEntity::new, MobCategory.MISC)
                    .sized(0.35F, 0.35F).eyeHeight(0.175F)
                    .clientTrackingRange(8).updateInterval(2)
                    .noSummon().fireImmune()
                    .build(MODID + ":fairy"));

    public static final DeferredHolder<EntityType<?>, EntityType<cubicdreams.fairycompanion.entity.WildFairyEntity>> WILD_FAIRY = ENTITIES.register("wild_fairy",
            () -> EntityType.Builder.of(cubicdreams.fairycompanion.entity.WildFairyEntity::new, MobCategory.AMBIENT)
                    .sized(0.3F, 0.3F).eyeHeight(0.15F)
                    .clientTrackingRange(8).updateInterval(2).fireImmune()
                    .build(MODID + ":wild_fairy"));

    public static final DeferredItem<cubicdreams.fairycompanion.item.FairyJarItem> FAIRY_JAR = ITEMS.registerItem("fairy_jar",
            cubicdreams.fairycompanion.item.FairyJarItem::new, new Item.Properties().stacksTo(16));
    public static final DeferredItem<net.neoforged.neoforge.common.DeferredSpawnEggItem> WILD_FAIRY_SPAWN_EGG = ITEMS.registerItem("wild_fairy_spawn_egg",
            props -> new net.neoforged.neoforge.common.DeferredSpawnEggItem(WILD_FAIRY, 0xFFE6F7, 0xB3F0FF, props), new Item.Properties());

    public static final DeferredItem<FairyBottleItem> FAIRY_BOTTLE = ITEMS.registerItem("fairy_bottle",
            FairyBottleItem::new, new Item.Properties().stacksTo(1));
    /** 0.24.0: a wild fairy always accepts it while you tame her; your own fairies get much happier and full of sparkle. */
    public static final DeferredItem<Item> FAIRY_TREAT = ITEMS.registerSimpleItem("fairy_treat", new Item.Properties().stacksTo(64));

    /** 0.34.0: the fairy guide, written by a fairy; a circle gives it to each player once (see {@link #GOT_GUIDE}). */
    public static final DeferredItem<cubicdreams.fairycompanion.item.FairyGuideItem> FAIRY_GUIDE = ITEMS.registerItem("fairy_guide",
            cubicdreams.fairycompanion.item.FairyGuideItem::new, new Item.Properties().stacksTo(1));

    /** 1.1.0: what a fairy leaves when you say goodbye: a pressed flower (3 days or more) and a Fairy Locket (30 days or more). */
    public static final DeferredItem<cubicdreams.fairycompanion.item.FairyKeepsakeItem> PRESSED_FLOWER = ITEMS.registerItem("pressed_flower",
            p -> new cubicdreams.fairycompanion.item.FairyKeepsakeItem(p, false), new Item.Properties().stacksTo(1));
    public static final DeferredItem<cubicdreams.fairycompanion.item.FairyKeepsakeItem> FAIRY_LOCKET = ITEMS.registerItem("fairy_locket",
            p -> new cubicdreams.fairycompanion.item.FairyKeepsakeItem(p, true), new Item.Properties().stacksTo(1));

    /** 1.3.0: brewed by a brewer fairy at home; Fairy Pie, baked by a cook fairy, is a treat fairies love. */
    public static final DeferredItem<cubicdreams.fairycompanion.item.FairyTeaItem> FAIRY_TEA = ITEMS.registerItem("fairy_tea",
            cubicdreams.fairycompanion.item.FairyTeaItem::new, new Item.Properties().stacksTo(16));
    public static final DeferredItem<Item> FAIRY_PIE = ITEMS.registerSimpleItem("fairy_pie", new Item.Properties().stacksTo(64)
            .food(new net.minecraft.world.food.FoodProperties.Builder().nutrition(8).saturationModifier(0.6F).build()));

    public static final Supplier<AttachmentType<FairyData>> FAIRY_DATA = ATTACHMENTS.register("fairy_data",
            () -> AttachmentType.builder(() -> FairyData.DEFAULT).serialize(FairyData.CODEC).copyOnDeath().build());
    /** 0.34.0: whether a fairy circle has already given this player the guide. */
    public static final Supplier<AttachmentType<Boolean>> GOT_GUIDE = ATTACHMENTS.register("got_guide",
            () -> AttachmentType.builder(() -> false).serialize(com.mojang.serialization.Codec.BOOL).copyOnDeath().build());
    /** 1.1.0: what fairies borrowed for a precious wish, until they give it back. */
    public static final Supplier<AttachmentType<cubicdreams.fairycompanion.data.FairyBorrowed>> BORROWED = ATTACHMENTS.register("borrowed",
            () -> AttachmentType.builder(() -> cubicdreams.fairycompanion.data.FairyBorrowed.EMPTY).serialize(cubicdreams.fairycompanion.data.FairyBorrowed.CODEC).copyOnDeath().build());
    /** 1.1.0: fairies you said goodbye to, kept exactly as they were, and when the next reunion may come. */
    public static final Supplier<AttachmentType<cubicdreams.fairycompanion.data.FairyFarewells>> FAREWELLS = ATTACHMENTS.register("farewells",
            () -> AttachmentType.builder(() -> cubicdreams.fairycompanion.data.FairyFarewells.EMPTY).serialize(cubicdreams.fairycompanion.data.FairyFarewells.CODEC).copyOnDeath().build());

    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_CHIME = sound("fairy.chime");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_BOOP = sound("fairy.boop");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_GIGGLE = sound("fairy.giggle");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_HAPPY = sound("fairy.happy");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_STARTLE = sound("fairy.startle");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_ALERT = sound("fairy.alert");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_DISCOVER = sound("fairy.discover");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_EAT = sound("fairy.eat");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_HEAL = sound("fairy.heal");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_ZAP = sound("fairy.zap");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_SHIELD = sound("fairy.shield");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_REVIVE = sound("fairy.revive");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_FIZZLE = sound("fairy.fizzle");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_SAD = sound("fairy.sad");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_WEE = sound("fairy.wee");
    /** 0.35.0 (the sound picks): "look at this!" (a bell twinkle) and her angry huff at her arch enemy (allay, was a cat hiss). */
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_ATTENTION = sound("fairy.attention");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_HUFF = sound("fairy.huff");
    /** 0.39.0 (the S3 to S5 picks): note-block tunes for big moments, the hum both fairies share, and her landing tap.
     *  Each tune event is its first note; {@code client/ClientSfx} plays the rest. */
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_TUNE_BEFRIEND = sound("fairy.tune.befriend");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_TUNE_TIER = sound("fairy.tune.tier");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_TUNE_MOON = sound("fairy.tune.moon");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_TUNE_SWARM = sound("fairy.tune.swarm");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_HUM = sound("fairy.hum");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_HUM_HARMONY = sound("fairy.hum.harmony");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_LAND = sound("fairy.land");

    private static DeferredHolder<SoundEvent, SoundEvent> sound(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(id(name)));
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }

    public FairyCompanion(IEventBus modBus, ModContainer container) {
        ENTITIES.register(modBus);
        SOUNDS.register(modBus);
        ITEMS.register(modBus);
        modBus.addListener((BuildCreativeModeTabContentsEvent e) -> {
            if (e.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) { e.accept(FAIRY_BOTTLE.get()); e.accept(FAIRY_JAR.get()); e.accept(FAIRY_TREAT.get()); e.accept(FAIRY_GUIDE.get()); e.accept(FAIRY_TEA.get()); e.accept(FAIRY_PIE.get()); }

            if (e.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) { e.accept(cubicdreams.fairycompanion.block.FairyBlocks.HEART_STONE_ITEM.get()); e.accept(cubicdreams.fairycompanion.block.FairyBlocks.FAIRY_HOUSE_ITEM.get()); }
            if (e.getTabKey() == CreativeModeTabs.SPAWN_EGGS) e.accept(WILD_FAIRY_SPAWN_EGG.get());
        });
        ATTACHMENTS.register(modBus);
        cubicdreams.fairycompanion.effect.FairyEffects.register(modBus);
        cubicdreams.fairycompanion.block.FairyBlocks.register(modBus);
        cubicdreams.fairycompanion.net.FairyNetwork.register(modBus);
        container.registerConfig(ModConfig.Type.SERVER, Config.SPEC);
        container.registerConfig(ModConfig.Type.CLIENT, ClientConfig.SPEC);
        modBus.addListener((EntityAttributeCreationEvent e) -> {
            e.put(FAIRY.get(), FairyEntity.createAttributes().build());
            e.put(WILD_FAIRY.get(), cubicdreams.fairycompanion.entity.WildFairyEntity.createAttributes().build());
        });
        modBus.addListener((net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent e) -> e.register(WILD_FAIRY.get(),
                net.minecraft.world.entity.SpawnPlacementTypes.NO_RESTRICTIONS, net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                cubicdreams.fairycompanion.entity.WildFairyEntity::canSpawn, net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent.Operation.REPLACE));
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent e) -> FairyCommand.register(e.getDispatcher(), e.getBuildContext()));
        FairyManager.registerEvents(NeoForge.EVENT_BUS);
        FairyLights.registerEvents(NeoForge.EVENT_BUS);
        cubicdreams.fairycompanion.effect.FairyBlessing.registerEvents(NeoForge.EVENT_BUS);
    }
}
