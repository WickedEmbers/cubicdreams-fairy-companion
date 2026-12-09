package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.Config;
import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.Acting;
import cubicdreams.fairycompanion.data.FairyProfile;
import cubicdreams.fairycompanion.data.FairyProfile.Trait;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.Tags;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 0.38.0 (review topic 6): how a fairy learns. Only fairy XP earns tree points; full moons stay gifts, not levels.
 * <ul>
 *   <li><b>Time</b>: a little each minute she is out while you are active (not AFK). Not capped.</li>
 *   <li><b>Together</b> (shared cap per 10 minutes per fairy, {@code tree.togetherXpPer10Minutes}): her jobs, fights
 *       (a monster dies near you with her near), discoveries (first visit to a biome or structure with a fairy out) and
 *       your own work (placing lights, building, mining, picking things up, hitting monsters).</li>
 *   <li><b>Boss</b>: a lump for every fairy out when a boss dies near you, outside the cap.</li>
 * </ul>
 * Every gain is multiplied by happiness (x0.5 at 0, x1.5 at 100), doubled at night in the Overworld (dusk to dawn), and
 * +25% where her trait leans: Diligent jobs, Bold fights, Cheeky discoveries, Shy time spent close to you, Dreamy at night.
 * The cap counts the raw amount, so a happy fairy still learns faster at the cap.
 */
public final class FairyXp {
    private FairyXp() {}

    public enum Source { TIME, JOB, FIGHT, DISCOVERY, ACTIVITY, BOSS }

    public static final double LEAN = 1.25;
    /** Raw XP for things done together. */
    public static final int FIGHT_XP = 2, BIOME_XP = 5, STRUCTURE_XP = 10, BOSS_XP = 100;
    /** Player activity, in fractions of a raw XP point. */
    public static final double LIGHT = 1.0, BUILD = 0.25, MINE = 0.25, PICKUP = 0.1, HIT = 0.5;
    /** How close (blocks) she must be to share a fight or your work. */
    public static final int NEAR = 32;
    private static final String SEEN = FairyCompanion.MODID + "_seen";

    /** Together XP earned in the current 10-minute window, per fairy: [window start, raw xp]. */
    private static final Map<UUID, long[]> WINDOW = new HashMap<>();
    /** Fractions not yet paid out, per fairy. */
    private static final Map<UUID, Double> CARRY = new HashMap<>();
    /** Player activity fractions not yet paid out, per player. */
    private static final Map<UUID, Double> WORK = new HashMap<>();

    /** Whether the Overworld is between dusk and dawn and the player is in it. */
    public static boolean night(ServerPlayer p) {
        return p.level().dimension() == Level.OVERWORLD && p.serverLevel().isNight();
    }

    /** The multiplier for one fairy and source (happiness, night, trait lean). Public for the tests. */
    public static double multiplier(ServerPlayer p, FairyProfile f, Source s, boolean close) {
        double m = 0.5 + Math.max(0, Math.min(100, f.happiness())) / 100.0;
        boolean night = night(p);
        if (night) m *= 2;
        Trait t = f.traitEnum();
        boolean lean = switch (t) {
            case DILIGENT -> s == Source.JOB;
            case BOLD -> s == Source.FIGHT || s == Source.BOSS;
            case CHEEKY -> s == Source.DISCOVERY;
            case SHY -> s == Source.TIME && close;
            case DREAMY -> night;
        };
        return lean ? m * LEAN : m;
    }

    /** Gives fairy {@code id} raw XP from a source: caps the together sources, applies the multiplier, pays whole points. */
    public static void earn(ServerPlayer p, UUID id, Source s, double raw) { earn(p, id, s, raw, false); }

    public static void earn(ServerPlayer p, UUID id, Source s, double raw, boolean close) {
        if (raw <= 0) return;
        FairyProfile f = p.getData(FairyCompanion.FAIRY_DATA).profile(id);
        if (f == null) return;
        if (s != Source.TIME && s != Source.BOSS) {
            long now = p.server.overworld().getGameTime();
            long[] w = WINDOW.computeIfAbsent(id, k -> new long[]{now, 0});
            if (now - w[0] >= 12000) { w[0] = now; w[1] = 0; }
            double room = Config.TOGETHER_XP_CAP.get() * 100L - w[1];
            raw = Math.min(raw, room / 100.0);
            if (raw <= 0) return;
            w[1] += Math.round(raw * 100);
        }
        double total = CARRY.getOrDefault(id, 0.0) + raw * multiplier(p, f, s, close);
        int whole = (int) Math.floor(total);
        CARRY.put(id, total - whole);
        if (whole > 0) Acting.as(id, () -> FairyManager.addXp(p, whole));
    }

