package cubicdreams.fairycompanion.client;

import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.block.FairyBlocks;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

/** Every item the mod adds says what it does (0.28.0). The bottle and the jar write their own; these get one here. */
@EventBusSubscriber(modid = FairyCompanion.MODID, value = Dist.CLIENT)
public final class ClientTooltips {
    private ClientTooltips() {}

    @SubscribeEvent
    public static void tooltip(ItemTooltipEvent e) {
        var s = e.getItemStack();
        String key = s.is(FairyCompanion.FAIRY_TREAT.get()) ? "item.cubicdreams_fairy_companion.fairy_treat.tooltip"
                : s.is(FairyCompanion.FAIRY_GUIDE.get()) ? "item.cubicdreams_fairy_companion.fairy_guide.tooltip"
                : s.is(FairyCompanion.FAIRY_TEA.get()) ? "item.cubicdreams_fairy_companion.fairy_tea.tooltip"
                : s.is(FairyCompanion.FAIRY_PIE.get()) ? "item.cubicdreams_fairy_companion.fairy_pie.tooltip"
                : s.is(FairyBlocks.HEART_STONE_ITEM.get()) ? "block.cubicdreams_fairy_companion.heart_stone.tooltip"
                : s.is(FairyBlocks.FAIRY_HOUSE_ITEM.get()) ? "block.cubicdreams_fairy_companion.fairy_house.tooltip" : null;
        if (key == null) return;
        for (int i = 0; i < 2; i++) e.getToolTip().add(1 + i, Component.translatable(key + "." + i).withStyle(ChatFormatting.GRAY));
    }

    /** 0.33.0: the two shun effects say what they mean when you hover them in your inventory. */
    @SubscribeEvent
    public static void effectTooltip(net.neoforged.neoforge.client.event.GatherEffectScreenTooltipsEvent e) {
        var eff = e.getEffectInstance().getEffect();
        String key = eff.is(cubicdreams.fairycompanion.effect.FairyEffects.FAIRY_WRATH) ? "effect.cubicdreams_fairy_companion.fairy_wrath.desc"
                : eff.is(cubicdreams.fairycompanion.effect.FairyEffects.SHUNNED) ? "effect.cubicdreams_fairy_companion.shunned.desc" : null;
        if (key != null) e.getTooltip().add(Component.translatable(key).withStyle(ChatFormatting.GRAY));
    }
}
