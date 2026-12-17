package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.Config;
import cubicdreams.fairycompanion.FairyCompanion;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 1.3.0: little things that just happen now and then (config {@code events.*}), at most one every 40 to 60 minutes per
 * player, never in a fight:
 * <ul>
 *   <li><b>tea party</b>: by day, near flowers, a ring of wild fairies has a tea party 12 to 24 blocks away. Sneak within 3
 *   blocks of them for 3 seconds to join: a cup of Fairy Tea, and your fairies cheer up. 3 minutes, then they fly off.</li>
 *   <li><b>firefly night</b>: at dusk in a forest, fireflies glow around you for 2 minutes; your fairies love it.</li>
 *   <li><b>lost baby</b>: a baby animal follows you, crying; its family is 30 to 40 blocks away (with a trail). Bring it
 *   within 6 blocks of them in 10 minutes: hearts all round and a Fairy Treat.</li>
 * </ul>
 * Everything an event puts in the world is tagged; the party fairies fly off at the end, the animals stay as ordinary
 * animals. Tagged ones left over from before a restart are taken away as they load (as with quests).
 */
public final class FairyEvents {
    private FairyEvents() {}

    public static final String TAG = "cubicdreams_fairy_companion_event";
    /** Lengths in ticks, and distances (tests change these). */
    public static int PARTY_TICKS = 3600, FIREFLY_TICKS = 2400, BABY_TICKS = 12000;
    public static int PARTY_MIN = 12, PARTY_MAX = 24, FAMILY_MIN = 30, FAMILY_MAX = 40;
    public static final int JOIN_SECONDS = 3, JOY = 10, FIREFLY_JOY = 5;
    public static final double JOIN_RANGE = 3, HOME_RANGE = 6;

    public static final class Event {
        public final String kind;
        public final long until;
        public final List<UUID> ents = new ArrayList<>();
        public Vec3 at;
        @Nullable BlockPos trail;
        /** Stress-test fix (1.3.1): the world the event is in; it ends (and is tidied up there) if you leave. */
        public net.minecraft.resources.ResourceKey<Level> dim = Level.OVERWORLD;
        int sneak;
        long nextRemind;
        boolean over;
        Event(String kind, Vec3 at, long until) { this.kind = kind; this.at = at; this.until = until; }
    }

    private static final Map<UUID, Event> EVENTS = new HashMap<>();
    private static final Map<UUID, Long> NEXT = new HashMap<>();

    @Nullable public static Event of(ServerPlayer p) { return EVENTS.get(p.getUUID()); }

    private static long gap(ServerPlayer p) {
        int lo = Config.EVENT_MIN_MINUTES.get(), hi = Math.max(lo, Config.EVENT_MAX_MINUTES.get());
        return (lo + p.getRandom().nextInt(hi - lo + 1)) * 1200L;
    }

    /** Once a second per player. */
    public static void tickSecond(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        long now = level.getGameTime();
        Event e = EVENTS.get(p.getUUID());
        if (e != null) {
            if (e.dim != level.dimension()) { end(p, false); return; }
            tick(p, e, level, now);
            return;
        }
        NEXT.putIfAbsent(p.getUUID(), now + gap(p) / 2);
        if (!Config.EVENTS.get() || p.tickCount % 1200 >= 20 || NEXT.get(p.getUUID()) > now) return; // checked once a minute
        if (!FairyQuests.gapOver(p)) return; // 1.3.1 (play test): a pause after the last quest or event
        if (p.isSpectator() || FairyQuests.of(p) != null || p.getLastHurtByMob() != null && p.tickCount - p.getLastHurtByMobTimestamp() < 600) return;
        List<Integer> order = new ArrayList<>(List.of(0, 1, 2));
        java.util.Collections.shuffle(order, new java.util.Random(p.getRandom().nextLong()));
        for (int k : order) if (k == 0 ? startParty(p) : k == 1 ? startFireflies(p) : startBaby(p)) return;
        // nothing fits here and now: try again next minute
    }

