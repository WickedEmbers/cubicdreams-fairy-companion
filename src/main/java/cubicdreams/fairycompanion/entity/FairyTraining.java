package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.Config;
import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.FairyData;
import cubicdreams.fairycompanion.data.FairyProfile;
import cubicdreams.fairycompanion.data.FairyTree;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.TrappedChestBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The Companion tree (was Training). Runs on the server every 10 ticks for every fairy out, as that fairy.
 * <ul>
 *   <li>Untrained and unhappy she is a troublemaker: flips doors and gates (and shuts them again), rummages in chests and
 *       tosses out junk, nibbles your apples, pokes you. Every tier makes pranks rarer (20/35/50/70/85% fewer); from tier 4 a
 *       happy fairy plays no mean pranks; in Focus none at all.</li>
 *   <li>1 Curious: fetches items lying near you (in {@link FairyEntity}, radius by tier).</li>
 *   <li>2 Dutiful: Focus ({@link FairyFocus}); planting saplings, small flowers and seeds lying near you (0.33.0).</li>
 *   <li>3 Helpful: farm help (harvest and replant, shear, milk into a bucket you carry, growth dust) and the
 *       Helping hand (extra drops when you dig, chop or mine).</li>
 *   <li>4 Tidy: thrown items go into a chest that already holds them; doors and gates you left open get closed (never
 *       trapdoors); she cleans up her own prank mess. Helping hand: a low enchantment on gear you craft by hand.</li>
 *   <li>5 Big job (Ctrl+Y): every fairy out takes apart the connected group of the block you point at.</li>
 * </ul>
 * Below 25% happiness (outside Focus) she won't help with chores. Guard rails as before: only blocks in the data tags,
 * powered doors left alone, on a server pranks only near your bed or marked places, tossed junk never despawns.
 */
public final class FairyTraining {
    public static final TagKey<Block> PRANK_DOORS = TagKey.create(Registries.BLOCK, FairyCompanion.id("prank_doors"));
    public static final TagKey<Block> PRANK_CONTAINERS = TagKey.create(Registries.BLOCK, FairyCompanion.id("prank_containers"));
    public static final TagKey<Block> NEVER_TOUCH = TagKey.create(Registries.BLOCK, FairyCompanion.id("never_touch"));
    /**
     * 1.0.5 (the fairies refused vibranium): blocks the game calls unbreakable that a Big job may still take apart.
     * Allthemodium's ores (Allthemodium, Vibranium, Unobtainium) have a hardness of -1, like bedrock, and the mod lets only the
     * right pickaxe mine them; checked in a dev run with allthemodium-3.2.1_mc_1.21.1. The 1.0 plan says fairies take apart
     * anything, ATM ores included, with plain drops.
 */
    public static final TagKey<Block> UNBREAKABLE_OK = TagKey.create(Registries.BLOCK, FairyCompanion.id("big_job_unbreakable_ok"));
    public static final TagKey<Item> PRANK_JUNK = TagKey.create(Registries.ITEM, FairyCompanion.id("prank_junk"));
    public static final TagKey<Item> NIBBLES = TagKey.create(Registries.ITEM, FairyCompanion.id("nibbles"));

    public enum Prank {
        // mean pranks (a grumpy fairy)
        DOOR(true), RUMMAGE(true), NIBBLE(true), CANDLE(true), SHUFFLE(true), CHEST(true),
        LACES(true), PUMPKIN(true), RAINCLOUD(true), // 1.2.0
        // happy pranks (a happy fairy wants your attention)
        POKE(false), HIDE(false), TICKLE(false), BELL(false), NOTE(false), COOKIE(false), BUTTON(false),
        POT(false), SEEK(false), COPYCAT(false), DYE(false),
        DOODLE(false), SPARKLE(false), SERENADE(false); // 1.2.0
        public final boolean mean;
        Prank(boolean mean) { this.mean = mean; }
    }

    /** Something to put back later: a door to shut, a lid to close. */
    private record Undo(ServerLevel level, BlockPos pos, long at, Runnable action) {}
    /** Junk it tossed out of a container, to put back once it's Tidy. */
    private record Mess(UUID item, BlockPos container) {}
    /** A door or gate the player used, to close once they've walked away. */
    private record Opened(net.minecraft.resources.ResourceKey<Level> dim, BlockPos pos, long at) {}

    /** Per fairy. */
    static final class Memory {
        /** 0.30.0: what to put back if she's caught (hotbar, sheep). */
        final List<FairyPranks.Takeback> takeback = new ArrayList<>();
        long nextShear, nextMilk, nextSapling, nextDust, nextTidy, nextDoors, nextPrankCheck, nextHarvest, nextBreak;
        // Crops that couldn't be harvested, and when to try them again, so she doesn't fly to the same plant over and over.
        final Map<GlobalPos, Long> harvestRetry = new java.util.HashMap<>();
        final List<Undo> undo = new ArrayList<>();
        final List<Mess> mess = new ArrayList<>();
        @Nullable Prank lastPrank;
        @Nullable BlockPos breaking;
        long breakDeadline;
        /** Until when she counts as mid-prank (the stop key then catches her red-handed). */
        long prankUntil;
    }

    private static final Map<UUID, Memory> MEMORY = new HashMap<>();
    /** Per player: doors and gates they opened. */
    private static final Map<UUID, List<Opened>> OPENED = new HashMap<>();
    /** Per player: the Big job running. */
    private static final Map<UUID, Job> JOBS = new HashMap<>();

    private FairyTraining() {}

    private static Memory mem(ServerPlayer p) { return MEMORY.computeIfAbsent(FairyManager.key(p), k -> new Memory()); }

    // ------------------------------------------------------------------ the check

    /** /fairy refill: turns topping up the stack in your hand on or off. Returns the new setting. */
    public static boolean toggleRefill(ServerPlayer p) {
        var prefs=AdventureClock.data(p);
        boolean enabled=!prefs.getBoolean("builderRefill");
        prefs.putBoolean("builderRefill",enabled);
        AdventureClock.dirty(p);
        p.displayClientMessage(net.minecraft.network.chat.Component.translatable(
                enabled?"skills.cubicdreams_fairy_companion.refill_on":"skills.cubicdreams_fairy_companion.refill_off"),false);
        return enabled;
    }

    /** Only move identical building supplies from the backpack. Do not alter an open container or an empty slot. */
    static int refill(ServerPlayer p,FairyProfile q) {
        if (!q.has(FairyTree.Ability.HELPING_HAND) || p.containerMenu!=p.inventoryMenu || p.isUsingItem()
                || p.isCreative() || p.isSpectator() || !AdventureClock.data(p).getBoolean("builderRefill")) return 0;
        var held=p.getMainHandItem();
        if (!(held.getItem() instanceof net.minecraft.world.item.BlockItem) || held.getMaxStackSize()<16
                || held.getCount()>held.getMaxStackSize()/4 || !held.getComponentsPatch().isEmpty()) return 0;
        int before=held.getCount();
        var inventory=p.getInventory();
        // 9 to 35 is the backpack; 0 to 8, the hotbar, is left alone
        for (int slot=9;slot<36 && held.getCount()<held.getMaxStackSize();slot++) {
            var stack=inventory.getItem(slot);
            if (stack.isEmpty() || !ItemStack.isSameItemSameComponents(held,stack)) continue;
            int count=Math.min(stack.getCount(),held.getMaxStackSize()-held.getCount());
            inventory.removeItem(slot,count);
            held.grow(count);
        }
        if (held.getCount()>before) inventory.setChanged();
        return held.getCount()-before;
    }

    public static void check(ServerPlayer p) {
        Memory m = mem(p);
        ServerLevel level = p.serverLevel();
        long now = level.getGameTime();
        runUndo(m, now, false);
        m.takeback.removeIf(t -> t.until() < now);
        FairyEntity f = FairyManager.get(p);
        FairyProfile me = p.getData(FairyCompanion.FAIRY_DATA).leaderProfile();
        if (f == null || me == null || !p.isAlive() || p.isSpectator() || FairyFocus.hiding(me)) return;
        if (f.isStopped()) { m.breaking = null; return; }
        int tier = me.tier(FairyTree.Branch.COMPANION);
        boolean focus = FairyFocus.on(me);

        if (bigJobStep(p, f, m, level, now)) return; // the Big job comes first, for every fairy out
        boolean willing = focus || me.happiness() >= 25;
        boolean grief = FairyManager.mayGrief(level, f);
        if (willing && f.canWork() && refill(p,me)>0) {
            FairyFx.particles(level,p,net.minecraft.core.particles.ParticleTypes.END_ROD,false,
                    f.getX(),f.getY(),f.getZ(),3,.06,.08,.06,.01);
        }
        // Tidy (or Focus) cleans up her own mess
        if (willing && (me.has(FairyTree.Ability.TIDY) || focus) && f.canWork() && cleanMess(p, f, m, level)) return;
        if (willing && (me.has(FairyTree.Ability.TIDY) || focus) && f.canWork() && FairyPranks.tidySwaps(p, f)) return;
        if (!f.canWork()) return;
        if (willing) {
            if (me.has(FairyTree.Ability.TIDY) && now >= m.nextTidy && tidy(p, f, m, level, now)) return;
            if (me.has(FairyTree.Ability.CLOSE_DOORS) && now >= m.nextDoors && closeDoors(p, f, m, level, now)) return;
            // 0.33.0: planting (saplings, small flowers, seeds) from Companion 2, before the rest of the farm help
            if (me.has(FairyTree.Ability.PLANTING) && Config.HARVEST.get() && grief && now >= m.nextSapling
                    && plant(p, f, m, level, now, Math.max(8, farmRadius(tier)))) return; // farmRadius starts at tier 3: 8 blocks before that
            if (me.has(FairyTree.Ability.FARM_HELP) && Config.HARVEST.get() && grief && farmHelp(p, f, m, level, now, tier)) return;
        }
        if (!focus && Config.PRANKS.get() && now >= m.nextPrankCheck && !p.isSleeping()) maybePrank(p, f, m, level, me, now);
    }

