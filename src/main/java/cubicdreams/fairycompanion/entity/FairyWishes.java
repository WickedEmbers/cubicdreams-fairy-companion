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
 * Taming (0.24.0; 0.25.0 "path 1", no dice): each round a released wild fairy likes one group and dislikes another, and
 * says which group she wants ("bring me... something soft!"), never the same group twice. Anything in the liked group wins the
 * round, and one item in it is her love (tamed on the spot). Each group is an item tag {@code cubicdreams_fairy_companion:likes/<group>}
 * built on vanilla and NeoForge tags, so other mods extend it and a data pack can add to it (no name matching, no scanning); iron never belongs in one and is always disliked. Replaces 0.23.0's wishes from nearby plants.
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

    /** Another group than this one (her disliked group for the round). */
    public static Group other(Group not, RandomSource random) {
        Group[] all = Group.values();
        Group g = all[random.nextInt(all.length - 1)];
        return g.ordinal() >= not.ordinal() ? all[g.ordinal() + 1] : g;
    }

    /** A group not asked yet in this taming (any, if all were). */
    public static Group pick(List<String> asked, RandomSource random) {
        List<Group> fresh = java.util.Arrays.stream(Group.values()).filter(g -> !asked.contains(g.key())).toList();
        List<Group> from = fresh.isEmpty() ? List.of(Group.values()) : fresh;
        return from.get(random.nextInt(from.size()));
    }
}
