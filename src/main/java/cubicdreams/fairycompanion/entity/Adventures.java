package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.Config;
import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.block.HeartStoneBlockEntity;
import cubicdreams.fairycompanion.net.ChatterPayload;
import cubicdreams.fairycompanion.net.InvitationPayload;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static cubicdreams.fairycompanion.entity.Adventure.Source.*;
import static cubicdreams.fairycompanion.entity.AdventureClock.*;

/** Server owns the choice, the speaker, the deadline and all transitions. Only an explicit interaction opens UI. */
public final class Adventures {
    private Adventures() {}
    // One story per player. Kept in memory only: logging out or restarting ends it without a penalty.
    static final Map<UUID, Adventure> live = new HashMap<>();
    static Component text(String key, Object... args) { return Component.translatable("story.cubicdreams_fairy_companion."+key,args); }
    /** A place as text ("dimension|position"), the form fairies remember places in. Storybook.remembered reads it back. */
    static String address(ServerPlayer p) { return p.level().dimension().location()+"|"+p.blockPosition().asLong(); }
    /** Whether fairies should hold their small talk: during a game, an open invitation, a quiet rest, or in quiet mode. */
    static boolean hush(ServerPlayer p) {
        Adventure a = live.get(p.getUUID());
        return Playtime.active(p) || mode(p).equals("quiet") || a != null && a.later == 0 && (!a.accepted || a.kind.equals("together"));
    }
    /** Nobody is asked anything in a fight. "Safe" means not hit by a mob in the last 30 seconds (600 ticks). */
    static boolean safe(ServerPlayer p) {
        return p.isAlive() && !p.isSpectator() && p.hurtTime == 0 && !p.isSleeping()
                && (p.getLastHurtByMob() == null || p.tickCount-p.getLastHurtByMobTimestamp() > 600);
    }
    /** Safe, and nothing else is going on: no game, story, older quest or event, and the pause between them is over. */
    static boolean free(ServerPlayer p) {
        return safe(p) && !Playtime.active(p) && !live.containsKey(p.getUUID()) && FairyQuests.of(p)==null && FairyEvents.of(p)==null
                && FairyQuests.gapOver(p);
    }
    /**
     * Runs for each player about once a second (every 20 ticks). First looks after the story that is running, and only
     * without one rolls for a new one.
 */
    static void tick(ServerPlayer p) {
        var a = live.get(p.getUUID());
        long t = now(p);
        // "< 20" and not "== 0", because this method doesn't run every tick: once a minute, whichever tick it lands on
        if (p.tickCount % 1200 < 20) FairyTeam.minute(p);
        if (Playtime.tick(p)) return;
        if (a != null) {
            if (!p.isAlive() || p.isSpectator() || a.dimension != p.level().dimension() || t >= a.expires) {
                finish(p, a, false);
                return;
            }
            // Postponed: ask again when the time comes and the player is free. If not free yet, keep waiting until it expires.
            if (a.later != 0) {
                if (t >= a.later && safe(p) && !busy(p) && !FairyChatter.busy(p)) {
                    if (!present(p,a)) { finish(p,a,false); return; }
                    a.later = 0;
                    signal(p,a);
                }
                return;
            }
            if (a.source == VISITOR && !WildVisits.present(p,a)) { finish(p,a,false); return; }
            if (!a.accepted) {
                // Not answered yet: the invitation goes away if the asker leaves or the player switches to busy or quiet.
                if (!present(p,a) || busy(p)) finish(p,a,false);
                return;
            }
            if (a.source == CIRCLE) {
                // FairyRequests runs the request itself. Here we only notice that it is over.
                if (!(p.serverLevel().getEntity(a.circleAsker) instanceof WildFairyEntity w) || w.request.isEmpty())
                    finish(p,a,false);
            } else if (a.source == VISITOR) WildVisits.tick(p,a);
            else Storybook.tick(p,a);
            return;
        }
        // Nothing is running. Don't start anything in danger, with a container open, or during an older quest or event.
        if (!safe(p) || p.containerMenu != p.inventoryMenu || !FairyQuests.gapOver(p)
                || FairyQuests.of(p)!=null || FairyEvents.of(p)!=null) return;
        var d = data(p);
        if (d.getLong("nextCheck") > t) return;
        boolean eager = mode(p).equals("eager");
        // Looking back on an old story comes first and takes the place of a new invitation this time.
        if (!busy(p) && Storybook.remember(p)) return;
        if (Config.QUESTS.get() && !busy(p) && d.getLong("quest") <= t) {
            // One roll a minute on average, with a per-player phase. Eager improves odds, never bypasses a cooldown.
            delay(p,"quest",900 + p.getRandom().nextInt(601));
            if (p.getRandom().nextInt(Math.max(1,Config.QUEST_CHANCE.get()/(eager ? 2 : 1))) == 0
                    && Storybook.choose(p)) return;
        }
        if (Config.EVENTS.get() && d.getLong("event") <= t && !mode(p).equals("quiet")) {
            delay(p,"event",900 + p.getRandom().nextInt(901));
            // Roll one opportunity. If the habitat doesn't fit, wait instead of forcing a calf every time.
            int roll = p.getRandom().nextInt(3);
            if (FairyChatter.busy(p)) return;
            if (roll==2) {
                if (!busy(p) && Config.STORY_WILD.get()) WildVisits.offer(p);
                return;
            }
            String kind = roll==0 ? "party" : "fireflies";
            // Tea parties and fireflies start by themselves, without a card, because they ask nothing of the player.
            if (eligible(p,kind) && (roll==0 ? FairyEvents.startParty(p) : FairyEvents.startFireflies(p))) reserve(p,kind);
        }
    }