    private static void started(ServerPlayer p, Event e) {
        e.dim = p.level().dimension();
        EVENTS.put(p.getUUID(), e);
        NEXT.put(p.getUUID(), p.serverLevel().getGameTime() + gap(p));
    }

    private static boolean outside(ServerPlayer p) {
        return p.level().dimension() == Level.OVERWORLD && p.serverLevel().canSeeSky(p.blockPosition().above());
    }

    private static int count(ServerLevel level, BlockPos c, int r, int up, java.util.function.Predicate<net.minecraft.world.level.block.state.BlockState> what) {
        int n = 0;
        for (BlockPos q : BlockPos.betweenClosed(c.offset(-r, -up, -r), c.offset(r, up, r))) if (level.isLoaded(q) && what.test(level.getBlockState(q))) n++;
        return n;
    }

    private static void cheer(ServerPlayer p, int joy) {
        for (FairyEntity f : FairyManager.all(p)) {
            FairyManager.updateFairy(p, f.getProfileId(), q -> q.withHappiness(Math.min(100, q.happiness() + joy)));
            FairyFx.particles(p.serverLevel(), ParticleTypes.HEART, f.getX(), f.getY() + 0.4, f.getZ(), 2, 0.2, 0.2, 0.2, 0);
        }
    }

    // ------------------------------------------------------------------ tea party

    /** A fairy tea party near flowers, by day. Public for the tests. */
    public static boolean startParty(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        if (!level.isDay() || !outside(p) || !Config.WILD_FAIRIES.get()) return false; // 1.3.1: no wild fairies on this server, no party
        BlockPos at = null;
        for (int i = 0; i < 6 && at == null; i++) {
            BlockPos s = FairyQuests.spot(level, p.blockPosition(), PARTY_MIN, PARTY_MAX, FairyCompanion.WILD_FAIRY.get(), false);
            if (s != null && level.canSeeSky(s) && count(level, s, 6, 3, b -> b.is(BlockTags.FLOWERS)) >= 3) at = s;
        }
        return at != null && startPartyAt(p, at);
    }

    /** The party itself, at this spot (the tests call it directly). */
    public static boolean startPartyAt(ServerPlayer p, BlockPos at) {
        ServerLevel level = p.serverLevel();
        Event e = new Event("party", Vec3.atBottomCenterOf(at), level.getGameTime() + PARTY_TICKS);
        for (int i = 0; i < 4; i++) {
            WildFairyEntity w = FairyCompanion.WILD_FAIRY.get().create(level);
            if (w == null) continue;
            double a = i * Math.PI / 2;
            w.moveTo(e.at.x + Math.cos(a) * 1.5, e.at.y + 0.8, e.at.z + Math.sin(a) * 1.5, 0, 0);
            w.finalizeSpawn(level, level.getCurrentDifficultyAt(at), MobSpawnType.EVENT, null);
            w.setColor(WildFairyEntity.PALETTE[level.random.nextInt(WildFairyEntity.PALETTE.length)]);
            w.addTag(TAG);
            level.addFreshEntity(w);
            e.ents.add(w.getUUID());
        }
        if (e.ents.isEmpty()) return false;
        started(p, e);
        p.displayClientMessage(FairyVoice.msg(FairyManager.get(p), "message.cubicdreams_fairy_companion.event_party", FairyTrails.where(p, e.at)), false);
        FairyTrails.toBlock(p, at, 0xFFD1E8, PARTY_TICKS);
        e.trail = at;
        return true;
    }

