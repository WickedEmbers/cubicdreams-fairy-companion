package cubicdreams.fairycompanion.entity;

import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

/**
 * 1.1.0 (): riddles a wild fairy may ask instead of one wish (1 in 3 befriendings).
 * Riddle N's question is {@code riddle.cubicdreams_fairy_companion.N}; its answer is {@link #ANSWERS}[N]. She shows the answer and two
 * other riddles' answers in her thought bubble, one after another; you click her while the right one shows.
 */
public final class FairyRiddles {
    private FairyRiddles() {}

    public static final Item[] ANSWERS = {Items.EGG, Items.APPLE, Items.BUCKET, Items.FEATHER, Items.TORCH, Items.CARROT, Items.CLOCK,
            Items.COMPASS, Items.SNOWBALL, Items.BONE, Items.BOOK, Items.CAKE, Items.HONEY_BOTTLE, Items.MILK_BUCKET, Items.BELL, Items.MAP,
            Items.STRING, Items.PUMPKIN, Items.SHEARS, Items.OAK_BOAT, Items.BREAD, Items.SLIME_BALL, Items.GLOW_BERRIES, Items.POPPY,
            Items.DIAMOND, Items.WHITE_WOOL, Items.COOKIE, Items.ENDER_PEARL, Items.SADDLE, Items.LANTERN, Items.FISHING_ROD};

    public static int count() { return ANSWERS.length; }

    /** A riddle and its three shown answers, the right one at {@code right}. */
    public record Riddle(int index, List<Item> shown, int right) {}

    public static Riddle pick(RandomSource r) {
        int i = r.nextInt(ANSWERS.length);
        List<Item> shown = new ArrayList<>();
        while (shown.size() < 2) { Item o = ANSWERS[r.nextInt(ANSWERS.length)]; if (o != ANSWERS[i] && !shown.contains(o)) shown.add(o); }
        int right = r.nextInt(3);
        shown.add(right, ANSWERS[i]);
        return new Riddle(i, shown, right);
    }
}
