package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.Config;
import cubicdreams.fairycompanion.FairyCompanion;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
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
 * bottle you can catch it in a Fairy Jar. Released from a jar it stays and asks for things, one group a round (0.25.0 "path 1",
 * {@link FairyWishes}): it likes one group and dislikes another each round, and shows it when you hold something up. Give
 * something it likes and the round is won (its love: tamed at once); something it dislikes, or iron, and it pokes you and
 * storms off; something of no interest, or something you gave a recent fairy (fairies gossip), is a wrong gift, three and it
 * flies off. Once released it
 * won't go back in a bottle, and it waits wild.tamingMinutes, then flies off.
 * It gives no block light and it can't be hurt.
 */
public class WildFairyEntity extends PathfinderMob {
    private static final EntityDataAccessor<Integer> COLOR = SynchedEntityData.defineId(WildFairyEntity.class, EntityDataSerializers.INT);
    /** The flower it wishes for (empty: no wish showing). */
    private static final EntityDataAccessor<ItemStack> WISH = SynchedEntityData.defineId(WildFairyEntity.class, EntityDataSerializers.ITEM_STACK);

    /** Who released it (only they can befriend it), how many wishes it makes and how many they've granted. */
    @Nullable private java.util.UUID friend;
    private int granted, wishes = 1;
    /** Ticks spent out of the jar while being tamed (the jar doesn't count). */
    private int outTicks;
    /** The groups asked so far in this taming (no group twice); this round's liked group, disliked group and loved item. */
    private final java.util.List<String> asked = new java.util.ArrayList<>();
    @Nullable private FairyWishes.Group group, disliked;
    private String love = "";
    /** 0.25.1: wrong gifts (disliked, iron, or a hand-me-down a recent fairy got); wild.wrongGifts and she flies off. */
    private boolean treatUsed;
    private int strikes;
    /** What you held up last (her reaction shows when it changes). */
    private String lastHeld = "";
    /** What you gave her, while she ponders it (saved, also in the jar, so it's never lost). */
    private ItemStack pondering = ItemStack.EMPTY;
    private int ponderTicks;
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
    /** 0.25.2: when she storms off, she flies away from here, fast. */
    @Nullable private Vec3 fleeFrom;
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
        double chance = Config.WILD_SPAWN_CHANCE.get() * (fullMoonNight(level) ? Config.WILD_FULL_MOON.get() : 1.0)
                * (Config.WILD_HOUSE_LURE.get() && level instanceof ServerLevelAccessor a && houseWithin(a.getLevel(), pos, 48) ? Config.WILD_HOUSE_BOOST.get() : 1.0);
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

    /** Released from a jar by this player: it stays and asks for things, a round at a time. */
    public void befriendBy(Player p) {
        friend = p.getUUID();
        granted = 0;
        outTicks = 0;
        strikes = 0;
        treatUsed = false;
        asked.clear();
        int lo = Config.WILD_WISHES_MIN.get(), hi = Math.max(lo, Config.WILD_WISHES_MAX.get());
        wishes = lo + random.nextInt(hi - lo + 1);
        setPersistenceRequired();
        nextGroup();
    }

    @Nullable public FairyWishes.Group getGroup() { return group; }
    @Nullable public FairyWishes.Group getDisliked() { return disliked; }
    public String getLove() { return love; }
    public void setRound(FairyWishes.Group liked, FairyWishes.Group hated, String loved) { group = liked; disliked = hated; love = loved; }
    public int getStrikes() { return strikes; }
    public boolean isTreatUsed() { return treatUsed; }
    public boolean isPondering() { return ponderTicks > 0; }

    /** What she wants, for messages: "a flower", "something sweet". */
    public net.minecraft.network.chat.Component groupName() {
        return net.minecraft.network.chat.Component.translatable("wish.cubicdreams_fairy_companion.group." + (group == null ? "flowers" : group.key()));
    }

    /** The dramatic way she asks (0.25.1): "something... SWEET!". */
    public net.minecraft.network.chat.Component askName() {
        return net.minecraft.network.chat.Component.translatable("wish.cubicdreams_fairy_companion.ask." + (group == null ? "flowers" : group.key()));
    }

