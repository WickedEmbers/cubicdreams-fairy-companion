package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.Config;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent;

/**
 * Land claims (0.32.0, X1). Before a prank changes a block, the mod asks the game whether you could break that block, by
 * posting the normal block-break event for you without breaking anything. Claim mods answer that event: FTB Chunks (in
 * ATM10, read from its jar: it listens to the break event through Architectury) refuses it in someone else's claim, so
 * the prank picks another block or doesn't happen. Your own claims and your team's allow it, as they would for you.
 * This is stricter than claims' separate "use blocks" setting: a door in a claim where you may open doors but not break
 * blocks is left alone too.
 */
public final class FairyClaims {
    private FairyClaims() {}

    /** True while the mod's own question is being asked, so the mod's own break listeners ignore it. */
    private static boolean asking;
    public static boolean asking() { return asking; }

    /** Whether {@code p} may change the block at {@code pos} (always true with {@code general.respectClaims} off). */
    public static boolean mayChange(ServerPlayer p, BlockPos pos) {
        if (!Config.RESPECT_CLAIMS.get() || !(p.level() instanceof ServerLevel level)) return true;
        asking = true;
        try {
            return !NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, pos, level.getBlockState(pos), p)).isCanceled();
        } finally { asking = false; }
    }
}
