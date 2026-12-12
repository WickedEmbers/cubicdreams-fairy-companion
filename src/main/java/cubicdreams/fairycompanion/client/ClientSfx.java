package cubicdreams.fairycompanion.client;

import cubicdreams.fairycompanion.FairyCompanion;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 0.35.0: the sound effects, layered on top of the fairies' own sounds. Her voice stays
 * allay; magic gets amethyst (with a little chime sparkle), attention gets chime and bell. Whenever one of the mod's sounds
 * starts on this client, the matching layer is queued at the same spot and played note by note, timed to the frame, so it
 * sounds like the listening samples ({@code tools/render_fairy_sounds.py}, {@code PICKS.md}). Client only: nothing is sent.
 * The notes are vanilla sound files named in {@code sounds.json} ({@code fx.*}); no sound files ship with the mod.
 * The sounds as they were before are listed in {@code PICKS.md} ("Sounds before 0.35.0").
 */
@EventBusSubscriber(modid = FairyCompanion.MODID, value = Dist.CLIENT)
public final class ClientSfx {
    private ClientSfx() {}

    /** One note of a layer: which fx sound, pitch (1 to 2), volume, and when (ms after the sound it belongs to). */
    public record Note(String fx, float pitch, float volume, int ms) {}

    private static float n(int semitones) { return (float) Math.pow(2, semitones / 12.0); }
    private static List<Note> run(String fx, int[] semis, double gap, double vol, double start) {
        List<Note> out = new ArrayList<>();
        for (int i = 0; i < semis.length; i++) out.add(new Note(fx, n(semis[i]), (float) vol, (int) Math.round((start + i * gap) * 1000)));
        return out;
    }
    private static Note one(String fx, int semi, double vol, double at) { return new Note(fx, n(semi), (float) vol, (int) Math.round(at * 1000)); }
    /** 0.39.0: a note-block tune after its first note (which is the mod's sound itself); null is a rest. */
    static List<Note> rest(String fx, Integer[] semis, double gap, double vol) {
        List<Note> out = new ArrayList<>();
        for (int i = 1; i < semis.length; i++) if (semis[i] != null) out.add(new Note(fx, n(semis[i]), (float) vol, (int) Math.round(i * gap * 1000)));
        return out;
    }
    @SafeVarargs private static List<Note> all(List<Note>... parts) { List<Note> out = new ArrayList<>(); for (var p : parts) out.addAll(p); return out; }

    /** The layers, by the mod's sound name. "fairy.alert" is split by how loud it is played: urgent warnings are played at full volume. */
    public static final Map<String, List<Note>> LAYERS = new HashMap<>();
    /** At most one layer of a kind this often (ms), so repeated warnings don't pile up. */
    private static final Map<String, Integer> COOLDOWN = new HashMap<>();
    static {
        LAYERS.put("fairy.boop", List.of(one("hit", 9, 0.6, 0)));                                                   // 02 B amethyst tap
        LAYERS.put("fairy.alert", run("chime", new int[]{9, 9, 9}, 0.12, 0.5, 0));                                  // 06 B chime three
        LAYERS.put("fairy.alert.urgent", all(run("chime", new int[]{11, 11, 11}, 0.1, 0.5, 0),
                run("bell", new int[]{10, 10, 10}, 0.1, 0.4, 0.05)));                                                  // 07 B clash
        LAYERS.put("fairy.discover", all(run("shimmer", new int[]{0, 4, 7, 12}, 0.1, 0.6, 0),
                run("chime", new int[]{0, 4, 7, 12}, 0.1, 0.15, 0.02)));                                               // 08 E
        LAYERS.put("fairy.heal", List.of(one("resonate", 5, 0.6, 0), one("shimmer", 12, 0.5, 0.35)));               // 10 A
        LAYERS.put("fairy.zap", List.of(one("hit", 12, 0.9, 0.04)));                                                // 11 R
        LAYERS.put("fairy.shield", List.of(one("resonate", 3, 0.7, 0)));                                            // 12 A
        LAYERS.put("fairy.fizzle", all(List.of(one("hit", 10, 0.6, 0)), run("shimmer", new int[]{7, 2}, 0.14, 0.55, 0.08))); // 14 N
        // 03 C: the bell twinkle; its first note is fairy.attention itself
        LAYERS.put("fairy.attention", List.of(one("bell", 9, 0.3, 0.08), one("bell", 12, 0.3, 0.16), one("bell", 9, 0.3, 0.24)));
        // 18 T: the second huff; the first is fairy.huff itself
        LAYERS.put("fairy.huff", List.of(new Note("allay_hurt", 1.5F, 0.5F, 160)));
        // 13 L: the sunrise swell (no totem); its first hum is fairy.revive itself
        List<Note> swell = new ArrayList<>();
        int[] hums = {0, 2, 4, 5, 7, 9, 12};
        for (int i = 1; i < hums.length; i++) swell.add(new Note("resonate", n(hums[i]), 0.25F + 0.06F * i, 320 * i));
        int[] sparks = {7, 9, 11, 12, 9, 11, 12, 12};
        for (int i = 0; i < sparks.length; i++) swell.add(new Note("chime", n(sparks[i]), 0.1F + 0.04F * i, (int) Math.round((0.5 + i * (0.22 - 0.015 * i)) * 1000)));
        String[] fx = {"bell", "chime", "bell", "shimmer", "chime", "shimmer", "bell"};
        int[] semis = {0, 4, 7, 7, 12, 12, 12};
        for (int i = 0; i < fx.length; i++) swell.add(new Note(fx[i], n(semis[i]), 0.4F, 2400 + 100 * i));
        LAYERS.put("fairy.revive", swell);
        // 0.39.0 (the S3 picks, all A; note numbers in tools/render_listening.py minus 12): the first note is in sounds.json
        LAYERS.put("fairy.tune.befriend", rest("bell", new Integer[]{-6, -2, 1, 6}, 0.16, 0.7));
        LAYERS.put("fairy.tune.tier", all(rest("bell", new Integer[]{1, 1, 6, null, 10}, 0.14, 0.7), List.of(one("bell", 6, 0.7, 0.84))));
        LAYERS.put("fairy.tune.moon", rest("flute", new Integer[]{1, -2, 1, 5, 3}, 0.32, 0.6));
        LAYERS.put("fairy.tune.swarm", rest("pling", new Integer[]{-6, -4, -2, -1, 1, 3, 5, 6, 10}, 0.06, 0.6));
        // S4 melody A, and the same a third higher for the second fairy
        LAYERS.put("fairy.hum", rest("flute", new Integer[]{-2, 1, 3, 1, -2, -4, -6, null, -4, -2, 1, -2}, 0.28, 0.45));
        LAYERS.put("fairy.hum.harmony", rest("flute", new Integer[]{1, 5, 6, 5, 1, -1, -2, null, -1, 1, 5, 1}, 0.28, 0.32));
        COOLDOWN.put("fairy.tune.swarm", 2000); COOLDOWN.put("fairy.hum", 3000); COOLDOWN.put("fairy.hum.harmony", 3000);
        COOLDOWN.put("fairy.alert", 3000); COOLDOWN.put("fairy.alert.urgent", 1500); COOLDOWN.put("fairy.boop", 250);
        COOLDOWN.put("fairy.zap", 150); COOLDOWN.put("fairy.discover", 1000); COOLDOWN.put("fairy.heal", 1000);
        COOLDOWN.put("fairy.shield", 1000); COOLDOWN.put("fairy.fizzle", 500);
    }

