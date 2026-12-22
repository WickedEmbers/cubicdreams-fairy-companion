package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.Config;
import net.minecraft.core.component.DataComponents;
import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.FairyData;
import cubicdreams.fairycompanion.data.FairyProfile;
import cubicdreams.fairycompanion.data.FairyTree;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Treasure hunter and Fetch (Explorer): trips away from you. Same dimension only, no sparkle, refused below 25%
 * happiness, one trip per fairy at a time; your other fairies stay with you. Not made free or faster by grave watch's
 * welcome back.
 * <ul>
 *   <li><b>Treasure hunter</b> (Explorer 2+): away 10 minutes; brings a chain of random finds from what really exists in
 *       the 9×9 chunks around where she left (ores, wood and plants there, drops of the mobs of those biomes, chest loot of
 *       the structures there). Rarity odds and chain length grow with the tier. Costs 3 happiness.</li>
 *   <li><b>Fetch</b> (Explorer 5): hold an item this dimension generates naturally and ask; away 15 minutes, then 30
 *       minutes of cooldown. One in five each: lost it, nothing (your item back), 2, 3 or 4. Any plain material works.</li>
 * </ul>
 * The finds are picked when she leaves (the area is loaded then) and shown only when she's back: she holds them above
 * her head until you right-click her.
 */
public final class FairyTrips {
    private FairyTrips() {}

    private static final int[] TREASURE_COOLDOWN = {0, 0, 10, 8, 6, 5};
    private static final double[][] ODDS = { // uncommon, rare, epic by Explorer tier
            {}, {}, {0.05, 0.01, 0.001}, {0.06, 0.0125, 0.0015}, {0.07, 0.015, 0.002}, {0.08, 0.02, 0.0025}};
    private static final double[][] CHAIN = {{}, {}, {0.90, 0.07}, {0.92, 0.06}, {0.94, 0.05}, {0.95, 0.04}};

    // ------------------------------------------------------------------ starting a trip

