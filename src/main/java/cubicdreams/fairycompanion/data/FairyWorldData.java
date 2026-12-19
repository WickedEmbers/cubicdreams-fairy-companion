package cubicdreams.fairycompanion.data;

import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * World data kept by the mod (saved in the overworld's {@code data/cubicdreams_fairy_companion_world.dat}): where each player's fairy
 * houses are (one per player by default) and where their fairies are guarding their things (grave watch).
 */
public class FairyWorldData extends SavedData {
    private static final String NAME = "cubicdreams_fairy_companion_world";
    public final Map<UUID, List<GlobalPos>> houses = new HashMap<>();
    /** Owner, then fairy ID, then house. Kept here so a house can be removed with its owner offline. */
    public final Map<UUID, Map<UUID, GlobalPos>> residences = new HashMap<>();
    /** Player → where their fairies guard their things. */
    public final Map<UUID, GlobalPos> graves = new HashMap<>();

    // Optional extension. Old worlds start with no schedules. Live entities and pending UI never go on disk.
    public final CompoundTag adventures = new CompoundTag();

    public static FairyWorldData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(FairyWorldData::new, FairyWorldData::load, null), NAME);
    }

    public static FairyWorldData load(CompoundTag tag, HolderLookup.Provider r) {
        FairyWorldData d = new FairyWorldData();
        d.adventures.merge(tag.getCompound("Adventures"));
        CompoundTag h = tag.getCompound("Houses");
        for (String k : h.getAllKeys()) {
            List<GlobalPos> l = new ArrayList<>();
            for (Tag t : h.getList(k, Tag.TAG_COMPOUND)) GlobalPos.CODEC.parse(NbtOps.INSTANCE, t).result().ifPresent(l::add);
            d.houses.put(UUID.fromString(k), l);
        }
        for (Tag entry : tag.getList("Residences", Tag.TAG_COMPOUND)) {
            CompoundTag t = (CompoundTag)entry;
            if (!t.hasUUID("Owner") || !t.hasUUID("Fairy") || !t.contains("House")) continue;
            UUID owner = t.getUUID("Owner");
            GlobalPos.CODEC.parse(NbtOps.INSTANCE, t.get("House")).result()
                    .filter(pos -> d.houses.getOrDefault(owner, List.of()).contains(pos))
                    .ifPresent(pos -> d.residences.computeIfAbsent(owner, k -> new HashMap<>()).put(t.getUUID("Fairy"), pos));
        }
        CompoundTag g = tag.getCompound("Graves");
        for (String k : g.getAllKeys()) GlobalPos.CODEC.parse(NbtOps.INSTANCE, g.get(k)).result().ifPresent(p -> d.graves.put(UUID.fromString(k), p));
        return d;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider r) {
        CompoundTag h = new CompoundTag();
        houses.forEach((k, l) -> {
            ListTag lt = new ListTag();
            for (GlobalPos p : l) GlobalPos.CODEC.encodeStart(NbtOps.INSTANCE, p).result().ifPresent(lt::add);
            h.put(k.toString(), lt);
        });
        tag.put("Adventures", adventures.copy());
        tag.put("Houses", h);
        ListTag homes = new ListTag();
        residences.forEach((owner, group) -> group.forEach((id, house) -> {
            CompoundTag t = new CompoundTag();
            t.putUUID("Owner", owner);
            t.putUUID("Fairy", id);
            t.put("House", GlobalPos.CODEC.encodeStart(NbtOps.INSTANCE, house).getOrThrow());
            homes.add(t);
        }));
        tag.put("Residences", homes);
        CompoundTag g = new CompoundTag();
        graves.forEach((k, p) -> GlobalPos.CODEC.encodeStart(NbtOps.INSTANCE, p).result().ifPresent(t -> g.put(k.toString(), t)));
        tag.put("Graves", g);
        return tag;
    }
}
