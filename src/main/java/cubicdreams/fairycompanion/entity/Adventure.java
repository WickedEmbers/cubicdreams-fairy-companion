package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.FairyProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** One invitation and, after consent, its running objective. Never holds players, entities or levels. */
final class Adventure {
    enum Source { QUEST, CIRCLE, VISITOR }
    final String kind;
    final Source source;
    final ResourceKey<Level> dimension;
    final UUID actor, fairy;
    final String token = UUID.randomUUID().toString();
    final List<UUID> guests = new ArrayList<>();
    UUID partner, helper, circleAsker, subject;
    BlockPos at, home, origin;
    long expires, later, since;
    int progress, goal, stage;
    boolean postponed, accepted, guided, rare;
    String detail = "";
    Component objective;

    Adventure(ServerPlayer p, Source source, String kind, Entity actor, UUID fairy) {
        this.source = source;
        this.kind = kind;
        this.actor = actor.getUUID();
        this.fairy = fairy;
        dimension = p.level().dimension();
        objective = Adventures.text("ask."+kind);
    }

    Entity speaker(ServerPlayer p) { return p.serverLevel().getEntity(actor); }
    FairyProfile profile(ServerPlayer p) {
        return fairy == null ? null : p.getData(FairyCompanion.FAIRY_DATA).profile(fairy);
    }
    Component name(ServerPlayer p) {
        if (source == Source.QUEST && profile(p) != null) return FairyPals.name(p, fairy);
        Entity e = speaker(p);
        return e == null ? Adventures.text("menu") : e.getDisplayName();
    }
    int color(ServerPlayer p) {
        if (source == Source.VISITOR) return -1;
        if (speaker(p) instanceof WildFairyEntity w) return w.getColor();
        return profile(p) == null ? -1 : profile(p).color();
    }
    String trait(ServerPlayer p) {
        if (profile(p) != null) return profile(p).traitEnum().key();
        return speaker(p) instanceof WildFairyEntity w ? w.getTrait().key() : "diligent";
    }
}
