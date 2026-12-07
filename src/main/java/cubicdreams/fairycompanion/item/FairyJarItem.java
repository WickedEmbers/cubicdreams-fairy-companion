package cubicdreams.fairycompanion.item;

import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.entity.WildFairyEntity;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * A wild fairy caught in a glass bottle. Use it to let the fairy heal you (4 hearts; you get the bottle back),
 * or sneak and use it to set the fairy free.
 */
public class FairyJarItem extends Item {
    public FairyJarItem(Properties props) { super(props); }

    public static void setColor(ItemStack stack, int color) {
        CompoundTag t = new CompoundTag();
        t.putInt("Color", color);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(t));
    }

    /** A fairy bottled mid-taming keeps her progress here (see {@link WildFairyEntity#tamingData}). */
    public static void setTaming(ItemStack stack, CompoundTag taming) {
        if (taming.isEmpty()) return;
        CompoundTag t = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        t.put("Taming", taming);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(t));
    }

    public static CompoundTag getTaming(ItemStack stack) {
        CustomData d = stack.get(DataComponents.CUSTOM_DATA);
        return d != null && d.contains("Taming") ? d.copyTag().getCompound("Taming") : new CompoundTag();
    }

    public static int getColor(ItemStack stack) {
        CustomData d = stack.get(DataComponents.CUSTOM_DATA);
        return d != null && d.contains("Color") ? d.copyTag().getInt("Color") : WildFairyEntity.PALETTE[0];
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        boolean release = player.isShiftKeyDown();
        if (!release && player.getHealth() >= player.getMaxHealth()) {
            if (!level.isClientSide) player.displayClientMessage(Component.translatable("item.cubicdreams_fairy_companion.fairy_jar.not_hurt"), true);
            return InteractionResultHolder.fail(stack);
        }
        if (level instanceof ServerLevel sl) {
            if (release) {
                WildFairyEntity f = FairyCompanion.WILD_FAIRY.get().create(sl);
                if (f != null) {
                    Vec3 at = player.getEyePosition().add(player.getLookAngle());
                    f.moveTo(at.x, at.y, at.z, 0, 0);
                    f.setColor(getColor(stack));
                    // a released fairy stays where you let it go and makes her wishes; one you bottled mid-taming carries on
                    boolean resumed = f.resumeTaming(player, getTaming(stack));
                    if (!resumed) f.befriendBy(player);
                    sl.addFreshEntity(f);
                    player.displayClientMessage(resumed
                            ? Component.translatable("message.cubicdreams_fairy_companion.wish_resume", f.getWish().getHoverName(), f.getGranted(), f.getWishes())
                            : Component.translatable("message.cubicdreams_fairy_companion.wish_first", f.getWish().getHoverName(), f.getWishes()), false);
                    int left = (cubicdreams.fairycompanion.Config.WILD_TAMING_MINUTES.get() * 1200 - f.getOutTicks() + 1199) / 1200;
                    if (cubicdreams.fairycompanion.Config.WILD_TAMING_MINUTES.get() > 0)
                        player.displayClientMessage(Component.translatable("message.cubicdreams_fairy_companion.wish_timer", Math.max(1, left)), false);


                }
                sl.playSound(null, player.blockPosition(), SoundEvents.BOTTLE_EMPTY, SoundSource.PLAYERS, 0.8F, 1.6F);
            } else {
                player.heal(8);
                sl.sendParticles(ParticleTypes.HEART, player.getX(), player.getY() + 1.2, player.getZ(), 5, 0.4, 0.4, 0.4, 0);
                sl.playSound(null, player.blockPosition(), FairyCompanion.SOUND_HEAL.get(), SoundSource.PLAYERS, 0.9F, 1.4F);
            }
        }
        ItemStack bottle = new ItemStack(Items.GLASS_BOTTLE);
        if (player.getAbilities().instabuild) return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        stack.shrink(1);
        if (stack.isEmpty()) return InteractionResultHolder.sidedSuccess(bottle, level.isClientSide);
        if (!player.getInventory().add(bottle)) player.drop(bottle, false);
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.cubicdreams_fairy_companion.fairy_jar.tooltip").withStyle(net.minecraft.ChatFormatting.GRAY));
    }
}
