package cubicdreams.fairycompanion.block;

import cubicdreams.fairycompanion.Config;
import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.FairyProfile;
import cubicdreams.fairycompanion.entity.FairyEntity;
import cubicdreams.fairycompanion.entity.FairyManager;
import cubicdreams.fairycompanion.entity.WildFairyEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.Tags;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A heart stone does all of a fairy circle's work, checked a few times a second while its area is loaded:
 * <ul>
 *   <li>Wild fairies move in, up to {@link #maxNatural()} at a natural circle and {@link #MAX_BUILT} at a built one: a natural
 *       circle already has a small crowd the first time a player comes near, new ones appear now and then, and free wild
 *       fairies within 32 blocks drift over and settle.</li>
 *   <li><b>Sanctuary</b>, growing with the residents (radius 4 + 1 per fairy, at most 10): a line in the action bar as you
 *       step in and out, faint sparkles along its edge while you're inside (only you see them); monsters near a player inside are pushed
 *       out (creepers lured off first), arrows from monsters are swatted, and no monster spawns inside.</li>
 *   <li>Your fairies refill sparkle and happiness faster while you rest inside (not while they work).</li>
 *   <li>Breaking a block next to the stone makes the circle angry for 5 minutes: no sanctuary, no wishes, more zaps and
 *       pushes, and your own fairies are upset. Breaking a <b>natural</b> stone (0.28.0) crumbles it to amethyst and
 *       glowstone dust and turns the fairies on you ({@link cubicdreams.fairycompanion.entity.FairyShun}). Built stones (crafted) can be
 *       picked up and moved freely.</li>
 * </ul>
 */
public class HeartStoneBlockEntity extends BlockEntity {
    /** How far free wild fairies are drawn in from (tests use a small range, so circles don't take other tests' fairies). */
    public static int DRAW_RANGE = 32;
    public static final int MAX_BUILT = 6, MAX_RADIUS = 24, ANGER_TICKS = 6000;
    private static final Map<ResourceKey<Level>, Set<BlockPos>> ACTIVE = new HashMap<>();
    private static final Map<BlockPos, Long> ANGRY = new HashMap<>();
    /** Players inside each sanctuary at the last check, for the step-in and step-out lines. */
    private final Set<java.util.UUID> inside = new HashSet<>();

    private boolean natural, seeded;
    private long nextSpawn;
    private int residents;

    public HeartStoneBlockEntity(BlockPos pos, BlockState state) { super(FairyBlocks.HEART_STONE_BE.get(), pos, state); }

    public void setNatural(boolean v) { natural = v; setChanged(); }
    public int residents() { return residents; }
    /** 0.35.0: a natural circle holds up to {@code wild.circleFairies} (16; was 10). */
    public static int maxNatural() { return Config.CIRCLE_FAIRIES.get(); }
    public int maxResidents() { return natural ? maxNatural() : MAX_BUILT; }
    /**
     * 0.38.0 (review): the sanctuary is 1 block per resident (1 fairy, 1 block; 24 fairies, 24 blocks); a built circle tops
     * out at {@link #MAX_BUILT}. Standing no longer adds radius: a circle that likes you fills up faster, so it grows by itself.
 */
    public double radius() { return residents == 0 ? 0 : Math.min(natural ? MAX_RADIUS : MAX_BUILT, residents); }
    public double radiusFor(Player p) { return radius(); }
    /** The largest sanctuary anyone has here (no monster spawns inside it). */
    public double reach() { return radius(); }
    public boolean isNatural() { return natural; }
    public boolean angry() { return level != null && ANGRY.getOrDefault(worldPosition, 0L) > level.getGameTime(); }
    /** 0.38.0: angry (cold: no sanctuary, no wishes) until this game time, unless already angry for longer. */
    public void anger(long until) { ANGRY.merge(worldPosition.immutable(), until, Math::max); }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider r) {
        super.saveAdditional(tag, r);
        tag.putBoolean("Natural", natural);
        tag.putBoolean("Seeded", seeded);
        var list = new net.minecraft.nbt.ListTag();
        for (var e : standing.entrySet()) {
            CompoundTag t = new CompoundTag();
            t.putUUID("Id", e.getKey());
            t.putInt("S", e.getValue());
            t.putLong("Day", gainDay.getOrDefault(e.getKey(), 0L));
            t.putInt("Gained", gained.getOrDefault(e.getKey(), 0));
            t.putLong("Gift", giftDay.getOrDefault(e.getKey(), -1L));
            list.add(t);
        }
        tag.put("Standing", list);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider r) {
        super.loadAdditional(tag, r);
        natural = tag.getBoolean("Natural");
        seeded = tag.getBoolean("Seeded");
        standing.clear(); gainDay.clear(); gained.clear(); giftDay.clear();
        for (var e : tag.getList("Standing", net.minecraft.nbt.Tag.TAG_COMPOUND)) {
            CompoundTag t = (CompoundTag) e;
            java.util.UUID id = t.getUUID("Id");
            standing.put(id, t.getInt("S"));
            gainDay.put(id, t.getLong("Day"));
            gained.put(id, t.getInt("Gained"));
            giftDay.put(id, t.getLong("Gift"));
        }
        bestLevel = standing.values().stream().mapToInt(HeartStoneBlockEntity::level).max().orElse(0);
    }

    // ------------------------------------------------------------------ 0.31.0 (W3): standing with this circle, per player

    /** Standing 0 to 100: Stranger, Welcome from 20, Friend from 50, Beloved from 80. */
    public static final int[] LEVELS = {20, 50, 80};
    public static final String[] LEVEL_KEYS = {"stranger", "welcome", "friend", "beloved"};
    /** Gains per day per player (kills and flowers and treats; helping a fairy and losses don't count toward it). */
    public static final int DAILY_CAP = 15, KILL = 2, FLOWER = 1, TREAT = 5, HELP_STANDING = 10, BREAK = -15;
    private final Map<java.util.UUID, Integer> standing = new HashMap<>(), gained = new HashMap<>();
    private final Map<java.util.UUID, Long> gainDay = new HashMap<>(), giftDay = new HashMap<>();
    private int bestLevel;

    public static int level(int s) { int l = 0; for (int t : LEVELS) if (s >= t) l++; return l; }
    public int standing(Player p) { return Config.CIRCLE_STANDING.get() ? standing.getOrDefault(p.getUUID(), 0) : 0; }

    /** Changes a player's standing; {@code capped} gains count toward the daily cap. A new level gets a line. */
    public void addStanding(ServerPlayer p, int amount, boolean capped) {
        if (!Config.CIRCLE_STANDING.get() || level == null) return;
        java.util.UUID id = p.getUUID();
        long day = level.getDayTime() / 24000L;
        if (capped && amount > 0) {
            if (gainDay.getOrDefault(id, -1L) != day) { gainDay.put(id, day); gained.put(id, 0); }
            int room = DAILY_CAP - gained.getOrDefault(id, 0);
            amount = Math.min(amount, room);
            if (amount <= 0) return;
            gained.merge(id, amount, Integer::sum);
        }
        int before = standing.getOrDefault(id, 0), after = Math.max(0, Math.min(100, before + amount));
        standing.put(id, after);
        bestLevel = standing.values().stream().mapToInt(HeartStoneBlockEntity::level).max().orElse(0);
        setChanged();
        if (level(after) > level(before))
            p.displayClientMessage(cubicdreams.fairycompanion.entity.FairyVoice.msg("message.cubicdreams_fairy_companion.circle_standing_up",
                    net.minecraft.network.chat.Component.translatable("circle.cubicdreams_fairy_companion.standing." + LEVEL_KEYS[level(after)])), false);
    }

    /** 0.28.0 shun: this circle forgets everything good about you. */
    public void resetStanding(Player p) { standing.remove(p.getUUID()); bestLevel = standing.values().stream().mapToInt(HeartStoneBlockEntity::level).max().orElse(0); setChanged(); }

    /** Using the stone: a Fairy Treat raises your standing; empty-handed it tells you where you stand. */
    public boolean use(ServerPlayer p, net.minecraft.world.item.ItemStack held) {
        if (!Config.CIRCLE_STANDING.get() || !(level instanceof ServerLevel sl)) return false;
        if (held.is(FairyCompanion.FAIRY_TREAT.get())) {
            if (angry() || cubicdreams.fairycompanion.entity.FairyShun.shunned(p)) { p.displayClientMessage(cubicdreams.fairycompanion.entity.FairyVoice.msg("message.cubicdreams_fairy_companion.circle_angry"), true); return true; }
            held.consume(1, p);
            addStanding(p, TREAT, true);
            cubicdreams.fairycompanion.entity.FairyFx.particles(sl, ParticleTypes.HEART, worldPosition.getX() + 0.5, worldPosition.getY() + 1.2, worldPosition.getZ() + 0.5, 4, 0.3, 0.2, 0.3, 0);
            sl.playSound(null, worldPosition, FairyCompanion.SOUND_HAPPY.get(), SoundSource.NEUTRAL, 0.7F, 1.5F);
            p.displayClientMessage(cubicdreams.fairycompanion.entity.FairyVoice.msg("message.cubicdreams_fairy_companion.circle_treat"), true);
            return true;
        }
        if (!held.isEmpty()) return false;
        p.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.cubicdreams_fairy_companion.circle_standing",
                net.minecraft.network.chat.Component.translatable("circle.cubicdreams_fairy_companion.standing." + LEVEL_KEYS[level(standing(p))])), true);
        return true;
    }

    /** Friend or better: once a day, stepping in finds a small gift left at the stone. */
    private void offering(ServerLevel sl, ServerPlayer p) {
        int lvl = level(standing(p));
        long day = sl.getDayTime() / 24000L;
        if (lvl < 2 || giftDay.getOrDefault(p.getUUID(), -1L) == day) return;
        giftDay.put(p.getUUID(), day);
        setChanged();
        var r = sl.random;
        net.minecraft.world.item.Item[] pool = {net.minecraft.world.item.Items.GLOWSTONE_DUST, net.minecraft.world.item.Items.AMETHYST_SHARD,
                net.minecraft.world.item.Items.SWEET_BERRIES, net.minecraft.world.item.Items.GLOW_BERRIES, net.minecraft.world.item.Items.HONEYCOMB,
                net.minecraft.world.item.Items.PINK_PETALS, net.minecraft.world.item.Items.FEATHER};
        var gift = new net.minecraft.world.item.ItemStack(pool[r.nextInt(pool.length)], 2 + r.nextInt(3));
        if (lvl >= 3 && r.nextInt(3) == 0) gift = r.nextBoolean() ? new net.minecraft.world.item.ItemStack(FairyCompanion.FAIRY_TREAT.get())
                : new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.EXPERIENCE_BOTTLE, 1 + r.nextInt(2));
        var drop = new net.minecraft.world.entity.item.ItemEntity(sl, worldPosition.getX() + 0.5, worldPosition.getY() + 0.9, worldPosition.getZ() + 0.5, gift);
        drop.setDeltaMovement(0, 0.1, 0);
        sl.addFreshEntity(drop);
        cubicdreams.fairycompanion.entity.FairyFx.particles(sl, ParticleTypes.END_ROD, worldPosition.getX() + 0.5, worldPosition.getY() + 1, worldPosition.getZ() + 0.5, 10, 0.3, 0.3, 0.3, 0.03);
        p.displayClientMessage(cubicdreams.fairycompanion.entity.FairyVoice.msg("message.cubicdreams_fairy_companion.circle_offering"), false);
    }

    // ------------------------------------------------------------------ 0.31.0 (W2): the full-moon dance at natural circles

    /** Tests: forces the full moon on or off (null: the real sky). */
    @Nullable public static Boolean FORCE_MOON = null;
    public static int WATCH_TICKS = 600;
    public static final double RING = 2.5;
    /** Who watched how long (from outside the ring), who stepped in tonight, and which night each player was last blessed. */
    private final Map<java.util.UUID, Integer> watching = new HashMap<>();
    private final Set<java.util.UUID> steppedIn = new HashSet<>();
    private long danceNight = -1;
    private static final Map<java.util.UUID, Long> BLESSED = new HashMap<>();

    public boolean dancing(ServerLevel l) {
        return natural && Config.MOON_DANCE.get() && residents >= 3 && !angry() && (FORCE_MOON != null ? FORCE_MOON : WildFairyEntity.fullMoonNight(l));
    }
    /** Tests: the test player is the same in every test. */
    public static void forgetBlessing(Player p) { BLESSED.remove(p.getUUID()); }
    /** Tests: one dance step (normally once a second). */
    public void danceOnce(ServerLevel l) { dance(l); }
    public int watched(Player p) { return watching.getOrDefault(p.getUUID(), 0); }
    public static boolean blessedTonight(ServerLevel l, Player p) { return BLESSED.getOrDefault(p.getUUID(), -1L) == l.getDayTime() / 24000L; }

    /** Once a second: the residents dance in a ring; watching quietly from just outside it for 30 s earns a night blessing. */
    private void dance(ServerLevel level) {
        if (!dancing(level)) { watching.clear(); steppedIn.clear(); return; }
        long night = level.getDayTime() / 24000L;
        if (night != danceNight) { danceNight = night; watching.clear(); steppedIn.clear(); }
        Vec3 c = Vec3.atCenterOf(worldPosition).add(0, 0.8, 0);
        List<WildFairyEntity> dancers = level.getEntitiesOfClass(WildFairyEntity.class, new AABB(worldPosition).inflate(32),
                w -> w.isAlive() && w.getRole() == WildFairyEntity.Role.CIRCLE && worldPosition.equals(w.getHome()) && w.getRequest().isEmpty() && !w.isStuck());
        for (int i = 0; i < dancers.size(); i++)
            if (!dancers.get(i).isRingDancing()) dancers.get(i).ringDance(c, i * Math.PI * 2 / dancers.size(), RING, 400);
        if (level.random.nextInt(3) == 0) cubicdreams.fairycompanion.entity.FairyFx.particles(level, ParticleTypes.NOTE, c.x, c.y + 1.2, c.z, 1, 0.8, 0.3, 0.8, 0.5);
        for (ServerPlayer p : level.players()) {
            if (p.isSpectator()) continue;
            double d = Math.sqrt(p.position().subtract(c).horizontalDistanceSqr());
            java.util.UUID id = p.getUUID();
            if (d > RING + 10 || Math.abs(p.getY() - c.y) > 6) { watching.remove(id); continue; }
            if (BLESSED.getOrDefault(id, -1L) == night || cubicdreams.fairycompanion.entity.FairyShun.shunned(p)) continue;
            if (d < RING + 1) { // stepped into the ring: the moment's gone for tonight
                if (steppedIn.add(id)) p.displayClientMessage(cubicdreams.fairycompanion.entity.FairyVoice.msg("message.cubicdreams_fairy_companion.dance_stepped_in"), true);
                watching.remove(id);
                continue;
            }
            if (steppedIn.contains(id)) continue;
            int w = watching.merge(id, 20, Integer::sum);
            if (w == 20) p.displayClientMessage(cubicdreams.fairycompanion.entity.FairyVoice.msg("message.cubicdreams_fairy_companion.dance_watch"), true);
            if (w >= WATCH_TICKS) bless(level, p, night, dancers);
        }
    }

    private void bless(ServerLevel level, ServerPlayer p, long night, List<WildFairyEntity> dancers) {
        BLESSED.put(p.getUUID(), night);
        watching.remove(p.getUUID());
        cubicdreams.fairycompanion.effect.FairyBlessing.give(p, net.minecraft.world.effect.MobEffects.NIGHT_VISION, 6000, 0, null);
        cubicdreams.fairycompanion.effect.FairyBlessing.give(p, net.minecraft.world.effect.MobEffects.SLOW_FALLING, 6000, 0, null);
        cubicdreams.fairycompanion.entity.FairyFx.particles(level, ParticleTypes.END_ROD, p.getX(), p.getY() + 1.2, p.getZ(), 20, 0.5, 0.6, 0.5, 0.03);
        level.playSound(null, p.blockPosition(), FairyCompanion.SOUND_CHIME.get(), SoundSource.NEUTRAL, 0.9F, 1.3F);
        p.displayClientMessage(cubicdreams.fairycompanion.entity.FairyVoice.msg("message.cubicdreams_fairy_companion.dance_blessing"), false);
        addStanding(p, 5, false);
        if (dancers.size() <= 3 || level.random.nextDouble() >= Config.MOON_DANCE_BEFRIEND.get()) return;
        if (p.getData(FairyCompanion.FAIRY_DATA).roster().size() >= cubicdreams.fairycompanion.data.FairyData.MAX_ROSTER) return;
        WildFairyEntity w = dancers.get(level.random.nextInt(dancers.size()));
        p.displayClientMessage(cubicdreams.fairycompanion.entity.FairyVoice.msg("message.cubicdreams_fairy_companion.dance_befriend"), false);
        FairyManager.befriend(p, w.getColor(), "", Config.WILD_TRAITS.get() ? w.getTrait() : null);
        cubicdreams.fairycompanion.entity.FairyFx.particles(level, ParticleTypes.HEART, w.getX(), w.getY() + 0.3, w.getZ(), 8, 0.3, 0.3, 0.3, 0);
        w.discard();
        residents--;
    }

    /** Once a minute: maybe a fairy in trouble asks a player nearby for help (W4). */
    private void maybeRequest(ServerLevel level, long now) {
        if (residents < 2 || angry() || level.random.nextDouble() >= Config.CIRCLE_REQUEST_CHANCE.get()) return;
        Vec3 c = Vec3.atCenterOf(worldPosition);
        if (!level.getEntitiesOfClass(WildFairyEntity.class, new AABB(worldPosition).inflate(48), w -> !w.getRequest().isEmpty() && worldPosition.equals(w.getHome())).isEmpty()) return;
        List<ServerPlayer> near = level.players().stream().filter(p -> p.position().distanceToSqr(c) < 48 * 48 && cubicdreams.fairycompanion.entity.FairyRequests.mayAsk(p, now)).toList();
        if (near.isEmpty()) return;
        ServerPlayer p = near.get(level.random.nextInt(near.size()));
        String kind = cubicdreams.fairycompanion.entity.FairyRequests.KINDS[level.random.nextInt(cubicdreams.fairycompanion.entity.FairyRequests.KINDS.length)];
        cubicdreams.fairycompanion.entity.FairyRequests.start(level, this, p, kind);
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (level != null) { Set<BlockPos> s = ACTIVE.get(level.dimension()); if (s != null) s.remove(worldPosition); }
    }

    public static void serverTick(Level lvl, BlockPos pos, BlockState state, HeartStoneBlockEntity be) {
        if (!(lvl instanceof ServerLevel level)) return;
        long now = level.getGameTime();
        ACTIVE.computeIfAbsent(level.dimension(), k -> new HashSet<>()).add(pos.immutable());
        if (now % 5 != (pos.asLong() & 3)) return;
        if (now % 20 < 5) be.settle(level, now);
        if (be.residents > 0 && !be.angry()) be.sanctuary(level);
        be.notice(level, now % 20 < 5);
        if (now % 20 < 5) { be.restore(level); be.dance(level); }
        if (now % 1200 < 5 && Config.CIRCLE_REQUESTS.get()) be.maybeRequest(level, now);
        if (now % 10 < 5) cubicdreams.fairycompanion.entity.FairyFx.particles(level, ParticleTypes.END_ROD, pos.getX() + 0.5, pos.getY() + 0.8, pos.getZ() + 0.5, 1, 0.3, 0.3, 0.3, 0.01);
    }

    /** Everything at once, ignoring the timers (tests). */
    public void runOnce(ServerLevel level) {
        nextSpawn = 1;
        settle(level, level.getGameTime());
        if (residents > 0 && !angry()) sanctuary(level);
        notice(level, true);
        restore(level);
    }

    /** Counts residents, lets a new one appear now and then, and draws free wild fairies in. */
    private void settle(ServerLevel level, long now) {
        Vec3 c = Vec3.atCenterOf(worldPosition);
        List<WildFairyEntity> here = level.getEntitiesOfClass(WildFairyEntity.class, new AABB(worldPosition).inflate(32),
                w -> w.isAlive() && w.getRole() == WildFairyEntity.Role.CIRCLE && worldPosition.equals(w.getHome()));
        residents = here.size();
        if (angry()) return;
        // a natural circle is found already busy the first time a player comes near: half to two thirds of its most (0.35.0: 8 to 10 of 16; was 4 to 6)
        if (natural && now % 100 < 20) for (var pl : level.getEntitiesOfClass(net.minecraft.server.level.ServerPlayer.class, new AABB(worldPosition).inflate(24), net.minecraft.world.entity.Entity::isAlive))
            cubicdreams.fairycompanion.entity.FairyWaypoints.circleSeen(pl, net.minecraft.core.GlobalPos.of(level.dimension(), worldPosition)); // 0.40.2: a map waypoint
        if (natural && !seeded && level.getNearestPlayer(c.x, c.y, c.z, 64, false) != null) {
            seeded = true;
            setChanged();
            int max = maxResidents();
            for (int i = max / 2 + level.random.nextInt(Math.max(1, max / 6 + 1)); i > 0 && residents < maxResidents(); i--) spawnOne(level, c, i == 1);
        }
        if (residents >= maxResidents()) return;
        for (WildFairyEntity w : level.getEntitiesOfClass(WildFairyEntity.class, new AABB(worldPosition).inflate(DRAW_RANGE),
                w -> w.isAlive() && w.getRole() == WildFairyEntity.Role.WILD && w.getFriend() == null && !w.isLeaving() && w.getRequest().isEmpty())) {
            w.setRole(WildFairyEntity.Role.CIRCLE, worldPosition, null);
            w.dartTo(c.add(0, 1.5, 0));
            if (++residents >= maxResidents()) return;
        }
        if (nextSpawn == 0) nextSpawn = now + (natural ? 400 : 2400);
        if (now < nextSpawn || level.getNearestPlayer(c.x, c.y, c.z, 64, false) == null) return;
        long wait = (natural ? 2400 : 7200) + level.random.nextInt(2400); // natural: 2 to 4 min; built: 6 to 8 min
        if (WildFairyEntity.fullMoonNight(level)) wait = Math.round(wait / Config.WILD_FULL_MOON.get()); // faster under a full moon
        nextSpawn = now + wait;
        spawnOne(level, c, true);
    }

    /** A new resident appears at the stone (with a chime when {@code loud}). */
    private void spawnOne(ServerLevel level, Vec3 c, boolean loud) {
        WildFairyEntity w = FairyCompanion.WILD_FAIRY.get().create(level);
        if (w == null) return;
        double a = level.random.nextDouble() * Math.PI * 2, d = level.random.nextDouble() * 2;
        w.moveTo(c.x + Math.cos(a) * d, c.y + 1.2 + level.random.nextDouble(), c.z + Math.sin(a) * d, 0, 0);
        w.finalizeSpawn(level, level.getCurrentDifficultyAt(worldPosition), MobSpawnType.STRUCTURE, null);
        w.setRole(WildFairyEntity.Role.CIRCLE, worldPosition, null);
        level.addFreshEntity(w);
        cubicdreams.fairycompanion.entity.FairyFx.particles(level, ParticleTypes.END_ROD, w.getX(), w.getY(), w.getZ(), 12, 0.3, 0.3, 0.3, 0.05);
        if (loud) level.playSound(null, worldPosition, FairyCompanion.SOUND_CHIME.get(), SoundSource.AMBIENT, 0.6F, 1.6F);
        residents++;
    }

    /** Step-in and step-out lines, and (once a second) faint sparkles along the edge that only the players inside see. */
    private void notice(ServerLevel level, boolean edge) {
        boolean on = residents > 0 && !angry();
        Vec3 c = Vec3.atCenterOf(worldPosition);
        Set<java.util.UUID> now = new HashSet<>();
        for (ServerPlayer p : level.players()) {
            double r = on ? radiusFor(p) : 0;
            if (r <= 0 || p.isSpectator() || p.position().distanceToSqr(c) >= r * r || cubicdreams.fairycompanion.entity.FairyShun.shunned(p)) continue;
            now.add(p.getUUID());
            if (!inside.contains(p.getUUID())) {
                boolean friend = level(standing(p)) >= 2; // 0.31.0 (W3): a friend of the circle is greeted, and may find a gift
                p.displayClientMessage(cubicdreams.fairycompanion.entity.FairyVoice.msg(friend ? "message.cubicdreams_fairy_companion.sanctuary_in_friend" : "message.cubicdreams_fairy_companion.sanctuary_in"), true);
                cubicdreams.fairycompanion.item.FairyGuideItem.giveOnce(p); // 0.34.0: the first circle you step into gives you the fairy guide
                if (friend) {
                    for (WildFairyEntity w : level.getEntitiesOfClass(WildFairyEntity.class, new AABB(worldPosition).inflate(16),
                            w -> w.getRole() == WildFairyEntity.Role.CIRCLE && worldPosition.equals(w.getHome()) && !w.isRingDancing() && w.getRequest().isEmpty() && !w.isStuck()))
                        w.dartTo(p.position().add(level.random.nextGaussian(), 1.8, level.random.nextGaussian()));
                    offering(level, p);
                }
            }
            if (edge) for (int i = 0; i < 24; i++) {
                double a = i * Math.PI / 12 + level.random.nextDouble() * 0.2;
                level.sendParticles(p, ParticleTypes.END_ROD, false, c.x + Math.cos(a) * r, p.getY() + 0.2 + level.random.nextDouble() * 0.6,
                        c.z + Math.sin(a) * r, 1, 0, 0.05, 0, 0.002);
            }
        }
        for (java.util.UUID id : inside)
            if (!now.contains(id) && level.getPlayerByUUID(id) instanceof ServerPlayer p)
                p.displayClientMessage(cubicdreams.fairycompanion.entity.FairyVoice.msg("message.cubicdreams_fairy_companion.sanctuary_out"), true);
        inside.clear();
        inside.addAll(now);
    }

    /** Whether a player is inside this sanctuary (as of the last check). */
    public boolean isInside(Player p) { return inside.contains(p.getUUID()); }

    /** Pushes monsters out (only while a player is inside), lures creepers off, swats arrows. */
    private void sanctuary(ServerLevel level) {
        double r = reach();
        Vec3 c = Vec3.atCenterOf(worldPosition);
        AABB box = new AABB(worldPosition).inflate(r + 2, 4, r + 2);
        List<Player> inside = level.getEntitiesOfClass(Player.class, box, p -> p.isAlive() && !p.isSpectator() && p.position().distanceToSqr(c) < radiusFor(p) * radiusFor(p)
                && !cubicdreams.fairycompanion.entity.FairyShun.shunned(p));
        if (inside.isEmpty()) return;
        double chance = 0.3 + 0.1 * residents, strength = 0.4 + 0.1 * residents;
        for (Mob m : level.getEntitiesOfClass(Mob.class, box, m -> m.isAlive() && m instanceof Enemy && !m.getType().is(Tags.EntityTypes.BOSSES)
                && m.position().distanceToSqr(c) < (r + 1) * (r + 1))) {
            if (level.random.nextDouble() > chance) continue;
            if (m instanceof Creeper cr) { cr.setSwellDir(-1); cr.setTarget(null); strength += 0.4; }
            if (m.getTarget() instanceof Player) m.setTarget(null);
            m.knockback(strength, c.x - m.getX(), c.z - m.getZ());
            m.hurtMarked = true;
            cubicdreams.fairycompanion.entity.FairyFx.particles(level, ParticleTypes.END_ROD, m.getX(), m.getY() + m.getBbHeight() * 0.6, m.getZ(), 4, 0.2, 0.2, 0.2, 0.02);
            cubicdreams.fairycompanion.entity.FairyFx.particles(level, ParticleTypes.POOF, m.getX(), m.getY() + 0.3, m.getZ(), 3, 0.2, 0.1, 0.2, 0.01);
            if (level.random.nextInt(4) == 0) // a soft chime now and then, not on every push
                level.playSound(null, m.blockPosition(), FairyCompanion.SOUND_CHIME.get(), SoundSource.AMBIENT, 0.4F, 1.9F);
        }
        for (AbstractArrow a : level.getEntitiesOfClass(AbstractArrow.class, box, a -> a.isAlive() && a.getOwner() instanceof Enemy
                && a.getDeltaMovement().lengthSqr() > 0.05 && a.position().distanceToSqr(c) < r * r)) {
            if (level.random.nextDouble() < 0.15 * residents) {
                cubicdreams.fairycompanion.entity.FairyFx.particles(level, ParticleTypes.ELECTRIC_SPARK, a.getX(), a.getY(), a.getZ(), 6, 0.1, 0.1, 0.1, 0.05);
                a.discard();
            }
        }
    }

    /** Your fairies refill faster while you rest inside the circle and they aren't working. */
    private void restore(ServerLevel level) {
        if (residents == 0 || angry()) return;
        Vec3 c = Vec3.atCenterOf(worldPosition);
        for (ServerPlayer p : level.players()) {
            double r = radiusFor(p);
            if (p.position().distanceToSqr(c) > r * r) continue;
            int lvl = level(standing(p)); // 0.31.0 (W3): faster for friends of the circle
            boolean happy = level.getGameTime() % (lvl >= 2 ? 200 : 400) < 20;
            float more = 1F + 0.5F * lvl;
            for (FairyEntity f : FairyManager.all(p)) {
                if (!f.isResting()) continue;
                FairyManager.updateFairy(p, f.getProfileId(), q -> {
                    FairyProfile n = q.withSparkle(q.currentSparkle() + more);
                    return happy ? n.withHappiness(Math.min(100, n.happiness() + 1)) : n;
                });
            }
        }
    }

    // ------------------------------------------------------------------ the rest of the mod asks these

    /** The circle a spot is in, or null: an active heart stone with residents whose sanctuary reaches it. */
    public static HeartStoneBlockEntity circleAt(ServerLevel level, BlockPos at) {
        Set<BlockPos> s = ACTIVE.get(level.dimension());
        if (s == null) return null;
        for (BlockPos q : s) {
            if (q.distSqr(at) > (MAX_RADIUS + 4) * (MAX_RADIUS + 4) || !level.isLoaded(q) || !(level.getBlockEntity(q) instanceof HeartStoneBlockEntity be)) continue;
            double r = be.reach();
            if (r > 0 && Vec3.atCenterOf(q).distanceToSqr(Vec3.atCenterOf(at)) < r * r) return be;
        }
        return null;
    }

    /** A heart stone whose circle (at least 5 blocks) reaches this spot, residents or not (0.28.0: they push shunned players out). */
    @Nullable
    public static HeartStoneBlockEntity circleNear(ServerLevel level, BlockPos at) {
        Set<BlockPos> s = ACTIVE.get(level.dimension());
        if (s == null) return null;
        for (BlockPos q : s) {
            if (q.distSqr(at) > (MAX_RADIUS + 2) * (MAX_RADIUS + 2) || !level.isLoaded(q) || !(level.getBlockEntity(q) instanceof HeartStoneBlockEntity be)) continue;
            double r = Math.max(5, be.radius()) + 1;
            if (Vec3.atCenterOf(q).distanceToSqr(Vec3.atCenterOf(at)) < r * r) return be;
        }
        return null;
    }

    /** "Out! You're not welcome here!": a shove away from the stone (and the line now and then). */
    public void pushOut(ServerPlayer p) {
        if (!(level instanceof ServerLevel sl)) return;
        Vec3 c = Vec3.atCenterOf(worldPosition);
        Vec3 away = p.position().subtract(c).multiply(1, 0, 1);
        away = away.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : away.normalize();
        p.knockback(0.9, -away.x, -away.z);
        p.hurtMarked = true;
        cubicdreams.fairycompanion.entity.FairyFx.particles(sl, ParticleTypes.ANGRY_VILLAGER, p.getX(), p.getY() + 1.6, p.getZ(), 2, 0.3, 0.2, 0.3, 0);
        if (sl.getGameTime() % 60 < 20) p.displayClientMessage(cubicdreams.fairycompanion.entity.WildFairyEntity.line(p.getRandom(), "circle_out"), true);
    }

    /** 0.28.0: you broke a natural heart stone lately, so no fairy befriends you. */
    public static boolean shunned(Player p) { return cubicdreams.fairycompanion.entity.FairyShun.shunned(p); }

    /** Whether a heart stone within 16 blocks is angry (no wishes, more mischief). */
    public static boolean angryNear(ServerLevel level, BlockPos at) {
        long now = level.getGameTime();
        for (var e : ANGRY.entrySet()) if (e.getValue() > now && e.getKey().distSqr(at) < 16 * 16) return true;
        return false;
    }

    public static void registerEvents(IEventBus bus) {
        // 0.31.0 (W3): killing monsters near a circle and planting flowers around it raise your standing
        bus.addListener((net.neoforged.neoforge.event.entity.living.LivingDeathEvent e) -> {
            if (!(e.getEntity() instanceof Enemy) || !(e.getSource().getEntity() instanceof ServerPlayer p) || !(p.level() instanceof ServerLevel sl)) return;
            for (HeartStoneBlockEntity be : stonesNear(sl, e.getEntity().blockPosition(), 8)) if (!be.angry()) be.addStanding(p, KILL, true);
        });
        bus.addListener((net.neoforged.neoforge.event.level.BlockEvent.EntityPlaceEvent e) -> {
            if (!(e.getEntity() instanceof ServerPlayer p) || !(e.getLevel() instanceof ServerLevel sl) || !e.getPlacedBlock().is(net.minecraft.tags.BlockTags.FLOWERS)) return;
            for (HeartStoneBlockEntity be : stonesNear(sl, e.getPos(), 6)) if (!be.angry()) {
                be.addStanding(p, FLOWER, true);
                cubicdreams.fairycompanion.entity.FairyFx.particles(sl, ParticleTypes.HAPPY_VILLAGER, e.getPos().getX() + 0.5, e.getPos().getY() + 0.6, e.getPos().getZ() + 0.5, 3, 0.2, 0.2, 0.2, 0);
            }
        });
        // no monster spawns inside a sanctuary
        bus.addListener((net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent e) -> {
            if (!(e.getEntity() instanceof Enemy) || !(e.getLevel() instanceof ServerLevel sl)) return;
            if (e.getSpawnType() != MobSpawnType.NATURAL && e.getSpawnType() != MobSpawnType.CHUNK_GENERATION && e.getSpawnType() != MobSpawnType.PATROL) return;
            HeartStoneBlockEntity be = circleAt(sl, e.getEntity().blockPosition());
            if (be != null && !be.angry()) e.setSpawnCancelled(true);
        });
        // breaking a natural stone turns the fairies on you; a block next to a stone angers the circle; your own built stone is yours to move
        bus.addListener((net.neoforged.neoforge.event.level.BlockEvent.BreakEvent e) -> {
            if (!(e.getLevel() instanceof ServerLevel sl) || !(e.getPlayer() instanceof ServerPlayer p) || p.isCreative() || cubicdreams.fairycompanion.entity.FairyClaims.asking()) return;
            if (sl.getBlockEntity(e.getPos()) instanceof HeartStoneBlockEntity be) {
                if (!be.natural) return; // a crafted stone: pick it up and move it, no hard feelings
                ANGRY.put(e.getPos().immutable(), sl.getGameTime() + Math.max(ANGER_TICKS, Config.SHUN_MINUTES.get() * 1200L));
                if (cubicdreams.fairycompanion.entity.FairyShun.shunned(p)) { cubicdreams.fairycompanion.entity.FairyShun.crime(p, sl); be.resetStanding(p); return; }
                cubicdreams.fairycompanion.entity.FairyShun.broke(p, sl, e.getPos().immutable());
                be.resetStanding(p);
                return;
            }
            // 0.38.0 (review): a warning first, hostile on the second within a minute; a ring piece at once
            Set<BlockPos> s = ACTIVE.get(sl.dimension());
            if (s == null || sl.getBlockState(e.getPos()).isAir()) return;
            for (BlockPos q : s) {
                // 1.0.4 (play test): only a natural circle guards the blocks around it; a stone you crafted is your own home
                if (q.distSqr(e.getPos()) > 7 * 7 || !(sl.getBlockEntity(q) instanceof HeartStoneBlockEntity hs) || !hs.natural) continue;
                boolean ring = cubicdreams.fairycompanion.entity.FairyCircleWrath.ringPiece(sl, hs, e.getPos());
                if (!ring && q.distSqr(e.getPos()) > 4 * 4) continue;
                if (hs.angry()) return; // already cold; the swarm (if any) is on its way
                cubicdreams.fairycompanion.entity.FairyCircleWrath.offence(p, hs, "break", ring);
                return;
            }
        });
    }

    public static void forgetAll() { ACTIVE.clear(); ANGRY.clear(); BLESSED.clear(); }

    /** Heart stones whose sanctuary (plus {@code extra} blocks) reaches this spot. */
    private static List<HeartStoneBlockEntity> stonesNear(ServerLevel level, BlockPos at, double extra) {
        Set<BlockPos> s = ACTIVE.get(level.dimension());
        if (s == null) return List.of();
        List<HeartStoneBlockEntity> out = new java.util.ArrayList<>();
        for (BlockPos q : s) {
            double r = MAX_RADIUS + 3 + extra;
            if (q.distSqr(at) > r * r || !level.isLoaded(q) || !(level.getBlockEntity(q) instanceof HeartStoneBlockEntity be) || be.residents == 0) continue;
            double rr = be.radius() + extra;
            if (Vec3.atCenterOf(q).distanceToSqr(Vec3.atCenterOf(at)) < rr * rr) out.add(be);
        }
        return out;
    }

    /** For tests: the circle at this spot is no longer angry. */
    public static void forgetAnger(BlockPos at) { ANGRY.remove(at); }
}
