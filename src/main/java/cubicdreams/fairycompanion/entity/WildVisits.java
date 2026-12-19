package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.Config;
import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.FairyTree;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import java.util.ArrayList;
import java.util.List;

import static cubicdreams.fairycompanion.entity.AdventureClock.*;
import static cubicdreams.fairycompanion.entity.Adventures.*;

/** Staged wildlife. Never select an existing pet, named mob or farm animal. */
public final class WildVisits {
    private WildVisits() {}
    static final String TAG="cubicdreams_fairy_companion_visitor";
    public static boolean guest(Entity e) { return e.getTags().contains(TAG); }

    static void register(IEventBus bus) {
        bus.addListener((EntityJoinLevelEvent e)-> {
            if (e.getLevel().isClientSide() || !e.loadedFromDisk() || !guest(e.getEntity())) return;
            for (var a:live.values()) if (a.dimension==e.getLevel().dimension() && a.guests.contains(e.getEntity().getUUID())) return;
            e.setCanceled(true);
        });
        bus.addListener(EventPriority.LOWEST,(PlayerInteractEvent.EntityInteract e)-> {
            if (guest(e.getTarget())) {
                e.setCancellationResult(InteractionResult.SUCCESS);
                e.setCanceled(true);
            }
        });
        bus.addListener((net.neoforged.neoforge.event.entity.living.LivingDropsEvent e)-> {
            if (guest(e.getEntity())) e.setCanceled(true);
        });
    }

    private static List<EntityType<? extends Animal>> species(ServerPlayer p) {
        var b=p.level().getBiome(p.blockPosition());
        if (b.is(BiomeTags.IS_BEACH)) return List.of(EntityType.TURTLE);
        if (b.is(BiomeTags.IS_JUNGLE)) return List.of(EntityType.PANDA,EntityType.OCELOT);
        if (b.is(BiomeTags.IS_MOUNTAIN)) return List.of(EntityType.GOAT,EntityType.RABBIT);
        if (b.is(Biomes.SNOWY_PLAINS) || b.is(Biomes.SNOWY_TAIGA)) return List.of(EntityType.RABBIT,EntityType.POLAR_BEAR);
        if (b.is(BiomeTags.IS_FOREST)) return List.of(EntityType.FOX,EntityType.RABBIT,EntityType.WOLF);
        if (b.is(BiomeTags.IS_SAVANNA)) return List.of(EntityType.HORSE,EntityType.ARMADILLO);
        return List.of(EntityType.COW,EntityType.SHEEP,EntityType.PIG,EntityType.CHICKEN,EntityType.HORSE);
    }

    static boolean offer(ServerPlayer p) {
        var l=p.serverLevel();
        if (l.dimension()!=Level.OVERWORLD || !l.canSeeSky(p.blockPosition().above())) return false;
        var choices=new ArrayList<>(List.of("baby","baby","hungry","injured","sticky"));
        if (l.isRainingAt(p.blockPosition())) choices.add("rain");
        if (Config.WILD_FAIRIES.get() && p.getRandom().nextInt(5)==0) choices.add("friends");
        choices.removeIf(k->!eligible(p,k));
        if (choices.isEmpty()) return false;
        var d=data(p);
        var pool=new ArrayList<>(species(p));
        pool.removeIf(type->d.getLong("animal."+BuiltInRegistries.ENTITY_TYPE.getKey(type))>now(p));
        if (pool.isEmpty()) return false;
        var type=pool.get(p.getRandom().nextInt(pool.size()));
        String returning=d.getString("visitor");
        for (var t:pool) if (BuiltInRegistries.ENTITY_TYPE.getKey(t).toString().equals(returning)) type=t;
        String kind=choices.get(p.getRandom().nextInt(choices.size()));
        var spot=FairyQuests.spot(l,p.blockPosition(),3,6,type,false);
        if (spot==null) return false;
        BlockPos family=kind.equals("baby") ? FairyQuests.spot(l,spot,FairyEvents.FAMILY_MIN,FairyEvents.FAMILY_MAX,type,false) : null;
        if (kind.equals("baby") && family==null) return false;
        return offerAt(p,kind,type,spot,family);
    }