    private static void tickParty(ServerPlayer p, Event e, ServerLevel level, long now) {
        List<WildFairyEntity> ws = new ArrayList<>();
        for (UUID id : e.ents) if (level.getEntity(id) instanceof WildFairyEntity w && w.isAlive()) ws.add(w);
        if (ws.isEmpty()) { end(p, false); return; }
        double spin = (now % 200) / 200.0 * Math.PI * 2;
        for (int i = 0; i < ws.size(); i++) {
            double a = spin + i * Math.PI * 2 / ws.size();
            ws.get(i).dartTo(e.at.add(Math.cos(a) * 1.5, 0.8 + 0.3 * Math.sin(now * 0.2 + i), Math.sin(a) * 1.5));
        }
        FairyFx.particles(level, ParticleTypes.WAX_ON, e.at.x, e.at.y + 0.6, e.at.z, 2, 0.4, 0.2, 0.4, 0.02);
        if (now % 3 == 0) level.playSound(null, BlockPos.containing(e.at), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.NEUTRAL, 0.4F, 1.6F + level.random.nextFloat() * 0.3F);
        if (p.position().distanceToSqr(e.at) < JOIN_RANGE * JOIN_RANGE && p.isShiftKeyDown()) {
            if (++e.sneak >= JOIN_SECONDS) {
                ItemStack tea = new ItemStack(FairyCompanion.FAIRY_TEA.get());
                if (!p.getInventory().add(tea)) p.drop(tea, false);
                cheer(p, JOY);
                FairyFx.particles(level, ParticleTypes.HEART, e.at.x, e.at.y + 1.2, e.at.z, 6, 0.6, 0.3, 0.6, 0);
                level.playSound(null, BlockPos.containing(e.at), FairyCompanion.SOUND_HAPPY.get(), SoundSource.NEUTRAL, 1.0F, 1.4F);
                p.displayClientMessage(FairyVoice.msg("message.cubicdreams_fairy_companion.event_party_joined"), false);
                end(p, true);
                return;
            }
        } else e.sneak = 0;
        if (now > e.until) { p.displayClientMessage(FairyVoice.msg("message.cubicdreams_fairy_companion.event_party_over"), true); end(p, false); }
    }

    // ------------------------------------------------------------------ firefly night

    /** Fireflies at dusk in a forest. Public for the tests (which pass {@code anyTime}). */
    public static boolean startFireflies(ServerPlayer p) { return startFireflies(p, false); }
    public static boolean startFireflies(ServerPlayer p, boolean anyTime) {
        ServerLevel level = p.serverLevel();
        long tod = level.getDayTime() % 24000;
        if (!anyTime && (tod < 12000 || tod > 13800)) return false; // dusk
        if (p.level().dimension() != Level.OVERWORLD) return false;
        boolean forest = level.getBiome(p.blockPosition()).is(BiomeTags.IS_FOREST) || count(level, p.blockPosition(), 6, 4, b -> b.is(BlockTags.LEAVES)) >= 24;
        if (!forest) return false;
        started(p, new Event("fireflies", p.position(), level.getGameTime() + FIREFLY_TICKS));
        p.displayClientMessage(FairyVoice.msg(FairyManager.get(p), "message.cubicdreams_fairy_companion.event_fireflies"), false);
        cheer(p, FIREFLY_JOY);
        return true;
    }

    private static final DustParticleOptions GLOW = new DustParticleOptions(new Vector3f(0.85F, 1.0F, 0.35F), 0.7F);

    private static void tickFireflies(ServerPlayer p, Event e, ServerLevel level, long now) {
        var r = level.random;
        for (int i = 0; i < 10; i++) {
            double x = p.getX() + (r.nextDouble() - 0.5) * 16, y = p.getY() + 0.3 + r.nextDouble() * 3, z = p.getZ() + (r.nextDouble() - 0.5) * 16;
            FairyFx.particles(level, i % 3 == 0 ? ParticleTypes.GLOW : GLOW, x, y, z, 1, 0.05, 0.05, 0.05, 0.005);
        }
        for (FairyEntity f : FairyManager.all(p)) if (r.nextInt(4) == 0) // they chase the fireflies
            FairyFx.particles(level, GLOW, f.getX() + r.nextGaussian() * 0.4, f.getY() + 0.3, f.getZ() + r.nextGaussian() * 0.4, 1, 0, 0, 0, 0);
        if (now > e.until) { p.displayClientMessage(FairyVoice.msg(FairyManager.get(p), "message.cubicdreams_fairy_companion.event_fireflies_over"), false); end(p, true); }
    }

