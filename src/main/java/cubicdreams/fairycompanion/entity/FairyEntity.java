package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.Config;
import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.FairyData;
import cubicdreams.fairycompanion.data.FairyLights;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.resources.ResourceLocation;
import cubicdreams.fairycompanion.data.FairyProfile;
import cubicdreams.fairycompanion.data.FairyTree;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.animal.AbstractGolem;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.common.Tags;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The fairy. It belongs to one player, is never saved to the world (it is recreated from the player's FairyData)
 * and cannot be hurt. All behaviour runs in {@link #customServerAiStep()} as a small state machine.
 */
public class FairyEntity extends PathfinderMob {
    public enum State { FOLLOW, CURIOUS, PERCH_SHOULDER, PERCH_BLOCK, STAY, CELEBRATE, GUIDE, POINT, ALERT, HAZARD, DARK, FETCH, MONSTER, HARVEST, WORK, PLAY }
    public enum Mood { NORMAL, HAPPY, SLEEPY, JITTERY, DANCING, SAD }

    /** Alert colours: red for monsters, yellow for hazards and warnings, blue-green for loot and finds. */
    public static final int ALERT_MONSTER = 0xE0574F, ALERT_HAZARD = 0xF2D64B, ALERT_FIND = 0x3FD0C0;
    /** How long an alert colour holds, then how long it fades back (ticks). */
    public static final int ALERT_HOLD = 60, ALERT_FADE = 20;
    /** How long the stop key keeps it from doing anything but following (ticks). */
    public static final int STOP_TICKS = 200;

    private static final EntityDataAccessor<Integer> COLOR = SynchedEntityData.defineId(FairyEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Byte> MOOD = SynchedEntityData.defineId(FairyEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> PERCHED = SynchedEntityData.defineId(FairyEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<ItemStack> CARRIED = SynchedEntityData.defineId(FairyEntity.class, EntityDataSerializers.ITEM_STACK);
    /** Sparkle left, 0..1 (the glow dims when it runs low). */
    private static final EntityDataAccessor<Float> SPARKLE = SynchedEntityData.defineId(FairyEntity.class, EntityDataSerializers.FLOAT);
    /** Current alert: 0 = none, else (counter << 24) | rgb, so the same colour twice still restarts the fade on the client. */
    private static final EntityDataAccessor<Integer> ALERT = SynchedEntityData.defineId(FairyEntity.class, EntityDataSerializers.INT);
    /** 0.24.0: a colour held for as long as she warns (on a monster, over a hazard, pointing at a find); 0 = none. */
    private static final EntityDataAccessor<Integer> STEADY = SynchedEntityData.defineId(FairyEntity.class, EntityDataSerializers.INT);
    /** 0.27.0: her favourite item id, so your client knows a click with it is a gift (and doesn't eat or place it). */
    private static final EntityDataAccessor<String> FAVOURITE = SynchedEntityData.defineId(FairyEntity.class, EntityDataSerializers.STRING);
    /** 0.31.0 (T5): Focus is on, so she glows with a slow pulse. */
    private static final EntityDataAccessor<Boolean> FOCUSED = SynchedEntityData.defineId(FairyEntity.class, EntityDataSerializers.BOOLEAN);

    // A picture of the pending reward. Never transfer, save or drop this as cargo.
    private static final EntityDataAccessor<ItemStack> TRIP_PREVIEW = SynchedEntityData.defineId(FairyEntity.class, EntityDataSerializers.ITEM_STACK);

    @Nullable private UUID ownerId;
    private UUID profileId = new UUID(0, 0);
    private int happiness = FairyProfile.DEFAULT_HAPPINESS;
    private long lastPetted;
    private int treatCooldown;
    private int stopTicks;
    private int alertCounter;
    private int alertTicks;
    private int clientAlertAge = Integer.MAX_VALUE;
    private int lookedAtTicks;
    private State state = State.FOLLOW;
    private int stateTicks;
    private boolean lightOn = true;
    @Nullable private BlockPos lightPos;

    // movement
    private Vec3 wanderTarget = Vec3.ZERO;
    private int wanderTimer;
    private Vec3 lastProgressPos = Vec3.ZERO;
    private int noProgressTicks;
    @Nullable private Vec3 stayPos;
    @Nullable private Vec3 perchPos;

    // personality
    private Vec3 lastOwnerPos = Vec3.ZERO;
    private int ownerStillTicks;
    private int curiosityCooldown = 400;
    private int ambientCooldown = 300;
    private int happyTicks;
    private int jitteryTicks;
    /** Caught red-handed: droops and sulks for a few seconds. */
    private int sulkTicks;
    private int startleCooldown;
    private boolean musicNearby;

    // curiosity target
    @Nullable private Entity curiousEntity;
    @Nullable private BlockPos curiousBlock;
    private int boopsLeft;
    private int boopTimer;
    private boolean chestOpened;

    // stage 2: abilities
    @Nullable private GlobalPos guideTarget;
    private Component guideLabel = Component.empty();
    @Nullable private BlockPos pointBlock;
    @Nullable private Vec3 pointSpot;
    private final java.util.LinkedHashSet<Long> pointedAlready = new java.util.LinkedHashSet<>();
    private int treasureCooldown = 200;
    private int alertsLeft;

    // stage 3: hazards, dark spots, fetching
    @Nullable private BlockPos hazardBlock;
    @Nullable private Vec3 hazardSpot;
    private List<BlockPos> darkSpots = List.of();
    private int darkScanIn;
    private boolean darkFoundAny;
    @Nullable private net.minecraft.world.entity.item.ItemEntity fetchTarget;
    private int fetchCooldown = 40;

    // stage 4: monster warnings
    @Nullable private LivingEntity monster;
    private long monsterHoldUntil;

    // stage 5: harvesting
    @Nullable private BlockPos harvestPos;

    public FairyEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        this.moveControl = new FlyingMoveControl(this, 20, true);
        this.setNoGravity(true);
        this.setInvulnerable(true);
        this.setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 10.0)
                .add(Attributes.FLYING_SPEED, 0.35)
                .add(Attributes.MOVEMENT_SPEED, 0.2);
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        FlyingPathNavigation nav = new FlyingPathNavigation(this, level);
        nav.setCanOpenDoors(false);
        nav.setCanFloat(true);
        nav.setCanPassDoors(true);
        return nav;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(COLOR, FairyData.DEFAULT_COLOR);
        builder.define(MOOD, (byte) 0);
        builder.define(PERCHED, false);
        builder.define(CARRIED, ItemStack.EMPTY);
        builder.define(SPARKLE, 1F);
        builder.define(ALERT, 0);
        builder.define(STEADY, 0);
        builder.define(FAVOURITE, "");
        builder.define(FOCUSED, false);
        builder.define(TRIP_PREVIEW, ItemStack.EMPTY);
    }

    // ------------------------------------------------------------------ ownership and data

    public void setup(ServerPlayer owner, FairyProfile p, boolean light) {
        this.ownerId = owner.getUUID();
        this.lastOwnerPos = owner.position();
        this.lastPetted = owner.server.overworld().getGameTime();
        this.lightOn = light;
        syncProfile(p);
    }

    public cubicdreams.fairycompanion.data.FairyProfile.Trait trait() {
        FairyProfile p = myProfile();
        return p == null ? cubicdreams.fairycompanion.data.FairyProfile.Trait.DILIGENT : p.traitEnum();
    }

    /** This fairy's own profile, or null when the owner is offline. */
    @Nullable
    public FairyProfile myProfile() {
        ServerPlayer owner = getOwner();
        return owner == null ? null : owner.getData(FairyCompanion.FAIRY_DATA).profile(profileId);
    }

    /** Changes this fairy's own profile and shows the result. */
    private void updateSelf(ServerPlayer owner, java.util.function.UnaryOperator<FairyProfile> change) {
        FairyData d = owner.getData(FairyCompanion.FAIRY_DATA).withProfile(profileId, change);
        owner.setData(FairyCompanion.FAIRY_DATA, d);
        FairyProfile me = d.profile(profileId);
        if (me != null) syncProfile(me);
    }

    /** Copies what the client needs to see (name, colour, sparkle) and what moods use (happiness) from her profile. */
    public void syncProfile(FairyProfile p) {
        profileId = p.id();
        Component n = p.name().isEmpty() ? null : Component.literal(p.name());
        if (!java.util.Objects.equals(n, getCustomName())) super.setCustomName(n);
        happiness = p.happiness();
        if (entityData.get(COLOR) != p.color() && alertTicks <= 0) entityData.set(COLOR, p.color());
        String fav = FairyFavourite.on() ? p.extra(FairyFavourite.KEY) : "";
        if (!fav.equals(entityData.get(FAVOURITE))) entityData.set(FAVOURITE, fav);
        boolean focus = Config.FOCUS_VISIBLE.get() && FairyFocus.on(p);
        if (focus != entityData.get(FOCUSED)) entityData.set(FOCUSED, focus);
        float f = Math.round(p.sparkleFraction() * 50) / 50F; // 2% steps, so refilling doesn't send an update every second
        if (entityData.get(SPARKLE) != f) entityData.set(SPARKLE, f);
    }

    public UUID getProfileId() { return profileId; }
    public float getSparkle() { return entityData.get(SPARKLE); }
    public boolean isFocused() { return entityData.get(FOCUSED); }
    public int getHappiness() { return happiness; }

    /** The player's data for this fairy's owner (empty data when the owner is offline). */
    private FairyData ownerData() {
        ServerPlayer owner = getOwner();
        return owner == null ? FairyData.DEFAULT : owner.getData(FairyCompanion.FAIRY_DATA);
    }

    private boolean has(FairyTree.Ability a) { FairyProfile p = myProfile(); return p != null && p.has(a); }
    private int tier(FairyTree.Branch b) { FairyProfile p = myProfile(); return p == null ? 0 : p.tier(b); }

    @Nullable public UUID getOwnerId() { return ownerId; }
    public int getColor() { return entityData.get(COLOR); }

    /** Client side (0.32.0, X5): turns one of the three alert colours into this player's own; set by the client setup. */
    public static java.util.function.IntUnaryOperator ALERT_VIEW = c -> c;
    /** Client side (0.32.0, X6): true while this player asked for fewer particles. */
    public static boolean FEWER_PARTICLES = false;

    /** Client side: its own colour, or an alert colour that holds and then fades back. */
    public int getDisplayColor(float partialTick) {
        int a = entityData.get(ALERT);
        int base = getColor();
        int steady = entityData.get(STEADY);
        if (steady != 0) return ALERT_VIEW.applyAsInt(steady & 0xFFFFFF);
        if (a == 0) return base;
        float age = clientAlertAge + partialTick;
        if (age >= ALERT_HOLD + ALERT_FADE) return base;
        float t = age < ALERT_HOLD ? 1F : 1F - (age - ALERT_HOLD) / ALERT_FADE;
        return blend(base, ALERT_VIEW.applyAsInt(a & 0xFFFFFF), t);
    }

    private static int blend(int from, int to, float t) {
        int r = (int) Mth.lerp(t, (from >> 16) & 255, (to >> 16) & 255);
        int g = (int) Mth.lerp(t, (from >> 8) & 255, (to >> 8) & 255);
        int b = (int) Mth.lerp(t, from & 255, to & 255);
        return (r << 16) | (g << 8) | b;
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (ALERT.equals(key)) clientAlertAge = 0;
    }

    /** Flashes an alert colour (server side). */
    public void flashColor(int rgb) {
        alertCounter = (alertCounter + 1) & 0x7F;
        entityData.set(ALERT, (alertCounter + 1) << 24 | (rgb & 0xFFFFFF));
        alertTicks = ALERT_HOLD + ALERT_FADE;
    }
    public Mood getMood() { return Mood.values()[entityData.get(MOOD) % Mood.values().length]; }
    public boolean isPerched() { return entityData.get(PERCHED); }
    public State getState() { return state; }
    @Nullable public BlockPos getLightPos() { return lightPos; }

    @Nullable
    public ServerPlayer getOwner() {
        if (ownerId == null || !(level() instanceof ServerLevel sl)) return null;
        Player p = sl.getPlayerByUUID(ownerId);
        return p instanceof ServerPlayer sp ? sp : null;
    }


    /** Name tags and /fairy name both end up here; the name is stored on the owner so it survives. */
    @Override
    public void setCustomName(@Nullable Component name) {
        super.setCustomName(name);
        if (!level().isClientSide) {
            String s = name == null ? "" : name.getString();
            ServerPlayer owner = getOwner();
            if (owner != null && profileId != null) updateSelf(owner, q -> q.withName(s));
        }
    }

    // ------------------------------------------------------------------ an ethereal creature

    @Override public boolean shouldBeSaved() { return false; }
    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY); // never hurt (only /kill removes it)
    }

    @Override public boolean isPushable() { return false; }
    @Override protected void doPush(Entity entity) {}
    @Override public boolean canBeHitByProjectile() { return false; }
    @Override public boolean canBeLeashed() { return false; }
    @Override public boolean startRiding(Entity vehicle, boolean force) { return false; }
    @Override public boolean removeWhenFarAway(double distance) { return false; }
    @Override public boolean causeFallDamage(float distance, float multiplier, DamageSource source) { return false; }
    @Override protected void checkFallDamage(double y, boolean onGround, BlockState state, BlockPos pos) {}
    @Override protected boolean shouldDespawnInPeaceful() { return false; }
    @Override public boolean skipAttackInteraction(Entity attacker) { return true; }
    @Nullable @Override protected SoundEvent getAmbientSound() { return null; }
    @Nullable @Override protected SoundEvent getHurtSound(DamageSource source) { return null; }
    /** 0.39.0: her own voice (see {@link FairyPitch}), by her profile id so it stays the same every time she comes out. */
    @Override public void playSound(SoundEvent s, float volume, float pitch) { super.playSound(s, volume, FairyPitch.apply(s, pitch, profileId != null ? profileId : getUUID())); }
    @Nullable @Override protected SoundEvent getDeathSound() { return null; }

    @Override
    public void travel(Vec3 input) {
        if (state == State.PERCH_SHOULDER || state == State.PERCH_BLOCK) return; // pinned in place
        if (isControlledByLocalInstance()) {
            moveRelative(getSpeed(), input);
            move(net.minecraft.world.entity.MoverType.SELF, getDeltaMovement());
            setDeltaMovement(getDeltaMovement().scale(0.85));
        }
    }

    // ------------------------------------------------------------------ interaction

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (cubicdreams.fairycompanion.Machines.is(player)) return InteractionResult.PASS; // 0.40.4: no machines
        if (!player.getUUID().equals(ownerId) && !level().isClientSide) return InteractionResult.PASS;
        ItemStack stack = player.getItemInHand(hand);
        if (stack.is(FairyCompanion.FAIRY_TREAT.get())) {
            if (!level().isClientSide) fairyTreat((ServerPlayer) player, stack);
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        if (!stack.isEmpty() && FairyFavourite.key(stack).equals(entityData.get(FAVOURITE))) { // 0.27.0: her favourite thing
            if (!level().isClientSide && player instanceof ServerPlayer sp && myProfile() instanceof FairyProfile me && FairyFavourite.isFavourite(sp, me, stack)) {
                if (FairyFavourite.ready(me, sp.server.overworld().getGameTime()) || !isTreat(stack)) FairyFavourite.give(sp, this, me, stack);
                else feedTreat(sp, stack); // a flower or berry she loves still works as a treat in between
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        if (isTreat(stack) && player.isShiftKeyDown() && !stack.is(Items.HONEY_BOTTLE)) { // 0.33.0: into her snack pouch
            if (!level().isClientSide) FairyPouch.fill((ServerPlayer) player, this, stack);
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        if (isTreat(stack)) {
            if (!level().isClientSide) feedTreat((ServerPlayer) player, stack);
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        if (stack.getItem() instanceof DyeItem dye) {
            if (!level().isClientSide) {
                int c = dye.getDyeColor().getTextureDiffuseColor() & 0xFFFFFF;
                entityData.set(COLOR, c);
                updateSelf((ServerPlayer) player, q -> q.withColor(c));
                stack.consume(1, player);
                burst(ParticleTypes.HAPPY_VILLAGER, 6);
                playSound(FairyCompanion.SOUND_HAPPY.get(), 0.6F, 1.6F);
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        if (stack.isEmpty() && hand == InteractionHand.MAIN_HAND) {
            if (!level().isClientSide) {
                if (player.isShiftKeyDown()) cubicdreams.fairycompanion.net.FairyMenuPayload.open((ServerPlayer) player, profileId != null ? profileId : player.getUUID());
                else if (!FairyTrips.giveFinds((ServerPlayer) player, this)) pet((ServerPlayer) player);
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        return InteractionResult.PASS;
    }

    /**
     * Flowers and things fairies eat: a sparkle refill and a happier fairy. 0.28.0: anything from the sweets, fruit and
     * berries, and seeds befriending groups too (food only; never shiny, golden, colourful or soft things, never iron).
 */
    public static boolean isTreat(ItemStack s) {
        if (FairyWishes.handsOff(s)) return false; // 0.33.0: Mystical Agriculture seeds and the like
        return s.is(net.minecraft.tags.ItemTags.FLOWERS) || s.is(Items.SWEET_BERRIES) || s.is(Items.GLOW_BERRIES)
                || s.is(Items.SUGAR) || s.is(Items.HONEY_BOTTLE) || s.is(Items.HONEYCOMB)
                || FairyWishes.Group.SWEETS.has(s) || FairyWishes.Group.FRUIT.has(s) || FairyWishes.Group.SEEDS.has(s);
    }

    private void feedTreat(ServerPlayer owner, ItemStack stack) {
        FairyProfile p = owner.getData(FairyCompanion.FAIRY_DATA).profile(profileId);
        if (p == null) return;
        long now = owner.server.overworld().getGameTime();
        boolean joy = snackJoyReady(p, now) && p.happiness() < 100; // 0.41.0 (play test 2): happiness at most once a minute
        if (treatCooldown > 0 || p.sparkleFraction() >= 0.999F && !joy) { // full: a polite no, nothing eaten
            playSound(FairyCompanion.SOUND_GIGGLE.get(), 0.4F, 0.9F);
            return;
        }
        treatCooldown = 20;
        if (stack.is(Items.HONEY_BOTTLE)) owner.getInventory().placeItemBackInInventory(new ItemStack(Items.GLASS_BOTTLE));
        stack.consume(1, owner);
        updateSelf(owner, q -> {
            FairyProfile n = q.withSparkle((float) (q.currentSparkle() + Config.SPARKLE_TREAT.get()));
            return joy ? snackJoy(n.withHappiness(Math.min(100, q.happiness() + 3)), now) : n;
        });
        playSound(FairyCompanion.SOUND_EAT.get(), 0.6F, 1.4F + random.nextFloat() * 0.3F);
        burst(ParticleTypes.HAPPY_VILLAGER, 6);
        react(Reaction.EAT);
    }

    /** 0.33.0: the sound, sparkles and little dance of a snack from her pouch (the profile is changed by FairyPouch). */
    void snackFx() {
        playSound(FairyCompanion.SOUND_EAT.get(), 0.5F, 1.4F + random.nextFloat() * 0.3F);
        burst(ParticleTypes.HAPPY_VILLAGER, 4);
        react(Reaction.EAT);
    }

    /**
     * A Fairy Treat (0.24.0): a lot happier (+30) and her sparkle full again. An exhausted fairy (after Rekindle) enjoys it but
     * stays exhausted: the treat doesn't buy back the Rekindle cost.
 */
    private void fairyTreat(ServerPlayer owner, ItemStack stack) {
        FairyProfile p = owner.getData(FairyCompanion.FAIRY_DATA).profile(profileId);
        if (p == null || treatCooldown > 0) return;
        long now = owner.server.overworld().getGameTime();
        boolean tired = cubicdreams.fairycompanion.entity.FairySpells.exhausted(p, now);
        // 0.41.0 (play test 2): the Fairy Treat shares the snack minute; in between it only fills her sparkle, and a full fairy hands it back
        boolean joy = snackJoyReady(p, now);
        if (!joy && (tired || p.sparkleFraction() >= 0.999F)) {
            playSound(FairyCompanion.SOUND_GIGGLE.get(), 0.4F, 0.9F);
            return;
        }
        treatCooldown = 20;
        stack.consume(1, owner);
        updateSelf(owner, q -> {
            FairyProfile n = tired ? q : q.withSparkle(q.maxSparkle());
            return joy ? snackJoy(n.withHappiness(Math.min(100, q.happiness() + 30)), now) : n;
        });
        playSound(FairyCompanion.SOUND_EAT.get(), 0.7F, 1.3F);
        playSound(FairyCompanion.SOUND_HAPPY.get(), 0.7F, 1.4F);
        burst(ParticleTypes.HEART, 8);
        react(Reaction.EAT);
        if (tired) owner.displayClientMessage(FairyVoice.msg("message.cubicdreams_fairy_companion.treat_tired", getDisplayName()), true);
    }

    /** 0.41.0: profile timers for the happiness cooldowns (snacks and the Fairy Treat share one; petting has its own). */
    public static final String SNACK_JOY = "snackjoy", PET_JOY = "petjoy";

    static boolean snackJoyReady(FairyProfile p, long now) { return p.ready(SNACK_JOY, now); }

    static FairyProfile snackJoy(FairyProfile p, long now) { return p.withTimer(SNACK_JOY, now + Config.SNACK_JOY_MINUTES.get() * 1200L); }

    /** A pet: hearts, a giggle and (0.41.0: once every 3 minutes) a little more happiness. A sad fairy cheers up. */

    public void pet(ServerPlayer owner) {
        boolean wasSad = getMood() == Mood.SAD;
        lastPetted = owner.server.overworld().getGameTime();
        long now = owner.server.overworld().getGameTime();
        FairyProfile me = owner.getData(FairyCompanion.FAIRY_DATA).profile(profileId);
        if (me != null && me.ready(PET_JOY, now)) { // 0.41.0 (play test 2): petting cheers her at most every 3 minutes
            updateSelf(owner, q -> q.withHappiness(Math.min(100, q.happiness() + (wasSad ? 10 : 4))).withTimer(PET_JOY, now + Config.PET_JOY_MINUTES.get() * 1200L));
        }
        react(Reaction.PET);
        if (wasSad) entityData.set(MOOD, (byte) Mood.HAPPY.ordinal());
    }

    public long secondsSincePetted() {
        return (level().getGameTime() - lastPetted) / 20; // FairyManager reads this once a minute
    }

    public boolean isRainedOn() {
        BlockPos p = blockPosition();
        return level().isRainingAt(p) || level().isRainingAt(p.above());
    }

    /** Dark around it: no daylight and its own light switched off, so nothing but darkness. */
    public boolean isInDarkness() {
        BlockPos p = blockPosition();
        int sky = level().getBrightness(net.minecraft.world.level.LightLayer.SKY, p) - level().getSkyDarken();
        int block = level().getBrightness(net.minecraft.world.level.LightLayer.BLOCK, p);
        boolean ownLight = lightOn && Config.LIGHT_ENABLED.get() && lightPos != null;
        return sky <= 3 && (ownLight ? block < Config.LIGHT_LEVEL.get() - 1 : block <= 3);
    }

    // ------------------------------------------------------------------ stop key and fizzles

    public boolean isStopped() { return stopTicks > 0; }

    /** The stop key: drop everything (it hands over what it carries), come back and do nothing but follow for a while. */
    public void stop(ServerPlayer owner) {
        stopTicks = STOP_TICKS;
        if (!getCarried().isEmpty()) deliver(owner);
        fetchTarget = null; monster = null; harvestPos = null; guideTarget = null; hazardBlock = null;
        if (state == State.DARK) cubicdreams.fairycompanion.net.HighlightPayload.send(owner, cubicdreams.fairycompanion.net.HighlightPayload.FLOOR, getColor(), 1, List.of());
        if (state != State.PERCH_SHOULDER) setState(State.FOLLOW);
        owner.displayClientMessage(FairyVoice.msg(this, "message.cubicdreams_fairy_companion.stopped", getDisplayName()), true);
        playSound(FairyCompanion.SOUND_CHIME.get(), 0.6F, 0.9F);
    }

    /** A spell that didn't work: a puff of grey sparks and a sputter. */
    public void fizzle() {
        if (level() instanceof ServerLevel sl)
            cubicdreams.fairycompanion.entity.FairyFx.particles(sl, ParticleTypes.SMOKE, getX(), getY() + 0.2, getZ(), 8, 0.15, 0.15, 0.15, 0.02);
        playSound(FairyCompanion.SOUND_FIZZLE.get(), 0.6F, 1.3F + random.nextFloat() * 0.3F);
        jitteryTicks = Math.max(jitteryTicks, 40);
    }

    /** Caught red-handed: freezes, droops with a guilty sound and sulks (sad mood) for a few seconds. */
    public void sulk(int ticks) {
        sulkTicks = Math.max(sulkTicks, ticks);
        happyTicks = 0;
        setDeltaMovement(Vec3.ZERO);
        if (level() instanceof ServerLevel sl) cubicdreams.fairycompanion.entity.FairyFx.particles(sl, ParticleTypes.FALLING_WATER, getX(), getY() + 0.2, getZ(), 4, 0.1, 0.05, 0.1, 0);
        playSound(FairyCompanion.SOUND_SAD.get(), 0.7F, 0.85F);
    }

    public boolean isSulking() { return sulkTicks > 0; }

    public void toggleStay(ServerPlayer owner) {
        if (state == State.STAY) {
            setState(State.FOLLOW);
            owner.displayClientMessage(FairyVoice.msg(this, "message.cubicdreams_fairy_companion.follow", getDisplayName()), true);
        } else {
            stayPos = position();
            setState(State.STAY);
            owner.displayClientMessage(FairyVoice.msg("message.cubicdreams_fairy_companion.stay", getDisplayName()), true);
        }
        playSound(FairyCompanion.SOUND_CHIME.get(), 0.6F, state == State.STAY ? 1.2F : 1.6F);
    }

    public void setStaying(boolean staying, ServerPlayer owner) {
        if ((state == State.STAY) != staying) toggleStay(owner);
    }

    // ------------------------------------------------------------------ reactions

    public enum Reaction { EAT, PET, LEVEL_UP, HURT }

    public void react(Reaction r) {
        if (!Config.REACTIONS.get() && r != Reaction.PET) return;
        switch (r) {
            case EAT, PET -> {
                happyTicks = 200;
                burst(ParticleTypes.HEART, r == Reaction.PET ? 3 : 2);
                playSound(r == Reaction.PET ? FairyCompanion.SOUND_GIGGLE.get() : FairyCompanion.SOUND_HAPPY.get(), 0.5F, 1.3F + random.nextFloat() * 0.4F);
            }
            case LEVEL_UP -> {
                happyTicks = 300;
                if (state != State.STAY) setState(State.CELEBRATE);
                playSound(FairyCompanion.SOUND_HAPPY.get(), 0.8F, 1.0F);
            }
            case HURT -> {
                if (startleCooldown > 0) return;
                startleCooldown = 40;
                jitteryTicks = 100;
                if (state == State.PERCH_SHOULDER || state == State.PERCH_BLOCK || state == State.CURIOUS) setState(State.FOLLOW);
                setDeltaMovement(getDeltaMovement().add((random.nextDouble() - 0.5) * 0.4, 0.45, (random.nextDouble() - 0.5) * 0.4));
                playSound(FairyCompanion.SOUND_STARTLE.get(), 0.5F, 1.5F + random.nextFloat() * 0.3F);
                burst(ParticleTypes.CRIT, 6);
            }
        }
    }

    private static Vector3f rgb(int c) {
        return new Vector3f(((c >> 16) & 255) / 255F, ((c >> 8) & 255) / 255F, (c & 255) / 255F);
    }

    private void burst(ParticleOptions p, int count) {
        if (level() instanceof ServerLevel sl) cubicdreams.fairycompanion.entity.FairyFx.particles(sl, p, getX(), getY() + 0.3, getZ(), count, 0.2, 0.2, 0.2, 0.02);
    }

    // ------------------------------------------------------------------ ticking

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            if (clientAlertAge < Integer.MAX_VALUE) clientAlertAge++;
            clientSparkles();
        }
    }

    private void clientSparkles() {
        Mood mood = getMood();
        int every = mood == Mood.SLEEPY || mood == Mood.SAD ? 8 : mood == Mood.HAPPY || mood == Mood.DANCING ? 2 : 3;
        if (getSparkle() < 0.25F) every *= 2; // low sparkle: fewer sparkles
        if (FEWER_PARTICLES) every *= 4; // X6
        if (tickCount % every != 0 || isPerched() && random.nextInt(3) != 0) return;
        int c = getDisplayColor(0);
        Vector3f rgb = new Vector3f(((c >> 16) & 255) / 255F, ((c >> 8) & 255) / 255F, (c & 255) / 255F);
        level().addParticle(new DustParticleOptions(rgb, 0.5F + random.nextFloat() * 0.3F),
                getX() + (random.nextDouble() - 0.5) * 0.3, getY() + 0.1 + random.nextDouble() * 0.2, getZ() + (random.nextDouble() - 0.5) * 0.3, 0, 0, 0);
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        cubicdreams.fairycompanion.data.Acting.as(profileId, this::serverStep);
    }

    /**
     * 1.0.0 (after the Nether, 20 frozen copies at the portal): a fairy her owner's record doesn't point to is a stray
     * (left behind by a dimension change, or a copy) and goes. Looks in every dimension, because test players aren't in the
     * player list.
 */
    private boolean isStray() {
        if (!(level() instanceof ServerLevel sl)) return false;
        if (ownerId == null) return true; // a copy made without her owner (a portal copy doesn't keep it)
        for (ServerLevel lv : sl.getServer().getAllLevels())
            if (lv.getPlayerByUUID(ownerId) instanceof ServerPlayer p) return FairyManager.entityOf(p, profileId) != this;
        return true; // owner gone
    }

    /** 1.0.0: she never goes through portals by herself; she comes with you when you change dimension. */
    @Override public boolean canUsePortal(boolean allowPassengers) { return false; }

    private void serverStep() {
        if (tickCount % 20 == 11 && isStray()) { discard(); return; }
        ServerPlayer owner = getOwner();
        if (owner == null) return; // FairyManager removes orphaned fairies
        if (tickCount % 100 == 3) FairyDoors.allowPaths(this); // 1.1.0: doors
        if (tickCount % 2 == 0) FairyDoors.tick(this, owner);
        stateTicks++;
        if (happyTicks > 0) happyTicks--;
        if (sulkTicks > 0) sulkTicks--;
        if (treasureCooldown > 0) treasureCooldown--;
        if (fetchCooldown > 0) fetchCooldown--;
        if (jitteryTicks > 0) jitteryTicks--;
        if (stopTicks > 0) stopTicks--;
        if (treatCooldown > 0) treatCooldown--;
        if (alertTicks > 0 && --alertTicks == 0) entityData.set(ALERT, 0);
        if (startleCooldown > 0) startleCooldown--;

        trackOwnerStillness(owner);
        if (tickCount % 100 == 7 && FairyFavourite.on() && myProfile() instanceof FairyProfile me && me.extra(FairyFavourite.KEY).isEmpty())
            FairyFavourite.of(owner, me); // 0.27.0: older fairies get a favourite the first time they're out
        if (tickCount % 20 == 0) updateMood(owner);
        if (tickCount % 40 == 0 && Config.MUSIC.get()) musicNearby = findPlayingJukebox();

        double dist = distanceTo(owner);
        if (state == State.STAY) {
            if (dist > Config.STAY_MAX_DISTANCE.get()) {
                setState(State.FOLLOW);
                owner.displayClientMessage(FairyVoice.msg(this, "message.cubicdreams_fairy_companion.returned", getDisplayName()), true);
                teleportToOwner(owner);
            } else tickStay();
        } else if (state == State.PLAY ? dist > playLeash() : bigJobWork(owner) ? dist > BIG_JOB_LEASH
                : dist > Config.TELEPORT_DISTANCE.get() || (state != State.PERCH_SHOULDER && isStuck(owner, dist))) {
            if (state != State.FOLLOW && state != State.GUIDE && state != State.FETCH && state != State.DARK) setState(State.FOLLOW);
            teleportToOwner(owner);
        } else {
            if (!isStopped() && (state == State.FOLLOW || state == State.PERCH_SHOULDER || state == State.PERCH_BLOCK)) tryAbilities(owner);
            switch (state) {
                case FOLLOW -> tickFollow(owner, dist);
                case CURIOUS -> tickCurious(owner, dist);
                case PERCH_SHOULDER -> tickPerchShoulder(owner);
                case PERCH_BLOCK -> tickPerchBlock(owner);
                case CELEBRATE -> tickCelebrate(owner);
                case GUIDE -> tickGuide(owner);
                case POINT -> tickPoint(owner);
                case ALERT -> tickAlert(owner);
                case HAZARD -> tickHazard(owner);
                case DARK -> tickDark(owner);
                case FETCH -> tickFetch(owner);
                case MONSTER -> tickMonster(owner);
                case HARVEST -> tickHarvest(owner);
                case WORK -> tickWork();
                case PLAY -> tickPlay();
                default -> setState(State.FOLLOW);
            }
        }
        tickAmbientSound();
        tickJingle();
        updateLight();
    }

    /** Where the leader is busy right now (a monster, a danger, a find, a job), or null when it's just following. */
    @Nullable
    public Vec3 focus() {
        return switch (state) {
            case MONSTER -> monster != null && monster.isAlive() ? monster.position().add(0, monster.getBbHeight() * 0.7, 0) : null;
            case HAZARD -> hazardBlock != null ? Vec3.atCenterOf(hazardBlock) : null;
            case POINT -> pointBlock != null ? Vec3.atCenterOf(pointBlock) : null;
            case HARVEST -> harvestPos != null ? Vec3.atCenterOf(harvestPos) : null;
            case WORK -> workSpot != null ? workSpot.get() : null;
            default -> null;
        };
    }

    private void setState(State s) {
        if (state != s && cubicdreams.fairycompanion.FairyLog.on() && getOwner() instanceof ServerPlayer op)
            cubicdreams.fairycompanion.FairyLog.log(op, "state", "%s -> %s", state, s);
        if (state == State.CURIOUS) closeChestIfOpened();
        if (state == State.PLAY && s != State.PLAY) { Routine r = routine; routine = null; setInvisible(false); if (r != null) r.end(); }
        if (state != s) {
            int was = entityData.get(STEADY);
            int now = steadyColor(s);
            entityData.set(STEADY, now);
            if (was != 0 && now == 0) flashColor(was); // then fades back over a few seconds
        }
        state = s;
        stateTicks = 0;

        boolean perched = s == State.PERCH_SHOULDER || s == State.PERCH_BLOCK;
        entityData.set(PERCHED, perched);
        noPhysics = perched;
        if (perched) { getNavigation().stop(); setDeltaMovement(Vec3.ZERO); restlessAfter = 300 + random.nextInt(500); }
        wanderTimer = 0;
        noProgressTicks = 0;
        lastProgressPos = position();
    }

    /** The colour she holds in a warning state (0.24.0). */
    private static int steadyColor(State s) {
        return switch (s) {
            case MONSTER -> 0x1000000 | ALERT_MONSTER;
            case HAZARD, ALERT -> 0x1000000 | ALERT_HAZARD;
            case POINT -> 0x1000000 | ALERT_FIND;
            default -> 0;
        };
    }

    private void trackOwnerStillness(ServerPlayer owner) {

        Vec3 p = owner.position();
        boolean still = p.distanceToSqr(lastOwnerPos) < 0.0025 && !owner.isFallFlying() && !owner.isSwimming() && owner.getVehicle() == null;
        ownerStillTicks = still ? ownerStillTicks + 1 : 0;
        lastOwnerPos = p;
    }

    private void updateMood(ServerPlayer owner) {
        Mood m = Mood.NORMAL;
        if (Config.MOODS.get()) {
            if (sulkTicks > 0) m = Mood.SAD;
            else if (happyTicks > 0) m = Mood.HAPPY;
            else if (musicNearby) m = Mood.DANCING;
            else if (happiness < 25) m = Mood.SAD;
            else if (jitteryTicks > 0 || level().dimension() == Level.NETHER) m = Mood.JITTERY;
            else if (owner.isSleeping() || (level().dimension() == Level.OVERWORLD && level().isNight())) m = Mood.SLEEPY;
        } else if (musicNearby) m = Mood.DANCING;
        entityData.set(MOOD, (byte) m.ordinal());
    }

    private double moodSpeed() {
        return switch (getMood()) {
            case SLEEPY, SAD -> 0.65;
            case JITTERY -> 1.4;
            case HAPPY, DANCING -> 1.15;
            default -> 1.0;
        };
    }

    // ------------------------------------------------------------------ following

    private void tickFollow(ServerPlayer owner, double dist) {
        Vec3 slot = FairyFlight.slot(owner, this); // 0.31.0 (T3): a V behind you while you fly with an elytra
        if (slot != null) {
            Vec3 to = slot.subtract(position());
            // elytra flight is faster than her wings: she keeps up by gliding most of the way each tick
            if (to.lengthSqr() > 0.04) setPos(position().add(to.scale(to.lengthSqr() > 64 ? 1.0 : 0.5)));
            setDeltaMovement(owner.getDeltaMovement());
            getLookControl().setLookAt(owner, 30F, 30F);
            return;
        }
        double radius = Config.FOLLOW_RADIUS.get() * FairyBond.followScale(this); // 0.30.0 (B6): a Shy fairy stays close in thunder
        Mood mood = getMood();
        if (isLookedAt(owner, dist)) {
            // you look at it: it stops, turns to you and bobs in place, so you can get a good look
            if (++lookedAtTicks == 10 && random.nextInt(3) == 0) playSound(FairyCompanion.SOUND_GIGGLE.get(), 0.3F, 1.5F + random.nextFloat() * 0.3F);
            getNavigation().stop();
            Vec3 here = position().add(0, Math.sin(tickCount * 0.15) * 0.02, 0);
            getMoveControl().setWantedPosition(here.x, here.y, here.z, 0.2);
            getLookControl().setLookAt(owner, 30F, 30F);
            return;
        }
        lookedAtTicks = 0;
        int retarget = mood == Mood.JITTERY ? 30 : mood == Mood.SLEEPY || mood == Mood.SAD ? 120 : 70;
        if (--wanderTimer <= 0 || position().distanceToSqr(wanderTarget) < 0.3 || wanderTarget.distanceToSqr(owner.getEyePosition()) > radius * radius * 2.5) {
            Vec3 centre = mood == Mood.SAD ? owner.getEyePosition().add(0, -0.5, 0) : owner.getEyePosition(); // droops lower when sad
            wanderTarget = pickWanderPoint(centre, radius, mood == Mood.SLEEPY || mood == Mood.SAD ? 0.5 : 1.0);
            wanderTimer = retarget + random.nextInt(retarget);
        }
        Vec3 t = wanderTarget;
        if (mood == Mood.DANCING) t = t.add(0, Math.sin(tickCount * 0.5) * 0.35, 0);
        // idle drifting near you is slow and gentle; it speeds up smoothly as you get further away (work and alarms stay brisk)
        double idle = Mth.clampedMap(dist, radius, radius + 3, 0.6, 1.0);
        flyTo(t, Mth.clamp(dist / 2.5, 1.0, 3.5) * idle * baseSpeed());

        if (mood == Mood.HAPPY && stateTicks > 100 && random.nextInt(400) == 0) { // a happy loop-the-loop
            playSound(FairyCompanion.SOUND_WEE.get(), 0.5F, 1.3F + random.nextFloat() * 0.4F);
            setState(State.CELEBRATE);
            return;
        }

        if (mood == Mood.DANCING && tickCount % 10 == 0 && level() instanceof ServerLevel sl)
            cubicdreams.fairycompanion.entity.FairyFx.particles(sl, ParticleTypes.NOTE, getX(), getY() + 0.5, getZ(), 1, 0.2, 0.1, 0.2, random.nextDouble());

        if (Config.PERCHING.get() && ownerStillTicks > 80 && random.nextInt((int) Math.round((mood == Mood.SLEEPY ? 20 : 60) / FairyTraits.perchChance(trait()))) == 0) {
            if (random.nextFloat() < 0.65F) { setState(State.PERCH_SHOULDER); return; }
            Vec3 spot = findPerchBlock(owner);
            if (spot != null) { perchPos = spot; flyTo(spot, 1.0); setState(State.PERCH_BLOCK); perchArrived = false; return; }
        }
        double curiosity = Config.curiosity() * FairyTraits.curiosity(trait());
        if (curiosity > 0) {
            curiosityCooldown -= (int) Math.max(1, Math.round(curiosity));
            if (curiosityCooldown <= 0) {
                curiosityCooldown = (int) ((300 + random.nextInt(900)) / Math.max(curiosity, 0.25));
                if (pickCuriosityTarget(owner)) setState(State.CURIOUS);
            }
        }
    }

    /** Mood and sparkle: low sparkle makes it slower (flyTo adds the config's speed). */
    private double baseSpeed() {
        float sp = getSparkle();
        double tired = sp < 0.1F ? 0.6 : sp < 0.25F ? 0.8 : 1.0;
        return moodSpeed() * tired;
    }

    /** The owner looks straight at it from close by. */
    private boolean isLookedAt(ServerPlayer owner, double dist) {
        if (dist > 6 || dist < 0.8) return false;
        Vec3 to = getBoundingBox().getCenter().subtract(owner.getEyePosition()).normalize();
        return owner.getLookAngle().dot(to) > 0.985 - 0.02 / dist;
    }

    private Vec3 pickWanderPoint(Vec3 center, double radius, double heightScale) {
        for (int i = 0; i < 10; i++) {
            double a = random.nextDouble() * Math.PI * 2, r = 1.2 + random.nextDouble() * (radius - 1.2);
            Vec3 p = center.add(Math.cos(a) * r, (random.nextDouble() * 1.8 - 0.6) * heightScale, Math.sin(a) * r);
            if (isFreeAt(p)) return p;
        }
        return center.add(0, 0.6, 0);
    }

    private boolean isFreeAt(Vec3 p) {
        return level().noCollision(this, getDimensions(getPose()).makeBoundingBox(p));
    }

    private void flyTo(Vec3 p, double speed) {
        speed *= Config.SPEED.get();
        if (position().distanceToSqr(p) > 9 && getNavigation().moveTo(p.x, p.y, p.z, speed)) return;
        getNavigation().stop();
        getMoveControl().setWantedPosition(p.x, p.y, p.z, speed);
    }

    /** 1.0.2: during a Big job a working fairy may fly this far from you, and hovering at her block doesn't count as stuck. */
    public static final double BIG_JOB_LEASH = 64;
    private boolean bigJobWork(ServerPlayer owner) { return state == State.WORK && FairyTraining.bigJobRunning(owner); }

    private boolean isStuck(ServerPlayer owner, double dist) {
        if (dist < Config.FOLLOW_RADIUS.get() + 3) { noProgressTicks = 0; lastProgressPos = position(); return false; }
        if (position().distanceToSqr(lastProgressPos) > 0.25) { noProgressTicks = 0; lastProgressPos = position(); return false; }
        return ++noProgressTicks > 50;
    }

    public void teleportToOwner(ServerPlayer owner) {
        Vec3 eye = owner.getEyePosition();
        Vec3 dest = null;
        for (int i = 0; i < 12 && dest == null; i++) {
            double a = random.nextDouble() * Math.PI * 2, r = 0.8 + random.nextDouble() * 1.5;
            Vec3 p = eye.add(Math.cos(a) * r, random.nextDouble() * 0.8 - 0.2, Math.sin(a) * r);
            if (isFreeAt(p)) dest = p;
        }
        if (dest == null) dest = eye.add(0, 0.4, 0);
        getNavigation().stop();
        moveTo(dest.x, dest.y, dest.z, getYRot(), getXRot());
        setDeltaMovement(Vec3.ZERO);
        noProgressTicks = 0;
        lastProgressPos = position();
        wanderTimer = 0;
        burst(ParticleTypes.END_ROD, 4);
        updateLight();
    }

    // ------------------------------------------------------------------ lantern mode

    private void tickStay() {
        if (stayPos == null) stayPos = position();
        Vec3 bob = stayPos.add(Math.sin(tickCount * 0.05) * 0.4, Math.sin(tickCount * 0.11) * 0.15, Math.cos(tickCount * 0.05) * 0.4);
        getMoveControl().setWantedPosition(bob.x, bob.y, bob.z, 0.5);
    }

    // ------------------------------------------------------------------ perching

    private boolean perchArrived;
    private int restlessAfter = 600;

    /** 0.39.0 (the S5 pick): a soft amethyst tap when she lands on your shoulder or a perch. */
    private void landTap() { playSound(FairyCompanion.SOUND_LAND.get(), 0.35F, 1.45F + random.nextFloat() * 0.15F); }

    private void tickPerchShoulder(ServerPlayer owner) {
        if (stateTicks == 1) landTap(); // stateTicks counts from 1 on her first tick in a state
        if (ownerStillTicks == 0 || owner.isShiftKeyDown() && stateTicks > 20) { setState(State.FOLLOW); return; }
        float yaw = owner.yBodyRot * Mth.DEG_TO_RAD;
        double side = 0.5, back = 0.12; // just in front of the shoulder, so it is visible from behind and from the front
        double x = owner.getX() - Math.cos(yaw) * side - Math.sin(yaw) * back;
        double z = owner.getZ() - Math.sin(yaw) * side + Math.cos(yaw) * back;
        setPos(x, owner.getY() + owner.getBbHeight() * 0.80, z);
        setDeltaMovement(Vec3.ZERO);
        if (stateTicks > restlessAfter) setState(State.FOLLOW); // gets restless eventually
    }

    private void tickPerchBlock(ServerPlayer owner) {
        if (perchPos == null || ownerStillTicks == 0 || stateTicks > restlessAfter) { setState(State.FOLLOW); return; }
        if (!perchArrived) {
            // fly there with physics off for the last stretch; travel() is pinned while perched, so move manually
            Vec3 d = perchPos.subtract(position());
            if (d.lengthSqr() < 0.01 || stateTicks > 100) { perchArrived = true; setPos(perchPos.x, perchPos.y, perchPos.z); landTap(); }
            else setPos(position().add(d.normalize().scale(Math.min(0.25, d.length()))));
        } else setPos(perchPos.x, perchPos.y, perchPos.z);
    }

    @Nullable
    private Vec3 findPerchBlock(ServerPlayer owner) {
        BlockPos c = owner.blockPosition();
        List<Vec3> spots = new ArrayList<>();
        for (BlockPos p : BlockPos.betweenClosed(c.offset(-4, -1, -4), c.offset(4, 2, 4))) {
            BlockState s = level().getBlockState(p);
            if (s.isAir() || !level().getBlockState(p.above()).isAir()) continue;
            boolean perchable = (s.is(BlockTags.FLOWERS) || s.is(BlockTags.FENCES) || s.is(BlockTags.WALLS) || s.getBlock() instanceof LanternBlock)
                    && !FairyLife.isIron(s); // fairies don't like iron
            if (!perchable) continue;
            VoxelShape shape = s.getCollisionShape(level(), p);
            double top = shape.isEmpty() ? 0.55 : Math.min(shape.max(net.minecraft.core.Direction.Axis.Y), 1.0);
            spots.add(new Vec3(p.getX() + 0.5, p.getY() + top + 0.02, p.getZ() + 0.5));
        }
        return spots.isEmpty() ? null : spots.get(random.nextInt(spots.size()));
    }

    // ------------------------------------------------------------------ celebrating

    private void tickCelebrate(ServerPlayer owner) {
        if (stateTicks > 40) { setState(State.FOLLOW); return; }
        double a = stateTicks * 0.45, r = 1.0;
        Vec3 p = owner.getEyePosition().add(Math.cos(a) * r, -0.6 + stateTicks * 0.04, Math.sin(a) * r);
        getMoveControl().setWantedPosition(p.x, p.y, p.z, 3.0);
        if (stateTicks % 3 == 0 && level() instanceof ServerLevel sl)
            cubicdreams.fairycompanion.entity.FairyFx.particles(sl, ParticleTypes.END_ROD, getX(), getY() + 0.2, getZ(), 1, 0.05, 0.05, 0.05, 0.01);
    }

    // ------------------------------------------------------------------ curiosity

    private boolean pickCuriosityTarget(ServerPlayer owner) {
        curiousEntity = null; curiousBlock = null; chestOpened = false;
        boopsLeft = 2 + random.nextInt(3);
        boopTimer = 0;
        List<Mob> mobs = level().getEntitiesOfClass(Mob.class, owner.getBoundingBox().inflate(8),
                m -> m != this && m.isAlive() && !(m instanceof Enemy) && !(m instanceof FairyEntity)
                        && (m instanceof Animal || m instanceof AbstractVillager || m instanceof AbstractGolem));
        List<BlockPos> blocks = new ArrayList<>();
        BlockPos c = owner.blockPosition();
        for (BlockPos p : BlockPos.betweenClosed(c.offset(-6, -3, -6), c.offset(6, 3, 6))) {
            BlockState s = level().getBlockState(p);
            if (s.isAir()) continue;
            boolean interesting = s.is(BlockTags.FLOWERS) || s.is(BlockTags.CROPS) || s.getBlock() instanceof LanternBlock
                    || (s.is(Blocks.CHEST) && Config.CHEST_PEEKING.get())
                    || (s.is(Tags.Blocks.ORES) && level().getBlockState(p.above()).isAir());
            if (interesting && level().getBlockState(p.above()).isAir()) blocks.add(p.immutable());
        }
        boolean preferMob = !mobs.isEmpty() && (blocks.isEmpty() || random.nextBoolean());
        if (preferMob) curiousEntity = mobs.get(random.nextInt(mobs.size()));
        else if (!blocks.isEmpty()) curiousBlock = blocks.get(random.nextInt(blocks.size()));
        return curiousEntity != null || curiousBlock != null;
    }

    private void tickCurious(ServerPlayer owner, double dist) {
        if (stateTicks > 240 || dist > Config.TELEPORT_DISTANCE.get() - 2) { setState(State.FOLLOW); return; }
        Vec3 target;
        if (curiousEntity != null) {
            if (!curiousEntity.isAlive()) { setState(State.FOLLOW); return; }
            target = curiousEntity.getEyePosition().add(0, 0.45, 0);
            if (curiousEntity instanceof Mob m) m.getLookControl().setLookAt(this, 30F, 30F);
        } else if (curiousBlock != null) {
            if (level().getBlockState(curiousBlock).isAir()) { setState(State.FOLLOW); return; }
            target = Vec3.atBottomCenterOf(curiousBlock).add(0, 1.05, 0);
        } else { setState(State.FOLLOW); return; }

        if (position().distanceToSqr(target) > 0.8) { flyTo(target, 1.3 * baseSpeed()); return; }
        if (--boopTimer > 0) { getMoveControl().setWantedPosition(target.x, target.y + 0.15, target.z, 0.6); return; }
        if (boopsLeft-- <= 0) { setState(State.FOLLOW); return; }
        boopTimer = 8 + random.nextInt(6);
        // a little dip down to "touch" it
        getMoveControl().setWantedPosition(target.x, target.y - 0.45, target.z, 1.2);
        playSound(FairyCompanion.SOUND_BOOP.get(), 0.45F, 1.4F + random.nextFloat() * 0.6F);
        if (level() instanceof ServerLevel sl) cubicdreams.fairycompanion.entity.FairyFx.particles(sl, ParticleTypes.WAX_OFF, target.x, target.y - 0.3, target.z, 2, 0.15, 0.1, 0.15, 0.0);
        if (curiousBlock != null && level().getBlockState(curiousBlock).is(Blocks.CHEST) && !chestOpened
                && ChestBlockEntity.getOpenCount(level(), curiousBlock) == 0) {
            level().blockEvent(curiousBlock, Blocks.CHEST, 1, 1); // lid animation only; inventory untouched
            level().playSound(null, curiousBlock, SoundEvents.CHEST_OPEN, SoundSource.BLOCKS, 0.3F, 1.6F);
            chestOpened = true;
        }
    }

    private void closeChestIfOpened() {
        if (!chestOpened || curiousBlock == null) return;
        chestOpened = false;
        if (!level().getBlockState(curiousBlock).is(Blocks.CHEST)) return;
        int real = ChestBlockEntity.getOpenCount(level(), curiousBlock); // keep it open if a player opened it meanwhile
        level().blockEvent(curiousBlock, Blocks.CHEST, 1, real);
        if (real == 0) level().playSound(null, curiousBlock, SoundEvents.CHEST_CLOSE, SoundSource.BLOCKS, 0.3F, 1.6F);
    }

    // ------------------------------------------------------------------ stage 2 abilities

    private void tryAbilities(ServerPlayer owner) {
        FairyData data = owner.getData(FairyCompanion.FAIRY_DATA);
        // treasure first: it's rare and quick, and fetching or dark spots shouldn't crowd it out
        if (tickCount % 40 == 5 && treasureCooldown <= 0 && Config.TREASURE_SENSE.get() && data.has(FairyTree.Ability.TREASURE_SENSE)) {
            if (findTreasure(owner)) { setState(State.POINT); return; }
        }
        if (tickCount % 10 == 0 && Config.DARK_SPOTS.get() && holdsLight(owner) && data.has(FairyTree.Ability.DARK_SPOTS)) {
            startDark(owner);
            return;
        }
        if (tickCount % 20 == 0 && fetchCooldown <= 0 && Config.FETCH.get() && data.has(FairyTree.Ability.FETCH)) {
            var item = findFetchable(owner);
            if (item != null) { fetchTarget = item; fetchChest = null; setState(State.FETCH); return; }
            fetchCooldown = 20;
        }
    }

    /** Seconds between fetches at her Companion tier: tier 1 fetches only now and then. */
    private int fetchPause() { return (int) Math.round(20 * Config.byTier(Config.FETCH_SECONDS.get(), tier(FairyTree.Branch.COMPANION))); }

    // ---- warnings (called by FairyManager)

    /** Flies in front of the owner's face, flashes and chimes; the message goes to the action bar. */
    public void alert(ServerPlayer owner, Component message) {
        owner.displayClientMessage(FairyVoice.msg("message.cubicdreams_fairy_companion.says", getDisplayName(), message), true);
        flashColor(ALERT_HAZARD);
        if (state == State.STAY || state == State.GUIDE) { playSound(FairyCompanion.SOUND_ALERT.get(), 0.8F, 1.5F); return; }
        alertsLeft = 3;
        setState(State.ALERT);
    }

    private void tickAlert(ServerPlayer owner) {
        Vec3 front = owner.getEyePosition().add(owner.getLookAngle().scale(1.3)).add(0, 0.1, 0);
        getMoveControl().setWantedPosition(front.x, front.y, front.z, 3.0 * Config.SPEED.get());
        if (stateTicks % 12 == 1 && alertsLeft-- > 0) {
            playSound(FairyCompanion.SOUND_ALERT.get(), 0.8F, 1.5F + (3 - alertsLeft) * 0.15F);
            burst(ParticleTypes.ELECTRIC_SPARK, 10);
        }
        if (stateTicks > 45) setState(State.FOLLOW);
    }

    // ---- treasure sense

    private boolean findTreasure(ServerPlayer owner) {
        int r = Config.TREASURE_RADIUS.get();
        List<TagKey<net.minecraft.world.level.block.Block>> tags = new ArrayList<>();
        for (String t : Config.TREASURE_ORES.get()) {
            ResourceLocation rl = ResourceLocation.tryParse(t);
            if (rl != null) tags.add(TagKey.create(Registries.BLOCK, rl));
        }
        BlockPos c = owner.blockPosition();
        BlockPos best = null;
        double bestD = Double.MAX_VALUE;
        for (BlockPos p : BlockPos.betweenClosed(c.offset(-r, -r, -r), c.offset(r, r, r))) {
            if (pointedAlready.contains(p.asLong())) continue;
            BlockState s = level().getBlockState(p);
            if (s.isAir()) continue;
            boolean found = false;
            for (TagKey<net.minecraft.world.level.block.Block> tag : tags) if (s.is(tag)) { found = true; break; }
            if (!found && (s.hasBlockEntity() || s.is(TREASURE))) found = isLootContainer(p, s);
            if (!found) continue;
            double d = p.distSqr(c);
            if (d < bestD) { bestD = d; best = p.immutable(); }
        }
        if (best == null) { treasureCooldown = 40; return false; }
        pointBlock = best;
        pointedAlready.add(best.asLong());
        if (pointedAlready.size() > 256) pointedAlready.remove(pointedAlready.iterator().next());
        pointSpot = approachSpot(owner.getEyePosition(), Vec3.atCenterOf(best));
        treasureCooldown = 200;
        BlockState s = level().getBlockState(best);
        Component what = (s.hasBlockEntity() || s.is(TREASURE)) && isLootContainer(best, s)
                ? FairyVoice.msg("message.cubicdreams_fairy_companion.loot", s.getBlock().getName())
                : s.getBlock().getName();
        owner.displayClientMessage(FairyVoice.msg("message.cubicdreams_fairy_companion.senses", getDisplayName(), what), true);
        flashColor(ALERT_FIND);
        FairyManager.jobXp(owner, 2);
        if (Config.HIGHLIGHT.get()) {
            cubicdreams.fairycompanion.net.HighlightPayload.send(owner, cubicdreams.fairycompanion.net.HighlightPayload.OUTLINE, ALERT_FIND,
                    Config.HIGHLIGHT_SECONDS.get() * 20, connected(best, s, 64));
            FairyTrails.toBlock(owner, best, ALERT_FIND, Config.HIGHLIGHT_SECONDS.get() * 20);
        }
        return true;
    }

    /**
     * A container whose loot has not been rolled yet (vanilla loot chests, barrels, etc.), or any block from the Lootr mod
     * (ATM10 turns generated loot chests into Lootr chests, which give every player their own loot).
 */
    public static final TagKey<net.minecraft.world.level.block.Block> TREASURE = TagKey.create(Registries.BLOCK, FairyCompanion.id("treasure"));

    private boolean isLootContainer(BlockPos p, BlockState s) {
        ResourceLocation id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock());
        if ("lootr".equals(id.getNamespace()) && (id.getPath().contains("chest") || id.getPath().contains("barrel") || id.getPath().contains("shulker"))) return true;
        if (s.is(TREASURE)) return true; // urns and the like (block tag cubicdreams_fairy_companion:treasure)
        // chests, barrels, and also decorated pots and other containers that use vanilla loot tables
        return level().getBlockEntity(p) instanceof net.minecraft.world.RandomizableContainer rc && rc.getLootTable() != null;
    }

    /** The free spot closest to the target along the line from the owner's eyes (the target itself may be buried in rock). */
    public Vec3 approachSpot(Vec3 from, Vec3 target) {
        Vec3 d = target.subtract(from);
        double len = d.length();
        Vec3 dir = d.normalize();
        Vec3 last = from;
        for (double t = 0.5; t < len - 0.9; t += 0.4) {
            Vec3 p = from.add(dir.scale(t));
            if (!isFreeAt(p)) break;
            last = p;
        }
        return last;
    }

    /** Explorer's Find: flies to point at a block it was asked to find, outlining it (and the vein it belongs to). */
    public void pointTo(ServerPlayer owner, BlockPos at, Component what) {
        pointBlock = at;
        pointSpot = approachSpot(owner.getEyePosition(), Vec3.atCenterOf(at));
        owner.displayClientMessage(FairyVoice.msg("message.cubicdreams_fairy_companion.senses", getDisplayName(), what), true);
        flashColor(ALERT_FIND);
        highlightVein(owner, at);
        FairyTrails.toBlock(owner, at, ALERT_FIND, Config.HIGHLIGHT_SECONDS.get() * 20);

        if (canWork() || state == State.POINT || state == State.WORK) setState(State.POINT);
    }

    /** Outlines the block and the same blocks touching it, for the owner only. */
    public void highlightVein(ServerPlayer owner, BlockPos at) {
        cubicdreams.fairycompanion.net.HighlightPayload.send(owner, cubicdreams.fairycompanion.net.HighlightPayload.OUTLINE, ALERT_FIND,
                Config.HIGHLIGHT_SECONDS.get() * 20, connected(at, level().getBlockState(at), 64));
    }

    public java.util.Optional<BlockPos> getPointBlock() { return java.util.Optional.ofNullable(state == State.POINT ? pointBlock : null); }

    private void tickPoint(ServerPlayer owner) {
        if (pointBlock == null || pointSpot == null || stateTicks > 100) { setState(State.FOLLOW); return; }
        Vec3 bob = pointSpot.add(0, Math.sin(stateTicks * 0.3) * 0.15, 0);
        flyTo(bob, 1.6);
        if (stateTicks % 15 == 5) {
            playSound(FairyCompanion.SOUND_DISCOVER.get(), 0.7F, 1.6F + (stateTicks / 15) * 0.1F);
            if (level() instanceof ServerLevel sl) {
                Vec3 to = Vec3.atCenterOf(pointBlock);
                Vec3 step = to.subtract(position()).scale(1 / 6.0);
                for (int i = 1; i <= 6; i++) {
                    Vec3 p = position().add(step.scale(i));
                    cubicdreams.fairycompanion.entity.FairyFx.particles(sl, ParticleTypes.END_ROD, p.x, p.y, p.z, 1, 0, 0, 0, 0);
                }
            }
        }
    }

    // ---- stage 3: highlighting helper

    /** The block and the same blocks touching it (an ore vein), up to {@code max}. */
    private List<BlockPos> connected(BlockPos start, BlockState s, int max) {
        List<BlockPos> out = new ArrayList<>();
        java.util.ArrayDeque<BlockPos> queue = new java.util.ArrayDeque<>(List.of(start));
        java.util.HashSet<BlockPos> seen = new java.util.HashSet<>(List.of(start));
        while (!queue.isEmpty() && out.size() < max) {
            BlockPos p = queue.poll();
            out.add(p);
            if (s.hasBlockEntity()) break; // a chest is just itself (double chests are fine as one box)
            for (BlockPos n : BlockPos.betweenClosed(p.offset(-1, -1, -1), p.offset(1, 1, 1))) {
                if (seen.size() > max * 4) break;
                BlockPos im = n.immutable();
                if (seen.add(im) && level().getBlockState(im).is(s.getBlock())) {
                    queue.add(im);
                    pointedAlready.add(im.asLong()); // don't announce the rest of the vein one by one
                }
            }
        }
        return out;
    }

    // ---- stage 3: hazard warnings (called by FairyManager)

    /** Resting: following, perched or staying, not working on anything (fairy circles restore her faster). */
    public boolean isResting() { return !isStopped() && (state == State.FOLLOW || state == State.PERCH_SHOULDER || state == State.PERCH_BLOCK || state == State.STAY); }

    public boolean isBusyForHazard() { return state == State.STAY || state == State.GUIDE; }

    private long hazardHoldUntil;
    private double hazardDistance;

    /**
     * Keeps it over a danger while the owner is near (FairyManager renews this every few ticks; it lets go when renewals stop).
     * The closer the owner, the more urgent it gets.
 */
    public void holdHazard(BlockPos block, double ownerDistance) {
        hazardHoldUntil = level().getGameTime() + 15;
        hazardDistance = ownerDistance;
        if (isStopped() || state == State.STAY || state == State.GUIDE) return;
        if (state != State.HAZARD || !block.equals(hazardBlock)) {
            dropCarried();
            hazardBlock = block.immutable();
            Vec3 above = Vec3.atCenterOf(block).add(0, 1.2, 0);
            ServerPlayer owner = getOwner();
            hazardSpot = isFreeAt(above) || owner == null ? above : approachSpot(owner.getEyePosition(), Vec3.atCenterOf(block));
            if (state != State.HAZARD) setState(State.HAZARD);
        }
    }

    /** Flies to the hazard and hovers over it, flashing warm sparks, so you can see where the danger is. */
    public void warnHazard(ServerPlayer owner, BlockPos block, Component message) {
        cubicdreams.fairycompanion.FairyLog.log(owner, "hazard", "%s at %d,%d,%d (you at %d,%d,%d)", message.getString(), block.getX(), block.getY(), block.getZ(), owner.getBlockX(), owner.getBlockY(), owner.getBlockZ());
        owner.displayClientMessage(FairyVoice.msg("message.cubicdreams_fairy_companion.says", getDisplayName(), message), true);
        playSound(FairyCompanion.SOUND_ALERT.get(), 0.9F, 1.2F);
        flashColor(ALERT_HAZARD);
        holdHazard(block, Math.sqrt(block.distToCenterSqr(owner.position())));
    }

    @Nullable public BlockPos getHazardBlock() { return state == State.HAZARD ? hazardBlock : null; }

    private void tickHazard(ServerPlayer owner) {
        if (hazardSpot == null || level().getGameTime() > hazardHoldUntil) { hazardBlock = null; setState(State.FOLLOW); return; }
        flyTo(hazardSpot.add(0, Math.sin(stateTicks * 0.5) * 0.1, 0), 3.0);
        if (stateTicks % 40 == 0) flashColor(ALERT_HAZARD); // stays yellow while it watches
        // closer means more urgent: more sparks, and a chime that quickens from every 4 s (far) to every second (right beside it)
        int every = hazardDistance < 2 ? 3 : hazardDistance < 4 ? 6 : 10;
        int chime = hazardDistance < 2 ? 20 : hazardDistance < 4 ? 40 : 80;
        if (stateTicks % every == 0 && level() instanceof ServerLevel sl)
            FairyFx.alertDust(sl, ALERT_HAZARD, 1.0F, getX(), getY() + 0.1, getZ(), 6, 0.2, 0.2, 0.2);
        if (stateTicks % chime == 0) playSound(FairyCompanion.SOUND_ALERT.get(), 0.5F, 1.3F);
    }

    // ---- stage 4: monster warnings (called by FairyManager)

    /** Busy with something it shouldn't drop for a monster warning (it still chimes and speaks). */
    public boolean canFlyToMonster() {
        return state != State.STAY && state != State.GUIDE && state != State.HAZARD && state != State.MONSTER;
    }

    /** Chimes, names the monster above the hotbar and hovers over it for a couple of seconds, scattering dust in its colour. */
    public void warnMonster(ServerPlayer owner, LivingEntity mob, Component message, boolean urgent) {
        cubicdreams.fairycompanion.FairyLog.log(owner, "warn", "%s (%s)", message.getString(), cubicdreams.fairycompanion.FairyLog.at(mob, owner));
        owner.displayClientMessage(FairyVoice.msg("message.cubicdreams_fairy_companion.says", getDisplayName(), message), true);
        playSound(FairyCompanion.SOUND_ALERT.get(), urgent ? 1.0F : 0.8F, urgent ? 1.9F : 1.4F);
        flashColor(ALERT_MONSTER);
        if (!canFlyToMonster() || isStopped() || keepsFetching(mob)) return;
        dropCarried();
        monster = mob;
        monsterHoldUntil = level().getGameTime() + 160; // 0.24.0: until you turn to it, at most 8 s (was 2.5 s)
        warnUntilSeen = true;
        setState(State.MONSTER);
        jitteryTicks = Math.max(jitteryTicks, 100);
    }

    /** Whether FairyCombat may send it after a monster now (not while staying, guiding, warning about a hazard or stopped). */
    public boolean canEngage() {
        return !isStopped() && state != State.STAY && state != State.GUIDE && state != State.HAZARD;
    }

    /**
     * Pester (Combat): hover over this monster. FairyCombat calls it every half second while the fight lasts; without a renewal
     * the fairy gives up after a moment and comes back.
 */
    public void engage(LivingEntity mob) {
        if (!canEngage() || keepsFetching(mob)) return;
        long now = level().getGameTime();
        if (state != State.MONSTER || monster != mob) {
            dropCarried();
            monster = mob;
            warnUntilSeen = false;
            if (state != State.MONSTER) setState(State.MONSTER);
        }

        monsterHoldUntil = Math.max(monsterHoldUntil, now + 15);
        jitteryTicks = Math.max(jitteryTicks, 40);
    }

    /** 0.39.1 (play test): a monster further than this from you doesn't pull her off an item she's fetching or carrying. */
    public static final double FETCH_FOCUS = 8;
    private boolean keepsFetching(LivingEntity mob) {
        ServerPlayer o = getOwner();
        return state == State.FETCH && o != null && mob.distanceToSqr(o) > FETCH_FOCUS * FETCH_FOCUS;
    }

    @Nullable public LivingEntity getMonster() { return state == State.MONSTER ? monster : null; }

    /** A monster warning (not a fight): she lets go a second after you turn to look at it. */
    private boolean warnUntilSeen;
    /** Ticks left of darting into a monster for a poke. */
    private int pokeTicks;


    private static boolean looksAt(ServerPlayer p, LivingEntity m) {
        Vec3 to = m.getEyePosition().subtract(p.getEyePosition());
        return to.lengthSqr() > 1.0E-4 && p.getLookAngle().dot(to.normalize()) > 0.85;
    }

    private void tickMonster(ServerPlayer owner) {
        LivingEntity m = monster;
        if (m == null || !m.isAlive() || level().getGameTime() > monsterHoldUntil || m.distanceToSqr(owner) > 40 * 40) {
            if (m != null) FairyTrails.stopEntity(owner, m);
            monster = null; warnUntilSeen = false; setState(State.FOLLOW); return;
        }
        if (warnUntilSeen && looksAt(owner, m)) { warnUntilSeen = false; monsterHoldUntil = Math.min(monsterHoldUntil, level().getGameTime() + 20); }
        if (pokeTicks > 0) { pokeTicks--; flyTo(m.position().add(0, m.getBbHeight() * 0.6, 0), 4.0); return; } // darting in for a poke

        if (stateTicks % 40 == 0) flashColor(ALERT_MONSTER); // red for as long as it's busy with a monster
        Vec3 over = m.position().add(0, m.getBbHeight() + 0.7 + Math.sin(stateTicks * 0.4) * 0.15, 0);
        flyTo(isFreeAt(over) ? over : approachSpot(owner.getEyePosition(), m.getEyePosition()), 3.2);
        if (stateTicks % 4 == 0 && level() instanceof ServerLevel sl) {
            FairyFx.alertDust(sl, ALERT_MONSTER, 1.2F, m.getX(), m.getY() + m.getBbHeight() * 0.6, m.getZ(), 4,
                    m.getBbWidth() * 0.5, m.getBbHeight() * 0.35, m.getBbWidth() * 0.5);
            if (stateTicks % 16 == 0) playSound(FairyCompanion.SOUND_ALERT.get(), 0.6F, 1.5F);
        }
    }

    // ---- stage 5: spells (cast by FairySpells) and harvesting

    public enum Spell { HEAL, SHIELD, ZAP, LIFT, FIZZLE, LURE, CHARM, WHISK, RING, HEARTS, POKE, PUSH }

    /** The visible part of a spell: a stream of sparkles from the fairy to the target, a burst there and a sound. */
    /** A sparkle trail from her to a block (a light she makes, a block she points at), with a soft chime. */
    public void castOnBlock(BlockPos at) {
        if (!(level() instanceof ServerLevel sl)) return;
        int c = getColor();
        Vector3f rgb = new Vector3f(((c >> 16) & 255) / 255F, ((c >> 8) & 255) / 255F, (c & 255) / 255F);
        Vec3 from = position().add(0, 0.15, 0), to = Vec3.atCenterOf(at);
        Vec3 step = to.subtract(from).scale(1 / 8.0);
        for (int i = 1; i <= 8; i++) { Vec3 q = from.add(step.scale(i)); cubicdreams.fairycompanion.entity.FairyFx.particles(sl, new DustParticleOptions(rgb, 0.7F), q.x, q.y, q.z, 1, 0.02, 0.02, 0.02, 0); }
        cubicdreams.fairycompanion.entity.FairyFx.particles(sl, ParticleTypes.END_ROD, to.x, to.y, to.z, 6, 0.2, 0.2, 0.2, 0.02);
        playSound(FairyCompanion.SOUND_CHIME.get(), 0.4F, 1.7F + random.nextFloat() * 0.2F);
    }

    public void castOn(LivingEntity target, Spell spell) {
        if (!(level() instanceof ServerLevel sl)) return;
        int c = getColor();
        Vector3f rgb = spell == Spell.ZAP ? new Vector3f(1F, 0.95F, 0.6F) : new Vector3f(((c >> 16) & 255) / 255F, ((c >> 8) & 255) / 255F, (c & 255) / 255F);
        Vec3 from = position().add(0, 0.15, 0), to = target.position().add(0, target.getBbHeight() * 0.6, 0);
        Vec3 step = to.subtract(from).scale(1 / 10.0);
        if (spell != Spell.POKE) for (int i = 1; i <= 10; i++) { // a poke is her own body, no sparkles between
            Vec3 p = from.add(step.scale(i));
            cubicdreams.fairycompanion.entity.FairyFx.particles(sl, new DustParticleOptions(rgb, 0.8F), p.x, p.y, p.z, 1, 0.02, 0.02, 0.02, 0);
        }
        switch (spell) {
            case POKE -> { // she darts in and bumps it (0.24.0)
                pokeTicks = 6;
                cubicdreams.fairycompanion.entity.FairyFx.particles(sl, ParticleTypes.CRIT, to.x, to.y, to.z, 6, 0.2, 0.2, 0.2, 0.15);
                playSound(FairyCompanion.SOUND_BOOP.get(), 0.7F, 1.3F + random.nextFloat() * 0.4F);
            }
            case PUSH -> { // Meddle: a shove you can see and hear
                cubicdreams.fairycompanion.entity.FairyFx.particles(sl, ParticleTypes.POOF, to.x, to.y, to.z, 12, 0.3, 0.3, 0.3, 0.05);
                cubicdreams.fairycompanion.entity.FairyFx.particles(sl, new DustParticleOptions(rgb, 1.2F), to.x, to.y, to.z, 10, 0.4, 0.4, 0.4, 0);
                playSound(FairyCompanion.SOUND_BOOP.get(), 1.0F, 0.9F);
            }
            case HEAL -> {
                cubicdreams.fairycompanion.entity.FairyFx.particles(sl, ParticleTypes.HEART, to.x, to.y + 0.3, to.z, 4, 0.3, 0.3, 0.3, 0);
                playSound(FairyCompanion.SOUND_HEAL.get(), 0.9F, 1.3F);
                happyTicks = Math.max(happyTicks, 60);
            }
            case SHIELD -> {
                cubicdreams.fairycompanion.entity.FairyFx.particles(sl, ParticleTypes.END_ROD, to.x, to.y, to.z, 16, 0.5, 0.6, 0.5, 0.02);
                playSound(FairyCompanion.SOUND_SHIELD.get(), 0.5F, 1.8F);
            }
            case ZAP -> {
                cubicdreams.fairycompanion.entity.FairyFx.particles(sl, ParticleTypes.ELECTRIC_SPARK, to.x, to.y, to.z, 12, 0.25, 0.3, 0.25, 0.1);
                playSound(FairyCompanion.SOUND_ZAP.get(), 0.8F, 1.6F + random.nextFloat() * 0.3F);
                jitteryTicks = Math.max(jitteryTicks, 60);
            }
            case LIFT -> { // thistledown: a puff of white fluff under it
                cubicdreams.fairycompanion.entity.FairyFx.particles(sl, ParticleTypes.WHITE_ASH, to.x, target.getY() + 0.1, to.z, 30, 0.5, 0.2, 0.5, 0.02);
                cubicdreams.fairycompanion.entity.FairyFx.particles(sl, ParticleTypes.CLOUD, to.x, target.getY() + 0.1, to.z, 6, 0.3, 0.05, 0.3, 0.01);
                playSound(FairyCompanion.SOUND_WEE.get(), 0.6F, 1.5F + random.nextFloat() * 0.3F);
            }
            case FIZZLE -> {
                cubicdreams.fairycompanion.entity.FairyFx.particles(sl, ParticleTypes.LARGE_SMOKE, to.x, to.y, to.z, 10, 0.3, 0.3, 0.3, 0.02);
                playSound(FairyCompanion.SOUND_FIZZLE.get(), 0.9F, 0.9F);
            }
            case LURE -> {
                cubicdreams.fairycompanion.entity.FairyFx.particles(sl, ParticleTypes.NOTE, to.x, to.y + 0.6, to.z, 3, 0.3, 0.2, 0.3, random.nextDouble());
                playSound(FairyCompanion.SOUND_GIGGLE.get(), 0.7F, 1.6F);
            }
            case CHARM -> { // glamour: confused, it turns on another monster
                cubicdreams.fairycompanion.entity.FairyFx.particles(sl, ParticleTypes.WITCH, to.x, to.y + 0.3, to.z, 16, 0.3, 0.4, 0.3, 0.05);
                playSound(FairyCompanion.SOUND_GIGGLE.get(), 0.8F, 1.2F);
            }
            case WHISK -> {
                cubicdreams.fairycompanion.entity.FairyFx.particles(sl, ParticleTypes.PORTAL, to.x, to.y, to.z, 40, 0.4, 0.6, 0.4, 0.3);
                playSound(FairyCompanion.SOUND_WEE.get(), 0.9F, 1.0F);
            }
            case RING -> playSound(FairyCompanion.SOUND_CHIME.get(), 1.0F, 0.8F);
            case HEARTS -> {
                cubicdreams.fairycompanion.entity.FairyFx.particles(sl, ParticleTypes.CHERRY_LEAVES, to.x, to.y, to.z, 20, 0.5, 0.6, 0.5, 0.0);
                playSound(FairyCompanion.SOUND_SHIELD.get(), 0.5F, 1.4F);
            }
        }
    }

    /** The big moment: a burst of light in its colour and totem sparks around the player, then a little celebration. */
    public void revived(ServerPlayer owner) {
        if (!(level() instanceof ServerLevel sl)) return;
        teleportToOwner(owner);
        int c = getColor();
        Vector3f rgb = new Vector3f(((c >> 16) & 255) / 255F, ((c >> 8) & 255) / 255F, (c & 255) / 255F);
        cubicdreams.fairycompanion.entity.FairyFx.particles(sl, ParticleTypes.TOTEM_OF_UNDYING, owner.getX(), owner.getY() + 1, owner.getZ(), 60, 0.6, 0.8, 0.6, 0.4);
        cubicdreams.fairycompanion.entity.FairyFx.particles(sl, new DustParticleOptions(rgb, 1.5F), owner.getX(), owner.getY() + 1, owner.getZ(), 40, 0.8, 1.0, 0.8, 0);
        sl.playSound(null, owner.blockPosition(), FairyCompanion.SOUND_REVIVE.get(), SoundSource.PLAYERS, 1.0F, 1.0F); // 0.35.0: the sunrise swell (ClientSfx), no totem
        react(Reaction.LEVEL_UP);
    }

    private void tickHarvest(ServerPlayer owner) {
        if (harvestPos == null || stateTicks > 100) { setState(State.FOLLOW); return; }
        Vec3 over = Vec3.atBottomCenterOf(harvestPos).add(0, 0.9, 0);
        flyTo(over, 1.6 * baseSpeed());
        if (position().distanceToSqr(over) < 0.6) {
            harvest(harvestPos);
            harvestPos = null;
            setState(State.FOLLOW);
        }
    }

    /**
     * Ripe for farm help: a fully grown crop (vanilla or modded), and from 0.27.0 (companion.moreCrops) ripe nether wart, cocoa
     * and sweet berry bushes.
 */
    public static boolean ripe(BlockState s) {
        if (s.getBlock() instanceof net.minecraft.world.level.block.CropBlock crop) return crop.isMaxAge(s);
        if (!Config.MORE_CROPS.get()) return false;
        if (s.is(Blocks.NETHER_WART)) return s.getValue(net.minecraft.world.level.block.NetherWartBlock.AGE) >= 3;
        if (s.is(Blocks.COCOA)) return s.getValue(net.minecraft.world.level.block.CocoaBlock.AGE) >= 2;
        if (s.is(Blocks.SWEET_BERRY_BUSH)) return s.getValue(net.minecraft.world.level.block.SweetBerryBushBlock.AGE) >= 3;
        return false;
    }

    /** A failed roll leaves the mature plant intact. Never spend the owner's supplies. */
    public boolean harvest(BlockPos pos) {
        if (!(level() instanceof ServerLevel sl) || !sl.isLoaded(pos)) return false;
        BlockState s = sl.getBlockState(pos);
        if (!ripe(s) || s.is(FairyTraining.NEVER_TOUCH) || s.hasBlockEntity()) return false;
        if (s.is(Blocks.SWEET_BERRY_BUSH)) {
            var picked = s.setValue(net.minecraft.world.level.block.SweetBerryBushBlock.AGE, 1);
            if (!sl.setBlock(pos, picked, 2)) return false;
            Block.popResource(sl, pos, new ItemStack(Items.SWEET_BERRIES, 2 + random.nextInt(2)));
            sl.playSound(null, pos, SoundEvents.SWEET_BERRY_BUSH_PICK_BERRIES, SoundSource.BLOCKS, 1.0F, 0.8F + random.nextFloat() * 0.4F);
        } else {
            BlockState young;
            ItemStack seed;
            if (s.getBlock() instanceof CropBlock crop) {
                young = crop.getStateForAge(0);
                seed = crop.getCloneItemStack(sl, pos, s);
            } else if (s.is(Blocks.COCOA)) {
                young = s.setValue(net.minecraft.world.level.block.CocoaBlock.AGE, 0);
                seed = new ItemStack(Items.COCOA_BEANS);
            } else {
                young = s.setValue(net.minecraft.world.level.block.NetherWartBlock.AGE, 0);
                seed = new ItemStack(Items.NETHER_WART);
            }
            if (seed.isEmpty() || !young.is(s.getBlock()) || !young.canSurvive(sl, pos)) return false;
            var drops = Block.getDrops(s, sl, pos, null, this, ItemStack.EMPTY);
            var reserved = drops.stream().filter(d -> !d.isEmpty() && ItemStack.isSameItem(d, seed)).findFirst();
            if (reserved.isEmpty() || sl.getBlockState(pos) != s || !sl.setBlock(pos, young, 3)) return false;
            reserved.get().shrink(1);
            sl.levelEvent(2001, pos, Block.getId(s));
            for (ItemStack d : drops) if (!d.isEmpty()) Block.popResource(sl, pos, d);
        }
        playSound(FairyCompanion.SOUND_BOOP.get(), 0.5F, 1.9F);
        return true;
    }

    // ---- stage 3: dark-spot finder

    /** A block item that gives off at least torch-like light, in either hand. */
    public static boolean holdsLight(Player p) {
        for (InteractionHand h : InteractionHand.values()) {
            if (p.getItemInHand(h).getItem() instanceof net.minecraft.world.item.BlockItem bi
                    && bi.getBlock().defaultBlockState().getLightEmission() >= 10) return true;
        }
        return false;
    }

    public List<BlockPos> getDarkSpots() { return darkSpots; }

    private void startDark(ServerPlayer owner) {
        darkSpots = List.of();
        darkFoundAny = false;
        darkScanIn = 12; // give the light engine time to forget the fairy's own glow
        setState(State.DARK);
        updateLight(); // dims now
    }

    private void tickDark(ServerPlayer owner) {
        if (!holdsLight(owner) || !Config.DARK_SPOTS.get()) {
            cubicdreams.fairycompanion.net.HighlightPayload.send(owner, cubicdreams.fairycompanion.net.HighlightPayload.FLOOR, getColor(), 1, List.of());
            darkSpots = List.of();
            setState(State.FOLLOW);
            return;
        }
        if (--darkScanIn <= 0) {
            darkScanIn = 30;
            darkSpots = findDarkSpots(owner, Config.DARK_SPOT_RADIUS.get(), 64);
            cubicdreams.fairycompanion.net.HighlightPayload.send(owner, cubicdreams.fairycompanion.net.HighlightPayload.FLOOR, getColor(), 50, darkSpots);
            if (!darkSpots.isEmpty() && !darkFoundAny) {
                darkFoundAny = true;
                owner.displayClientMessage(FairyVoice.msg("message.cubicdreams_fairy_companion.dark_spots", getDisplayName(), darkSpots.size()), true);
            } else if (darkSpots.isEmpty() && darkFoundAny) {
                darkFoundAny = false;
                owner.displayClientMessage(FairyVoice.msg(this, "message.cubicdreams_fairy_companion.all_lit", getDisplayName()), true);
                playSound(FairyCompanion.SOUND_HAPPY.get(), 0.6F, 1.4F);
            }
        }
        Vec3 target = darkSpots.isEmpty() ? null : Vec3.atBottomCenterOf(darkSpots.get(0)).add(0, 0.6 + Math.sin(stateTicks * 0.2) * 0.1, 0);
        if (target == null || target.distanceToSqr(owner.position()) > 10 * 10) {
            // nothing to show (or too far): hover beside the owner's head, dimmed, without wandering off into other states
            double a = stateTicks * 0.05;
            target = owner.getEyePosition().add(Math.cos(a) * 1.2, 0.3, Math.sin(a) * 1.2);
        }
        flyTo(target, 1.4);
    }

    /**
     * Air spaces where a zombie-sized monster could spawn right now: a spawnable floor, room for two blocks, and dark enough by
     * the same rules monsters use (block light at or below the dimension's limit, and overall light at or below the most the
     * dimension ever allows). Nearest first.
 */
    public List<BlockPos> findDarkSpots(ServerPlayer owner, int r, int max) {
        Level lv = level();
        var dt = lv.dimensionType();
        int blockLimit = dt.monsterSpawnBlockLightLimit();
        int rawMax = dt.monsterSpawnLightTest().getMaxValue();
        BlockPos c = owner.blockPosition();
        List<BlockPos> out = new ArrayList<>();
        for (BlockPos p : BlockPos.betweenClosed(c.offset(-r, -6, -r), c.offset(r, 6, r))) {
            BlockState here = lv.getBlockState(p);
            if (!net.minecraft.world.level.NaturalSpawner.isValidEmptySpawnBlock(lv, p, here, here.getFluidState(), EntityType.ZOMBIE)) continue;
            BlockPos below = p.below();
            if (!lv.getBlockState(below).isValidSpawn(lv, below, EntityType.ZOMBIE)) continue;
            BlockPos up = p.above();
            BlockState upState = lv.getBlockState(up);
            if (!net.minecraft.world.level.NaturalSpawner.isValidEmptySpawnBlock(lv, up, upState, upState.getFluidState(), EntityType.ZOMBIE)) continue;
            if (blockLimit < 15 && lv.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, p) > blockLimit) continue;
            if (lv.getMaxLocalRawBrightness(p) > rawMax) continue;
            out.add(p.immutable());
        }
        out.sort(java.util.Comparator.comparingDouble(p -> p.distSqr(c)));
        return out.size() > max ? List.copyOf(out.subList(0, max)) : out;
    }

    // ---- stage 3: item fetching

    public ItemStack displayedItem() {
        ItemStack cargo = getCarried();
        return cargo.isEmpty() ? entityData.get(TRIP_PREVIEW) : cargo;
    }

    void previewTrip(ItemStack reward) {
        if (!ItemStack.isSameItemSameComponents(entityData.get(TRIP_PREVIEW), reward))
            entityData.set(TRIP_PREVIEW, reward.isEmpty() ? ItemStack.EMPTY : reward.copyWithCount(1));
    }

    public ItemStack getCarried() { return entityData.get(CARRIED); }
    public void setCarried(ItemStack s) { entityData.set(CARRIED, s); }

    /**
     * An item lying still on the ground near the owner, out of their reach: not thrown by a player, not meant for someone else,
     * not riding a stream (so item farms and sorting lines are left alone) and not on the ignore list. Items bobbing in still water
     * (a pond, a swamp) count as lying still.
 */
    @Nullable
    public net.minecraft.world.entity.item.ItemEntity findFetchable(ServerPlayer owner) {
        int r = (int) Config.byTier(Config.FETCH_RADIUS.get(), tier(FairyTree.Branch.COMPANION));
        List<String> ignore = owner.getData(FairyCompanion.FAIRY_DATA).ignore();
        // saplings, small flowers and seeds are left a while for a fairy with Planting (Companion 2) to plant them (she only brings them if none can)
        boolean planter = planterOut(owner);
        List<net.minecraft.world.entity.item.ItemEntity> items = level().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                owner.getBoundingBox().inflate(r), it -> it.isAlive() && !it.hasPickUpDelay() && resting(it)
                        && it.getDeltaMovement().horizontalDistanceSqr() < 1.0E-4 && it.getAge() > 20
                        && it.getOwner() == null && (it.getTarget() == null || it.getTarget().equals(owner.getUUID()))
                        && it.distanceToSqr(owner) > 3 * 3 && !gaveUpOn(it, owner)
                        && !(planter && it.getAge() < SAPLING_WAIT && FairyTraining.plantableItem(it.getItem()) && leftForPlanting(it))
                        && !ignore.contains(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(it.getItem().getItem()).toString())
                        && !FairyWishes.isIron(it.getItem()) // 0.39.1: she won't touch iron
                        && level().getBlockState(it.blockPosition()).getBlock() != Blocks.HOPPER
                        && level().getBlockState(it.blockPosition().below()).getBlock() != Blocks.HOPPER);
        net.minecraft.world.entity.item.ItemEntity best = null;
        for (var it : items) if (best == null || it.distanceToSqr(owner) < best.distanceToSqr(owner)) best = it;
        if (best == null && tickCount % 100 == 0) { // 0.40.0 (sweep): she sneezes once at iron lying about
            var iron = level().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, owner.getBoundingBox().inflate(r),
                    it -> it.isAlive() && it.onGround() && FairyWishes.isIron(it.getItem()) && ironSneezed.add(it.getUUID()));
            if (!iron.isEmpty() && level() instanceof ServerLevel sl) {
                FairyFx.particles(sl, ParticleTypes.SNEEZE, getX(), getY() + 0.15, getZ(), 4, 0.05, 0.05, 0.05, 0.02);
                playSound(net.minecraft.sounds.SoundEvents.PANDA_SNEEZE, 0.4F, 1.9F);
                if (ironSneezed.size() > 64) ironSneezed.clear();
            }
        }
        if (cubicdreams.fairycompanion.FairyLog.on()) {
            if (best != null) cubicdreams.fairycompanion.FairyLog.log(owner, "fetch", "going for %s x%d (%s)", net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(best.getItem().getItem()), best.getItem().getCount(), cubicdreams.fairycompanion.FairyLog.at(best, owner));
            else for (var it : level().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, owner.getBoundingBox().inflate(r + 6), net.minecraft.world.entity.Entity::isAlive))
                cubicdreams.fairycompanion.FairyLog.log(owner, "fetch", "skips %s (%s): %s", net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(it.getItem().getItem()), cubicdreams.fairycompanion.FairyLog.at(it, owner), whyNotFetch(owner, it, r, ignore));
        }
        return best;
    }

    /**
     * 0.33.0: items she couldn't reach, until when (game time) she leaves them alone, and where you stood when she gave up.
     * 0.34.0: once you've moved {@link #GIVE_UP_MOVE} blocks from there she tries again, since a new spot may open a way.
 */
    /** Iron items she already sneezed at (0.40.0), so each one gets one sneeze. */
    private final java.util.Set<java.util.UUID> ironSneezed = new java.util.HashSet<>();
    private record GaveUp(long until, Vec3 ownerAt) {}
    private final java.util.Map<java.util.UUID, GaveUp> gaveUp = new java.util.HashMap<>();
    public static final int GIVE_UP_TICKS = 1200, GIVE_UP_MOVE = 8;
    private boolean gaveUpOn(net.minecraft.world.entity.item.ItemEntity it, ServerPlayer owner) {
        GaveUp g = gaveUp.get(it.getUUID());
        if (g == null) return false;
        if (g.until() > level().getGameTime() && owner.position().distanceToSqr(g.ownerAt()) < GIVE_UP_MOVE * GIVE_UP_MOVE) return true;
        gaveUp.remove(it.getUUID());
        return false;
    }

    /** Ticks a sapling (flower, seed) is left on the ground for planting before a fetching fairy brings it to you. */
    public static final int SAPLING_WAIT = 300;

    /**
     * A coin flip per dropped sapling, flower or seed (not every sapling is planted): half are left for a fairy with Planting,
     * the other half are brought to you. Fixed by the item's id, so every fairy agrees and it doesn't change from tick to tick.
 */
    public static boolean leftForPlanting(net.minecraft.world.entity.item.ItemEntity it) { return (it.getUUID().getLeastSignificantBits() & 1) == 0; }

    private static boolean planterOut(ServerPlayer owner) {
        if (!Config.HARVEST.get()) return false;
        var data = owner.getData(FairyCompanion.FAIRY_DATA);
        for (FairyEntity f : FairyManager.all(owner)) {
            var q = data.profile(f.getProfileId());
            if (q != null && q.has(FairyTree.Ability.PLANTING)) return true;
        }
        return false;
    }

    private String whyNotFetch(ServerPlayer owner, net.minecraft.world.entity.item.ItemEntity it, int r, List<String> ignore) {
        if (it.distanceTo(owner) > r) return "further than fetchReach " + r;
        if (it.distanceToSqr(owner) <= 3 * 3) return "within 3 blocks of you";
        if (it.hasPickUpDelay()) return "pickup delay";
        if (it.getAge() <= 20) return "just dropped";
        if (it.getOwner() != null) return "thrown by a player";
        if (gaveUpOn(it, owner)) return "couldn't reach it, leaves it a minute or until you move " + GIVE_UP_MOVE + " blocks";
        if (it.getAge() < SAPLING_WAIT && FairyTraining.plantableItem(it.getItem()) && leftForPlanting(it) && planterOut(owner)) return "left for planting";
        if (it.getTarget() != null && !it.getTarget().equals(owner.getUUID())) return "meant for someone else";
        if (ignore.contains(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(it.getItem().getItem()).toString())) return "on the ignore list";
        if (FairyWishes.isIron(it.getItem())) return "iron: she won't touch it";
        if (it.isInWater() && !resting(it)) return "in running water";
        if (!resting(it)) return "not on the ground";
        if (it.getDeltaMovement().horizontalDistanceSqr() >= 1.0E-4) return "still moving";
        return "on or above a hopper";
    }

    /** On the ground, or floating in still water: a source block with no current, at the item or just below it. */
    private boolean resting(net.minecraft.world.entity.item.ItemEntity it) {
        if (!it.isInWater()) return it.onGround();
        BlockPos at = it.blockPosition();
        if (level().getFluidState(at).isEmpty()) at = at.below();
        var fluid = level().getFluidState(at);
        return fluid.isSource() && fluid.getFlow(level(), at).lengthSqr() < 1.0E-6;
    }

    /** Tidy: the chest the item she carries goes into, or null for you. */
    @Nullable private BlockPos fetchChest;

    private void tickFetch(ServerPlayer owner) {
        ItemStack carried = getCarried();
        if (carried.isEmpty()) {
            var it = fetchTarget;
            if (it == null || !it.isAlive() || it.hasPickUpDelay() || stateTicks > 120) {
                // 0.33.0: one she couldn't reach in 6 s is left alone for a minute (the fly-away-and-back loop: an egg out of reach)
                if (it != null && it.isAlive() && stateTicks > 120) {
                    if (gaveUp.size() > 32) gaveUp.values().removeIf(g -> g.until() <= level().getGameTime());
                    gaveUp.put(it.getUUID(), new GaveUp(level().getGameTime() + GIVE_UP_TICKS, owner.position()));
                    if (cubicdreams.fairycompanion.FairyLog.on()) cubicdreams.fairycompanion.FairyLog.log(owner, "fetch", "gives up on %s for a minute or until you move " + GIVE_UP_MOVE + " blocks (%s): couldn't reach it",
                            net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(it.getItem().getItem()), cubicdreams.fairycompanion.FairyLog.at(it, owner));
                }
                fetchTarget = null; fetchCooldown = 40; setState(State.FOLLOW); return;
            }
            Vec3 t = it.position().add(0, 0.3, 0);
            flyTo(t, 2.0 * baseSpeed());
            if (position().distanceToSqr(t) < 0.9) {
                entityData.set(CARRIED, it.getItem().copy());
                fetchChest = level() instanceof ServerLevel sl ? FairyTraining.chestFor(owner, myProfile(), sl, it.blockPosition(), it.getItem()) : null;
                it.discard();
                fetchTarget = null;
                playSound(FairyCompanion.SOUND_BOOP.get(), 0.5F, 1.8F);
                stateTicks = 0;
            }
            return;
        }
        if (fetchChest != null && level() instanceof ServerLevel sl) { // Tidy: into the chest that already holds it
            Vec3 c = Vec3.atCenterOf(fetchChest).add(0, 0.9, 0);
            flyTo(c, 2.0 * baseSpeed());
            if (position().distanceToSqr(c) < 1.2 || stateTicks > 160) {
                ItemStack rest = FairyTraining.storeFetched(owner, sl, fetchChest, takeCarried());
                fetchChest = null;
                stateTicks = 0;
                if (rest.isEmpty()) { fetchCooldown = Math.max(10, fetchPause()); setState(State.FOLLOW); }
                else entityData.set(CARRIED, rest); // what didn't fit comes to you
            }
            return;
        }
        Vec3 t = owner.position().add(0, owner.getBbHeight() * 0.6, 0);
        flyTo(t, 2.0 * baseSpeed());
        if (position().distanceToSqr(t) < 1.6 || stateTicks > 160) {
            deliver(owner);
            fetchCooldown = Math.max(10, fetchPause());
            setState(State.FOLLOW);
        }
    }

    /** Puts the item down at the owner's feet, ready to pick up, so pickup rules of other mods (backpacks, filters) still apply. */
    private void deliver(ServerPlayer owner) {
        ItemStack stack = getCarried();
        if (stack.isEmpty()) return;
        entityData.set(CARRIED, ItemStack.EMPTY);
        var drop = new net.minecraft.world.entity.item.ItemEntity(level(), owner.getX(), owner.getY() + 0.2, owner.getZ(), stack, 0, 0, 0);
        drop.setNoPickUpDelay();
        drop.setTarget(owner.getUUID());
        level().addFreshEntity(drop);
        playSound(FairyCompanion.SOUND_GIGGLE.get(), 0.5F, 1.5F);
        FairyManager.jobXp(owner, 1);
    }

    /** /fairy fetch off: hand over what it carries and stop. */
    public void stopFetching() {
        ServerPlayer owner = getOwner();
        if (owner != null && !getCarried().isEmpty()) deliver(owner);
        fetchTarget = null;
        fetchChest = null;
        if (state == State.FETCH) setState(State.FOLLOW);
    }

    /** Drops whatever the fairy carries where it is (it is never lost). */
    private void dropCarried() {
        ItemStack stack = getCarried();
        if (stack.isEmpty() || level().isClientSide) return;
        entityData.set(CARRIED, ItemStack.EMPTY);
        ServerPlayer owner = getOwner();
        Vec3 at = owner != null && owner.level() == level() && owner.distanceToSqr(this) < 48 * 48 ? owner.position() : position();
        var drop = new net.minecraft.world.entity.item.ItemEntity(level(), at.x, at.y + 0.2, at.z, stack, 0, 0, 0);
        drop.setNoPickUpDelay();
        if (owner != null) drop.setTarget(owner.getUUID());
        level().addFreshEntity(drop);
    }

    // ---- wayfinder

    public void startGuide(GlobalPos target, Component label) {
        guideTarget = target;
        guideLabel = label;
        setState(State.GUIDE);
    }

    public void stopGuide() {
        guideTarget = null;
        if (state == State.GUIDE) setState(State.FOLLOW);
    }

    @Nullable public GlobalPos getGuideTarget() { return state == State.GUIDE ? guideTarget : null; }
    public Component getGuideLabel() { return guideLabel; }

    private void tickGuide(ServerPlayer owner) {
        if (guideTarget == null) { setState(State.FOLLOW); return; }
        if (!guideTarget.dimension().equals(level().dimension())) {
            owner.displayClientMessage(FairyVoice.msg("message.cubicdreams_fairy_companion.guide_other_dimension", getDisplayName(), guideLabel), true);
            stopGuide();
            return;
        }
        Vec3 target = Vec3.atBottomCenterOf(guideTarget.pos());
        Vec3 eye = owner.getEyePosition();
        Vec3 flat = new Vec3(target.x - eye.x, 0, target.z - eye.z);
        double distH = flat.length();
        double dy = target.y - owner.getY();
        if (distH < 3.5 && Math.abs(dy) < 6) {
            owner.displayClientMessage(FairyVoice.msg(this, "message.cubicdreams_fairy_companion.guide_arrived", getDisplayName(), guideLabel), true);
            guideTarget = null;
            setState(State.CELEBRATE);
            playSound(FairyCompanion.SOUND_HAPPY.get(), 0.8F, 1.2F);
            return;
        }
        Vec3 dir = distH > 0.01 ? flat.scale(1 / distH) : Vec3.ZERO;
        double ahead = Math.min(7, distH);
        Vec3 p = eye.add(dir.scale(ahead)).add(0, 0.8 + Mth.clamp(dy * 0.2, -2, 2), 0);
        for (int i = 0; i < 8 && !isFreeAt(p); i++) p = p.add(0, 0.5, 0);
        // if the owner lags behind, wait for them
        double lag = distanceTo(owner);
        int et = tier(FairyTree.Branch.EXPLORER);
        flyTo(p, lag > 9 ? 0.6 : guideSpeed(et));
        boolean bright = et >= 2; // 0.26.2: from Explorer 2 she guides faster and her trail is easier to see
        if (tickCount % (bright ? 2 : 3) == 0 && level() instanceof ServerLevel sl) {
            int c = getColor();
            cubicdreams.fairycompanion.entity.FairyFx.particles(sl, new DustParticleOptions(new Vector3f(((c >> 16) & 255) / 255F, ((c >> 8) & 255) / 255F, (c & 255) / 255F), bright ? 1.4F : 1.0F),
                    getX(), getY() + 0.15, getZ(), 1, 0.05, 0.05, 0.05, 0.0);
            if (tickCount % (bright ? 8 : 15) == 0) cubicdreams.fairycompanion.entity.FairyFx.particles(sl, ParticleTypes.END_ROD, getX(), getY() + 0.15, getZ(), 1, 0.02, 0.02, 0.02, 0.0);
        }
        if (stateTicks % 40 == 0) {
            int blocks = (int) Math.round(Math.sqrt(distH * distH + dy * dy));
            owner.displayClientMessage(FairyVoice.msg("message.cubicdreams_fairy_companion.guide_distance", getDisplayName(), blocks, guideLabel), true);
        }
        if (stateTicks % 100 == 50) playSound(FairyCompanion.SOUND_CHIME.get(), 0.5F, 1.8F);
    }

    /** How fast she flies ahead while guiding: faster from Explorer 2 (0.26.2). */
    public static double guideSpeed(int explorerTier) { return explorerTier >= 2 ? 2.1 : 1.6; }

    // ------------------------------------------------------------------ music

    private boolean findPlayingJukebox() {
        BlockPos c = blockPosition();
        int cx = c.getX() >> 4, cz = c.getZ() >> 4;
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            if (!level().hasChunk(cx + dx, cz + dz)) continue;
            LevelChunk chunk = level().getChunk(cx + dx, cz + dz);
            for (BlockEntity be : chunk.getBlockEntities().values())
                if (be instanceof JukeboxBlockEntity jb && jb.getSongPlayer().isPlaying() && be.getBlockPos().distSqr(c) < 100) return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ jobs and pranks (FairyTraining decides, the fairy flies)

    @Nullable private java.util.function.Supplier<Vec3> workSpot;
    @Nullable private Runnable workDone;
    private int workMax;

    /** Free for a job or a prank: following or perched, not stopped. */
    public boolean canWork() {
        return !isStopped() && (state == State.FOLLOW || state == State.PERCH_SHOULDER || state == State.PERCH_BLOCK);
    }

    /** Flies to a spot (looked up every tick, so it can follow a sheep) and runs the action on arrival; gives up after maxTicks. */
    public boolean startWork(java.util.function.Supplier<Vec3> spot, int maxTicks, Runnable onArrive) {
        if (state != State.WORK && !canWork()) return false;
        workSpot = spot;
        workDone = onArrive;
        workMax = maxTicks;
        setState(State.WORK);
        return true;
    }

    public boolean isWorking() { return state == State.WORK; }

    // ------------------------------------------------------------------ play: idle behaviours, playdates, visits, bedtime

    /**
     * A little scripted behaviour. {@link #at} gives where she wants to be on each tick (null = done);
     * {@link #tick} may add sounds and particles; {@link #end} runs however it ends (done, danger, the stop key).
 */
    public interface Routine {
        @Nullable Vec3 at(int t);
        default void tick(int t) {}
        default void end() {}
        /** How fast she flies to {@link #at} (1 = her normal pace). */
        default double speed() { return 1.2; }
        /** How far from you she may be before she's called back (0 = the usual teleport distance). */
        default double leash() { return 0; }
    }

    @Nullable private Routine routine;
    private int routineMax;

    /** Starts a routine if she's free (following or perched); danger, jobs and the stop key end it. */
    public boolean play(Routine r, int maxTicks) {
        if (state != State.PLAY && !canWork()) return false;
        if (state == State.PLAY) setState(State.FOLLOW);
        routine = r;
        routineMax = maxTicks;
        setState(State.PLAY);
        return true;
    }

    public boolean isPlaying() { return state == State.PLAY; }
    public int ownerStillTicks() { return ownerStillTicks; }

    public void endPlay() { if (state == State.PLAY) setState(State.FOLLOW); }

    private double playLeash() { return routine != null && routine.leash() > 0 ? routine.leash() : Config.TELEPORT_DISTANCE.get(); }

    private int playStuck;
    private Vec3 playLast = Vec3.ZERO;

    private void tickPlay() {
        Vec3 t = routine == null || stateTicks > routineMax ? null : routine.at(stateTicks);
        if (t == null) { setState(State.FOLLOW); return; }
        // can't get there (a wall, a roof): after 3 s she just pops over, she's magic
        playStuck = position().distanceToSqr(playLast) < 0.0025 && position().distanceToSqr(t) > 1 ? playStuck + 1 : 0;
        playLast = position();
        if (playStuck > 60) { setPos(t.x, t.y, t.z); playStuck = 0; }
        getMoveControl().setWantedPosition(t.x, t.y, t.z, routine.speed() * baseSpeed());
        if (position().distanceToSqr(t) < 1.5) { setPos(position().lerp(t, 0.35)); setDeltaMovement(getDeltaMovement().scale(0.5)); } // settle exactly on the spot
        if (routine != null) routine.tick(stateTicks);
    }

    private void tickWork() {
        Vec3 t = workSpot == null ? null : workSpot.get();
        if (t == null || stateTicks > workMax) { workSpot = null; workDone = null; dropCarried(); setState(State.FOLLOW); return; }
        flyTo(t, 1.8 * baseSpeed());
        if (position().distanceToSqr(t) < 0.8) {
            Runnable r = workDone;
            workSpot = null;
            workDone = null;
            setState(State.FOLLOW);
            if (r != null) r.run(); // may start the next step of the job
        }
    }

    /** Picks up an item entity (Tidy). The item is carried until put away; the stop key hands it to you. */
    public void carry(net.minecraft.world.entity.item.ItemEntity it) {
        entityData.set(CARRIED, it.getItem().copy());
        it.discard();
        playSound(FairyCompanion.SOUND_BOOP.get(), 0.5F, 1.8F);
    }

    /** Takes what it carries out of its arms (the caller puts it somewhere). */
    public ItemStack takeCarried() {
        ItemStack s = getCarried();
        entityData.set(CARRIED, ItemStack.EMPTY);
        return s;
    }

    /** Puts back what it couldn't store: dropped where it is, never lost. */
    public void putDown(ItemStack stack) {
        if (stack.isEmpty() || level().isClientSide) return;
        var drop = new net.minecraft.world.entity.item.ItemEntity(level(), getX(), getY(), getZ(), stack, 0, 0, 0);
        drop.setUnlimitedLifetime();
        level().addFreshEntity(drop);
    }

    private int jingleStep = -1;
    private static final float[] JINGLE = {1.19F, 1.0F, 1.19F, 0.79F}; // a cheeky little "na-na-na-naa"

    /** The "I'm being bad" jingle every prank plays. */
    /**
     * 0.36.0: her nemesis while she's Scared, or a dread: she trembles (jittery) and stops warning-flights toward it;
     * when it's very close she darts away from it, then comes back as usual.
 */
    public void frightened(Vec3 from, boolean flee) {
        jitteryTicks = Math.max(jitteryTicks, 60);
        if (state == State.MONSTER) setState(State.FOLLOW);
        if (!flee) return;
        Vec3 away = position().subtract(from).multiply(1, 0, 1);
        if (away.lengthSqr() < 1.0E-4) away = new Vec3(random.nextDouble() - 0.5, 0, random.nextDouble() - 0.5);
        setDeltaMovement(away.normalize().scale(0.7).add(0, 0.25, 0));
    }
    public void jingle() { jingleStep = 0; jitteryTicks = Math.max(jitteryTicks, 40); }

    private void tickJingle() {
        if (jingleStep < 0 || tickCount % 3 != 0) return;
        playSound(net.minecraft.sounds.SoundEvents.NOTE_BLOCK_CHIME.value(), 0.6F, JINGLE[jingleStep]);
        if (++jingleStep >= JINGLE.length) jingleStep = -1;
    }

    // ------------------------------------------------------------------ sounds

    private void tickAmbientSound() {
        if (!Config.AMBIENT_SOUNDS.get() || --ambientCooldown > 0) return;
        boolean sleepy = getMood() == Mood.SLEEPY;
        ambientCooldown = (400 + random.nextInt(800)) * (sleepy ? 2 : 1);
        if (getMood() == Mood.SAD) { playSound(FairyCompanion.SOUND_SAD.get(), 0.4F, 0.7F + random.nextFloat() * 0.15F); return; }
        boolean giggle = !sleepy && random.nextInt(5) == 0;
        playSound(giggle ? FairyCompanion.SOUND_GIGGLE.get() : FairyCompanion.SOUND_CHIME.get(),
                sleepy ? 0.2F : 0.4F, giggle ? 1.4F + random.nextFloat() * 0.3F : 1.2F + random.nextFloat() * 0.8F);
    }

    // ------------------------------------------------------------------ light

    /** Keeps one invisible light block at (or just above) the fairy. */
    public void updateLight() {
        if (!(level() instanceof ServerLevel sl)) return;
        BlockPos want = null;
        if (lightOn && Config.LIGHT_ENABLED.get() && !isRemoved() && state != State.DARK && !isInvisible()) { // 0.30.0: no light while hidden (hide-and-seek, naps)
            BlockPos p = blockPosition();
            if (p.equals(lightPos) && sl.getBlockState(p).is(Blocks.LIGHT)) return; // unchanged
            if (sl.getBlockState(p).isAir()) want = p;
            else if (sl.getBlockState(p.above()).isAir()) want = p.above();
            else if (lightPos != null && lightPos.distSqr(p) <= 2 && sl.getBlockState(lightPos).is(Blocks.LIGHT)) return; // keep the old one nearby
        }
        if (want != null && want.equals(lightPos)) return;
        BlockPos old = lightPos;
        lightPos = null;
        if (want != null) {
            int level = Config.LIGHT_LEVEL.get();
            if (FairyLights.place(sl, want, level)) lightPos = want.immutable();
        }
        if (old != null) FairyLights.remove(sl, old);
    }

    public void setLightOn(boolean on) {
        lightOn = on;
        updateLight();
    }

    /** Removes the fairy and its light. */
    public void vanish() {
        FairyDoors.forget(this); // 1.1.0: no door left open behind her
        if (level() instanceof ServerLevel sl && lightPos != null) FairyLights.remove(sl, lightPos);
        lightPos = null;
        if (state == State.CURIOUS) closeChestIfOpened();
        discard();
    }

    @Override
    public void remove(RemovalReason reason) {
        if (level() instanceof ServerLevel sl && lightPos != null) { FairyLights.remove(sl, lightPos); lightPos = null; }
        dropCarried(); // never lose an item, whatever the reason (dismissed, owner logged out, server stopping)
        super.remove(reason);
    }
}
