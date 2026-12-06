package cubicdreams.fairycompanion.mixin;

import net.minecraft.world.effect.MobEffectInstance;
import net.neoforged.neoforge.client.ClientHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Client: effects added without an icon are hidden from the inventory's effect list too, the same as vanilla already does
 * in the corner of the screen. Fairy's Blessing relies on this: the real effects under the Blessing
 * icon stay out of sight. Only affects effects whose giver asked for no icon.
 */
@Mixin(value = ClientHooks.class, remap = false)
public class EffectListMixin {
    @Inject(method = "shouldRenderEffect", at = @At("HEAD"), cancellable = true)
    private static void cubicdreams_fairy_companion$hideIconless(MobEffectInstance effect, CallbackInfoReturnable<Boolean> cir) {
        if (!effect.showIcon()) cir.setReturnValue(false);
    }
}
