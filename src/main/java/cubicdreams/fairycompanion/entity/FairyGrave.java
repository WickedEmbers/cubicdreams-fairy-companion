package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.FairyCompanion;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;

/** Grave watch and death recovery. Built in stage 4; for now only the happy greeting after respawning. */
public final class FairyGrave {
    private FairyGrave() {}

    /** Death recovery: every ability free and cooldowns halved for a while after the reunion. */
    public static boolean recoveryActive(ServerPlayer p) { return false; }

    /** Nothing saved the player (no totem, no Rekindle, no sacrifice). */
    static void died(ServerPlayer p, DamageSource source) {}

    /** Back from a real death: they zoom over, overjoyed. */
    static void respawned(ServerPlayer sp) {
        FairyEntity f = FairyManager.get(sp);
        if (f == null) return;
        for (FairyEntity e : FairyManager.all(sp)) e.react(FairyEntity.Reaction.LEVEL_UP);
        boolean way = sp.getData(FairyCompanion.FAIRY_DATA).bestTier(cubicdreams.fairycompanion.data.FairyTree.Branch.EXPLORER) >= 1 && sp.getLastDeathLocation().isPresent();
        sp.displayClientMessage(Component.translatable(way ? "message.cubicdreams_fairy_companion.respawn_joy_guide" : "message.cubicdreams_fairy_companion.respawn_joy",
                f.getDisplayName()), false);
    }
}
