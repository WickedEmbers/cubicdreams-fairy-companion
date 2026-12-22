package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.Config;
import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.block.FairyHomeLife;
import cubicdreams.fairycompanion.block.FairyHouseBlockEntity;
import cubicdreams.fairycompanion.data.FairyProfile;
import cubicdreams.fairycompanion.net.ChatterPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.*;
import java.util.function.Predicate;

import static cubicdreams.fairycompanion.entity.AdventureClock.*;
import static cubicdreams.fairycompanion.entity.Adventures.*;

/** Choose a speaker before rolling a story. Check actual local landmarks before offering a destination. */
final class Storybook {
    private Storybook() {}
    // Kinds by who can tell them. PERSONAL and EXPLORE come from a fairy who is out with you, COMMUNITY from one at home.
    static final List<String> PERSONAL=List.of("gift","place","fear","taste","shiny","memory","dream","together");
    static final List<String> EXPLORE=List.of("lights","cache","view","whispers","bloom","messenger","post","portrait","compass");
    static final List<String> COMMUNITY=List.of("improve","surprise","apprentice","race","pantry","neighbour");
    // The older quests from before the invitations. FairyQuests still runs them; here they are only offered.
    static final List<String> LEGACY=List.of("fetch","nemesis","bottle");
    /** A fairy who could ask. home is her house if she is at home, or null if she is out with you. */
    private record Candidate(Entity actor,FairyProfile q,BlockPos home) {}
    private static boolean available(ServerPlayer p,FairyProfile q) {
        return q!=null && !q.isAway() && q.happiness()>=FairyQuests.MIN_HAPPINESS
                && q.ready("asked",now(p)) && !FairyHouseBlockEntity.hiding(q);
    }

    /**
     * Tries to find a fairy with something to ask, and shows her invitation. Each kind is checked against the world first
     * (prepare), so she never asks for something that can't be done here. Returns whether an invitation was shown.
 */
    static boolean choose(ServerPlayer p) {
        if (!free(p) || busy(p) || FairyChatter.busy(p) || FairyShun.shunned(p)) return false;
        var d=p.getData(FairyCompanion.FAIRY_DATA);
        var candidates=new ArrayList<Candidate>();
        for (var f:FairyTeam.nearby(p)) {
            var q=d.profile(f.getProfileId());
            if (available(p,q) && f.canWork()) candidates.add(new Candidate(f,q,null));
        }
        if (Config.STORY_HOME.get()) {
            var l=p.serverLevel();
            for (var w:l.getEntitiesOfClass(WildFairyEntity.class,p.getBoundingBox().inflate(12),
                    w->w.getRole()==WildFairyEntity.Role.HOUSE && p.getUUID().equals(w.getOwnerId()))) {
                BlockPos pos=w.getHome();
                if (pos==null || !l.isLoaded(pos) || !(l.getBlockEntity(pos) instanceof FairyHouseBlockEntity house)
                        || !p.getUUID().equals(house.owner())) continue;
                var q=house.profileOf(l,w);
                if (available(p,q)) candidates.add(new Candidate(w,q,pos));
            }
        }
        // Whoever asked longest ago goes first. The shuffle before the sort decides between equals.
        Collections.shuffle(candidates,new Random(p.getRandom().nextLong()));
        candidates.sort(Comparator.comparingLong(c -> c.q.timer("asked")));
        for (var c:candidates) {
            List<String> kinds=new ArrayList<>();
            if (c.home!=null) kinds.addAll(COMMUNITY);
            else {
                kinds.addAll(PERSONAL);
                kinds.addAll(EXPLORE);
                kinds.addAll(LEGACY);
            }
            kinds.removeIf(k->!eligible(p,k));
            // Weighted draw without putting back: a kind that doesn't fit here is dropped, and the next one is drawn.
            while (!kinds.isEmpty()) {
                int sum=0;
                for (var k:kinds) sum+=weight(k,c.q);
                int roll=p.getRandom().nextInt(sum);
                String k=kinds.getFirst();
                for (var test:kinds) if ((roll-=weight(test,c.q))<0) { k=test; break; }
                kinds.remove(k);
                var a=new Adventure(p,Adventure.Source.QUEST,k,c.actor,c.q.id());
                a.home=c.home;
                // at most 4 even for a fairy who likes it: these get the rare marker
                a.rare=weight(k,c.q)<=4;
                if (prepare(p,a) && invite(p,a)) return true;
            }
        }
        return false;
    }

