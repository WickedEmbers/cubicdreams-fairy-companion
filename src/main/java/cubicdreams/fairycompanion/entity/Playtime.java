package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.FairyProfile;
import cubicdreams.fairycompanion.net.InvitationPayload;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static cubicdreams.fairycompanion.entity.AdventureClock.*;
import static cubicdreams.fairycompanion.entity.Adventures.text;

/** Voluntary games. No invitation roll, world edits, inventory cost or repeatable item rewards. */
final class Playtime {
    // Games in progress, one per player, in memory only.
    private static final Map<UUID,Playtime> games = new HashMap<>();
    // A tale's id is built from the player's choices: hero, then path (0 or 1), then ending (0 or 1), for example "star10".
    private static final List<String> HEROES = List.of("knight","star","spud");
    private static final List<String> PATHS = List.of("knight0","knight1","star0","star1","spud0","spud1");
    private final ResourceKey<Level> level;
    private UUID fairy;
    private UUID partner;
    private long expires;
    // token changes with every card. page is the card now showing. notes is the bell tune so far. story is the tale so far.
    String token, page, notes = "", story = "";

    private Playtime(ServerPlayer p, FairyEntity f) {
        level = p.level().dimension();
        fairy = f.getProfileId();
    }
    static Playtime of(ServerPlayer p) { return games.get(p.getUUID()); }
    static boolean active(ServerPlayer p) { return of(p) != null; }
    static void forget(ServerPlayer p) { games.remove(p.getUUID()); }
    static void clear() { games.clear(); }

    /** Playing never gets in the way of something else: not in danger, in a container, or during a story, quest or event. */
    private static boolean available(ServerPlayer p) {
        return Adventures.safe(p) && p.containerMenu == p.inventoryMenu && !FairyChatter.busy(p)
                && !Adventures.live.containsKey(p.getUUID()) && FairyQuests.of(p)==null && FairyEvents.of(p)==null;
    }
    /** Whether the game can go on: answered in time, same dimension, and the fairy is still near. */
    private boolean valid(ServerPlayer p) {
        return now(p)<expires && level==p.level().dimension() && available(p)
                && FairyTeam.nearby(p).stream().anyMatch(f -> fairy.equals(f.getProfileId()));
    }
    /** Once a second. True while a game is running, so that Adventures starts nothing else. Closes the card if it can't go on. */
    static boolean tick(ServerPlayer p) {
        var game = of(p);
        if (game == null) return false;
        if (!game.valid(p)) {
            forget(p);
            PacketDistributor.sendToPlayer(p,new InvitationPayload("clear",game.token,-1,-1,Component.empty(),Component.empty()));
        }
        return true;
    }
    /** Handles a card button if it belongs to a game. Returns false if Adventures should look at it instead. */
    static boolean handle(ServerPlayer p,String op,String token) {
        var g = of(p);
        if (op.equals("play")) {
            if (g!=null || !available(p)) return true;
            var friends = FairyTeam.nearby(p);
            if (friends.isEmpty()) {
                p.displayClientMessage(text("needFriend"),true);
                return true;
            }
            g = new Playtime(p,friends.getFirst());
            games.put(p.getUUID(),g);
            g.menu(p);
            return true;
        }
        if (g==null) return false;
        // The talk key during a game leaves the game and shows the usual card.
        if (op.equals("open")) { forget(p); return false; }
        if (!g.token.equals(token)) return true;
        if (op.equals("bye") || !g.valid(p)) { forget(p); return true; }
        g.choose(p,op);
        return true;
    }
    private FairyProfile profile(ServerPlayer p) { return p.getData(FairyCompanion.FAIRY_DATA).profile(fairy); }
    /** Sends the next card, with a new token and three minutes to answer. */
    private void show(ServerPlayer p,String next,Component body) {
        page = next;
        token = UUID.randomUUID().toString();
        expires = now(p)+3*MINUTE;
        PacketDistributor.sendToPlayer(p,new InvitationPayload(next,token,-1,profile(p).color(),FairyPals.name(p,fairy),body));
    }
    /** The start card. Her best friend or rival joins in if she is there, otherwise any other fairy nearby. */
    private void menu(ServerPlayer p) {
        notes = story = "";
        var group = FairyTeam.nearby(p);
        var lead = FairyManager.entityOf(p,fairy);
        var other = FairyPals.partner(p,lead,group);
        if (other==null) other=group.stream().filter(f -> !fairy.equals(f.getProfileId())).findFirst().orElse(null);
        partner = other==null ? null : other.getProfileId();
        var intro = text("play."+profile(p).traitEnum().key()).copy();
        if (partner!=null) intro.append(" ").append(text("duet",FairyPals.name(p,partner)));
        show(p,group.size()>1 ? "playGroup" : "playSolo",intro);
    }
    /** A choice on the current card. Only choices that belong to that card count, whatever the client sends. */
    private void choose(ServerPlayer p,String op) {
        if (op.equals("again")) { menu(p); return; }
        if (page.equals("playSolo") || page.equals("playGroup")) {
            switch (op) {
                case "nextPal" -> {
                    var group=FairyTeam.nearby(p);
                    for (int i=0;i<group.size();i++) if (fairy.equals(group.get(i).getProfileId())) {
                        fairy=group.get((i+1)%group.size()).getProfileId();
                        break;
                    }
                    menu(p);
                }
                case "tale" -> show(p,"hero",text("once"));
                case "reread" -> {
                    String id=profile(p).extra("last_tale");
                    show(p,"read",id.matches("(knight|star|spud)[01][01]") ? ending(id) : text("blank"));
                }
                case "bells" -> {
                    notes = "" + p.getRandom().nextInt(3);
                    extend(p);
                }
            }
        } else if (page.equals("hero") && HEROES.contains(op)) {
            story=op;
            show(p,"path"+story,text("start."+story));
        } else if (page.equals("path"+story) && (op.equals(story+"0") || op.equals(story+"1"))) {
            story=op;
            show(p,"turn",text("middle."+story));
        } else if (page.equals("turn") && PATHS.contains(story) && (op.equals("hug") || op.equals("trick"))) {
            story+=op.equals("hug")?"0":"1";
            FairyManager.updateFairy(p,fairy,q -> archive(q,story));
            mark(p,"tale");
            show(p,"read",ending(story));
        } else if (page.startsWith("bells") && op.startsWith("notes")) {
            if (!op.equals("notes"+notes)) {
                // a wrong note plays the same tune again; you can't lose
                show(p,"bells"+notes,text("retry"));
            } else if (notes.length()<4) extend(p);
            else {
                mark(p,"bells");
                show(p,"read",text("bravo."+profile(p).traitEnum().key()));
            }
        }
    }
    /** Remembers a finished tale for the Journal, one flag per ending, so at most twelve per fairy. */
    static cubicdreams.fairycompanion.data.FairyProfile archive(cubicdreams.fairycompanion.data.FairyProfile q, String story) {
        String previous=q.extra("last_tale");
        if (cubicdreams.fairycompanion.Config.DIARY.get()) {
            // Older versions only kept the last tale. Move that one into the collection too, before it is replaced.
            if (previous.matches("(knight|star|spud)[01][01]")) q=q.withExtra("tale_"+previous,"1");
            if (story.matches("(knight|star|spud)[01][01]")) q=q.withExtra("tale_"+story,"1");
        }
        return q.withExtra("last_tale",story);
    }

