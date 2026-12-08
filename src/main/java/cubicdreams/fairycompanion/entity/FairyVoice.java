package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.data.FairyProfile;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Her voice for messages (0.29.0, V1 and V3). A message key can have several wordings in the language file:
 * <ul>
 *   <li>{@code key.0}, {@code key.1}, ... : shared wordings, one at random;</li>
 *   <li>{@code key.<trait>.0}, ... : the same line in one trait's voice (sassy Cheeky, kind Shy, blunt Bold, wistful
 *       Dreamy, earnest Diligent), picked two times in three when it exists;</li>
 *   <li>warnings have {@code key.calm.*} and {@code key.urgent.*} (urgent when the danger is close), each with the
 *       same shared and trait wordings.</li>
 * </ul>
 * A key with none of these is used as it is, so a resource pack may also keep a single wording.
 */
public final class FairyVoice {
    private FairyVoice() {}

    private static final Map<String, Integer> COUNTS = new ConcurrentHashMap<>();

    /** How many wordings {@code base.0}, {@code base.1}, ... the language file has. */
    public static int count(String base) {
        return COUNTS.computeIfAbsent(base, k -> {
            Language l = Language.getInstance();
            int n = 0;
            while (l.has(k + "." + n)) n++;
            return n;
        });
    }

    /** The full key to use for {@code key} (shared wording, or her trait's), or {@code key} itself. */
    /** The last key picked (tests). */
    public static volatile String last = "";

    public static String pick(@Nullable FairyProfile.Trait t, String key) {
        String k = choose(t, key);
        if (!k.equals(key)) last = k; // keys with a single wording (like "%s: %s") don't count
        return k;
    }

    private static String choose(@Nullable FairyProfile.Trait t, String key) {
        var r = ThreadLocalRandom.current();
        if (t != null) {
            String tk = key + "." + t.key();
            int n = count(tk);
            if (n > 0 && (count(key) == 0 || r.nextInt(3) < 2)) return tk + "." + r.nextInt(n);
        }
        int n = count(key);
        return n > 0 ? key + "." + r.nextInt(n) : key;
    }

    public static net.minecraft.network.chat.MutableComponent msg(String key, Object... args) { return Component.translatable(pick(null, key), args); }

    public static net.minecraft.network.chat.MutableComponent msg(@Nullable FairyProfile.Trait t, String key, Object... args) { return Component.translatable(pick(t, key), args); }

    /** In her own voice: her trait picks the wording. */
    public static net.minecraft.network.chat.MutableComponent msg(@Nullable FairyEntity f, String key, Object... args) { return msg(f == null ? null : f.trait(), key, args); }

    /** A warning: the urgent wordings when the danger is close, the calm ones otherwise. */
    public static net.minecraft.network.chat.MutableComponent warn(@Nullable FairyProfile.Trait t, String key, boolean urgent, Object... args) {
        String k = key + (urgent ? ".urgent" : ".calm"), other = key + (urgent ? ".calm" : ".urgent");
        if (has(t, k)) return msg(t, k, args);
        return msg(t, has(t, other) ? other : key, args); // a creeper only has urgent wordings
    }

    private static boolean has(@Nullable FairyProfile.Trait t, String k) {
        return count(k) > 0 || (t != null && count(k + "." + t.key()) > 0);
    }

    public static net.minecraft.network.chat.MutableComponent warn(@Nullable FairyEntity f, String key, boolean urgent, Object... args) {
        return warn(f == null ? null : f.trait(), key, urgent, args);
    }

    public static void forgetAll() { COUNTS.clear(); }
}
