package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.Config;
import cubicdreams.fairycompanion.FairyCompanion;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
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
 * bottle you can catch it in a Fairy Jar. Released from a jar within its first minute, it stays and makes wishes, one group
 * a round with exactly five items of it ({@link FairyWishes}, 0.28.0). Give one of them and the round is won (her
 * love: befriended at once); anything else is a wrong gift, three and she flies off; iron and she pokes you and storms off.
 * Once released she won't go back in a bottle, and each round waits wild.roundMinutes, then she flies off.
 * It gives no block light and it can't be hurt.
 */
public class WildFairyEntity extends PathfinderMob {
    private static final EntityDataAccessor<Integer> COLOR = SynchedEntityData.defineId(WildFairyEntity.class, EntityDataSerializers.INT);
    /** The flower it wishes for (empty: no wish showing). */
    private static final EntityDataAccessor<ItemStack> WISH = SynchedEntityData.defineId(WildFairyEntity.class, EntityDataSerializers.ITEM_STACK);
    /** 0.31.0 (W1): her trait (index into Trait, -1 until picked), shown in Jade and on her jar. */
    private static final EntityDataAccessor<Integer> TRAIT = SynchedEntityData.defineId(WildFairyEntity.class, EntityDataSerializers.INT);

    /** Who released it (only they can befriend it), how many wishes it makes and how many they've granted. */
    @Nullable private java.util.UUID friend;
    private int granted, wishes = 1;
    /** Ticks spent out of the jar while being tamed (the jar doesn't count). */
    private int outTicks;
    /** The groups asked so far (no group twice) and this round's group. */
    private final java.util.List<String> asked = new java.util.ArrayList<>();
    @Nullable private FairyWishes.Group group;
    /** 0.28.0: the items she wishes for this round (only these count), and which round hides her one love. */
    private final java.util.List<String> wishList = new java.util.ArrayList<>();
    private int loveRound;
    private String love = "";
    /** Wrong gifts (anything not on her list); wild.wrongGifts and she flies off. */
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
    public boolean isFree() { return (role == Role.WILD || role == Role.CIRCLE) && swarmTicks <= 0 && actor == 0; }

    /** 0.33.0: ticks left flying in a Swarm (FairySwarm moves her; renewed while it lasts). Not saved: a Swarm never outlives the server. */
    private static final EntityDataAccessor<Boolean> IN_SWARM = SynchedEntityData.defineId(WildFairyEntity.class, EntityDataSerializers.BOOLEAN);
    private int swarmTicks;
    public boolean isSwarming() { return level().isClientSide ? entityData.get(IN_SWARM) : swarmTicks > 0; }
    /** Flies with a Swarm to here (called every 2 ticks while it lasts). */
    public void swarmAt(Vec3 at) { if (swarmTicks==0) entityData.set(IN_SWARM,true); swarmTicks = 6; moveTo(at.x, at.y, at.z, getYRot(), getXRot()); setDeltaMovement(Vec3.ZERO); }
    /** The Swarm is over: she stays here as an ordinary wild fairy. */
    public void swarmStay() { entityData.set(IN_SWARM,false); swarmTicks = 0; home = blockPosition(); wanderIn = 0; }
    /** The Swarm is over: she flutters up and away and is gone, no sad sound. */
    public void swarmScatter() { entityData.set(IN_SWARM,false); swarmTicks = 0; leaveIn = 20 + random.nextInt(30); }

    /** Makes this fairy a circle resident, a house stand-in or a grave guard around {@code at}. */
    public void setRole(Role r, BlockPos at, @Nullable java.util.UUID ownerId) {
        role = r;
        home = at.immutable();
        owner = ownerId;
        if (r == Role.CIRCLE) setPersistenceRequired();
        wanderIn = 0;
    }

    /** Her circle's stone was broken (0.28.0): she leaves it for good. */
    public void leaveCircle() { role = Role.WILD; home = blockPosition(); wanderIn = 0; }

    private double roam() { return switch (role) { case WILD -> 24; case CIRCLE -> 8; case HOUSE -> 8; case GRAVE -> 2.5; }; }

    @Override public boolean shouldBeSaved() { return isFree() && !trail && super.shouldBeSaved(); }

    /** 1.0.0: wild fairies don't go through portals either (a stand-in would turn up loose in the other world). */
    @Override public boolean canUsePortal(boolean allowPassengers) { return false; }
    private int leaveIn = -1;
    /** 0.25.2: when she storms off, she flies away from here, fast. */
    @Nullable private Vec3 fleeFrom;
    private int wanderIn;

