package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.FairyCompanion;
import net.minecraft.sounds.SoundEvent;

import java.util.UUID;

/**
 * 0.39.0 (the S2 pick): every fairy has her own voice. Her voice sounds are played a little higher than the base pitch,
 * by 4 to 20 percent in five steps chosen by her id, so two fairies out together sound like two fairies. The lowest step of
 * the 0.29.0 samples (no change) was dropped at the request. Only her voice: tunes, hum, taps and magic keep their pitch.
 * Minecraft plays nothing above pitch 2.0, so very high calls simply stay at the top.
 */
public final class FairyPitch {
    private FairyPitch() {}

    public static final float LOWEST = 1.04F, STEP = 0.04F;
    public static final int STEPS = 5;

    /** Her own voice multiplier, 1.04 to 1.20. */
    public static float of(UUID id) { return LOWEST + STEP * Math.floorMod(id.hashCode(), STEPS); }

    public static boolean isVoice(SoundEvent s) {
        return s == FairyCompanion.SOUND_CHIME.get() || s == FairyCompanion.SOUND_GIGGLE.get() || s == FairyCompanion.SOUND_HAPPY.get()
                || s == FairyCompanion.SOUND_STARTLE.get() || s == FairyCompanion.SOUND_SAD.get() || s == FairyCompanion.SOUND_WEE.get()
                || s == FairyCompanion.SOUND_EAT.get() || s == FairyCompanion.SOUND_HUFF.get();
    }

    /** The pitch she plays a sound at: her voice multiplier for voice sounds, unchanged otherwise. */
    public static float apply(SoundEvent s, float pitch, UUID id) {
        return id != null && isVoice(s) ? Math.min(2.0F, pitch * of(id)) : pitch;
    }
}