    /** The next round: a liked group she hasn't asked yet, a disliked group, and one item of the liked group she loves. */
    private void nextGroup() {
        group = FairyWishes.pick(asked, random);
        asked.add(group.key());
        disliked = FairyWishes.other(group, random);
        love = BuiltInRegistries.ITEM.getKey(group.example(random).getItem()).toString();
        entityData.set(WISH, group.example(random));
    }

    /** How she feels about an item, for the round (0.25.0). Iron first, then gossip, then her groups. */
    public enum Verdict { TREAT, TREAT_USED, IRON, GOSSIP, LOVE, LIKE, DISLIKE, NEUTRAL }

    public Verdict verdict(Player p, ItemStack s) {
        if (s.is(FairyCompanion.FAIRY_TREAT.get())) return treatUsed ? Verdict.TREAT_USED : Verdict.TREAT;
        if (FairyWishes.isIron(s)) return Verdict.IRON;
        String id = BuiltInRegistries.ITEM.getKey(s.getItem()).toString();
        if (gifts(p).contains(id)) return Verdict.GOSSIP;
        if (group != null && group.has(s)) return id.equals(love) ? Verdict.LOVE : Verdict.LIKE;
        if (disliked != null && disliked.has(s)) return Verdict.DISLIKE;
        return Verdict.NEUTRAL;
    }

    /** Fairies gossip (0.25.0): the last gifts this player gave any fairy, newest last; kept through death. */
    private static final String GIFTS = "cubicdreams_fairy_companion_gifts";
    public static java.util.List<String> gifts(Player p) {
        var l = new java.util.ArrayList<String>();
        for (var e : p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getList(GIFTS, net.minecraft.nbt.Tag.TAG_STRING)) l.add(e.getAsString());
        return l;
    }
    public static void remember(Player p, String id) {
        CompoundTag keep = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        var l = keep.getList(GIFTS, net.minecraft.nbt.Tag.TAG_STRING);
        l.add(net.minecraft.nbt.StringTag.valueOf(id));
        while (l.size() > Config.WILD_GIFT_MEMORY.get()) l.remove(0);
        keep.put(GIFTS, l);
        p.getPersistentData().put(Player.PERSISTED_NBT_TAG, keep);
    }

    /** A fairy being tamed, as saved with her (and in jars from before 0.25.0, which still resume). */
    public CompoundTag tamingData() {
        CompoundTag t = new CompoundTag();
        if (friend == null) return t;
        t.putUUID("Friend", friend);
        t.putInt("Granted", granted);
        t.putInt("Wishes", wishes);
        t.putInt("OutTicks", outTicks);
        t.putInt("Strikes", strikes);
        if (treatUsed) t.putBoolean("TreatUsed", true);
        if (group != null) t.putString("Group", group.key());
        if (disliked != null) t.putString("Disliked", disliked.key());
        t.putString("Love", love);
        if (!pondering.isEmpty()) t.put("Pondering", pondering.save(registryAccess()));
        var list = new net.minecraft.nbt.ListTag();
        for (String g : asked) list.add(net.minecraft.nbt.StringTag.valueOf(g));
        t.put("Groups", list);
        return t;
    }

    /** Released again by the same player from a jar made before 0.25.0: carry on. False when there's nothing to carry on. */
    public boolean resumeTaming(Player p, CompoundTag t) {
        if (!t.hasUUID("Friend") || !t.getUUID("Friend").equals(p.getUUID())) return false;
        friend = p.getUUID();
        loadTaming(t);
        setPersistenceRequired();
        return true;
    }