    /** How likely a kind is, compared with the others. A fairy is twice as likely to ask for something that suits her trait. */
    private static int weight(String kind,FairyProfile q) {
        int n=switch(kind) {
            case "memory","messenger" -> 1;
            case "dream","cache","neighbour","post" -> 4;
            case "fetch","bottle","nemesis","pantry","together" -> 50;
            case "fear","gift","shiny","improve","apprentice","place" -> 30;
            default -> 15;
        };
        boolean favourite=switch(q.traitEnum()) {
            case CHEEKY -> kind.equals("shiny") || kind.equals("race");
            case DREAMY -> kind.equals("dream") || kind.equals("view");
            case SHY -> kind.equals("together") || kind.equals("gift");
            case BOLD -> kind.equals("nemesis") || kind.equals("fear");
            case DILIGENT -> kind.equals("apprentice") || kind.equals("fetch");
        };
        return favourite?n*2:n;
    }

    /** The nearest matching block at least 4 blocks away, so that there is something to walk to. */
    private static BlockPos nearest(ServerPlayer p,int r,Predicate<net.minecraft.world.level.block.state.BlockState> match) {
        BlockPos origin=p.blockPosition();
        BlockPos[] best={null};
        FairyScan.box(p.level(),origin.offset(-r,-5,-r),origin.offset(r,5,r),match,(q,s)-> {
            double d=q.distSqr(origin);
            if (d>=16 && (best[0]==null || d<best[0].distSqr(origin))) best[0]=q.immutable();
        });
        return best[0];
    }

    /** Reads a place written by Adventures.address. Null if it is damaged, in another dimension or not loaded: never load a chunk for this. */
    private static BlockPos remembered(ServerPlayer p,String address) {
        int sep=address.indexOf('|');
        if (sep<0 || !address.substring(0,sep).equals(p.level().dimension().location().toString())) return null;
        try {
            BlockPos at=BlockPos.of(Long.parseLong(address.substring(sep+1)));
            return p.level().isLoaded(at) && p.level().getWorldBorder().isWithinBounds(at) ? at:null;
        } catch (NumberFormatException ignore) { return null; }
    }

    /** A second fairy for the story: one who lives in the same house, or otherwise one who is out with you. */
    private static FairyProfile other(ServerPlayer p,Adventure a) {
        var d=p.getData(FairyCompanion.FAIRY_DATA);
        if (a.home!=null && p.level().isLoaded(a.home) && p.level().getBlockEntity(a.home) instanceof FairyHouseBlockEntity house) {
            for (var w:p.serverLevel().getEntitiesOfClass(WildFairyEntity.class,new net.minecraft.world.phys.AABB(a.home).inflate(14),
                    w->w.getRole()==WildFairyEntity.Role.HOUSE && a.home.equals(w.getHome()))) {
                var q=house.profileOf(p.serverLevel(),w);
                if (q!=null && !a.fairy.equals(q.id())) return q;
            }
        }
        for (var f:FairyTeam.nearby(p)) if (!a.fairy.equals(f.getProfileId())) return d.profile(f.getProfileId());
        return null;
    }

