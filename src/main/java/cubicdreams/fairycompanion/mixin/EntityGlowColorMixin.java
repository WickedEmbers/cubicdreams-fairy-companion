package cubicdreams.fairycompanion.mixin;

import cubicdreams.fairycompanion.GlowMarks;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Client only (checked at run time): the glow outline of a monster the fairy marked takes the fairy's colour. */
@Mixin(Entity.class)
public abstract class EntityGlowColorMixin {
    @Inject(method = "getTeamColor", at = @At("HEAD"), cancellable = true)
    private void cubicdreams_fairy_companion$color(CallbackInfoReturnable<Integer> cir) {
        Entity self = (Entity) (Object) this;
        if (!self.level().isClientSide) return;
        int c = GlowMarks.color(self.getId());
        if (c >= 0) cir.setReturnValue(c);
    }
}
