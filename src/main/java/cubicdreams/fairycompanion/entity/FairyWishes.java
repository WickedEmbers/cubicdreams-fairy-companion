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
 * Taming as a guessing game (0.24.0): a released wild fairy asks for something from a group she likes ("bring me...
 * something sweet!"), never the same group twice. Anything in that group counts; she ponders it and likes it most of the time.
 * Something from another group she likes is a long shot ("Hm... shiny. Fine."). Anything else she refuses. Iron makes her
 * sneeze and fly off. A Fairy Treat always works. Each group is an item tag {@code cubicdreams_fairy_companion:likes/<group>}, so a data
 * pack can add to it; iron never belongs in one. Replaces 0.23.0's wishes from nearby plants (no area scan any more).
 */
public final class FairyWishes {
    private FairyWishes() {}

    public enum Group {
        FLOWERS(Items.POPPY), SWEETS(Items.SUGAR), FRUIT(Items.APPLE), SHINY(Items.GOLD_NUGGET), SEEDS(Items.WHEAT_SEEDS);

        public final TagKey<Item> tag;
        private final Item fallback;

        Group(Item fallback) {
            this.tag = TagKey.create(Registries.ITEM, FairyCompanion.id("likes/" + key()));
            this.fallback = fallback;
        }

        public String key() { return name().toLowerCase(Locale.ROOT); }

        public boolean has(ItemStack s) { return !s.isEmpty() && s.is(tag) && !isIron(s) && !s.is(Items.WITHER_ROSE); } // a wither rose is in the vanilla flower tag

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
    public static boolean isIron(ItemStack s) {
        if (s.isEmpty()) return false;
        if (s.is(net.neoforged.neoforge.common.Tags.Items.INGOTS_IRON) || s.is(net.neoforged.neoforge.common.Tags.Items.NUGGETS_IRON)
                || s.is(net.neoforged.neoforge.common.Tags.Items.STORAGE_BLOCKS_IRON) || s.is(net.neoforged.neoforge.common.Tags.Items.RAW_MATERIALS_IRON)
                || s.is(net.neoforged.neoforge.common.Tags.Items.ORES_IRON)) return true;
        String path = BuiltInRegistries.ITEM.getKey(s.getItem()).getPath();
        return path.contains("iron") || path.startsWith("chainmail_") || path.equals("anvil") || path.endsWith("_anvil") || path.equals("bucket") || path.endsWith("_bucket")
                || path.equals("shears") || path.equals("compass") || path.equals("minecart") || path.endsWith("_minecart") || path.equals("cauldron") || path.equals("hopper");
    }

    /** A group not asked yet in this taming (any, if all were). */
    public static Group pick(List<String> asked, RandomSource random) {
        List<Group> fresh = java.util.Arrays.stream(Group.values()).filter(g -> !asked.contains(g.key())).toList();
        List<Group> from = fresh.isEmpty() ? List.of(Group.values()) : fresh;
        return from.get(random.nextInt(from.size()));
    }
}