    /** Starts a trip for this fairy ("treasure" or "fetch"); returns an error to show, or null when she's off. */
    public static Component start(ServerPlayer p, java.util.UUID fairy, String kind) {
        FairyData d = p.getData(FairyCompanion.FAIRY_DATA);
        FairyProfile q = d.profile(fairy);
        if (q == null) return null;
        boolean fetch = "fetch".equals(kind);
        FairyTree.Ability need = fetch ? FairyTree.Ability.FETCH_ITEM : FairyTree.Ability.TREASURE_HUNTER;
        if (!q.has(need)) return FairyVoice.msg("message.cubicdreams_fairy_companion.trip_unknown", FairyManager.displayName(q.name()));
        if (q.isAway()) return FairyVoice.msg("message.cubicdreams_fairy_companion.trip_away", FairyManager.displayName(q.name()));
        if (q.happiness() < 25) return FairyVoice.msg("message.cubicdreams_fairy_companion.trip_unhappy", FairyManager.displayName(q.name()));
        long now = p.server.overworld().getGameTime();
        if (!q.ready(kind, now)) return FairyVoice.msg("message.cubicdreams_fairy_companion.trip_wait", FairyManager.displayName(q.name()), (q.timer(kind) - now) / 1200 + 1);
        if (!q.finds().isEmpty()) return FairyVoice.msg("message.cubicdreams_fairy_companion.trip_take_first", FairyManager.displayName(q.name()));
        ServerLevel level = p.serverLevel();
        List<ItemStack> finds;
        FairyProfile next;
        if (fetch) {
            ItemStack held = p.getMainHandItem();
            if (held.isEmpty()) return Component.translatable("screen.cubicdreams_fairy_companion.hold_item");
            if (!fetchable(level, p.blockPosition(), held)) return FairyVoice.msg(q.traitEnum(), "message.cubicdreams_fairy_companion.fetch_refused", FairyManager.displayName(q.name()), held.getHoverName());
            ItemStack one = held.copyWithCount(1);
            held.shrink(1);
            int roll = fetchRoll(p.getRandom());
            finds = roll == 0 ? List.of() : List.of(one.copyWithCount(roll));
            next = q.withAway("fetch", Config.FETCH_TRIP_MINUTES.get() * 1200L).withExtra("trip_roll", Integer.toString(roll))
                    .withExtra("trip_item", BuiltInRegistries.ITEM.getKey(one.getItem()).toString());
        } else {
            int tier = Math.min(5, q.tier(FairyTree.Branch.EXPLORER));
            finds = treasure(level, p.blockPosition(), tier, p.getRandom());
            next = q.withAway("treasure", Config.TREASURE_MINUTES.get() * 1200L).withHappiness(Math.max(0, q.happiness() - 3)).withExtra("trip_roll", "");
        }
        var scout = !fetch && Config.TREASURE_BONUS.get()
                ? FairyDuets.find(p,fairy,FairyTree.Ability.TREASURE_HUNTER,FairyTree.Ability.TIDY) : null;
        if (scout != null) {
            var picnic = new ItemStack(Items.GOLDEN_CARROT,3);
            if (picnic.is(NEVER)) scout = null;
            else {
                finds = new java.util.ArrayList<>(finds);
                finds.add(picnic);
                finds = merge(finds);
            }
        }
        FairyProfile n = next.withFinds(finds);
        FairyEntity e = FairyManager.entityOf(p, fairy);
        if (e != null) {
            e.playSound(FairyCompanion.SOUND_WEE.get(), 0.8F, 1.4F);
            cubicdreams.fairycompanion.entity.FairyFx.particles(level, net.minecraft.core.particles.ParticleTypes.END_ROD, e.getX(), e.getY() + 0.3, e.getZ(), 16, 0.3, 0.5, 0.3, 0.1);
        }
        FairyManager.updateFairy(p, fairy, x -> n);
        if (scout != null) FairyDuets.celebrate(p,scout,"picnic");
        FairyManager.ensure(p);
        p.displayClientMessage(FairyVoice.msg("message.cubicdreams_fairy_companion.trip_off." + kind, FairyManager.displayName(q.name()),
                fetch ? Config.FETCH_TRIP_MINUTES.get() : Config.TREASURE_MINUTES.get()), true);
        return null;
    }

    /** A fairy is back from a trip (her profile as it was before the trip ended). */
    static void returned(ServerPlayer p, FairyProfile before) {
        long now = p.server.overworld().getGameTime();
        Component name = FairyManager.displayName(before.name());
        p.level().playSound(null, p.blockPosition(), FairyCompanion.SOUND_ATTENTION.get(), net.minecraft.sounds.SoundSource.NEUTRAL, 1.0F, 1.0F); // 0.35.0: she's back
        if ("fetch".equals(before.away())) {
            int roll = parse(before.extra("trip_roll"));
            int[] mood = {-10, -3, 3, 6, 10};
            FairyManager.updateFairy(p, before.id(), x -> x.withHappiness(Math.max(0, Math.min(100, x.happiness() + mood[roll])))
                    .withTimer("fetch", now + Config.FETCH_COOLDOWN_MINUTES.get() * 1200L));
            Item item = BuiltInRegistries.ITEM.get(ResourceLocation.tryParse(before.extra("trip_item")));
            p.displayClientMessage(Component.translatable(roll == 0 ? "message.cubicdreams_fairy_companion.fetch_back.lost." + p.getRandom().nextInt(3)
                    : "message.cubicdreams_fairy_companion.fetch_back." + roll, name, item.getDescription()), false);
        } else {
            int tier = Math.min(5, Math.max(2, before.tier(FairyTree.Branch.EXPLORER)));
            FairyManager.updateFairy(p, before.id(), x -> x.withTimer("treasure", now + TREASURE_COOLDOWN[tier] * 1200L));
            int n = before.finds().stream().mapToInt(ItemStack::getCount).sum();
            p.displayClientMessage(FairyVoice.msg(n >= 8 ? "message.cubicdreams_fairy_companion.treasure_back_big" : "message.cubicdreams_fairy_companion.treasure_back", name, n), false);
        }
    }