    /**
     * Whether this story can happen here and now. Also fills in what it needs: place, partner, item and the text on the card.
     * It must not change the world or spend anything, because the player hasn't agreed yet.
 */
    static boolean prepare(ServerPlayer p,Adventure a) {
        var q=a.profile(p);
        if (q==null) return false;
        var level=p.serverLevel();
        String key="ask."+a.kind;
        BlockPos from=p.blockPosition();
        switch (a.kind) {
            case "post","portrait","compass" -> { return Config.MYSTERIES.get() && LittleMysteries.setup(p,a); }
            case "nemesis" -> {
                if (level.getDifficulty()==net.minecraft.world.Difficulty.PEACEFUL || FairyArch.enemy(q)==null
                        || !FairyArch.allowed(FairyArch.enemy(q)) || !FairyFavourite.on()) return false;
                if (FairyQuests.spot(level,from,FairyQuests.NEMESIS_MIN,FairyQuests.NEMESIS_MAX,FairyArch.enemy(q),true)==null) return false;
                a.objective=text(key,FairyArch.enemy(q).getDescription(),FairyFavourite.name(FairyFavourite.of(p,q)));
            }
            case "gift","race","surprise","apprentice","neighbour" -> {
                var b=other(p,a);
                if (b==null) return false;
                a.partner=b.id();
                if (a.kind.equals("gift")) {
                    a.detail=FairyFavourite.of(p,b);
                    if (a.detail.isEmpty()) return false;
                }
                // only for a fairy you have known for at most 7 Minecraft days
                if (a.kind.equals("neighbour") && FairyMemories.days(p,b)>7) return false;
                a.objective=text(key,FairyPals.name(p,b.id()), a.detail.isEmpty()?Component.empty():FairyFavourite.name(a.detail));
            }
            case "pantry" -> {
                if (a.home==null || !(level.getBlockEntity(a.home) instanceof FairyHouseBlockEntity house)) return false;
                int n=house.pantryWheat(level);
                // -1 means no chest at the house; 8 wheat is what tick() asks for
                if (n<0 || n>=8) return false;
            }
            case "improve" -> {
                if (a.home==null || !(level.getBlockEntity(a.home) instanceof FairyHouseBlockEntity house)) return false;
                if (!Config.HOUSE_DECORATIONS.get()) return false;
                house.measureComfort(level);
                // Remember today's comfort. Any improvement on it counts; 5 is the most a house can have.
                a.stage=house.comfort();
                if (a.stage>=5) return false;
            }
            case "place" -> {
                // She only asks for a favourite place while you are already in one.
                a.detail=FairyBond.likes(p,q)[0];
                if (!FairyBond.PLACES.containsKey(a.detail) || !FairyBond.inPlace(p,a.detail)) return false;
                a.objective=text(key,Component.translatable("like.cubicdreams_fairy_companion.place."+a.detail));
            }
            case "fear" -> {
                var type=FairyArch.enemy(q);
                if (type==null || level.getDifficulty()==net.minecraft.world.Difficulty.PEACEFUL || type.is(FairyArch.DREADS)) return false;
                // Getting over a fear takes four stories, one step each. The timer store is only used here to save the number.
                a.stage=(int)Math.min(4,q.timer("fearSteps"));
                if (a.stage==4 || threats(p,q).isEmpty()) return false;
                a.objective=text("fear."+a.stage,type.getDescription());
            }
            case "taste" -> {
                String origin=q.extra(FairyMemories.MET_BIOME);
                if (origin.isEmpty()) return false;
                // A taste of home: something from the biome where you met her. Dandelion fits everywhere else.
                a.detail=origin.contains("cherry")?"pink_petals":origin.contains("jungle")?"cocoa_beans":
                    origin.contains("snow") || origin.contains("taiga")?"spruce_sapling":
                    origin.contains("lush")?"glow_berries":origin.contains("beach")?"sand":"dandelion";
                a.objective=text(key,Component.translatable(origin),ingredient(a.detail).getDescription());
            }
            case "memory" -> {
                // the most personal place first; not one you are practically standing in
                for (String mark:List.of("our_place","boss_place","first_place")) {
                    BlockPos pos=remembered(p,q.extra(mark));
                    if (pos!=null && from.distSqr(pos)>36) { a.at=pos; a.detail=mark; break; }
                }
                if (a.at==null) return false;
                a.objective=text("memory."+a.detail);
            }
            case "view" -> {
                long day=level.getDayTime()%24000;
                // Asked in the afternoon, so there is time to walk to a good spot before sunset.
                if (level.dimension()!=Level.OVERWORLD || !level.canSeeSky(from) || day<9000 || day>12400 || level.isRaining()) return false;
            }
            case "bloom","dream" -> {
                if (a.kind.equals("dream") && level.getDayTime()%24000>6000) return false;
                a.at=nearest(p,20,s->s.is(BlockTags.FLOWERS));
                if (a.at==null) return false;
                a.objective=text(key,level.getBlockState(a.at).getBlock().getName());
            }
            case "whispers" -> {
                if (level.canSeeSky(from)) return false;
                a.at=nearest(p,16,s->s.is(Blocks.DEEPSLATE) || s.is(Blocks.AMETHYST_BLOCK) || s.is(Blocks.DRIPSTONE_BLOCK));
                if (a.at==null) return false;
            }
            case "shiny","cache","lights","messenger" -> {
                if (a.kind.equals("messenger") && !Config.WILD_FAIRIES.get()) return false;
                if (a.kind.equals("lights") && !level.isNight()) return false;
                a.at=FairyQuests.spot(level,from,10,28,net.minecraft.world.entity.EntityType.PLAYER,false);
                if (a.at==null) return false;
            }
            case "together" -> {
                int lo=Config.STORY_REST_MIN.get(), hi=Config.STORY_REST_MAX.get();
                a.goal=lo+p.getRandom().nextInt(Math.max(0,hi-lo)+1);
                a.objective=text(key,a.goal);
            }
            case "bottle" -> {
                if (FairyQuests.spot(level,from,FairyQuests.BOTTLE_MIN,FairyQuests.BOTTLE_MAX,
                        net.minecraft.world.entity.EntityType.ITEM,false)==null) return false;
            }
            case "fetch" -> { if (!FairyQuests.canFetch(p)) return false; }
            default -> { return false; }
        }
        return true;
    }