    static boolean offerAt(ServerPlayer p,String kind,EntityType<? extends Animal> type,BlockPos spot,BlockPos family) {
        var l=p.serverLevel();
        if (!free(p) || !eligible(p,kind) || !l.isLoaded(spot)) return false;
        var baby=type.create(l);
        if (baby==null) return false;
        var f=FairyManager.get(p);
        var a=new Adventure(p, Adventure.Source.VISITOR,kind,baby,f==null?null:f.getProfileId());
        a.at=family;
        a.detail=BuiltInRegistries.ENTITY_TYPE.getKey(type).toString();
        baby.setAge(-24000);
        baby.setNoAi(true);
        if (data(p).getString("visitor").equals(a.detail)) {
            String nickname=data(p).getString("nickname");
            baby.setCustomName(nickname.isBlank()?text("familiar"):Component.literal(nickname));
        }
        if (!spawn(l,a,baby,spot)) return false;
        if (kind.equals("friends")) {
            var friend=FairyCompanion.WILD_FAIRY.get().create(l);
            if (friend==null || !spawn(l,a,friend,spot.above())) { cleanup(l,a); return false; }
            friend.setNoAi(true);
            friend.setNoGravity(true);
        }
        if (!invite(p,a)) { cleanup(l,a); return false; }
        if (baby.hasCustomName()) {
            p.displayClientMessage(text("back",baby.getDisplayName()),false);
            data(p).remove("visitor");
        }
        delay(p,"animal."+a.detail,Config.STORY_SPECIES.get()*MINUTE);
        baby.playAmbientSound();
        return true;
    }

    private static boolean spawn(ServerLevel l,Adventure a,Entity e,BlockPos pos) {
        if (!l.isLoaded(pos) || !l.getWorldBorder().isWithinBounds(pos)) return false;
        e.moveTo(pos.getX()+.5,pos.getY(),pos.getZ()+.5,0,0);
        if (!l.noCollision(e)) return false;
        e.addTag(TAG);
        e.setInvulnerable(true);
        if (!l.addFreshEntity(e)) return false;
        a.guests.add(e.getUUID());
        return true;
    }

    static boolean messenger(ServerPlayer p,Adventure a) {
        var w=FairyCompanion.WILD_FAIRY.get().create(p.serverLevel());
        if (w==null || !spawn(p.serverLevel(),a,w,a.at)) return false;
        w.setNoAi(true);
        w.setNoGravity(true);
        return true;
    }

    static boolean present(ServerPlayer p,Adventure a) {
        if (!(a.speaker(p) instanceof Animal animal) || !animal.isAlive()) return false;
        if (animal.getAge()>-100) animal.setAge(-24000);
        if (a.kind.equals("sticky")) FairyFx.particles(p.serverLevel(),ParticleTypes.WHITE_ASH,
                animal.getX(),animal.getY()+.3,animal.getZ(),8,.22,.1,.22,.012);
        return true;
    }

    static boolean start(ServerPlayer p,Adventure a) {
        var l=p.serverLevel();
        if (!(a.speaker(p) instanceof Animal animal)) return false;
        if (a.kind.equals("baby")) {
            if (a.at==null || !l.isLoaded(a.at)) return false;
            var parent=(Animal)animal.getType().create(l);
            if (parent==null) return false;
            parent.setNoAi(true);
            if (!spawn(l,a,parent,a.at)) return false;
            a.objective=text("family",FairyTrails.where(p,Vec3.atCenterOf(a.at)));
            a.guided=Config.STORY_TRAIL.get() || FairyTeam.nearby(p).stream().anyMatch(f->
                    p.getData(FairyCompanion.FAIRY_DATA).profile(f.getProfileId()).has(FairyTree.Ability.WAYFINDER));
            if (a.guided) FairyTrails.toBlock(p,a.at,0xFFE38A,Config.STORY_WILD_TIME.get()*1200);
        }
        a.expires=now(p)+Config.STORY_WILD_TIME.get()*MINUTE;
        return true;
    }