    /** 0.39.0: her own voice (see {@link FairyPitch}). */
    @Override public void playSound(net.minecraft.sounds.SoundEvent s, float volume, float pitch) { super.playSound(s, volume, FairyPitch.apply(s, pitch, getUUID())); }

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
        // 0.28.0: a fairy house only draws fairies that are already about; it no longer makes more spawn
        double chance = Config.WILD_SPAWN_CHANCE.get() * (fullMoonNight(level) ? Config.WILD_FULL_MOON.get() : 1.0);
        // 0.38.0 (review): no nearby limit any more; the
        // game's own AMBIENT mob cap and despawning far away keep the numbers in check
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
        builder.define(TRAIT, -1);
        builder.define(IN_SWARM,false);
    }

    public int getColor() { return entityData.get(COLOR); }

    // ---- 0.31.0 (W1): wild fairies have a trait, and it changes befriending

    private static final cubicdreams.fairycompanion.data.FairyProfile.Trait[] TRAITS = cubicdreams.fairycompanion.data.FairyProfile.Trait.values();
    /** Her trait; picked at random the first time it's asked for. */
    public cubicdreams.fairycompanion.data.FairyProfile.Trait getTrait() {
        int i = entityData.get(TRAIT);
        if (i < 0 || i >= TRAITS.length) { i = random.nextInt(TRAITS.length); if (!level().isClientSide) entityData.set(TRAIT, i); }
        return TRAITS[i];
    }
    /** The trait as the client sees it, or null before the server picked one. */
    @Nullable public cubicdreams.fairycompanion.data.FairyProfile.Trait shownTrait() { int i = entityData.get(TRAIT); return i < 0 || i >= TRAITS.length ? null : TRAITS[i]; }
    public void setTrait(cubicdreams.fairycompanion.data.FairyProfile.Trait t) { entityData.set(TRAIT, t.ordinal()); }
    private boolean traitIs(cubicdreams.fairycompanion.data.FairyProfile.Trait t) { return Config.WILD_TRAITS.get() && getTrait() == t; }
    /** Cheeky: the one wish she only pretends to want, and in which round. Dreamy: whether she forgot her wish already. */
    private String fake = "";
    private int cheekyRound = -1;
    private boolean forgot;
    /** Shy: ticks she won't take gifts after someone ran at her; when she last complained. */
    private int startled, startledSaid;
    public String getFake() { return fake; }
    public boolean hasForgotten() { return forgot; }
    public boolean isStartled() { return startled > 0; }
    /** Seconds between Diligent's wishes showing up in the bubble. */
    public static int REVEAL_TICKS = 600;
    /** How many of her wishes show in the bubble: all, or for a Diligent fairy one more every 30 s. */
    public int revealed() {
        if (!traitIs(cubicdreams.fairycompanion.data.FairyProfile.Trait.DILIGENT)) return wishList.size();
        return Math.min(wishList.size(), 1 + outTicks / REVEAL_TICKS);
    }
    /** The round's time limit in ticks (Bold: 20 % longer, 6 minutes by default). */
    public int roundTicks() {
        int limit = Config.WILD_ROUND_MINUTES.get() * 1200;
        return traitIs(cubicdreams.fairycompanion.data.FairyProfile.Trait.BOLD) ? limit * 6 / 5 : limit;
    }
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
        wishes = FairyFarewell.locketWishes(p, wishes); // 1.1.0: a Fairy Locket makes it one fewer
        loveRound = random.nextInt(wishes);
        love = "";
        fake = "";
        forgot = false;
        cheekyRound = traitIs(cubicdreams.fairycompanion.data.FairyProfile.Trait.CHEEKY) ? random.nextInt(wishes) : -1;
        riddle = null;
        riddleTries = 0;
        riddleRound = Config.RIDDLES.get() && random.nextInt(3) == 0 ? random.nextInt(wishes) : -1; // 1.1.0: 1 in 3, one wish is a riddle
        precious = ItemStack.EMPTY;
        showTicks = 0;
        if (random.nextDouble() < Config.PRECIOUS_CHANCE.get()) { // 1.1.0: a precious wish, alongside the first round
            ItemStack best = FairyPrecious.pick(p);
            if (!best.isEmpty()) { precious = best.copy(); preciousTicks = FairyPrecious.WISH_TICKS; }
        }
        setPersistenceRequired();
        nextGroup(p);
    }

    @Nullable public FairyWishes.Group getGroup() { return group; }
    public String getLove() { return love; }
    public java.util.List<String> getWishList() { return java.util.List.copyOf(wishList); }
    /** For tests: this round's group and exact wishes, and her love. */
    public void setRound(FairyWishes.Group g, java.util.List<String> wishes, String loved) {
        group = g; wishList.clear(); wishList.addAll(wishes); love = loved; fake = ""; showWish();
    }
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

    /** The next round (0.28.0): a group she hasn't asked yet and its wish list; her love hides in one round's list. */
    private void nextGroup(@Nullable Player p) {
        var sp = p instanceof net.minecraft.server.level.ServerPlayer s ? s : null;
        group = FairyWishes.pick(asked, sp, random); // 0.39.1: a group you know at least two kinds of
        asked.add(group.key());
        wishList.clear();
        wishList.addAll(FairyWishes.wishList(group, sp, p == null ? java.util.List.of() : gifts(p), random));
        if (asked.size() - 1 == loveRound && love.isEmpty() && !wishList.isEmpty()) love = wishList.get(random.nextInt(wishList.size()));
        if (granted == cheekyRound && fake.isEmpty()) { // Cheeky: one wish on this list she only pretends to want
            var pick = wishList.stream().filter(w -> !w.equals(love)).toList();
            if (pick.size() > 1) fake = pick.get(random.nextInt(pick.size()));
        }
        outTicks = 0; // 0.28.0: each round has its own clock
        if (granted == riddleRound && riddle == null) { riddle = FairyRiddles.pick(random); riddleTries = 0; riddleRound = -1; askRiddle(p); }
        showWish();
    }

    private void askRiddle(@Nullable Player p) {
        if (p == null || riddle == null) return;
        sayOne(p, "riddle_ask");
        p.displayClientMessage(Component.translatable("riddle.cubicdreams_fairy_companion." + riddle.index()).withStyle(net.minecraft.ChatFormatting.LIGHT_PURPLE), false);
        sayOne(p, "riddle_how");
    }

    /** An empty-handed click during a riddle: the answer showing now. */
    private void answerRiddle(net.minecraft.server.level.ServerPlayer p) {
        if (riddle == null || ponderTicks > 0) return;
        ServerLevel sl = (ServerLevel) level();
        if (rightShowing()) {
            sayOne(p, "riddle_right");
            cubicdreams.fairycompanion.entity.FairyFx.particles(sl, ParticleTypes.HEART, getX(), getY() + 0.4, getZ(), 6, 0.25, 0.25, 0.25, 0);
            pondering = new ItemStack(riddle.shown().get(riddle.right())); // counts as a granted wish (decide), though it's nothing you gave
            riddleAnswered = true;
            riddle = null;
            entityData.set(WISH, pondering.copy());
            ponderTicks = 30;
            level().playSound(null, blockPosition(), FairyCompanion.SOUND_GIGGLE.get(), SoundSource.NEUTRAL, 0.7F, FairyPitch.apply(FairyCompanion.SOUND_GIGGLE.get(), 1.4F, getUUID()));
            return;
        }
        level().playSound(null, blockPosition(), FairyCompanion.SOUND_GIGGLE.get(), SoundSource.NEUTRAL, 0.6F, FairyPitch.apply(FairyCompanion.SOUND_GIGGLE.get(), 1.7F, getUUID()));
        if (++riddleTries < 2) { sayOne(p, "riddle_wrong"); return; }
        sayOne(p, "riddle_wrong_again", askName()); // no harm done: back to an ordinary wish
        riddle = null;
        showWish();
    }
    private boolean riddleAnswered;

    /** The thought bubble shows her wishes one after another. */
    private void showWish() {
        if (!precious.isEmpty() && (tickCount / 40) % 2 == 0) { entityData.set(WISH, precious.copyWithCount(1)); return; } // 1.1.0: her precious wish, every other turn
        if (riddle != null) { entityData.set(WISH, new ItemStack(riddle.shown().get(shownAnswer()))); return; } // 1.1.0: the riddle's answers in turn
        if (wishList.isEmpty()) { entityData.set(WISH, ItemStack.EMPTY); return; }
        String id = wishList.get((tickCount / 40) % Math.max(1, revealed()));
        entityData.set(WISH, new ItemStack(BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse(id))));
    }

    /** How she feels about an item, for the round (0.28.0): only her wishes count. Iron first. */
    public enum Verdict { TREAT, TREAT_USED, IRON, LOVE, LIKE, NEUTRAL, FAKE }

    public Verdict verdict(Player p, ItemStack s) {
        if (s.is(FairyCompanion.FAIRY_TREAT.get())) return treatUsed ? Verdict.TREAT_USED : Verdict.TREAT;
        if (FairyWishes.isIron(s)) return Verdict.IRON;
        String id = wishFor(s);
        if (id == null) return Verdict.NEUTRAL;
        if (id.equals(fake)) return Verdict.FAKE;
        return id.equals(love) ? Verdict.LOVE : Verdict.LIKE;
    }

    /** The wish on her list this item answers (0.39.1): any item of the same kind, so any wool for "wool". Null if none. */
    @Nullable public String wishFor(ItemStack s) {
        if (group == null || s.isEmpty()) return null;
        for (String w : wishList) if (FairyWishes.answers(group, s.getItem(), w)) return w; // one wish per kind
        return null;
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
        var wl = new net.minecraft.nbt.ListTag();
        for (String w : wishList) wl.add(net.minecraft.nbt.StringTag.valueOf(w));
        t.put("WishList", wl);
        t.putInt("LoveRound", loveRound);
        t.putString("Love", love);
        if (!fake.isEmpty()) t.putString("Fake", fake);
        t.putInt("CheekyRound", cheekyRound);
        if (forgot) t.putBoolean("Forgot", true);
        if (!pondering.isEmpty()) t.put("Pondering", pondering.save(registryAccess()));
        var list = new net.minecraft.nbt.ListTag();
        for (String g : asked) list.add(net.minecraft.nbt.StringTag.valueOf(g));
        t.put("Groups", list);
        return t;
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
        wishList.clear();
        for (var e : t.getList("WishList", net.minecraft.nbt.Tag.TAG_STRING)) wishList.add(e.getAsString());
        loveRound = t.contains("LoveRound") ? t.getInt("LoveRound") : random.nextInt(Math.max(1, wishes - granted)) + granted;
        love = t.contains("LoveRound") ? t.getString("Love") : ""; // before 0.28.0 the love was any item of the group
        fake = t.getString("Fake");
        cheekyRound = t.contains("CheekyRound") ? t.getInt("CheekyRound") : -1;
        forgot = t.getBoolean("Forgot");
        if (group == null) { asked.clear(); nextGroup(null); } // older saves: she starts this round fresh
        else if (wishList.isEmpty()) { // a fairy from before 0.28.0: this round gets its list now
            asked.remove(group.key());
            nextGroup(null);
        } else showWish();
        pondering = t.contains("Pondering") ? ItemStack.parseOptional(registryAccess(), t.getCompound("Pondering")) : ItemStack.EMPTY;
        ponderTicks = pondering.isEmpty() ? 0 : 10;
        if (!pondering.isEmpty()) entityData.set(WISH, pondering.copy());
    }

    private void say(Player p, String key, Object... args) {
        p.displayClientMessage(FairyVoice.msg("message.cubicdreams_fairy_companion." + key, args), false);
    }

    /** Every taming line has a few wordings (0.25.1): {@code key.0} to {@code key.(LINES-1)}, one at random. */
    public static final int LINES = 3;
    public static final String[] VOICE = {"wish_first", "wish_timer", "wish_resume", "wish_hurry", "wish_gave_up", "wish_next", "wish_last",
            "wish_love", "wish_neutral", "wish_iron", "wish_last_chance", "wish_leave", "wish_no_bottle",
            "wish_treat", "wish_treat_again", "wish_iron_worn", "wish_won", "shunned", "jar_restless", "jar_restless_more",
            "jar_escape", "jar_too_late", "circle_out", "wish_shy_run", "wish_cheeky_fake", "wish_dreamy_forgot",
            // 0.38.0 (review): befriending starts with an empty-handed right-click; walking away ends it
            "befriend_start", "befriend_start_cheeky", "befriend_start_shy", "befriend_start_bold", "befriend_start_dreamy", "befriend_start_diligent",
            "befriend_where", "befriend_left", "befriend_iron",
            // 0.38.0: circle warnings, the swarm and the shun
            "circle_warn_break", "circle_warn_bottle", "circle_warn_catch", "circle_swarm", "circle_swarm_gone", "shun_longer",
            // 1.0.5: the fairy from the jar who helped build a heart stone
            "stone_helper",
            // 1.1.0: precious wishes and riddles
            "precious_ask", "precious_thanks", "precious_admire", "precious_pout", "riddle_ask", "riddle_how", "riddle_right", "riddle_wrong", "riddle_wrong_again", "riddle_click"};
    public static net.minecraft.network.chat.Component line(RandomSource r, String key, Object... args) {
        return FairyVoice.msg("message.cubicdreams_fairy_companion." + key + "." + r.nextInt(LINES), args);
    }
    private void sayOne(Player p, String key, Object... args) { p.displayClientMessage(line(random, key, args), false); }

    /** Taming time while out: a warning a minute before the end, then it gives up and flies off wild. Also the pondering. */
    private void tickTaming(ServerLevel sl) {
        Player f = sl.getPlayerByUUID(friend);
        if (ponderTicks > 0) {
            if (ponderTicks % 10 == 0) cubicdreams.fairycompanion.entity.FairyFx.particles(sl, ParticleTypes.ENCHANT, getX(), getY() + 0.4, getZ(), 3, 0.15, 0.15, 0.15, 0.2);
            if (--ponderTicks == 0) { if (f == null) ponderTicks = 20; else decide(sl, f); } // waits for you to come back online
            return;
        }
        if (f != null && tickCount % 10 == 0 && walkedAway(f)) return;
        if (group != null && tickCount % 40 == 0 || riddle != null && tickCount % 20 == 0) showWish(); // the thought bubble shows her wishes in turn
        if (!precious.isEmpty() && tickCount % 10 == 0 && f instanceof net.minecraft.server.level.ServerPlayer sp0 && tickPrecious(sl, sp0)) return;
        if (tickCount % 5 == 0 && f instanceof net.minecraft.server.level.ServerPlayer sp) react(sl, sp);
        int limit = roundTicks();
        if (limit <= 0) return;
        outTicks++;
        if (outTicks == limit / 2 && !forgot && traitIs(cubicdreams.fairycompanion.data.FairyProfile.Trait.DREAMY)) { forget(f); return; }
        if (outTicks == limit - 1200 && f != null) sayOne(f, "wish_hurry", groupName());
        if (outTicks < limit) return;
        if (f != null) sayOne(f, "wish_gave_up");
        flyOff();
    }

    /** 0.39.1: she follows you; past {@link #CALL_AFTER} blocks she calls after you, past {@link #GIVE_UP} befriending ends. */
    public static double CALL_AFTER = 16, GIVE_UP = 32, FOLLOW_FROM = 4;
    private boolean calledAfter;

    /**
     * 0.39.1 (was 0.38.0's "she stays where you met her"): she follows you through the round, so you can fetch what she
     * wishes for. Left behind past {@link #CALL_AFTER} blocks (a fast horse, a pearl) she calls after you once; past
     * {@link #GIVE_UP}, or in another dimension, the befriending ends and she flies off (not a strike).
 */
    private boolean walkedAway(Player f) {
        double d = f.level() == level() ? f.distanceTo(this) : Double.MAX_VALUE;
        if (d > GIVE_UP) { sayOne(f, "befriend_left"); flyOff(); return true; }
        if (d > CALL_AFTER && !hasLineOfSight(f) && level() instanceof ServerLevel sl) { // 0.40.0 (sweep): stuck behind a wall or in a cave bend, she pops over to you
            cubicdreams.fairycompanion.entity.FairyFx.particles(sl, ParticleTypes.POOF, getX(), getY() + 0.3, getZ(), 4, 0.1, 0.1, 0.1, 0.01);
            Vec3 to = f.position().add(f.getLookAngle().multiply(-1.5, 0, -1.5)).add(0, 1.6, 0);
            teleportTo(to.x, to.y, to.z);
            goal = null;
            cubicdreams.fairycompanion.entity.FairyFx.particles(sl, ParticleTypes.POOF, getX(), getY() + 0.3, getZ(), 4, 0.1, 0.1, 0.1, 0.01);
            home = f.blockPosition();
            return false;
        }
        if (d > FOLLOW_FROM && ponderTicks <= 0 && startled <= 0) {
            goTo(f.position().add(0, 1.6, 0), d > 10 ? 1.8 : 1.2);
            home = f.blockPosition(); // her little hops and a Shy fairy's darting stay around you
        }
        if (d > CALL_AFTER && !calledAfter) { calledAfter = true; sayOne(f, "befriend_where"); playSound(FairyCompanion.SOUND_SAD.get(), 0.6F, 1.6F); }
        else if (d <= CALL_AFTER - 2) calledAfter = false;
        return false;
    }

    /**
     * 0.38.0 (review): walk up with an empty hand and no iron and right-click her: she stops, looks you over and makes her
     * demand. Replaces the jar's one-minute window. @return true if she started (or answered why she won't).
 */
    public boolean startBefriending(net.minecraft.server.level.ServerPlayer p) {
        if (friend != null || isLeaving() || !isFree() || !request.isEmpty() || ponderTicks > 0) return false;
        if (cubicdreams.fairycompanion.block.HeartStoneBlockEntity.shunned(p)) { sayOne(p, "shunned"); flyOff(); return true; }
        if (cubicdreams.fairycompanion.block.HeartStoneBlockEntity.angryNear((ServerLevel) level(), blockPosition())) {
            p.displayClientMessage(FairyVoice.msg("message.cubicdreams_fairy_companion.circle_angry"), true);
            return true;
        }
        if (Config.IRON_BOTHERS.get() && FairyWishes.ironPieces(p) > 0) { sayOne(p, "befriend_iron"); return true; }
        if (p.getData(FairyCompanion.FAIRY_DATA).roster().size() >= cubicdreams.fairycompanion.data.FairyData.MAX_ROSTER) { // 0.40.0 (sweep): not after three rounds of gifts
            p.displayClientMessage(FairyVoice.msg("message.cubicdreams_fairy_companion.roster_full", cubicdreams.fairycompanion.data.FairyData.MAX_ROSTER), false);
            return true;
        }
        if (befriendingOther(p)) { sayOne(p, "befriend_busy"); return true; } // 0.40.0 (sweep): one at a time, or two of them trail you and talk over each other
        if (role == Role.CIRCLE) leaveCircle(); // she leaves the circle for you
        home = blockPosition();
        calledAfter = false;
        startedAt = level().getGameTime();
        befriendBy(p);
        String voice = Config.WILD_TRAITS.get() ? "befriend_start_" + getTrait().key() : "befriend_start";
        sayOne(p, voice, askName());
        if (Config.WILD_ROUND_MINUTES.get() > 0) sayOne(p, "wish_timer"); // in her words, no numbers (0.25.0)
        if (!precious.isEmpty()) sayOne(p, "precious_ask", precious.getHoverName()); // 1.1.0
        level().playSound(null, blockPosition(), FairyCompanion.SOUND_HAPPY.get(), SoundSource.NEUTRAL, 0.7F, FairyPitch.apply(FairyCompanion.SOUND_HAPPY.get(), 1.7F, getUUID()));
        if (level() instanceof ServerLevel sl) cubicdreams.fairycompanion.entity.FairyFx.particles(sl, ParticleTypes.HEART, getX(), getY() + 0.5, getZ(), 3, 0.2, 0.1, 0.2, 0);
        FairyFarewell.befriending(p); // 1.1.0: a fairy you said goodbye to may rush in
        return true;
    }

    /** Whether this player is already befriending another wild fairy (0.40.0, sweep). */
    private boolean befriendingOther(Player p) {
        return !level().getEntitiesOfClass(WildFairyEntity.class, p.getBoundingBox().inflate(GIVE_UP + 8),
                w -> w != this && p.getUUID().equals(w.friend) && !w.isLeaving()).isEmpty();
    }

    /**
     * 0.38.0 (review): catching one in a jar startles the rest. Free wild fairies within {@link #SCATTER_RANGE} dart off in
     * random directions, and every wild fairy keeps {@link #SCARE_DISTANCE} blocks from you for {@link #SCARE_TICKS}, so you
     * can't fill several jars from one group.
 */
    public static double SCATTER_RANGE = 16, SCARE_DISTANCE = 12;
    public static long SCARE_TICKS = 2400;
    private static final java.util.Map<java.util.UUID, Long> SCARED_OF = new java.util.HashMap<>();
    public static void scare(Player p) { SCARED_OF.put(p.getUUID(), p.level().getGameTime() + SCARE_TICKS); }
    public static boolean scares(Player p) { Long t = SCARED_OF.get(p.getUUID()); return t != null && t > p.level().getGameTime(); }
    public static void forgetScares() { SCARED_OF.clear(); }

    private void scatterFrom(Player p) {
        if (!(level() instanceof ServerLevel sl)) return;
        for (WildFairyEntity w : sl.getEntitiesOfClass(WildFairyEntity.class, getBoundingBox().inflate(SCATTER_RANGE), w -> w != this && w.role == Role.WILD && w.friend == null && !w.isLeaving())) {
            double a = w.random.nextDouble() * Math.PI * 2;
            w.goTo(w.position().add(Math.cos(a) * 10, 1 + w.random.nextDouble() * 2, Math.sin(a) * 10), 1.8);
            cubicdreams.fairycompanion.entity.FairyFx.particles(sl, ParticleTypes.POOF, w.getX(), w.getY() + 0.3, w.getZ(), 3, 0.1, 0.1, 0.1, 0.01);
        }
        sl.playSound(null, blockPosition(), FairyCompanion.SOUND_SAD.get(), SoundSource.NEUTRAL, 0.8F, 1.9F);
        scare(p);
        p.displayClientMessage(FairyVoice.msg("message.cubicdreams_fairy_companion.scattered"), false); // 0.39.1 (play test): say why they keep away
    }

    /**
     * What you hold up, she reacts to (0.25.0), seen and heard only by you, within 6 blocks, when it changes: a cheer for
     * one of her wishes (her love looks like any other), a little poof for anything else (0.28.0); iron, she sneezes and backs
     * away from for as long as you hold it.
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
                cubicdreams.fairycompanion.entity.FairyFx.particles(sl, p, ParticleTypes.HAPPY_VILLAGER, false, x, y, z, 6, 0.2, 0.15, 0.2, 0);
                p.playNotifySound(FairyCompanion.SOUND_HAPPY.get(), SoundSource.NEUTRAL, 0.6F, 1.6F);
            }
            case IRON -> {
                cubicdreams.fairycompanion.entity.FairyFx.particles(sl, p, ParticleTypes.SNEEZE, false, x, getY() + 0.15, z, 6, 0.05, 0.05, 0.05, 0.03);
                cubicdreams.fairycompanion.entity.FairyFx.particles(sl, p, ParticleTypes.ANGRY_VILLAGER, false, x, y, z, 2, 0.15, 0.1, 0.15, 0);
                p.playNotifySound(SoundEvents.PANDA_SNEEZE, SoundSource.NEUTRAL, 0.6F, 1.9F);
            }
            case TREAT_USED -> {
                cubicdreams.fairycompanion.entity.FairyFx.particles(sl, p, ParticleTypes.CLOUD, false, x, y, z, 3, 0.1, 0.05, 0.1, 0.005);
                p.playNotifySound(FairyCompanion.SOUND_SAD.get(), SoundSource.NEUTRAL, 0.4F, 0.7F);
            }
            case NEUTRAL -> cubicdreams.fairycompanion.entity.FairyFx.particles(sl, p, ParticleTypes.POOF, false, x, y, z, 2, 0.1, 0.05, 0.1, 0.005);
            case FAKE -> { // she looks just as pleased: it's a trick
                cubicdreams.fairycompanion.entity.FairyFx.particles(sl, p, ParticleTypes.HAPPY_VILLAGER, false, x, y, z, 6, 0.2, 0.15, 0.2, 0);
                p.playNotifySound(FairyCompanion.SOUND_HAPPY.get(), SoundSource.NEUTRAL, 0.6F, 1.6F);
            }
        }
    }

    private int ironGrumble, shyTicks;

    /**
     * Dreamy (W1): once, halfway through a round, she forgets what she wished for and asks for something else, with a fresh
     * clock. If her love was on the forgotten list, it moves to the new one; the forgotten round doesn't count as a round.
 */
    public void forget(@Nullable Player p) {
        forgot = true;
        if (asked.size() >= FairyWishes.Group.values().length) return; // nothing left to ask for
        int now = asked.size() - 1;
        if (!love.isEmpty() && wishList.contains(love)) { love = ""; loveRound = now + 1; }
        else if (loveRound > now) loveRound++;
        if (wishList.contains(fake)) fake = ""; // an unused trick moves to the new list
        nextGroup(p);
        lastHeld = "";
        if (p != null) sayOne(p, "wish_dreamy_forgot", askName());
        if (level() instanceof ServerLevel sl) cubicdreams.fairycompanion.entity.FairyFx.particles(sl, ParticleTypes.CLOUD, getX(), getY() + 0.5, getZ(), 4, 0.15, 0.1, 0.15, 0.005);
    }

    /** Shy (W1): a player sprinting within 6 blocks makes her dart away; the one befriending her hears about it. */
    private boolean fleeRunner() {
        if (startledSaid > 0) startledSaid -= 5;
        if (startled > 0) startled -= 5;
        if (!traitIs(cubicdreams.fairycompanion.data.FairyProfile.Trait.SHY)) return false;
        Player run = level().getNearestPlayer(getX(), getY(), getZ(), 6, e -> e instanceof Player pl && pl.isSprinting() && !pl.isSpectator());
        if (run == null) return false;
        Vec3 away = position().subtract(run.position()).multiply(1, 0, 1);
        away = away.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : away.normalize();
        Vec3 to = position().add(away.scale(5)).add(0, 0.6, 0);
        if (friend != null && home != null && to.distanceToSqr(Vec3.atCenterOf(home)) > 8 * 8) to = Vec3.atCenterOf(home).add(0, 1, 0); // she doesn't leave her spot
        goTo(to, 1.6);
        startled = 100;
        if (friend != null && run.getUUID().equals(friend) && startledSaid <= 0) { startledSaid = 600; sayOne(run, "wish_shy_run"); }
        return true;
    }

    /** Wild fairies keep away from iron (0.26.0): 2 blocks plus 2 per piece you wear or hold. True while she's backing off. */
    public boolean keepFromIron() {
        if (ironGrumble > 0) ironGrumble -= 5;
        Player near = null;
        double gap = 0;
        for (Player p : level().players()) {
            // 0.39.1 (play test): an angry swarm comes for you anyway, iron, a fresh catch or not
            if (FairyCircleWrath.swarmingFor(p, this) || friend == null && FairyShun.hostile(p)) continue;
            double r = Math.max(FairyWishes.ironDistance(p), friend == null && scares(p) ? SCARE_DISTANCE : 0); // 0.38.0: after a catch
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

    /** 1.0.5: circling the heart stone she helped make, for this many more ticks; then she flies off. */
    private int helperTicks;
    @javax.annotation.Nullable private Vec3 helperAt;

    // ---- 1.1.0: goodbyes and reunions (FairyFarewell). An "actor" is a fairy you said goodbye to, playing her part.

    /** 0 none, 1 saying goodbye, 2 flying by, 3 "HEY! It's you!" (waits to be clicked), 4 the same, rushing into a group. */
    public static final int FAREWELL = 1, FLYBY = 2, HEY = 3, GROUP = 4;
    private int actor, actorTicks, actorTier;
    @Nullable private java.util.UUID actorFor, actorProfile;
    private String actorName = "";
    @Nullable private cubicdreams.fairycompanion.data.FairyProfile.Trait actorTrait;
    private java.util.List<ItemStack> actorGifts = java.util.List.of();
    @Nullable private Vec3 actorFrom, actorTo;
    private boolean actorWaved;
    @Nullable private Component actorMemory;

    public boolean isActor() { return actor != 0; }
    public int actorKind() { return actor; }
    @Nullable java.util.UUID actorProfile() { return actorProfile; }

    /** Reunions are seen only by her former owner; a goodbye by everyone around. */
    @Override
    public boolean broadcastToPlayer(net.minecraft.server.level.ServerPlayer p) {
        if (actor >= FLYBY) return p.getUUID().equals(actorFor);
        return super.broadcastToPlayer(p);
    }

    private static WildFairyEntity actor(net.minecraft.server.level.ServerPlayer p, Vec3 at, cubicdreams.fairycompanion.data.FairyProfile q, int kind) {
        WildFairyEntity w = FairyCompanion.WILD_FAIRY.get().create(p.serverLevel());
        if (w == null) return null;
        w.moveTo(at.x, at.y, at.z, 0, 0);
        w.setColor(q.color());
        w.actor = kind;
        w.actorFor = p.getUUID();
        w.actorProfile = q.id();
        w.actorName = q.name();
        w.actorTrait = q.traitEnum();
        w.home = BlockPos.containing(at);
        if (!q.name().isEmpty()) { w.setCustomName(Component.literal(q.name())); w.setCustomNameVisible(kind != FLYBY); }
        p.serverLevel().addFreshEntity(w);
        return w;
    }

    /** She says goodbye: {@code tier} 0 (under 3 days), 1 (3 to 30 days) or 2 (30 days or more); the gifts come near the end. */
    static void farewell(net.minecraft.server.level.ServerPlayer p, Vec3 at, cubicdreams.fairycompanion.data.FairyProfile q, int tier,
                         java.util.List<ItemStack> gifts, @Nullable Component memory) {
        WildFairyEntity w = actor(p, at, q, FAREWELL);
        if (w == null) { for (ItemStack g : gifts) FairyFarewell.give(p, g); return; }
        w.actorTier = tier;
        w.actorGifts = java.util.List.copyOf(gifts);
        w.actorMemory = memory;
        w.poof();
    }

    /** A reunion: she flies by and waves ({@link #FLYBY}), or stops and waits for you ({@link #HEY}, {@link #GROUP}). */
    public static void reunion(net.minecraft.server.level.ServerPlayer p, cubicdreams.fairycompanion.data.FairyProfile q, int kind) {
        Vec3 look = p.getLookAngle().multiply(1, 0, 1);
        look = look.lengthSqr() < 1.0E-4 ? new Vec3(0, 0, 1) : look.normalize();
        Vec3 side = new Vec3(-look.z, 0, look.x);
        Vec3 eye = p.getEyePosition();
        Vec3 from = kind == FLYBY ? eye.add(side.scale(-14)).add(look.scale(4)).add(0, 2.5, 0) : eye.add(side.scale(kind == GROUP ? 6 : 9)).add(look.scale(6)).add(0, 1.5, 0);
        WildFairyEntity w = actor(p, from, q, kind);
        if (w == null) return;
        w.actorFrom = from;
        w.actorTo = kind == FLYBY ? eye.add(side.scale(14)).add(look.scale(4)).add(0, 2.5, 0) : null;
        w.sendTo(p, net.minecraft.core.particles.ParticleTypes.END_ROD, 6);
        if (kind != FLYBY) p.playNotifySound(FairyCompanion.SOUND_GIGGLE.get(), SoundSource.NEUTRAL, 0.8F, 1.5F);
    }

    private void sendTo(net.minecraft.server.level.ServerPlayer p, net.minecraft.core.particles.ParticleOptions type, int n) {
        p.serverLevel().sendParticles(p, type, false, getX(), getY() + 0.2, getZ(), n, 0.2, 0.2, 0.2, 0.02);
    }

    private void actorSay(Player p, String key, Object... args) {
        Object[] all = new Object[args.length + 1];
        all[0] = cubicdreams.fairycompanion.entity.FairyManager.displayName(actorName);
        System.arraycopy(args, 0, all, 1, args.length);
        p.displayClientMessage(FairyVoice.msg(actorTrait, "message.cubicdreams_fairy_companion." + key, all), false);
    }

    /** One tick of her part; false when she's done (then she drifts off or is gone). */
    private void actorStep(ServerLevel sl) {
        int t = actorTicks++;
        net.minecraft.server.level.ServerPlayer p = actorFor == null || !(sl.getPlayerByUUID(actorFor) instanceof net.minecraft.server.level.ServerPlayer sp) ? null : sp;
        if (p == null || p.level() != sl || (actor != FAREWELL && p.distanceToSqr(this) > 64 * 64)) { poof(); discard(); return; }
        Vec3 eye = p.getEyePosition();
        Vec3 look = p.getLookAngle().multiply(1, 0, 1);
        look = look.lengthSqr() < 1.0E-4 ? new Vec3(0, 0, 1) : look.normalize();
        Vec3 front = eye.add(look.scale(2.2)).add(0, -0.2 + 0.12 * Math.sin(t * 0.15), 0);
        getLookControl().setLookAt(p);
        switch (actor) {
            case FAREWELL -> farewellStep(sl, p, t, eye, front);
            case FLYBY -> {
                if (actorTo == null) { discard(); return; }
                getMoveControl().setWantedPosition(actorTo.x, actorTo.y, actorTo.z, 0.9);
                if (!actorWaved && distanceToSqr(p) < 7 * 7) {
                    actorWaved = true;
                    sendTo(p, ParticleTypes.HEART, 2);
                    p.playNotifySound(FairyCompanion.SOUND_HAPPY.get(), SoundSource.NEUTRAL, 0.7F, 1.4F);
                    actorSay(p, "reunion_flyby");
                }
                if (t > 220 || position().distanceToSqr(actorTo) < 1) { sendTo(p, ParticleTypes.END_ROD, 4); discard(); }
            }
            default -> { // HEY and GROUP: she rushes to you, then waits a minute for a click
                getMoveControl().setWantedPosition(front.x, front.y, front.z, t < 60 ? 1.8 : 1.0);
                if (t == 25) { actorSay(p, actor == GROUP ? "reunion_group" : "reunion_hey"); sendTo(p, ParticleTypes.HEART, 3); p.playNotifySound(FairyCompanion.SOUND_HAPPY.get(), SoundSource.NEUTRAL, 0.9F, 1.5F); }
                if (t == 600) actorSay(p, "reunion_wait");
                if (t % 20 == 0) sendTo(p, ParticleTypes.END_ROD, 1);
                if (t >= 1200) { actorSay(p, "reunion_later"); actor = 0; leaveIn = 60; }
            }
        }
    }

    private void farewellStep(ServerLevel sl, net.minecraft.server.level.ServerPlayer p, int t, Vec3 eye, Vec3 front) {
        int giftAt = actorTier == 0 ? 60 : actorTier == 1 ? 120 : 190;
        if (actorTier == 2 && t < 130) { // a slow circle around you
            double a = t * 0.07;
            getMoveControl().setWantedPosition(eye.x + Math.cos(a) * 1.8, eye.y + 0.2 + 0.2 * Math.sin(t * 0.2), eye.z + Math.sin(a) * 1.8, 1.1);
        } else if (actorTier == 2 && t < 175) { // then she sits on your shoulder for a moment
            Vec3 look = p.getLookAngle().multiply(1, 0, 1);
            look = look.lengthSqr() < 1.0E-4 ? new Vec3(0, 0, 1) : look.normalize();
            Vec3 sh = p.position().add(-look.z * 0.45, p.getBbHeight() - 0.15, look.x * 0.45);
            moveTo(sh.x, sh.y, sh.z);
            setDeltaMovement(Vec3.ZERO);
        } else getMoveControl().setWantedPosition(front.x, front.y, front.z, 1.0);
        if (t % 15 == 0) cubicdreams.fairycompanion.entity.FairyFx.particles(sl, ParticleTypes.END_ROD, getX(), getY() + 0.1, getZ(), 1, 0.1, 0.1, 0.1, 0.01);
        String tier = actorTier == 0 ? "short" : actorTier == 1 ? "mid" : "long";
        if (t == 0) actorSay(p, "farewell_" + tier);
        if (actorTier >= 1 && t == 55) {
            if (actorMemory != null) actorSay(p, "farewell_memory", actorMemory); else actorSay(p, "farewell_memory_plain");
        }
        if (actorTier == 2 && t == 110) actorSay(p, "farewell_thanks");
        if (actorTier == 2 && t == 140) { cubicdreams.fairycompanion.entity.FairyFx.particles(sl, ParticleTypes.HEART, getX(), getY() + 0.3, getZ(), 2, 0.1, 0.1, 0.1, 0); playSound(FairyCompanion.SOUND_HAPPY.get(), 0.6F, 1.3F); }
        if (t == giftAt) {
            for (ItemStack g : actorGifts) FairyFarewell.give(p, g);
            playSound(FairyCompanion.SOUND_CHIME.get(), 0.8F, 1.4F);
            actorSay(p, actorGifts.size() > 1 ? "farewell_gifts" : "farewell_gift");
        }
        if (t == giftAt + 30) {
            actorSay(p, "farewell_bye_" + tier);
            playSound(FairyCompanion.SOUND_GIGGLE.get(), 0.6F, 1.2F);
            actor = 0; // drifts up and away, in her own colour
            leaveIn = actorTier == 2 ? 90 : 60;
            trail = true;
        }
    }
    private boolean trail;
    @Nullable private BlockPos doorPlay;
    private int doorPlayTicks;

    // ---- 1.1.0: a precious wish (FairyPrecious) and a riddle (FairyRiddles) while you befriend her
    private ItemStack precious = ItemStack.EMPTY;
    private int preciousTicks, showTicks;
    private int riddleRound = -1, riddleTries;
    @Nullable private FairyRiddles.Riddle riddle;

    public ItemStack getPrecious() { return precious; }
    @Nullable public FairyRiddles.Riddle getRiddle() { return riddle; }
    /** Tests: the riddle, and which answer shows now. */
    public void setRiddle(@Nullable FairyRiddles.Riddle r) { riddle = r; riddleTries = 0; showWish(); }
    public int shownAnswer() { return riddle == null ? -1 : (tickCount / RIDDLE_TICKS) % 3; }
    /** Each answer shows for 3 s; a click just after it changed still counts for the one before (the bubble lags a little). */
    static final int RIDDLE_TICKS = 60, RIDDLE_GRACE = 8;
    private boolean rightShowing() {
        if (riddle == null) return false;
        if (shownAnswer() == riddle.right()) return true;
        return tickCount % RIDDLE_TICKS < RIDDLE_GRACE && (shownAnswer() + 2) % 3 == riddle.right();
    }
    /** Tests: the precious wish. */
    public void setPrecious(ItemStack s) { precious = s.copy(); preciousTicks = FairyPrecious.WISH_TICKS; showTicks = 0; showWish(); }

    /**
     * 1.0.5 (): the fairy
     * from the jar pops out where the heart stone was made, circles it three times scattering sparkles, says a line and flies off.
 */
    public static void helpedBuild(net.minecraft.server.level.ServerPlayer p, Vec3 at, int color) {
        ServerLevel sl = p.serverLevel();
        WildFairyEntity w = FairyCompanion.WILD_FAIRY.get().create(sl);
        if (w == null) return;
        w.moveTo(at.x, at.y, at.z, 0, 0);
        w.setColor(color);
        w.helperAt = at;
        w.helperTicks = 70;
        sl.addFreshEntity(w);
        w.poof();
        sl.playSound(null, BlockPos.containing(at), FairyCompanion.SOUND_GIGGLE.get(), SoundSource.NEUTRAL, 0.8F, 1.3F);
        w.sayOne(p, "stone_helper");
    }

    /** Let out of a jar too late, or after healing you: she zooms off and is gone. */
    public void zoomOff() { flyOff(); leaveIn = 30; }

    /** Out of her jar by herself (0.28.0): a poke, a push, and she's off. */
    public void popOut(Player p) { if (level() instanceof ServerLevel sl) stormOff(sl, p); }

    /** She stops wishing and flies off wild. */
    private void flyOff() {
        level().playSound(null, blockPosition(), FairyCompanion.SOUND_SAD.get(), SoundSource.NEUTRAL, 0.6F, FairyPitch.apply(FairyCompanion.SOUND_SAD.get(), 1.4F, getUUID()));
        friend = null;
        group = null;
        ponderTicks = 0;
        entityData.set(WISH, ItemStack.EMPTY);
        leaveIn = 40;
    }

    /**
     * 0.36.0 (): each fairy picks a light, medium or deep shade (35/45/20) from her biome's hues in the
     * fairy menu's 30 colours (FairyColors.HUES); one in eight is an odd one out from any hue. Columns: 0 red, 1 orange, 2 yellow,
     * 3 lime, 4 green, 5 teal, 6 blue, 7 purple, 8 pink, 9 brown. Plains, forests and the rest: any of the 30.
 */
    private int biomeColor(ServerLevelAccessor level, BlockPos pos) {
        var b = level.getBiome(pos);
        int[] hues;
        if (b.is(net.minecraft.tags.BiomeTags.IS_JUNGLE)) hues = new int[] {4, 3};
        else if (b.is(net.neoforged.neoforge.common.Tags.Biomes.IS_SNOWY)) hues = new int[] {6, 5};
        else if (b.is(net.minecraft.tags.BiomeTags.IS_OCEAN) || b.is(net.minecraft.tags.BiomeTags.IS_BEACH) || b.is(net.minecraft.tags.BiomeTags.IS_RIVER)) hues = new int[] {5, 6};
        else if (b.is(net.neoforged.neoforge.common.Tags.Biomes.IS_DESERT) || b.is(net.minecraft.tags.BiomeTags.IS_BADLANDS) || b.is(net.minecraft.tags.BiomeTags.IS_SAVANNA)) hues = new int[] {1, 2, 9};
        else if (b.is(net.neoforged.neoforge.common.Tags.Biomes.IS_SWAMP)) hues = new int[] {3, 4, 9};
        else if (b.is(net.minecraft.world.level.biome.Biomes.LUSH_CAVES)) hues = new int[] {3, 4};
        else if (b.is(net.minecraft.world.level.biome.Biomes.CHERRY_GROVE) || b.is(net.minecraft.world.level.biome.Biomes.FLOWER_FOREST)
                || b.is(net.minecraft.world.level.biome.Biomes.MEADOW) || b.is(net.minecraft.world.level.biome.Biomes.SUNFLOWER_PLAINS)) hues = new int[] {8, 8, 7};
        else if (b.is(net.minecraft.tags.BiomeTags.IS_TAIGA)) hues = new int[] {4, 5};
        else if (b.is(net.minecraft.tags.BiomeTags.IS_MOUNTAIN)) hues = new int[] {7, 6};
        else hues = null;
        var all = cubicdreams.fairycompanion.data.FairyColors.HUES;
        int hue = hues == null || random.nextInt(8) == 0 ? random.nextInt(all.length) : hues[random.nextInt(hues.length)];
        int roll = random.nextInt(100), shade = roll < 35 ? 0 : roll < 80 ? 1 : 2;
        return all[hue][shade].rgb();
    }
    public void setColor(int c) { entityData.set(COLOR, c & 0xFFFFFF); }

    @Override
    public net.minecraft.world.entity.SpawnGroupData finalizeSpawn(ServerLevelAccessor level, net.minecraft.world.DifficultyInstance difficulty,
                                                                   MobSpawnType reason, @Nullable net.minecraft.world.entity.SpawnGroupData data) {
        setColor(biomeColor(level, blockPosition()));
        getTrait(); // picked now, so Jade shows it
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
        if (swarmTicks > 0) { // 0.33.0: in a Swarm; if it stops renewing her (server hiccup), she just leaves
            if (--swarmTicks == 0) swarmScatter();
            return;
        }
        if (actor != 0 && level() instanceof ServerLevel sla) { actorStep(sla); return; } // 1.1.0: a goodbye or a reunion
        if (doorPlayTicks > 0 && doorPlay != null && level() instanceof ServerLevel sld) { // 1.1.0: a home fairy playing with a door
            doorPlayTicks--;
            if (FairyDoors.tryOpen(this, null, sld, doorPlay, sld.getGameTime())) playSound(FairyCompanion.SOUND_GIGGLE.get(), 0.4F, 1.6F);
            FairyDoors.tickPlay(this);
            if (doorPlayTicks == 0) { FairyDoors.forget(this); doorPlay = null; }
        }
        if (helperTicks > 0 && helperAt != null) { // 1.0.5: three quick circles over the new heart stone, then away
            double a = helperTicks * 0.27;
            getMoveControl().setWantedPosition(helperAt.x + Math.cos(a) * 0.9, helperAt.y + 0.3 + 0.15 * Math.sin(a * 2), helperAt.z + Math.sin(a) * 0.9, 1.4);
            if (helperTicks % 5 == 0 && level() instanceof ServerLevel sl)
                cubicdreams.fairycompanion.entity.FairyFx.particles(sl, ParticleTypes.END_ROD, getX(), getY() + 0.1, getZ(), 2, 0.1, 0.1, 0.1, 0.01);
            if (--helperTicks == 0) zoomOff();
            return;
        }
        if (leaveIn >= 0) { // flutter up and away, then vanish in a puff
            if (fleeFrom != null) { // storming off: away from you, far and fast
                Vec3 away = position().subtract(fleeFrom).multiply(1, 0, 1);
                away = away.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : away.normalize();
                setDeltaMovement(away.x * 0.6, 0.15, away.z * 0.6);
                getMoveControl().setWantedPosition(getX() + away.x * 4, getY() + 1, getZ() + away.z * 4, 3.0);
            } else if (trail) { // 1.1.0: after a goodbye, a slow climb with her colour trailing behind
                getMoveControl().setWantedPosition(getX() + 0.3, getY() + 2, getZ() + 0.3, 0.6);
                if (tickCount % 3 == 0 && level() instanceof ServerLevel slt) { int c = getColor();
                    cubicdreams.fairycompanion.entity.FairyFx.particles(slt, new DustParticleOptions(new Vector3f(((c >> 16) & 255) / 255F, ((c >> 8) & 255) / 255F, (c & 255) / 255F), 0.8F), getX(), getY() + 0.1, getZ(), 2, 0.05, 0.05, 0.05, 0); }
            } else getMoveControl().setWantedPosition(getX() + 0.5, getY() + 3, getZ() + 0.5, 1.5); // asked again every tick
            if (leaveIn-- == 0) { poof(); discard(); }
            return;
        }
        if (stuckAt != null) { // 0.31.0 (W4): caught in a cobweb until someone cuts her free
            setDeltaMovement(Vec3.ZERO);
            moveTo(stuckAt.getX() + 0.5, stuckAt.getY() + 0.3, stuckAt.getZ() + 0.5);
            if (tickCount % 10 == 0) FairyRequests.tick(this);
            return;
        }
        if (!request.isEmpty() && tickCount % 10 == 0) FairyRequests.tick(this);
        if (playLeft > 0 && playCentre != null) { // a playdate: dancing in the ring
            int t = playTicks - playLeft--;
            Vec3 d = ringR > 0 // 0.31.0 (W2): the full-moon ring dance, a wide slow circle with a little bob
                    ? playCentre.add(Math.cos(playPhase + t * 0.06) * ringR, 0.35 * Math.sin(t * 0.15 + playPhase * 3), Math.sin(playPhase + t * 0.06) * ringR)
                    : FairyPersonality.dance(playCentre, playPhase, t);
            getMoveControl().setWantedPosition(d.x, d.y, d.z, 1.6);
            if (t % 50 == 25 && level() instanceof ServerLevel sl) { cubicdreams.fairycompanion.entity.FairyFx.particles(sl, net.minecraft.core.particles.ParticleTypes.HEART, getX(), getY() + 0.3, getZ(), 1, 0.1, 0.1, 0.1, 0); playSound(FairyCompanion.SOUND_GIGGLE.get(), 0.35F, 1.5F + random.nextFloat() * 0.4F); }
            if (playLeft == 0) { playCentre = null; goal = null; }
            return;
        }
        if (insideTicks > 0) { // inside a fairy house for a while (0.24.0), then out again with a puff
            if (--insideTicks == 0) { setInvisible(false); poof(); playSound(FairyCompanion.SOUND_GIGGLE.get(), 0.4F, 1.6F); }
            return;
        }
        // 0.26.0: away from iron. 0.26.2: only her movement changes (before, taming paused on those ticks)
        if ((role == Role.WILD || role == Role.CIRCLE) && tickCount % 5 == 0) shyTicks = keepFromIron() || fleeRunner() ? 5 : 0;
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
            level().playSound(null, blockPosition(), FairyCompanion.SOUND_CHIME.get(), SoundSource.AMBIENT, 0.25F, FairyPitch.apply(FairyCompanion.SOUND_CHIME.get(), 1.8F + random.nextFloat() * 0.3F, getUUID()));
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

    private void wander() {
        if (!isFree()) { // a stand-in flutters around its house or hovers over the grave
            wanderIn = 20 + random.nextInt(40);
            if (role == Role.HOUSE && Config.OPEN_DOORS.get() && random.nextInt(12) == 0 && level() instanceof ServerLevel sl) { // 1.1.0: opens and shuts a door, just for fun
                BlockPos door = FairyDoors.nearDoor(sl, home, 6, random);
                if (door != null) { doorPlay = door; doorPlayTicks = 80; goTo(Vec3.atCenterOf(door), 0.9); return; }
            }
            flyNear(Vec3.atCenterOf(home), roam() * 0.6, role == Role.GRAVE ? 0.8 : 0.5, role == Role.GRAVE ? 2.0 : 3.0, 0.7);
            return;
        }
        if (FairyMischief.busy(this)) { wanderIn = 10; return; }
        if (!request.isEmpty()) { wanderIn = 20; return; } // 0.31.0 (W4): FairyRequests moves her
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
        if (role == Role.WILD) { // 1.1.0 (): she notices you
            Player seen = noticer();
            if (seen != null) {
                wanderIn = 20 + random.nextInt(20);
                Vec3 to = position().subtract(seen.position()).multiply(1, 0, 1);
                to = to.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : to.normalize();
                flyNear(seen.getEyePosition().add(to.scale(2.5)), 0.6, -0.4, 0.4, 0.7);
                return;
            }
        }
        wanderIn = 50 + random.nextInt(90);
        Vec3 from = position();
        boolean swoop = random.nextInt(8) == 0; // now and then a high loop for show, then back down
        for (int i = 0; i < 8; i++) {
            double a = random.nextDouble() * Math.PI * 2, d = 4 + random.nextDouble() * 6;
            double tx = from.x + Math.cos(a) * d, tz = from.z + Math.sin(a) * d;
            Vec3 t = new Vec3(tx, flightY(tx, tz, swoop), tz);
            if (t.distanceToSqr(Vec3.atCenterOf(home)) > roam() * roam()) continue; // it keeps to its own patch
            if (!level().noCollision(this, getBoundingBox().move(t.subtract(position())))) continue;
            goTo(t, 0.8);
            return;
        }
    }

    /**
     * 1.1.0: how high she flies over (x, z): 1 to 8 blocks above whatever is below (ground, water or tree tops), so she rises
     * and dips with the land instead of keeping the height where she first appeared. Under a roof or in a cave (her home
     * well below the open sky) she keeps the old 0.8 to 3.8 above her home. A swoop goes 8 to 13 up.
 */
    public double flightY(double x, double z, boolean swoop) {
        int top = level().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, net.minecraft.util.Mth.floor(x), net.minecraft.util.Mth.floor(z));
        BlockPos h = home != null ? home : blockPosition();
        if (h.getY() < top - 6) return h.getY() + 0.8 + random.nextDouble() * 3;
        return top + (swoop ? 8 + random.nextDouble() * 5 : 1 + random.nextDouble() * 7);
    }

    /** 1.1.0: a player within 12 blocks holding a glass bottle, a Fairy Treat or something she likes, whom she comes down to. */
    @Nullable
    public Player noticer() {
        return level().getNearestPlayer(getX(), getY(), getZ(), NOTICE_RANGE, e -> e instanceof Player pl && !pl.isSpectator()
                && (holdsLure(pl.getMainHandItem()) || holdsLure(pl.getOffhandItem())));
    }
    static final double NOTICE_RANGE = 12;
    static boolean holdsLure(ItemStack s) {
        if (s.isEmpty()) return false;
        if (s.is(Items.GLASS_BOTTLE) || s.is(FairyCompanion.FAIRY_TREAT.get())) return true;
        for (FairyWishes.Group g : FairyWishes.Group.values()) if (g.has(s)) return true;
        return false;
    }

    @Nullable private Vec3 goal;
    @Nullable private Vec3 playCentre;
    private double playPhase;
    private int playTicks, playLeft, followLeft;
    @Nullable private net.minecraft.world.entity.Entity followFairy;

    public boolean isPlaying() { return playLeft > 0; }
    private double ringR;

    /** 0.31.0 (W2): dances in the full-moon ring around {@code centre}, {@code radius} blocks out, for {@code ticks}. */
    public void ringDance(Vec3 centre, double phase, double radius, int ticks) {
        playCentre = centre; playPhase = phase; playTicks = ticks; playLeft = ticks; ringR = radius;
    }
    public boolean isRingDancing() { return playLeft > 0 && ringR > 0; }

    // ---- 0.31.0 (W4): a fairy in trouble asks for help (FairyRequests)

    /** "lost", "web", "home" or "" (none); who she asked; until when; the stone it's about; where she's stuck; her webbed friend. */
    String request = "";
    @Nullable java.util.UUID helper, webFriend;
    long requestUntil;
    @Nullable BlockPos reqStone, stuckAt;
    public String getRequest() { return request; }
    @Nullable public java.util.UUID getHelper() { return helper; }
    @Nullable public BlockPos getStuckAt() { return stuckAt; }
    public boolean isStuck() { return stuckAt != null; }
    void showItem(ItemStack s) { entityData.set(WISH, s.copyWithCount(1)); }
    void goToward(Vec3 t, double speed) { goTo(t, speed); }

    /** Joins a playdate around {@code centre}; afterwards, if {@code friend} is given, follows that fairy for a minute. */
    public void playdate(Vec3 centre, double phase, int ticks, @Nullable net.minecraft.world.entity.Entity friend) {
        playCentre = centre; playPhase = phase; playTicks = ticks; playLeft = ticks; ringR = 0;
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
        if (level() instanceof ServerLevel sl) cubicdreams.fairycompanion.entity.FairyFx.particles(sl, ParticleTypes.HEART, p.getX(), p.getY() + 1.2, p.getZ(), 5, 0.4, 0.4, 0.4, 0);
        level().playSound(null, blockPosition(), FairyCompanion.SOUND_HEAL.get(), SoundSource.NEUTRAL, 0.8F, 1.5F);
        leaveIn = 40;
    }

    public boolean isLeaving() { return leaveIn >= 0; }

    private void poof() {
        if (!(level() instanceof ServerLevel sl)) return;
        int c = getColor();
        cubicdreams.fairycompanion.entity.FairyFx.particles(sl, new DustParticleOptions(new Vector3f(((c >> 16) & 255) / 255F, ((c >> 8) & 255) / 255F, (c & 255) / 255F), 1.0F),
                getX(), getY() + 0.15, getZ(), 12, 0.2, 0.2, 0.2, 0);
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (cubicdreams.fairycompanion.Machines.is(player)) return InteractionResult.PASS; // 0.40.4: no machines
        ItemStack held = player.getItemInHand(hand);
        // 1.0.0 (play test 3): your fairy guarding your grave comes back to you when you touch her
        if (role == Role.GRAVE && owner != null && player.getUUID().equals(owner)) {
            if (!level().isClientSide && player instanceof net.minecraft.server.level.ServerPlayer sp) FairyGrave.end(sp, true);
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        if ((actor == HEY || actor == GROUP) && player.getUUID().equals(actorFor)) { // 1.1.0: a reunion; one click brings her home
            if (!level().isClientSide && player instanceof net.minecraft.server.level.ServerPlayer sp && actorProfile != null && FairyFarewell.rejoin(sp, actorProfile)) { poof(); discard(); }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        if (role == Role.HOUSE && hand == InteractionHand.MAIN_HAND && held.isEmpty() && owner != null && player.getUUID().equals(owner)) { // 1.2.0: hello, and her job
            if (!level().isClientSide && player instanceof net.minecraft.server.level.ServerPlayer sp && home != null
                    && level().getBlockEntity(home) instanceof cubicdreams.fairycompanion.block.FairyHouseBlockEntity be) be.clicked(sp, this);
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        if (!isFree()) return InteractionResult.PASS;
        if ("lost".equals(request) && FairyRequests.isKeepsakeFor(held, this)) { // 0.31.0 (W4): her lost keepsake, back
            if (!level().isClientSide && player instanceof net.minecraft.server.level.ServerPlayer sp) FairyRequests.returned(this, sp, held);
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        if (friend != null && player.getUUID().equals(friend) && !held.isEmpty() && !held.is(Items.GLASS_BOTTLE) && !isLeaving()) {
            if (!level().isClientSide && player instanceof net.minecraft.server.level.ServerPlayer sp) grant(sp, held);
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        if (held.isEmpty() && hand == InteractionHand.MAIN_HAND && friend != null && player.getUUID().equals(friend) && !isLeaving() && riddle != null) {
            if (!level().isClientSide && player instanceof net.minecraft.server.level.ServerPlayer sp) answerRiddle(sp); // 1.1.0: the answer showing now
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        if (held.isEmpty() && hand == InteractionHand.MAIN_HAND && friend != null && player.getUUID().equals(friend) && !isLeaving()) {
            if (!level().isClientSide) cancelClick(player); // 0.39.1: three empty-hand clicks call it off
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        if (held.isEmpty() && hand == InteractionHand.MAIN_HAND && friend == null) { // 0.38.0: befriending starts here
            if (level().isClientSide) return InteractionResult.SUCCESS;
            return player instanceof net.minecraft.server.level.ServerPlayer sp && startBefriending(sp) ? InteractionResult.CONSUME : InteractionResult.PASS;
        }
        if (!held.is(Items.GLASS_BOTTLE) || isLeaving() || !Config.WILD_CATCHING.get()) return InteractionResult.PASS;
        if (friend != null) { // once released, she won't go back in (0.25.0)
            if (!level().isClientSide) sayOne(player, "wish_no_bottle");
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        if (!level().isClientSide && player instanceof net.minecraft.server.level.ServerPlayer sp && !FairyCircleWrath.mayCatch(sp, this))
            return InteractionResult.sidedSuccess(false); // 0.38.0: a circle's fairy dodges and warns you first
        if (!level().isClientSide) {
            ItemStack jar = new ItemStack(FairyCompanion.FAIRY_JAR.get());
            cubicdreams.fairycompanion.item.FairyJarItem.setColor(jar, getColor());
            cubicdreams.fairycompanion.item.FairyJarItem.setTrait(jar, getTrait().key()); // 0.31.0: her trait goes with her
            cubicdreams.fairycompanion.item.FairyJarItem.setCaught(jar, level().getGameTime()); // her 15 minutes as a healer start now
            if (!player.getAbilities().instabuild) held.shrink(1);
            if (!player.getInventory().add(jar)) player.drop(jar, false);
            level().playSound(null, blockPosition(), SoundEvents.BOTTLE_FILL, SoundSource.PLAYERS, 0.8F, 1.6F);
            scatterFrom(player); // 0.38.0: the others take fright
            discard();
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    /** 0.39.1: empty-hand clicks on the fairy you're befriending, and when the last one was. Three within 5 s call it off. */
    private int cancelClicks;
    private long startedAt;
    private long cancelClickAt;
    public static final int CANCEL_CLICKS = 3;

    /** Every 10 ticks while her precious wish stands: showing it to her for 3 s counts as two wishes; after a minute she pouts. @return whether she's now yours. */
    private boolean tickPrecious(ServerLevel sl, net.minecraft.server.level.ServerPlayer p) {
        preciousTicks -= 10;
        if (p.distanceToSqr(this) < 5 * 5 && FairyPrecious.showing(p, precious)) {
            showTicks += 10;
            if (showTicks % 20 == 0) cubicdreams.fairycompanion.entity.FairyFx.particles(sl, ParticleTypes.WAX_ON, getX(), getY() + 0.3, getZ(), 2, 0.2, 0.1, 0.2, 0.02);
            if (showTicks >= FairyPrecious.SHOW_TICKS) {
                sayOne(p, "precious_admire", precious.getHoverName());
                precious = ItemStack.EMPTY;
                cubicdreams.fairycompanion.entity.FairyFx.particles(sl, ParticleTypes.HEART, getX(), getY() + 0.4, getZ(), 5, 0.25, 0.25, 0.25, 0);
                level().playSound(null, blockPosition(), FairyCompanion.SOUND_HAPPY.get(), SoundSource.NEUTRAL, 0.8F, FairyPitch.apply(FairyCompanion.SOUND_HAPPY.get(), 1.4F, getUUID()));
                granted = Math.min(wishes, granted + 2);
                if (granted >= wishes) { won(p, love); return true; }
                nextGroup(p);
                sayOne(p, granted == wishes - 1 ? "wish_last" : "wish_next", askName());
                return false;
            }
        } else showTicks = 0;
        if (preciousTicks <= 0) { sayOne(p, "precious_pout"); precious = ItemStack.EMPTY; showWish(); }
        return false;
    }

    /** She's yours: a companion with her love as her favourite thing and her own trait. */
    private void won(net.minecraft.server.level.ServerPlayer sp, String favourite) {
        FairyManager.befriend(sp, getColor(), favourite, Config.WILD_TRAITS.get() ? getTrait() : null);
        poof();
        discard();
    }

    /** You gave her your precious thing: she's yours at once, and gives it back in a game day. */
    private void borrow(net.minecraft.server.level.ServerPlayer p, ItemStack held) {
        ItemStack lent = held.split(held.getCount());
        precious = ItemStack.EMPTY;
        sayOne(p, "precious_thanks", lent.getHoverName());
        int before = p.getData(FairyCompanion.FAIRY_DATA).roster().size();
        won(p, love);
        var roster = p.getData(FairyCompanion.FAIRY_DATA).roster();
        FairyPrecious.lend(p, lent, roster.size() > before ? roster.get(roster.size() - 1) : null); // safe in your data even if she weren't befriended
    }

    private void cancelClick(Player p) {
        long now = level().getGameTime();
        if (now - startedAt < 40) return; // 0.40.0 (sweep): a double click that started the game doesn't count
        if (now - cancelClickAt > 100) cancelClicks = 0;
        cancelClickAt = now;
        if (++cancelClicks == 1) { sayOne(p, "befriend_cancel_ask"); return; } // "Is something wrong? Tap me twice more to say goodbye."
        if (cancelClicks < CANCEL_CLICKS) return;
        cancelClicks = 0;
        sayOne(p, "befriend_cancelled"); // no strike, no grudge: she just goes
        flyOff();
    }

    /**
     * Offering an item (0.28.0): a second Fairy Treat she hands back; iron (never touched): a poke, a push and she storms off at
     * once; anything not on her wish list (dropped nearby): a wrong gift, and after wild.wrongGifts she flies off; one of her
     * wishes (or a Fairy Treat) she takes and ponders ({@link #decide}).
 */
    private void grant(net.minecraft.server.level.ServerPlayer p, ItemStack held) {
        ServerLevel sl = (ServerLevel) level();
        if (ponderTicks > 0) return; // still thinking
        if (cubicdreams.fairycompanion.block.HeartStoneBlockEntity.angryNear(sl, blockPosition())) { // a broken circle: no wishes for a while
            cubicdreams.fairycompanion.entity.FairyFx.particles(sl, ParticleTypes.ANGRY_VILLAGER, getX(), getY() + 0.4, getZ(), 3, 0.15, 0.1, 0.15, 0);
            p.displayClientMessage(FairyVoice.msg("message.cubicdreams_fairy_companion.circle_angry"), true);
            return;
        }
        if (cubicdreams.fairycompanion.block.HeartStoneBlockEntity.shunned(p)) { // 0.28.0: you broke a fairy circle's heart stone
            sayOne(p, "shunned");
            flyOff();
            return;
        }
        if (startled > 0) { // Shy: still too startled to take anything
            cubicdreams.fairycompanion.entity.FairyFx.particles(sl, ParticleTypes.POOF, getX(), getY() + 0.4, getZ(), 2, 0.1, 0.05, 0.1, 0.005);
            if (startledSaid <= 0) { startledSaid = 600; sayOne(p, "wish_shy_run"); }
            return;
        }
        if (!precious.isEmpty() && FairyPrecious.matches(held, precious)) { borrow(p, held); return; } // 1.1.0
        if (riddle != null) { sayOne(p, "riddle_click"); return; } // 1.1.0: a riddle wants an answer, not a gift
        switch (verdict(p, held)) {
            case FAKE -> { // Cheeky: she only pretended; back it comes, at your feet, and no harm done
                toss(sl, p, held.split(1), 0, true);
                wishList.remove(fake);
                fake = "";
                cheekyRound = -1; // only once
                lastHeld = "";
                showWish();
                cubicdreams.fairycompanion.entity.FairyFx.particles(sl, ParticleTypes.NOTE, getX(), getY() + 0.5, getZ(), 3, 0.2, 0.1, 0.2, 0.5);
                level().playSound(null, blockPosition(), FairyCompanion.SOUND_GIGGLE.get(), SoundSource.NEUTRAL, 0.7F, FairyPitch.apply(FairyCompanion.SOUND_GIGGLE.get(), 1.5F, getUUID()));
                sayOne(p, "wish_cheeky_fake", askName());
            }
            case TREAT_USED -> sayOne(p, "wish_treat_again");
            case NEUTRAL -> { // she drops it a block or two away: a wrong gift
                toss(sl, p, held.split(1), 0.12, true);
                sayOne(p, "wish_neutral", askName());
                strike(p);
            }
            case IRON -> { // she won't even touch it, and storms off
                cubicdreams.fairycompanion.entity.FairyFx.particles(sl, ParticleTypes.SNEEZE, getX(), getY() + 0.15, getZ(), 6, 0.05, 0.05, 0.05, 0.03);
                level().playSound(null, blockPosition(), SoundEvents.PANDA_SNEEZE, SoundSource.NEUTRAL, 0.6F, 1.9F);
                sayOne(p, "wish_iron");
                stormOff(sl, p);
            }
            case TREAT, LIKE, LOVE -> {
                if (held.is(FairyCompanion.FAIRY_TREAT.get())) treatUsed = true;
                pondering = held.copyWithCount(1);
                held.consume(1, p);
                entityData.set(WISH, pondering.copy()); // she holds it up in her thought bubble while she thinks
                ponderTicks = 30;
                level().playSound(null, blockPosition(), FairyCompanion.SOUND_GIGGLE.get(), SoundSource.NEUTRAL, 0.5F, FairyPitch.apply(FairyCompanion.SOUND_GIGGLE.get(), 0.9F, getUUID()));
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
        cubicdreams.fairycompanion.entity.FairyFx.particles(sl, ParticleTypes.ANGRY_VILLAGER, getX(), getY() + 0.4, getZ(), 4, 0.2, 0.15, 0.2, 0);
        cubicdreams.fairycompanion.entity.FairyFx.particles(sl, ParticleTypes.CRIT, p.getX(), p.getY() + 1.2, p.getZ(), 6, 0.2, 0.2, 0.2, 0.1);
        level().playSound(null, blockPosition(), FairyCompanion.SOUND_SAD.get(), SoundSource.NEUTRAL, 0.8F, FairyPitch.apply(FairyCompanion.SOUND_SAD.get(), 1.6F, getUUID()));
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

    /** A wrong gift (anything not on her list): a warning when one is left; the last one and she flies off. */
    private void strike(Player p) {
        int max = Config.WILD_STRIKES.get();
        if (++strikes >= max) { sayOne(p, "wish_leave"); flyOff(); return; }
        if (strikes == max - 1) sayOne(p, "wish_last_chance");
    }

    /**
     * After pondering: the round is won (her love, or the last round: she's yours, with a line of her own, 0.28.0); the gift
     * is remembered for the gossip and left out of later wish lists.
 */
    private void decide(ServerLevel sl, @Nullable Player p) {
        ItemStack it = pondering;
        pondering = ItemStack.EMPTY;
        if (friend == null || group == null) return;
        boolean treat = it.is(FairyCompanion.FAIRY_TREAT.get());
        String id = BuiltInRegistries.ITEM.getKey(it.getItem()).toString();
        boolean loved = !treat && !riddleAnswered && !love.isEmpty() && love.equals(wishFor(it)); // 0.39.1: any item of her love's kind
        boolean fromRiddle = riddleAnswered;
        riddleAnswered = false;
        if (p != null && !treat && !fromRiddle) remember(p, id);
        if (it.is(Items.HONEY_BOTTLE) && !fromRiddle && p != null && !p.getAbilities().instabuild) p.getInventory().placeItemBackInInventory(new ItemStack(Items.GLASS_BOTTLE));
        granted++;
        cubicdreams.fairycompanion.entity.FairyFx.particles(sl, ParticleTypes.HEART, getX(), getY() + 0.4, getZ(), loved ? 12 : 3, 0.25, 0.25, 0.25, 0);
        level().playSound(null, blockPosition(), FairyCompanion.SOUND_HAPPY.get(), SoundSource.NEUTRAL, 0.8F, FairyPitch.apply(FairyCompanion.SOUND_HAPPY.get(), 1.2F + granted * 0.1F, getUUID()));
        if (p != null) {
            if (treat) sayOne(p, "wish_treat");
            else if (loved) sayOne(p, "wish_love", it.getHoverName());
        }
        lastHeld = "";
        if (!loved && granted < wishes) {
            nextGroup(p);
            if (p != null) {
                sayOne(p, granted == wishes - 1 ? "wish_last" : "wish_next", askName());
            }
            return;
        }
        // her love, or the last round: it becomes a companion
        if (p instanceof net.minecraft.server.level.ServerPlayer sp) {
            if (!loved) sayOne(sp, "wish_won");
            FairyManager.befriend(sp, getColor(), loved ? id : love, Config.WILD_TRAITS.get() ? getTrait() : null); // 0.27.0: her love stays her favourite; 0.31.0: so does her trait
            poof();
            discard();
        }
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("Color", getColor());
        tag.putString("Role", role.name());
        if (entityData.get(TRAIT) >= 0) tag.putString("Trait", getTrait().key());
        if (home != null && role == Role.CIRCLE) tag.putLong("Home", home.asLong());
        if (friend != null) tag.merge(tamingData());
        if (!request.isEmpty()) {
            tag.putString("Req", request);
            if (helper != null) tag.putUUID("ReqHelper", helper);
            tag.putLong("ReqUntil", requestUntil);
            if (reqStone != null) tag.putLong("ReqStone", reqStone.asLong());
            if (webFriend != null) tag.putUUID("WebFriend", webFriend);
        }
        if (stuckAt != null) tag.putLong("StuckAt", stuckAt.asLong());
        if (role == Role.WILD && home != null && !request.isEmpty()) tag.putLong("Home", home.asLong());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("Color")) setColor(tag.getInt("Color"));
        for (var t : TRAITS) if (t.key().equals(tag.getString("Trait"))) setTrait(t);
        if ("CIRCLE".equals(tag.getString("Role")) && tag.contains("Home")) { role = Role.CIRCLE; home = BlockPos.of(tag.getLong("Home")); }
        if (tag.hasUUID("Friend")) {
            friend = tag.getUUID("Friend");
            loadTaming(tag);
        }
        request = tag.getString("Req");
        helper = tag.hasUUID("ReqHelper") ? tag.getUUID("ReqHelper") : null;
        requestUntil = tag.getLong("ReqUntil");
        reqStone = tag.contains("ReqStone") ? BlockPos.of(tag.getLong("ReqStone")) : null;
        webFriend = tag.hasUUID("WebFriend") ? tag.getUUID("WebFriend") : null;
        stuckAt = tag.contains("StuckAt") ? BlockPos.of(tag.getLong("StuckAt")) : null;
        if (!request.isEmpty()) setPersistenceRequired();

    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide && tickCount % 6 == 0 && !getWish().isEmpty() && !isInvisible()) { // the thought bubble's little dots
            double a = tickCount * 0.4;
            level().addParticle(new DustParticleOptions(new Vector3f(1F, 1F, 1F), 0.4F),
                    getX() + Math.cos(a) * 0.3, getY() + getBbHeight() + 0.55, getZ() + Math.sin(a) * 0.3, 0, 0, 0);
        }
        if (level().isClientSide && tickCount % (FairyEntity.FEWER_PARTICLES ? 16 : 4) == 0 && !isInvisible()) {
            int c = getColor();
            level().addParticle(new DustParticleOptions(new Vector3f(((c >> 16) & 255) / 255F, ((c >> 8) & 255) / 255F, (c & 255) / 255F), 0.5F),
                    getX() + (random.nextDouble() - 0.5) * 0.25, getY() + 0.1, getZ() + (random.nextDouble() - 0.5) * 0.25, 0, -0.01, 0);
        }
    }
}
