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
            if (x != null) { level.sendParticles(ParticleTypes.END_ROD, x.getX(), x.getY(), x.getZ(), 6, 0.2, 0.2, 0.2, 0.05); x.discard(); }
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
