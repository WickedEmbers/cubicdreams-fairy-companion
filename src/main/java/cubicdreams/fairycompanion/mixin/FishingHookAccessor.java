package cubicdreams.fairycompanion.mixin;

import net.minecraft.world.entity.projectile.FishingHook;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Read access to the bobber's bite timer (server side, above 0 while a fish is on the hook), for the fish-bite signal. */
@Mixin(FishingHook.class)
public interface FishingHookAccessor {
    @Accessor("nibble") int cubicdreams_fairy_companion$nibble();
    @Accessor("nibble") void cubicdreams_fairy_companion$setNibble(int ticks);
}
