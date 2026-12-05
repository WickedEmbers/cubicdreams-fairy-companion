package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.Config;
import cubicdreams.fairycompanion.FairyCompanion;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import javax.annotation.Nullable;

/**
 * A wild fairy: a small glowing orb that drifts around flowery places at night (and in lush caves). It heals a hurt
 * player who comes close, once, and then flutters off; with a glass bottle you can catch it in a Fairy Jar.
 * It gives no block light (so many of them never touch the world) and it can't be hurt.
 */
public class WildFairyEntity extends PathfinderMob {
    private static final EntityDataAccessor<Integer> COLOR = SynchedEntityData.defineId(WildFairyEntity.class, EntityDataSerializers.INT);
    /** Soft pastel colours, picked at random when one appears. */
    public static final int[] PALETTE = {0xFFB3E6, 0xB3F0FF, 0xFFF2B3, 0xC9FFB3, 0xD9C2FF, 0xFFD1B3};

    @Nullable private BlockPos home;
    private int leaveIn = -1;
    private int wanderIn;

    public WildFairyEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        this.moveControl = new FlyingMoveControl(this, 20, true);
        this.setNoGravity(true);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 4.0).add(Attributes.FLYING_SPEED, 0.3).add(Attributes.MOVEMENT_SPEED, 0.15);
    }

    /** Spawn rule: open air, and either night time or underground (lush caves). Rare on purpose. */
    public static boolean canSpawn(EntityType<WildFairyEntity> type, ServerLevelAccessor level, MobSpawnType reason, BlockPos pos, RandomSource random) {
        if (reason != MobSpawnType.NATURAL && reason != MobSpawnType.CHUNK_GENERATION) return true;
        if (!Config.WILD_FAIRIES.get() || !level.getBlockState(pos).isAir()) return false;
        boolean underground = !level.canSeeSky(pos);
        boolean night = level instanceof ServerLevel sl ? sl.isNight() : level.getSkyDarken() >= 4;
        return (night || underground) && random.nextInt(3) == 0;
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        FlyingPathNavigation nav = new FlyingPathNavigation(this, level);
        nav.setCanFloat(true);
        return nav;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(COLOR, PALETTE[0]);
    }

    public int getColor() { return entityData.get(COLOR); }
    public void setColor(int c) { entityData.set(COLOR, c & 0xFFFFFF); }

    @Override
    public net.minecraft.world.entity.SpawnGroupData finalizeSpawn(ServerLevelAccessor level, net.minecraft.world.DifficultyInstance difficulty,
                                                                   MobSpawnType reason, @Nullable net.minecraft.world.entity.SpawnGroupData data) {
        setColor(PALETTE[random.nextInt(PALETTE.length)]);
        return super.finalizeSpawn(level, difficulty, reason, data);
    }

    @Override public boolean isInvulnerableTo(DamageSource source) { return !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY); }
    @Override public boolean isPushable() { return false; }
    @Override protected void doPush(net.minecraft.world.entity.Entity e) {}
    @Override public boolean causeFallDamage(float d, float m, DamageSource s) { return false; }
    @Override protected void checkFallDamage(double y, boolean onGround, net.minecraft.world.level.block.state.BlockState s, BlockPos p) {}
    @Override public boolean isFlapping() { return false; }
    @Override public boolean removeWhenFarAway(double distSqr) { return !isPersistenceRequired(); }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (home == null) home = blockPosition();
        if (leaveIn >= 0) { // flutter up and away, then vanish in a puff
            getMoveControl().setWantedPosition(getX() + 0.5, getY() + 3, getZ() + 0.5, 1.5);
            if (leaveIn-- == 0) { poof(); discard(); }
            return;
        }
        if (--wanderIn <= 0) {
            wanderIn = 40 + random.nextInt(80);
            for (int i = 0; i < 6; i++) {
                Vec3 t = Vec3.atCenterOf(home).add(random.nextGaussian() * 4, 0.5 + random.nextDouble() * 2.5, random.nextGaussian() * 4);
                if (level().noCollision(this, getBoundingBox().move(t.subtract(position())))) {
                    getMoveControl().setWantedPosition(t.x, t.y, t.z, 0.6);
                    break;
                }
            }
        }
        if (tickCount % 10 == 0 && Config.WILD_HEAL.get()) {
            Player p = level().getNearestPlayer(this, 1.6);
            if (p != null && !p.isSpectator() && p.getHealth() < p.getMaxHealth()) healAndLeave(p);
        }
        if (tickCount % 200 == 0 && random.nextInt(3) == 0)
            level().playSound(null, blockPosition(), FairyCompanion.SOUND_CHIME.get(), SoundSource.AMBIENT, 0.25F, 1.8F + random.nextFloat() * 0.3F);
    }

    /** A wild fairy heals once (4 hearts) and then flies away. */
    public void healAndLeave(Player p) {
        p.heal(8);
        if (level() instanceof ServerLevel sl) sl.sendParticles(ParticleTypes.HEART, p.getX(), p.getY() + 1.2, p.getZ(), 5, 0.4, 0.4, 0.4, 0);
        level().playSound(null, blockPosition(), FairyCompanion.SOUND_HEAL.get(), SoundSource.NEUTRAL, 0.8F, 1.5F);
        leaveIn = 40;
    }

    public boolean isLeaving() { return leaveIn >= 0; }

    private void poof() {
        if (!(level() instanceof ServerLevel sl)) return;
        int c = getColor();
        sl.sendParticles(new DustParticleOptions(new Vector3f(((c >> 16) & 255) / 255F, ((c >> 8) & 255) / 255F, (c & 255) / 255F), 1.0F),
                getX(), getY() + 0.15, getZ(), 12, 0.2, 0.2, 0.2, 0);
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (!held.is(Items.GLASS_BOTTLE) || isLeaving() || !Config.WILD_CATCHING.get()) return InteractionResult.PASS;
        if (!level().isClientSide) {
            ItemStack jar = new ItemStack(FairyCompanion.FAIRY_JAR.get());
            cubicdreams.fairycompanion.item.FairyJarItem.setColor(jar, getColor());
            if (!player.getAbilities().instabuild) held.shrink(1);
            if (!player.getInventory().add(jar)) player.drop(jar, false);
            level().playSound(null, blockPosition(), SoundEvents.BOTTLE_FILL, SoundSource.PLAYERS, 0.8F, 1.6F);
            discard();
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("Color", getColor());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("Color")) setColor(tag.getInt("Color"));
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide && tickCount % 4 == 0) {
            int c = getColor();
            level().addParticle(new DustParticleOptions(new Vector3f(((c >> 16) & 255) / 255F, ((c >> 8) & 255) / 255F, (c & 255) / 255F), 0.5F),
                    getX() + (random.nextDouble() - 0.5) * 0.25, getY() + 0.1, getZ() + (random.nextDouble() - 0.5) * 0.25, 0, -0.01, 0);
        }
    }
}