    // ------------------------------------------------------------------ lost baby animal

    private static final List<EntityType<? extends Animal>> BABIES = List.of(EntityType.COW, EntityType.SHEEP, EntityType.PIG, EntityType.CHICKEN);

    /** A lost baby animal follows you; its family is a walk away. Public for the tests. */
    public static boolean startBaby(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        if (!outside(p)) return false;
        EntityType<? extends Animal> type = BABIES.get(level.random.nextInt(BABIES.size()));
        BlockPos b = FairyQuests.spot(level, p.blockPosition(), 3, 6, type, false);
        if (b == null) return false;
        BlockPos fam = FairyQuests.spot(level, b, FAMILY_MIN, FAMILY_MAX, type, false);
        return fam != null && startBabyAt(p, type, b, fam);
    }

    /** The lost baby at {@code b}, its family at {@code fam} (the tests call it directly). */
    public static boolean startBabyAt(ServerPlayer p, EntityType<? extends Animal> type, BlockPos b, BlockPos fam) {
        ServerLevel level = p.serverLevel();
        Animal baby = type.create(level);
        if (baby == null) return false;
        Event e = new Event("baby", Vec3.atBottomCenterOf(fam), level.getGameTime() + BABY_TICKS);
        baby.moveTo(b.getX() + 0.5, b.getY(), b.getZ() + 0.5, level.random.nextFloat() * 360, 0);
        baby.finalizeSpawn(level, level.getCurrentDifficultyAt(b), MobSpawnType.EVENT, null);
        baby.setAge(-24000);
        baby.setPersistenceRequired();
        baby.addTag(TAG);
        level.addFreshEntity(baby);
        e.ents.add(baby.getUUID());
        for (int i = 0; i < 2; i++) {
            Animal a = type.create(level);
            if (a == null) continue;
            a.moveTo(fam.getX() + 0.5 + i, fam.getY(), fam.getZ() + 0.5, level.random.nextFloat() * 360, 0);
            a.finalizeSpawn(level, level.getCurrentDifficultyAt(fam), MobSpawnType.EVENT, null);
            a.setAge(0);
            a.setPersistenceRequired();
            a.addTag(TAG);
            level.addFreshEntity(a);
            e.ents.add(a.getUUID());
        }
        started(p, e);
        p.displayClientMessage(FairyVoice.msg(FairyManager.get(p), "message.cubicdreams_fairy_companion.event_baby", type.getDescription(), FairyTrails.where(p, e.at)), false);
        FairyTrails.toBlock(p, fam, 0xFFE38A, BABY_TICKS);
        e.trail = fam;
        e.nextRemind = level.getGameTime() + 2400;
        return true;
    }