    static void interact(ServerPlayer p,Adventure a) {
        if (!(a.speaker(p) instanceof Animal v) || v.distanceToSqr(p)>36 || !a.accepted || a.stage>0) return;
        var held=p.getMainHandItem();
        if (held.is(Items.NAME_TAG) && held.has(DataComponents.CUSTOM_NAME)) {
            String name=held.getHoverName().getString();
            if (name.length()<=32) {
                data(p).putString("name."+a.detail,name);
                v.setCustomName(Component.literal(name));
                dirty(p);
            }
            return;
        }
        var potion=held.get(DataComponents.POTION_CONTENTS);
        boolean food=v.isFood(held) || held.is(FairyCompanion.FAIRY_TREAT.get());
        boolean success=false;
        switch(a.kind) {
            case "sticky" -> success=held.is(Items.SHEARS) || food;
            case "hungry" -> success=food;
            case "friends" -> success=food && p.isShiftKeyDown();
            case "injured" -> {
                if (a.progress>0) { p.displayClientMessage(text("nurse"),true); return; }
                if (potion!=null && (potion.is(Potions.HEALING) || potion.is(Potions.STRONG_HEALING))) {
                    if (!p.isCreative()) {
                        held.shrink(1);
                        if (!p.getInventory().add(new ItemStack(Items.GLASS_BOTTLE))) p.drop(new ItemStack(Items.GLASS_BOTTLE),false);
                    }
                    success=true;
                } else if (held.isEmpty()) {
                    var healer=FairyTeam.healer(p);
                    if (healer!=null) {
                        a.helper=healer.id();
                        FairyManager.updateFairy(p,a.helper,q->q.withSparkle(q.currentSparkle()-4));
                        p.displayClientMessage(text("healed",FairyPals.name(p,a.helper)),true);
                        success=true;
                    }
                } else if (food) { a.progress=1; p.displayClientMessage(text("nurse"),true); }
            }
        }
        if (food && (success || a.kind.equals("injured") && a.progress==1) && !p.isCreative()) held.shrink(1);
        if (success) rejoice(p,a,v);
        else if (a.progress==0) p.displayClientMessage(a.objective,true);
    }

    static void tick(ServerPlayer p,Adventure a) {
        var l=p.serverLevel();
        var v=(Animal)a.speaker(p);
        if (a.stage!=0) {
            if (++a.stage>=6) finish(p,a,true);
            return;
        }
        if (p.distanceToSqr(v)>64*64) { finish(p,a,false); return; }
        if (a.kind.equals("friends") && l.getEntity(a.guests.get(1)) instanceof WildFairyEntity w)
            w.moveTo(v.getX()+.8,v.getY()+1+.15*Math.sin(now(p)*.05),v.getZ());
        if (a.kind.equals("injured") && a.progress>0 && p.distanceToSqr(v)<25 && ++a.progress>=9) rejoice(p,a,v);
        if (a.kind.equals("baby") || a.kind.equals("rain")) {
            if (a.kind.equals("baby")) {
                var parent=l.getEntity(a.guests.get(1));
                if (!(parent instanceof Animal adult)) { finish(p,a,false); return; }
                if (v.distanceToSqr(parent)<FairyEvents.HOME_RANGE*FairyEvents.HOME_RANGE) { rejoice(p,a,v); return; }
                if ((now(p)-a.since)%120<20) adult.playAmbientSound();
                if (!a.guided) {
                    var dir=parent.position().subtract(p.position()).normalize();
                    for (int i=1;i<=3;i++) {
                        var at=p.position().add(dir.scale(i));
                        FairyFx.particles(l,p,ParticleTypes.END_ROD,false,at.x,at.y+.3,at.z,1,0,0,0,0);
                    }
                }
            } else if (!l.canSeeSky(v.blockPosition().above()) || !l.isRaining()) { rejoice(p,a,v); return; }
            // Use pathfinding for a short stretch, then freeze while the player catches up.
            double d=v.distanceToSqr(p);
            boolean follow=d>3 && d<24*24;
            v.setNoAi(!follow);
            if (follow) v.getNavigation().moveTo(p, v.isFood(p.getMainHandItem())?1.35:1.1);
        }
    }
    private static void rejoice(ServerPlayer p,Adventure a,Animal v) {
        a.stage=1;
        v.setNoAi(true);
        FairyFx.particles(p.serverLevel(),ParticleTypes.HEART,v.getX(),v.getY()+.7,v.getZ(),6,.22,.1,.22,.03);
        if (p.getRandom().nextInt(100)<Config.STORY_RETURN.get()) {
            var d=data(p);
            d.putString("visitor",a.detail);
            d.putString("nickname",d.getString("name."+a.detail));
            dirty(p);
        }
    }
    static void cleanup(ServerLevel level,Adventure a) {
        for (var id:a.guests) {
            var e=level.getEntity(id);
            if (e!=null && guest(e)) e.discard();
        }
    }
}
