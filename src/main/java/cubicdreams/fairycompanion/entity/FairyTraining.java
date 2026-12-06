package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.Config;
import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.FairyData;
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
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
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
 * The Training branch (phase 3). Runs on the server every 10 ticks per player.
 * <ul>
 *   <li>Untrained, it is a troublemaker: it flips doors, trapdoors and gates (and shuts them again), rummages in chests and
 *       barrels and tosses out a piece of junk, nibbles your apples and pokes you. Every prank plays a cheeky jingle.</li>
 *   <li>1 Curious: far fewer pranks (fetching comes with it).</li>
 *   <li>2 On duty: a toggle in its menu. On duty it helps instead of playing, which drains sparkle; when it runs low it goes
 *       off duty to play and refill, then back on by itself. It shears sheep.</li>
 *   <li>3 Helpful: harvests and replants, sprinkles growth dust now and then, gathers XP orbs for you.</li>
 *   <li>4 Tidy: items you throw go into the nearest container that already holds them; it cleans up its own prank mess.</li>
 *   <li>5 Devoted: duty costs nothing any more, and it gives you Luck.</li>
 * </ul>
 * Guard rails: only blocks in the data tags (never redstone controls, iron doors, trapped or Lootr chests, or anything in
 * {@code #cubicdreams_fairy_companion:never_touch}); powered doors are left alone; on a server, pranks only happen near your bed or your
 * marked places (your own base), never in someone else's; junk it tosses never despawns and doors it opens are shut again.
 */
public final class FairyTraining {
    public static final TagKey<Block> PRANK_DOORS = TagKey.create(Registries.BLOCK, FairyCompanion.id("prank_doors"));
    public static final TagKey<Block> PRANK_CONTAINERS = TagKey.create(Registries.BLOCK, FairyCompanion.id("prank_containers"));
    public static final TagKey<Block> NEVER_TOUCH = TagKey.create(Registries.BLOCK, FairyCompanion.id("never_touch"));
    public static final TagKey<Item> PRANK_JUNK = TagKey.create(Registries.ITEM, FairyCompanion.id("prank_junk"));
    public static final TagKey<Item> NIBBLES = TagKey.create(Registries.ITEM, FairyCompanion.id("nibbles"));

    public enum Prank { DOOR, RUMMAGE, NIBBLE, POKE }

    /** Something to put back later: a door to shut, a lid to close. */
    private record Undo(ServerLevel level, BlockPos pos, long at, Runnable action) {}
    /** Junk it tossed out of a container, to put back once it's Tidy. */
    private record Mess(UUID item, BlockPos container) {}

    private static final class Memory {
        boolean resting;
        long nextShear, nextDust, nextTidy, nextPrankCheck;
        final List<Undo> undo = new ArrayList<>();
        final List<Mess> mess = new ArrayList<>();
        @Nullable Prank lastPrank;
    }

    private static final Map<UUID, Memory> MEMORY = new HashMap<>();

    private FairyTraining() {}

    // ------------------------------------------------------------------ duty

    /** Whether the fairy is on duty right now: Training 2+, the toggle on, and not resting to refill. */
    public static boolean onDuty(ServerPlayer p) {
        FairyData d = p.getData(FairyCompanion.FAIRY_DATA);
        Memory m = MEMORY.get(p.getUUID());
        return d.tier(FairyTree.Branch.TRAINING) >= 2 && d.has(FairyTree.Ability.ON_DUTY) && (m == null || !m.resting);
    }

    public static boolean isResting(ServerPlayer p) { Memory m = MEMORY.get(p.getUUID()); return m != null && m.resting; }

    /** Sparkle per second that duty costs at this Training tier (the fairy refills about 1 per second). */
    public static double drain(int tier) {
        var l = Config.DUTY_DRAIN.get();
        if (tier < 2 || l.isEmpty()) return 0;
        return l.get(Math.min(l.size(), tier - 1) - 1);
    }

    // ------------------------------------------------------------------ the check

    public static void check(ServerPlayer p) {
        Memory m = MEMORY.computeIfAbsent(p.getUUID(), k -> new Memory());
        ServerLevel level = p.serverLevel();
        long now = level.getGameTime();
        runUndo(m, now, false);
        FairyEntity f = FairyManager.get(p);
        FairyData data = p.getData(FairyCompanion.FAIRY_DATA);
        if (f == null || !p.isAlive() || p.isSpectator()) return;
        int tier = data.tier(FairyTree.Branch.TRAINING);

        if (tier >= 5 && data.has(FairyTree.Ability.LUCK) && Config.TRAINING_LUCK.get())
            p.addEffect(new MobEffectInstance(MobEffects.LUCK, 60, 0, true, false, true), f);

        // duty: on, draining, until low; then off to play and refill; back on once full again
        boolean toggle = tier >= 2 && data.has(FairyTree.Ability.ON_DUTY);
        float max = Math.max(1, data.leaderProfile().maxSparkle()), frac = FairyManager.sparkle(p) / max;
        if (!toggle) m.resting = false;
        else if (!m.resting && frac < 0.3F && drain(tier) > 0) {
            m.resting = true;
            p.displayClientMessage(Component.translatable("message.cubicdreams_fairy_companion.off_duty", f.getDisplayName()), true);
        } else if (m.resting && frac >= 0.9F) {
            m.resting = false;
            p.displayClientMessage(Component.translatable("message.cubicdreams_fairy_companion.on_duty", f.getDisplayName()), true);
        }
        boolean duty = toggle && !m.resting;
        if (duty && p.tickCount % 20 < 10) FairyManager.spend(p, (float) (drain(tier) * FairyTraits.dutyDrain(data.leaderProfile().traitEnum())));

        if (f.isStopped()) return;
        boolean grief = net.neoforged.neoforge.event.EventHooks.canEntityGrief(level, f);
        // Tidy cleans up its own mess even off duty
        if (tier >= 4 && data.has(FairyTree.Ability.TIDY) && f.canWork() && cleanMess(p, f, m, level)) return;
        if (duty) {
            if (tier >= 3 && data.has(FairyTree.Ability.XP_ORBS)) gatherOrbs(p, f, level);
            if (!f.canWork()) return;
            if (tier >= 4 && data.has(FairyTree.Ability.TIDY) && now >= m.nextTidy && tidy(p, f, m, level, now)) return;
            if (tier >= 2 && data.has(FairyTree.Ability.SHEAR) && now >= m.nextShear && shear(p, f, m, now)) return;
            if (tier >= 3 && data.has(FairyTree.Ability.GROWTH_DUST) && grief && now >= m.nextDust && growthDust(p, f, m, level, now)) return;
            return; // on duty: no pranks
        }
        if (Config.PRANKS.get() && f.canWork() && now >= m.nextPrankCheck && !p.isSleeping()) maybePrank(p, f, m, level, tier, now);
    }

    // ------------------------------------------------------------------ jobs

    private static boolean shear(ServerPlayer p, FairyEntity f, Memory m, long now) {
        m.nextShear = now + 40;
        Sheep sheep = p.level().getEntitiesOfClass(Sheep.class, p.getBoundingBox().inflate(8), s -> s.isAlive() && s.readyForShearing())
                .stream().min(java.util.Comparator.comparingDouble(s -> s.distanceToSqr(p))).orElse(null);
        if (sheep == null) return false;
        return f.startWork(() -> sheep.isAlive() && sheep.readyForShearing() ? sheep.position().add(0, sheep.getBbHeight() + 0.3, 0) : null, 160, () -> {
            if (!sheep.isAlive() || !sheep.readyForShearing()) return;
            sheep.shear(SoundSource.PLAYERS);
            sheep.gameEvent(GameEvent.SHEAR, f);
            FairyManager.jobXp(p, 1);
        });
    }

    private static boolean growthDust(ServerPlayer p, FairyEntity f, Memory m, ServerLevel level, long now) {
        m.nextDust = now + 20L * Config.GROWTH_DUST_SECONDS.get();
        if (FairyManager.sparkle(p) < Config.GROWTH_DUST_COST.get()) return false;
        BlockPos c = p.blockPosition(), pick = null;
        int seen = 0;
        for (BlockPos q : BlockPos.betweenClosed(c.offset(-6, -2, -6), c.offset(6, 2, 6))) {
            BlockState s = level.getBlockState(q);
            if (s.getBlock() instanceof BonemealableBlock b && !(s.getBlock() instanceof net.minecraft.world.level.block.GrassBlock)
                    && !s.is(NEVER_TOUCH) && b.isValidBonemealTarget(level, q, s) && level.random.nextInt(++seen) == 0) pick = q.immutable();
        }
        if (pick == null) return false;
        BlockPos at = pick;
        return f.startWork(() -> Vec3.atBottomCenterOf(at).add(0, 1.0, 0), 120, () -> {
            BlockState s = level.getBlockState(at);
            if (!(s.getBlock() instanceof BonemealableBlock b) || !b.isValidBonemealTarget(level, at, s)) return;
            if (!FairySpells.attempt(p, f, FairyTree.Branch.TRAINING, Config.GROWTH_DUST_COST.get())) return;
            if (b.isBonemealSuccess(level, level.random, at, s)) b.performBonemeal(level, level.random, at, s);
            level.levelEvent(1505, at, 15); // the bone meal sparkles
        });
    }

    /** XP orbs near you drift to you along a trail of sparkles. */
    private static void gatherOrbs(ServerPlayer p, FairyEntity f, ServerLevel level) {
        for (ExperienceOrb orb : level.getEntitiesOfClass(ExperienceOrb.class, p.getBoundingBox().inflate(12), o -> o.isAlive() && o.distanceToSqr(p) > 2.5)) {
            Vec3 to = p.position().add(0, 0.6, 0).subtract(orb.position());
            orb.setDeltaMovement(to.normalize().scale(0.45));
            orb.hurtMarked = true;
            level.sendParticles(ParticleTypes.END_ROD, orb.getX(), orb.getY() + 0.2, orb.getZ(), 1, 0.05, 0.05, 0.05, 0);
        }
    }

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
    private static boolean allowedContainer(Level level, BlockPos pos) {
        BlockState s = level.getBlockState(pos);
        return s.is(PRANK_CONTAINERS) && !s.is(NEVER_TOUCH) && !(s.getBlock() instanceof TrappedChestBlock)
                && !"lootr".equals(BuiltInRegistries.BLOCK.getKey(s.getBlock()).getNamespace());
    }

    // ------------------------------------------------------------------ pranks

    /** Average minutes between pranks, by Training tier 0 to 5 (never on duty). */
    private static double prankMinutes(int tier) {
        var l = Config.PRANK_MINUTES.get();
        return l.isEmpty() ? 0 : l.get(Math.min(l.size() - 1, tier));
    }

    private static void maybePrank(ServerPlayer p, FairyEntity f, Memory m, ServerLevel level, int tier, long now) {
        double minutes = prankMinutes(tier) * FairyTraits.prankMinutes(p.getData(FairyCompanion.FAIRY_DATA).leaderProfile().traitEnum());
        if (minutes <= 0 || level.random.nextDouble() >= 10.0 / (minutes * 1200)) return;
        m.nextPrankCheck = now + 200; // at least 10 s between pranks, whatever the dice say
        prank(p, f, m, level, null);
    }

    /** Plays one prank (a random one that fits here, or the one asked for). @return the prank played, or null. */
    @Nullable
    public static Prank prank(ServerPlayer p, FairyEntity f, @Nullable Prank want) {
        return prank(p, f, MEMORY.computeIfAbsent(p.getUUID(), k -> new Memory()), p.serverLevel(), want);
    }

    @Nullable
    private static Prank prank(ServerPlayer p, FairyEntity f, Memory m, ServerLevel level, @Nullable Prank want) {
        boolean home = atHome(p);
        List<Prank> order = new ArrayList<>(List.of(Prank.values()));
        java.util.Collections.shuffle(order, new java.util.Random(level.random.nextLong()));
        if (m.lastPrank != null && order.size() > 1) { order.remove(m.lastPrank); order.add(m.lastPrank); } // vary it
        if (want != null) order = List.of(want);
        for (Prank pr : order) {
            boolean ok = switch (pr) {
                case DOOR -> home && door(p, f, m, level);
                case RUMMAGE -> home && rummage(p, f, m, level);
                case NIBBLE -> nibble(p, f);
                case POKE -> poke(p, f);
            };
            if (ok) { m.lastPrank = pr; return pr; }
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
        for (BlockPos q : BlockPos.betweenClosed(c.offset(-r, -2, -r), c.offset(r, 3, r))) {
            double d = q.distSqr(c);
            if (d >= bestD) continue;
            BlockState s = level.getBlockState(q);
            if (ok.test(q, s)) { best = q.immutable(); bestD = d; }
        }
        return best;
    }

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
            p.displayClientMessage(Component.translatable(was ? "message.cubicdreams_fairy_companion.prank.door_shut" : "message.cubicdreams_fairy_companion.prank.door",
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
                p.displayClientMessage(Component.translatable("message.cubicdreams_fairy_companion.prank.rummage", f.getDisplayName()), true);
                return;
            }
            var drop = new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5, junk,
                    (level.random.nextDouble() - 0.5) * 0.3, 0.25, (level.random.nextDouble() - 0.5) * 0.3);
            drop.setUnlimitedLifetime(); // tossed junk never despawns, so nothing is lost
            drop.setPickUpDelay(20);
            level.addFreshEntity(drop);
            m.mess.add(new Mess(drop.getUUID(), pos));
            if (m.mess.size() > 32) m.mess.remove(0);
            p.displayClientMessage(Component.translatable("message.cubicdreams_fairy_companion.prank.toss", f.getDisplayName(), junk.getHoverName()), true);
        });
    }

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
            ((ServerLevel) p.level()).sendParticles(new ItemParticleOption(ParticleTypes.ITEM, one), f.getX(), f.getY() + 0.2, f.getZ(), 8, 0.1, 0.1, 0.1, 0.05);
            f.playSound(FairyCompanion.SOUND_EAT.get(), 0.7F, 1.4F);
            f.jingle();
            p.displayClientMessage(Component.translatable("message.cubicdreams_fairy_companion.prank.nibble", f.getDisplayName(), name), true);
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
            p.displayClientMessage(Component.translatable("message.cubicdreams_fairy_companion.prank.poke", f.getDisplayName()), true);
        });
    }

    // ------------------------------------------------------------------ putting things back

    private static void later(ServerPlayer p, ServerLevel level, BlockPos pos, int ticks, Runnable action) {
        MEMORY.computeIfAbsent(p.getUUID(), k -> new Memory()).undo.add(new Undo(level, pos, level.getGameTime() + ticks, action));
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
        Memory m = MEMORY.remove(p.getUUID());
        if (m != null) runUndo(m, 0, true); // shut every door, close every lid now
    }

    public static void forgetAll(MinecraftServer server) {
        for (Memory m : MEMORY.values()) runUndo(m, 0, true);
        MEMORY.clear();
    }
}
