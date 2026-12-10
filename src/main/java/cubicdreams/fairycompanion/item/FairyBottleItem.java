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

/**
 * Right-click to let your fairies out, or to call them back in to rest. While a fairy hides in her bottle (0% happiness),
 * a right-click coaxes her instead (sneak to toggle as usual). The bottle is never used up.
 */
public class FairyBottleItem extends Item {
    public FairyBottleItem(Properties props) {
        super(props);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (cubicdreams.fairycompanion.Machines.is(player)) return InteractionResultHolder.pass(player.getItemInHand(hand)); // 0.40.4: no machines
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide && player instanceof ServerPlayer sp) {
            boolean out = !sp.getData(FairyCompanion.FAIRY_DATA).summoned();
            // a fairy hiding in her bottle (0% happiness): the bottle coaxes her, a little at a time
            if (sp.getData(FairyCompanion.FAIRY_DATA).roster().stream().anyMatch(cubicdreams.fairycompanion.entity.FairyFocus::hiding) && !sp.isShiftKeyDown()) {
                cubicdreams.fairycompanion.entity.FairyFocus.coax(sp);
                sp.getCooldowns().addCooldown(this, 20 * 20);
                level.playSound(null, sp.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.8F, 1.5F);
                return InteractionResultHolder.success(stack);
            }
            if (out && FairyManager.restingMinutes(sp) > 0 && sp.getData(FairyCompanion.FAIRY_DATA).outIds().isEmpty()) {
                sp.displayClientMessage(Component.translatable("commands.cubicdreams_fairy_companion.resting", FairyManager.restingMinutes(sp)), true);
                return InteractionResultHolder.fail(stack);
            }
            var d0 = sp.getData(FairyCompanion.FAIRY_DATA);
            if (d0.leaderProfile() == null && !cubicdreams.fairycompanion.Config.BOTTLE_STARTS_FAIRY.get()) {
                // fairies are befriended now, not crafted: say how
                sp.displayClientMessage(cubicdreams.fairycompanion.entity.FairyVoice.msg("message.cubicdreams_fairy_companion.bottle_empty"), false);
                return InteractionResultHolder.fail(stack);
            }
            sp.setData(FairyCompanion.FAIRY_DATA, (d0.leaderProfile() == null ? d0.withFairy(sp.getRandom()) : d0).withSummoned(out));
            FairyManager.ensure(sp);
            level.playSound(null, sp.blockPosition(), out ? SoundEvents.BOTTLE_EMPTY : SoundEvents.BOTTLE_FILL, SoundSource.PLAYERS, 0.8F, 1.3F);
            sp.displayClientMessage(Component.translatable(out ? "commands.cubicdreams_fairy_companion.summon" : "commands.cubicdreams_fairy_companion.dismiss"), true);
            if (d0.leaderProfile() == null) // a brand-new fairy: say once, in chat, where everything is
                sp.sendSystemMessage(cubicdreams.fairycompanion.entity.FairyVoice.msg("message.cubicdreams_fairy_companion.first_hint").withStyle(net.minecraft.ChatFormatting.LIGHT_PURPLE));
            sp.getCooldowns().addCooldown(this, 20);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.cubicdreams_fairy_companion.fairy_bottle.tooltip").withStyle(net.minecraft.ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.cubicdreams_fairy_companion.fairy_bottle.tooltip_menu").withStyle(net.minecraft.ChatFormatting.DARK_PURPLE));
    }
}
