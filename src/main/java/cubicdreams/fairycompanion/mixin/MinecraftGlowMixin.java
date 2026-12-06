package cubicdreams.fairycompanion.mixin;

import cubicdreams.fairycompanion.GlowMarks;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Client: monsters the fairy outlines glow for you, like with a Spectral arrow (see GlowMarks). */
@Mixin(Minecraft.class)
public class MinecraftGlowMixin {
    @Inject(method = "shouldEntityAppearGlowing", at = @At("HEAD"), cancellable = true)
    private void cubicdreams_fairy_companion$glow(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (GlowMarks.color(entity.getId()) >= 0) cir.setReturnValue(true);
    }
}