    /** A fairy circle wants to ask something. HeartStoneBlockEntity decides when; this decides who asks, and whether it may. */
    public static void offerCircle(ServerPlayer p, HeartStoneBlockEntity stone, String kind) {
        if (!free(p) || busy(p) || !eligible(p,kind) || !FairyRequests.mayAsk(p,now(p))) return;
        var pos = stone.getBlockPos();
        for (var other : live.values())
            // one player at a time per circle
            if (other.source == CIRCLE && other.dimension == p.level().dimension() && pos.equals(other.home)) return;
        var candidates = p.serverLevel().getEntitiesOfClass(WildFairyEntity.class, new AABB(pos).inflate(32),
            w -> w.isAlive() && w.getRole()==WildFairyEntity.Role.CIRCLE && pos.equals(w.getHome())
                    && w.request.isEmpty() && !w.isStuck() && p.distanceToSqr(w)<48*48);
        if (candidates.isEmpty()) return;
        var w = candidates.get(p.getRandom().nextInt(candidates.size()));
        var a = new Adventure(p,CIRCLE,kind,w,null);
        a.home = pos;
        invite(p,a);
    }

    /** Whether the asker is still there, close enough and willing. Checked again at every step, because she can leave any time. */
    static boolean present(ServerPlayer p, Adventure a) {
        Entity e = a.speaker(p);
        double reach = a.source==CIRCLE ? 48 : 24;
        if (e==null || !e.isAlive() || e.distanceToSqr(p)>reach*reach) return false;
        if (a.source == QUEST) {
            var q = a.profile(p);
            // Your own fairy: happy enough, not hiding or shunning you, and either out with you or at home in your house.
            return q != null && !q.isAway() && q.happiness()>=FairyQuests.MIN_HAPPINESS
                    && !cubicdreams.fairycompanion.block.FairyHouseBlockEntity.hiding(q) && !FairyShun.shunned(p)
                    && (e instanceof FairyEntity f && FairyManager.all(p).contains(f)
                    || e instanceof WildFairyEntity w && p.getUUID().equals(w.getOwnerId()));
        }
        return true;
    }

    /** Shows the invitation. The cooldowns start here and not on "yes", so turning one down doesn't bring the next one sooner. */
    static boolean invite(ServerPlayer p, Adventure a) {
        if (!free(p) || busy(p) || !eligible(p,a.kind) || !present(p,a) || FairyChatter.busy(p)) return false;
        live.put(p.getUUID(),a);
        reserve(p,a.kind);
        if (a.source==QUEST) {
            afterQuest(p);
            FairyManager.updateFairy(p,a.fairy,q -> q.withTimer("asked", now(p)+Config.STORY_FAIRY.get()*MINUTE));
        }
        if (a.source==VISITOR) afterEvent(p);
        signal(p,a);
        return true;
    }

    /** Gets attention without opening a screen: a line, a chime, a marker, and she flies up to you. The player opens the card. */
    private static void signal(ServerPlayer p, Adventure a) {
        a.expires = now(p) + 20L*Config.STORY_OFFER.get();
        var e = a.speaker(p);
        if (a.source!=VISITOR) {
            PacketDistributor.sendToPlayer(p,new ChatterPayload(e.getId(),text("hello."+a.trait(p)),100));
            if (e instanceof FairyEntity f && f.canWork())
                // hovers two blocks ahead and a little to the side, so she doesn't block the crosshair
                f.play(i -> p.getEyePosition().add(p.getLookAngle().scale(2)).add(
                        p.getLookAngle().cross(new net.minecraft.world.phys.Vec3(0,1,0)).scale(.68)),60);
            if (e instanceof WildFairyEntity w && a.source==CIRCLE) w.goToward(p.getEyePosition(),1.1);
        } else if (FairyManager.get(p)!=null && FairyManager.get(p).canWork()) {
            var f=FairyManager.get(p);
            f.play(i -> e.isAlive() ? e.position().add(0,1,0) : null,65);
        }
        p.playNotifySound(FairyCompanion.SOUND_CHIME.get(),net.minecraft.sounds.SoundSource.PLAYERS,.45f,1.3f);
        send(p,a,a.source==VISITOR?"animal":a.rare?"rare":"marker",a.objective);
    }

