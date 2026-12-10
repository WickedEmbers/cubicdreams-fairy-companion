package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.FairyCompanion;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;
import java.util.Locale;

/**
 * Befriending (0.24.0; 0.25.0 "path 1"; 0.28.0 lists): each round a released wild fairy names a group ("something soft!")
 * and wishes for exactly {@link #LIST} items of it, shown one after another in her thought bubble. Only those count. One item
 * in one of her lists is her love (befriended on the spot). Each group is an item tag {@code cubicdreams_fairy_companion:likes/<group>}
 * built on vanilla and NeoForge tags, so other mods extend it and a data pack can add to it (no name matching, no scanning); iron never belongs in one. Items in {@code cubicdreams_fairy_companion:never_wish} are never wished for, and the last gifts that
 * won a round (fairies gossip) are left out of new lists.
 */
public final class FairyWishes {
    private FairyWishes() {}

    public enum Group {
        FLOWERS(Items.POPPY), SWEETS(Items.SUGAR), FRUIT(Items.APPLE), SHINY(Items.DIAMOND), SEEDS(Items.WHEAT_SEEDS),
        COLOURFUL(Items.RED_DYE), SOFT(Items.WHITE_WOOL), GOLDEN(Items.GOLD_NUGGET); // the last three: 0.25.0

        public final TagKey<Item> tag;
        private final Item fallback;

        Group(Item fallback) {
            this.tag = TagKey.create(Registries.ITEM, FairyCompanion.id("likes/" + key()));
            this.fallback = fallback;
        }

        public String key() { return name().toLowerCase(Locale.ROOT); }

        public boolean has(ItemStack s) { return !s.isEmpty() && s.is(tag) && !isIron(s) && !s.is(Items.WITHER_ROSE) && !handsOff(s); } // a wither rose is in the vanilla flower tag

        /** Everything in the group (the tag), for the thought bubble; the fallback if the tag is empty. */
        public List<Item> items() {
            List<Item> l = BuiltInRegistries.ITEM.getTag(tag).map(t -> t.stream().map(h -> h.value()).filter(i -> has(new ItemStack(i))).toList()
).orElse(List.of());
            return l.isEmpty() ? List.of(fallback) : l;
        }

        /** An example for the thought bubble, changing every couple of seconds. */
        public ItemStack example(RandomSource random) {
            List<Item> l = items();
            return new ItemStack(l.get(random.nextInt(l.size())));
        }

        public static Group byKey(String k) {
            for (Group g : values()) if (g.key().equals(k)) return g;
            return null;
        }
    }

    /** The group she likes that this item is in, or null. */
    public static Group groupOf(ItemStack s) {
        for (Group g : Group.values()) if (g.has(s)) return g;
        return null;
    }

    /**
     * 0.33.0: items on the {@code general.handsOff} list (Mystical Agriculture's seeds by default) are never planted,
     * eaten, wished for or taken as treats, even when another mod puts them in a tag fairies like.
 */
    public static boolean handsOff(ItemStack s) {
        if (s.isEmpty()) return false;
        var id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(s.getItem());
        for (String e : cubicdreams.fairycompanion.Config.HANDS_OFF.get()) {
            if (e.startsWith("#")) {
                var t = net.minecraft.resources.ResourceLocation.tryParse(e.substring(1));
                if (t != null && s.is(TagKey.create(Registries.ITEM, t))) return true;
            } else if (e.contains(":") ? e.equals(id.toString()) : e.equals(id.getNamespace())) return true;
        }
        return false;
    }

    /**
     * Anything made of iron (common tags, or "iron" as a whole word in its id: 0.39.1: not "environment" or "ironwood"):
     * fairies can't stand it.
 */
    public static boolean isIron(ItemStack s) {
        if (s.isEmpty()) return false;
        if (s.is(net.neoforged.neoforge.common.Tags.Items.INGOTS_IRON) || s.is(net.neoforged.neoforge.common.Tags.Items.NUGGETS_IRON)
                || s.is(net.neoforged.neoforge.common.Tags.Items.STORAGE_BLOCKS_IRON) || s.is(net.neoforged.neoforge.common.Tags.Items.RAW_MATERIALS_IRON)
                || s.is(net.neoforged.neoforge.common.Tags.Items.ORES_IRON)) return true;
        String path = BuiltInRegistries.ITEM.getKey(s.getItem()).getPath();
        return java.util.Arrays.asList(path.split("[_/.]")).contains("iron") || path.startsWith("chainmail_") || path.equals("anvil") || path.endsWith("_anvil") || path.equals("bucket") || path.endsWith("_bucket")
                || path.equals("shears") || path.equals("compass") || path.equals("minecart") || path.endsWith("_minecart") || path.equals("cauldron") || path.equals("hopper");
    }

