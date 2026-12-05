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

    /** A fainted fairy comes back by itself once it has rested. */
    public static void recoverIfRested(ServerPlayer p) {
        FairyData d = p.getData(FairyCompanion.FAIRY_DATA);
        if (d.faintUntil() <= 0 || p.server.overworld().getGameTime() < d.faintUntil()) return;
        p.setData(FairyCompanion.FAIRY_DATA, d.withFaintUntil(0).withSummoned(true));
        Component name = d.name().isEmpty() ? Component.translatable("entity.cubicdreams_fairy_companion.fairy") : Component.literal(d.name());
        p.displayClientMessage(Component.translatable("message.cubicdreams_fairy_companion.recovered", name), true);
    }

    /** Minutes a fainted fairy still rests, or 0. */
    public static long restingMinutes(ServerPlayer p) {
        long left = p.getData(FairyCompanion.FAIRY_DATA).faintUntil() - p.server.overworld().getGameTime();
        return left > 0 ? (left + 1199) / 1200 : 0;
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
        for (FairyLevels.Ability a : FairyLevels.Ability.byLevel())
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

    // ---- monsters: something that is after you from behind or out of sight, or a creeper about to blow

    private static final Map<UUID, Map<Integer, Long>> MONSTERS_WARNED = new HashMap<>();

    /** Called every 10 ticks. Each monster is announced once per 30 s (a hissing creeper again after 3 s). */
    public static void checkMonsters(ServerPlayer p) {
        FairyEntity f = get(p);
        int level = p.getData(FairyCompanion.FAIRY_DATA).level();
        if (f == null || !cubicdreams.fairycompanion.Config.MONSTER_WARNINGS.get() || !FairyLevels.has(level, FairyLevels.Ability.MONSTERS)) return;
        if (p.isCreative() || p.isSpectator() || p.level().getDifficulty() == net.minecraft.world.Difficulty.PEACEFUL) return;
        long now = p.serverLevel().getGameTime();
        Map<Integer, Long> warned = MONSTERS_WARNED.computeIfAbsent(p.getUUID(), k -> new HashMap<>());
        warned.values().removeIf(t -> now - t > 600);
        int r = cubicdreams.fairycompanion.Config.MONSTER_RADIUS.get();
        java.util.List<net.minecraft.world.entity.LivingEntity> after = new java.util.ArrayList<>();
        net.minecraft.world.entity.LivingEntity pick = null;
        boolean pickUrgent = false;
        double pickD = Double.MAX_VALUE;
        for (var m : p.level().getEntitiesOfClass(net.minecraft.world.entity.Mob.class, p.getBoundingBox().inflate(r), m -> m.isAlive() && isHostileTo(m, p))) {
            after.add(m);
            boolean urgent = m instanceof net.minecraft.world.entity.monster.Creeper c && c.getSwellDir() > 0 && c.distanceToSqr(p) < 6 * 6;
            if (!urgent && (warned.containsKey(m.getId()) || p.getLastHurtMob() == m || p.getLastHurtByMob() == m && p.tickCount - p.getLastHurtByMobTimestamp() < 100)) continue;
            if (urgent && warned.containsKey(m.getId()) && now - warned.get(m.getId()) < 60) continue;
            if (!urgent && !sneaky(p, m)) continue;
            double d = m.distanceToSqr(p) * (urgent ? 0.01 : 1);
            if (d < pickD) { pickD = d; pick = m; pickUrgent = urgent; }
        }
        if (pick == null) return;
        warned.put(pick.getId(), now);
        Component msg = pickUrgent ? Component.translatable("message.cubicdreams_fairy_companion.warn_creeper", pick.getName())
                : Component.translatable(behind(p, pick) ? "message.cubicdreams_fairy_companion.warn_monster_behind" : "message.cubicdreams_fairy_companion.warn_monster_hidden", pick.getName());
        f.warnMonster(p, pick, msg, pickUrgent);
        if (FairyLevels.has(level, FairyLevels.Ability.MONSTER_OUTLINES))
            cubicdreams.fairycompanion.net.HighlightPayload.sendEntities(p, 0xFF5544, 100, after.stream().map(net.minecraft.world.entity.Entity::getId).toList());
    }

    /** A monster that is targeting you, or an angry neutral mob (enderman, piglin, wolf ...) that is angry at you. */
    private static boolean isHostileTo(net.minecraft.world.entity.Mob m, ServerPlayer p) {
        if (m.getTarget() == p) return true;
        return m instanceof net.minecraft.world.entity.NeutralMob n && n.isAngryAt(p);
    }

    private static boolean behind(ServerPlayer p, net.minecraft.world.entity.Entity m) {
        Vec3 to = m.position().subtract(p.position()).multiply(1, 0, 1);
        Vec3 look = p.getLookAngle().multiply(1, 0, 1);
        return to.lengthSqr() > 1.0E-4 && look.lengthSqr() > 1.0E-4 && look.normalize().dot(to.normalize()) < 0.2;
    }

    /** Behind you, or somewhere you can't see it (round a corner, through a wall). */
    private static boolean sneaky(ServerPlayer p, net.minecraft.world.entity.Mob m) {
        return behind(p, m) || !p.hasLineOfSight(m);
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
                recoverIfRested(sp);
                ensure(sp);
                if (sp.tickCount % 20 == 0) checkWarnings(sp);
            }
            if (e.getEntity() instanceof ServerPlayer sp && sp.tickCount % 5 == 0) checkHazards(sp);
            if (e.getEntity() instanceof ServerPlayer sp && sp.tickCount % 10 == 3) checkMonsters(sp);
            if (e.getEntity() instanceof ServerPlayer sp && sp.tickCount % 10 == 6) FairySpells.check(sp);
        });
        bus.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> { if (e.getEntity() instanceof ServerPlayer sp) { remove(sp); WARNED.remove(sp.getUUID()); HAZARDS.remove(sp.getUUID()); MONSTERS_WARNED.remove(sp.getUUID()); FairySpells.forget(sp.getUUID()); } });
        bus.addListener((PlayerEvent.PlayerChangedDimensionEvent e) -> { if (e.getEntity() instanceof ServerPlayer sp) ensure(sp); });
        bus.addListener((PlayerEvent.PlayerRespawnEvent e) -> { if (e.getEntity() instanceof ServerPlayer sp) ensure(sp); });
        bus.addListener((ServerStoppingEvent e) -> {
            FAIRIES.values().forEach(FairyEntity::vanish);
            FAIRIES.clear();
        });
        bus.addListener((ServerStoppedEvent e) -> { FAIRIES.clear(); WARNED.clear(); HAZARDS.clear(); MONSTERS_WARNED.clear(); FairySpells.forgetAll(); });

        bus.addListener((LivingEntityUseItemEvent.Finish e) -> {
            if (e.getItem().has(DataComponents.FOOD)) react(e.getEntity(), FairyEntity.Reaction.EAT);
        });
        bus.addListener((PlayerXpEvent.LevelChange e) -> { if (e.getLevels() > 0) react(e.getEntity(), FairyEntity.Reaction.LEVEL_UP); });
        bus.addListener((AdvancementEvent.AdvancementEarnEvent e) -> {
            var display = e.getAdvancement().value().display();
            if (display.isPresent() && display.get().shouldAnnounceChat()) react(e.getEntity(), FairyEntity.Reaction.LEVEL_UP);
        });
        bus.addListener(net.neoforged.bus.api.EventPriority.LOWEST, (net.neoforged.neoforge.event.entity.living.LivingDeathEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer sp && FairySpells.tryRevive(sp, e.getSource())) e.setCanceled(true);
        });
        bus.addListener((LivingDamageEvent.Post e) -> { if (e.getNewDamage() > 0) react(e.getEntity(), FairyEntity.Reaction.HURT); });
    }
}
