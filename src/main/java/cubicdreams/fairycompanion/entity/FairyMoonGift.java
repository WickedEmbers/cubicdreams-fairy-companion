package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.Config;
import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.FairyData;
import cubicdreams.fairycompanion.data.FairyProfile;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * The full-moon gift (0.28.0). On a full-moon night, the first time you're awake at night with a fairy out, one of them
 * flies over with hearts and brings you something: they take turns (the one who gave least recently, oldest friendship
 * first). Missed full moons don't pile up. The gift is one roll of her Treasure-hunter pool for the area, things you've never
 * picked up or crafted first; uncommon 70%, rare 25%, epic 5% (the next lower kind where the area has none). Only iron is
 * left out. One time in four it's a few of her favourite thing instead.
 */
public final class FairyMoonGift {
    private FairyMoonGift() {}

    private static final String KEY = "cubicdreams_fairy_companion_moon", TIMER = "moongift";

    /** Once a second for every player. */
    public static void tickSecond(ServerPlayer p) {
        if (!Config.MOON_GIFTS.get() || p.isSleeping() || p.isSpectator() || !p.isAlive()) return;
        ServerLevel level = p.serverLevel();
        if (level != p.server.overworld() || !WildFairyEntity.fullMoonNight(level)) return;
        long night = level.getDayTime() / 24000L;
        CompoundTag keep = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        if (keep.contains(KEY) && keep.getLong(KEY) == night) return;
        if (give(p)) {
            keep.putLong(KEY, night);
            p.getPersistentData().put(Player.PERSISTED_NBT_TAG, keep);
        }
    }

    /** One fairy out brings a gift now. False if none is out (she'll come once one is). */
    public static boolean give(ServerPlayer p) {
        FairyData d = p.getData(FairyCompanion.FAIRY_DATA);
        List<FairyEntity> out = new ArrayList<>(FairyManager.all(p));
        out.removeIf(f -> f.getProfileId() == null || d.profile(f.getProfileId()) == null);
        if (out.isEmpty()) return false;
        List<java.util.UUID> order = d.roster().stream().map(FairyProfile::id).toList();
        out.sort(Comparator.comparingLong((FairyEntity f) -> d.profile(f.getProfileId()).timer(TIMER))
                .thenComparingInt(f -> order.indexOf(f.getProfileId())));
        FairyEntity f = out.get(0);
        FairyProfile q = d.profile(f.getProfileId());
        ServerLevel level = p.serverLevel();
        ItemStack gift = pick(p, q, level, p.getRandom());
        if (gift.isEmpty()) gift = new ItemStack(net.minecraft.world.item.Items.GLOW_BERRIES, 3); // nothing around at all: something sweet
        f.teleportTo(p.getX() + 0.6, p.getEyeY(), p.getZ() + 0.6);
        if (!p.getInventory().add(gift.copy())) p.drop(gift.copy(), false);
        cubicdreams.fairycompanion.entity.FairyFx.particles(level, ParticleTypes.HEART, p.getX(), p.getY() + 1.8, p.getZ(), 8, 0.4, 0.3, 0.4, 0);
        cubicdreams.fairycompanion.entity.FairyFx.particles(level, ParticleTypes.END_ROD, f.getX(), f.getY() + 0.3, f.getZ(), 16, 0.3, 0.3, 0.3, 0.03);
        level.playSound(null, p.blockPosition(), FairyCompanion.SOUND_CHIME.get(), SoundSource.NEUTRAL, 0.8F, 1.3F);
        p.playNotifySound(FairyCompanion.SOUND_TUNE_MOON.get(), SoundSource.NEUTRAL, 1.0F, 1.0F); // 0.39.0: her lullaby, for you only (was the bell twinkle)
        long now = p.server.overworld().getGameTime();
        FairyManager.updateFairy(p, q.id(), x -> x.withTimer(TIMER, now));
        FairyChatter.sayNow(p, f, "moon_gift");
        return true;
    }

    static ItemStack pick(ServerPlayer p, FairyProfile q, ServerLevel level, RandomSource rnd) {
        String fav = FairyFavourite.of(p, q);
        if (!fav.isEmpty() && rnd.nextInt(4) == 0) {
            Item it = BuiltInRegistries.ITEM.get(ResourceLocation.parse(fav));
            if (it != net.minecraft.world.item.Items.AIR) return new ItemStack(it, Math.min(it.getDefaultMaxStackSize(), 2 + rnd.nextInt(3)));
        }
        Map<Rarity, List<ItemStack>> pool = FairyTrips.sources(level, p.blockPosition(), rnd, true);
        double r = rnd.nextDouble();
        Rarity want = r < 0.05 ? Rarity.EPIC : r < 0.30 ? Rarity.RARE : Rarity.UNCOMMON;
        for (boolean fresh : new boolean[]{true, false})
            for (int i = want.ordinal(); i >= 0; i--) {
                List<ItemStack> l = pool.get(Rarity.values()[i]).stream().filter(s -> !fresh || neverHad(p, s.getItem())).toList();
                if (!l.isEmpty()) return l.get(rnd.nextInt(l.size())).copy();
            }
        return ItemStack.EMPTY;
    }

    /** Never picked up or crafted, by Minecraft's own statistics for this player. */
    static boolean neverHad(ServerPlayer p, Item it) {
        return p.getStats().getValue(Stats.ITEM_PICKED_UP.get(it)) == 0 && p.getStats().getValue(Stats.ITEM_CRAFTED.get(it)) == 0;
    }
}