    /** The whole tale as text: beginning, middle and end, picked by its id. */
    private static Component ending(String id) {
        return text("start."+id.substring(0,id.length()-2)).copy().append(" ")
                .append(text("middle."+id.substring(0,id.length()-1))).append(" ").append(text("end."+id));
    }
    /** Makes the tune one note longer and plays it. */
    private void extend(ServerPlayer p) {
        notes += p.getRandom().nextInt(3);
        show(p,"bells"+notes,text("listenBells",notes.length()-1));
    }
    /** A game was finished. Memories and friendship count at most once per 20 minutes; you can play as often as you like. */
    private void mark(ServerPlayer p,String kind) {
        var q=profile(p);
        long t=now(p);
        if (q.ready("play_"+kind,t)) {
            FairyHeart.game(p,fairy,kind);
            FairyManager.updateFairy(p,fairy,x -> x.withTimer("play_"+kind,t+20*MINUTE));
            if (kind.equals("tale")) FairyDiary.add(p,fairy,"tale","#story.cubicdreams_fairy_companion.end."+story);
            else FairyDiary.add(p,fairy,"bells");
        }
        var lead=FairyManager.entityOf(p,fairy);
        if (lead!=null) lead.jingle();
        if (partner==null || FairyTeam.nearby(p).stream().noneMatch(f -> partner.equals(f.getProfileId()))) return;
        var b=p.getData(FairyCompanion.FAIRY_DATA).profile(partner);
        if (!q.ready("play_pair",t) || !b.ready("play_pair",t)) return;
        for (UUID id:List.of(fairy,partner)) FairyManager.updateFairy(p,id,x -> x.withTimer("play_pair",t+20*MINUTE));
        FairyDiary.add(p,partner,"shared",FairyPals.name(p,fairy).getString());
        FairyTeam.share(p,fairy,partner);
    }
}
