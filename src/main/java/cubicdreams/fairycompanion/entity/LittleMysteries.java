package cubicdreams.fairycompanion.entity;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.phys.Vec3;

import static cubicdreams.fairycompanion.entity.Adventures.text;

/** No persistent entities, world edits or hand-in. All evidence is private to the player. */
final class LittleMysteries {
    private LittleMysteries() {}

    /** Whether the mystery can start here. Called from Storybook.prepare, so it must not change anything in the world. */
    static boolean setup(ServerPlayer p, Adventure a) {
        return switch (a.kind) {
            case "post" -> {
                a.origin=p.blockPosition();
                a.at=FairyQuests.spot(p.serverLevel(),a.origin,12,24,EntityType.PLAYER,false);
                yield a.at!=null;
            }
            case "portrait" -> !p.serverLevel().getEntitiesOfClass(Animal.class,p.getBoundingBox().inflate(12),
                    e -> e.isAlive() && !e.isInvisibleTo(p) && p.hasLineOfSight(e)).isEmpty();
            case "compass" -> p.level().canSeeSky(p.blockPosition());
            default -> false;
        };
    }

    /**
     * Once a second. Returns true when it is solved. detail then holds the ending the player chose.
     * post: go to the letter, sneak with a flower or an empty hand, go back. compass: look up, down, then to the horizon.
     * portrait: sneak and look at one animal for three seconds.
 */
    static boolean tick(ServerPlayer p, Adventure a, boolean close) {
        if (!Adventures.safe(p)) return false;
        switch (a.kind) {
            case "post" -> {
                if (!close) return false;
                if (a.stage==0) {
                    a.stage=1;
                    clue(p,a,"letter");
                } else if (a.stage==1) {
                    if (!p.isShiftKeyDown()) return false;
                    var hand=p.getMainHandItem();
                    if (!hand.isEmpty() && !hand.is(ItemTags.FLOWERS)) return false;
                    a.detail=hand.isEmpty() ? "pocket" : "garden";
                    a.stage=2;
                    FairyTrails.stop(p,a.at);
                    a.at=a.origin;
                    FairyTrails.toBlock(p,a.at,0xFFE995,(int)(a.expires-AdventureClock.now(p)));
                    clue(p,a,"return");
                } else return true;
            }
            case "compass" -> {
                if (!p.level().canSeeSky(p.blockPosition())) return false;
                double y=p.getLookAngle().y;
                // y of the view direction: 1 is straight up, -1 straight down, 0 level
                if (a.stage==0 && y>.85) {
                    a.stage=1;
                    clue(p,a,"boots");
                } else if (a.stage==1 && y<-.85) {
                    a.stage=2;
                    clue(p,a,"horizon");
                } else if (a.stage==2 && Math.abs(y)<.25) {
                    a.detail=p.getDirection().getName();
                    return true;
                }
            }
            case "portrait" -> {
                // The animal the player looks at: follow the line of sight for 9 blocks and take the first box it hits.
                Animal subject=null;
                if (p.isShiftKeyDown()) {
                    Vec3 eye=p.getEyePosition(), end=eye.add(p.getLookAngle().scale(9));
                    double best=Double.MAX_VALUE;
                    for (var mob:p.serverLevel().getEntitiesOfClass(Animal.class,p.getBoundingBox().inflate(10),
                            e -> e.isAlive() && !e.isInvisibleTo(p) && p.hasLineOfSight(e))) {
                        var hit=mob.getBoundingBox().inflate(.15).clip(eye,end);
                        if (hit.isEmpty() || hit.get().distanceToSqr(eye)>=best) continue;
                        subject=mob;
                        best=hit.get().distanceToSqr(eye);
                    }
                }
                if (subject==null) { a.progress=0; return false; }
                // looking at another animal starts the count again
                if (!subject.getUUID().equals(a.subject)) { a.subject=subject.getUUID(); a.progress=0; }
                p.serverLevel().sendParticles(p,ParticleTypes.HAPPY_VILLAGER,false,subject.getX(),
                        subject.getY()+subject.getBbHeight(),subject.getZ(),FairyFx.count(p,2),.2,.1,.2,0);
                if (++a.progress>=3) {
                    a.detail=subject.isBaby() ? "small" : "big";
                    return true;
                }
            }
        }
        return false;
    }

    /** Tells the player the next step. It also becomes the objective, so the talk key (;) repeats it. */
    static void clue(ServerPlayer p,Adventure a,String key) {
        a.objective=text("clue."+key);
        p.displayClientMessage(a.objective,false);
        p.serverLevel().sendParticles(p,ParticleTypes.END_ROD,false,p.getX(),p.getY()+1.2,p.getZ(),FairyFx.count(p,6),.3,.3,.3,.02);
    }

    /** The text key of the ending. Mysteries have several ("post.garden"); every other kind has one. */
    static String ending(Adventure a) {
        return switch(a.kind) {
            case "post","compass","portrait" -> a.kind+"."+a.detail;
            default -> a.kind;
        };
    }
}
