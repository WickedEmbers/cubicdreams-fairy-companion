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
    /** Who asks: one of your own fairies, a wild fairy from a circle, or an animal visitor. */
    enum Source { QUEST, CIRCLE, VISITOR }
    // kind is the story's name. It is also the last part of its text keys (story.cubicdreams_fairy_companion.ask.<kind>) and cooldowns.
    final String kind;
    final Source source;
    final ResourceKey<Level> dimension;
    // actor is the entity that speaks. fairy is her profile, or null for circles and for visitors without a fairy out.
    final UUID actor, fairy;
    // Sent with every card and checked on every answer, so a late click on an old card can't answer a new invitation.
    final String token = UUID.randomUUID().toString();
    // Temporary entities made for this story. WildVisits.cleanup removes them when it ends.
    final List<UUID> guests = new ArrayList<>();
    // partner: a second fairy in the story. helper: the fairy who healed a visitor. circleAsker: the wild fairy with the
    // request. subject: the animal being looked at in a portrait.
    UUID partner, helper, circleAsker, subject;
    // at: where to go. home: the fairy house or heart stone it belongs to. origin: where the player was when asked.
    BlockPos at, home, origin;
    // Overworld game times. later is 0 unless the player chose "ask me later".
    long expires, later, since;
    // What these count differs per kind; see Storybook.tick, WildVisits.tick and LittleMysteries.tick.
    int progress, goal, stage;
    // guided: a trail to "at" is showing and has to be stopped at the end. rare: gets the purple marker.
    boolean postponed, accepted, guided, rare;
    // Extra word per kind: an item, a place, an animal or the chosen ending.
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
    /** Her colour for the little portrait on the card. -1 means no portrait, as for animals. */
    int color(ServerPlayer p) {
        if (source == Source.VISITOR) return -1;
        if (speaker(p) instanceof WildFairyEntity w) return w.getColor();
        return profile(p) == null ? -1 : profile(p).color();
    }
    /** Picks which version of a line is spoken. Diligent is only the fallback when nobody is left to ask. */
    String trait(ServerPlayer p) {
        if (profile(p) != null) return profile(p).traitEnum().key();
        return speaker(p) instanceof WildFairyEntity w ? w.getTrait().key() : "diligent";
    }
}
