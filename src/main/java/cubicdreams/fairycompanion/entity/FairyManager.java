package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.FairyData;
import cubicdreams.fairycompanion.data.FairyLevels;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.player.AdvancementEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerXpEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Keeps exactly one fairy next to every player whose FairyData says it is summoned.
 * Fairies are created on demand and removed on logout and server stop, so none are ever saved to the world.
 */
public final class FairyManager {
    private static final Map<UUID, FairyEntity> FAIRIES = new HashMap<>();

    private FairyManager() {}

    @Nullable
    public static FairyEntity get(ServerPlayer player) {
        FairyEntity f = FAIRIES.get(player.getUUID());
        return f != null && !f.isRemoved() ? f : null;
    }

    /** Creates, moves or removes the player's fairy to match their data. */
    public static void ensure(ServerPlayer player) {
        FairyData data = player.getData(FairyCompanion.FAIRY_DATA);
        FairyEntity f = FAIRIES.get(player.getUUID());
        boolean wanted = data.summoned() && player.isAlive() && !player.isSpectator() && !player.isRemoved();
        boolean valid = f != null && !f.isRemoved() && f.level() == player.level();
        if (!wanted) {
            if (f != null) { f.vanish(); FAIRIES.remove(player.getUUID()); }
            return;
        }
        if (valid) return;
        if (f != null) f.vanish();
        FairyEntity fairy = FairyCompanion.FAIRY.get().create(player.serverLevel());
        if (fairy == null) return;
        Vec3 eye = player.getEyePosition();
        fairy.moveTo(eye.x, eye.y + 0.3, eye.z, 0, 0);
        fairy.setup(player, data);
        player.serverLevel().addFreshEntity(fairy);
        fairy.teleportToOwner(player);
        FAIRIES.put(player.getUUID(), fairy);
    }

    public static void remove(ServerPlayer player) {
        FairyEntity f = FAIRIES.remove(player.getUUID());
        if (f != null) f.vanish();
    }

    /** Gives the player's fairy XP (stored on the player) and announces level-ups and newly learned abilities. */
    public static void addXp(ServerPlayer player, int amount) {
        if (amount <= 0) return;
        FairyData before = player.getData(FairyCompanion.FAIRY_DATA);
        FairyData after = before.addXp(amount);
        player.setData(FairyCompanion.FAIRY_DATA, after);
        int oldLevel = before.level(), newLevel = after.level();
        if (newLevel <= oldLevel) return;
        FairyEntity f = get(player);
        Component name = f != null ? f.getDisplayName() : Component.translatable("entity.cubicdreams_fairy_companion.fairy");
        player.sendSystemMessage(Component.translatable("message.cubicdreams_fairy_companion.level_up", name, newLevel));
        for (FairyLevels.Ability a : FairyLevels.Ability.values())
            if (a.level() > oldLevel && a.level() <= newLevel)
                player.sendSystemMessage(Component.translatable("message.cubicdreams_fairy_companion.learned", name, a.displayName()));
        if (f != null) f.react(FairyEntity.Reaction.LEVEL_UP);
    }

    // ---- warnings: tool or armour about to break, very hungry

    private static final Map<UUID, java.util.Set<String>> WARNED = new HashMap<>();