    /** Iron pieces a player wears or holds (0.26.0): head, chest, legs, feet and both hands, 0 to 6. */
    public static int ironPieces(net.minecraft.world.entity.player.Player p) {
        if (!cubicdreams.fairycompanion.Config.IRON_BOTHERS.get()) return 0;
        int n = 0;
        for (net.minecraft.world.entity.EquipmentSlot s : net.minecraft.world.entity.EquipmentSlot.values())
            if (s.getType() != net.minecraft.world.entity.EquipmentSlot.Type.ANIMAL_ARMOR && isIron(p.getItemBySlot(s))) n++;
        return n;
    }

    /** How far wild fairies stay from that player: 2 blocks, plus 2 per iron piece (0 with none). */
    public static double ironDistance(net.minecraft.world.entity.player.Player p) {
        int n = ironPieces(p);
        return n == 0 ? 0 : 2 + 2 * n;
    }

    /** How many items she wishes for in a round (0.28.0). */
    public static final int LIST = 5;
    public static final TagKey<Item> NEVER_WISH = TagKey.create(Registries.ITEM, FairyCompanion.id("never_wish"));
    private static final java.util.regex.Pattern COLOURS = java.util.regex.Pattern.compile(
            "(white|light_gray|gray|black|brown|red|orange|yellow|lime|green|cyan|light_blue|blue|purple|magenta|pink)_|_(white|light_gray|gray|black|brown|red|orange|yellow|lime|green|cyan|light_blue|blue|purple|magenta|pink)$");

    /** What kind of thing an item is, for variety: "light_blue_wool" and "red_wool" are both "wool". */
    static String kind(Item i) {
        var k = BuiltInRegistries.ITEM.getKey(i);
        return k.getNamespace() + ":" + COLOURS.matcher(k.getPath()).replaceAll("");
    }

    // ------------------------------------------------------------------ 0.39.1: kinds you've had before

    /** Groups that need a whole tag as one kind ("any wool counts"): group, then kind name and its tag or item list. */
    private static TagKey<Item> tag(String id) { return TagKey.create(Registries.ITEM, net.minecraft.resources.ResourceLocation.parse(id)); }
    private static final List<java.util.Map.Entry<String, TagKey<Item>>> SOFT_KINDS = List.of(
            java.util.Map.entry("wool", tag("minecraft:wool")), java.util.Map.entry("carpet", tag("minecraft:wool_carpets")),
            java.util.Map.entry("bed", tag("minecraft:beds")), java.util.Map.entry("string", tag("c:strings")),
            java.util.Map.entry("feather", tag("c:feathers")), java.util.Map.entry("leather", tag("c:leathers")));
    private static final List<java.util.Map.Entry<String, TagKey<Item>>> GOLDEN_KINDS = List.of(
            java.util.Map.entry("gold_ore", tag("c:ores/gold")), java.util.Map.entry("raw_gold", tag("c:raw_materials/gold")),
            java.util.Map.entry("gold_ingot", tag("c:ingots/gold")), java.util.Map.entry("gold_block", tag("c:storage_blocks/gold")),
            java.util.Map.entry("raw_gold_block", tag("c:storage_blocks/raw_gold")));
    private static final List<java.util.Map.Entry<String, TagKey<Item>>> SHINY_KINDS = List.of(
            java.util.Map.entry("gold_nugget", tag("c:nuggets/gold")), java.util.Map.entry("gold_ingot", tag("c:ingots/gold")),
            java.util.Map.entry("copper_ingot", tag("c:ingots/copper")), java.util.Map.entry("quartz", tag("c:gems/quartz")),
            java.util.Map.entry("amethyst", tag("c:gems/amethyst")), java.util.Map.entry("emerald", tag("c:gems/emerald")),
            java.util.Map.entry("diamond", tag("c:gems/diamond")), java.util.Map.entry("lapis", tag("c:gems/lapis")));

    /**
     * What kind of wish an item answers (0.39.1): any wool is "wool", any bed "bed", any red dye "red", any golden sword or
     * pickaxe "golden tool". Otherwise the item without its colour ("red_tulip" and "pink_tulip" are both "tulip").
 */
    public static String kindOf(Group g, Item i) {
        ItemStack s = new ItemStack(i);
        var kinds = g == Group.SOFT ? SOFT_KINDS : g == Group.GOLDEN ? GOLDEN_KINDS : g == Group.SHINY ? SHINY_KINDS : List.<java.util.Map.Entry<String, TagKey<Item>>>of();
        for (var e : kinds) if (s.is(e.getValue())) return e.getKey();
        if (g == Group.COLOURFUL) {
            net.minecraft.world.item.DyeColor c = net.minecraft.world.item.DyeColor.getColor(s);
            if (c != null) return "dye_" + c.getName();
        }
        if (g == Group.GOLDEN && i instanceof net.minecraft.world.item.ArmorItem) return "golden_armour";
        if (g == Group.GOLDEN && i instanceof net.minecraft.world.item.TieredItem) return "golden_tool";
        return kind(i);
    }

