package cubicdreams.fairycompanion.block;

import cubicdreams.fairycompanion.Config;
import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.FairyData;
import cubicdreams.fairycompanion.data.FairyWorldData;
import net.minecraft.core.GlobalPos;
import cubicdreams.fairycompanion.data.FairyProfile;
import cubicdreams.fairycompanion.entity.FairyHouse;
import cubicdreams.fairycompanion.entity.WildFairyEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.player.Player;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * A fairy house. While its area is loaded and its owner is online, the owner's parked fairies (not out, not
 * away) are shown flying around it as stand-ins in their own colours, up to {@code house.capacity}. The stand-ins are
 * never saved; the real fairies stay stored on the player, so nothing can be lost or duplicated. They also guard the
 * house ({@link cubicdreams.fairycompanion.entity.FairyMischief}).
 */
public class FairyHouseBlockEntity extends BlockEntity {
    @Nullable private UUID owner;
    /** Profile id → stand-in entity id. */
    private final Map<UUID, UUID> shown = new HashMap<>();

    public FairyHouseBlockEntity(BlockPos pos, BlockState state) { super(FairyBlocks.FAIRY_HOUSE_BE.get(), pos, state); }

    public void setOwner(UUID id) { owner = id; setChanged(); }
    @Nullable public UUID owner() { return owner; }
    public int shownCount() { return shown.size(); }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider r) {
        super.saveAdditional(tag, r);
        if (owner != null) tag.putUUID("Owner", owner);
        if (lastNear != 0) tag.putLong("LastNear", lastNear);
        if (musicAt != null) tag.putLong("MusicAt", musicAt.asLong());
        if (nextSong != 0) tag.putLong("NextSong", nextSong);
        tag.putLong("ChoreDay", choreDay);
        tag.putLong("ScholarDay", noteDay);
        tag.putBoolean("WelcomeDue", welcomeDue);
        tag.putIntArray("Today", today.clone());
        tag.putIntArray("SinceWelcome", since.clone());
    }

    /** Copies as many counters as fit. An older save may have fewer of them. */
    private static void readCounts(CompoundTag tag, String key, int[] dst) {
        int[] saved = tag.getIntArray(key);
        java.util.Arrays.fill(dst, 0);
        System.arraycopy(saved, 0, dst, 0, Math.min(saved.length, dst.length));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider r) {
        super.loadAdditional(tag, r);
        owner = tag.hasUUID("Owner") ? tag.getUUID("Owner") : null;
        lastNear = tag.getLong("LastNear");
        musicAt = tag.contains("MusicAt") ? BlockPos.of(tag.getLong("MusicAt")) : null;
        nextSong = tag.getLong("NextSong");
        choreDay = tag.contains("ChoreDay") ? tag.getLong("ChoreDay") : -1;
        noteDay = tag.contains("ScholarDay") ? tag.getLong("ScholarDay") : -1;
        welcomeDue = tag.getBoolean("WelcomeDue");
        readCounts(tag, "Today", today);
        readCounts(tag, "SinceWelcome", since);
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        clear();
        if (level instanceof ServerLevel sl) { var homes = GUARDED.get(sl.dimension()); if (homes != null) homes.remove(worldPosition); }
    }

    // Cache counts, never block entities or chunks. The saved residence map remains authoritative.
    private static final Map<net.minecraft.resources.ResourceKey<Level>, Map<BlockPos, Integer>> GUARDED = new HashMap<>();
    public static final int NO_SPAWN_UP = 16;
    private int residents;

    /**
     * How far the house reaches, for chores and against monsters: a number of blocks per assigned fairy, between a minimum and
     * a maximum. No fairies, no reach. If the maximum is 0 (no protection from monsters), chores use 32.
 */
    public static int homeRadius(int assigned) {
        int count = Math.min(assigned, Config.HOUSE_CAPACITY.get());
        if (count <= 0) return 0;
        int cap = Config.HOUSE_NO_SPAWN_RADIUS.get();
        return Math.min(cap == 0 ? 32 : cap, Math.max(Config.HOUSE_MIN_RADIUS.get(),
                count * Config.HOUSE_RADIUS_PER_FAIRY.get()));
    }

    /** Counts the fairies assigned here and notes it for the spawn check, which runs far too often to look it up. */
    private void updateResidents(ServerLevel level, Map<UUID, GlobalPos> homes) {
        var here = GlobalPos.of(level.dimension(), worldPosition);
        residents = java.util.Collections.frequency(homes.values(), here);
        GUARDED.computeIfAbsent(level.dimension(), k -> new HashMap<>()).put(worldPosition, residents);
    }

    /** Who lives where, also while the owner is offline. */
    private Map<UUID, GlobalPos> savedHomes(ServerLevel level) {
        return owner == null ? Map.of() : FairyWorldData.get(level.getServer()).residences.getOrDefault(owner, Map.of());
    }

    /** Check loaded homes without looking up owners or loading chunks on each spawn attempt. */
    public static boolean guards(ServerLevel level, BlockPos at) {
        var homes = GUARDED.get(level.dimension());
        if (homes == null || Config.HOUSE_NO_SPAWN_RADIUS.get() == 0) return false;
        for (var entry : homes.entrySet()) {
            var h = entry.getKey();
            if (entry.getValue() > 0 && Math.abs(h.getY() - at.getY()) <= NO_SPAWN_UP
                    && FairyHomeLife.inside(h, at, homeRadius(entry.getValue()))) return true;
        }
        return false;
    }

    public static void forgetGuarded() { GUARDED.clear(); }

    public static void registerEvents(net.neoforged.bus.api.IEventBus bus) {
        bus.addListener((net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent e) -> {
            if (!(e.getEntity() instanceof net.minecraft.world.entity.monster.Enemy) || !(e.getLevel() instanceof ServerLevel sl)) return;
            var t = e.getSpawnType();
            if (t != net.minecraft.world.entity.MobSpawnType.NATURAL && t != net.minecraft.world.entity.MobSpawnType.CHUNK_GENERATION && t != net.minecraft.world.entity.MobSpawnType.PATROL) return;
            if (guards(sl, e.getEntity().blockPosition())) e.setSpawnCancelled(true);
        });
    }

    /** The block was broken: stand-ins go, the record is cleared. The fairies themselves were never here. */
    void removed() {
        clear();
        if (level instanceof ServerLevel sl && owner != null) FairyHouse.removed(sl, owner, worldPosition);
    }

    private void clear() {
        if (level instanceof ServerLevel sl) for (UUID e : shown.values()) { var x = sl.getEntity(e); if (x != null) x.discard(); }
        shown.clear();
    }

    public static void serverTick(Level lvl, BlockPos pos, BlockState state, FairyHouseBlockEntity be) {
        if (!(lvl instanceof ServerLevel level)) return;
        if (level.getGameTime() % 20 != (pos.asLong() & 15)) {
            // Restore protection on the first tick, even before the staggered helper refresh.
            if (!GUARDED.getOrDefault(level.dimension(), Map.of()).containsKey(pos))
                be.updateResidents(level, be.savedHomes(level));
            return;
        }
        be.refresh(level);
        long t = level.getGameTime() / 20; // once a second from here
        if (t % 30 == 0 && Config.HOUSE_DECORATIONS.get()) be.measureComfort(level);
        if (t % 30 == 15 && Config.HOUSE_CHORES.get()) be.chore(level);
        if (t % 30 == 5 && !be.shown.isEmpty() && Config.HOUSE_BUSYWORK.get()) be.stations = FairyHomeLife.stations(level, pos, be.choreRange()); // 1.2.0
        if (t % 10 == 5 && Config.HOUSE_BUSYWORK.get()) be.busywork(level);
        if (Config.HOUSE_WELCOME.get() && be.welcome(level)) be.playAfter = t+10;
        if (Config.HOUSE_MOMENTS.get() && Config.HOUSE_PLAY.get() && t>=be.playAfter) {
            long shifted=t+10L*Math.floorMod(pos.hashCode(),6);
            int beat=Math.floorMod(shifted-7,60);
            // One scene of seven seconds a minute. "shifted" gives each house its own moment, so neighbours don't start together.
            if (beat<7 && !be.shown.isEmpty() && !be.partying(level)) be.performPlay(level,beat,Math.floorDiv(shifted-7,60));
        }
        if (Config.HOUSE_MOMENTS.get()) be.moments(level); // 1.3.0
    }

    // ------------------------------------------------------------------ 0.31.0 (W6): decorations make her house cosy

    /** Kinds of decoration within {@link #COMFORT_RANGE} blocks (0 to 5): flowers or plants, lights, books, carpets or wool, banners. */
    private int comfort = -1;
    public static final int COMFORT_RANGE = 6;
    public int comfort() { return Math.max(0, comfort); }

    /** Counts the kinds of decoration around the house; the owner hears about it when it gets cosier. */
    public void measureComfort(ServerLevel level) {
        boolean[] kinds = new boolean[5];
        cubicdreams.fairycompanion.entity.FairyScan.box(level, worldPosition.offset(-COMFORT_RANGE, -2, -COMFORT_RANGE), worldPosition.offset(COMFORT_RANGE, 4, COMFORT_RANGE), s -> !s.isAir() && decoration(s) >= 0,
                (q, s) -> kinds[decoration(s)] = true);
        int n = 0;
        for (boolean k : kinds) if (k) n++;
        if (comfort >= 0 && n > comfort && owner != null && level.getPlayerByUUID(owner) instanceof ServerPlayer p && p.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(worldPosition)) < 32 * 32)
            p.displayClientMessage(cubicdreams.fairycompanion.entity.FairyVoice.msg("message.cubicdreams_fairy_companion.house_cosier"), true);
        comfort = n;
    }

    /** Which kind of decoration a block is (0 to 4), or -1. */
    private static int decoration(BlockState s) {
        if (s.is(net.minecraft.tags.BlockTags.FLOWERS) || s.is(net.minecraft.tags.BlockTags.FLOWER_POTS) || s.is(net.minecraft.tags.BlockTags.SAPLINGS)) return 0;
        if (s.is(net.minecraft.world.level.block.Blocks.LANTERN) || s.is(net.minecraft.world.level.block.Blocks.SOUL_LANTERN) || s.is(net.minecraft.tags.BlockTags.CANDLES)
                || s.is(net.minecraft.world.level.block.Blocks.GLOWSTONE) || s.is(net.minecraft.world.level.block.Blocks.SEA_LANTERN) || s.is(net.minecraft.world.level.block.Blocks.SHROOMLIGHT)) return 1;
        if (s.is(net.neoforged.neoforge.common.Tags.Blocks.BOOKSHELVES) || s.is(net.minecraft.world.level.block.Blocks.CHISELED_BOOKSHELF) || s.is(net.minecraft.world.level.block.Blocks.LECTERN)) return 2;
        if (s.is(net.minecraft.tags.BlockTags.WOOL_CARPETS) || s.is(net.minecraft.tags.BlockTags.WOOL)) return 3;
        if (s.is(net.minecraft.tags.BlockTags.BANNERS)) return 4;
        return -1;
    }

    // ------------------------------------------------------------------ 0.31.0 (W5): chores near the house

    public static final int FAIRIES_PER_CHORE = 4;
    public int choreRange() { return homeRadius(residents); }
    /** Today's chores, for the note, and (1.2.0) the ones since you last came home: see {@link FairyHomeLife#COUNTS}. */
    private final int[] today = new int[FairyHomeLife.COUNTS.length], since = new int[FairyHomeLife.COUNTS.length];
    private long choreDay = -1;
    /** 1.2.0: the next helper to start the round, so they take turns. */
    private int turn;
    /** Starts the "today" counters again when a new Minecraft day begins. */
    private void checkDay() {
        if (level == null) return;
        long day = level.getDayTime() / 24000L;
        if (day == choreDay) return;
        choreDay = day;
        java.util.Arrays.fill(today, 0);
        setChanged();
    }

    /** Counts a finished chore, both for today and for the report when you come home. */
    private void count(int kind, int n) {
        checkDay();
        today[kind] += n;
        since[kind] += n;
        setChanged();
    }
    public int today(int kind) { checkDay(); return today[kind]; }

    /** Wheat in the pantry, or -1 without one. */
    public int pantryWheat(ServerLevel level) {
        var storage=chest(level);
        return storage==null ? -1 : storage.countItem(net.minecraft.world.item.Items.WHEAT);
    }

    /** The chest (or other container) right beside or under the house, if any. */
    @Nullable
    private net.minecraft.world.Container chest(ServerLevel level) {
        for (net.minecraft.core.Direction d : new net.minecraft.core.Direction[]{net.minecraft.core.Direction.NORTH, net.minecraft.core.Direction.SOUTH,
                net.minecraft.core.Direction.EAST, net.minecraft.core.Direction.WEST, net.minecraft.core.Direction.DOWN}) {
            BlockPos q = worldPosition.relative(d);
            BlockState s = level.getBlockState(q);
            if (s.getBlock() instanceof net.minecraft.world.level.block.ChestBlock cb) {
                var c = net.minecraft.world.level.block.ChestBlock.getContainer(cb, s, level, q, true);
                if (c != null) return c;
            } else if (level.getBlockEntity(q) instanceof net.minecraft.world.level.block.entity.BaseContainerBlockEntity c && !(c instanceof net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity)) return c;
        }
        return null;
    }

    /** Puts a stack in the chest; whatever doesn't fit stays in {@code s}. */
    private static void store(net.minecraft.world.Container c, ItemStack s) {
        for (int i = 0; i < c.getContainerSize() && !s.isEmpty(); i++) {
            ItemStack in = c.getItem(i);
            if (in.isEmpty()) { c.setItem(i, s.copy()); s.setCount(0); }
            else if (ItemStack.isSameItemSameComponents(in, s) && in.getCount() < in.getMaxStackSize()) {
                int n = Math.min(s.getCount(), in.getMaxStackSize() - in.getCount());
                in.grow(n);
                s.shrink(n);
            }
        }
        c.setChanged();
    }

    private static boolean fits(net.minecraft.world.Container c, ItemStack s) {
        for (int i = 0; i < c.getContainerSize(); i++) {
            ItemStack in = c.getItem(i);
            if (in.isEmpty() || ItemStack.isSameItemSameComponents(in, s) && in.getCount() + s.getCount() <= in.getMaxStackSize()) return true;
        }
        return false;
    }

    /**
     * Every 30 s, while her stand-ins are out and a chest is beside the house: one of them does one chore within the home radius,
     * harvesting a ripe crop (and replanting it), picking up something left lying on the ground for a while, or feeding two
     * animals of a kind (with food from the chest) so they have young. What she gathers goes in the chest, with a note.
 */
    public void chore(ServerLevel level) {
        if (shown.isEmpty()) return;
        var helpers = workers(level);
        if (helpers.isEmpty()) return;
        checkDay();
        boolean jobs = jobsForTests != null ? jobsForTests : Config.HOUSE_JOBS.get();
        if (jobs) for (WildFairyEntity w : helpers) guard(level, w); // 1.2.0: guards keep watch, chest or not
        var c = chest(level);
        if (c == null) return;
        // 0.38.0 (review): one chore every 30 s per 4 fairies at home (at least one)
        int chores = Math.max(1, helpers.size() / FAIRIES_PER_CHORE);
        WildFairyEntity last = null;
        for (int i = 0; i < chores; i++) {
            WildFairyEntity helper = helpers.get((turn + i) % helpers.size());
            // 1.2.0: her own job first, then she helps with the rest
            if (jobs && job(level, helper, c) || harvest(level, c, helper) || pickUp(level, c, helper) || feed(level, c, helper)) last = helper;
            else break; // nothing left to do
            FairyProfile q = profileOf(level, helper);
            if (q == null) continue;
            // 1.3.0: her favourite job gets one more go; (skills review) Companion 3 or more: one more chore
            if (jobs && FairyHomeLife.job(q) == FairyHomeLife.favourite(q)) job(level, helper, c);
            if (q.tier(cubicdreams.fairycompanion.data.FairyTree.Branch.COMPANION) >= 3 && !(jobs && job(level, helper, c))) { if (!harvest(level, c, helper) && !pickUp(level, c, helper)) feed(level, c, helper); }
        }
        turn = (turn + chores) % Math.max(1, helpers.size());
        if (last != null) note(c, last);
    }

    /** The stand-ins that are out and about. */
    java.util.List<WildFairyEntity> helpers(ServerLevel level) {
        java.util.List<WildFairyEntity> l = new java.util.ArrayList<>();
        for (UUID e : shown.values()) if (level.getEntity(e) instanceof WildFairyEntity w && w.isAlive()) l.add(w);
        return l;
    }

    /** In her bottle: she hides at 0 happiness and only comes out again at 10 (see FairyFocus). */
    public static boolean hiding(FairyProfile q) {
        return q.happiness() <= 0 || cubicdreams.fairycompanion.entity.FairyFocus.hiding(q);
    }

    /** Below 25 happiness she rests at home and does no chores. */
    public boolean canWork(ServerLevel level, WildFairyEntity w) {
        FairyProfile q = profileOf(level, w);
        return q != null && q.happiness() >= 25 && !hiding(q);
    }

    /** The fairies at home who feel well enough to work. */
    private List<WildFairyEntity> workers(ServerLevel level) {
        var active = helpers(level);
        active.removeIf(w -> !canWork(level, w));
        return active;
    }

    /** The profile a stand-in shows, or null. */
    @Nullable
    public FairyProfile profileOf(ServerLevel level, WildFairyEntity w) {
        if (owner == null) return null;
        ServerPlayer p = level.getServer().getPlayerList().getPlayer(owner);
        if (p == null && level.getPlayerByUUID(owner) instanceof ServerPlayer local) p = local;
        if (p == null) return null;
        for (var e : shown.entrySet()) if (e.getValue().equals(w.getUUID())) return p.getData(FairyCompanion.FAIRY_DATA).profile(e.getKey());
        return null;
    }

    /** 1.3.0: the jukebox a musician put a disc in (saved, so the disc goes back to the pantry), and the scholar's last note day. */
    @Nullable private BlockPos musicAt;
    /** 1.3.2 (): game time of her next song. */
    private long nextSong;
    /** Tests: the pause after her last song is over. */
    public void songDueForTests() { nextSong = 0; }
    private long noteDay = -1;

    /** Tests turn jobs on for one house only (the config is shared by every test running at the same time). */
    @Nullable public Boolean jobsForTests;

    /** A guard calls you at most once in 3 minutes per house. */
    public static final long GUARD_CALL_TICKS = 3600;
    private long nextGuardCall;

    /** 1.2.0: a guard flies at a monster near home, makes it glow and calls you (if you're within 96 blocks). */
    private boolean guard(ServerLevel level, WildFairyEntity w) {
        FairyProfile q = profileOf(level, w);
        if (q == null || FairyHomeLife.job(q) != FairyHomeLife.Job.GUARD) return false;
        var m = FairyHomeLife.guard(level, worldPosition, choreRange(), w);
        if (m == null) return false;
        count(FairyHomeLife.GUARDED, 1);
        long now = level.getGameTime();
        if (now < nextGuardCall) return true; // a mob farm next door shouldn't mean a shout every 30 s
        nextGuardCall = now + GUARD_CALL_TICKS;
        if (owner != null && level.getPlayerByUUID(owner) instanceof ServerPlayer p && p.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(worldPosition)) < 96 * 96)
            p.displayClientMessage(cubicdreams.fairycompanion.entity.FairyVoice.msg(q.traitEnum(), "message.cubicdreams_fairy_companion.guard_spotted", w.getDisplayName(), m.getDisplayName()), false);
        return true;
    }

    /** 1.2.0: her own job's chore. */
    private boolean job(ServerLevel level, WildFairyEntity w, net.minecraft.world.Container c) {
        FairyProfile q = profileOf(level, w);
        if (q == null) return false;
        int r = choreRange();
        switch (FairyHomeLife.job(q)) {
            case FARMER: return harvest(level, c, w);
            case TIDIER: return pickUp(level, c, w);
            case SHEPHERD: return feed(level, c, w);
            case GARDENER:
                if (FairyHomeLife.grow(level, worldPosition, r, w)) { count(FairyHomeLife.GROWN, 1); return true; }
                if (FairyHomeLife.plant(level, worldPosition, r, c, w)) { count(FairyHomeLife.PLANTED, 1); return true; }
                return false;
            case DECORATOR:
                if (FairyHomeLife.decorate(level, worldPosition, r, c, w)) { count(FairyHomeLife.DECORATED, 1); return true; }
                return false;
            case TINKERER:
                if (FairyHomeLife.mend(level, worldPosition, r, c, w)) { count(FairyHomeLife.MENDED, 1); return true; }
                return false;
            case COOK: {
                int n = FairyHomeLife.cook(level, worldPosition, r, c, w);
                if (n > 0) count(FairyHomeLife.COOKED, n);
                return n > 0;
            }
            case BREWER:
                if (FairyHomeLife.brew(level, worldPosition, r, c, w)) { count(FairyHomeLife.BREWED, 1); return true; }
                return false;
            case MUSICIAN: {
                if (musicAt != null) {
                    if (!FairyHomeLife.putBack(level, musicAt, c)) return false; // her song is still playing
                    musicAt = null;
                    setChanged();
                }
                if (level.getGameTime() < nextSong) return false; // 1.3.2: one song, then a long pause (house.musicMinutes)
                BlockPos at = FairyHomeLife.play(level, worldPosition, r, c, w);
                if (at == null) return false;
                musicAt = at;
                nextSong = level.getGameTime() + cubicdreams.fairycompanion.Config.HOUSE_MUSIC_MINUTES.get() * 1200L;
                setChanged();
                count(FairyHomeLife.PLAYED, 1);
                return true;
            }
            case SCHOLAR: {
                long day = level.getDayTime() / 24000L;
                if (noteDay == day || !FairyHomeLife.note(level, worldPosition, r, c, w, w.getDisplayName())) return false;
                noteDay = day;
                count(FairyHomeLife.NOTES, 1);
                return true;
            }
            default: return false;
        }
    }

    /** Ripe plants a farmer rolls per chore before she gives up (tests change this). */
    static int HARVEST_TRIES = 16;

    boolean harvest(ServerLevel level, net.minecraft.world.Container c, WildFairyEntity w) {
        List<BlockPos> ripe = new java.util.ArrayList<>(); // 0.32.0 (X1): sections without a ripe crop are skipped
        FairyHomeLife.scan(level, worldPosition, choreRange(), 2,
                s -> s.getBlock() instanceof net.minecraft.world.level.block.CropBlock cb && cb.isMaxAge(s), (q, s) -> ripe.add(q.immutable()));
        // 2.0.2: a full pantry or a crop without seeds used to roll every ripe plant in reach, up to 32 blocks around. A few
        // tries from a random start are enough: one plant that can't be harvested never blocks the others for long.
        int start = ripe.isEmpty() ? 0 : level.random.nextInt(ripe.size()), tries = HARVEST_TRIES;
        for (int i = 0; i < ripe.size() && tries > 0; i++) {
            BlockPos q = ripe.get((start + i) % ripe.size());
            BlockState s = level.getBlockState(q);
            if (!(s.getBlock() instanceof net.minecraft.world.level.block.CropBlock crop) || !crop.isMaxAge(s)) continue;
            if (s.hasBlockEntity() || s.is(cubicdreams.fairycompanion.entity.FairyTraining.NEVER_TOUCH)) continue;
            BlockState young = crop.getStateForAge(0);
            if (!young.is(crop) || !young.canSurvive(level, q)) continue;
            ItemStack seed = crop.getCloneItemStack(level, q, s);
            if (seed.isEmpty()) continue;
            tries--;
            var drops = net.minecraft.world.level.block.Block.getDrops(s, level, q, null);
            // Check every slot first. Commit the plan only if replacement succeeds.
            if (!HarvestStorage.insert(c, drops, seed.getItem(),
                    () -> level.getBlockState(q) == s && level.setBlock(q, young, 3))) continue;
            cubicdreams.fairycompanion.entity.FairyFx.particles(level, ParticleTypes.HAPPY_VILLAGER, q.getX() + 0.5, q.getY() + 0.5, q.getZ() + 0.5, 4, 0.3, 0.2, 0.3, 0);
            w.dartTo(net.minecraft.world.phys.Vec3.atCenterOf(q).add(0, 0.8, 0));
            count(FairyHomeLife.HARVESTED, 1);
            return true;
        }
        return false;
    }

    private boolean pickUp(ServerLevel level, net.minecraft.world.Container c, WildFairyEntity w) {
        int r = choreRange();
        var box = new net.minecraft.world.phys.AABB(worldPosition).inflate(r, 3, r);
        for (var e : level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, box, e -> FairyHomeLife.inside(worldPosition, e.blockPosition(), r) && e.isAlive() && e.getAge() > 200 && !e.hasPickUpDelay())) {
            ItemStack s = e.getItem().copy();
            int before = s.getCount();
            store(c, s);
            if (s.getCount() == before) continue; // no room for this one
            if (s.isEmpty()) e.discard(); else e.setItem(s);
            w.dartTo(e.position().add(0, 0.8, 0));
            count(FairyHomeLife.PICKED_UP, 1);
            return true;
        }
        return false;
    }

    private boolean feed(ServerLevel level, net.minecraft.world.Container c, WildFairyEntity w) {
        int r = choreRange();
        var box = new net.minecraft.world.phys.AABB(worldPosition).inflate(r, 3, r);
        var animals = level.getEntitiesOfClass(net.minecraft.world.entity.animal.Animal.class, box, a -> !cubicdreams.fairycompanion.entity.WildVisits.guest(a) && FairyHomeLife.inside(worldPosition, a.blockPosition(), r) && a.isAlive() && a.getAge() == 0 && a.canFallInLove());
        for (var a : animals) {
            long kind = animals.stream().filter(b -> b.getType() == a.getType()).count();
            long all = level.getEntitiesOfClass(net.minecraft.world.entity.animal.Animal.class, box, b -> FairyHomeLife.inside(worldPosition, b.blockPosition(), r) && b.getType() == a.getType()).size();
            if (kind < 2 || all >= 12) continue; // a pair to feed, and the pen isn't crowded
            var partner = animals.stream().filter(b -> b != a && b.getType() == a.getType()).findFirst().orElse(null);
            int slot = -1;
            for (int i = 0; i < c.getContainerSize() && slot < 0; i++) if (!c.getItem(i).isEmpty() && a.isFood(c.getItem(i)) && c.getItem(i).getCount() >= 2) slot = i;
            if (partner == null || slot < 0) continue;
            c.getItem(slot).shrink(2);
            c.setChanged();
            Player owner = this.owner == null ? null : level.getPlayerByUUID(this.owner);
            a.setInLove(owner);
            partner.setInLove(owner);
            w.dartTo(a.position().add(0, 1.5, 0));
            count(FairyHomeLife.FED, 2);
            return true;
        }
        return false;
    }

    /** Her note in the chest: what the fairies did today (one note, kept up to date). */
    private void note(net.minecraft.world.Container c, WildFairyEntity w) {
        List<net.minecraft.network.chat.Component> lines = new java.util.ArrayList<>();
        var style = net.minecraft.network.chat.Style.EMPTY.withItalic(false).withColor(net.minecraft.ChatFormatting.GRAY);
        for (int k = 0; k < today.length; k++) if (today[k] > 0) lines.add(net.minecraft.network.chat.Component.translatable("note.cubicdreams_fairy_companion." + FairyHomeLife.COUNTS[k], today[k]).withStyle(style));
        lines.add(net.minecraft.network.chat.Component.translatable("note.cubicdreams_fairy_companion.sign").withStyle(style.withColor(net.minecraft.ChatFormatting.LIGHT_PURPLE)));
        ItemStack note = null;
        for (int i = 0; i < c.getContainerSize(); i++) if (isNote(c.getItem(i))) note = c.getItem(i);
        if (note == null) {
            ItemStack n = new ItemStack(net.minecraft.world.item.Items.PAPER);
            CompoundTag t = new CompoundTag();
            t.putBoolean(NOTE, true);
            n.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA, net.minecraft.world.item.component.CustomData.of(t));
            n.set(net.minecraft.core.component.DataComponents.ITEM_NAME, net.minecraft.network.chat.Component.translatable("item.cubicdreams_fairy_companion.chore_note"));
            n.set(net.minecraft.core.component.DataComponents.LORE, new net.minecraft.world.item.component.ItemLore(lines));
            if (!fits(c, n)) return;
            store(c, n);
            return;
        }
        note.set(net.minecraft.core.component.DataComponents.LORE, new net.minecraft.world.item.component.ItemLore(lines));
        c.setChanged();
    }

    private static final String NOTE = "cubicdreams_fairy_companion_note";
    public static boolean isNote(ItemStack s) {
        return s.is(net.minecraft.world.item.Items.PAPER) && s.getOrDefault(net.minecraft.core.component.DataComponents.CUSTOM_DATA, net.minecraft.world.item.component.CustomData.EMPTY).copyTag().getBoolean(NOTE);
    }

    /** Shows the owner's parked fairies, hides those no longer parked. */
    public void refresh(ServerLevel level) {
        FairyHouseBlockEntity be = this;
        BlockPos pos = worldPosition;
        if (be.owner == null) {
            be.updateResidents(level, Map.of());
            return;
        }
        ServerPlayer p = level.getServer().getPlayerList().getPlayer(be.owner);
        if (p == null && level.getPlayerByUUID(be.owner) instanceof ServerPlayer sp) p = sp;
        Set<UUID> want = new HashSet<>();
        FairyData d = p == null ? null : p.getData(FairyCompanion.FAIRY_DATA);
        var homes = p == null ? be.savedHomes(level) : FairyHouse.residences(p);
        be.updateResidents(level, homes);
        if (d != null) {
            var out = d.outIds();
            var here = net.minecraft.core.GlobalPos.of(level.dimension(), pos);
            for (FairyProfile q : d.roster()) {
                if (want.size() >= Config.HOUSE_CAPACITY.get()) break;
                if (here.equals(homes.get(q.id())) && !out.contains(q.id()) && !q.isAway() && !hiding(q)) want.add(q.id());
            }
        }
        // remove stand-ins no longer parked (or gone)
        be.shown.entrySet().removeIf(e -> {
            var x = level.getEntity(e.getValue());
            if (want.contains(e.getKey()) && x != null && x.isAlive()) return false;
            if (x != null) { cubicdreams.fairycompanion.entity.FairyFx.particles(level, ParticleTypes.END_ROD, x.getX(), x.getY(), x.getZ(), 6, 0.2, 0.2, 0.2, 0.05); x.discard(); }
            return true;
        });
        // and add the missing ones, popping out of the house
        for (UUID id : want) {
            if (be.shown.containsKey(id)) continue;
            FairyProfile q = d.profile(id);
            WildFairyEntity w = FairyCompanion.WILD_FAIRY.get().create(level);
            if (w == null || q == null) continue;
            w.moveTo(pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, 0, 0);
            w.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), MobSpawnType.MOB_SUMMONED, null);
            w.setRole(WildFairyEntity.Role.HOUSE, pos, be.owner);
            w.setColor(q.color());
            w.setTrait(q.traitEnum()); // 1.2.0: her own voice at home
            if (!q.name().isEmpty()) w.setCustomName(net.minecraft.network.chat.Component.literal(q.name()));
            level.addFreshEntity(w);
            be.shown.put(id, w.getUUID());
        }
    }

    // ------------------------------------------------------------------ 1.2.0: busywork, welcome home, talking to her

    private java.util.List<BlockPos> stations = java.util.List.of();

    /** Every 10 s, sometimes: one of them flies over to a station near home and fusses over it. */
    public void busywork(ServerLevel level) {
        if (stations.isEmpty() || level.random.nextInt(3) == 0) return;
        var helpers = helpers(level);
        if (helpers.isEmpty()) return;
        BlockPos at = stations.get(level.random.nextInt(stations.size()));
        if (!FairyHomeLife.inside(worldPosition, at, choreRange())) return;
        FairyHomeLife.fuss(level, at, helpers.get(level.random.nextInt(helpers.size())));
    }

    /** You count as away beyond this, for at least {@link #AWAY_TICKS}; back within {@link #HOME_NEAR} they fly out to you. */
    public static final double AWAY_RANGE = 48, HOME_NEAR = 16;
    public static final long AWAY_TICKS = 6000;
    public static final int WELCOME_REGEN = 200;
    /** When you were last within {@link #AWAY_RANGE} (game time), saved. */
    private long lastNear;
    private boolean welcomeDue;
    // No scene before this moment: after a welcome, the greeting gets ten seconds first.
    private long playAfter;

    /** Plays one second of a home scene, but only while the owner is within 32 blocks to see it. */
    HomePlay.Scene performPlay(ServerLevel level,int beat,long turn) {
        if (owner==null || !(level.getPlayerByUUID(owner) instanceof ServerPlayer p)
                || !p.isAlive() || p.isSpectator() || p.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(worldPosition))>32*32)
            return null;
        return HomePlay.perform(this,level,workers(level),p,beat,turn);
    }
    public void forgetLastNear(long t) { lastNear = t; } // for the tests

    /** Once a second: notices you coming home after a while away, and the fairies fly out with a report. */
    public boolean welcome(ServerLevel level) {
        if (owner == null || !(level.getPlayerByUUID(owner) instanceof ServerPlayer p) || p.isSpectator()) return false;
        long now = level.getGameTime();
        double d2 = p.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(worldPosition));
        if (d2 > AWAY_RANGE * AWAY_RANGE) return false;
        if (lastNear == 0) { lastNear = now; setChanged(); return false; }
        if (now - lastNear >= AWAY_TICKS) welcomeDue = true;
        if (now / 200 != lastNear / 200) setChanged();
        lastNear = now;
        if (!welcomeDue || d2 > HOME_NEAR * HOME_NEAR) return false;
        var helpers = helpers(level);
        if (helpers.isEmpty()) return false; // nobody home to say hello yet; they will once they're out
        welcomeDue = false;
        WildFairyEntity first = helpers.get(level.random.nextInt(helpers.size()));
        for (int i = 0; i < helpers.size(); i++) {
            double a = i * Math.PI * 2 / helpers.size();
            WildFairyEntity w = helpers.get(i);
            w.dartTo(p.position().add(Math.cos(a) * 1.5, 1.6, Math.sin(a) * 1.5));
            cubicdreams.fairycompanion.entity.FairyFx.particles(level, ParticleTypes.HEART, w.getX(), w.getY() + 0.3, w.getZ(), 2, 0.2, 0.2, 0.2, 0);
        }
        level.playSound(null, worldPosition, FairyCompanion.SOUND_HAPPY.get(), net.minecraft.sounds.SoundSource.NEUTRAL, 0.9F, 1.3F);
        // 1.3.0 (skills review): a fairy at home with Healing 3 or more gives you a little Regeneration as a welcome
        for (WildFairyEntity w : helpers) {
            FairyProfile hq = profileOf(level, w);
            if (hq != null && hq.happiness() >= 25 && !hiding(hq) && hq.tier(cubicdreams.fairycompanion.data.FairyTree.Branch.HEALING) >= 3) {
                p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.REGENERATION, WELCOME_REGEN, 0));
                break;
            }
        }
        FairyProfile fq = profileOf(level, first);
        net.minecraft.network.chat.Component name = first.getDisplayName();
        var trait = fq == null ? null : fq.traitEnum();
        p.displayClientMessage(cubicdreams.fairycompanion.entity.FairyVoice.msg(trait, helpers.size() > 1 ? "message.cubicdreams_fairy_companion.welcome_home_all" : "message.cubicdreams_fairy_companion.welcome_home", name), false);
        net.minecraft.network.chat.MutableComponent report = null;
        for (int k = 0; k < since.length; k++) {
            if (since[k] <= 0) continue;
            var part = net.minecraft.network.chat.Component.translatable("report.cubicdreams_fairy_companion." + FairyHomeLife.COUNTS[k], since[k]);
            report = report == null ? part : report.append(net.minecraft.network.chat.Component.translatable("report.cubicdreams_fairy_companion.and")).append(part);
        }
        p.displayClientMessage(report == null ? cubicdreams.fairycompanion.entity.FairyVoice.msg(trait, "message.cubicdreams_fairy_companion.welcome_quiet")
                : net.minecraft.network.chat.Component.translatable("message.cubicdreams_fairy_companion.welcome_report", report).withStyle(net.minecraft.ChatFormatting.LIGHT_PURPLE), false);
        java.util.Arrays.fill(since, 0);
        setChanged();
        return true;
    }

    /** 1.2.0: you click one of them. Sneaking, you give her the next job; otherwise she says hello and what she's up to. */
    public boolean clicked(ServerPlayer p, WildFairyEntity w) {
        if (!(level instanceof ServerLevel sl) || !p.getUUID().equals(owner)) return false;
        FairyProfile q = profileOf(sl, w);
        if (q == null) return false;
        FairyHomeLife.Job j = FairyHomeLife.job(q);
        if (p.isShiftKeyDown()) {
            FairyHomeLife.Job nj = j.next();
            cubicdreams.fairycompanion.entity.FairyManager.updateFairy(p, q.id(), x -> x.withExtra("job", nj.key()));
            p.displayClientMessage(cubicdreams.fairycompanion.entity.FairyVoice.msg(q.traitEnum(), "message.cubicdreams_fairy_companion.job_set." + nj.key(), w.getDisplayName(),
                    net.minecraft.network.chat.Component.translatable("job.cubicdreams_fairy_companion." + nj.key())), false);
            cubicdreams.fairycompanion.entity.FairyFx.particles(sl, ParticleTypes.WAX_ON, w.getX(), w.getY() + 0.3, w.getZ(), 6, 0.2, 0.2, 0.2, 0.02);
        } else if (q.happiness() < 25 && sl.random.nextInt(3) == 0) {
            p.displayClientMessage(net.minecraft.network.chat.Component.translatable(
                    "message.cubicdreams_fairy_companion.home_rest." + q.traitEnum().key(), w.getDisplayName()), false);
        } else {
            p.displayClientMessage(cubicdreams.fairycompanion.entity.FairyVoice.msg(q.traitEnum(), "message.cubicdreams_fairy_companion.home_hello." + j.key(), w.getDisplayName(),
                    net.minecraft.network.chat.Component.translatable("job.cubicdreams_fairy_companion." + j.key())), false);
            cubicdreams.fairycompanion.entity.FairyFx.particles(sl, ParticleTypes.HEART, w.getX(), w.getY() + 0.4, w.getZ(), 1, 0.1, 0.1, 0.1, 0);
        }
        sl.playSound(null, w.blockPosition(), FairyCompanion.SOUND_CHIME.get(), net.minecraft.sounds.SoundSource.NEUTRAL, 0.6F, 1.5F);
        return true;
    }

    // ------------------------------------------------------------------ 1.3.0 home moments

    private long duskDay = -1, dawnDay = -1, partyNight = -1;

    /** Once a second: candles and a flower on your bed at dusk, and the full-moon party. */
    public void moments(ServerLevel level) {
        if (!level.dimensionType().hasSkyLight() || level.dimensionType().hasFixedTime()) return;
        long time = level.getDayTime() % 24000L, day = level.getDayTime() / 24000L;
        if (time >= 12000 && time < 13500 && duskDay != day) dusk(level, day);
        if (time >= 1000 && time < 2500 && dawnDay != day && !workers(level).isEmpty()) { // 1.3.2: by day, candles in bright spots go out
            dawnDay = day;
            FairyHomeLife.tendCandles(level, worldPosition, choreRange() + 2, 8, false);
        }
        if (FairyHomeLife.fullMoonNight(level)) party(level, day);
    }

    /** Dusk: the candles near home are lit, and one of them leaves a flower on your bed if it's near the house. @return candles lit. */
    public int dusk(ServerLevel level, long day) {
        var helpers = workers(level);
        if (helpers.isEmpty()) return 0;
        duskDay = day;
        int lit = FairyHomeLife.lightCandles(level, worldPosition, choreRange() + 2, 8);
        if (lit > 0) { count(FairyHomeLife.DECORATED, lit); helpers.get(0).dartTo(net.minecraft.world.phys.Vec3.atCenterOf(worldPosition).add(0, 2, 0)); }
        if (owner != null && level.getPlayerByUUID(owner) instanceof ServerPlayer p && p.getRespawnPosition() != null && p.getRespawnDimension() == level.dimension()
                && p.getRespawnPosition().closerThan(worldPosition, choreRange() + 12)) {
            BlockPos bed = p.getRespawnPosition();
            if (FairyHomeLife.bedFlower(level, bed, helpers.get(level.random.nextInt(helpers.size()))) && p.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(worldPosition)) < 48 * 48)
                p.displayClientMessage(cubicdreams.fairycompanion.entity.FairyVoice.msg("message.cubicdreams_fairy_companion.bed_flower"), true);
        }
        return lit;
    }

    /** The full-moon party: every fairy at home dances in a ring around the house, with music. */
    public void party(ServerLevel level, long day) {
        var helpers = helpers(level);
        if (helpers.isEmpty()) return;
        long t = level.getGameTime();
        double spin = (t % 400) / 400.0 * Math.PI * 2;
        net.minecraft.world.phys.Vec3 c = net.minecraft.world.phys.Vec3.atCenterOf(worldPosition);
        for (int i = 0; i < helpers.size(); i++) {
            double a = spin + i * Math.PI * 2 / helpers.size();
            helpers.get(i).dartTo(c.add(Math.cos(a) * 2.6, 1.2 + 0.4 * Math.sin(t * 0.3 + i), Math.sin(a) * 2.6));
        }
        if (t % 40 < 20) {
            cubicdreams.fairycompanion.entity.FairyFx.particles(level, ParticleTypes.NOTE, c.x, c.y + 1.6, c.z, 1, 0.6, 0.2, 0.6, level.random.nextDouble());
            level.playSound(null, worldPosition, net.minecraft.sounds.SoundEvents.NOTE_BLOCK_CHIME.value(), net.minecraft.sounds.SoundSource.NEUTRAL, 0.35F, 0.7F + level.random.nextFloat() * 0.9F);
        }
        if (partyNight != day) {
            partyNight = day;
            if (owner != null && level.getPlayerByUUID(owner) instanceof ServerPlayer p && p.distanceToSqr(c) < 64 * 64)
                p.displayClientMessage(cubicdreams.fairycompanion.entity.FairyVoice.msg("message.cubicdreams_fairy_companion.moon_party"), false);
        }
    }

    public boolean partying(ServerLevel level) { return FairyHomeLife.fullMoonNight(level) && !shown.isEmpty(); }
}
