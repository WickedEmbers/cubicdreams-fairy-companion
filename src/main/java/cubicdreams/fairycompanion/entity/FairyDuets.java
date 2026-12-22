package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.Config;
import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.FairyProfile;
import cubicdreams.fairycompanion.data.FairyTree.Ability;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;

import java.util.List;
import java.util.UUID;

/** Team moves ride existing events. One saved two-minute cooldown covers both roles. */
final class FairyDuets {
    private FairyDuets() {}
    // Saved on both fairies, so sending one away and calling her back doesn't reset it.
    static final String TIMER = "duet";
    /** Two fairies who can do a move together now. The lead has the main skill, the partner the supporting one. */
    record Pair(FairyProfile lead, FairyProfile partner, boolean rivals) {}

    private static boolean enabled(ServerPlayer p) {
        return Config.DUETS.get() && Config.PALS.get() && Config.STORY_BOND.get()>0
                && p.isAlive() && !p.isSpectator();
    }

    /**
     * Looks for a pair near the player: both skills learned, neither exhausted nor waiting, within 16 blocks of each other,
     * and friends or rivals on both sides. With lead null, any fairy may lead.
 */
    static Pair find(ServerPlayer p, UUID lead, Ability skill, Ability support) {
        if (!enabled(p)) return null;
        var data = p.getData(FairyCompanion.FAIRY_DATA);
        long now = AdventureClock.now(p);
        var group = FairyTeam.nearby(p);
        if (group.size()<2) return null;
        for (var f : group) {
            var a = data.profile(f.getProfileId());
            if (lead != null && !lead.equals(a.id())) continue;
            if (FairySpells.exhausted(a,now) || !a.ready(TIMER,now) || !a.has(skill)) continue;
            for (var g : group) {
                if (f == g || f.distanceToSqr(g)>256) continue;
                var b = data.profile(g.getProfileId());
                if (FairySpells.exhausted(b,now) || !b.ready(TIMER,now) || !b.has(support)) continue;
                boolean rival = b.id().equals(FairyPals.rival(a)) && a.id().equals(FairyPals.rival(b));
                if (rival || b.id().equals(FairyPals.friend(a)) && a.id().equals(FairyPals.friend(b)))
                    return new Pair(a,b,rival);
            }
        }
        return null;
    }

    /** Starts the shared cooldown (2400 ticks, two minutes) and shows it. The first time for each move goes in both diaries. */
    static void celebrate(ServerPlayer p, Pair pair, String move) {
        long until = AdventureClock.now(p)+2400;
        for (var q : List.of(pair.lead,pair.partner)) {
            var other = q == pair.lead ? pair.partner : pair.lead;
            String key = "duet_"+move;
            FairyManager.updateFairy(p,q.id(),x -> x.withTimer(TIMER,until).withExtra(key,"1"));
            if (q.extra(key).isEmpty())
                FairyDiary.add(p,q.id(),key,FairyManager.displayName(other.name()).getString());
            var f = FairyManager.entityOf(p,q.id());
            if (f != null) p.serverLevel().sendParticles(p,pair.rivals ? ParticleTypes.CRIT : ParticleTypes.HEART,
                    false,f.getX(),f.getY()+.3,f.getZ(),FairyFx.count(p,3),.13,.1,.13,.02);
        }
    }

    /** Called once a second. Lava: fire resistance for six seconds. Below 35% health: regeneration, and a heart for pets close by. */
    static void rescue(ServerPlayer p) {
        if (!enabled(p) || p.isCreative()) return;
        if (p.isInLava() && !p.hasEffect(MobEffects.FIRE_RESISTANCE)) {
            var pair = find(p,null,Ability.LAVA,Ability.WARD);
            if (pair != null && p.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE,120))) {
                p.clearFire();
                celebrate(p,pair,"embers");
                return;
            }
        }
        if (!Config.HEAL.get() || p.getHealth()>p.getMaxHealth()*.35F || p.hasEffect(MobEffects.REGENERATION)) return;
        var pair = find(p,null,Ability.DEWDROP,Ability.HEARTSONG);
        if (pair == null || !p.addEffect(new MobEffectInstance(MobEffects.REGENERATION,120))) return;
        for (var pet : p.serverLevel().getEntitiesOfClass(TamableAnimal.class,p.getBoundingBox().inflate(6),
                e -> e.isAlive() && e.isOwnedBy(p) && e.distanceToSqr(p)<=36 && e.getHealth()<e.getMaxHealth()))
            pet.heal(2);
        celebrate(p,pair,"haven");
    }

    /** Called after a poke in a fight. Protects a hurt player first, otherwise slows the monster down. */
    static void flank(ServerPlayer p, FairyEntity f, Mob target) {
        if (!target.isAlive() || !enabled(p)) return;
        if (p.getHealth()<p.getMaxHealth() && !p.hasEffect(MobEffects.DAMAGE_RESISTANCE)) {
            var pair = find(p,f.getProfileId(),Ability.PESTER,Ability.WARD);
            if (pair != null && p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE,80))) {
                celebrate(p,pair,"guard");
                return;
            }
        }
        if (target.hasEffect(MobEffects.MOVEMENT_SLOWDOWN)) return;
        var pair = find(p,f.getProfileId(),Ability.PESTER,Ability.MEDDLE);
        // rivals slow it more, but for half as long
        if (pair != null && target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,
                pair.rivals ? 40 : 80,pair.rivals ? 1 : 0),p)) {
            FairyFx.particles(p.serverLevel(),ParticleTypes.SWEEP_ATTACK,target.getX(),target.getY(.6),target.getZ(),2,.25,.2,.25,0);
            celebrate(p,pair,"pincer");
        }
    }
}
