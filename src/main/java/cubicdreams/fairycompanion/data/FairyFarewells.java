package cubicdreams.fairycompanion.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 1.1.0: fairies a player said goodbye to. Each is kept exactly as she was (her whole profile) so a reunion can bring her
 * home unchanged. {@code nextReunion} is the overworld game time from which the next reunion may happen (0: none planned).
 */
public record FairyFarewells(List<FairyProfile> released, long nextReunion) {
    /** The most kept; the oldest goodbye is forgotten first. */
    public static final int MAX = 64;
    public static final FairyFarewells EMPTY = new FairyFarewells(List.of(), 0L);
    public static final Codec<FairyFarewells> CODEC = RecordCodecBuilder.create(i -> i.group(
            FairyProfile.CODEC.listOf().optionalFieldOf("released", List.of()).forGetter(FairyFarewells::released),
            Codec.LONG.optionalFieldOf("nextReunion", 0L).forGetter(FairyFarewells::nextReunion)
    ).apply(i, FairyFarewells::new));

    public FairyFarewells { released = List.copyOf(released); }

    public FairyFarewells with(FairyProfile q) {
        List<FairyProfile> l = new ArrayList<>(released);
        l.removeIf(x -> x.id().equals(q.id()));
        l.add(q);
        while (l.size() > MAX) l.remove(0);
        return new FairyFarewells(l, nextReunion);
    }

    public FairyFarewells without(UUID id) {
        List<FairyProfile> l = new ArrayList<>(released);
        l.removeIf(x -> x.id().equals(id));
        return new FairyFarewells(l, nextReunion);
    }

    public FairyProfile find(UUID id) {
        for (FairyProfile q : released) if (q.id().equals(id)) return q;
        return null;
    }

    public FairyFarewells withNext(long t) { return new FairyFarewells(released, t); }
}
