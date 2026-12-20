package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.FairyProfile;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Memories (0.29.0, V5): each fairy remembers where you met, how many days you've been together, the last boss you beat
 * together and how you last died, and brings one up in chatter now and then. Kept in her profile's extra settings:
 * {@code met_biome} (biome translation key), {@code met_time} (overworld game time), {@code boss_beaten} (entity id),
 * {@code last_death} ("mob:&lt;entity id&gt;", "fall", "fire", "drown" or "other"). A fairy from before 0.29.0 starts
 * counting days from the first time she chatters, and doesn't know where you met.
 */
public final class FairyMemories {
    private FairyMemories() {}

    public static final String MET_BIOME = "met_biome", MET_TIME = "met_time", BOSS = "boss_beaten", DEATH = "last_death";

    /** A memory: its chatter pool and the subject for %7$s. */
    public record Memory(String pool, Component subject) {}

    /** Where and when you met: called when she's befriended. */
    public static void befriended(ServerPlayer p, java.util.UUID id) {
        String biome = p.serverLevel().getBiome(p.blockPosition()).unwrapKey()
                .map(k -> "biome." + k.location().getNamespace() + "." + k.location().getPath()).orElse("");
        long now = p.server.overworld().getGameTime();
        FairyManager.updateFairy(p, id, q -> q.withExtra(MET_TIME, Long.toString(now)).withExtra(MET_BIOME, biome)
                .withExtra("first_place", Adventures.address(p)).withExtra(FairyBond.MET_DATE, FairyBond.TODAY.get().toString()));
        if (biome.isEmpty()) FairyDiary.add(p, id, "met_plain"); else FairyDiary.add(p, id, "met", "#" + biome); // 0.30.0 (B3)
    }

    /** An older fairy starts counting days now. */
    public static void ensureCounting(ServerPlayer p, FairyProfile q) {
        if (q.extra(MET_TIME).isEmpty()) {
            long now = p.server.overworld().getGameTime();
            FairyManager.updateFairy(p, q.id(), x -> x.withExtra(MET_TIME, Long.toString(now)));
        }
    }

    public static long days(ServerPlayer p, FairyProfile q) {
        try {
            long met = Long.parseLong(q.extra(MET_TIME));
            return Math.max(0, (p.server.overworld().getGameTime() - met) / 24000L);
        } catch (NumberFormatException e) { return -1; }
    }

    /** Every memory she has, in a fixed order. */
    public static List<Memory> all(ServerPlayer p, FairyProfile q) {
        List<Memory> l = new ArrayList<>();
        l.addAll(FairyHeart.memories(q));
        if (!q.extra(MET_BIOME).isEmpty()) l.add(new Memory("memory_met", Component.translatable(q.extra(MET_BIOME))));
        long d = days(p, q);
        if (d >= 1) l.add(new Memory("memory_days", Component.literal(Long.toString(d))));
        Component boss = typeName(q.extra(BOSS));
        if (boss != null) l.add(new Memory("memory_boss", boss));
        String death = q.extra(DEATH);
        if (death.startsWith("mob:")) {
            Component mob = typeName(death.substring(4));
            l.add(mob != null ? new Memory("memory_death_mob", mob) : new Memory("memory_death", Component.empty()));
        } else if (!death.isEmpty()) l.add(new Memory(death.equals("other") ? "memory_death" : "memory_death_" + death, Component.empty()));
        return l;
    }

    @Nullable
    public static Memory pick(ServerPlayer p, FairyProfile q) {
        List<Memory> l = all(p, q);
        return l.isEmpty() ? null : l.get(p.getRandom().nextInt(l.size()));
    }

    @Nullable
    private static Component typeName(String id) {
        ResourceLocation rl = id.isEmpty() ? null : ResourceLocation.tryParse(id);
        if (rl == null || !BuiltInRegistries.ENTITY_TYPE.containsKey(rl)) return null;
        return BuiltInRegistries.ENTITY_TYPE.get(rl).getDescription();
    }

    /** How a death is remembered. */
    public static String cause(DamageSource s, Player victim) {
        if (s.getEntity() instanceof LivingEntity killer && !(killer instanceof Player) && killer != victim)
            return "mob:" + BuiltInRegistries.ENTITY_TYPE.getKey(killer.getType());
        if (s.is(DamageTypeTags.IS_FALL)) return "fall";
        if (s.is(DamageTypeTags.IS_FIRE) || s.is(DamageTypes.LAVA) || s.is(DamageTypes.HOT_FLOOR)) return "fire";
        if (s.is(DamageTypeTags.IS_DROWNING)) return "drown";
        return "other";
    }

    /** A boss died: every fairy out with a player near remembers it. */
    public static void bossDied(LivingEntity boss) {
        if (!(boss.level() instanceof net.minecraft.server.level.ServerLevel sl)) return;
        String id = BuiltInRegistries.ENTITY_TYPE.getKey(boss.getType()).toString();
        for (ServerPlayer p : sl.players()) {
            if (p.distanceToSqr(boss) > 64 * 64) continue;
            for (FairyEntity f : FairyManager.all(p)) {
                FairyManager.updateFairy(p, f.getProfileId(), q -> q.withExtra(BOSS, id).withExtra("boss_place", Adventures.address(p)));
                FairyDiary.add(p, f.getProfileId(), "boss", "#" + boss.getType().getDescriptionId());
            }
        }
    }

    public static void playerDied(ServerPlayer p, DamageSource s) {
        String c = cause(s, p);
        for (FairyProfile q : p.getData(FairyCompanion.FAIRY_DATA).roster()) FairyManager.updateFairy(p, q.id(), x -> x.withExtra(DEATH, c));
        for (FairyEntity f : FairyManager.all(p)) { // 0.30.0 (B3): the fairies who saw it write it down
            if (c.startsWith("mob:")) {
                Component mob = typeName(c.substring(4));
                if (mob != null && mob.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t) { FairyDiary.add(p, f.getProfileId(), "death_mob", "#" + t.getKey()); continue; }
            }
            FairyDiary.add(p, f.getProfileId(), "death");
        }
    }

    public static void registerEvents(IEventBus bus) {
        bus.addListener(net.neoforged.bus.api.EventPriority.LOWEST, (LivingDeathEvent e) -> {
            if (e.isCanceled()) return;
            if (e.getEntity() instanceof ServerPlayer sp) playerDied(sp, e.getSource());
            else if (e.getEntity().getType().is(Tags.EntityTypes.BOSSES)) bossDied(e.getEntity());
        });
    }
}