    /** page tells the client what to do: show a marker, show a card with certain buttons, or clear. See InvitationScreen. */
    private static void send(ServerPlayer p, Adventure a, String page, Component body) {
        Entity speaker = a.speaker(p);
        PacketDistributor.sendToPlayer(p,new InvitationPayload(page,a.token,
                speaker==null || !Config.STORY_ICONS.get() ? -1 : speaker.getId(),a.color(p),a.name(p),body));
    }
    private static boolean freeForPlay(ServerPlayer p) {
        return !live.containsKey(p.getUUID()) && FairyQuests.of(p)==null && FairyEvents.of(p)==null;
    }
    private static void settings(ServerPlayer p) {
        var m=mode(p);
        PacketDistributor.sendToPlayer(p,new InvitationPayload(freeForPlay(p)?"idle":"prefs","",-1,-1,text("menu"),
                text("preferences",text(m), FairyTeam.size(p))));
    }
    /** Answers the talk key (;): the running story, an older quest or event, or otherwise the settings page. */
    private static void show(ServerPlayer p, Adventure a, boolean detail) {
        if (a==null) {
            var q=FairyQuests.of(p);
            var e=FairyEvents.of(p);
            if (q==null && e==null) { settings(p); return; }
            String kind = q!=null ? q.kind : e.kind;
            // Older quests and events have no token of their own. Kind and end time together serve as one; reply() checks the same.
            String token = kind+"-"+(q!=null?q.until:e.until);
            Component goal = q!=null && kind.equals("nemesis") ? text("pursue",q.item.getHoverName()) : text("ask."+kind);
            PacketDistributor.sendToPlayer(p,new InvitationPayload("active",token,-1,-1,text("menu"),goal));
            return;
        }
        if (a.later!=0) { settings(p); return; }
        if (a.accepted) { send(p,a,"active",a.objective); return; }
        if (!present(p,a)) return;
        boolean intro = !detail && a.source != VISITOR;
        // "Once" pages have no "later" button: it was used already, the visitor won't wait, or the server switched it off.
        String suffix = a.postponed || a.source==VISITOR || !Config.STORY_LATER.get() ? "Once":"";
        send(p,a,(intro?"greet":"ask")+suffix,intro?text("hello."+a.trait(p)):a.objective);
    }

    /**
     * A button on a card was pressed. arg is "action|token" and comes from the client, so nothing in it is trusted: unknown
     * actions do nothing, the token must match, and the state is checked again on the server.
 */
    public static void reply(ServerPlayer p, String arg) {
        String[] args = arg.split("\\|",2);
        String op = args[0], token = args.length==2 ? args[1] : "";
        var a = live.get(p.getUUID());
        // Games use the same message and get the first look.
        if (Playtime.handle(p,op,token)) return;
        switch(op) {
            case "open" -> { show(p,a,false); return; }
            case "prefs" -> { settings(p); return; }
            case "busy15","busy30","busy60","normal","eager","quiet","busy" -> {
                // "busy15", "busy30", "busy60": busy for that many minutes. Plain words set the lasting mode.
                if (op.startsWith("busy") && op.length()>4) delay(p,"busyUntil",Integer.parseInt(op.substring(4))*MINUTE);
                else { data(p).remove("busyUntil"); data(p).putString("mode",op); dirty(p); }
                if (a!=null && !a.accepted && busy(p)) finish(p,a,false);
                p.displayClientMessage(text("mode",text(mode(p))),true);
                return;
            }
        }
        if (a==null) {
            var q=FairyQuests.of(p);
            var e=FairyEvents.of(p);
            if (q==null && e==null) return;
            if (!token.equals(q!=null?q.kind+"-"+q.until:e.kind+"-"+e.until)) return;
            if (op.equals("abandon")) PacketDistributor.sendToPlayer(p,new InvitationPayload("confirm",token,-1,-1,text("menu"),
                    text(q!=null && q.kind.equals("nemesis") ? "sureNemesis" : "sure")));
            if (op.equals("stop")) { if (q!=null) FairyQuests.giveUp(p); else FairyEvents.end(p,false); }
            return;
        }
        // An answer to an old card, from another dimension, or too late. Ignore it quietly.
        if (!token.equals(a.token) || a.dimension!=p.level().dimension() || a.later!=0 || now(p)>=a.expires) return;
        if (a.accepted) {
            if (op.equals("abandon")) send(p,a,"confirm",text("sure"));
            if (op.equals("stop")) finish(p,a,false);
            return;
        }
        if (!safe(p) || !present(p,a)) return;
        switch(op) {
            case "listen" -> show(p,a,true);
            case "later" -> {
                if (a.postponed || a.source==VISITOR || !Config.STORY_LATER.get()) return;
                a.postponed = true;
                a.later = now(p)+between(p,10,20);
                a.expires = a.later+2*MINUTE;
                send(p,a,"clear",Component.empty());
            }
            case "no" -> {
                if (a.source!=VISITOR) PacketDistributor.sendToPlayer(p,new ChatterPayload(a.speaker(p).getId(),text("no."+a.trait(p)),80));
                finish(p,a,false);
            }
            case "yes" -> accept(p,a);
        }
    }

