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
        });
        bus.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> { if (e.getEntity() instanceof ServerPlayer sp) { remove(sp); WARNED.remove(sp.getUUID()); } });
        bus.addListener((PlayerEvent.PlayerChangedDimensionEvent e) -> { if (e.getEntity() instanceof ServerPlayer sp) ensure(sp); });
        bus.addListener((PlayerEvent.PlayerRespawnEvent e) -> { if (e.getEntity() instanceof ServerPlayer sp) ensure(sp); });
        bus.addListener((ServerStoppingEvent e) -> {
            FAIRIES.values().forEach(FairyEntity::vanish);
            FAIRIES.clear();
        });
        bus.addListener((ServerStoppedEvent e) -> { FAIRIES.clear(); WARNED.clear(); });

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
