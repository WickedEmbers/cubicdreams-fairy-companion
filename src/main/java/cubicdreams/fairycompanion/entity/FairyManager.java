package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.FairyData;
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

    private static void react(Object entity, FairyEntity.Reaction r) {
        if (entity instanceof ServerPlayer sp) {
            FairyEntity f = get(sp);
            if (f != null) f.react(r);
        }
    }

    public static void registerEvents(IEventBus bus) {
        bus.addListener((PlayerTickEvent.Post e) -> {
            if (e.getEntity() instanceof ServerPlayer sp && sp.tickCount % 10 == 0) ensure(sp);
        });
        bus.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> { if (e.getEntity() instanceof ServerPlayer sp) remove(sp); });
        bus.addListener((PlayerEvent.PlayerChangedDimensionEvent e) -> { if (e.getEntity() instanceof ServerPlayer sp) ensure(sp); });
        bus.addListener((PlayerEvent.PlayerRespawnEvent e) -> { if (e.getEntity() instanceof ServerPlayer sp) ensure(sp); });
        bus.addListener((ServerStoppingEvent e) -> {
            FAIRIES.values().forEach(FairyEntity::vanish);
            FAIRIES.clear();
        });
        bus.addListener((ServerStoppedEvent e) -> FAIRIES.clear());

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
