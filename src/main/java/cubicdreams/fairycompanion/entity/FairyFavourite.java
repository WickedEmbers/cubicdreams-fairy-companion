package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.Config;
import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.FairyProfile;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.UUID;

/**
 * Her favourite thing (0.27.0, sweep expansion): a tamed fairy keeps the item she loved while you tamed her. Fairies from
 * before 0.27.0 get one picked once from the taming groups (fixed by her id, then saved). Giving it to her makes her much
 * happier (+15) and refills some sparkle, at most once every 10 minutes; in between she beams and gives it back. Off with
 * {@code personality.favourites}.
 */
public final class FairyFavourite {
    private FairyFavourite() {}

    /** Profile extras: the item id, and the game time she last got it. */
    public static final String KEY = "favourite", AT = "favouriteAt";
    /** Ticks between two favourite gifts that count (10 minutes). */
    public static final long WAIT = 12000;
    public static final int JOY = 15;
    public static final float SPARKLE = 25F;

    public static boolean on() { return Config.FAVOURITES.get(); }

    /** Her favourite item id; picked and saved now if she has none yet. "" when favourites are off. */
    public static String of(ServerPlayer p, FairyProfile q) {
        if (!on()) return "";
        String id = q.extra(KEY);
        if (!id.isEmpty() && !handsOffId(id)) return id; // 0.33.0: one picked before the hands-off list is picked again
        String picked = pickFor(q.id());
        FairyManager.updateFairy(p, q.id(), x -> x.withExtra(KEY, picked));
        return picked;
    }

    /** One item from one of the taming groups, the same every time for this id. */
    public static String pickFor(UUID id) {
        RandomSource r = RandomSource.create(id.getMostSignificantBits() ^ id.getLeastSignificantBits());
        FairyWishes.Group[] all = FairyWishes.Group.values();
        return key(all[r.nextInt(all.length)].example(r));
    }

    private static boolean handsOffId(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        return rl != null && BuiltInRegistries.ITEM.containsKey(rl) && FairyWishes.handsOff(new ItemStack(BuiltInRegistries.ITEM.get(rl)));
    }

    public static String key(ItemStack s) { return BuiltInRegistries.ITEM.getKey(s.getItem()).toString(); }

    /** The item's display name, for the menu and Jade ("" if unknown). */
    public static Component name(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        if (rl == null || !BuiltInRegistries.ITEM.containsKey(rl)) return Component.empty();
        return new ItemStack(BuiltInRegistries.ITEM.get(rl)).getHoverName();
    }

    public static boolean isFavourite(ServerPlayer p, FairyProfile q, ItemStack s) {
        return on() && !s.isEmpty() && key(s).equals(of(p, q));
    }

    /** Whether she would enjoy it fully now (not within 10 minutes of the last one). */
    public static boolean ready(FairyProfile q, long now) {
        String at = q.extra(AT);
        if (at.isEmpty()) return true;
        try { long t = Long.parseLong(at); return now - t >= WAIT || now < t; } catch (NumberFormatException e) { return true; }
    }

    /**
     * You give her her favourite. Ready: one is taken, +15 happiness, +25 sparkle (not while exhausted after Rekindle), hearts
     * and a happy line. Not ready: she beams, says so and you keep it. Returns true when handled.
 */
    public static boolean give(ServerPlayer p, FairyEntity f, FairyProfile q, ItemStack stack) {
        long now = p.server.overworld().getGameTime();
        if (!ready(q, now)) {
            f.playSound(FairyCompanion.SOUND_GIGGLE.get(), 0.5F, 1.5F);
            p.displayClientMessage(WildFairyEntity.line(p.getRandom(), "favourite_again", f.getDisplayName()), true);
            return true;
        }
        boolean tired = FairySpells.exhausted(q, now);
        if (stack.is(Items.HONEY_BOTTLE) && !p.getAbilities().instabuild) p.getInventory().placeItemBackInInventory(new ItemStack(Items.GLASS_BOTTLE));
        String what = stack.getHoverName().getString();
        stack.consume(1, p);
        FairyManager.updateFairy(p, q.id(), x -> (tired ? x : x.withSparkle(x.currentSparkle() + SPARKLE))
                .withHappiness(Math.min(100, x.happiness() + JOY)).withExtra(AT, Long.toString(now)));
        if (p.level() instanceof net.minecraft.server.level.ServerLevel sl)
            cubicdreams.fairycompanion.entity.FairyFx.particles(sl, ParticleTypes.HEART, f.getX(), f.getY() + 0.4, f.getZ(), 10, 0.3, 0.3, 0.3, 0);
        f.playSound(FairyCompanion.SOUND_HAPPY.get(), 0.8F, 1.5F);
        f.react(FairyEntity.Reaction.EAT);
        p.displayClientMessage(WildFairyEntity.line(p.getRandom(), "favourite", f.getDisplayName(), what), true);
        return true;
    }
}