    private static int parse(String s) { try { return Math.max(0, Math.min(4, Integer.parseInt(s))); } catch (NumberFormatException e) { return 0; } }

    /** Right-click with an empty hand: she hands over what she brought back. True if she had anything. */
    public static boolean giveFinds(ServerPlayer p, FairyEntity f) {
        FairyProfile q = p.getData(FairyCompanion.FAIRY_DATA).profile(f.getProfileId());
        if (q == null || q.finds().isEmpty() || q.isAway()) return false;
        // Claim before delivery, including callbacks from a full-inventory drop.
        FairyManager.updateFairy(p, q.id(), x -> x.withFinds(List.of()));
        f.previewTrip(ItemStack.EMPTY);
        for (ItemStack reward : q.finds()) {
            ItemStack rest = reward.copy();
            p.getInventory().add(rest);
            if (!rest.isEmpty()) p.drop(rest, false);
        }
        f.react(FairyEntity.Reaction.LEVEL_UP);
        return true;
    }

    /** Once a second: a fairy back with finds shows the first one above her head. */
    static void tickSecond(ServerPlayer p) {
        FairyData d = p.getData(FairyCompanion.FAIRY_DATA);
        for (FairyEntity f : FairyManager.all(p)) {
            FairyProfile q = d.profile(f.getProfileId());
            f.previewTrip(q == null || q.isAway() || q.finds().isEmpty() ? ItemStack.EMPTY : q.finds().getFirst());
        }
    }

    // ------------------------------------------------------------------ Treasure hunter

    /** Finds for one trip: the chain, each a roll of Minecraft's item rarity against what the area really holds. */
    static List<ItemStack> treasure(ServerLevel level, BlockPos at, int tier, RandomSource rnd) {
        Map<Rarity, List<ItemStack>> pool = sources(level, at, rnd);
        List<ItemStack> out = new ArrayList<>();
        if (pool.values().stream().allMatch(List::isEmpty)) return supplies(out,tier,rnd);
        double chance = 1.0;
        while (rnd.nextDouble() < chance && out.size() < 30) {
            double r = rnd.nextDouble();
            double[] o = ODDS[tier];
            Rarity want = r < o[2] ? Rarity.EPIC : r < o[2] + o[1] ? Rarity.RARE : r < o[2] + o[1] + o[0] ? Rarity.UNCOMMON : Rarity.COMMON;
            for (int i = want.ordinal(); i >= 0; i--) { // nothing that rare here: the next lower one
                List<ItemStack> l = pool.get(Rarity.values()[i]);
                if (!l.isEmpty()) { out.add(l.get(rnd.nextInt(l.size())).copy()); break; }
            }
            chance = out.size() == 1 ? CHAIN[tier][0] : chance - CHAIN[tier][1];
        }
        return supplies(out,tier,rnd);
    }

    // Even in a sparse area, the journey pays for a useful supply. Never roll a boss drop or ATM metal.
    static List<ItemStack> supplies(List<ItemStack> finds,int tier,RandomSource rnd) {
        if (Config.TREASURE_BONUS.get()) {
            List<Item> choices=switch(tier) {
                case 2 -> List.of(Items.EXPERIENCE_BOTTLE,Items.GOLD_INGOT,Items.EMERALD);
                case 3 -> List.of(Items.ENDER_PEARL,Items.AMETHYST_SHARD,Items.EXPERIENCE_BOTTLE);
                case 4 -> List.of(Items.GOLDEN_APPLE,Items.EMERALD,Items.BLAZE_ROD);
                default -> List.of(Items.DIAMOND,Items.GOLDEN_APPLE,Items.EXPERIENCE_BOTTLE);
            };
            int first=rnd.nextInt(choices.size());
            for (int i=0;i<choices.size();i++) {
                Item item=choices.get((first+i)%choices.size());
                ItemStack reward=new ItemStack(item,item==Items.EXPERIENCE_BOTTLE ? 2*tier
                        : item==Items.DIAMOND || item==Items.GOLDEN_APPLE ? 1 : tier);
                if (!reward.is(NEVER)) { finds.add(reward); break; }
            }
        }
        return merge(finds);
    }