    // ------------------------------------------------------------------ farm help (tier 3)

    static int farmRadius(int tier) { return (int) Config.byTier(Config.FARM_RADIUS.get(), tier); }

    private static boolean farmHelp(ServerPlayer p, FairyEntity f, Memory m, ServerLevel level, long now, int tier) {
        int r = Math.max(2, farmRadius(tier));
        if (now >= m.nextHarvest) {
            m.nextHarvest = now + 40;
            m.harvestRetry.values().removeIf(deadline -> deadline <= now);
            BlockPos crop = ripeCrop(level, p.blockPosition(), r, m);
            if (crop != null && f.startWork(() -> Vec3.atBottomCenterOf(crop).add(0, 0.9, 0), 100, () -> {
                if (p.level() != level || f.level() != level || !Config.HARVEST.get() || !FairyManager.mayGrief(level, f)) return;
                if (f.harvest(crop)) FairyManager.jobXp(p, 1);
                // 600 ticks: 30 seconds
                else m.harvestRetry.put(GlobalPos.of(level.dimension(), crop), level.getGameTime() + 600);
            })) return true;
        }
        if (now >= m.nextShear && shear(p, f, m, now, r)) return true;
        if (now >= m.nextMilk && milk(p, f, m, now, r)) return true;
        return now >= m.nextDust && growthDust(p, f, m, level, now, r);
    }

    @Nullable
    private static BlockPos ripeCrop(ServerLevel level, BlockPos c, int r, Memory m) {
        BlockPos[] best = {null};
        double[] bestD = {Double.MAX_VALUE};
        FairyScan.box(level, c.offset(-r, -2, -r), c.offset(r, 2, r), s -> FairyEntity.ripe(s) && !s.hasBlockEntity() && !s.is(NEVER_TOUCH), (q, s) -> {
            if (!m.harvestRetry.isEmpty() && m.harvestRetry.containsKey(GlobalPos.of(level.dimension(), q))) return;
            double d = q.distSqr(c);
            if (d < bestD[0]) { bestD[0] = d; best[0] = q.immutable(); }
        });
        return best[0];
    }

    private static boolean shear(ServerPlayer p, FairyEntity f, Memory m, long now, int r) {
        m.nextShear = now + 40;
        Sheep sheep = p.level().getEntitiesOfClass(Sheep.class, p.getBoundingBox().inflate(r), s -> s.isAlive() && s.readyForShearing())
                .stream().min(java.util.Comparator.comparingDouble(s -> s.distanceToSqr(p))).orElse(null);
        if (sheep == null) return false;
        return f.startWork(() -> sheep.isAlive() && sheep.readyForShearing() ? sheep.position().add(0, sheep.getBbHeight() + 0.3, 0) : null, 160, () -> {
            if (!sheep.isAlive() || !sheep.readyForShearing()) return;
            sheep.shear(SoundSource.PLAYERS);
            sheep.gameEvent(GameEvent.SHEAR, f);
            FairyManager.jobXp(p, 1);
        });
    }

    /** Milks a cow into an empty bucket you carry (one bucket a minute, so she doesn't empty your bucket stack). */
    private static boolean milk(ServerPlayer p, FairyEntity f, Memory m, long now, int r) {
        m.nextMilk = now + 100;
        if (p.isCreative() || p.getInventory().findSlotMatchingItem(new ItemStack(Items.BUCKET)) < 0) return false;
        Cow cow = p.level().getEntitiesOfClass(Cow.class, p.getBoundingBox().inflate(r), c -> c.isAlive() && !c.isBaby())
                .stream().min(java.util.Comparator.comparingDouble(c -> c.distanceToSqr(p))).orElse(null);
        if (cow == null) return false;
        m.nextMilk = now + 1200;
        return f.startWork(() -> cow.isAlive() ? cow.position().add(0, cow.getBbHeight() + 0.3, 0) : null, 160, () -> {
            int slot = p.getInventory().findSlotMatchingItem(new ItemStack(Items.BUCKET));
            if (!cow.isAlive() || slot < 0) return;
            p.getInventory().getItem(slot).shrink(1);
            ItemStack milk = new ItemStack(Items.MILK_BUCKET);
            if (!p.getInventory().add(milk)) p.drop(milk, false);
            cow.playSound(SoundEvents.COW_MILK, 1.0F, 1.0F);
            FairyManager.jobXp(p, 1);
        });
    }

    /**
     * 0.33.0: what she plants where it lies: saplings, small flowers and seeds (the {@code c:seeds} tag). Only items that
     * place a block; seeds only grow on farmland, which their own block already demands.
 */
    public static boolean plantableItem(ItemStack s) {
        return s.getItem() instanceof BlockItem && !FairyWishes.handsOff(s) && (s.is(ItemTags.SAPLINGS) || s.is(ItemTags.SMALL_FLOWERS) || s.is(net.neoforged.neoforge.common.Tags.Items.SEEDS));
    }

    /** Where an item lying on the ground would be planted: the block it rests in (above farmland, which is not a full block). */
    public static BlockPos plantSpot(ItemEntity it) { return BlockPos.containing(it.getX(), it.getY() + 0.2, it.getZ()); }

