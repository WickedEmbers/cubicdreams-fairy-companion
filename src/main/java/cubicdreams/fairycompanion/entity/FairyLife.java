package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.Config;
import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.FairyData;
import cubicdreams.fairycompanion.data.FairyProfile;
import cubicdreams.fairycompanion.data.FairyTree;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

import java.util.ArrayList;
import java.util.List;

/**
 * Phase 5 polish: gifts by happiness, the iron dislike, and joy after a real death. Runs every second for every fairy out.
 * <ul>
 *   <li>Gifts: a happy fairy now and then brings you something small (a flower, a pebble, a feather), sometimes from the
 *       biome; Devoted fairies and overjoyed ones now and then bring something nicer. Item tags, so packs can change them.</li>
 *   <li>Iron: it sneezes near iron blocks and iron golems, and never perches on iron.</li>
 * </ul>
 */
public final class FairyLife {
    public static final TagKey<Item> GIFTS = TagKey.create(Registries.ITEM, FairyCompanion.id("gifts"));
    public static final TagKey<Item> GIFTS_NICE = TagKey.create(Registries.ITEM, FairyCompanion.id("gifts_nice"));
    public static final TagKey<Item> GIFTS_FOOD = TagKey.create(Registries.ITEM, FairyCompanion.id("gifts_food"));
    public static final TagKey<Block> IRON = TagKey.create(Registries.BLOCK, FairyCompanion.id("iron"));

    private FairyLife() {}

    public static void tickSecond(ServerPlayer p) {
        FairyData d = p.getData(FairyCompanion.FAIRY_DATA);
        List<FairyEntity> out = new ArrayList<>();
        FairyEntity lead = FairyManager.get(p);
        if (lead != null) out.add(lead);
        out.addAll(FairyManager.helpers(p));
        for (FairyEntity f : out) {
            FairyProfile prof = d.profile(f.getProfileId());
            if (prof == null) continue;
            if (prof.has(FairyTree.Ability.SNEEZES)) sneeze(f);
            maybeGift(p, f, prof, d);
        }
    }

    // ------------------------------------------------------------------ iron

    /** Iron close by makes it sneeze now and then. */
    /** Per fairy: game time of her next possible sneeze (at most about one a minute). */
    private static final java.util.Map<java.util.UUID, Long> NEXT_SNEEZE = new java.util.HashMap<>();

    /** 0.40.0 (sweep): cleared when the server stops, so another world's later game time can't hold sneezes back. */
    public static void forgetAll() { NEXT_SNEEZE.clear(); }

    public static boolean sneeze(FairyEntity f) {
        if (!(f.level() instanceof ServerLevel sl) || sl.getGameTime() < NEXT_SNEEZE.getOrDefault(f.getProfileId(), 0L)) return false;
        boolean iron = !sl.getEntitiesOfClass(IronGolem.class, f.getBoundingBox().inflate(3)).isEmpty();
        if (!iron) for (BlockPos q : BlockPos.betweenClosed(f.blockPosition().offset(-2, -2, -2), f.blockPosition().offset(2, 2, 2)))
            if (sl.getBlockState(q).is(IRON)) { iron = true; break; }
        if (!iron) return false;
        NEXT_SNEEZE.put(f.getProfileId(), sl.getGameTime() + 900 + f.getRandom().nextInt(600)); // 45 to 75 s
        cubicdreams.fairycompanion.entity.FairyFx.particles(sl, ParticleTypes.SNEEZE, f.getX(), f.getY() + 0.15, f.getZ(), 4, 0.05, 0.05, 0.05, 0.02);
        f.playSound(SoundEvents.PANDA_SNEEZE, 0.4F, 1.9F + f.getRandom().nextFloat() * 0.2F);
        return true;
    }

    public static boolean isIron(net.minecraft.world.level.block.state.BlockState s) { return s.is(IRON); }

    // ------------------------------------------------------------------ gifts

    private static void maybeGift(ServerPlayer p, FairyEntity f, FairyProfile prof, FairyData d) {
        int base = Config.GIFT_MINUTES.get();
        if (base <= 0 || prof.happiness() < 50 || !f.canWork() || p.isSleeping()) return;
        // from 2.5x the base at half happiness down to the base at 100
        double minutes = base * (1 + 1.5 * (100 - prof.happiness()) / 50.0) * FairyTraits.giftMinutes(prof.traitEnum())
                * (1 - 0.08 * Math.max(0, prof.tier(FairyTree.Branch.COMPANION) - 1)); // gifts a little more often from Companion 2
        if (f.getRandom().nextDouble() >= 1.0 / (minutes * 60)) return;
        ItemStack gift = pickGift(p, f, prof, d);
        if (gift.isEmpty()) return;
        f.startWork(() -> p.getEyePosition().add(p.getLookAngle().scale(0.8)), 120, () -> {
            var drop = new ItemEntity(p.level(), p.getX(), p.getY() + 0.3, p.getZ(), gift, 0, 0, 0);
            drop.setNoPickUpDelay();
            drop.setTarget(p.getUUID());
            p.level().addFreshEntity(drop);
            f.playSound(FairyCompanion.SOUND_HAPPY.get(), 0.7F, 1.5F);
            f.playSound(FairyCompanion.SOUND_ATTENTION.get(), 1.0F, 1.0F); // 0.35.0: look, a gift!
            p.displayClientMessage(FairyVoice.msg(f, "message.cubicdreams_fairy_companion.gift", f.getDisplayName(), gift.getHoverName()), true);
        });
    }

    public static ItemStack pickGift(ServerPlayer p, FairyEntity f, FairyProfile prof, FairyData d) {
        var rnd = f.getRandom();
        // gift quality from happiness and Companion tier together: up to 20% from the tier, 10% more when overjoyed
        double nice = 0.04 * prof.tier(FairyTree.Branch.COMPANION) + (prof.happiness() >= 90 ? 0.1 : 0);
        if (rnd.nextDouble() < nice) {
            ItemStack s = random(GIFTS_NICE, rnd);
            if (!s.isEmpty()) return s;
        }
        if (p.getFoodData().getFoodLevel() < 14 && rnd.nextDouble() < 0.6) { // you're hungry: more likely a food morsel
            ItemStack s = random(GIFTS_FOOD, rnd);
            if (!s.isEmpty()) return s;
        }
        if (rnd.nextBoolean()) { // something from here, like its snacks
            Item local = FairyGuard.snackFor(p.serverLevel(), p.blockPosition());
            if (local != net.minecraft.world.item.Items.APPLE) return new ItemStack(local);
        }
        return random(GIFTS, rnd);
    }

    private static ItemStack random(TagKey<Item> tag, net.minecraft.util.RandomSource rnd) {
        var items = BuiltInRegistries.ITEM.getTag(tag).map(t -> t.stream().toList()).orElse(List.of());
        return items.isEmpty() ? ItemStack.EMPTY : new ItemStack(items.get(rnd.nextInt(items.size())));
    }
}