    public static void checkWarnings(ServerPlayer p) {
        FairyEntity f = get(p);
        if (f == null || !cubicdreams.fairycompanion.Config.WARNINGS.get()
                || !FairyLevels.has(p.getData(FairyCompanion.FAIRY_DATA).level(), FairyLevels.Ability.WARNINGS)) return;
        java.util.Set<String> warned = WARNED.computeIfAbsent(p.getUUID(), k -> new java.util.HashSet<>());
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (slot.getType() == EquipmentSlot.Type.ANIMAL_ARMOR) continue;
            ItemStack s = p.getItemBySlot(slot);
            String key = slot.getName();
            if (s.isDamageableItem() && s.getMaxDamage() - s.getDamageValue() <= Math.max(5, s.getMaxDamage() / 20)) {
                String id = key + "|" + BuiltInRegistries.ITEM.getKey(s.getItem());
                if (warned.add(id)) { warned.removeIf(w -> w.startsWith(key + "|") && !w.equals(id)); f.alert(p, Component.translatable("message.cubicdreams_fairy_companion.warn_durability", s.getHoverName())); return; }
            } else warned.removeIf(w -> w.startsWith(key + "|"));
        }
        int food = p.getFoodData().getFoodLevel();
        if (food <= 6 && !p.isCreative()) {
            if (warned.add("food")) f.alert(p, Component.translatable("message.cubicdreams_fairy_companion.warn_hunger"));
        } else if (food > 10) warned.remove("food");
    }

    // ---- hazards: lava right next to you, a deep drop ahead

    private static final class HazardMemory {
        Vec3 lastPos = Vec3.ZERO;
        long quietUntil;
        @Nullable net.minecraft.core.BlockPos lastSpot;
        long lastSpotTime;
    }

    private static final Map<UUID, HazardMemory> HAZARDS = new HashMap<>();

    /** Called every 5 ticks. Each spot is announced once (again only after a minute or 6+ blocks away), at most once per 5 s. */
    public static void checkHazards(ServerPlayer p) {
        FairyEntity f = get(p);
        HazardMemory h = HAZARDS.computeIfAbsent(p.getUUID(), k -> new HazardMemory());
        Vec3 pos = p.position();
        Vec3 move = new Vec3(pos.x - h.lastPos.x, 0, pos.z - h.lastPos.z);
        h.lastPos = pos;
        if (move.lengthSqr() > 4) return; // teleported
        if (f == null || f.isBusyForHazard() || !cubicdreams.fairycompanion.Config.HAZARDS.get()
                || !FairyLevels.has(p.getData(FairyCompanion.FAIRY_DATA).level(), FairyLevels.Ability.HAZARDS)) return;
        if (p.isCreative() || p.isSpectator() || p.getAbilities().flying || p.isFallFlying() || p.isPassenger()) return;
        long now = p.serverLevel().getGameTime();
        if (now < h.quietUntil) return;

        net.minecraft.core.BlockPos lava = p.fireImmune() || p.hasEffect(net.minecraft.world.effect.MobEffects.FIRE_RESISTANCE) ? null : nearbyLava(p, move);
        net.minecraft.core.BlockPos spot = lava != null ? lava : dropAhead(p, move);
        if (spot == null) return;
        if (h.lastSpot != null && h.lastSpot.distSqr(spot) < 36 && now - h.lastSpotTime < 1200) return;
        h.lastSpot = spot;
        h.lastSpotTime = now;
        h.quietUntil = now + 100;
        f.warnHazard(p, spot, Component.translatable(lava != null ? "message.cubicdreams_fairy_companion.warn_lava" : "message.cubicdreams_fairy_companion.warn_drop"));
    }

    /** Lava within 2 blocks (from one below the feet to head height) that is right beside you or that you are walking toward. */
    @Nullable
    private static net.minecraft.core.BlockPos nearbyLava(ServerPlayer p, Vec3 move) {
        net.minecraft.core.BlockPos feet = p.blockPosition(), best = null;
        double bestD = Double.MAX_VALUE;
        for (net.minecraft.core.BlockPos q : net.minecraft.core.BlockPos.betweenClosed(feet.offset(-2, -1, -2), feet.offset(2, 1, 2))) {
            if (!p.level().getFluidState(q).is(net.minecraft.tags.FluidTags.LAVA)) continue;
            Vec3 to = new Vec3(q.getX() + 0.5 - p.getX(), 0, q.getZ() + 0.5 - p.getZ());
            double d = to.length();
            boolean beside = d <= 1.3;
            boolean toward = move.lengthSqr() > 0.04 && move.normalize().dot(to.normalize()) > 0.5;
            if ((beside || toward) && d < bestD) { bestD = d; best = q.immutable(); }
        }
        return best;
    }

    /** Walking (not sneaking) toward an edge with a drop of at least hazardDropHeight blocks that does not end in water. */
    @Nullable
    private static net.minecraft.core.BlockPos dropAhead(ServerPlayer p, Vec3 move) {
        if (!p.onGround() || p.isShiftKeyDown() || p.hasEffect(net.minecraft.world.effect.MobEffects.SLOW_FALLING) || move.lengthSqr() < 0.3 * 0.3) return null;
        var level = p.level();
        int need = cubicdreams.fairycompanion.Config.HAZARD_DROP_HEIGHT.get();
        Vec3 dir = move.normalize();
        for (double d = 0.8; d <= 2.0; d += 0.6) {
            net.minecraft.core.BlockPos q = net.minecraft.core.BlockPos.containing(p.getX() + dir.x * d, p.getY() + 0.1, p.getZ() + dir.z * d);
            if (!level.getBlockState(q).getCollisionShape(level, q).isEmpty()) return null; // a wall ahead, not an edge
            int fall = 0;
            net.minecraft.core.BlockPos c = q;
            while (fall <= need && level.isInWorldBounds(c)) {
                var st = level.getBlockState(c);
                if (!st.getFluidState().isEmpty()) { if (st.getFluidState().is(net.minecraft.tags.FluidTags.WATER)) fall = -1; break; }
                if (!st.getCollisionShape(level, c).isEmpty()) break;
                fall++;
                c = c.below();
            }
            if (fall == 1) continue; // a step down: look a little further
            if (fall > need || (fall > 1 && !level.isInWorldBounds(c))) return q.immutable(); // fall counts the air at feet level too
            if (fall >= 2 || fall < 0) return null;
        }
        return null;
    }

    private static void react(Object entity, FairyEntity.Reaction r) {
        if (entity instanceof ServerPlayer sp) {
            FairyEntity f = get(sp);
            if (f != null) f.react(r);
        }
    }

    public static void registerEvents(IEventBus bus) {
        bus.addListener((PlayerTickEvent.Post e) -> {
            if (e.getEntity() instanceof ServerPlayer sp && sp.tickCount % 10 == 0) {
                ensure(sp);
                if (sp.tickCount % 20 == 0) checkWarnings(sp);
            }
            if (e.getEntity() instanceof ServerPlayer sp && sp.tickCount % 5 == 0) checkHazards(sp);
        });
        bus.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> { if (e.getEntity() instanceof ServerPlayer sp) { remove(sp); WARNED.remove(sp.getUUID()); HAZARDS.remove(sp.getUUID()); } });
        bus.addListener((PlayerEvent.PlayerChangedDimensionEvent e) -> { if (e.getEntity() instanceof ServerPlayer sp) ensure(sp); });
        bus.addListener((PlayerEvent.PlayerRespawnEvent e) -> { if (e.getEntity() instanceof ServerPlayer sp) ensure(sp); });
        bus.addListener((ServerStoppingEvent e) -> {
            FAIRIES.values().forEach(FairyEntity::vanish);
            FAIRIES.clear();
        });
        bus.addListener((ServerStoppedEvent e) -> { FAIRIES.clear(); WARNED.clear(); HAZARDS.clear(); });

        bus.addListener((LivingEntityUseItemEvent.Finish e) -> {
            if (e.getItem().has(DataComponents.FOOD)) react(e.getEntity(), FairyEntity.Reaction.EAT);
        });
        bus.addListener((PlayerXpEvent.LevelChange e) -> { if (e.getLevels() > 0) react(e.getEntity(), FairyEntity.Reaction.LEVEL_UP); });
        bus.addListener((AdvancementEvent.AdvancementEarnEvent e) -> {
            var display = e.getAdvancement().value().display();
            if (display.isPresent() && display.get().shouldAnnounceChat()) react(e.getEntity(), FairyEntity.Reaction.LEVEL_UP);
        });
        bus.addListener((LivingDamageEvent.Post e) -> { if (e.getNewDamage() > 0) react(e.getEntity(), FairyEntity.Reaction.HURT); });
    }
}