    private void loadTaming(CompoundTag t) {
        granted = t.getInt("Granted");
        wishes = Math.max(1, t.contains("Wishes") ? t.getInt("Wishes") : 3);
        outTicks = t.getInt("OutTicks");
        strikes = t.getInt("Strikes");
        treatUsed = t.getBoolean("TreatUsed");
        asked.clear();
        for (var e : t.getList("Groups", net.minecraft.nbt.Tag.TAG_STRING)) asked.add(e.getAsString());
        group = FairyWishes.Group.byKey(t.getString("Group"));
        disliked = FairyWishes.Group.byKey(t.getString("Disliked"));
        love = t.getString("Love");
        if (group == null) { asked.clear(); nextGroup(); } // older saves: she starts this round fresh
        else {
            if (disliked == null) disliked = FairyWishes.other(group, random);
            if (love.isEmpty()) love = BuiltInRegistries.ITEM.getKey(group.example(random).getItem()).toString();
            entityData.set(WISH, group.example(random));
        }
        pondering = t.contains("Pondering") ? ItemStack.parseOptional(registryAccess(), t.getCompound("Pondering")) : ItemStack.EMPTY;
        ponderTicks = pondering.isEmpty() ? 0 : 10;
        if (!pondering.isEmpty()) entityData.set(WISH, pondering.copy());
    }

    private void say(Player p, String key, Object... args) {
        p.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.cubicdreams_fairy_companion." + key, args), false);
    }

    /** Every taming line has a few wordings (0.25.1): {@code key.0} to {@code key.(LINES-1)}, one at random. */
    public static final int LINES = 3;
    public static final String[] VOICE = {"wish_first", "wish_timer", "wish_resume", "wish_hurry", "wish_gave_up", "wish_next", "wish_last",
            "wish_love", "wish_neutral", "wish_dislike", "wish_iron", "wish_gossip", "wish_last_chance", "wish_leave", "wish_no_bottle",
            "wish_treat", "wish_treat_again", "wish_iron_worn"};
    public static net.minecraft.network.chat.Component line(RandomSource r, String key, Object... args) {
        return net.minecraft.network.chat.Component.translatable("message.cubicdreams_fairy_companion." + key + "." + r.nextInt(LINES), args);
    }
    private void sayOne(Player p, String key, Object... args) { p.displayClientMessage(line(random, key, args), false); }

    /** Taming time while out: a warning a minute before the end, then it gives up and flies off wild. Also the pondering. */
    private void tickTaming(ServerLevel sl) {
        Player f = sl.getPlayerByUUID(friend);
        if (ponderTicks > 0) {
            if (ponderTicks % 10 == 0) sl.sendParticles(ParticleTypes.ENCHANT, getX(), getY() + 0.4, getZ(), 3, 0.15, 0.15, 0.15, 0.2);
            if (--ponderTicks == 0) { if (f == null) ponderTicks = 20; else decide(sl, f); } // waits for you to come back online
            return;
        }
        if (group != null && tickCount % 40 == 0) entityData.set(WISH, group.example(random)); // the thought bubble shows the group
        if (tickCount % 5 == 0 && f instanceof net.minecraft.server.level.ServerPlayer sp) react(sl, sp);
        int limit = Config.WILD_TAMING_MINUTES.get() * 1200;
        if (limit <= 0) return;
        outTicks++;
        if (outTicks == limit - 1200 && f != null) sayOne(f, "wish_hurry", groupName());
        if (outTicks < limit) return;
        if (f != null) sayOne(f, "wish_gave_up");
        flyOff();
    }