    private record Pending(long at, Note note, SoundSource source, double x, double y, double z) {}
    private static final List<Pending> QUEUE = new ArrayList<>();
    private static final Map<String, Long> LAST = new HashMap<>();
    private static final RandomSource RANDOM = RandomSource.create();

    /** Which layer a sound gets, or null. */
    static String layerFor(SoundInstance s) {
        ResourceLocation id = s.getLocation();
        if (!FairyCompanion.MODID.equals(id.getNamespace())) return null;
        String key = id.getPath();
        if (!LAYERS.containsKey(key)) return null;
        if (key.equals("fairy.alert")) {
            // urgent warnings (creeper, lava right there) are played at full volume, calm ones softer
            var sound = s.resolve(Minecraft.getInstance().getSoundManager());
            if (sound != null && s.getSound() != null && s.getVolume() / Math.max(0.01F, s.getSound().getVolume().sample(RANDOM)) >= 0.95F) key = "fairy.alert.urgent";
        }
        return key;
    }

    /**
     * 0.41.1: whether the sound button mutes this. ALERTS keeps her warnings ({@code fairy.alert}) and their layered
     * notes ({@code fx.*}, which only this class queues, and only for sounds that weren't muted).
 */
    static boolean muted(SoundInstance s) {
        return cubicdreams.fairycompanion.ClientConfig.muted(s.getLocation().getNamespace(), s.getLocation().getPath(), cubicdreams.fairycompanion.ClientConfig.SOUNDS.get());
    }

    @SubscribeEvent
    public static void onPlay(PlaySoundEvent e) {
        SoundInstance s = e.getSound();
        if (s == null) return;
        if (muted(s)) { e.setSound(null); return; } // 0.41.1: the sound button
        String key = layerFor(s);
        if (key == null) return;
        long now = System.currentTimeMillis();
        Integer cool = COOLDOWN.get(key);
        if (cool != null && now - LAST.getOrDefault(key, 0L) < cool) return;
        LAST.put(key, now);
        if (QUEUE.size() > 200) return; // never let a flood of sounds build up
        for (Note note : LAYERS.get(key)) QUEUE.add(new Pending(now + note.ms(), note, s.getSource(), s.getX(), s.getY(), s.getZ()));
    }

    @SubscribeEvent
    public static void onFrame(RenderFrameEvent.Pre e) {
        if (QUEUE.isEmpty()) return;
        long now = System.currentTimeMillis();
        var sounds = Minecraft.getInstance().getSoundManager();
        for (var it = QUEUE.iterator(); it.hasNext(); ) {
            Pending p = it.next();
            if (p.at() > now) continue;
            it.remove();
            SoundEvent ev = SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(FairyCompanion.MODID, "fx." + p.note().fx()));
            sounds.play(new SimpleSoundInstance(ev, p.source(), p.note().volume(), p.note().pitch(), RANDOM, p.x(), p.y(), p.z()));
        }
    }
}