    /**
     * Plants a sapling, small flower or seed lying still on the ground near you where it lies, if it can grow there (and a
     * sapling isn't crowding another tree). From Companion 2 (0.33.0; before, only saplings, from Companion 3).
 */
    static boolean plant(ServerPlayer p, FairyEntity f, Memory m, ServerLevel level, long now, int r) {
        m.nextSapling = now + 100;
        for (ItemEntity it : level.getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(r),
                e -> e.isAlive() && e.onGround() && e.getAge() > 100 && plantableItem(e.getItem())
                        && FairyEntity.leftForPlanting(e))) { // the other half are brought to you
            BlockPos at = plantSpot(it);
            BlockState plant = ((BlockItem) it.getItem().getItem()).getBlock().defaultBlockState();
            if (!plantable(level, at, plant)) continue;
            m.nextSapling = now + 40; // the next one soon after: they are only left for her 15 s before they're fetched
            return f.startWork(() -> it.isAlive() ? Vec3.atBottomCenterOf(at).add(0, 0.6, 0) : null, 120, () -> {
                if (!it.isAlive() || !plantable(level, at, plant)) return;
                it.getItem().shrink(1);
                if (it.getItem().isEmpty()) it.discard();
                level.setBlock(at, plant, Block.UPDATE_ALL);
                level.playSound(null, at, plant.getSoundType(level, at, f).getPlaceSound(), SoundSource.BLOCKS, 0.8F, 1.2F);
                level.gameEvent(f, GameEvent.BLOCK_PLACE, at);
                FairyManager.jobXp(p, 1);
            });
        }
        return false;
    }

    static boolean plantable(ServerLevel level, BlockPos at, BlockState plant) {
        if (!level.getBlockState(at).canBeReplaced() || !level.getFluidState(at).isEmpty() || !plant.canSurvive(level, at)) return false;
        if (!plant.is(BlockTags.SAPLINGS)) return true; // flowers and crops may stand close together
        for (BlockPos q : BlockPos.betweenClosed(at.offset(-2, 0, -2), at.offset(2, 2, 2))) {
            BlockState s = level.getBlockState(q);
            if (s.is(BlockTags.SAPLINGS) || s.is(BlockTags.LOGS)) return false; // give every tree room to grow
        }
        return true;
    }

    /**
     * 0.32.1 (F2): growth dust only helps farm plants along: crops (modded ones too, they extend {@code CropBlock}), melon
     * and pumpkin stems, sweet berries and cocoa. Before, any plant bone meal works on counted, and mushrooms near a circle
     * grew into piles of giant mushrooms; saplings, moss and grass are left alone too.
 */
    public static boolean growable(BlockState s) {
        var b = s.getBlock();
        return b instanceof net.minecraft.world.level.block.CropBlock || b instanceof net.minecraft.world.level.block.StemBlock
                || b instanceof net.minecraft.world.level.block.SweetBerryBushBlock || b instanceof net.minecraft.world.level.block.CocoaBlock;
    }

    private static boolean growthDust(ServerPlayer p, FairyEntity f, Memory m, ServerLevel level, long now, int r) {
        m.nextDust = now + 20L * Config.GROWTH_DUST_SECONDS.get();
        if (FairyManager.sparkle(p) < Config.GROWTH_DUST_COST.get()) return false;
        BlockPos c = p.blockPosition(), pick = null;
        int seen = 0;
        for (BlockPos q : BlockPos.betweenClosed(c.offset(-r, -2, -r), c.offset(r, 2, r))) {
            BlockState s = level.getBlockState(q);
            if (s.getBlock() instanceof BonemealableBlock b && growable(s)
                    && !s.is(NEVER_TOUCH) && b.isValidBonemealTarget(level, q, s) && level.random.nextInt(++seen) == 0
                    && cubicdreams.fairycompanion.block.HeartStoneBlockEntity.circleNear(level, q) == null) pick = q.immutable();
        }
        if (pick == null) return false;
        BlockPos at = pick;
        return f.startWork(() -> Vec3.atBottomCenterOf(at).add(0, 1.0, 0), 120, () -> {
            BlockState s = level.getBlockState(at);
            if (!(s.getBlock() instanceof BonemealableBlock b) || !b.isValidBonemealTarget(level, at, s)) return;
            if (!FairySpells.attempt(p, f, FairyTree.Branch.COMPANION, Config.GROWTH_DUST_COST.get())) return;
            if (b.isBonemealSuccess(level, level.random, at, s)) b.performBonemeal(level, level.random, at, s);
            level.levelEvent(1505, at, 15); // the bone meal sparkles
        });
    }

    // ------------------------------------------------------------------ Tidy (tier 4): doors and gates you left open

    private static boolean closeDoors(ServerPlayer p, FairyEntity f, Memory m, ServerLevel level, long now) {
        m.nextDoors = now + 20;
        List<Opened> l = OPENED.get(p.getUUID());
        if (l == null || l.isEmpty()) return false;
        long wait = 20L * Config.DOOR_SECONDS.get();
        for (Iterator<Opened> i = l.iterator(); i.hasNext(); ) {
            Opened o = i.next();
            if (o.dim() != level.dimension() || o.pos().distSqr(p.blockPosition()) > 32 * 32) { i.remove(); continue; }
            if (now - o.at() < wait || o.pos().distSqr(p.blockPosition()) < 5 * 5) continue;
            i.remove();
            if (!level.isLoaded(o.pos()) || !closable(level.getBlockState(o.pos())) || !level.getBlockState(o.pos()).getValue(BlockStateProperties.OPEN)) continue;
            BlockPos pos = o.pos();
            return f.startWork(() -> Vec3.atCenterOf(pos).add(0, 0.4, 0), 160, () -> {
                BlockState s = level.getBlockState(pos);
                if (closable(s) && s.getValue(BlockStateProperties.OPEN)) { setOpen(level, pos, false, f); FairyManager.jobXp(p, 1); }
            });
        }
        return false;
    }

    /** Wooden doors and fence gates that open by hand, not powered, not in never_touch. Never trapdoors. */
    private static boolean closable(BlockState s) {
        if (s.is(NEVER_TOUCH) || !s.hasProperty(BlockStateProperties.OPEN)) return false;
        if (s.hasProperty(BlockStateProperties.POWERED) && s.getValue(BlockStateProperties.POWERED)) return false;
        if (s.getBlock() instanceof DoorBlock d) return d.type().canOpenByHand();
        return s.getBlock() instanceof FenceGateBlock;
    }

    public static void noteOpened(ServerPlayer p, BlockPos pos) {
        BlockState s = p.level().getBlockState(pos);
        if (!closable(s)) return;
        if (s.getBlock() instanceof DoorBlock && s.getValue(DoorBlock.HALF) == net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER) pos = pos.below();
        BlockPos at = pos.immutable();
        List<Opened> l = OPENED.computeIfAbsent(p.getUUID(), k -> new ArrayList<>());
        l.removeIf(o -> o.pos().equals(at));
        l.add(new Opened(p.level().dimension(), at, p.serverLevel().getGameTime()));
        if (l.size() > 16) l.remove(0);
    }

    // ------------------------------------------------------------------ Big job (tier 5)

    /** One Big job: the blocks still to take apart, nearest to the one you pointed at first. */
    private static final class Job {
        final ServerLevel level;
        final Block block;
        final java.util.ArrayDeque<BlockPos> queue;
        final BlockPos origin;
        final int total;
        /** 1.0.2: the Big-job fairy who leads it; only she rests afterwards. Null: every Big-job fairy rests (as before). */
        @javax.annotation.Nullable final UUID lead;
        int done;
        Job(ServerLevel level, Block block, java.util.ArrayDeque<BlockPos> queue, BlockPos origin, @javax.annotation.Nullable UUID lead) {
            this.level = level; this.block = block; this.queue = queue; this.origin = origin; this.total = queue.size(); this.lead = lead;
        }
    }

    public static boolean bigJobRunning(ServerPlayer p) { return JOBS.containsKey(p.getUUID()); }

    /** Ctrl+Y: starts a Big job on the block you look at, or stops the one running. */
    public static void bigJob(ServerPlayer p) {
        if (JOBS.containsKey(p.getUUID())) { finishJob(p, true); return; }
        FairyData d = p.getData(FairyCompanion.FAIRY_DATA);
        long now = p.server.overworld().getGameTime();
        FairyProfile lead = null;
        long readyAt = Long.MAX_VALUE;
        for (FairyEntity f : FairyManager.all(p)) {
            FairyProfile q = d.profile(f.getProfileId());
            if (q == null || !q.has(FairyTree.Ability.BIG_JOB) || FairyFocus.hiding(q)) continue;
            if (q.ready("bigjob", now)) { lead = q; break; }
            readyAt = Math.min(readyAt, q.timer("bigjob"));
        }
        if (lead == null) {
            p.displayClientMessage(readyAt == Long.MAX_VALUE ? FairyVoice.msg("message.cubicdreams_fairy_companion.big_job_locked")
                    : FairyVoice.msg("message.cubicdreams_fairy_companion.big_job_wait", (readyAt - now + 1199) / 1200), true);
            return;
        }
        if (!(p.pick(Config.BIG_JOB_REACH.get(), 0, false) instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) {
            p.displayClientMessage(FairyVoice.msg("message.cubicdreams_fairy_companion.big_job_point"), true);
            return;
        }
        startBigJob(p, hit.getBlockPos(), lead.id());
    }

    /** 1.0.2: the first rested Big-job fairy out (not hiding), or null. */
    @javax.annotation.Nullable public static UUID bigJobLead(ServerPlayer p) {
        FairyData d = p.getData(FairyCompanion.FAIRY_DATA);
        long now = p.server.overworld().getGameTime();
        for (FairyEntity f : FairyManager.all(p)) {
            FairyProfile q = d.profile(f.getProfileId());
            if (q != null && q.has(FairyTree.Ability.BIG_JOB) && !FairyFocus.hiding(q) && q.ready("bigjob", now)) return q.id();
        }
        return null;
    }

    /** Starts a Big job on this block (the key handler checks who knows it and the cooldown first). @return blocks in the job. */
    public static int startBigJob(ServerPlayer p, BlockPos start) { return startBigJob(p, start, bigJobLead(p)); }

    public static int startBigJob(ServerPlayer p, BlockPos start, @javax.annotation.Nullable UUID lead) {
        ServerLevel level = p.serverLevel();
        BlockState s = level.getBlockState(start);
        if (FairyLife.isIron(s) || FairyWishes.isIron(new net.minecraft.world.item.ItemStack(s.getBlock()))) { // 0.39.1: she won't touch iron
            p.displayClientMessage(FairyVoice.msg("message.cubicdreams_fairy_companion.big_job_iron", s.getBlock().getName()), true);
            return 0;
        }
        if (!bigJobAllowed(level, start, s) || !level.mayInteract(p, start)) {
            p.displayClientMessage(FairyVoice.msg("message.cubicdreams_fairy_companion.big_job_cant", s.getBlock().getName()), true);
            return 0;
        }
        // the connected group of the same block (diagonals count, like a tree's branches), nearest first
        int max = Config.BIG_JOB_MAX.get(), range = Config.BIG_JOB_RANGE.get();
        java.util.ArrayDeque<BlockPos> found = new java.util.ArrayDeque<>(), open = new java.util.ArrayDeque<>();
        java.util.Set<BlockPos> seen = new java.util.HashSet<>();
        open.add(start); seen.add(start);
        while (!open.isEmpty() && found.size() < max) {
            BlockPos q = open.poll();
            found.add(q);
            for (BlockPos n : BlockPos.betweenClosed(q.offset(-1, -1, -1), q.offset(1, 1, 1))) {
                if (seen.size() > max * 30) break;
                BlockPos ni = n.immutable();
                if (seen.contains(ni) || !level.isLoaded(ni) || ni.distSqr(start) > (double) range * range) continue;
                seen.add(ni);
                if (level.getBlockState(ni).is(s.getBlock()) && level.mayInteract(p, ni)) open.add(ni);
            }
        }
        JOBS.put(p.getUUID(), new Job(level, s.getBlock(), found, start, lead));
        p.displayClientMessage(FairyVoice.msg("message.cubicdreams_fairy_companion.big_job_start", found.size(), s.getBlock().getName()), true);
        level.playSound(null, p.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.0F, 1.4F);
        for (FairyEntity f : FairyManager.all(p)) f.react(FairyEntity.Reaction.LEVEL_UP);
        return found.size();
    }

    /** Anything breakable without a block entity (machines and chests keep their contents), not in never_touch. */
    private static boolean bigJobAllowed(ServerLevel level, BlockPos pos, BlockState s) {
        return !s.isAir() && !s.liquid() && (s.getDestroySpeed(level, pos) >= 0 || s.is(UNBREAKABLE_OK)) && !s.hasBlockEntity() && !s.is(NEVER_TOUCH);
    }

    /** One fairy's share of the Big job. @return true while the job keeps her busy. */
    private static boolean bigJobStep(ServerPlayer p, FairyEntity f, Memory m, ServerLevel level, long now) {
        Job job = JOBS.get(p.getUUID());
        if (job == null) { m.breaking = null; return false; }
        if (job.level != level || job.origin.distSqr(p.blockPosition()) > 40 * 40) { finishJob(p, true); return false; }
        if (m.breaking != null) {
            boolean there = f.position().distanceToSqr(Vec3.atCenterOf(m.breaking)) < 2.5 * 2.5;
            if (there || now >= m.breakDeadline) {
                BlockPos pos = m.breaking;
                m.breaking = null;
                m.nextBreak = now + Math.round(20 / Config.BIG_JOB_SPEED.get());
                if (f.position().distanceToSqr(Vec3.atCenterOf(pos)) < 6 * 6) takeApart(p, f, job, pos);
                else job.queue.addLast(pos); // she couldn't get there: try again later
            } else if (f.canWork()) {
                BlockPos pos = m.breaking;
                f.startWork(() -> f.approachSpot(p.getEyePosition(), Vec3.atCenterOf(pos)), 40, () -> {});
            }
            return true;
        }
        if (now < m.nextBreak) return true;
        BlockPos next;
        while ((next = job.queue.poll()) != null && !level.getBlockState(next).is(job.block)) job.done++;
        if (next == null) {
            if (FairyManager.keys(p).stream().map(MEMORY::get).noneMatch(o -> o != null && o.breaking != null)) finishJob(p, false);
            return false;
        }
        m.breaking = next;
        m.breakDeadline = now + 50;
        BlockPos pos = next;
        if (f.canWork() || f.isWorking()) f.startWork(() -> f.approachSpot(p.getEyePosition(), Vec3.atCenterOf(pos)), 40, () -> {});
        return true;
    }

    /** True while a Big job asks protection mods about a block, so it doesn't count as your own mining (0.38.0 XP). */
    private static boolean breaking;
    public static boolean breaking() { return breaking; }

    /** Breaks one block with plain drops (no tool, no Fortune), puts them at your feet and replants trees. */
    private static void takeApart(ServerPlayer p, FairyEntity f, Job job, BlockPos pos) {
        ServerLevel level = job.level;
        BlockState s = level.getBlockState(pos);
        if (!s.is(job.block) || !level.mayInteract(p, pos)) return;
        // 1.0.5: Allthemodium refuses the break event for its ores unless you hold the right pickaxe. Claims care about the spot,
        // not the block, so for those ores the claim question is asked as if the spot held plain stone.
        var asked = s.is(UNBREAKABLE_OK) ? net.minecraft.world.level.block.Blocks.STONE.defaultBlockState() : s;
        var ev = new net.neoforged.neoforge.event.level.BlockEvent.BreakEvent(level, pos, asked, p);
        breaking = true;
        try { if (net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(ev).isCanceled()) return; } // claim and protection mods
        finally { breaking = false; }
        List<ItemStack> drops = Block.getDrops(s, level, pos, null, f, ItemStack.EMPTY);
        level.levelEvent(2001, pos, Block.getId(s)); // break particles and sound
        level.removeBlock(pos, false);
        s.spawnAfterBreak(level, pos, ItemStack.EMPTY, true);
        for (ItemStack d : drops) {
            if (d.isEmpty()) continue;
            var drop = new ItemEntity(level, p.getX(), p.getY() + 0.2, p.getZ(), d, 0, 0, 0);
            drop.setNoPickUpDelay(); // put at your feet, so backpacks and pickup filters still apply
            level.addFreshEntity(drop);
        }
        if (s.is(BlockTags.LOGS) && level.getBlockState(pos.below()).is(BlockTags.DIRT)) {
            BlockState sap = saplingFor(s.getBlock());
            if (sap != null && sap.canSurvive(level, pos)) level.setBlock(pos, sap, Block.UPDATE_ALL);
        }
        f.castOnBlock(pos);
        if (++job.done % 4 == 0) FairyManager.jobXp(p, 1);
    }

    /** The sapling of a log by name (oak_log → oak_sapling, mangrove → propagule), or null. Only blocks tagged as saplings. */
    @Nullable
    static BlockState saplingFor(Block log) {
        var id = BuiltInRegistries.BLOCK.getKey(log);
        String base = id.getPath().replaceFirst("^stripped_", "").replaceFirst("_(log|wood|stem|hyphae)$", "");
        for (String name : List.of(base + "_sapling", base + "_propagule", base + "_fungus")) {
            var rl = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(id.getNamespace(), name);
            if (!BuiltInRegistries.BLOCK.containsKey(rl)) continue;
            Block b = BuiltInRegistries.BLOCK.get(rl);
            if (b.defaultBlockState().is(BlockTags.SAPLINGS)) return b.defaultBlockState();
        }
        return null;
    }

    private static void finishJob(ServerPlayer p, boolean stopped) {
        Job job = JOBS.remove(p.getUUID());
        if (job == null) return;
        for (UUID k : FairyManager.keys(p)) { Memory o = MEMORY.get(k); if (o != null) o.breaking = null; }
        long now = p.server.overworld().getGameTime();
        FairyData d = p.getData(FairyCompanion.FAIRY_DATA);
        int helpers = 0;
        for (FairyEntity f : FairyManager.all(p)) { FairyProfile q = d.profile(f.getProfileId()); if (q != null && q.has(FairyTree.Ability.BIG_JOB)) helpers++; }
        int minutes = restMinutes(job.done, helpers);
        long cd = FairySpells.cooldown(p, minutes * 60.0);
        if (job.lead != null) FairyManager.updateFairy(p, job.lead, x -> x.withTimer("bigjob", now + cd)); // even if she was put away meanwhile
        else for (FairyEntity f : FairyManager.all(p)) {
            FairyProfile q = d.profile(f.getProfileId());
            if (q != null && q.has(FairyTree.Ability.BIG_JOB)) FairyManager.updateFairy(p, q.id(), x -> x.withTimer("bigjob", now + cd));
        }
        p.displayClientMessage(FairyVoice.msg(stopped ? "message.cubicdreams_fairy_companion.big_job_stopped" : "message.cubicdreams_fairy_companion.big_job_done",
                job.done, minutes), true);
    }

    /** 0.32.1 (F4): the rest after a Big job grows with the work: one minute per started {@code bigJobBlocksPerMinute} blocks, at least 1, at most {@code bigJobCooldownMinutes}. */
    public static int restMinutes(int blocks) { return restMinutes(blocks, 1); }

    /** 0.38.0 (review): the more fairies helped, the shorter the rest: the 1-helper rest divided by helpers (rounded up), 1 to 15 minutes. */
    public static int restMinutes(int blocks, int helpers) {
        int per = Math.max(1, Config.BIG_JOB_BLOCKS_PER_MINUTE.get());
        int one = (blocks + per - 1) / per;
        int h = Math.max(1, helpers);
        return Math.max(1, Math.min(Config.BIG_JOB_COOLDOWN.get(), (one + h - 1) / h));
    }

    /** The stop key also stops a Big job. */
    public static void stop(ServerPlayer p) {
        if (JOBS.containsKey(p.getUUID())) finishJob(p, true);
        FairyManager.forEachOut(p, f -> caught(p, f));
    }

    /**
     * Caught red-handed: the stop key while she's mid-prank. She freezes, puts everything back at once (doors,
     * lids, tossed junk back into its container), sulks a few seconds and leaves you alone for {@code companion.caughtMinutes}.
 */
    public static boolean caught(ServerPlayer p, FairyEntity f) {
        Memory m = mem(p);
        ServerLevel level = p.serverLevel();
        if (level.getGameTime() >= m.prankUntil) return false;
        m.prankUntil = 0;
        runUndo(m, 0, true);
        for (Mess ms : m.mess) {
            if (!(level.getEntity(ms.item()) instanceof ItemEntity it) || !it.isAlive()) continue;
            IItemHandler h = allowedContainer(level, ms.container()) ? level.getCapability(Capabilities.ItemHandler.BLOCK, ms.container(), null) : null;
            ItemStack rest = h == null ? it.getItem() : ItemHandlerHelper.insertItemStacked(h, it.getItem().copy(), false);
            if (rest.isEmpty()) it.discard(); else it.setItem(rest);
        }
        m.mess.clear();
        for (FairyPranks.Takeback t : m.takeback) t.action().run();
        m.takeback.clear();
        FairyPranks.untangle(f.getProfileId());
        f.sulk(80);
        long now = p.server.overworld().getGameTime();
        FairyManager.updateFairy(p, f.getProfileId(), x -> x.withTimer("noprank", now + Config.CAUGHT_MINUTES.get() * 1200L));
        p.displayClientMessage(FairyVoice.msg("message.cubicdreams_fairy_companion.caught", f.getDisplayName()), true);
        FairyChatter.sorry(p, f, true);
        return true;
    }

    // ------------------------------------------------------------------ Helping hand (tiers 3 to 5)

    /** The best Companion tier among the fairies out who have Helping hand switched on, or 0. */
    private static int helpingTier(ServerPlayer p) {
        FairyData d = p.getData(FairyCompanion.FAIRY_DATA);
        int best = 0;
        for (FairyProfile q : d.outProfiles()) if (q.has(FairyTree.Ability.HELPING_HAND) && q.happiness() >= 25) best = Math.max(best, q.tier(FairyTree.Branch.COMPANION));
        return best;
    }

    /** Extra drops: one or two more of something the block dropped. Never more of the block itself (no place-and-break loops). */
    private static void extraDrops(net.neoforged.neoforge.event.level.BlockDropsEvent e) {
        if (!(e.getBreaker() instanceof ServerPlayer p) || p instanceof net.neoforged.neoforge.common.util.FakePlayer || p.isCreative()) return;
        if (e.getDrops().isEmpty()) return;
        int tier = helpingTier(p);
        double pct = Config.byTier(Config.HELPING_DROPS.get(), tier);
        if (tier < 3 || pct <= 0 || p.getRandom().nextDouble() * 100 >= pct) return;
        Item self = e.getState().getBlock().asItem();
        List<ItemEntity> l = e.getDrops().stream().filter(it -> !it.getItem().isEmpty() && it.getItem().getItem() != self).toList();
        if (l.isEmpty()) return;
        ItemEntity pick = l.get(p.getRandom().nextInt(l.size()));
        ItemStack more = pick.getItem().copyWithCount(1 + p.getRandom().nextInt(2));
        e.getDrops().add(new ItemEntity(e.getLevel(), pick.getX(), pick.getY(), pick.getZ(), more));
        cubicdreams.fairycompanion.entity.FairyFx.particles(e.getLevel(), ParticleTypes.HAPPY_VILLAGER, pick.getX(), pick.getY() + 0.3, pick.getZ(), 6, 0.25, 0.25, 0.25, 0);
        e.getLevel().playSound(null, e.getPos(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.6F, 1.8F);
        helped(p, new net.minecraft.world.phys.Vec3(pick.getX(), pick.getY() + 0.3, pick.getZ()));
    }

    /** 0.38.0 (review topic 7): you see who helped: a sparkle where it happened and a giggle from the helping fairy. */
    static void helped(ServerPlayer p, net.minecraft.world.phys.Vec3 at) {
        FairyData d = p.getData(FairyCompanion.FAIRY_DATA);
        for (FairyEntity f : FairyManager.all(p)) {
            FairyProfile q = d.profile(f.getProfileId());
            if (q == null || !q.has(FairyTree.Ability.HELPING_HAND)) continue;
            cubicdreams.fairycompanion.entity.FairyFx.particles(p.serverLevel(), ParticleTypes.END_ROD, at.x, at.y, at.z, 8, 0.3, 0.3, 0.3, 0.02);
            f.playSound(FairyCompanion.SOUND_GIGGLE.get(), 0.6F, 1.5F + f.getRandom().nextFloat() * 0.2F);
            return;
        }
    }

    /** 1.0.5: the fairy in the jar helped build the stone; she pops out above the crafting table you're using (or in front of you). */
    public static void heartStoneHelper(ServerPlayer p, net.minecraft.world.Container grid) {
        int color = WildFairyEntity.PALETTE[0];
        for (int i = 0; i < grid.getContainerSize(); i++) {
            ItemStack s = grid.getItem(i);
            if (s.is(FairyCompanion.FAIRY_JAR.get())) { color = cubicdreams.fairycompanion.item.FairyJarItem.getColor(s); break; }
        }
        Vec3 at = p.getEyePosition().add(p.getLookAngle().scale(1.5));
        if (p.pick(5, 0, false) instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) at = Vec3.atCenterOf(hit.getBlockPos()).add(0, 0.9, 0);
        WildFairyEntity.helpedBuild(p, at, color);
    }

    /** Hand-crafted gear: now and then a low-level enchantment, never a curse. Only crafting by hand (no fake players). */
    private static void craftEnchant(net.neoforged.neoforge.event.entity.player.PlayerEvent.ItemCraftedEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || p instanceof net.neoforged.neoforge.common.util.FakePlayer) return;
        ItemStack made = e.getCrafting();
        if (made.is(cubicdreams.fairycompanion.block.FairyBlocks.HEART_STONE_ITEM.get())) { heartStoneHelper(p, e.getInventory()); return; }
        if (made.isEmpty() || made.getMaxStackSize() != 1 || !made.isEnchantable() || made.isEnchanted()) return;
        // a normal click hands you the very stack; a shift-click moves a copy into your inventory, so find that one
        ItemStack target = p.containerMenu.getCarried() == made ? made : null;
        if (target == null) for (ItemStack s : p.getInventory().items)
            if (ItemStack.isSameItemSameComponents(s, made)) { target = s; break; }
        enchantCrafted(p, target == null ? made : target);
    }

    /** Rolls the Helping hand's chance for one hand-crafted item and enchants it in place. @return whether it did. */
    public static boolean enchantCrafted(ServerPlayer p, ItemStack target) {
        if (target.isEmpty() || !target.isEnchantable() || target.isEnchanted()) return false;
        int tier = helpingTier(p);
        double pct = Config.byTier(Config.HELPING_ENCHANT.get(), tier);
        if (tier < 4 || pct <= 0 || p.getRandom().nextDouble() * 100 >= pct) return false;
        var reg = p.registryAccess().registryOrThrow(Registries.ENCHANTMENT);
        var table = reg.getTag(net.minecraft.tags.EnchantmentTags.IN_ENCHANTING_TABLE);
        if (table.isEmpty()) return false;
        var choices = net.minecraft.world.item.enchantment.EnchantmentHelper.selectEnchantment(p.getRandom(), target,
                5 + p.getRandom().nextInt(6), table.get().stream().filter(h -> !h.is(net.minecraft.tags.EnchantmentTags.CURSE)));
        if (choices.isEmpty()) return false;
        for (var c : choices) target.enchant(c.enchantment, c.level);
        p.displayClientMessage(FairyVoice.msg("message.cubicdreams_fairy_companion.helping_enchant", target.getHoverName()), true);
        p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 0.6F, 1.4F);
        helped(p, p.position().add(0, 1.2, 0));
        return true;
    }

    public static void registerEvents(net.neoforged.bus.api.IEventBus bus) {
        bus.addListener(net.neoforged.bus.api.EventPriority.LOW, FairyTraining::extraDrops);
        bus.addListener(FairyTraining::craftEnchant);
        bus.addListener((net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock e) -> {
            if (e.getEntity() instanceof ServerPlayer sp && !e.isCanceled() && !cubicdreams.fairycompanion.Machines.is(sp)) noteOpened(sp, e.getPos()); // 0.40.4: not a machine
        });
    }

    // ------------------------------------------------------------------ Tidy (tier 4): thrown items, her own mess

    /** Tidy: something you threw goes into a container nearby that already holds the same item. */
    private static boolean tidy(ServerPlayer p, FairyEntity f, Memory m, ServerLevel level, long now) {
        m.nextTidy = now + 40;
        for (ItemEntity it : level.getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(10),
                e -> e.isAlive() && e.getAge() > 40 && e.getOwner() == p)) {
            BlockPos box = containerHolding(level, it.blockPosition(), it.getItem(), 8);
            if (box == null) continue;
            return f.startWork(() -> it.isAlive() ? it.position().add(0, 0.3, 0) : null, 120, () -> {
                if (!it.isAlive()) return;
                f.carry(it);
                f.startWork(() -> Vec3.atCenterOf(box).add(0, 0.9, 0), 160, () -> store(p, f, level, box));
            });
        }
        return false;
    }

    /** Puts what the fairy carries into the container; what doesn't fit is put down beside it. */
    private static void store(ServerPlayer p, FairyEntity f, ServerLevel level, BlockPos box) {
        ItemStack stack = f.takeCarried();
        if (stack.isEmpty()) return;
        IItemHandler h = allowedContainer(level, box) ? level.getCapability(Capabilities.ItemHandler.BLOCK, box, null) : null;
        ItemStack rest = h == null ? stack : ItemHandlerHelper.insertItemStacked(h, stack, false);
        if (rest.getCount() < stack.getCount()) {
            lid(level, box, true);
            BlockPos at = box;
            later(p, level, at, 20, () -> lid(level, at, false));
            FairyManager.jobXp(p, 1);
        }
        f.putDown(rest);
    }

    /**
     * From Tidy (0.23.0): where something she fetched goes: a chest or barrel within 8 blocks of where it lay that already
     * holds it, or null to bring it to you. On a server only near your bed or marked places ({@link #atHome}), since Minecraft
     * doesn't know whose chest is whose.
 */
    @Nullable
    static BlockPos chestFor(ServerPlayer p, @Nullable FairyProfile me, ServerLevel level, BlockPos near, ItemStack stack) {
        if (me == null || !me.has(FairyTree.Ability.TIDY) || !atHome(p)) return null;
        return containerHolding(level, near, stack, 8);
    }

    /** Puts what she carries into the chest; returns what didn't fit (she brings that to you). */
    static ItemStack storeFetched(ServerPlayer p, ServerLevel level, BlockPos box, ItemStack stack) {
        IItemHandler h = allowedContainer(level, box) ? level.getCapability(Capabilities.ItemHandler.BLOCK, box, null) : null;
        ItemStack rest = h == null ? stack : ItemHandlerHelper.insertItemStacked(h, stack, false);
        if (rest.getCount() < stack.getCount()) {
            lid(level, box, true);
            later(p, level, box, 20, () -> lid(level, box, false));
            FairyManager.jobXp(p, 1);
        }
        return rest;
    }

    private static boolean cleanMess(ServerPlayer p, FairyEntity f, Memory m, ServerLevel level) {
        for (Iterator<Mess> i = m.mess.iterator(); i.hasNext(); ) {
            Mess ms = i.next();
            if (!(level.getEntity(ms.item()) instanceof ItemEntity it) || !it.isAlive()) { i.remove(); continue; }
            if (it.distanceToSqr(p) > 16 * 16) continue;
            i.remove();
            BlockPos box = ms.container();
            return f.startWork(() -> it.isAlive() ? it.position().add(0, 0.3, 0) : null, 120, () -> {
                if (!it.isAlive()) return;
                f.carry(it);
                f.startWork(() -> Vec3.atCenterOf(box).add(0, 0.9, 0), 160, () -> store(p, f, level, box));
            });
        }
        return false;
    }

    @Nullable
    private static BlockPos containerHolding(ServerLevel level, BlockPos near, ItemStack stack, int r) {
        BlockPos best = null;
        double bestD = Double.MAX_VALUE;
        int cx = near.getX() >> 4, cz = near.getZ() >> 4;
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            if (!level.hasChunk(cx + dx, cz + dz)) continue;
            for (BlockPos q : level.getChunk(cx + dx, cz + dz).getBlockEntitiesPos()) {
                double d = q.distSqr(near);
                if (d > r * r || d >= bestD || !allowedContainer(level, q)) continue;
                IItemHandler h = level.getCapability(Capabilities.ItemHandler.BLOCK, q, null);
                if (h == null) continue;
                for (int s = 0; s < h.getSlots(); s++) {
                    if (ItemStack.isSameItemSameComponents(h.getStackInSlot(s), stack)) { best = q.immutable(); bestD = d; break; }
                }
            }
        }
        return best;
    }

    /** Chests and barrels from the tag only: never trapped chests, Lootr containers or anything in never_touch. */
    static boolean allowedContainer(Level level, BlockPos pos) {
        BlockState s = level.getBlockState(pos);
        return s.is(PRANK_CONTAINERS) && !s.is(NEVER_TOUCH) && !(s.getBlock() instanceof TrappedChestBlock)
                && !"lootr".equals(BuiltInRegistries.BLOCK.getKey(s.getBlock()).getNamespace());
    }

    // ------------------------------------------------------------------ pranks

    /** All the steps she has learned, in every tree (0 to 25): 0.37.0, training anywhere settles her down. */
    public static int trained(FairyProfile me) {
        int n = 0;
        for (FairyTree.Branch b : FairyTree.Branch.values()) n += me.tier(b);
        return n;
    }

    /**
     * Average minutes between pranks: the base at 50% happiness, up to twice as often when unhappy and less when happy,
     * a quarter more often when she has learned nothing yet, then {@link Config#PRANK_CUT_PER_STEP} percent fewer for every
     * step learned in any tree, at most {@link Config#PRANK_CUT_MAX}. 0 = never.
 */
    public static double prankMinutes(FairyProfile me) {
        double base = Config.prankMinutes();
        if (base <= 0) return 0;
        int steps = trained(me);
        double cut = Math.min(Config.PRANK_CUT_MAX.get(), steps * Config.PRANK_CUT_PER_STEP.get()
                + me.tier(FairyTree.Branch.COMPANION) * Config.COMPANION_CUT.get()) / 100.0;
        if (cut >= 1) return 0;
        if (steps == 0) base *= 0.75; // 0.36.0 (): untrained, about every 3 minutes at 50% happiness (was 4)
        return base * (0.5 + me.happiness() / 100.0) / (1 - cut) * FairyTraits.prankMinutes(me.traitEnum());
    }

    /** 0.37.0: happiness alone decides the kind: at 70% happiness, 7 in 10 pranks are happy ones, the rest mean. */
    public static double happyShare(FairyProfile me) { return Math.max(0, Math.min(100, me.happiness())) / 100.0; }

    private static void maybePrank(ServerPlayer p, FairyEntity f, Memory m, ServerLevel level, FairyProfile me, long now) {
        double minutes = prankMinutes(me);
        if (minutes <= 0 || !me.ready("noprank", p.server.overworld().getGameTime()) || level.random.nextDouble() >= 10.0 / (minutes * 1200)) return;
        m.nextPrankCheck = now + 200; // at least 10 s between pranks, whatever the dice say
        // a happy prank if one fits; a mean one, or else a poke (0.36.0: no turning to a happy one)
        boolean wantHappy = level.random.nextDouble() < happyShare(me);
        Prank pr = claimed(p, () -> prankAt(p, f, m, level, null, wantHappy));
        if (pr != null && pr.mean) FairyPranks.hintLater(p, f, me); // P7: she hints at why she's grumpy
    }

    /** Plays one prank (a random one that fits here, or the one asked for). @return the prank played, or null. */
    @Nullable
    public static Prank prank(ServerPlayer p, FairyEntity f, @Nullable Prank want) {
        return claimed(p, () -> prankAt(p, f, mem(p), p.serverLevel(), want, true));
    }

    /** Runs a prank's block search with land claims checked for {@code p} (0.32.0, X1). */
    @Nullable
    private static Prank claimed(ServerPlayer p, java.util.function.Supplier<Prank> run) {
        ServerPlayer was = CLAIMANT.get();
        CLAIMANT.set(p);
        try { return run.get(); } finally { CLAIMANT.set(was); }
    }

    @Nullable
    private static Prank prankAt(ServerPlayer p, FairyEntity f, Memory m, ServerLevel level, @Nullable Prank want, boolean happy) {
        boolean home = atHome(p);
        List<Prank> order = new ArrayList<>(List.of(Prank.values()));
        java.util.Collections.shuffle(order, new java.util.Random(level.random.nextLong()));
        if (m.lastPrank != null && order.size() > 1) { order.remove(m.lastPrank); order.add(m.lastPrank); } // vary it
        // 0.37.0: only the wanted kind; a grumpy fairy pokes you when no mean prank fits here
        order.removeIf(pr -> happy ? pr.mean : !pr.mean && pr != Prank.POKE);
        order.removeIf(FairyPranks::disabled);
        order.sort(java.util.Comparator.comparing(pr -> pr == Prank.POKE && !happy)); // the poke last for a grumpy one
        if (want != null) order = FairyPranks.disabled(want) ? List.of() : List.of(want);
        for (Prank pr : order) {
            boolean ok = switch (pr) {
                case DOOR -> home && door(p, f, m, level);
                case RUMMAGE -> home && rummage(p, f, m, level);
                case NIBBLE -> nibble(p, f);
                case POKE -> poke(p, f);
                case CANDLE -> home && candle(p, f, level);
                case HIDE -> hide(p, f);
                case TICKLE -> tickle(p, f);
                case BELL -> home && bell(p, f, level);
                case NOTE -> home && note(p, f, level);
                case COOKIE -> cookie(p, f);
                case BUTTON -> home && button(p, f, level, me(p, f));
                case SHUFFLE -> FairyPranks.shuffle(p, f, m);
                case CHEST -> home && FairyPranks.chest(p, f, level, m);
                case POT -> home && FairyPranks.pot(p, f, level);
                case SEEK -> FairyPranks.seek(p, f);
                case COPYCAT -> FairyPranks.copycat(p, f);
                case DYE -> home && FairyPranks.dye(p, f, level, m);
                case LACES -> FairyPranks.laces(p, f, m);
                case PUMPKIN -> FairyPranks.pumpkin(p, f, m);
                case RAINCLOUD -> FairyPranks.raincloud(p, f);
                case DOODLE -> FairyPranks.doodle(p, f, level);
                case SPARKLE -> FairyPranks.sparkle(p, f);
                case SERENADE -> FairyPranks.serenade(p, f);
            };
            // hide-and-seek can't be "caught": the stop key just makes her give up
            if (ok) { m.lastPrank = pr; m.prankUntil = pr == Prank.SEEK ? 0 : level.getGameTime() + 160; return pr; }
        }
        return null;
    }

    /**
     * Where it may prank blocks: anywhere in a single-player world; on a server (or a world opened to LAN) only within
     * {@code training.prankHomeRadius} of your bed or one of your marked places, so it never pranks someone else's base.
 */
    public static boolean atHome(ServerPlayer p) {
        if (p.server.isSingleplayer() && !p.server.isPublished()) return true;
        int r = Config.PRANK_HOME_RADIUS.get();
        List<GlobalPos> homes = new ArrayList<>(p.getData(FairyCompanion.FAIRY_DATA).marks().values());
        if (p.getRespawnPosition() != null) homes.add(GlobalPos.of(p.getRespawnDimension(), p.getRespawnPosition()));
        for (GlobalPos g : homes) if (g.dimension() == p.level().dimension() && g.pos().distSqr(p.blockPosition()) <= (double) r * r) return true;
        return false;
    }

    @Nullable
    private static BlockPos nearest(ServerLevel level, BlockPos c, int r, java.util.function.BiPredicate<BlockPos, BlockState> ok) {
        BlockPos best = null;
        double bestD = Double.MAX_VALUE;
        ServerPlayer claimant = CLAIMANT.get();
        for (BlockPos q : BlockPos.betweenClosed(c.offset(-r, -2, -r), c.offset(r, 3, r))) {
            double d = q.distSqr(c);
            if (d >= bestD) continue;
            BlockState s = level.getBlockState(q);
            // 0.32.0 (X1): a prank's block must be one you could change yourself (land claims)
            if (ok.test(q, s) && (claimant == null || FairyClaims.mayChange(claimant, q))) { best = q.immutable(); bestD = d; }
        }
        return best;
    }

    /** The player a prank is for, while it looks for its block (land claims are checked for them). */
    private static final ThreadLocal<ServerPlayer> CLAIMANT = new ThreadLocal<>();

    private static boolean door(ServerPlayer p, FairyEntity f, Memory m, ServerLevel level) {
        BlockPos pos = nearest(level, p.blockPosition(), 6, (q, s) -> s.is(PRANK_DOORS) && !s.is(NEVER_TOUCH)
                && s.hasProperty(BlockStateProperties.OPEN) && !(s.hasProperty(BlockStateProperties.POWERED) && s.getValue(BlockStateProperties.POWERED))
                && !(s.getBlock() instanceof DoorBlock d && (!d.type().canOpenByHand() || s.getValue(DoorBlock.HALF) == net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER)));
        if (pos == null) return false;
        return f.startWork(() -> Vec3.atCenterOf(pos).add(0, 0.4, 0), 120, () -> {
            BlockState s = level.getBlockState(pos);
            if (!s.is(PRANK_DOORS) || !s.hasProperty(BlockStateProperties.OPEN)) return;
            boolean was = s.getValue(BlockStateProperties.OPEN);
            setOpen(level, pos, !was, f);
            f.jingle();
            p.displayClientMessage(FairyVoice.msg(was ? "message.cubicdreams_fairy_companion.prank.door_shut" : "message.cubicdreams_fairy_companion.prank.door",
                    f.getDisplayName(), s.getBlock().getName()), true);
            later(p, level, pos, 50 + level.random.nextInt(40), () -> {
                BlockState now = level.getBlockState(pos);
                if (now.getBlock() == s.getBlock() && now.getValue(BlockStateProperties.OPEN) == !was) setOpen(level, pos, was, f);
            });
        });
    }

    private static void setOpen(ServerLevel level, BlockPos pos, boolean open, FairyEntity f) {
        BlockState s = level.getBlockState(pos);
        if (s.getBlock() instanceof DoorBlock d) { d.setOpen(f, level, s, pos, open); return; }
        if (!s.hasProperty(BlockStateProperties.OPEN) || s.getValue(BlockStateProperties.OPEN) == open) return;
        level.setBlock(pos, s.setValue(BlockStateProperties.OPEN, open), Block.UPDATE_CLIENTS);
        boolean gate = s.getBlock() instanceof FenceGateBlock;
        var sound = gate ? (open ? SoundEvents.FENCE_GATE_OPEN : SoundEvents.FENCE_GATE_CLOSE)
                : s.getBlock() instanceof TrapDoorBlock ? (open ? SoundEvents.WOODEN_TRAPDOOR_OPEN : SoundEvents.WOODEN_TRAPDOOR_CLOSE)
                : (open ? SoundEvents.WOODEN_DOOR_OPEN : SoundEvents.WOODEN_DOOR_CLOSE);
        level.playSound(null, pos, sound, SoundSource.BLOCKS, 1.0F, level.random.nextFloat() * 0.1F + 0.9F);
        level.gameEvent(f, open ? GameEvent.BLOCK_OPEN : GameEvent.BLOCK_CLOSE, pos);
    }

    private static boolean rummage(ServerPlayer p, FairyEntity f, Memory m, ServerLevel level) {
        BlockPos pos = nearest(level, p.blockPosition(), 6, (q, s) -> s.is(PRANK_CONTAINERS) && allowedContainer(level, q));
        if (pos == null) return false;
        return f.startWork(() -> Vec3.atCenterOf(pos).add(0, 0.9, 0), 120, () -> {
            if (!allowedContainer(level, pos)) return;
            lid(level, pos, true);
            f.jingle();
            later(p, level, pos, 40, () -> lid(level, pos, false));
            IItemHandler h = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, null);
            ItemStack junk = ItemStack.EMPTY;
            if (h != null) for (int s = 0; s < h.getSlots() && junk.isEmpty(); s++)
                if (h.getStackInSlot(s).is(PRANK_JUNK)) junk = h.extractItem(s, 1, false);
            if (junk.isEmpty()) {
                p.displayClientMessage(FairyVoice.msg("message.cubicdreams_fairy_companion.prank.rummage", f.getDisplayName()), true);
                return;
            }
            var drop = new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5, junk,
                    (level.random.nextDouble() - 0.5) * 0.3, 0.25, (level.random.nextDouble() - 0.5) * 0.3);
            drop.setUnlimitedLifetime(); // tossed junk never despawns, so nothing is lost
            drop.setPickUpDelay(20);
            level.addFreshEntity(drop);
            m.mess.add(new Mess(drop.getUUID(), pos));
            if (m.mess.size() > 32) m.mess.remove(0);
            p.displayClientMessage(FairyVoice.msg("message.cubicdreams_fairy_companion.prank.toss", f.getDisplayName(), junk.getHoverName()), true);
        });
    }

    /** Opens the lid for 2 s (0.30.0 chest shuffle). */
    static void lidPulse(ServerPlayer p, ServerLevel level, BlockPos pos) {
        lid(level, pos, true);
        later(p, level, pos, 40, () -> lid(level, pos, false));
    }

    @Nullable
    static BlockPos nearestBlock(ServerLevel level, BlockPos c, int r, java.util.function.BiPredicate<BlockPos, BlockState> ok) { return nearest(level, c, r, ok); }

    /** The lid animation of a chest, or a barrel's open look (the contents are never shown). */
    private static void lid(ServerLevel level, BlockPos pos, boolean open) {
        BlockState s = level.getBlockState(pos);
        if (s.getBlock() instanceof ChestBlock) {
            int real = ChestBlockEntity.getOpenCount(level, pos);
            level.blockEvent(pos, s.getBlock(), 1, open ? Math.max(1, real + 1) : real);
            if (real == 0) level.playSound(null, pos, open ? SoundEvents.CHEST_OPEN : SoundEvents.CHEST_CLOSE, SoundSource.BLOCKS, 0.5F, 1.2F);
        } else if (s.getBlock() instanceof BarrelBlock && s.getValue(BarrelBlock.OPEN) != open) {
            if (!open && level.getBlockEntity(pos) instanceof net.minecraft.world.level.block.entity.BarrelBlockEntity be
                    && level.players().stream().anyMatch(pl -> pl.containerMenu instanceof net.minecraft.world.inventory.ChestMenu cm
                    && cm.getContainer() == be)) return; // someone is looking inside: leave it open
            level.setBlock(pos, s.setValue(BarrelBlock.OPEN, open), Block.UPDATE_ALL);
            level.playSound(null, pos, open ? SoundEvents.BARREL_OPEN : SoundEvents.BARREL_CLOSE, SoundSource.BLOCKS, 0.5F, 1.2F);
        }
    }

    private static boolean nibble(ServerPlayer p, FairyEntity f) {
        if (p.isCreative()) return false;
        var inv = p.getInventory();
        int slot = -1;
        for (int i = 0; i < inv.getContainerSize() && slot < 0; i++) if (inv.getItem(i).is(NIBBLES)) slot = i;
        if (slot < 0) return false;
        int s = slot;
        return f.startWork(() -> p.getEyePosition().add(p.getLookAngle().scale(0.8)), 100, () -> {
            ItemStack food = inv.getItem(s);
            if (!food.is(NIBBLES)) return;
            Component name = food.getHoverName();
            ItemStack one = food.copyWithCount(1);
            food.shrink(1);
            cubicdreams.fairycompanion.entity.FairyFx.particles(((ServerLevel) p.level()), new ItemParticleOption(ParticleTypes.ITEM, one), f.getX(), f.getY() + 0.2, f.getZ(), 8, 0.1, 0.1, 0.1, 0.05);
            f.playSound(FairyCompanion.SOUND_EAT.get(), 0.7F, 1.4F);
            f.jingle();
            p.displayClientMessage(FairyVoice.msg("message.cubicdreams_fairy_companion.prank.nibble", f.getDisplayName(), name), true);
        });
    }

    private static boolean poke(ServerPlayer p, FairyEntity f) {
        return f.startWork(() -> p.getEyePosition().add(p.getLookAngle().scale(0.7)), 100, () -> {
            Vec3 push = p.position().subtract(f.position()).multiply(1, 0, 1);
            if (push.lengthSqr() > 1.0E-4) {
                push = push.normalize().scale(0.25);
                p.push(push.x, 0.1, push.z);
                p.hurtMarked = true;
            }
            f.playSound(FairyCompanion.SOUND_BOOP.get(), 0.8F, 1.6F);
            f.jingle();
            p.displayClientMessage(FairyVoice.msg("message.cubicdreams_fairy_companion.prank.poke", f.getDisplayName()), true);
        });
    }

    private static FairyProfile me(ServerPlayer p, FairyEntity f) {
        FairyProfile q = p.getData(FairyCompanion.FAIRY_DATA).profile(f.getProfileId());
        return q == null ? p.getData(FairyCompanion.FAIRY_DATA).leaderProfile() : q;
    }

    /** Mean: blows out a candle or campfire; it relights it with a sparkle 40 to 60 s later (or at once if caught). */
    private static boolean candle(ServerPlayer p, FairyEntity f, ServerLevel level) {
        BlockPos pos = nearest(level, p.blockPosition(), 8, (q, s) -> !s.is(NEVER_TOUCH) && s.hasProperty(BlockStateProperties.LIT) && s.getValue(BlockStateProperties.LIT)
                && (s.getBlock() instanceof net.minecraft.world.level.block.AbstractCandleBlock || s.getBlock() instanceof net.minecraft.world.level.block.CampfireBlock));
        if (pos == null) return false;
        return f.startWork(() -> Vec3.atCenterOf(pos).add(0, 0.6, 0), 120, () -> {
            BlockState s = level.getBlockState(pos);
            if (!s.hasProperty(BlockStateProperties.LIT) || !s.getValue(BlockStateProperties.LIT)) return;
            level.setBlock(pos, s.setValue(BlockStateProperties.LIT, false), Block.UPDATE_ALL);
            cubicdreams.fairycompanion.entity.FairyFx.particles(level, ParticleTypes.SMOKE, pos.getX() + 0.5, pos.getY() + 0.7, pos.getZ() + 0.5, 8, 0.1, 0.1, 0.1, 0.01);
            level.playSound(null, pos, SoundEvents.CANDLE_EXTINGUISH, SoundSource.BLOCKS, 1.0F, 1.0F);
            f.jingle();
            p.displayClientMessage(FairyVoice.msg("message.cubicdreams_fairy_companion.prank.candle", f.getDisplayName(), s.getBlock().getName()), true);
            later(p, level, pos, 800 + level.random.nextInt(400), () -> {
                BlockState now = level.getBlockState(pos);
                if (now.getBlock() != s.getBlock() || now.getValue(BlockStateProperties.LIT)) return;
                level.setBlock(pos, now.setValue(BlockStateProperties.LIT, true), Block.UPDATE_ALL);
                cubicdreams.fairycompanion.entity.FairyFx.particles(level, ParticleTypes.FLAME, pos.getX() + 0.5, pos.getY() + 0.7, pos.getZ() + 0.5, 4, 0.05, 0.05, 0.05, 0.005);
                level.playSound(null, pos, SoundEvents.FLINTANDSTEEL_USE, SoundSource.BLOCKS, 0.5F, 1.6F);
            });
        });
    }

    /** Happy: hides behind you, turning as you turn, until you spot her or she gives up and giggles. */
    private static boolean hide(ServerPlayer p, FairyEntity f) {
        return f.play(FairyPersonality.routine(t -> {
            Vec3 look = p.getLookAngle().multiply(1, 0, 1);
            if (look.lengthSqr() < 1.0E-4) look = new Vec3(0, 0, 1);
            Vec3 to = f.position().subtract(p.getEyePosition()).normalize();
            if (t > 30 && p.getLookAngle().dot(to) > 0.85) { // spotted!
                f.playSound(FairyCompanion.SOUND_GIGGLE.get(), 0.6F, 1.6F);
                return null;
            }
            return p.getEyePosition().subtract(look.normalize().scale(0.9)).add(0, 0.1, 0);
        }, t -> { if (t == 199) f.playSound(FairyCompanion.SOUND_GIGGLE.get(), 0.6F, 1.4F); }, 2.2), 200);
    }

    /** Happy: tickles you until you sneeze (a tiny hop). */
    private static boolean tickle(ServerPlayer p, FairyEntity f) {
        return f.startWork(() -> p.getEyePosition().add(p.getLookAngle().scale(0.5)), 100, () -> {
            p.setDeltaMovement(p.getDeltaMovement().add(0, 0.3, 0));
            p.hurtMarked = true;
            cubicdreams.fairycompanion.entity.FairyFx.particles(((ServerLevel) p.level()), ParticleTypes.SNEEZE, p.getX(), p.getEyeY(), p.getZ(), 6, 0.1, 0.05, 0.1, 0.03);
            p.level().playSound(null, p.blockPosition(), SoundEvents.PANDA_SNEEZE, SoundSource.PLAYERS, 0.6F, 1.2F);
            f.playSound(FairyCompanion.SOUND_GIGGLE.get(), 0.6F, 1.5F);
            p.displayClientMessage(FairyVoice.msg("message.cubicdreams_fairy_companion.prank.tickle", f.getDisplayName()), true);
        });
    }

    /** Happy: rings a bell nearby. */
    private static boolean bell(ServerPlayer p, FairyEntity f, ServerLevel level) {
        BlockPos pos = nearest(level, p.blockPosition(), 8, (q, s) -> s.getBlock() instanceof net.minecraft.world.level.block.BellBlock && !s.is(NEVER_TOUCH));
        if (pos == null) return false;
        return f.startWork(() -> Vec3.atCenterOf(pos).add(0, 0.2, 0.6), 120, () -> {
            if (level.getBlockState(pos).getBlock() instanceof net.minecraft.world.level.block.BellBlock b) b.attemptToRing(f, level, pos, null);
            f.jingle();
            p.displayClientMessage(FairyVoice.msg("message.cubicdreams_fairy_companion.prank.bell", f.getDisplayName()), true);
        });
    }

    /** Happy: plays a note block (the note stays as you tuned it). */
    private static boolean note(ServerPlayer p, FairyEntity f, ServerLevel level) {
        BlockPos pos = nearest(level, p.blockPosition(), 8, (q, s) -> s.is(net.minecraft.world.level.block.Blocks.NOTE_BLOCK) && !s.is(NEVER_TOUCH) && level.getBlockState(q.above()).isAir());
        if (pos == null) return false;
        return f.startWork(() -> Vec3.atCenterOf(pos).add(0, 0.9, 0), 120, () -> {
            if (!level.getBlockState(pos).is(net.minecraft.world.level.block.Blocks.NOTE_BLOCK)) return;
            level.blockEvent(pos, net.minecraft.world.level.block.Blocks.NOTE_BLOCK, 0, 0);
            level.gameEvent(f, GameEvent.NOTE_BLOCK_PLAY, pos);
            f.jingle();
            p.displayClientMessage(FairyVoice.msg("message.cubicdreams_fairy_companion.prank.note", f.getDisplayName()), true);
        });
    }

    /** Happy: steals a cookie or an apple and flies off with it; catch her to get it back (she gives it back anyway after 30 s). */
    private static boolean cookie(ServerPlayer p, FairyEntity f) {
        if (p.isCreative() || !f.getCarried().isEmpty()) return false;
        var inv = p.getInventory();
        int slot = -1;
        for (int i = 0; i < inv.getContainerSize() && slot < 0; i++) if (inv.getItem(i).is(Items.COOKIE) || inv.getItem(i).is(Items.APPLE)) slot = i;
        if (slot < 0) return false;
        int s = slot;
        return f.startWork(() -> p.getEyePosition().add(p.getLookAngle().scale(0.6)), 100, () -> {
            ItemStack it = inv.getItem(s);
            if (!(it.is(Items.COOKIE) || it.is(Items.APPLE))) return;
            f.setCarried(it.split(1));
            f.playSound(FairyCompanion.SOUND_GIGGLE.get(), 0.7F, 1.6F);
            p.displayClientMessage(FairyVoice.msg("message.cubicdreams_fairy_companion.prank.cookie", f.getDisplayName(), f.getCarried().getHoverName()), true);
            f.play(new FairyEntity.Routine() {
                @Override public Vec3 at(int t) {
                    if (f.getCarried().isEmpty()) return null;
                    if (t > 20 && p.distanceToSqr(f) < 2.2 * 2.2) { // caught!
                        p.displayClientMessage(FairyVoice.msg("message.cubicdreams_fairy_companion.prank.cookie_caught", f.getDisplayName()), true);
                        return null;
                    }
                    Vec3 away = f.position().subtract(p.position()).multiply(1, 0, 1);
                    away = away.lengthSqr() < 0.01 ? new Vec3(1, 0, 0) : away.normalize();
                    return p.position().add(away.scale(4.5)).add(0, 1.6 + 0.3 * Math.sin(t * 0.2), 0);
                }
                @Override public void end() {
                    ItemStack back = f.takeCarried();
                    if (back.isEmpty()) return;
                    if (!p.getInventory().add(back)) p.drop(back, false);
                    f.playSound(FairyCompanion.SOUND_GIGGLE.get(), 0.6F, 1.4F);
                }
                @Override public double speed() { return 1.6; }
            }, 600);
        });
    }

    /** Happy: buttons are almost irresistible. An untrained fairy presses one; a Tidy one reaches out, hesitates and pulls back. */
    private static boolean button(ServerPlayer p, FairyEntity f, ServerLevel level, @Nullable FairyProfile me) {
        BlockPos pos = nearest(level, p.blockPosition(), 8, (q, s) -> s.getBlock() instanceof net.minecraft.world.level.block.ButtonBlock && !s.is(NEVER_TOUCH)
                && !s.getValue(BlockStateProperties.POWERED));
        if (pos == null) return false;
        boolean resists = me != null && me.tier(FairyTree.Branch.COMPANION) >= 4;
        return f.startWork(() -> Vec3.atCenterOf(pos).add(Vec3.atLowerCornerOf(level.getBlockState(pos).getValue(net.minecraft.world.level.block.ButtonBlock.FACING).getNormal()).scale(0.4)), 120, () -> {
            BlockState s = level.getBlockState(pos);
            if (!(s.getBlock() instanceof net.minecraft.world.level.block.ButtonBlock b)) return;
            if (resists) {
                f.playSound(FairyCompanion.SOUND_BOOP.get(), 0.4F, 1.2F);
                p.displayClientMessage(FairyVoice.msg("message.cubicdreams_fairy_companion.prank.button_resist", f.getDisplayName()), true);
                return;
            }
            if (!s.getValue(BlockStateProperties.POWERED)) b.press(s, level, pos, null);
            level.playSound(null, pos, SoundEvents.STONE_BUTTON_CLICK_ON, SoundSource.BLOCKS, 0.3F, 0.6F);
            f.jingle();
            p.displayClientMessage(FairyVoice.msg("message.cubicdreams_fairy_companion.prank.button", f.getDisplayName()), true);
        });
    }

    /**
     * Mean (bedtime): an unhappy fairy (below 25%) may poke you awake as you lie down, at most once every 10 minutes.
     * Pressing the stop key right after catches her.
 */
    public static boolean pokeAwake(ServerPlayer p, FairyEntity f) {
        FairyProfile me = me(p, f);
        long now = p.server.overworld().getGameTime();
        if (me == null || !Config.PRANKS.get() || me.happiness() >= 25 || FairyFocus.on(me) || !me.ready("noprank", now) || !me.ready("wake", now) || p.getRandom().nextInt(3) != 0) return false;
        FairyManager.updateFairy(p, me.id(), x -> x.withTimer("wake", now + 12000));
        Memory m = MEMORY.computeIfAbsent(f.getProfileId(), k -> new Memory());
        m.prankUntil = p.serverLevel().getGameTime() + 160;
        p.stopSleepInBed(true, true);
        f.playSound(FairyCompanion.SOUND_BOOP.get(), 0.8F, 1.6F);
        f.jingle();
        p.displayClientMessage(FairyVoice.msg("message.cubicdreams_fairy_companion.prank.wake", f.getDisplayName()), true);
        return true;
    }

    // ------------------------------------------------------------------ putting things back

    static void later(ServerPlayer p, ServerLevel level, BlockPos pos, int ticks, Runnable action) {
        mem(p).undo.add(new Undo(level, pos, level.getGameTime() + ticks, action));
    }

    private static void runUndo(Memory m, long now, boolean all) {
        for (Iterator<Undo> i = m.undo.iterator(); i.hasNext(); ) {
            Undo u = i.next();
            if (!all && u.level().getGameTime() < u.at()) continue;
            i.remove();
            if (u.level().isLoaded(u.pos())) u.action().run();
        }
    }

    public static void forget(ServerPlayer p) {
        JOBS.remove(p.getUUID());
        OPENED.remove(p.getUUID());
        for (UUID k : FairyManager.keys(p)) {
            Memory m = MEMORY.remove(k);
            if (m != null) runUndo(m, 0, true); // shut every door, close every lid now
            FairyPranks.forget(k);
        }
    }

    public static void forgetAll(MinecraftServer server) {
        for (Memory m : MEMORY.values()) runUndo(m, 0, true);
        MEMORY.clear();
        FairyPranks.forgetAll();
        JOBS.clear();
        OPENED.clear();
    }
}
