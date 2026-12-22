package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.Config;
import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.FairyProfile;
import cubicdreams.fairycompanion.data.FairyTree;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.UUID;

/** A companion gets help from others around her. Solo play has no penalty. */
public final class FairyTeam {
    private FairyTeam() {}
    /** Your fairies who can take part right now: out, within 16 blocks, not stopped, hiding or away, and at least 25 happy. */
    static List<FairyEntity> nearby(ServerPlayer p) {
        var data=p.getData(FairyCompanion.FAIRY_DATA);
        return FairyManager.all(p).stream().filter(f -> {
            var q=data.profile(f.getProfileId());
            return f.level()==p.level() && f.isAlive() && !f.isStopped() && f.distanceToSqr(p)<=16*16
                    && q!=null && !q.isAway() && q.happiness()>=25 && !FairyFocus.hiding(q);
        }).toList();
    }
    static int size(ServerPlayer p) { return nearby(p).size(); }
    /** Whether that fairy is her best friend or rival. */
    static boolean paired(FairyProfile q,UUID id) {
        return Config.PALS.get() && id!=null && (id.equals(FairyPals.friend(q)) || id.equals(FairyPals.rival(q)));
    }
    /** Once a minute: fairies near each other give each other sparkle. Friends and rivals count double, up to three shares. */
    public static void minute(ServerPlayer p) {
        if (!p.isAlive() || p.isSpectator() || Config.STORY_BOND.get()==0) return;
        var group=nearby(p);
        if (group.size()<2) return;
        for (var f: group) {
            var q=p.getData(FairyCompanion.FAIRY_DATA).profile(f.getProfileId());
            if (q.currentSparkle()>=q.maxSparkle() || !q.ready("team_light",AdventureClock.now(p))) continue;
            int n=0;
            for (var other: group) if (other!=f && other.distanceToSqr(f)<=16*16)
                n+=paired(q,other.getProfileId()) ? 2 : 1;
            if (n==0) continue;
            int amount=Math.min(n,3)*Config.STORY_BOND.get();
            FairyManager.updateFairy(p,q.id(),x->x.withSparkle(x.currentSparkle()+amount)
                    // each fairy also has her own saved timer, so she gets this at most once a minute whatever calls it
                    .withTimer("team_light",AdventureClock.now(p)+1200));
            p.serverLevel().sendParticles(p,ParticleTypes.END_ROD,false,f.getX(),f.getY(),f.getZ(),FairyFx.count(p,2),.12,.1,.12,.02);
        }
    }
    /** A fairy nearby who can heal an animal: she knows Dewdrop and has the 4 sparkle it costs. */
    static FairyProfile healer(ServerPlayer p) {
        var d=p.getData(FairyCompanion.FAIRY_DATA);
        for (var f:nearby(p)) {
            var q=d.profile(f.getProfileId());
            if (q.has(FairyTree.Ability.DEWDROP) && q.currentSparkle()>=4) return q;
        }
        return null;
    }
    /** Two fairies did something together: it counts for their friendship, and they draw a heart in the air. */
    static void share(ServerPlayer p, UUID a, UUID b) {
        if (a==null || b==null || a.equals(b)) return;
        var d=p.getData(FairyCompanion.FAIRY_DATA);
        if (d.profile(a)==null || d.profile(b)==null) return;
        if (Config.PALS.get()) {
            FairyPals.helped(p,a,b);
            FairyPals.helped(p,b,a);
        }
        var x=FairyManager.entityOf(p,a);
        var y=FairyManager.entityOf(p,b);
        if (x==null || y==null || !x.canWork() || !y.canWork() || FairyChatter.busy(p)) return;
        // Both half-circles complete a heart, briefly, on the player's side.
        Vec3 look=p.getLookAngle().multiply(1,0,1).normalize();
        Vec3 side=look.cross(new Vec3(0,1,0));
        Vec3 origin=p.getEyePosition().add(look.scale(2)).add(side.scale(.85));
        for (var f:List.of(x,y)) {
            double sign=f==x?1:-1;
            f.play(new FairyEntity.Routine() {
                public Vec3 at(int t) {
                    double u=Math.PI*t/42;
                    // The well-known heart curve. Each fairy flies one half, because sign mirrors it.
                    return origin.add(side.scale(sign*.55*Math.pow(Math.sin(u),3)))
                            .add(0,.04*(13*Math.cos(u)-5*Math.cos(2*u)-2*Math.cos(3*u)-Math.cos(4*u)),0);
                }
                public void tick(int t) {
                    if (t%3==0) p.serverLevel().sendParticles(p,ParticleTypes.END_ROD,false,f.getX(),f.getY(),f.getZ(),1,0,0,0,0);
                }
            },42);
        }
    }
}