    /** Whether this item answers that wish (the same kind in her group). */
    public static boolean answers(Group g, Item gift, String wish) {
        var w = net.minecraft.resources.ResourceLocation.tryParse(wish);
        if (w == null || !BuiltInRegistries.ITEM.containsKey(w)) return false;
        return kindOf(g, gift).equals(kindOf(g, BuiltInRegistries.ITEM.get(w)));
    }

    /** The easiest vanilla kinds of each group, easiest first: they fill a list when you've had fewer than {@link #LIST} kinds. */
    private static List<Item> easiest(Group g) {
        return switch (g) {
            case FLOWERS -> List.of(Items.POPPY, Items.DANDELION, Items.OXEYE_DAISY, Items.AZURE_BLUET, Items.CORNFLOWER, Items.RED_TULIP, Items.ALLIUM,
                    Items.BLUE_ORCHID, Items.LILY_OF_THE_VALLEY, Items.SUNFLOWER, Items.LILAC, Items.ROSE_BUSH, Items.PEONY);
            case SWEETS -> List.of(Items.SUGAR, Items.HONEY_BOTTLE, Items.COOKIE, Items.PUMPKIN_PIE, Items.HONEYCOMB, Items.CAKE);
            case FRUIT -> List.of(Items.APPLE, Items.SWEET_BERRIES, Items.MELON_SLICE, Items.GLOW_BERRIES);
            case SHINY -> List.of(Items.COPPER_INGOT, Items.LAPIS_LAZULI, Items.GOLD_NUGGET, Items.QUARTZ, Items.AMETHYST_SHARD, Items.GLOWSTONE_DUST,
                    Items.EMERALD, Items.GOLD_INGOT, Items.DIAMOND, Items.PRISMARINE_CRYSTALS);
            case SEEDS -> List.of(Items.WHEAT_SEEDS, Items.BEETROOT_SEEDS, Items.PUMPKIN_SEEDS, Items.MELON_SEEDS, Items.COCOA_BEANS, Items.TORCHFLOWER_SEEDS);
            case COLOURFUL -> List.of(Items.WHITE_DYE, Items.RED_DYE, Items.YELLOW_DYE, Items.BLACK_DYE, Items.BLUE_DYE, Items.GREEN_DYE, Items.LIGHT_GRAY_DYE,
                    Items.ORANGE_DYE, Items.PINK_DYE, Items.BROWN_DYE, Items.LIGHT_BLUE_DYE, Items.PURPLE_DYE, Items.MAGENTA_DYE, Items.LIME_DYE, Items.GRAY_DYE, Items.CYAN_DYE);
            case SOFT -> List.of(Items.WHITE_WOOL, Items.STRING, Items.FEATHER, Items.WHITE_CARPET, Items.LEATHER, Items.WHITE_BED);
            case GOLDEN -> List.of(Items.RAW_GOLD, Items.GOLD_ORE, Items.GOLD_INGOT, Items.GOLDEN_CARROT, Items.GLISTERING_MELON_SLICE, Items.GOLDEN_SWORD,
                    Items.GOLDEN_HELMET, Items.CLOCK, Items.GOLDEN_APPLE, Items.LIGHT_WEIGHTED_PRESSURE_PLATE, Items.GOLD_BLOCK, Items.BELL);
        };
    }

    /** Whether the player has had this item: picked up, crafted or smelted, mined, or carries it now. */
    public static boolean hadBefore(net.minecraft.server.level.ServerPlayer p, Item i) {
        var st = p.getStats();
        if (st.getValue(net.minecraft.stats.Stats.ITEM_PICKED_UP.get(i)) > 0 || st.getValue(net.minecraft.stats.Stats.ITEM_CRAFTED.get(i)) > 0) return true;
        if (i instanceof net.minecraft.world.item.BlockItem b && st.getValue(net.minecraft.stats.Stats.BLOCK_MINED.get(b.getBlock())) > 0) return true;
        return p.getInventory().contains(new ItemStack(i));
    }

