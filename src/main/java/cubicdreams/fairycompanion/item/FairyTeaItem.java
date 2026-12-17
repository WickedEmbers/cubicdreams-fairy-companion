package cubicdreams.fairycompanion.item;

import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.entity.FairyEntity;
import cubicdreams.fairycompanion.entity.FairyFx;
import cubicdreams.fairycompanion.entity.FairyManager;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

/**
 * 1.3.0: Fairy Tea, brewed by a brewer fairy at home from a flower, berries and a glass bottle. Drinking it gives a
 * short Regeneration and a warm burst of sparkles, and your fairies out nearby are happier to see you enjoy it.
 */
public class FairyTeaItem extends Item {
    public static final int REGEN_TICKS = 100, JOY = 5;

    public FairyTeaItem(Properties p) { super(p); }

    @Override public int getUseDuration(ItemStack s, LivingEntity e) { return 32; }
    @Override public UseAnim getUseAnimation(ItemStack s) { return UseAnim.DRINK; }
    @Override public InteractionResultHolder<ItemStack> use(Level level, Player p, InteractionHand hand) { return ItemUtils.startUsingInstantly(level, p, hand); }

    @Override
    public ItemStack finishUsingItem(ItemStack s, Level level, LivingEntity e) {
        if (level instanceof ServerLevel sl) {
            e.addEffect(new MobEffectInstance(MobEffects.REGENERATION, REGEN_TICKS, 0));
            FairyFx.particles(sl, ParticleTypes.HEART, e.getX(), e.getY() + 1.8, e.getZ(), 3, 0.3, 0.2, 0.3, 0);
            FairyFx.particles(sl, ParticleTypes.WAX_ON, e.getX(), e.getY() + 1.2, e.getZ(), 10, 0.4, 0.4, 0.4, 0.05);
            sl.playSound(null, e.blockPosition(), FairyCompanion.SOUND_HAPPY.get(), SoundSource.PLAYERS, 0.6F, 1.4F);
            if (e instanceof ServerPlayer p) for (FairyEntity f : FairyManager.all(p))
                if (f.distanceToSqr(p) < 8 * 8) FairyManager.updateFairy(p, f.getProfileId(), q -> q.withHappiness(Math.min(100, q.happiness() + JOY)));
        }
        if (e instanceof Player p && !p.getAbilities().instabuild) {
            s.shrink(1);
            ItemStack bottle = new ItemStack(Items.GLASS_BOTTLE);
            if (s.isEmpty()) return bottle;
            if (!p.getInventory().add(bottle)) p.drop(bottle, false);
        }
        level.playSound(null, e.blockPosition(), SoundEvents.GENERIC_DRINK, SoundSource.PLAYERS, 0.5F, 1.2F);
        return s;
    }
}
