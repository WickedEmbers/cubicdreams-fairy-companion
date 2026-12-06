package cubicdreams.fairycompanion.data;

import javax.annotation.Nullable;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Which fairy is acting right now (server thread only). Since 1.0 every fairy out is her own companion; the per-player
 * ability checks run once for each fairy with that fairy set here, so {@link FairyData#leaderProfile()} and everything built
 * on it (tiers, sparkle, cooldown memories) mean "this fairy" while she acts. Outside a fairy's turn it is null and the
 * data falls back to the first fairy out (the one the menu opens on).
 */
public final class Acting {
    @Nullable private static UUID current;

    private Acting() {}

    @Nullable public static UUID current() { return current; }

    /** Runs {@code r} as fairy {@code id}; nests safely. */
    public static void as(@Nullable UUID id, Runnable r) {
        UUID before = current;
        current = id;
        try { r.run(); } finally { current = before; }
    }

    public static <T> T as(@Nullable UUID id, Supplier<T> s) {
        UUID before = current;
        current = id;
        try { return s.get(); } finally { current = before; }
    }
}