    /** The kinds of this group the player has had, each with the items of it they've had. */
    public static java.util.Map<String, List<Item>> hadKinds(Group g, @org.jetbrains.annotations.Nullable net.minecraft.server.level.ServerPlayer p) {
        java.util.Map<String, List<Item>> out = new java.util.LinkedHashMap<>();
        if (p == null) return out;
        for (Item i : g.items()) {
            if (new ItemStack(i).is(NEVER_WISH) || !hadBefore(p, i)) continue;
            out.computeIfAbsent(kindOf(g, i), k -> new java.util.ArrayList<>()).add(i);
        }
        return out;
    }

    /** How many kinds of a group the player must have had before she asks for it (0.39.1). */
    public static final int KNOWN_KINDS = 2;

    /**
     * This round's wishes (0.39.1): {@link #LIST} kinds of the group, the ones you've had first (shown as an item of it you've
     * had), the gaps filled with the easiest vanilla kinds, never a kind that recently won a round ({@code skip}, fairies gossip),
     * never iron or {@code never_wish}. Any item of a wished kind counts ({@link #answers}).
 */
    public static List<String> wishList(Group g, @org.jetbrains.annotations.Nullable net.minecraft.server.level.ServerPlayer p, java.util.Collection<String> skip, RandomSource random) {
        java.util.Set<String> skipKinds = new java.util.HashSet<>();
        for (String id : skip) {
            var rl = net.minecraft.resources.ResourceLocation.tryParse(id);
            if (rl != null && BuiltInRegistries.ITEM.containsKey(rl)) skipKinds.add(kindOf(g, BuiltInRegistries.ITEM.get(rl)));
        }
        java.util.Random r = new java.util.Random(random.nextLong());
        List<String> out = new java.util.ArrayList<>();
        java.util.Set<String> kinds = new java.util.HashSet<>();
        var had = new java.util.ArrayList<>(hadKinds(g, p).entrySet());
        java.util.Collections.shuffle(had, r);
        for (int pass = 0; pass < 2; pass++) { // gossip: skipped kinds only if nothing else is left
            for (var e : had) if (out.size() < LIST && (pass == 1 || !skipKinds.contains(e.getKey())) && kinds.add(e.getKey()))
                out.add(BuiltInRegistries.ITEM.getKey(e.getValue().get(r.nextInt(e.getValue().size()))).toString());
            for (Item i : easiest(g)) {
                String k = kindOf(g, i);
                if (out.size() < LIST && g.has(new ItemStack(i)) && !new ItemStack(i).is(NEVER_WISH) && (pass == 1 || !skipKinds.contains(k)) && kinds.add(k))
                    out.add(BuiltInRegistries.ITEM.getKey(i).toString());
            }
        }
        for (Item i : g.items()) { // a data pack emptied the easy ones: anything of the group
            String k = kindOf(g, i);
            if (out.size() < LIST && kinds.add(k)) out.add(BuiltInRegistries.ITEM.getKey(i).toString());
        }
        return out;
    }

    /** For tests and old callers: a list as if the player had nothing yet. */
    public static List<String> wishList(Group g, java.util.Collection<String> skip, RandomSource random) { return wishList(g, null, skip, random); }

    /**
     * A group not asked yet in this befriending (0.39.1): only one you've had at least {@link #KNOWN_KINDS} kinds of; if none
     * qualifies, the one(s) you've had most kinds of. Any group once all were asked.
 */
    public static Group pick(List<String> asked, @org.jetbrains.annotations.Nullable net.minecraft.server.level.ServerPlayer p, RandomSource random) {
        List<Group> fresh = java.util.Arrays.stream(Group.values()).filter(g -> !asked.contains(g.key())).toList();
        List<Group> from = fresh.isEmpty() ? List.of(Group.values()) : fresh;
        if (p == null) return from.get(random.nextInt(from.size()));
        java.util.Map<Group, Integer> n = new java.util.EnumMap<>(Group.class);
        for (Group g : from) n.put(g, hadKinds(g, p).size());
        List<Group> known = from.stream().filter(g -> n.get(g) >= KNOWN_KINDS).toList();
        if (known.isEmpty()) { // a newcomer: the groups they've had most of, never golden or shiny things yet
            List<Group> early = from.stream().filter(g -> g != Group.GOLDEN && g != Group.SHINY).toList();
            List<Group> among = early.isEmpty() ? from : early;
            int best = among.stream().mapToInt(n::get).max().orElse(0);
            known = among.stream().filter(g -> n.get(g) == best).toList();
        }
        return known.get(random.nextInt(known.size()));
    }

    public static Group pick(List<String> asked, RandomSource random) { return pick(asked, null, random); }
}
