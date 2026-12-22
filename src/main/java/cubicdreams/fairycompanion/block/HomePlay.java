package cubicdreams.fairycompanion.block;

import cubicdreams.fairycompanion.Config;
import cubicdreams.fairycompanion.entity.FairyPals;
import cubicdreams.fairycompanion.entity.WildFairyEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.UUID;

/** A seven-second scene using only the home's existing residents. No saved actors or items. */
final class HomePlay {
    // FIREFLY is for one fairy, CHASE for a pair, SPAR for rivals and sometimes friends. LULLABY needs a sitting pet.
    enum Scene { FIREFLY, CHASE, SPAR, LULLABY, GARDEN }
    private HomePlay() {}

    /** Picks the scene. turn counts the minutes, so scenes take turns without anything being saved. */
    static Scene choose(boolean pair, boolean rivals, boolean night, boolean pet, long turn) {
        if (pet && (night || turn%3==0)) return Scene.LULLABY;
        if (turn%3==1) return Scene.GARDEN;
        if (pair) return rivals || turn%3==2 ? Scene.SPAR : Scene.CHASE;
        return Scene.FIREFLY;
    }

    /** Where a fairy should be. beat is the second within the scene (0 to 6), index says which of the two she is. */
    static Vec3 point(Scene scene, Vec3 c, int beat, int index) {
        double a=beat*Math.PI/3 + index*Math.PI;
        return switch (scene) {
            case LULLABY -> c.add(index==0 ? -.55 : .55,.42+.09*Math.cos(a),0);
            case GARDEN -> c.add(1.55*Math.cos(a),.35+.5*(beat%2),1.55*Math.sin(a));
            case SPAR -> c.add((index==0 ? 1 : -1)*(beat%2==0 ? 1.7 : .42),1.25+.2*Math.sin(a),0);
            case CHASE -> c.add(1.8*Math.sin(a),1.3+.35*Math.cos(a),1.25*Math.sin(2*a));
            case FIREFLY -> c.add(1.45*Math.cos(a),1.45+.65*Math.sin(2*a),1.45*Math.sin(a));
        };
    }

    /** One second of the scene. Works everything out from beat and turn again, so nothing has to be stored between calls. */
    static Scene perform(FairyHouseBlockEntity home, ServerLevel level, List<WildFairyEntity> actors,
                         ServerPlayer owner, int beat, long turn) {
        if (actors.isEmpty()) return null;
        Vec3 center=Vec3.atCenterOf(home.getBlockPos());
        var first=actors.get(Math.floorMod(turn,actors.size()));
        var q=home.profileOf(level,first);
        if (q==null) return null;
        WildFairyEntity second=null;
        boolean rivals=false;
        for (var other:actors) {
            if (other==first) continue;
            var b=home.profileOf(level,other);
            if (b==null) continue;
            // Anyone will do, but her best friend or rival is better.
            if (second==null) second=other;
            if (!Config.PALS.get()) continue;
            if (b.id().equals(FairyPals.rival(q)) || b.id().equals(FairyPals.friend(q))) {
                second=other;
                rivals=b.id().equals(FairyPals.rival(q));
                break;
            }
        }
        UUID favourite=knownPet(q.extra("pet_id"));
        // Only sitting pets, close to the house: they stay where they are. Her favourite goes first.
        var pets=level.getEntitiesOfClass(TamableAnimal.class,new AABB(home.getBlockPos()).inflate(3),
                e -> e.isAlive() && e.isOwnedBy(owner) && e.isInSittingPose());
        var pet=pets.stream().filter(e -> e.getUUID().equals(favourite)).findFirst()
                .orElse(pets.isEmpty() ? null : pets.get(0));
        Scene scene=choose(second!=null,rivals,level.isNight(),pet!=null,turn);
        Vec3 stage=scene==Scene.LULLABY ? pet.position().add(0,pet.getBbHeight(),0) : center;
        for (int i=0;i<(second==null ? 1 : 2);i++) {
            var fairy=i==0 ? first : second;
            Vec3 target=point(scene,stage,beat,i);
            var box=fairy.getBoundingBox().move(target.subtract(fairy.position()));
            // Skip this move if she would end up in a wall, in water or in a chunk that isn't loaded.
            if (!level.hasChunkAt(BlockPos.containing(target)) || !level.noCollision(fairy,box)
                    || !level.getFluidState(BlockPos.containing(target)).isEmpty()) continue;
            fairy.dartTo(target);
            var fx=switch (scene) {
                case LULLABY -> ParticleTypes.NOTE;
                case SPAR -> ParticleTypes.CRIT;
                case GARDEN -> ParticleTypes.CHERRY_LEAVES;
                case CHASE -> ParticleTypes.HAPPY_VILLAGER;
                case FIREFLY -> ParticleTypes.END_ROD;
            };
            cubicdreams.fairycompanion.entity.FairyFx.particles(level,fx,target.x,target.y,target.z,scene==Scene.LULLABY ? 1 : 3,.1,.1,.1,.015);
        }
        return scene;
    }

    /** Reads a saved id, or null if there is none or it is damaged. */
    private static UUID knownPet(String id) {
        try { return id.isEmpty() ? null : UUID.fromString(id); }
        catch (IllegalArgumentException ex) { return null; }
    }
}
