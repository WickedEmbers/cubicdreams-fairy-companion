package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.Config;
import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.FairyData;
import cubicdreams.fairycompanion.data.FairyTree;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import javax.annotation.Nullable;
import java.util.Locale;
import java.util.Set;

/** Wayfinder places, shared by the menu's Places tab and the commands. Each call returns null on success or the reason it can't. */
public final class FairyPlaces {
    private FairyPlaces() {}

    public static final Set<String> RESERVED = Set.of("stop", "bed", "spawn", "death", "house");
    public static final int MAX_NAME = 24;

    /** Where a place key points: "bed", "spawn", "death" or "mark:<name>". */
    @Nullable
    public static GlobalPos resolve(ServerPlayer p, String key) {
        if (key.equals("bed")) {
            BlockPos bed = p.getRespawnPosition();
            return bed == null ? null : GlobalPos.of(p.getRespawnDimension(), bed);
        }
        if (key.equals("spawn")) {
            var lvl = p.server.overworld();
            return GlobalPos.of(lvl.dimension(), lvl.getSharedSpawnPos());
        }
        if (key.equals("death")) return p.getLastDeathLocation().orElse(null);
        if (key.equals("house")) { // 1.3.0 (skills review): your fairy house, the one in this dimension first
            GlobalPos any = null;
            for (GlobalPos g : FairyHouse.houses(p)) { if (g.dimension().equals(p.level().dimension())) return g; if (any == null) any = g; }
            return any;
        }
        if (key.startsWith("mark:")) return p.getData(FairyCompanion.FAIRY_DATA).marks().get(key.substring(5));
        if (key.startsWith("pet:")) {
            var e = pet(p, key.substring(4));
            return e == null ? null : GlobalPos.of(p.level().dimension(), e.blockPosition());
        }
        return null;
    }

    /** One of your tamed animals, if it is loaded in your dimension. */
    @Nullable
    public static net.minecraft.world.entity.Entity pet(ServerPlayer p, String uuid) {
        try {
            var e = p.serverLevel().getEntity(java.util.UUID.fromString(uuid));
            return e instanceof net.minecraft.world.entity.OwnableEntity o && p.getUUID().equals(o.getOwnerUUID()) && e.isAlive() ? e : null;
        } catch (IllegalArgumentException ex) { return null; }
    }

    /** Your tamed animals loaded in this dimension, more than 16 blocks away (lost), as "uuid\tname\tx y z". */
    public static java.util.List<String> lostPets(ServerPlayer p) {
        java.util.List<String> out = new java.util.ArrayList<>();
        for (var e : p.serverLevel().getAllEntities()) {
            if (out.size() >= 16) break;
            if (e instanceof net.minecraft.world.entity.OwnableEntity o && p.getUUID().equals(o.getOwnerUUID()) && e.isAlive() && e.distanceToSqr(p) > 16 * 16)
                out.add(e.getUUID() + "\t" + e.getDisplayName().getString() + "\t" + e.getBlockX() + " " + e.getBlockY() + " " + e.getBlockZ());
        }
        return out;
    }

    public static Component label(String key) {
        return switch (key) {
            case "bed" -> Component.translatable("place.cubicdreams_fairy_companion.bed");
            case "spawn" -> Component.translatable("place.cubicdreams_fairy_companion.spawn");
            case "death" -> Component.translatable("place.cubicdreams_fairy_companion.death");
            case "house" -> Component.translatable("place.cubicdreams_fairy_companion.house");
            default -> Component.literal(key.startsWith("mark:") ? key.substring(5) : key);
        };
    }

    @Nullable
    public static Component guide(ServerPlayer p, String key) {
        if (key.startsWith("pet:")) {
            var e = pet(p, key.substring(4));
            return guide(p, resolve(p, key), e == null ? Component.translatable("screen.cubicdreams_fairy_companion.place.pet") : e.getDisplayName(), key);
        }
        return guide(p, resolve(p, key), label(key), key);
    }

    @Nullable
    public static Component guide(ServerPlayer p, @Nullable GlobalPos target, Component label, String key) {
        FairyEntity f = FairyManager.get(p);
        if (f == null) return Component.translatable("commands.cubicdreams_fairy_companion.not_summoned");
        if (!Config.WAYFINDER.get() || !p.getData(FairyCompanion.FAIRY_DATA).has(FairyTree.Ability.WAYFINDER))
            return Component.translatable("commands.cubicdreams_fairy_companion.not_yet", FairyTree.Ability.WAYFINDER.branch.tierName(FairyTree.Ability.WAYFINDER.tier));
        if (target == null) return Component.translatable(switch (key.startsWith("pet:") ? "pet" : key) {
            case "bed" -> "commands.cubicdreams_fairy_companion.no_bed";
            case "death" -> "commands.cubicdreams_fairy_companion.no_death";
            case "house" -> "commands.cubicdreams_fairy_companion.no_house";
            case "pet" -> "commands.cubicdreams_fairy_companion.pet_gone";
            default -> "commands.cubicdreams_fairy_companion.unknown_mark";
        }, label);
        if (key.equals("biome") || key.equals("structure") || key.equals("block")) FairyWaypoints.found(p, target, label); // for map mods
        if (!target.dimension().equals(p.level().dimension()))
            return FairyVoice.msg("message.cubicdreams_fairy_companion.guide_other_dimension", f.getDisplayName(), label);
        f.startGuide(target, label);
        p.displayClientMessage(Component.translatable("commands.cubicdreams_fairy_companion.guide", f.getDisplayName(), label), true);
        return null;
    }

    /** Marks where the player stands. Names are one word in lower case (spaces become dashes). */
    @Nullable
    public static Component mark(ServerPlayer p, String raw) {
        String key = clean(raw);
        if (key.isEmpty()) return Component.translatable("commands.cubicdreams_fairy_companion.mark_needs_name");
        if (RESERVED.contains(key)) return Component.translatable("commands.cubicdreams_fairy_companion.reserved_mark");
        FairyData d = p.getData(FairyCompanion.FAIRY_DATA);
        if (!d.marks().containsKey(key) && d.marks().size() >= FairyData.MAX_MARKS)
            return Component.translatable("commands.cubicdreams_fairy_companion.too_many_marks", FairyData.MAX_MARKS);
        BlockPos pos = p.blockPosition();
        p.setData(FairyCompanion.FAIRY_DATA, d.withMark(key, GlobalPos.of(p.level().dimension(), pos)));
        FairyWaypoints.send(p);
        p.displayClientMessage(Component.translatable("commands.cubicdreams_fairy_companion.marked", key, pos.getX() + " " + pos.getY() + " " + pos.getZ()), true);
        return null;
    }

    public static String clean(String raw) {
        String s = raw.strip().toLowerCase(Locale.ROOT).replaceAll("\\s+", "-").replaceAll("[^a-z0-9_\\-]", "");
        return s.length() > MAX_NAME ? s.substring(0, MAX_NAME) : s;
    }
}
