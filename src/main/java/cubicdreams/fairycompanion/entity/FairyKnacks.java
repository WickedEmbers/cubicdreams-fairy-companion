package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.FairyProfile;
import cubicdreams.fairycompanion.data.FairyProfile.Trait;
import cubicdreams.fairycompanion.data.FairyTree;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 0.38.0 (review): knacks. Every new fairy can do one small thing from her trait before she has any points, at 50%
 * reliability. Once she learns the real ability it stands for, the knack goes quiet (the ability does it better):
 * <ul>
 *   <li>Diligent: picks up an item lying within 3 blocks of you and drops it at your feet (until Fetch, Companion 1).</li>
 *   <li>Shy: whispers when a monster sneaks up behind you (until monster warnings, Combat 1).</li>
 *   <li>Bold: pokes a monster that is after you (until Pester, Combat 1).</li>
 *   <li>Dreamy: a 3% heal at night when you're hurt, every 90 seconds (until Dewdrop, Healing 1).</li>
 *   <li>Cheeky: squeals at the edge of a dangerous drop (until drop warnings, Hazards 1).</li>
 * </ul>
 */
public final class FairyKnacks {
    private FairyKnacks() {}

    public static final double RELIABILITY = 0.5;
    public static final int PICKUP_RANGE = 3;
    public static final float DREAMY_HEAL = 0.03F;
    /** Seconds between tries, per knack. */
    static final int ITEM_SECONDS = 5, POKE_SECONDS = 10, HEAL_SECONDS = 90, SQUEAL_SECONDS = 30;

    /** Per fairy: when each knack may try again (game time). */
    private static final Map<UUID, Long> NEXT = new HashMap<>();
    /** Per fairy: monsters she already whispered about. */
    private static final Map<UUID, Set<Integer>> WHISPERED = new HashMap<>();

    /** The ability that replaces this trait's knack. */
    public static FairyTree.Ability realAbility(Trait t) {
        return switch (t) {
            case DILIGENT -> FairyTree.Ability.FETCH;
            case SHY, BOLD -> FairyTree.Ability.PESTER;
            case DREAMY -> FairyTree.Ability.DEWDROP;
            case CHEEKY -> FairyTree.Ability.HAZARDS;
        };
    }

    /** Whether this fairy's knack is still active (she hasn't learned the real ability yet). */
    public static boolean active(FairyProfile q) { return !q.knows(realAbility(q.traitEnum())); }

    /** Once a second for each fairy out. */
    public static void tickSecond(ServerPlayer p, FairyEntity f, FairyProfile q) {
        if (!active(q) || f.isStopped() || p.isSpectator() || p.isCreative()) return;
        long now = p.serverLevel().getGameTime();
        UUID id = q.id();
        if (now < NEXT.getOrDefault(id, 0L)) return;
        switch (q.traitEnum()) {
            case DILIGENT -> tidyItem(p, f, id, now);
            case SHY -> whisper(p, f, id);
            case BOLD -> poke(p, f, id, now);
            case DREAMY -> dew(p, f, id, now);
            case CHEEKY -> squeal(p, f, id, now);
        }
    }

    private static boolean roll(ServerPlayer p) { return p.getRandom().nextDouble() < RELIABILITY; }

    private static void tidyItem(ServerPlayer p, FairyEntity f, UUID id, long now) {
        var ignore = p.getData(FairyCompanion.FAIRY_DATA).ignore();
        var items = p.level().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(PICKUP_RANGE),
                it -> it.isAlive() && !it.hasPickUpDelay() && it.distanceToSqr(p) > 1.5 * 1.5
                        && !ignore.contains(BuiltInRegistries.ITEM.getKey(it.getItem().getItem()).toString()));
        if (items.isEmpty()) return;
        NEXT.put(id, now + ITEM_SECONDS * 20L);
        if (!roll(p)) return;
        ItemEntity it = items.get(0);
        FairyFx.particles(p.serverLevel(), ParticleTypes.END_ROD, it.getX(), it.getY() + 0.3, it.getZ(), 5, 0.2, 0.2, 0.2, 0.01);
        it.setPos(p.getX(), p.getY() + 0.2, p.getZ());
        it.setDeltaMovement(0, 0, 0);
        f.playSound(FairyCompanion.SOUND_GIGGLE.get(), 0.4F, 1.6F);
    }

    private static void whisper(ServerPlayer p, FairyEntity f, UUID id) {
        if (p.level().getDifficulty() == net.minecraft.world.Difficulty.PEACEFUL) return;
        Set<Integer> told = WHISPERED.computeIfAbsent(id, k -> new HashSet<>());
        for (Mob m : p.level().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(10), m -> m.isAlive() && FairyManager.isHostileTo(m, p))) {
            if (!told.add(m.getId())) continue;
            if (!FairyManager.sneaky(p, m) || !roll(p)) continue;
            p.displayClientMessage(FairyVoice.msg("message.cubicdreams_fairy_companion.knack_whisper", f.getDisplayName(), m.getDisplayName()), true);
            f.playSound(FairyCompanion.SOUND_ALERT.get(), 0.4F, 1.8F);
            return;
        }
        if (told.size() > 64) told.clear();
    }

    private static void poke(ServerPlayer p, FairyEntity f, UUID id, long now) {
        Mob m = null;
        for (Mob x : p.level().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(6), x -> x.isAlive() && x.getTarget() == p)) { m = x; break; }
        if (m == null) return;
        NEXT.put(id, now + POKE_SECONDS * 20L);
        if (!roll(p)) return;
        f.castOn(m, FairyEntity.Spell.POKE);
        double dx = m.getX() - p.getX(), dz = m.getZ() - p.getZ(), len = Math.max(0.1, Math.sqrt(dx * dx + dz * dz));
        m.knockback(0.4, -dx / len, -dz / len);
        p.displayClientMessage(FairyVoice.msg("message.cubicdreams_fairy_companion.knack_poke", f.getDisplayName(), m.getDisplayName()), true);
    }

    private static void dew(ServerPlayer p, FairyEntity f, UUID id, long now) {
        if (p.level().dimension() != Level.OVERWORLD || !p.serverLevel().isNight() || p.getHealth() >= p.getMaxHealth() * 0.9F) return;
        NEXT.put(id, now + HEAL_SECONDS * 20L);
        if (!roll(p)) return;
        p.heal(p.getMaxHealth() * DREAMY_HEAL);
        f.castOn(p, FairyEntity.Spell.HEAL);
        p.displayClientMessage(FairyVoice.msg("message.cubicdreams_fairy_companion.knack_dew", f.getDisplayName()), true);
    }

    private static void squeal(ServerPlayer p, FairyEntity f, UUID id, long now) {
        if (!p.onGround() || p.isShiftKeyDown() || !FairyManager.dropNear(p)) return;
        NEXT.put(id, now + SQUEAL_SECONDS * 20L);
        if (!roll(p)) return;
        f.playSound(FairyCompanion.SOUND_ALERT.get(), 0.8F, 2.0F);
        p.displayClientMessage(FairyVoice.msg("message.cubicdreams_fairy_companion.knack_squeal", f.getDisplayName()), true);
    }

    public static void forget(UUID fairy) { NEXT.remove(fairy); WHISPERED.remove(fairy); }
    public static void forgetAll() { NEXT.clear(); WHISPERED.clear(); }
}
