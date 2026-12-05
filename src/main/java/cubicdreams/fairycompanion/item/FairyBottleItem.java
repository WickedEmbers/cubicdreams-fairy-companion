package cubicdreams.fairycompanion.item;

import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.entity.FairyManager;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/** Right-click to let your fairy out, or to call it back in to rest. The bottle is never used up. */
public class FairyBottleItem extends Item {
    public FairyBottleItem(Properties props) {
        super(props);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide && player instanceof ServerPlayer sp) {
            boolean out = !sp.getData(FairyCompanion.FAIRY_DATA).summoned();
            if (out && FairyManager.restingMinutes(sp) > 0) {
                sp.displayClientMessage(Component.translatable("commands.cubicdreams_fairy_companion.resting", FairyManager.restingMinutes(sp)), true);
                return InteractionResultHolder.fail(stack);
            }
            var d0 = sp.getData(FairyCompanion.FAIRY_DATA);
            sp.setData(FairyCompanion.FAIRY_DATA, (d0.leaderProfile() == null ? d0.withFairy(sp.getRandom()) : d0).withSummoned(out));
            FairyManager.ensure(sp);
            level.playSound(null, sp.blockPosition(), out ? SoundEvents.BOTTLE_EMPTY : SoundEvents.BOTTLE_FILL, SoundSource.PLAYERS, 0.8F, 1.3F);
            sp.displayClientMessage(Component.translatable(out ? "commands.cubicdreams_fairy_companion.summon" : "commands.cubicdreams_fairy_companion.dismiss"), true);
            sp.getCooldowns().addCooldown(this, 20);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.cubicdreams_fairy_companion.fairy_bottle.tooltip").withStyle(net.minecraft.ChatFormatting.GRAY));
    }
}