    /** The player said yes. The world may have changed since the card appeared, so starting can still fail. */
    private static void accept(ServerPlayer p, Adventure a) {
        boolean ok;
        a.since=now(p);
        a.expires=a.since+Config.STORY_TASK_TIME.get()*MINUTE;
        if (a.source==CIRCLE) {
            ok=false;
            var l=p.serverLevel();
            if (l.isLoaded(a.home) && l.getBlockEntity(a.home) instanceof HeartStoneBlockEntity stone
                    && !stone.angry() && FairyRequests.mayAsk(p,now(p)) && a.speaker(p) instanceof WildFairyEntity w) {
                var asker=FairyRequests.start(l,stone,p,a.kind,w);
                // FairyRequests has its own deadline. End two seconds after it, so it gets to finish first.
                if (asker!=null) {
                    a.circleAsker=asker.getUUID();
                    a.expires=now(p)+FairyRequests.TICKS+40;
                    ok=true;
                }
            }
        } else if (a.source==VISITOR) ok=Config.EVENTS.get() && Config.STORY_WILD.get() && WildVisits.start(p,a);
        else if (!Config.QUESTS.get()) ok=false;
        else if (a.speaker(p) instanceof FairyEntity f && java.util.Set.of("nemesis","bottle","fetch").contains(a.kind)) {
            ok=switch(a.kind) {
                case "nemesis" -> FairyQuests.startNemesis(p,f);
                case "bottle" -> FairyQuests.startBottle(p,f);
                default -> FairyQuests.startFetch(p,f);
            };
            // These three are the older quests, and FairyQuests takes over from here. Only the invitation was ours.
            if (ok) {
                live.remove(p.getUUID());
                send(p,a,"clear",Component.empty());
                return;
            }
        } else ok=Storybook.start(p,a);
        if (!ok) {
            p.displayClientMessage(text("changed"),true);
            finish(p,a,false);
            return;
        }
        a.accepted=true;
        send(p,a,"clear",Component.empty());
        if (a.source!=CIRCLE) p.displayClientMessage(a.objective,false);
    }

    /** The only way a story ends, won or not. Removing it first makes sure it can't pay out or clean up twice. */
    static void finish(ServerPlayer p, Adventure a, boolean won) {
        if (!live.remove(p.getUUID(),a)) return;
        ended(p);
        var level=p.server.getLevel(a.dimension);
        if (a.source==QUEST && a.accepted) afterQuest(p);
        if (a.circleAsker!=null && level!=null && level.getEntity(a.circleAsker) instanceof WildFairyEntity w
                && p.getUUID().equals(w.helper) && !w.request.isEmpty()) FairyRequests.cancel(level,w);
        if (a.at!=null && a.guided) FairyTrails.stop(p,a.at);
        if (won) Storybook.reward(p,a);
        if (level!=null) WildVisits.cleanup(level,a);
        // no connection: test players, or someone just leaving
        if (p.connection!=null) send(p,a,"clear",Component.empty());
    }

    public static void forget(ServerPlayer p) {
        Playtime.forget(p);
        var a=live.get(p.getUUID());
        if (a!=null) finish(p,a,false);
    }
    public static void clear() { live.clear(); Playtime.clear(); }
    public static void register(IEventBus bus) {
        WildVisits.register(bus);
        bus.addListener((PlayerInteractEvent.EntityInteract e) -> {
            if (!(e.getEntity() instanceof ServerPlayer p) || e.getHand()!=InteractionHand.MAIN_HAND) return;
            var a=live.get(p.getUUID());
            // Clicking the asker opens the card. For a fairy only with an empty hand and not sneaking, because those clicks already
            // mean something else (treats, her menu).
            if (a!=null && a.later==0 && a.actor.equals(e.getTarget().getUUID())) {
                if (a.source==VISITOR && a.accepted) WildVisits.interact(p,a);
                else if (!a.accepted && (a.source==VISITOR || p.getMainHandItem().isEmpty() && !p.isShiftKeyDown())) show(p,a,false);
                else return;
                e.setCancellationResult(InteractionResult.SUCCESS);
                e.setCanceled(true);
            }
        });
    }
}
