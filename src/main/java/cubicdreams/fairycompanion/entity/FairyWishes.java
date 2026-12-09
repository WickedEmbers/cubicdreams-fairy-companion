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

    /** Anything made of iron (by name or common tag): fairies can't stand it. */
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

    public static boolean isIron(ItemStack s) {
        if (s.isEmpty()) return false;
        if (s.is(net.neoforged.neoforge.common.Tags.Items.INGOTS_IRON) || s.is(net.neoforged.neoforge.common.Tags.Items.NUGGETS_IRON)
                || s.is(net.neoforged.neoforge.common.Tags.Items.STORAGE_BLOCKS_IRON) || s.is(net.neoforged.neoforge.common.Tags.Items.RAW_MATERIALS_IRON)
                || s.is(net.neoforged.neoforge.common.Tags.Items.ORES_IRON)) return true;
        String path = BuiltInRegistries.ITEM.getKey(s.getItem()).getPath();
        return path.contains("iron") || path.startsWith("chainmail_") || path.equals("anvil") || path.endsWith("_anvil") || path.equals("bucket") || path.endsWith("_bucket")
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

    /**
     * This round's wishes (0.28.0): up to {@link #LIST} items of the group, at most one of each kind while there are
     * enough kinds, never iron, never {@code never_wish}, never one of {@code skip} (gifts that won a round lately).
 */
    public static List<String> wishList(Group g, java.util.Collection<String> skip, RandomSource random) {
        List<Item> pool = new java.util.ArrayList<>(g.items().stream()
                .filter(i -> !new ItemStack(i).is(NEVER_WISH) && !skip.contains(BuiltInRegistries.ITEM.getKey(i).toString())).toList());
        if (pool.isEmpty()) pool.addAll(g.items());
        java.util.Collections.shuffle(pool, new java.util.Random(random.nextLong()));
        List<String> out = new java.util.ArrayList<>();
        java.util.Set<String> kinds = new java.util.HashSet<>();
        for (Item i : pool) if (out.size() < LIST && kinds.add(kind(i))) out.add(BuiltInRegistries.ITEM.getKey(i).toString());
        for (Item i : pool) { // fewer kinds than wishes (dyes are all one kind): fill up with the rest
            String id = BuiltInRegistries.ITEM.getKey(i).toString();
            if (out.size() < LIST && !out.contains(id)) out.add(id);
        }
        return out;
    }

    /** A group not asked yet in this taming (any, if all were). */
    public static Group pick(List<String> asked, RandomSource random) {
        List<Group> fresh = java.util.Arrays.stream(Group.values()).filter(g -> !asked.contains(g.key())).toList();
        List<Group> from = fresh.isEmpty() ? List.of(Group.values()) : fresh;
        return from.get(random.nextInt(from.size()));
    }
}
