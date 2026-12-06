package cubicdreams.fairycompanion.client;

import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.effect.FairyEffects;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffectUtil;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.GatherEffectScreenTooltipsEvent;

/** The Fairy's Blessing tooltip in the inventory lists everything the fairies gave you: the hidden effects under it. */
@EventBusSubscriber(modid = FairyCompanion.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.GAME)
public final class BlessingTooltip {
    private BlessingTooltip() {}

    @SubscribeEvent
    public static void tooltip(GatherEffectScreenTooltipsEvent e) {
        if (!e.getEffectInstance().is(FairyEffects.BLESSING)) return;
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        e.getTooltip().add(Component.translatable("effect.cubicdreams_fairy_companion.blessing.includes").withStyle(ChatFormatting.GRAY));
        boolean any = false;
        for (MobEffectInstance i : mc.player.getActiveEffects()) {
            if (i.showIcon() || i.is(FairyEffects.BLESSING)) continue;
            Component name = i.getEffect().value().getDisplayName().copy();
            if (i.getAmplifier() > 0) name = Component.translatable("potion.withAmplifier", name, Component.translatable("potion.potency." + i.getAmplifier()));
            e.getTooltip().add(Component.literal(" • ").append(name).append(" ")
                    .append(MobEffectUtil.formatDuration(i, 1.0F, mc.level.tickRateManager().tickrate())).withStyle(ChatFormatting.LIGHT_PURPLE));
            any = true;
        }
        if (!any) e.getTooltip().add(Component.translatable("effect.cubicdreams_fairy_companion.blessing.fading").withStyle(ChatFormatting.DARK_GRAY));
    }
}