    /**
     * What you hold up, she reacts to (0.25.0), seen and heard only by you, within 6 blocks, when it changes: a cheer for
     * what she likes (her love looks like any like), a sad face for what she dislikes, a bored puff for a gift you gave a
     * recent fairy, a shrug for anything else; iron, she sneezes and backs away from for as long as you hold it.
 */
    private void react(ServerLevel sl, net.minecraft.server.level.ServerPlayer p) {
        ItemStack held = p.getMainHandItem();
        if (held.isEmpty() || p.distanceToSqr(this) > 6 * 6) { lastHeld = ""; return; }
        Verdict v = verdict(p, held);
        if (v == Verdict.IRON) { // backs away while you hold it
            Vec3 away = position().subtract(p.position()).multiply(1, 0, 1).normalize().scale(0.25);
            setDeltaMovement(getDeltaMovement().add(away.x, 0.05, away.z));
        }
        String key = BuiltInRegistries.ITEM.getKey(held.getItem()) + "/" + (group == null ? "" : group.key());
        if (key.equals(lastHeld)) return;
        lastHeld = key;
        double x = getX(), y = getY() + 0.45, z = getZ();
        switch (v) {
            case LIKE, LOVE, TREAT -> {
                sl.sendParticles(p, ParticleTypes.HAPPY_VILLAGER, false, x, y, z, 6, 0.2, 0.15, 0.2, 0);
                p.playNotifySound(FairyCompanion.SOUND_HAPPY.get(), SoundSource.NEUTRAL, 0.6F, 1.6F);
            }
            case DISLIKE -> {
                sl.sendParticles(p, ParticleTypes.SMOKE, false, x, y, z, 5, 0.12, 0.1, 0.12, 0.01);
                p.playNotifySound(FairyCompanion.SOUND_SAD.get(), SoundSource.NEUTRAL, 0.5F, 1.1F);
            }
            case IRON -> {
                sl.sendParticles(p, ParticleTypes.SNEEZE, false, x, getY() + 0.15, z, 6, 0.05, 0.05, 0.05, 0.03);
                sl.sendParticles(p, ParticleTypes.ANGRY_VILLAGER, false, x, y, z, 2, 0.15, 0.1, 0.15, 0);
                p.playNotifySound(SoundEvents.PANDA_SNEEZE, SoundSource.NEUTRAL, 0.6F, 1.9F);
            }
            case GOSSIP, TREAT_USED -> {
                sl.sendParticles(p, ParticleTypes.CLOUD, false, x, y, z, 3, 0.1, 0.05, 0.1, 0.005);
                p.playNotifySound(FairyCompanion.SOUND_SAD.get(), SoundSource.NEUTRAL, 0.4F, 0.7F);
            }
            case NEUTRAL -> sl.sendParticles(p, ParticleTypes.POOF, false, x, y, z, 2, 0.1, 0.05, 0.1, 0.005);
        }
    }

    private int ironGrumble, shyTicks;

    /** Wild fairies keep away from iron (0.26.0): 2 blocks plus 2 per piece you wear or hold. True while she's backing off. */
    private boolean keepFromIron() {
        if (ironGrumble > 0) ironGrumble -= 5;
        Player near = null;
        double gap = 0;
        for (Player p : level().players()) {
            double r = FairyWishes.ironDistance(p);
            if (r == 0 || p.isSpectator()) continue;
            double d = p.distanceTo(this);
            if (d < r && r - d > gap) { gap = r - d; near = p; }
        }
        if (near == null) return false;
        Vec3 away = position().subtract(near.position()).multiply(1, 0, 1);
        away = away.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : away.normalize();
        goal = position().add(away.scale(gap + 1)).add(0, 0.3, 0);
        goalSpeed = 1.4;
        if (friend != null && near.getUUID().equals(friend) && ironGrumble <= 0 && FairyWishes.ironPieces(near) > 0) {
            ironGrumble = 600; // at most every 30 s
            sayOne(near, "wish_iron_worn");
        }
        return true;
    }