    private static List<ItemStack> merge(List<ItemStack> in) {
        List<ItemStack> out = new ArrayList<>();
        for (ItemStack s : in) {
            boolean done = false;
            for (ItemStack o : out) if (ItemStack.isSameItemSameComponents(o, s) && o.getCount() + s.getCount() <= o.getMaxStackSize()) { o.grow(s.getCount()); done = true; break; }
            if (!done) out.add(s.copy());
        }
        return out;
    }

    /** What the 9×9 chunks around {@code at} could give, by rarity. Only loaded chunks; ATM metals and boss drops never. */
    static Map<Rarity, List<ItemStack>> sources(ServerLevel level, BlockPos at, RandomSource rnd) { return sources(level, at, rnd, false); }

    /** {@code moon}: for a full-moon gift (0.28.0), ATM metals and the never-found list are allowed; only iron is left out. */
    static Map<Rarity, List<ItemStack>> sources(ServerLevel level, BlockPos at, RandomSource rnd, boolean moon) {
        Map<Rarity, List<ItemStack>> pool = new EnumMap<>(Rarity.class);
        for (Rarity r : Rarity.values()) pool.put(r, new ArrayList<>());
        Set<Block> blocks = new HashSet<>();
        Set<EntityType<?>> mobs = new HashSet<>();
        Set<ResourceKey<LootTable>> chests = new HashSet<>();
        int cx = at.getX() >> 4, cz = at.getZ() >> 4;
        for (int i = 0; i < 600; i++) {
            int x = ((cx - 4) << 4) + rnd.nextInt(144), z = ((cz - 4) << 4) + rnd.nextInt(144);
            if (!level.hasChunk(x >> 4, z >> 4)) continue;
            int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
            int y = i % 2 == 0 ? top - rnd.nextInt(3) : level.getMinBuildHeight() + rnd.nextInt(Math.max(1, top - level.getMinBuildHeight()));
            BlockPos q = new BlockPos(x, y, z);
            BlockState s = level.getBlockState(q);
            if (s.is(Tags.Blocks.ORES) || s.is(BlockTags.LOGS) || s.is(BlockTags.FLOWERS) || s.is(BlockTags.SAPLINGS) || s.is(BlockTags.CROPS)
                    || s.is(net.minecraft.world.level.block.Blocks.RED_MUSHROOM) || s.is(net.minecraft.world.level.block.Blocks.BROWN_MUSHROOM) || s.is(BlockTags.LEAVES)) blocks.add(s.getBlock());
            if (i % 20 == 0) {
                for (MobCategory c : new MobCategory[]{MobCategory.MONSTER, MobCategory.CREATURE})
                    for (MobSpawnSettings.SpawnerData sd : level.getBiome(q).value().getMobSettings().getMobs(c).unwrap()) mobs.add(sd.type);
                for (Structure st : level.structureManager().getAllStructuresAt(q).keySet()) {
                    ResourceLocation id = level.registryAccess().registryOrThrow(Registries.STRUCTURE).getKey(st);
                    if (id != null) chests.addAll(chestTables(level, id));
                }
            }
        }
        for (Block b : blocks) {
            BlockState s = b.defaultBlockState();
            for (ItemStack it : Block.getDrops(s, level, at, null)) add(pool, it, moon);
        }
        for (EntityType<?> t : mobs) {
            if (t.is(Tags.EntityTypes.BOSSES) || !(t.create(level) instanceof LivingEntity e)) continue;
            try {
                e.moveTo(Vec3.atCenterOf(at));
                LootParams params = new LootParams.Builder(level).withParameter(LootContextParams.THIS_ENTITY, e)
                        .withParameter(LootContextParams.ORIGIN, e.position()).withParameter(LootContextParams.DAMAGE_SOURCE, level.damageSources().generic())
                        .create(LootContextParamSets.ENTITY);
                for (int k = 0; k < 3; k++) for (ItemStack it : level.getServer().reloadableRegistries().getLootTable(e.getLootTable()).getRandomItems(params)) add(pool, it, moon);
            } catch (RuntimeException ex) {
                com.mojang.logging.LogUtils.getLogger().debug("Treasure hunter skipped the drops of {}", t, ex);
            } finally { e.discard(); }
        }
        for (ResourceKey<LootTable> k : chests) {
            LootTable table = level.getServer().reloadableRegistries().getLootTable(k);
            LootParams params = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(at)).create(LootContextParamSets.CHEST);
            for (int n = 0; n < 2; n++) for (ItemStack it : table.getRandomItems(params)) add(pool, it, moon);
        }
        return pool;
    }

    private static final TagKey<Item> NEVER = TagKey.create(Registries.ITEM, FairyCompanion.id("never_found"));

    private static void add(Map<Rarity, List<ItemStack>> pool, ItemStack it, boolean moon) {
        if (it.isEmpty() || it.is(Items.NETHER_STAR) || it.is(Items.DRAGON_EGG)) return;
        if (moon) { if (FairyWishes.isIron(it)) return; } // she won't carry the icky stuff
        else if (it.is(NEVER) || BuiltInRegistries.ITEM.getKey(it.getItem()).getNamespace().equals("allthemodium")) return; // ATM metals are Fetch's job
        pool.get(it.getRarity()).add(it.copyWithCount(Math.min(it.getCount(), 4)));
    }

    /** Chest loot tables of a structure: vanilla ones by name, modded ones by the usual "chests/<name>" path if it exists. */
    private static List<ResourceKey<LootTable>> chestTables(ServerLevel level, ResourceLocation structure) {
        String p = structure.getPath();
        List<String> names = new ArrayList<>();
        if (p.startsWith("village")) names.add("chests/village/village_" + (p.contains("_") ? p.substring(p.indexOf('_') + 1) : "plains") + "_house");
        else if (p.startsWith("mineshaft")) names.add("chests/abandoned_mineshaft");
        else if (p.equals("desert_pyramid")) names.add("chests/desert_pyramid");
        else if (p.equals("jungle_pyramid")) names.add("chests/jungle_temple");
        else if (p.startsWith("ruined_portal")) names.add("chests/ruined_portal");
        else if (p.startsWith("shipwreck")) { names.add("chests/shipwreck_supply"); names.add("chests/shipwreck_treasure"); }
        else if (p.startsWith("ocean_ruin")) names.add("chests/underwater_ruin_small");
        else if (p.equals("igloo")) names.add("chests/igloo_chest");
        else if (p.equals("pillager_outpost")) names.add("chests/pillager_outpost");
        else if (p.equals("stronghold")) names.add("chests/stronghold_corridor");
        else if (p.equals("mansion")) names.add("chests/woodland_mansion");
        else if (p.startsWith("trail_ruins")) names.add("archaeology/trail_ruins_common");
        else if (p.equals("ancient_city")) names.add("chests/ancient_city");
        else if (p.equals("bastion_remnant")) names.add("chests/bastion_other");
        else if (p.equals("fortress")) names.add("chests/nether_bridge");
        else if (p.equals("end_city")) names.add("chests/end_city_treasure");
        else names.add("chests/" + p);
        List<ResourceKey<LootTable>> out = new ArrayList<>();
        for (String n : names) {
            ResourceKey<LootTable> k = ResourceKey.create(Registries.LOOT_TABLE, ResourceLocation.fromNamespaceAndPath(structure.getNamespace(), n));
            if (level.getServer().reloadableRegistries().getLootTable(k) != LootTable.EMPTY) out.add(k);
        }
        return out;
    }

    // ------------------------------------------------------------------ Fetch

    private static final TagKey<Item> INGOTS = TagKey.create(Registries.ITEM,ResourceLocation.fromNamespaceAndPath("c","ingots"));
    private static final TagKey<Item> FETCH_MATERIALS = TagKey.create(Registries.ITEM,FairyCompanion.id("fetch_materials"));

    /** The three special ingots of Allthemodium. */
    static boolean atmIngot(ResourceLocation key) {
        return "allthemodium".equals(key.getNamespace()) && switch (key.getPath()) {
            case "allthemodium_ingot","vibranium_ingot","unobtainium_ingot" -> true;
            default -> false;
        };
    }
    /**
     * The gamble, equal odds each: 0 she lost it, 1 only your item comes back, 2 to 4 that many in all.
     * 2.0.3: back from a sure gain of 1 to 3, and the same for every material, Allthemodium's ingots included.
 */
    static int fetchRoll(RandomSource random) { return random.nextInt(5); }

    /** A sample must be a plain material. Never duplicate the contents or modifications of a stack. */
    static boolean fetchable(ServerLevel level, BlockPos at, ItemStack held) {
        if (held.isEmpty() || held.getMaxStackSize()<2 || held.isDamageableItem()
                || !held.getComponentsPatch().isEmpty()
                || held.has(DataComponents.CONTAINER) || held.has(DataComponents.BUNDLE_CONTENTS)
                || held.has(DataComponents.BLOCK_ENTITY_DATA) || held.has(DataComponents.CUSTOM_DATA)) return false;
        if (held.is(NEVER) || held.getItem() == Items.NETHER_STAR || held.getItem() == Items.DRAGON_EGG) return false;
        if (held.is(INGOTS) || atmIngot(BuiltInRegistries.ITEM.getKey(held.getItem()))) return Config.FETCH_INGOTS.get();
        if (held.is(FETCH_MATERIALS)) return true;
        boolean natural = held.is(Tags.Items.ORES) || held.is(Tags.Items.RAW_MATERIALS) || held.is(Tags.Items.GEMS) || held.is(ItemTags.LOGS)
                || held.is(Tags.Items.STONES) || held.is(Tags.Items.COBBLESTONES) || held.is(ItemTags.DIRT) || held.is(ItemTags.SAND)
                || held.is(ItemTags.FLOWERS) || held.is(ItemTags.SAPLINGS) || held.is(Tags.Items.CROPS) || held.is(Tags.Items.SEEDS)
                || held.is(Tags.Items.MUSHROOMS) || held.is(Tags.Items.BONES) || held.is(Tags.Items.STRINGS) || held.is(Tags.Items.GUNPOWDERS)
                || held.is(Tags.Items.FEATHERS) || held.is(Tags.Items.LEATHERS) || held.is(Items.ROTTEN_FLESH) || held.is(Tags.Items.ENDER_PEARLS)
                || held.is(Tags.Items.SLIME_BALLS);
        if (!natural) {
            for (List<ItemStack> l:sources(level,at,level.random).values())
                for (ItemStack s:l) if (ItemStack.isSameItemSameComponents(s,held)) return true;
            return false;
        }
        boolean nether = held.is(Tags.Items.ORES_IN_GROUND_NETHERRACK) || held.is(Items.ANCIENT_DEBRIS) || held.is(Items.QUARTZ) || held.is(Items.NETHER_QUARTZ_ORE);
        boolean end = held.is(Items.END_STONE) || held.is(Items.CHORUS_FRUIT);
        var dim = level.dimension();
        if (nether && dim != net.minecraft.world.level.Level.NETHER) return false;
        if (end && dim != net.minecraft.world.level.Level.END) return false;
        return true;
    }
}