    private static net.minecraft.world.item.Item ingredient(String id) {
        return net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.withDefaultNamespace(id));
    }
    private static List<Mob> threats(ServerPlayer p,FairyProfile q) {
        return p.serverLevel().getEntitiesOfClass(Mob.class,p.getBoundingBox().inflate(24),
                m->m.isAlive() && FairyArch.isEnemy(q,m) && !FairyArch.isDread(m) && p.hasLineOfSight(m));
    }

    /** The player agreed: set the time limit and show the trail. False if something disappeared in the meantime. */
    static boolean start(ServerPlayer p,Adventure a) {
        if (EXPLORE.contains(a.kind) || a.kind.equals("memory") || a.kind.equals("place"))
            a.expires=now(p)+Config.STORY_TRAVEL_TIME.get()*MINUTE;
        if (a.home!=null && !homeValid(p,a)) return false;
        if (a.at!=null) {
            if (!p.level().isLoaded(a.at)) return false;
            if (a.kind.equals("messenger") && !WildVisits.messenger(p,a)) return false;
            a.guided=true;
            FairyTrails.toBlock(p,a.at,a.profile(p).color(),(int)(a.expires-now(p)));
        }
        // A race goes from the house to a spot near it and back, within one minute (1200 ticks).
        if (a.kind.equals("race")) {
            a.at=FairyQuests.spot(p.serverLevel(),a.home,8,12,net.minecraft.world.entity.EntityType.PLAYER,false);
            if (a.at==null) return false;
            a.guided=true;
            FairyTrails.toBlock(p,a.at,0xFFE38A,1200);
            a.expires=now(p)+1200;
        }
        if (a.kind.equals("together")) a.at=p.blockPosition();
        return true;
    }
    /** The house still stands, is still yours, and the same fairy still lives in it. */
    private static boolean homeValid(ServerPlayer p,Adventure a) {
        return p.level().isLoaded(a.home) && p.level().getBlockEntity(a.home) instanceof FairyHouseBlockEntity house
                && p.getUUID().equals(house.owner())
                && a.speaker(p) instanceof WildFairyEntity resident && a.home.equals(resident.getHome())
                && java.util.Objects.equals(house.profileOf(p.serverLevel(),resident),a.profile(p));
    }

    /** Once a second while the story runs: is the goal reached? For most kinds, progress counts seconds. */
    static void tick(ServerPlayer p,Adventure a) {
        var q=a.profile(p);
        var l=p.serverLevel();
        if (q==null || a.home!=null && (!(a.speaker(p) instanceof WildFairyEntity) || !homeValid(p,a))) {
            finish(p,a,false); return;
        }
        Entity actor=a.speaker(p);
        // She is too far away or busy. Only wait; the time limit ends the story if it lasts.
        if (actor==null || !actor.isAlive() || actor.distanceToSqr(p)>32*32 || q.isAway() || FairyHouseBlockEntity.hiding(q)) return;
        var held=p.getMainHandItem();
        var pos=p.blockPosition();
        boolean close=a.at!=null && a.at.distSqr(pos)<=16;
        if (close && a.guided) FairyFx.particles(l,ParticleTypes.ENCHANT,p.getX(),p.getY()+1,p.getZ(),4,.3,.3,.3,.1);
        boolean done=false;
        switch (a.kind) {
            case "together","place","view" -> {
                boolean ok=switch(a.kind) {
                    case "together" -> close && p.getDeltaMovement().horizontalDistanceSqr()<.01;
                    // Sneaking is how the player says "this is the moment", so walking past doesn't finish it.
                    case "place" -> FairyBond.inPlace(p,a.detail) && p.isShiftKeyDown();
                    default -> l.canSeeSky(pos) && l.getDayTime()%24000>=11500 && l.getDayTime()%24000<=13500;
                };
                if (ok && !FairyChatter.busy(p)) {
                    if (++a.progress==2 && actor instanceof FairyEntity f && f.canWork())
                        // after two quiet seconds she settles beside your head
                        f.play(t->p.getEyePosition().add(p.getLookAngle().cross(new Vec3(0,1,0)).scale(.43)).add(0,-.22,0),160);
                    // only "together" sets a goal; the others take five seconds
                    done=a.progress>=(a.goal==0?5:a.goal);
                    if (done && a.kind.equals("place")) FairyManager.updateFairy(p,a.fairy,x->x.withExtra("our_place",address(p)));
                }
            }
            case "gift","taste" -> {
                var friend=a.partner==null?null:FairyManager.entityOf(p,a.partner);
                boolean gift=a.kind.equals("gift");
                if (p.isShiftKeyDown() && !held.isEmpty() && (gift ? friend!=null && friend.distanceToSqr(p)<100
                        && FairyFavourite.key(held).equals(a.detail) : held.is(ingredient(a.detail)))) {
                    // Show the keepsake. The player never loses the original.
                    if (++a.progress>=3) {
                        if (friend!=null) PacketDistributor.sendToPlayer(p,new ChatterPayload(friend.getId(),text("thankGift"),120));
                        done=true;
                    }
                } else a.progress=0;
            }
            case "fear" -> {
                for (var mob:threats(p,q)) {
                    double distance=p.distanceToSqr(mob);
                    // Watch it from 8 blocks or more, then from closer, then see it get hurt, then see it hurt while close to you.
                    if (a.stage==0 && distance>=64 || a.stage==1 && distance<=64
                            || a.stage==2 && mob.hurtTime>0 || a.stage==3 && mob.getHealth()<mob.getMaxHealth() && distance<64) {
                        FairyManager.updateFairy(p,a.fairy,x->x.withTimer("fearSteps",a.stage+1));
                        done=true; break;
                    }
                }
            }
            case "improve","pantry","apprentice","surprise","race","neighbour" -> {
                var house=(FairyHouseBlockEntity)l.getBlockEntity(a.home);
                if (a.partner!=null && p.getData(FairyCompanion.FAIRY_DATA).profile(a.partner)==null) { finish(p,a,false); return; }
                if (!a.kind.equals("race") && pos.distSqr(a.home)>16*16) return;
                switch(a.kind) {
                    case "improve" -> { house.measureComfort(l); done=house.comfort()>a.stage; }
                    case "pantry" -> done=house.pantryWheat(l)>=8;
                    case "apprentice" -> done=FairyScan.any(l,pos.offset(-2,-1,-2),pos.offset(2,1,2),FairyHomeLife::isStation)
                            && p.isShiftKeyDown() && ++a.progress>=5;
                    case "surprise" -> done=held.is(FairyCompanion.FAIRY_PIE.get()) && p.isShiftKeyDown();
                    case "race" -> {
                        // Turning point reached: the way back is the second half.
                        if (a.stage==0 && close) {
                            a.stage=1;
                            FairyTrails.stop(p,a.at);
                            a.at=a.home;
                            FairyTrails.toBlock(p,a.at,0xFFE38A,1200);
                            p.displayClientMessage(text("turn"),true);
                        } else done=a.stage==1 && close;
                    }
                    case "neighbour" -> done=held.is(ItemTags.FLOWERS) && p.isShiftKeyDown();
                }
            }
            case "post","portrait","compass" -> done=LittleMysteries.tick(p,a,close);
            case "messenger" -> done=close && l.getEntity(a.guests.getFirst()) instanceof WildFairyEntity;
            case "lights" -> done=close;
            default -> done=close && p.isShiftKeyDown() && ++a.progress>=3;
        }
        if (done) finish(p,a,true);
    }

    /** Pays out a finished story. Called once, from Adventures.finish. Items are small keepsakes, so stories can't be farmed. */
    static void reward(ServerPlayer p,Adventure a) {
        var q=a.profile(p);
        var l=p.serverLevel();
        // The "shiny" thing can turn out to be a potato: always with a cheeky fairy, otherwise one time in four.
        boolean prank=a.kind.equals("shiny") && q!=null && (q.traitEnum()==FairyProfile.Trait.CHEEKY || p.getRandom().nextInt(4)==0);
        if (prank || Set.of("shiny","cache","bloom","dream","whispers").contains(a.kind)) {
            var s=new ItemStack(prank?Items.POTATO:a.kind.equals("bloom")?Items.PINK_PETALS:Items.AMETHYST_SHARD);
            s.set(DataComponents.CUSTOM_NAME,text(prank?"potato":"keepsake",a.name(p)));
            s.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE,true);
            if (!p.getInventory().add(s)) p.drop(s,false);
        }
        if (a.kind.equals("baby")) {
            ItemStack treat = new ItemStack(FairyCompanion.FAIRY_TREAT.get());
            if (!p.getInventory().add(treat)) p.drop(treat,false);
            FairyEvents.cheer(p,FairyEvents.JOY);
        }
        if (q!=null) {
            if (!a.kind.equals("baby")) FairyManager.updateFairy(p,a.fairy,x->x.withHappiness(Math.min(100,x.happiness()+8)));
            FairyXp.earn(p,a.fairy,EXPLORE.contains(a.kind)?FairyXp.Source.DISCOVERY:FairyXp.Source.JOB,4);
            FairyDiary.add(p,a.fairy,"adventure","#story.cubicdreams_fairy_companion.done."+LittleMysteries.ending(a));
            // whoever helped shares in the happiness and gets her own diary line
            UUID partner=a.partner!=null?a.partner:a.helper;
            if (partner!=null && !partner.equals(a.fairy) && p.getData(FairyCompanion.FAIRY_DATA).profile(partner)!=null) {
                FairyManager.updateFairy(p,partner,x->x.withHappiness(Math.min(100,x.happiness()+5)));
                FairyDiary.add(p,partner,"shared",a.name(p).getString());
                FairyTeam.share(p,a.fairy,partner);
            }
            // Sometimes she brings it up again 40 to 100 minutes later; see remember().
            if (p.getRandom().nextInt(100)<Config.STORY_FOLLOW.get()) {
                FairyManager.updateFairy(p,a.fairy,x->x.withExtra("remember_story",a.kind)
                        .withTimer("recall_story",now(p)+between(p,40,100)));
            }
        }
        FairyFx.particles(l,ParticleTypes.HEART,p.getX(),p.getY()+1.6,p.getZ(),4,.4,.25,.4,.02);
        p.displayClientMessage(text(prank?"prank":"done."+LittleMysteries.ending(a)),false);
        p.playNotifySound(FairyCompanion.SOUND_HAPPY.get(),net.minecraft.sounds.SoundSource.PLAYERS,.5f,1.2f);
    }

    /** A fairy looks back on an old story with one line of chatter. Once per story, because the note is erased afterwards. */
    static boolean remember(ServerPlayer p) {
        if (p.tickCount%1200>=20 || FairyChatter.busy(p) || !FairyChatter.chatty()) return false;
        for (var f:FairyTeam.nearby(p)) {
            var q=p.getData(FairyCompanion.FAIRY_DATA).profile(f.getProfileId());
            String kind=q.extra("remember_story");
            if (kind.isEmpty() || !q.ready("recall_story",now(p))) continue;
            PacketDistributor.sendToPlayer(p,new ChatterPayload(f.getId(),text("remember."+kind),140));
            FairyManager.updateFairy(p,q.id(),x->x.withExtra("remember_story","").withTimer("recall_story",0));
            delay(p,"nextCheck",1200);
            return true;
        }
        return false;
    }
}
