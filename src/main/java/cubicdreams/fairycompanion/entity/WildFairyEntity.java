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
 * A wild fairy: a small glowing orb that drifts about at night or underground in most overworld biomes (more often in
 * flowery ones), tinted by its biome. It heals a hurt player who comes close, once, and then flutters off; with a glass
 * bottle you can catch it in a Fairy Jar. Released from a jar it stays and makes one to five wishes (Config), shown in a
 * thought bubble: things that grow nearby, and a treat last. Grant them all and it becomes your companion. You can bottle
 * it again mid-taming and it keeps its progress; out of the jar it gives you wild.tamingMinutes in total, then flies off.
 * It gives no block light and it can't be hurt.
 */
public class WildFairyEntity extends PathfinderMob {
    private static final EntityDataAccessor<Integer> COLOR = SynchedEntityData.defineId(WildFairyEntity.class, EntityDataSerializers.INT);
    /** The flower it wishes for (empty: no wish showing). */
    private static final EntityDataAccessor<ItemStack> WISH = SynchedEntityData.defineId(WildFairyEntity.class, EntityDataSerializers.ITEM_STACK);
    public static final net.minecraft.tags.TagKey<net.minecraft.world.item.Item> WISH_FLOWERS =
            net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM, FairyCompanion.id("wish_flowers"));
    public static final net.minecraft.tags.TagKey<net.minecraft.world.item.Item> WISH_TREATS =
            net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM, FairyCompanion.id("wish_treats"));

    /** Who released it (only they can befriend it), how many wishes it makes and how many they've granted. */
    @Nullable private java.util.UUID friend;
    private int granted, wishes = 1;
    /** Ticks spent out of the jar while being tamed (the jar doesn't count). */
    private int outTicks;
    /** What it has wished for so far in this taming, so no wish repeats. */
    private final java.util.List<net.minecraft.world.item.Item> asked = new java.util.ArrayList<>();
    /** Soft pastel colours, picked at random when one appears. */
    public static final int[] PALETTE = {0xFFB3E6, 0xB3F0FF, 0xFFF2B3, 0xC9FFB3, 0xD9C2FF, 0xFFD1B3};

    @Nullable private BlockPos home;

    /**
     * What this fairy is: a free WILD one; a CIRCLE one living at a heart stone (saved, never despawns); or a
     * stand-in shown at your fairy HOUSE or guarding your GRAVE (never saved: the real fairies stay stored on the player).
 */
    public enum Role { WILD, CIRCLE, HOUSE, GRAVE }
    private Role role = Role.WILD;
    @Nullable private java.util.UUID owner;

    public Role getRole() { return role; }
    @Nullable public BlockPos getHome() { return home; }
    @Nullable public java.util.UUID getOwnerId() { return owner; }
    public boolean isFree() { return role == Role.WILD || role == Role.CIRCLE; }

    /** Makes this fairy a circle resident, a house stand-in or a grave guard around {@code at}. */
    public void setRole(Role r, BlockPos at, @Nullable java.util.UUID ownerId) {
        role = r;
        home = at.immutable();
        owner = ownerId;
        if (r == Role.CIRCLE) setPersistenceRequired();
        wanderIn = 0;
    }

    private double roam() { return switch (role) { case WILD -> 24; case CIRCLE -> 8; case HOUSE -> 8; case GRAVE -> 2.5; }; }

    @Override public boolean shouldBeSaved() { return isFree() && super.shouldBeSaved(); }
    private int leaveIn = -1;
    private int wanderIn;

    public WildFairyEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        this.moveControl = new FlyingMoveControl(this, 20, true);
        this.setNoGravity(true);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 4.0).add(Attributes.FLYING_SPEED, 0.15).add(Attributes.MOVEMENT_SPEED, 0.15);
    }

    /** Spawn rule: open air, and either night time or underground (lush caves). Rare on purpose. */
    public static boolean canSpawn(EntityType<WildFairyEntity> type, ServerLevelAccessor level, MobSpawnType reason, BlockPos pos, RandomSource random) {
        if (reason != MobSpawnType.NATURAL && reason != MobSpawnType.CHUNK_GENERATION) return true;
        if (!Config.WILD_FAIRIES.get() || !level.getBlockState(pos).isAir()) return false;
        boolean underground = !level.canSeeSky(pos);
        boolean night = level instanceof ServerLevel sl ? sl.isNight() : level.getSkyDarken() >= 4;
        double chance = Config.WILD_SPAWN_CHANCE.get() * (fullMoonNight(level) ? Config.WILD_FULL_MOON.get() : 1.0);
        return (night || underground) && random.nextDouble() < chance;
    }

    /** A full moon and night in the Overworld (moon phase 0): wild fairies are out in force. */
    public static boolean fullMoonNight(net.minecraft.world.level.LevelAccessor level) {
        if (!(level instanceof ServerLevelAccessor a)) return false;
        ServerLevel l = a.getLevel();
        return l.dimension() == Level.OVERWORLD && l.isNight() && l.getMoonPhase() == 0;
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
        builder.define(WISH, ItemStack.EMPTY);
    }

    public int getColor() { return entityData.get(COLOR); }
    public ItemStack getWish() { return entityData.get(WISH); }
    public int getGranted() { return granted; }
    public int getWishes() { return wishes; }
    public int getOutTicks() { return outTicks; }
    @Nullable public java.util.UUID getFriend() { return friend; }

    /** Released from a jar by this player: it stays, and wishes for things that grow nearby. */
    public void befriendBy(Player p) {
        friend = p.getUUID();
        granted = 0;
        outTicks = 0;
        asked.clear();
        int lo = Config.WILD_WISHES_MIN.get(), hi = Math.max(lo, Config.WILD_WISHES_MAX.get());
        wishes = lo + random.nextInt(hi - lo + 1);
        setPersistenceRequired();
        entityData.set(WISH, ItemStack.EMPTY);
        nextWish();
    }

    /** The next wish: something that grows nearby ({@link FairyWishes}), and a treat for the last one or when nothing does. */
    private void nextWish() {
        if (!(level() instanceof ServerLevel sl)) return;
        if (!getWish().isEmpty() && !asked.contains(getWish().getItem())) asked.add(getWish().getItem());
        boolean last = granted >= wishes - 1;
        ItemStack w = last ? ItemStack.EMPTY : FairyWishes.pick(sl, blockPosition(), asked, random);
        entityData.set(WISH, w.isEmpty() ? FairyWishes.treat(asked, random) : w);
    }

    /** Bottling a fairy mid-taming: what the jar keeps, so releasing it again carries on (empty when not being tamed). */
    public CompoundTag tamingData() {
        CompoundTag t = new CompoundTag();
        if (friend == null) return t;
        t.putUUID("Friend", friend);
        t.putInt("Granted", granted);
        t.putInt("Wishes", wishes);
        t.putInt("OutTicks", outTicks);
        if (!getWish().isEmpty()) t.put("Wish", getWish().save(registryAccess()));
        var list = new net.minecraft.nbt.ListTag();
        for (var i : asked) list.add(net.minecraft.nbt.StringTag.valueOf(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(i).toString()));
        t.put("Asked", list);
        return t;
    }

    /** Released again by the same player: carry on where the taming left off. False when there's nothing to carry on. */
    public boolean resumeTaming(Player p, CompoundTag t) {
        if (!t.hasUUID("Friend") || !t.getUUID("Friend").equals(p.getUUID())) return false;
        friend = p.getUUID();
        loadTaming(t);
        setPersistenceRequired();
        return true;
    }

    private void loadTaming(CompoundTag t) {
        granted = t.getInt("Granted");
        wishes = Math.max(1, t.contains("Wishes") ? t.getInt("Wishes") : 5); // fairies tamed before 0.23 made five wishes
        outTicks = t.getInt("OutTicks");
        asked.clear();
        for (var e : t.getList("Asked", net.minecraft.nbt.Tag.TAG_STRING)) {
            var id = net.minecraft.resources.ResourceLocation.tryParse(e.getAsString());
            if (id != null) net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(id).ifPresent(asked::add);
        }
        ItemStack w = t.contains("Wish") ? ItemStack.parseOptional(registryAccess(), t.getCompound("Wish")) : ItemStack.EMPTY;
        if (w.isEmpty()) nextWish(); else entityData.set(WISH, w);
    }

    /** Taming time while out: a warning a minute before the end, then it gives up and flies off wild. */
    private void tickTaming(ServerLevel sl) {
        int limit = Config.WILD_TAMING_MINUTES.get() * 1200;
        if (limit <= 0) return;
        outTicks++;
        Player f = sl.getPlayerByUUID(friend);
        if (outTicks == limit - 1200 && f != null)
            f.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.cubicdreams_fairy_companion.wish_hurry", getWish().getHoverName()), false);
        if (outTicks < limit) return;
        if (f != null) f.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.cubicdreams_fairy_companion.wish_gave_up"), false);
        level().playSound(null, blockPosition(), FairyCompanion.SOUND_SAD.get(), SoundSource.NEUTRAL, 0.6F, 1.4F);
        friend = null;
        entityData.set(WISH, ItemStack.EMPTY);
        setPersistenceRequired();
        leaveIn = 40;
    }

    /** Biome colours: green jungles, icy snow, aqua water, sandy deserts, mossy swamps, pink flowers, lavender peaks. */
    private int biomeColor(ServerLevelAccessor level, BlockPos pos) {
        var b = level.getBiome(pos);
        if (b.is(net.minecraft.tags.BiomeTags.IS_JUNGLE)) return 0x9CFF8A;
        if (b.is(net.neoforged.neoforge.common.Tags.Biomes.IS_SNOWY)) return 0xCFF3FF;
        if (b.is(net.minecraft.tags.BiomeTags.IS_OCEAN) || b.is(net.minecraft.tags.BiomeTags.IS_BEACH) || b.is(net.minecraft.tags.BiomeTags.IS_RIVER)) return 0x8AF0E6;
        if (b.is(net.neoforged.neoforge.common.Tags.Biomes.IS_DESERT) || b.is(net.minecraft.tags.BiomeTags.IS_BADLANDS) || b.is(net.minecraft.tags.BiomeTags.IS_SAVANNA)) return 0xFFD38A;
        if (b.is(net.neoforged.neoforge.common.Tags.Biomes.IS_SWAMP)) return 0xB8E68A;
        if (b.is(net.minecraft.world.level.biome.Biomes.LUSH_CAVES)) return 0xC9FFB3;
        if (b.is(net.minecraft.world.level.biome.Biomes.CHERRY_GROVE) || b.is(net.minecraft.world.level.biome.Biomes.FLOWER_FOREST)
                || b.is(net.minecraft.world.level.biome.Biomes.MEADOW) || b.is(net.minecraft.world.level.biome.Biomes.SUNFLOWER_PLAINS)) return 0xFFB3E6;
        if (b.is(net.minecraft.tags.BiomeTags.IS_TAIGA)) return 0xB3FFD9;
        if (b.is(net.minecraft.tags.BiomeTags.IS_MOUNTAIN)) return 0xD9C2FF;
        return PALETTE[random.nextInt(PALETTE.length)];
    }
    public void setColor(int c) { entityData.set(COLOR, c & 0xFFFFFF); }

    @Override
    public net.minecraft.world.entity.SpawnGroupData finalizeSpawn(ServerLevelAccessor level, net.minecraft.world.DifficultyInstance difficulty,
                                                                   MobSpawnType reason, @Nullable net.minecraft.world.entity.SpawnGroupData data) {
        setColor(biomeColor(level, blockPosition()));
        if ((reason == MobSpawnType.NATURAL || reason == MobSpawnType.CHUNK_GENERATION) && !SPAWNING_GROUP.get()) spawnGroup(level);
        return super.finalizeSpawn(level, difficulty, reason, data);
    }

    /** Per thread: chunk generation spawns on worker threads. */
    private static final ThreadLocal<Boolean> SPAWNING_GROUP = ThreadLocal.withInitial(() -> false);

    /**
     * Fairies are communal: a natural spawn brings friends along (wild.groupMin to groupMax, now and then one alone).
     * The biome modifiers spawn one at a time, so the whole group comes from here and the spawn chance is rolled once per group.
 */
    private void spawnGroup(ServerLevelAccessor level) {
        RandomSource r = getRandom();
        int min = Config.WILD_GROUP_MIN.get(), max = Math.max(min, Config.WILD_GROUP_MAX.get());
        int n = r.nextDouble() < Config.WILD_ALONE_CHANCE.get() ? 1 : min + r.nextInt(max - min + 1);
        SPAWNING_GROUP.set(true);
        try {
            for (int i = 1; i < n; i++) {
                BlockPos at = BlockPos.containing(getX() + r.nextInt(7) - 3, getY() + r.nextInt(3) - 1, getZ() + r.nextInt(7) - 3);
                if (!level.getBlockState(at).isAir() || !level.getBlockState(at.above()).isAir()) continue;
                WildFairyEntity w = cubicdreams.fairycompanion.FairyCompanion.WILD_FAIRY.get().create(level.getLevel());
                if (w == null) continue;
                w.moveTo(at.getX() + 0.5, at.getY() + 0.3, at.getZ() + 0.5, r.nextFloat() * 360F, 0);
                w.finalizeSpawn(level, level.getCurrentDifficultyAt(at), MobSpawnType.NATURAL, null);
                level.addFreshEntityWithPassengers(w);
            }
        } finally { SPAWNING_GROUP.set(false); }
    }

    @Override public boolean isInvulnerableTo(DamageSource source) { return !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY); }
    @Override public boolean isPushable() { return false; }
    @Override protected void doPush(net.minecraft.world.entity.Entity e) {}
    @Override public boolean causeFallDamage(float d, float m, DamageSource s) { return false; }
    @Override protected void checkFallDamage(double y, boolean onGround, net.minecraft.world.level.block.state.BlockState s, BlockPos p) {}
    @Override public boolean isFlapping() { return false; }
    @Override public boolean removeWhenFarAway(double distSqr) { return role == Role.WILD && !isPersistenceRequired(); }

    /**
     * Flies like the companion: the vanilla air movement of a mob without wings is tiny (0.02 a tick), which kept wild fairies
     * all but still. Speed comes from the move control (flying speed attribute), with a little air drag.
 */
    @Override
    public void travel(Vec3 input) {
        if (isControlledByLocalInstance()) {
            moveRelative(getSpeed(), input);
            move(net.minecraft.world.entity.MoverType.SELF, getDeltaMovement());
            setDeltaMovement(getDeltaMovement().scale(0.85));
        }
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (home == null) home = blockPosition();
        if (leaveIn >= 0) { // flutter up and away, then vanish in a puff
            getMoveControl().setWantedPosition(getX() + 0.5, getY() + 3, getZ() + 0.5, 1.5); // asked again every tick
            if (leaveIn-- == 0) { poof(); discard(); }
            return;
        }
        if (playLeft > 0 && playCentre != null) { // a playdate: dancing in the ring
            int t = playTicks - playLeft--;
            Vec3 d = FairyPersonality.dance(playCentre, playPhase, t);
            getMoveControl().setWantedPosition(d.x, d.y, d.z, 1.6);
            if (t % 50 == 25 && level() instanceof ServerLevel sl) { sl.sendParticles(net.minecraft.core.particles.ParticleTypes.HEART, getX(), getY() + 0.3, getZ(), 1, 0.1, 0.1, 0.1, 0); playSound(FairyCompanion.SOUND_GIGGLE.get(), 0.35F, 1.5F + random.nextFloat() * 0.4F); }
            if (playLeft == 0) { playCentre = null; goal = null; }
            return;
        }
        if (followLeft > 0 && followFairy != null) { // tags along after her new friend for a while
            followLeft--;
            if (!followFairy.isAlive() || followFairy.distanceToSqr(this) > 32 * 32) followLeft = 0;
            else if (tickCount % 10 == 0) goTo(followFairy.position().add(random.nextGaussian() * 0.8, 0.4 + random.nextDouble() * 0.5, random.nextGaussian() * 0.8), 1.0);
            if (followLeft == 0) { followFairy = null; home = blockPosition(); } // it stays where the friendship ended
        } else if (--wanderIn <= 0) wander();
        // the move control only pushes for one tick per wish, so keep asking until it gets there
        if (goal != null) {
            if (position().distanceToSqr(goal) < 0.25) goal = null;
            else getMoveControl().setWantedPosition(goal.x, goal.y, goal.z, goalSpeed);
        }
        if (tickCount % 10 == 0) FairyMischief.tick(this);
        if (!isFree()) return;
        if (friend != null) { // a released fairy waits for its friend, wishing, and heals no one
            if (level() instanceof ServerLevel sl0 && !isLeaving()) tickTaming(sl0);
            if (friend != null && tickCount % 30 == 0 && level() instanceof ServerLevel sl) {
                Player f = sl.getPlayerByUUID(friend);
                if (f != null && f.distanceToSqr(this) < 10 * 10) getLookControl().setLookAt(f);
            }
        } else if (tickCount % 10 == 0 && Config.WILD_HEAL.get()) {
            Player p = level().getNearestPlayer(this, 1.6);
            if (p != null && !p.isSpectator() && p.getHealth() < p.getMaxHealth()) healAndLeave(p);
        }
        if (tickCount % 200 == 0 && random.nextInt(3) == 0)
            level().playSound(null, blockPosition(), FairyCompanion.SOUND_CHIME.get(), SoundSource.AMBIENT, 0.25F, 1.8F + random.nextFloat() * 0.3F);
    }

    @Nullable private java.util.UUID flock;

    /**
     * Wild fairies roam: a lone fairy (or the leader of a little group) drifts from spot to spot up to 10 blocks at a time,
     * within 24 blocks of where it appeared; others nearby join it and dance around it, so groups move together. A fairy
     * that is wishing for a friend's flowers stays close to where it was released.
 */
    private void wander() {
        if (!isFree()) { // a stand-in flutters around its house or hovers over the grave
            wanderIn = 20 + random.nextInt(40);
            flyNear(Vec3.atCenterOf(home), roam() * 0.6, role == Role.GRAVE ? 0.8 : 0.5, role == Role.GRAVE ? 2.0 : 3.0, 0.7);
            return;
        }
        if (FairyMischief.busy(this)) { wanderIn = 10; return; }
        if (friend != null) { // waiting for its friend: small hops around the release spot
            wanderIn = 40 + random.nextInt(60);
            flyNear(Vec3.atCenterOf(home), 3, 0.5, 2.5, 0.6);
            return;
        }
        if (Config.WILD_HEAL.get()) { // a hurt player close by draws it in, so roaming doesn't carry it away from them
            Player hurt = level().getNearestPlayer(getX(), getY(), getZ(), 6, e -> e instanceof Player pl && !pl.isSpectator() && pl.getHealth() < pl.getMaxHealth());
            if (hurt != null) { wanderIn = 10; goTo(hurt.position().add(0, 1, 0), 0.9); return; }
        }
        WildFairyEntity lead = leader();
        if (lead != null) { // in a group: stay close to the leader, swirling around it
            wanderIn = 15 + random.nextInt(25);
            flyNear(lead.position(), 1.8, -0.5, 1.2, 1.1);
            return;
        }
        wanderIn = 50 + random.nextInt(90);
        Vec3 from = position();
        for (int i = 0; i < 8; i++) {
            double a = random.nextDouble() * Math.PI * 2, d = 4 + random.nextDouble() * 6;
            Vec3 t = new Vec3(from.x + Math.cos(a) * d, home.getY() + 0.8 + random.nextDouble() * 3, from.z + Math.sin(a) * d);
            if (t.distanceToSqr(Vec3.atCenterOf(home)) > roam() * roam()) continue; // it keeps to its own patch
            if (!level().noCollision(this, getBoundingBox().move(t.subtract(position())))) continue;
            goTo(t, 0.8);
            return;
        }
    }

    @Nullable private Vec3 goal;
    @Nullable private Vec3 playCentre;
    private double playPhase;
    private int playTicks, playLeft, followLeft;
    @Nullable private net.minecraft.world.entity.Entity followFairy;

    public boolean isPlaying() { return playLeft > 0; }

    /** Joins a playdate around {@code centre}; afterwards, if {@code friend} is given, follows that fairy for a minute. */
    public void playdate(Vec3 centre, double phase, int ticks, @Nullable net.minecraft.world.entity.Entity friend) {
        playCentre = centre; playPhase = phase; playTicks = ticks; playLeft = ticks;
        if (friend != null && isFree() && this.friend == null) { followFairy = friend; followLeft = 1200; }
    }
    private double goalSpeed;

    private void goTo(Vec3 t, double speed) { goal = t; goalSpeed = speed; }

    /** A quick dart somewhere (mischief, menace). */
    public void dartTo(Vec3 t) { goTo(t, 1.2); }

    private void flyNear(Vec3 c, double spread, double minUp, double maxUp, double speed) {
        for (int i = 0; i < 6; i++) {
            Vec3 t = c.add(random.nextGaussian() * spread, minUp + random.nextDouble() * (maxUp - minUp), random.nextGaussian() * spread);
            if (level().noCollision(this, getBoundingBox().move(t.subtract(position())))) { goTo(t, speed); return; }
        }
    }

    /** The fairy this one flies with: the oldest free wild fairy within 12 blocks, if that isn't this one. */
    @Nullable
    private WildFairyEntity leader() {
        if (!(level() instanceof ServerLevel sl)) return null;
        if (flock != null && sl.getEntity(flock) instanceof WildFairyEntity w && w.isAlive() && w.friend == null && w.distanceToSqr(this) < 16 * 16)
            return w;
        flock = null;
        WildFairyEntity best = null;
        for (WildFairyEntity w : sl.getEntitiesOfClass(WildFairyEntity.class, getBoundingBox().inflate(12), w -> w != this && w.friend == null && !w.isLeaving() && w.isFree()))
            if (w.getId() < getId() && (best == null || w.getId() < best.getId())) best = w;
        if (best != null) flock = best.getUUID();
        return best;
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
        if (!isFree()) return InteractionResult.PASS;
        if (friend != null && player.getUUID().equals(friend) && !held.isEmpty() && !held.is(Items.GLASS_BOTTLE) && !isLeaving()) {
            if (!level().isClientSide && player instanceof net.minecraft.server.level.ServerPlayer sp) grant(sp, held);
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        if (!held.is(Items.GLASS_BOTTLE) || isLeaving() || !Config.WILD_CATCHING.get()) return InteractionResult.PASS;
        if (!level().isClientSide) {
            ItemStack jar = new ItemStack(FairyCompanion.FAIRY_JAR.get());
            cubicdreams.fairycompanion.item.FairyJarItem.setColor(jar, getColor());
            cubicdreams.fairycompanion.item.FairyJarItem.setTaming(jar, tamingData());
            if (!player.getAbilities().instabuild) held.shrink(1);
            if (!player.getInventory().add(jar)) player.drop(jar, false);
            level().playSound(null, blockPosition(), SoundEvents.BOTTLE_FILL, SoundSource.PLAYERS, 0.8F, 1.6F);
            discard();
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    /** Offering an item: the wished flower is taken (one wish granted); anything else gets a pout and is kept. */
    private void grant(net.minecraft.server.level.ServerPlayer p, ItemStack held) {
        ServerLevel sl = (ServerLevel) level();
        if (cubicdreams.fairycompanion.block.HeartStoneBlockEntity.angryNear(sl, blockPosition())) { // a broken circle: no wishes for a while
            sl.sendParticles(ParticleTypes.ANGRY_VILLAGER, getX(), getY() + 0.4, getZ(), 3, 0.15, 0.1, 0.15, 0);
            p.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.cubicdreams_fairy_companion.circle_angry"), true);
            return;
        }
        if (!ItemStack.isSameItem(held, getWish())) {
            sl.sendParticles(ParticleTypes.ANGRY_VILLAGER, getX(), getY() + 0.4, getZ(), 2, 0.15, 0.1, 0.15, 0);
            level().playSound(null, blockPosition(), FairyCompanion.SOUND_SAD.get(), SoundSource.NEUTRAL, 0.6F, 1.4F);
            p.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.cubicdreams_fairy_companion.wish_wrong", getWish().getHoverName()), true);
            return;
        }
        held.consume(1, p);
        granted++;
        sl.sendParticles(ParticleTypes.HEART, getX(), getY() + 0.4, getZ(), 3, 0.2, 0.2, 0.2, 0);
        level().playSound(null, blockPosition(), FairyCompanion.SOUND_HAPPY.get(), SoundSource.NEUTRAL, 0.8F, 1.2F + granted * 0.1F);
        if (granted < wishes) {
            nextWish();
            p.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.cubicdreams_fairy_companion.wish_granted", granted, wishes, getWish().getHoverName()), true);
            return;
        }
        // the last wish: it becomes a companion
        FairyManager.befriend(p, getColor());
        poof();
        discard();
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("Color", getColor());
        tag.putString("Role", role.name());
        if (home != null && role == Role.CIRCLE) tag.putLong("Home", home.asLong());
        if (friend != null) tag.merge(tamingData());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("Color")) setColor(tag.getInt("Color"));
        if ("CIRCLE".equals(tag.getString("Role")) && tag.contains("Home")) { role = Role.CIRCLE; home = BlockPos.of(tag.getLong("Home")); }
        if (tag.hasUUID("Friend")) {
            friend = tag.getUUID("Friend");
            loadTaming(tag);
        }

    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide && tickCount % 6 == 0 && !getWish().isEmpty()) { // the thought bubble's little dots
            double a = tickCount * 0.4;
            level().addParticle(new DustParticleOptions(new Vector3f(1F, 1F, 1F), 0.4F),
                    getX() + Math.cos(a) * 0.3, getY() + getBbHeight() + 0.55, getZ() + Math.sin(a) * 0.3, 0, 0, 0);
        }
        if (level().isClientSide && tickCount % 4 == 0) {
            int c = getColor();
            level().addParticle(new DustParticleOptions(new Vector3f(((c >> 16) & 255) / 255F, ((c >> 8) & 255) / 255F, (c & 255) / 255F), 0.5F),
                    getX() + (random.nextDouble() - 0.5) * 0.25, getY() + 0.1, getZ() + (random.nextDouble() - 0.5) * 0.25, 0, -0.01, 0);
        }
    }
}