    /** She stops wishing and flies off wild. */
    private void flyOff() {
        level().playSound(null, blockPosition(), FairyCompanion.SOUND_SAD.get(), SoundSource.NEUTRAL, 0.6F, 1.4F);
        friend = null;
        group = null;
        ponderTicks = 0;
        entityData.set(WISH, ItemStack.EMPTY);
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
            if (fleeFrom != null) { // storming off: away from you, far and fast
                Vec3 away = position().subtract(fleeFrom).multiply(1, 0, 1);
                away = away.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : away.normalize();
                setDeltaMovement(away.x * 0.6, 0.15, away.z * 0.6);
                getMoveControl().setWantedPosition(getX() + away.x * 4, getY() + 1, getZ() + away.z * 4, 3.0);
            } else getMoveControl().setWantedPosition(getX() + 0.5, getY() + 3, getZ() + 0.5, 1.5); // asked again every tick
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
        if (insideTicks > 0) { // inside a fairy house for a while (0.24.0), then out again with a puff
            if (--insideTicks == 0) { setInvisible(false); poof(); playSound(FairyCompanion.SOUND_GIGGLE.get(), 0.4F, 1.6F); }
            return;
        }
        // 0.26.0: away from iron. 0.26.2: only her movement changes (before, taming paused on those ticks)
        if ((role == Role.WILD || role == Role.CIRCLE) && tickCount % 5 == 0) shyTicks = keepFromIron() ? 5 : 0;
        else if (shyTicks > 0) shyTicks--;
        if (shyTicks > 0) { /* backing off: no wandering, the goal is set by keepFromIron */ }
        else if (followLeft > 0 && followFairy != null) { // tags along after her new friend for a while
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
    /** The fairy house this wild fairy is drawn to (0.24.0), looked for again every few wanders. */
    @Nullable private BlockPos lure;
    private int lureCheck, insideTicks;

    /**
     * Fairy houses draw wild fairies (0.24.0): one within 32 blocks makes her drift over, circle it, and now and then
     * slip inside for 5 to 10 s and come out again. Nothing else changes: catch her with a bottle if you like.
 */
    private boolean lured() {
        if (--lureCheck <= 0) {
            lureCheck = 6;
            lure = houseNear(32);
        }
        if (lure == null || !(level().getBlockEntity(lure) instanceof cubicdreams.fairycompanion.block.FairyHouseBlockEntity)) { lure = null; return false; }
        home = lure; // she roams around it from now on
        wanderIn = 30 + random.nextInt(50);
        Vec3 door = Vec3.atCenterOf(lure);
        if (position().distanceToSqr(door) < 2.5 * 2.5 && random.nextInt(5) == 0) { // in she goes
            moveTo(door.x, door.y, door.z);
            setInvisible(true);
            insideTicks = 100 + random.nextInt(100);
            playSound(FairyCompanion.SOUND_GIGGLE.get(), 0.4F, 1.8F);
            return true;
        }
        flyNear(door, 2.2, 0.3, 2.0, 0.8);
        return true;
    }

    /** The nearest fairy house in this dimension within {@code r} blocks, or null. */
    @Nullable
    private BlockPos houseNear(int r) {
        if (!(level() instanceof ServerLevel sl)) return null;
        BlockPos best = null;
        double bestD = (double) r * r;
        for (var l : cubicdreams.fairycompanion.data.FairyWorldData.get(sl.getServer()).houses.values())
            for (var g : l) {
                if (g.dimension() != sl.dimension()) continue;
                double d = g.pos().distSqr(blockPosition());
                if (d < bestD) { bestD = d; best = g.pos(); }
            }
        return best;
    }

    /** Whether a fairy house is within {@code r} blocks of this spot (spawning: more wild fairies near one). */
    public static boolean houseWithin(ServerLevel sl, BlockPos pos, int r) {
        for (var l : cubicdreams.fairycompanion.data.FairyWorldData.get(sl.getServer()).houses.values())
            for (var g : l) if (g.dimension() == sl.dimension() && g.pos().distSqr(pos) <= (double) r * r) return true;
        return false;
    }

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
        if (role == Role.WILD && Config.WILD_HOUSE_LURE.get() && lured()) return;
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
        if (friend != null) { // once released, she won't go back in (0.25.0)
            if (!level().isClientSide) sayOne(player, "wish_no_bottle");
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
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

    /**
     * Offering an item (0.25.0 "path 1", no dice; 0.25.2): a second Fairy Treat she hands back; something she dislikes (flung
     * away) or iron (never touched): a poke, a push and she storms off at once; something of no interest (dropped nearby) or a
     * gift you gave a recent fairy (tossed back; fairies gossip): a wrong gift, and after wild.wrongGifts she flies off; what she
     * likes (or a Fairy Treat) she takes and ponders ({@link #decide}).
 */
    private void grant(net.minecraft.server.level.ServerPlayer p, ItemStack held) {
        ServerLevel sl = (ServerLevel) level();
        if (ponderTicks > 0) return; // still thinking
        if (cubicdreams.fairycompanion.block.HeartStoneBlockEntity.angryNear(sl, blockPosition())) { // a broken circle: no wishes for a while
            sl.sendParticles(ParticleTypes.ANGRY_VILLAGER, getX(), getY() + 0.4, getZ(), 3, 0.15, 0.1, 0.15, 0);
            p.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.cubicdreams_fairy_companion.circle_angry"), true);
            return;
        }
        switch (verdict(p, held)) {
            case TREAT_USED -> sayOne(p, "wish_treat_again");
            case NEUTRAL -> { // she drops it a block or two away: a wrong gift
                toss(sl, p, held.split(1), 0.12, true);
                sayOne(p, "wish_neutral", askName());
                strike(p);
            }
            case DISLIKE -> { // flung far away, and she storms off
                toss(sl, p, held.split(1), 0.35, false);
                sl.sendParticles(ParticleTypes.SMOKE, getX(), getY() + 0.3, getZ(), 6, 0.1, 0.1, 0.1, 0.02);
                sayOne(p, "wish_dislike", net.minecraft.network.chat.Component.translatable("wish.cubicdreams_fairy_companion.hate." + disliked.key()));
                stormOff(sl, p);
            }
            case IRON -> { // she won't even touch it, and storms off
                sl.sendParticles(ParticleTypes.SNEEZE, getX(), getY() + 0.15, getZ(), 6, 0.05, 0.05, 0.05, 0.03);
                level().playSound(null, blockPosition(), SoundEvents.PANDA_SNEEZE, SoundSource.NEUTRAL, 0.6F, 1.9F);
                sayOne(p, "wish_iron");
                stormOff(sl, p);
            }
            case GOSSIP -> { // tossed back at your feet
                toss(sl, p, held.split(1), 0.0, true);
                sl.sendParticles(ParticleTypes.ANGRY_VILLAGER, getX(), getY() + 0.4, getZ(), 2, 0.15, 0.1, 0.15, 0);
                level().playSound(null, blockPosition(), FairyCompanion.SOUND_SAD.get(), SoundSource.NEUTRAL, 0.6F, 1.4F);
                sayOne(p, "wish_gossip");
                strike(p);
            }
            case TREAT, LIKE, LOVE -> {
                if (held.is(FairyCompanion.FAIRY_TREAT.get())) treatUsed = true;
                pondering = held.copyWithCount(1);
                held.consume(1, p);
                entityData.set(WISH, pondering.copy()); // she holds it up in her thought bubble while she thinks
                ponderTicks = 30;
                level().playSound(null, blockPosition(), FairyCompanion.SOUND_GIGGLE.get(), SoundSource.NEUTRAL, 0.5F, 0.9F);
            }
        }
    }

    /**
     * Gives a refused item back (0.25.1): {@code toPlayer} drops it by you (speed 0: at your feet; a little: a block or two
     * short), otherwise she flings it away from you (speed 0.35: about 5 blocks).
 */
    private void toss(ServerLevel sl, Player p, ItemStack it, double speed, boolean toPlayer) {
        Vec3 from = toPlayer && speed == 0 ? p.position().add(0, 0.3, 0) : position();
        var drop = new net.minecraft.world.entity.item.ItemEntity(sl, from.x, from.y, from.z, it);
        Vec3 dir = p.position().subtract(position()).multiply(1, 0, 1);
        dir = dir.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : dir.normalize();
        if (!toPlayer) dir = dir.scale(-1).yRot((float) ((random.nextDouble() - 0.5) * 1.2));
        drop.setDeltaMovement(dir.x * speed, speed > 0 ? 0.25 : 0.1, dir.z * speed);
        drop.setPickUpDelay(10);
        sl.addFreshEntity(drop);
    }

    /** Something she hates, or iron (0.25.2): a poke for 1 damage, a push back, and she flies away from you, fast. */
    private void stormOff(ServerLevel sl, Player p) {
        sl.sendParticles(ParticleTypes.ANGRY_VILLAGER, getX(), getY() + 0.4, getZ(), 4, 0.2, 0.15, 0.2, 0);
        sl.sendParticles(ParticleTypes.CRIT, p.getX(), p.getY() + 1.2, p.getZ(), 6, 0.2, 0.2, 0.2, 0.1);
        level().playSound(null, blockPosition(), FairyCompanion.SOUND_SAD.get(), SoundSource.NEUTRAL, 0.8F, 1.6F);
        p.hurt(damageSources().mobAttack(this), 1.0F);
        Vec3 push = p.position().subtract(position()).multiply(1, 0, 1);
        push = push.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : push.normalize();
        p.knockback(0.8, -push.x, -push.z);
        p.hurtMarked = true; // send the push to the client
        Vec3 from = p.position();
        flyOff();
        fleeFrom = from;
        leaveIn = 60;
    }

    /** A wrong gift (something of no interest, or a hand-me-down): a warning when one is left; the last one and she flies off. */
    private void strike(Player p) {
        int max = Config.WILD_STRIKES.get();
        if (++strikes >= max) { sayOne(p, "wish_leave"); flyOff(); return; }
        if (strikes == max - 1) sayOne(p, "wish_last_chance");
    }

    /** After pondering: the round is won (her love, or the last round: she's yours); the gift is remembered for the gossip. */
    private void decide(ServerLevel sl, @Nullable Player p) {
        ItemStack it = pondering;
        pondering = ItemStack.EMPTY;
        if (friend == null || group == null) return;
        boolean treat = it.is(FairyCompanion.FAIRY_TREAT.get());
        String id = BuiltInRegistries.ITEM.getKey(it.getItem()).toString();
        boolean loved = !treat && id.equals(love);
        if (p != null && !treat) remember(p, id);
        if (it.is(Items.HONEY_BOTTLE) && p != null && !p.getAbilities().instabuild) p.getInventory().placeItemBackInInventory(new ItemStack(Items.GLASS_BOTTLE));
        granted++;
        sl.sendParticles(ParticleTypes.HEART, getX(), getY() + 0.4, getZ(), loved ? 12 : 3, 0.25, 0.25, 0.25, 0);
        level().playSound(null, blockPosition(), FairyCompanion.SOUND_HAPPY.get(), SoundSource.NEUTRAL, 0.8F, 1.2F + granted * 0.1F);
        if (p != null) {
            if (treat) sayOne(p, "wish_treat");
            else if (loved) sayOne(p, "wish_love", it.getHoverName());
        }
        lastHeld = "";
        if (!loved && granted < wishes) {
            nextGroup();
            if (p != null) {
                sayOne(p, granted == wishes - 1 ? "wish_last" : "wish_next", askName());
            }
            return;
        }
        // her love, or the last round: it becomes a companion
        if (p instanceof net.minecraft.server.level.ServerPlayer sp) {
            FairyManager.befriend(sp, getColor(), love); // 0.27.0: what she loved stays her favourite
            poof();
            discard();
        }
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
        if (level().isClientSide && tickCount % 6 == 0 && !getWish().isEmpty() && !isInvisible()) { // the thought bubble's little dots
            double a = tickCount * 0.4;
            level().addParticle(new DustParticleOptions(new Vector3f(1F, 1F, 1F), 0.4F),
                    getX() + Math.cos(a) * 0.3, getY() + getBbHeight() + 0.55, getZ() + Math.sin(a) * 0.3, 0, 0, 0);
        }
        if (level().isClientSide && tickCount % 4 == 0 && !isInvisible()) {
            int c = getColor();
            level().addParticle(new DustParticleOptions(new Vector3f(((c >> 16) & 255) / 255F, ((c >> 8) & 255) / 255F, (c & 255) / 255F), 0.5F),
                    getX() + (random.nextDouble() - 0.5) * 0.25, getY() + 0.1, getZ() + (random.nextDouble() - 0.5) * 0.25, 0, -0.01, 0);
        }
    }
}