    private static void tickBaby(ServerPlayer p, Event e, ServerLevel level, long now) {
        if (!(level.getEntity(e.ents.get(0)) instanceof Animal baby) || !baby.isAlive()) { end(p, false); return; }
        Animal parent = null;
        for (int i = 1; i < e.ents.size(); i++) if (level.getEntity(e.ents.get(i)) instanceof Animal a && a.isAlive()) { parent = a; break; }
        if (parent == null) { end(p, false); return; }
        e.at = parent.position();
        if (baby.distanceToSqr(parent) < HOME_RANGE * HOME_RANGE) {
            FairyFx.particles(level, ParticleTypes.HEART, baby.getX(), baby.getY() + 0.8, baby.getZ(), 5, 0.4, 0.3, 0.4, 0);
            FairyFx.particles(level, ParticleTypes.HEART, parent.getX(), parent.getY() + 1.2, parent.getZ(), 3, 0.4, 0.3, 0.4, 0);
            baby.getNavigation().moveTo(parent, 1.1);
            ItemStack gift = new ItemStack(FairyCompanion.FAIRY_TREAT.get());
            if (!p.getInventory().add(gift)) p.drop(gift, false);
            cheer(p, JOY);
            p.displayClientMessage(FairyVoice.msg(FairyManager.get(p), "message.cubicdreams_fairy_companion.event_baby_home", baby.getType().getDescription()), false);
            level.playSound(null, baby.blockPosition(), FairyCompanion.SOUND_HAPPY.get(), SoundSource.NEUTRAL, 1.0F, 1.3F);
            end(p, true);
            return;
        }
        double d2 = baby.distanceToSqr(p);
        if (d2 > 3 * 3 && d2 < 24 * 24) baby.getNavigation().moveTo(p, 1.25); // it follows you
        if (now % 4 == 0) baby.playAmbientSound();
        if (e.nextRemind < now && now < e.until) {
            e.nextRemind = now + 2400;
            p.displayClientMessage(FairyVoice.msg(FairyManager.get(p), "message.cubicdreams_fairy_companion.event_baby_remind", baby.getType().getDescription(), FairyTrails.where(p, e.at)), true);
        }
        if (now > e.until) {
            p.displayClientMessage(FairyVoice.msg(FairyManager.get(p), "message.cubicdreams_fairy_companion.event_baby_late", baby.getType().getDescription()), false);
            baby.moveTo(parent.getX(), parent.getY(), parent.getZ()); // it found its own way
            end(p, false);
        }
    }

    // ------------------------------------------------------------------ every second while one is on, and the end

    private static void tick(ServerPlayer p, Event e, ServerLevel level, long now) {
        switch (e.kind) {
            case "party" -> tickParty(p, e, level, now);
            case "fireflies" -> tickFireflies(p, e, level, now);
            default -> tickBaby(p, e, level, now);
        }
    }

    /** Ends the event: the party flies off, the animals become ordinary animals (they stay). */
    public static void end(ServerPlayer p, boolean done) {
        Event e = EVENTS.remove(p.getUUID());
        if (e == null) return;
        FairyQuests.markEnded(p);
        ServerLevel level = p.server.getLevel(e.dim);
        if (level == null) return;
        if (e.trail != null) FairyTrails.stop(p, e.trail);
        for (UUID id : e.ents) {
            Entity x = level.getEntity(id);
            if (x == null) continue;
            x.removeTag(TAG);
            if (x instanceof WildFairyEntity w) w.swarmScatter();
        }
    }

    public static void forget(ServerPlayer p) { // logging out: the party fairies go, the animals stay
        Event e = EVENTS.remove(p.getUUID());
        NEXT.remove(p.getUUID());
        if (e == null) return;
        ServerLevel el = p.server.getLevel(e.dim);
        for (UUID id : e.ents) {
            Entity x = el == null ? null : el.getEntity(id);
            if (x instanceof WildFairyEntity) x.discard();
            else if (x != null) x.removeTag(TAG);
        }
    }

    public static void forgetAll() { EVENTS.clear(); NEXT.clear(); }

    /** Tests: start the next check now. */
    public static void dueNow(ServerPlayer p) { NEXT.put(p.getUUID(), 0L); }

    /** Orphans from before a restart: taken away as they load. */
    public static void registerEvents(IEventBus bus) {
        bus.addListener((EntityJoinLevelEvent ev) -> {
            if (ev.getLevel().isClientSide() || !ev.getEntity().getTags().contains(TAG) || !ev.loadedFromDisk()) return;
            UUID id = ev.getEntity().getUUID();
            for (Event e : EVENTS.values()) if (e.ents.contains(id)) return;
            ev.setCanceled(true);
        });
    }
}