    /** Shares raw XP with every fairy out within {@link #NEAR} blocks of the player. */
    public static void share(ServerPlayer p, Source s, double raw) {
        for (UUID id : p.getData(FairyCompanion.FAIRY_DATA).outIds()) {
            FairyEntity e = FairyManager.entityOf(p, id);
            if (e != null && e.distanceToSqr(p) <= NEAR * NEAR) earn(p, id, s, raw);
        }
    }

    /** Player work: adds a fraction; whole points are shared with the fairies near. */
    public static void work(ServerPlayer p, double amount) {
        if (p.getData(FairyCompanion.FAIRY_DATA).outIds().isEmpty()) return;
        double w = WORK.getOrDefault(p.getUUID(), 0.0) + amount;
        int whole = (int) Math.floor(w);
        WORK.put(p.getUUID(), w - whole);
        if (whole > 0) share(p, Source.ACTIVITY, whole);
    }

    /** Every 5 seconds: the first visit to a biome or structure with a fairy out is a discovery. */
    public static void checkDiscoveries(ServerPlayer p) {
        if (p.getData(FairyCompanion.FAIRY_DATA).outIds().isEmpty()) return;
        ServerLevel level = p.serverLevel();
        var pos = p.blockPosition();
        level.getBiome(pos).unwrapKey().ifPresent(k -> { if (firstVisit(p, "b:" + k.location())) share(p, Source.DISCOVERY, BIOME_XP); });
        var reg = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        for (var st : level.structureManager().getAllStructuresAt(pos).keySet()) {
            if (!level.structureManager().getStructureAt(pos, st).isValid()) continue;
            var id = reg.getKey(st);
            if (id != null && firstVisit(p, "s:" + id)) share(p, Source.DISCOVERY, STRUCTURE_XP);
        }
    }

    /** Records a place as seen (kept through death); true the first time. */
    static boolean firstVisit(Player p, String key) {
        CompoundTag keep = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        ListTag list = keep.getList(SEEN, Tag.TAG_STRING);
        for (Tag t : list) if (t.getAsString().equals(key)) return false;
        list.add(StringTag.valueOf(key));
        keep.put(SEEN, list);
        p.getPersistentData().put(Player.PERSISTED_NBT_TAG, keep);
        return true;
    }

    /** Places this player has already seen (for the tests). */
    public static Set<String> seen(Player p) {
        Set<String> s = new HashSet<>();
        for (Tag t : p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getList(SEEN, Tag.TAG_STRING)) s.add(t.getAsString());
        return s;
    }

    /** A monster or boss died: fairies near a player near it learn from the fight. */
    static void died(LivingEntity dead) {
        if (!(dead.level() instanceof ServerLevel level)) return;
        boolean boss = dead.getType().is(Tags.EntityTypes.BOSSES);
        if (!boss && dead.getType().getCategory() != MobCategory.MONSTER) return;
        for (ServerPlayer p : level.players()) {
            if (p.distanceToSqr(dead) > NEAR * NEAR) continue;
            if (boss) {
                for (UUID id : p.getData(FairyCompanion.FAIRY_DATA).outIds()) earn(p, id, Source.BOSS, BOSS_XP);
            } else share(p, Source.FIGHT, FIGHT_XP);
        }
    }

    public static void forget(ServerPlayer p) {
        WORK.remove(p.getUUID());
        for (UUID id : p.getData(FairyCompanion.FAIRY_DATA).roster().stream().map(FairyProfile::id).toList()) { WINDOW.remove(id); CARRY.remove(id); }
    }

    public static void forgetAll() { WINDOW.clear(); CARRY.clear(); WORK.clear(); }

    public static void registerEvents(IEventBus bus) {
        bus.addListener(net.neoforged.bus.api.EventPriority.LOWEST, (net.neoforged.neoforge.event.entity.living.LivingDeathEvent e) -> {
            if (!e.isCanceled() && !(e.getEntity() instanceof Player)) died(e.getEntity());
        });
        bus.addListener(net.neoforged.bus.api.EventPriority.LOWEST, (net.neoforged.neoforge.event.level.BlockEvent.BreakEvent e) -> {
            if (!e.isCanceled() && e.getPlayer() instanceof ServerPlayer p && !FairyClaims.asking() && !FairyTraining.breaking()) work(p, MINE);
        });
        bus.addListener(net.neoforged.bus.api.EventPriority.LOWEST, (net.neoforged.neoforge.event.level.BlockEvent.EntityPlaceEvent e) -> {
            if (!e.isCanceled() && e.getEntity() instanceof ServerPlayer p)
                work(p, e.getPlacedBlock().getLightEmission(e.getLevel(), e.getPos()) > 0 ? LIGHT : BUILD);
        });
        bus.addListener((net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent.Post e) -> {
            if (e.getPlayer() instanceof ServerPlayer p) work(p, PICKUP);
        });
        bus.addListener((net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post e) -> {
            if (e.getSource().getEntity() instanceof ServerPlayer p && e.getEntity().getType().getCategory() == MobCategory.MONSTER) work(p, HIT);
        });
    }
}
