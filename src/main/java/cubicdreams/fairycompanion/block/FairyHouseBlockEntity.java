package cubicdreams.fairycompanion.block;

import cubicdreams.fairycompanion.Config;
import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.FairyData;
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
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider r) { super.saveAdditional(tag, r); if (owner != null) tag.putUUID("Owner", owner); }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider r) { super.loadAdditional(tag, r); owner = tag.hasUUID("Owner") ? tag.getUUID("Owner") : null; }

    @Override
    public void setRemoved() { super.setRemoved(); clear(); }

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
        if (!(lvl instanceof ServerLevel level) || level.getGameTime() % 20 != (pos.asLong() & 15)) return;
        be.refresh(level);
        long t = level.getGameTime() / 20; // once a second from here
        if (t % 30 == 0 && Config.HOUSE_DECORATIONS.get()) be.measureComfort(level);
        if (t % 30 == 15 && Config.HOUSE_CHORES.get()) be.chore(level);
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

    /** 0.38.0 (review): the crowd counts. Reach: 1 block per fairy at home, at least {@link #CHORE_MIN_RANGE}. */
    public static final int CHORE_MIN_RANGE = 4, FAIRIES_PER_CHORE = 4;
    public int choreRange() { return Math.max(CHORE_MIN_RANGE, shown.size()); }
    /** Today's chores, for the note: crops harvested, things picked up, animals fed. */
    private int harvested, pickedUp, fed;
    private long choreDay = -1;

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
     * Every 30 s, while her stand-ins are out and a chest is beside the house: one of them does one chore within 8 blocks,
     * harvesting a ripe crop (and replanting it), picking up something left lying on the ground for a while, or feeding two
     * animals of a kind (with food from the chest) so they have young. What she gathers goes in the chest, with a note.
 */
    public void chore(ServerLevel level) {
        if (shown.isEmpty()) return;
        var c = chest(level);
        if (c == null) return;
        java.util.List<WildFairyEntity> helpers = new java.util.ArrayList<>();
        for (UUID e : shown.values()) if (level.getEntity(e) instanceof WildFairyEntity w && w.isAlive()) helpers.add(w);
        if (helpers.isEmpty()) return;
        long day = level.getDayTime() / 24000L;
        if (day != choreDay) { choreDay = day; harvested = pickedUp = fed = 0; }
        // 0.38.0 (review): one chore every 30 s per 4 fairies at home (at least one)
        int chores = Math.max(1, helpers.size() / FAIRIES_PER_CHORE);
        WildFairyEntity last = null;
        for (int i = 0; i < chores; i++) {
            WildFairyEntity helper = helpers.get(i % helpers.size());
            if (harvest(level, c, helper) || pickUp(level, c, helper) || feed(level, c, helper)) last = helper;
            else break; // nothing left to do
        }
        if (last != null) note(c, last);
    }

    private boolean harvest(ServerLevel level, net.minecraft.world.Container c, WildFairyEntity w) {
        List<BlockPos> ripe = new java.util.ArrayList<>(); // 0.32.0 (X1): sections without a ripe crop are skipped
        cubicdreams.fairycompanion.entity.FairyScan.box(level, worldPosition.offset(-choreRange(), -2, -choreRange()), worldPosition.offset(choreRange(), 2, choreRange()),
                s -> s.getBlock() instanceof net.minecraft.world.level.block.CropBlock cb && cb.isMaxAge(s), (q, s) -> ripe.add(q.immutable()));
        for (BlockPos q : ripe) {
            BlockState s = level.getBlockState(q);
            if (!(s.getBlock() instanceof net.minecraft.world.level.block.CropBlock crop) || !crop.isMaxAge(s)) continue;
            List<ItemStack> drops = net.minecraft.world.level.block.Block.getDrops(s, level, q, null);
            if (drops.stream().anyMatch(d -> !fits(c, d))) return false; // the chest is full
            boolean replanted = false;
            for (ItemStack d : drops) { // one seed goes back in the ground
                if (!replanted && d.getItem() == crop.getCloneItemStack(level, q, s).getItem()) { d.shrink(1); replanted = true; }
                if (!d.isEmpty()) store(c, d);
            }
            level.setBlock(q, crop.getStateForAge(0), 3);
            cubicdreams.fairycompanion.entity.FairyFx.particles(level, ParticleTypes.HAPPY_VILLAGER, q.getX() + 0.5, q.getY() + 0.5, q.getZ() + 0.5, 4, 0.3, 0.2, 0.3, 0);
            w.dartTo(net.minecraft.world.phys.Vec3.atCenterOf(q).add(0, 0.8, 0));
            harvested++;
            return true;
        }
        return false;
    }

    private boolean pickUp(ServerLevel level, net.minecraft.world.Container c, WildFairyEntity w) {
        var box = new net.minecraft.world.phys.AABB(worldPosition).inflate(choreRange(), 3, choreRange());
        for (var e : level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, box, e -> e.isAlive() && e.getAge() > 200 && !e.hasPickUpDelay())) {
            ItemStack s = e.getItem().copy();
            int before = s.getCount();
            store(c, s);
            if (s.getCount() == before) continue; // no room for this one
            if (s.isEmpty()) e.discard(); else e.setItem(s);
            w.dartTo(e.position().add(0, 0.8, 0));
            pickedUp++;
            return true;
        }
        return false;
    }

    private boolean feed(ServerLevel level, net.minecraft.world.Container c, WildFairyEntity w) {
        var box = new net.minecraft.world.phys.AABB(worldPosition).inflate(choreRange(), 3, choreRange());
        var animals = level.getEntitiesOfClass(net.minecraft.world.entity.animal.Animal.class, box, a -> a.isAlive() && a.getAge() == 0 && a.canFallInLove());
        for (var a : animals) {
            long kind = animals.stream().filter(b -> b.getType() == a.getType()).count();
            long all = level.getEntitiesOfClass(net.minecraft.world.entity.animal.Animal.class, box, b -> b.getType() == a.getType()).size();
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
            fed += 2;
            return true;
        }
        return false;
    }

    /** Her note in the chest: what the fairies did today (one note, kept up to date). */
    private void note(net.minecraft.world.Container c, WildFairyEntity w) {
        List<net.minecraft.network.chat.Component> lines = new java.util.ArrayList<>();
        var style = net.minecraft.network.chat.Style.EMPTY.withItalic(false).withColor(net.minecraft.ChatFormatting.GRAY);
        if (harvested > 0) lines.add(net.minecraft.network.chat.Component.translatable("note.cubicdreams_fairy_companion.harvested", harvested).withStyle(style));
        if (pickedUp > 0) lines.add(net.minecraft.network.chat.Component.translatable("note.cubicdreams_fairy_companion.picked_up", pickedUp).withStyle(style));
        if (fed > 0) lines.add(net.minecraft.network.chat.Component.translatable("note.cubicdreams_fairy_companion.fed", fed).withStyle(style));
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
        if (be.owner == null) return;
        ServerPlayer p = level.getServer().getPlayerList().getPlayer(be.owner);
        if (p == null && level.getPlayerByUUID(be.owner) instanceof ServerPlayer sp) p = sp;
        Set<UUID> want = new HashSet<>();
        FairyData d = p == null ? null : p.getData(FairyCompanion.FAIRY_DATA);
        if (d != null) {
            var out = d.outIds();
            for (FairyProfile q : d.roster()) {
                if (want.size() >= Config.HOUSE_CAPACITY.get()) break;
                if (!out.contains(q.id()) && !q.isAway()) want.add(q.id());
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
            if (!q.name().isEmpty()) w.setCustomName(net.minecraft.network.chat.Component.literal(q.name()));
            level.addFreshEntity(w);
            be.shown.put(id, w.getUUID());
        }
    }
}
