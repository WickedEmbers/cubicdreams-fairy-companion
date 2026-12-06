package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.data.FairyProfile;
import net.minecraft.server.level.ServerPlayer;

/** Treasure hunter and Fetch (Explorer): trips away from the player. Built in stage 4a. */
public final class FairyTrips {
    private FairyTrips() {}

    /** A fairy is back from a trip (her profile as it was before the trip ended). */
    static void returned(ServerPlayer p, FairyProfile before) {}
}
