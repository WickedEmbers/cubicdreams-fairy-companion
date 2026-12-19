package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.Config;
import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.FairyData;
import cubicdreams.fairycompanion.data.FairyProfile;
import cubicdreams.fairycompanion.data.FairyTree;
import cubicdreams.fairycompanion.net.ChatterPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.neoforged.neoforge.common.Tags;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Chatter and comments on the world: a short line floating above a fairy's head, with a soft chirp.
 * <ul>
 *   <li>Lines live in the language file as {@code chatter.cubicdreams_fairy_companion.<pool>.<n>}; the pools are counted at first use,
 *       so a resource pack can change or translate them. Placeholders: %1$s flower, %2$s animal, %3$s biome, %4$s another
 *       fairy, %5$s the player, %6$s a food in the hotbar.</li>
 *   <li>0.39.0: one idle line per player every {@code personality.chatterMinutes} to twice that, a little more often with
 *       more fairies out (see {@link #interval}), from a random fairy; a situation line (weather, place, a
 *       flower or animal near) wins about half the time when one fits. The last 20 lines per fairy aren't repeated.</li>
 *   <li>World comments: when the situation changes (a cave, rain, the Nether, nightfall…) and stays 10 s, one fairy says
 *       a fitting line; each kind at most every 10 minutes.</li>
 *   <li>Never during a fight, while she warns you, while you're low on health, or less than 20 s after the last line.</li>
 *   <li>Apologies after a fizzle or being caught, and cheering you up after a close call (chattiness IMPORTANT or more).</li>
 * </ul>
 */
public final class FairyChatter {
    private FairyChatter() {}

    public static final String PREFIX = "chatter.cubicdreams_fairy_companion.";
    static final int GAP = 400;            // 20 s between any two lines for one player
    static final int SETTLE = 200;         // a new situation must last 10 s
    static final int KIND_COOLDOWN = 12000; // 10 min per kind of world comment
    static final int RECENT = 20;
    static final int MEMORY_CHANCE = 8;    // percent of chatter that is a memory, when she has one

    private static final Map<String, Integer> POOLS = new HashMap<>();

    /** Per player. */
    private static final class State {
        long lastLine = -GAP;
        @Nullable String situation;
        long situationSince;
        final Map<String, Long> kindReady = new HashMap<>();
        long lowSince = -1, nextCheer, nextTalk;
        final List<Pending> pending = new ArrayList<>();
        final Deque<String> shown = new ArrayDeque<>(); // "profile id|key", newest last (tests and the debug log)
    }
    private record Pending(UUID fairy, String key, Component[] args, long at) {}

    /** Per fairy (profile id). */
    private static final Map<UUID, Long> NEXT = new HashMap<>();
    private static final Map<UUID, Deque<String>> SAID = new HashMap<>();
    private static final Map<UUID, State> STATES = new HashMap<>();

    private static State state(ServerPlayer p) { return STATES.computeIfAbsent(p.getUUID(), k -> new State()); }

    /** How many lines a pool has (banter counts its pairs). */
    public static int size(String pool) {
        return POOLS.computeIfAbsent(pool, k -> {
            Language l = Language.getInstance();
            int n = 0;
            while (l.has(PREFIX + k + "." + (n + 1)) || l.has(PREFIX + k + "." + (n + 1) + ".a")) n++;
            return n;
        });
    }

    static boolean chatty() { return Config.CHATTINESS.get() == Config.Chattiness.CHATTY; }
    public static boolean important() { return Config.CHATTINESS.get() != Config.Chattiness.OFF; }

    // ------------------------------------------------------------------ the check (once a second)

    public static void tickSecond(ServerPlayer p) {
        State s = state(p);
        long now = p.serverLevel().getGameTime();
        runPending(p, s, now);
        cheerCheck(p, s, now);
        if (Adventures.hush(p) || !chatty() || busy(p) || now - s.lastLine < GAP) return;
        List<FairyEntity> talkers = talkers(p);
        if (talkers.isEmpty()) return;
        // 0.26.0: iron grumbles, at most once per 10 minutes (wearing or holding 2+ pieces)
        if (FairyWishes.ironPieces(p) >= 2 && now >= s.kindReady.getOrDefault("iron", 0L) && size("iron") > 0) {
            s.kindReady.put("iron", now + KIND_COOLDOWN);
            FairyEntity f = talkers.get(p.getRandom().nextInt(talkers.size()));
            if (say(p, f, "iron", args(p, f, null))) { touch(f, "iron"); return; }
        }
        // 0.27.0: you're holding her favourite thing near her (at most once per 10 minutes)
        if (FairyFavourite.on() && now >= s.kindReady.getOrDefault("favourite", 0L) && size("favourite") > 0) {
            ItemStack held = p.getMainHandItem();
            var data = p.getData(cubicdreams.fairycompanion.FairyCompanion.FAIRY_DATA);
            for (FairyEntity f : talkers) {
                var q = data.profile(f.getProfileId());
                if (q == null || held.isEmpty() || f.distanceToSqr(p) > 6 * 6 || !FairyFavourite.key(held).equals(q.extra(FairyFavourite.KEY))) continue;
                s.kindReady.put("favourite", now + KIND_COOLDOWN);
                if (say(p, f, "favourite", args(p, f, null))) { touch(f, "favourite"); return; }
                break;
            }
        }
        // a change in the world first: say something about it once it has lasted a little while
        String sit = situation(p);
        if (sit == null || !sit.equals(s.situation)) { s.situation = sit; s.situationSince = now; }
        else if (now - s.situationSince >= SETTLE && now >= s.kindReady.getOrDefault(sit, 0L) && size(sit) > 0) {
            s.kindReady.put(sit, now + KIND_COOLDOWN);
            FairyEntity f = talkers.get(p.getRandom().nextInt(talkers.size()));
            if (say(p, f, sit, args(p, f, null))) { touch(f, sit); return; }
        }
        // 0.39.0 (review topic 19): one idle-chatter clock per player, a little faster with every fairy out
        int out = FairyManager.all(p).size();
        long due = NEXT.computeIfAbsent(p.getUUID(), k -> now + interval(p, out));
        if (now < due) return;
        NEXT.put(p.getUUID(), now + interval(p, out));
        java.util.List<FairyEntity> order = new java.util.ArrayList<>(talkers);
        java.util.Collections.shuffle(order, new java.util.Random(p.getRandom().nextLong()));
        for (FairyEntity f : order) if (chatter(p, f, talkers)) return;
    }

    /**
     * Ticks until the next idle line for this player: {@code chatterMinutes} to twice that, divided by
     * 1 + (fairies out - 1) / 3. One out 5 to 10 min, two about 3.8 to 7.5, three 3 to 6, four 2.5 to 5. Public for the tests.
 */
    public static long interval(ServerPlayer p, int out) {
        int m = Config.chatterMinutes();
        double crowd = 1 + Math.max(0, out - 1) / 3.0;
        return Math.round((m * 1200L + p.getRandom().nextInt(m * 1200 + 1)) / crowd);
    }

    /** Fairies out who may talk: chatter switched on, not sulking, stopped or busy with a warning or a monster. */
    public static List<FairyEntity> talkers(ServerPlayer p) {
        FairyData d = p.getData(FairyCompanion.FAIRY_DATA);
        List<FairyEntity> out = new ArrayList<>();
        for (FairyEntity f : FairyManager.all(p)) {
            FairyProfile q = d.profile(f.getProfileId());
            if (q == null || !q.has(FairyTree.Ability.CHATTER) || f.isSulking() || f.isStopped() || FairyFocus.hiding(q)) continue;
            if (Config.FOCUS_VISIBLE.get() && FairyFocus.on(q)) continue; // 0.31.0 (T5): no idle chatter while she focuses
            var st = f.getState();
            if (st == FairyEntity.State.MONSTER || st == FairyEntity.State.HAZARD || st == FairyEntity.State.ALERT) continue;
            out.add(f);
        }
        return out;
    }

    /** A fight, low health or sleeping: no chatter. */
    public static boolean busy(ServerPlayer p) {
        if (!p.isAlive() || p.isSleeping() || p.getHealth() < p.getMaxHealth() * 0.3F) return true;
        return !p.serverLevel().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(16), m -> m instanceof Enemy && m.isAlive() && m.getTarget() == p).isEmpty();
    }

    // ------------------------------------------------------------------ what's around

    /** The 8 moon phases, full moon first (as {@code Level.getMoonPhase()} counts them). */
    static final String[] MOON = {"moon_full", "moon_waning_gibbous", "moon_last_quarter", "moon_waning_crescent",
            "moon_thin", "moon_waxing_crescent", "moon_first_quarter", "moon_waxing_gibbous"};

    /**
     * The most specific situation that has lines: a dimension, a cave, the weather, the biome, then the time of day.
     * 0.29.0 (V2): the deep dark, lush caves, End islands, dark forest, meadow, badlands, savanna, beach and river have their
     * own lines; modded biomes fall back on the common tags (magical, spooky, lush, hot, cold); every moon phase has lines.
 */
    @Nullable
    public static String situation(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        BlockPos at = p.blockPosition();
        Holder<Biome> b = level.getBiome(at);
        if (level.dimension() == Level.NETHER) return "place_nether";
        if (level.dimension() == Level.END) return b.is(Biomes.THE_END) ? "place_end" : "place_end_islands";
        boolean sky = level.canSeeSky(at.above());
        if (!sky && at.getY() < 50 && level.getBrightness(LightLayer.SKY, at) == 0) {
            if (b.is(Biomes.DEEP_DARK)) return "place_deep_dark";
            if (b.is(Biomes.LUSH_CAVES)) return "place_lush_caves";
            return "place_caves";
        }
        boolean cold = b.value().coldEnoughToSnow(at);
        if (sky && level.isThundering()) return "weather_thunder";
        if (sky && level.isRaining() && b.value().hasPrecipitation()) return cold ? "weather_snow" : "weather_rain";
        if (at.getY() >= 150 && sky) return "place_mountains";
        if (b.is(Biomes.CHERRY_GROVE)) return "place_cherry";
        if (b.is(Tags.Biomes.IS_MUSHROOM)) return "place_mushroom";
        if (b.is(Biomes.DARK_FOREST)) return "place_dark_forest";
        if (b.is(Biomes.MEADOW)) return "place_meadow";
        if (b.is(Tags.Biomes.IS_BADLANDS)) return "place_badlands";
        if (b.is(Tags.Biomes.IS_DESERT)) return "place_desert";
        if (b.is(Tags.Biomes.IS_SAVANNA)) return "place_savanna";
        if (b.is(Tags.Biomes.IS_SWAMP)) return "place_swamp";
        if (b.is(Tags.Biomes.IS_JUNGLE)) return "place_jungle";
        if (b.is(Tags.Biomes.IS_BEACH)) return "place_beach";
        if (b.is(Tags.Biomes.IS_RIVER)) return "place_river";
        if (b.is(Tags.Biomes.IS_OCEAN)) return "place_ocean";
        if (b.is(Tags.Biomes.IS_MAGICAL)) return "place_magical";
        if (b.is(Tags.Biomes.IS_SPOOKY)) return "place_spooky";
        if (cold || b.is(Tags.Biomes.IS_SNOWY)) return "place_snowy";
        if (b.is(Tags.Biomes.IS_FOREST)) return "place_forest";
        if (b.is(Tags.Biomes.IS_LUSH)) return "place_lush";
        if (b.is(Tags.Biomes.IS_HOT)) return "place_hot";
        if (b.is(Tags.Biomes.IS_COLD)) return "place_cold";
        if (level.dimension() == Level.OVERWORLD) {
            long t = level.getDayTime() % 24000;
            if (t >= 12000 && t < 13500) return "time_night"; // sunset
            if (t >= 13500 && t < 23000) return MOON[Math.floorMod(level.getMoonPhase(), 8)];
            if (sky && !level.isRaining()) return "weather_clear";
        }
        return null;
    }

    /** A little physical reaction to go with a world comment. */
    private static void touch(FairyEntity f, String sit) {
        ParticleOptions p = switch (sit) {
            case "place_snowy", "weather_snow", "place_mountains", "place_cold" -> ParticleTypes.SNOWFLAKE;                 // shivers
            case "weather_rain", "place_swamp", "place_ocean", "place_beach", "place_river" -> ParticleTypes.SPLASH;        // shakes dry
            case "place_desert", "place_nether", "place_badlands", "place_savanna", "place_hot" -> ParticleTypes.WHITE_ASH; // fans herself
            case "weather_thunder", "place_caves", "place_deep_dark", "place_dark_forest", "place_spooky" -> ParticleTypes.SMOKE; // a nervous puff
            case "place_cherry", "place_meadow", "place_lush_caves", "place_lush", "weather_clear", "moon_full" -> ParticleTypes.HEART;
            case "place_magical", "place_end_islands" -> ParticleTypes.ENCHANT;
            default -> ParticleTypes.END_ROD;
        };
        if (f.level() instanceof ServerLevel sl) cubicdreams.fairycompanion.entity.FairyFx.particles(sl, p, f.getX(), f.getY() + 0.2, f.getZ(), 5, 0.15, 0.15, 0.15, 0.01);
    }

    // ------------------------------------------------------------------ chatter

    private static boolean chatter(ServerPlayer p, FairyEntity f, List<FairyEntity> talkers) {
        var rnd = p.getRandom();
        FairyProfile q = p.getData(FairyCompanion.FAIRY_DATA).profile(f.getProfileId());
        if (q == null) return false;
        // banter needs a second fairy out
        // 0.30.0 (B4): her best friend (or rival) is the one she talks to first, and she talks about her more often
        FairyEntity pal = talkers.size() >= 2 ? FairyPals.partner(p, f, talkers) : null;
        if (pal != null && rnd.nextInt(5) == 0 && FairyPals.palLine(p, f, pal)) return true;
        if (talkers.size() >= 2 && rnd.nextInt(10) == 0) {
            FairyEntity other = pal != null ? pal : talkers.get(talkers.get(0) == f ? 1 : 0);
            if (banter(p, f, other)) return true;
        }
        // 0.29.0 (V4): a scripted conversation between two fairies, at most one every 10 minutes
        if (talkers.size() >= 2 && rnd.nextInt(pal != null ? 2 : 4) == 0 && tryTalk(p, f, pal != null ? pal : talkers.get(talkers.get(0) == f ? 1 : 0))) return true;
        // 0.29.0 (V5): a memory now and then
        FairyMemories.ensureCounting(p, q);
        if (rnd.nextInt(100) < MEMORY_CHANCE) {
            FairyMemories.Memory m = FairyMemories.pick(p, q);
            if (m != null && size(m.pool()) > 0 && say(p, f, m.pool(), args(p, f, null, null, null, m.subject()))) return true;
        }
        Component flower = flowerNear(p), mob = null;
        Mob animal = animalNear(p);
        List<String> situational = new ArrayList<>();
        String sit = situation(p);
        if (sit != null) situational.add(sit);
        if (flower != null) situational.add("flower");
        if (animal != null) {
            mob = animal.getType().getDescription();
            String kind = "animal_" + BuiltInRegistries.ENTITY_TYPE.getKey(animal.getType()).getPath();
            situational.add(size(kind) > 0 && rnd.nextBoolean() ? kind : "animal");
        }
        String pool;
        if (!situational.isEmpty() && rnd.nextBoolean()) pool = situational.get(rnd.nextInt(situational.size()));
        else pool = general(p, f, q);
        if (pool.equals("flower") && flower == null) flower = anyFlower(p);
        return say(p, f, pool, args(p, f, null, flower, mob));
    }

    /** The general pools, weighted; mood pools when they fit her. */
    private static String general(ServerPlayer p, FairyEntity f, FairyProfile q) {
        var rnd = p.getRandom();
        String mood = q.happiness() >= 80 ? "mood_happy" : q.happiness() < 40 ? "mood_low"
                : f.getMood() == FairyEntity.Mood.SLEEPY ? "mood_sleepy" : q.traitEnum() == FairyProfile.Trait.CHEEKY ? "mood_cheeky"
                : System.currentTimeMillis() - p.getLastActionTime() > 60_000 ? "mood_bored" : null;
        boolean food = !food(p).isEmpty();
        int r = rnd.nextInt(100);
        if (mood != null && r < 15) return mood;
        r = rnd.nextInt(100);
        if (r < 22) return "gibberish";
        if (r < 47) return "idle";
        if (r < 67) return "joke";
        if (r < 77) return food && rnd.nextInt(4) == 0 ? "you_food" : "you";
        if (r < 87) return "self";
        return q.traitEnum() == FairyProfile.Trait.CHEEKY ? "mood_cheeky" : "idle";
    }

    /** Two fairies: the first says line a, the other answers b two seconds later, the first may add c. */
    private static boolean banter(ServerPlayer p, FairyEntity a, FairyEntity b) {
        int n = size("banter");
        if (n == 0) return false;
        int pick = pickIndex(a.getProfileId(), "banter", n, p.getRandom());
        if (pick < 0) return false;
        Component[] argsA = args(p, a, b), argsB = args(p, b, a);
        String base = PREFIX + "banter." + pick;
        if (!send(p, a, base + ".a", argsA, "banter." + pick)) return false;
        long now = p.serverLevel().getGameTime();
        State s = state(p);
        s.pending.add(new Pending(b.getProfileId(), base + ".b", argsB, now + 40));
        if (Language.getInstance().has(base + ".c")) s.pending.add(new Pending(a.getProfileId(), base + ".c", argsA, now + 80));
        return true;
    }

    /** A conversation if none was held in the last 10 minutes. */
    public static boolean tryTalk(ServerPlayer p, FairyEntity a, FairyEntity b) {
        long now = p.serverLevel().getGameTime();
        State st = state(p);
        if (now < st.nextTalk || !talk(p, a, b)) return false;
        st.nextTalk = now + KIND_COOLDOWN;
        return true;
    }

    /** A scripted conversation (talk.N.a to .d): the first fairy says a and c, the other b and d, 2.5 s apart. */
    static boolean talk(ServerPlayer p, FairyEntity a, FairyEntity b) {
        int n = size("talk");
        if (n == 0) return false;
        int pick = pickIndex(a.getProfileId(), "talk", n, p.getRandom());
        if (pick < 0) return false;
        Component[] argsA = args(p, a, b), argsB = args(p, b, a);
        String base = PREFIX + "talk." + pick;
        if (!send(p, a, base + ".a", argsA, "talk." + pick)) return false;
        SAID.computeIfAbsent(b.getProfileId(), k -> new ArrayDeque<>()).addLast("talk." + pick);
        long now = p.serverLevel().getGameTime();
        State s = state(p);
        String[] parts = {"b", "c", "d"};
        for (int i = 0; i < parts.length; i++) {
            if (!Language.getInstance().has(base + "." + parts[i])) break;
            boolean second = i % 2 == 0;
            s.pending.add(new Pending((second ? b : a).getProfileId(), base + "." + parts[i], second ? argsB : argsA, now + 50L * (i + 1)));
        }
        return true;
    }

    private static void runPending(ServerPlayer p, State s, long now) {
        for (var i = s.pending.iterator(); i.hasNext(); ) {
            Pending pe = i.next();
            if (now < pe.at()) continue;
            i.remove();
            FairyEntity f = FairyManager.entityOf(p, pe.fairy());
            if (f != null) show(p, f, Component.translatable(pe.key(), (Object[]) pe.args()), pe.key());
        }
    }

    // ------------------------------------------------------------------ saying it

    /** Something that just happened that she has to comment on (0.28.0): says it unless chatter is OFF. */
    public static void sayNow(ServerPlayer p, FairyEntity f, String pool) {
        if (important()) say(p, f, pool, args(p, f, null));
    }

    /** Says a random line from {@code pool} that she hasn't said lately. */
    public static boolean say(ServerPlayer p, FairyEntity f, String pool, Component[] args) {
        pool = voiced(p, f, pool);
        int n = size(pool);
        if (n == 0) return false;
        int pick = pickIndex(f.getProfileId(), pool, n, p.getRandom());
        if (pick < 0) return false;
        return send(p, f, PREFIX + pool + "." + pick, args, pool + "." + pick);
    }

    /** Her trait's own version of a pool (0.29.0, V3), three times in five when it has one. */
    static String voiced(ServerPlayer p, FairyEntity f, String pool) {
        String tp = pool + "_" + f.trait().key();
        return size(tp) > 0 && (size(pool) == 0 || p.getRandom().nextInt(5) < 3) ? tp : pool;
    }

    private static int pickIndex(UUID fairy, String pool, int n, net.minecraft.util.RandomSource rnd) {
        Deque<String> said = SAID.computeIfAbsent(fairy, k -> new ArrayDeque<>());
        for (int t = 0; t < 12; t++) {
            int i = 1 + rnd.nextInt(n);
            if (!said.contains(pool + "." + i)) return i;
        }
        return n == 1 ? -1 : 1 + rnd.nextInt(n); // tiny pools: better a repeat than silence
    }

    private static boolean send(ServerPlayer p, FairyEntity f, String key, Component[] args, String memo) {
        Deque<String> said = SAID.computeIfAbsent(f.getProfileId(), k -> new ArrayDeque<>());
        said.addLast(memo);
        while (said.size() > RECENT) said.removeFirst();
        show(p, f, Component.translatable(key, (Object[]) args), key);
        return true;
    }

    private static void show(ServerPlayer p, FairyEntity f, Component text, String key) {
        int ticks = Math.min(160, 60 + Language.getInstance().getOrDefault(key).length() * 2);
        ChatterPayload.send(f, text, ticks);
        State st = state(p);
        st.lastLine = p.serverLevel().getGameTime();
        st.shown.addLast(f.getProfileId() + "|" + key);
        while (st.shown.size() > 12) st.shown.removeFirst();
        boolean gibberish = key.contains(".gibberish.");
        f.playSound(gibberish ? FairyCompanion.SOUND_GIGGLE.get() : FairyCompanion.SOUND_HAPPY.get(), 0.35F, 1.4F + f.getRandom().nextFloat() * 0.3F);
        if (gibberish && f.level() instanceof ServerLevel sl) cubicdreams.fairycompanion.entity.FairyFx.particles(sl, ParticleTypes.END_ROD, f.getX(), f.getY() + 0.25, f.getZ(), 4, 0.1, 0.1, 0.1, 0.01);
        if (cubicdreams.fairycompanion.FairyLog.on()) cubicdreams.fairycompanion.FairyLog.log(p, "chatter", "%s says %s", f.getDisplayName().getString(), key);
    }

    /** The six placeholder values (empty where nothing fits). */
    static Component[] args(ServerPlayer p, FairyEntity f, @Nullable FairyEntity other) {
        return args(p, f, other, anyFlower(p), null);
    }

    static Component[] args(ServerPlayer p, FairyEntity f, @Nullable FairyEntity other, @Nullable Component flower, @Nullable Component mob) {
        return args(p, f, other, flower, mob, null);
    }

    /** The seven placeholder values; %7$s is the subject of a moment or memory (a boss, a place, a number of days). */
    public static Component[] args(ServerPlayer p, FairyEntity f, @Nullable FairyEntity other, @Nullable Component flower, @Nullable Component mob, @Nullable Component subject) {
        ServerLevel level = p.serverLevel();
        var biome = level.getBiome(p.blockPosition()).unwrapKey()
                .map(k -> Component.translatable("biome." + k.location().getNamespace() + "." + k.location().getPath())).orElse(Component.empty());
        if (other == null) for (FairyEntity e : FairyManager.all(p)) if (e != f) { other = e; break; }
        ItemStack food = food(p);
        return new Component[]{
                flower == null ? Component.empty() : flower,
                mob == null ? Component.empty() : mob,
                biome,
                other == null ? Component.empty() : other.getDisplayName(),
                p.getDisplayName(),
                food.isEmpty() ? Component.empty() : food.getHoverName(),
                subject == null ? Component.empty() : subject};
    }

    @Nullable
    private static Component flowerNear(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        BlockPos c = p.blockPosition();
        for (BlockPos q : BlockPos.betweenClosed(c.offset(-5, -2, -5), c.offset(5, 2, 5)))
            if (level.getBlockState(q).is(BlockTags.FLOWERS)) return level.getBlockState(q).getBlock().getName();
        return null;
    }

    private static Component anyFlower(ServerPlayer p) {
        List<Holder<Item>> all = new ArrayList<>();
        BuiltInRegistries.ITEM.getTagOrEmpty(ItemTags.FLOWERS).forEach(all::add);
        return all.isEmpty() ? Component.translatable("block.minecraft.poppy") : all.get(p.getRandom().nextInt(all.size())).value().getDescription();
    }

    @Nullable
    private static Mob animalNear(ServerPlayer p) {
        List<Animal> l = p.serverLevel().getEntitiesOfClass(Animal.class, p.getBoundingBox().inflate(8), a -> a.isAlive() && !(a instanceof Enemy));
        if (l.isEmpty()) {
            var allay = p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.animal.allay.Allay.class, p.getBoundingBox().inflate(8));
            return allay.isEmpty() ? null : allay.get(0);
        }
        return l.get(p.getRandom().nextInt(l.size()));
    }

    private static ItemStack food(ServerPlayer p) {
        for (int i = 0; i < 9; i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (s.has(net.minecraft.core.component.DataComponents.FOOD)) return s;
        }
        return ItemStack.EMPTY;
    }

    // ------------------------------------------------------------------ apologies and cheering up (IMPORTANT or more)

    /** After a fizzle or being caught: now and then a short apology (not more than one line every 20 s). */
    public static void sorry(ServerPlayer p, FairyEntity f, boolean caught) {
        if (!important() || !hasChatter(p, f) || p.getRandom().nextInt(caught ? 1 : 4) != 0) return;
        State s = state(p);
        long now = p.serverLevel().getGameTime();
        if (now - s.lastLine < GAP) return;
        say(p, f, caught ? "caught" : "sorry", args(p, f, null));
    }

    /** After a close call (below 40% health, then nothing after you for 5 s): she comes close with hearts and a kind word. */
    private static void cheerCheck(ServerPlayer p, State s, long now) {
        if (!p.isAlive()) { s.lowSince = -1; return; }
        if (p.getHealth() < p.getMaxHealth() * 0.4F) { if (s.lowSince < 0) s.lowSince = now; return; }
        if (s.lowSince < 0 || now - s.lowSince > 1200) { s.lowSince = -1; return; } // only a recent scare
        if (busy(p) || now < s.nextCheer || !important()) return;
        s.lowSince = -1;
        s.nextCheer = now + 6000;
        cheer(p);
    }

    /** One fairy comes over: hearts, a kind word, and if she's happy, now and then a little gift. */
    public static boolean cheer(ServerPlayer p) {
        FairyEntity f = null;
        int best = -1;
        FairyData d = p.getData(FairyCompanion.FAIRY_DATA);
        for (FairyEntity e : FairyManager.all(p)) {
            FairyProfile q = d.profile(e.getProfileId());
            if (q != null && q.has(FairyTree.Ability.CHATTER) && q.happiness() > best) { best = q.happiness(); f = e; }
        }
        if (f == null) return false;
        FairyEntity me = f;
        FairyProfile q = d.profile(me.getProfileId());
        me.startWork(() -> p.getEyePosition().add(p.getLookAngle().scale(0.7)), 80, () -> {
            if (me.level() instanceof ServerLevel sl) cubicdreams.fairycompanion.entity.FairyFx.particles(sl, ParticleTypes.HEART, me.getX(), me.getY() + 0.2, me.getZ(), 4, 0.2, 0.2, 0.2, 0);
            say(p, me, "cheer", args(p, me, null));
            if (q.happiness() >= 50 && p.getRandom().nextBoolean()) {
                ItemStack gift = FairyLife.pickGift(p, me, q, p.getData(FairyCompanion.FAIRY_DATA));
                if (!gift.isEmpty() && !p.getInventory().add(gift)) p.drop(gift, false);
            }
        });
        return true;
    }

    private static boolean hasChatter(ServerPlayer p, FairyEntity f) {
        FairyProfile q = p.getData(FairyCompanion.FAIRY_DATA).profile(f.getProfileId());
        return q != null && q.has(FairyTree.Ability.CHATTER);
    }

    public static long lastLine(ServerPlayer p) { return state(p).lastLine; }

    /** The last lines shown for this player, oldest first, as "profile id|language key". */
    public static List<String> shown(ServerPlayer p) { return new ArrayList<>(state(p).shown); }

    /** The key of the last line shown for this player (0.30.0: the diary keeps the dream), or null. */
    @Nullable
    public static String lastKey(ServerPlayer p) {
        String s = state(p).shown.peekLast();
        return s == null ? null : s.substring(s.indexOf('|') + 1);
    }

    public static void forget(ServerPlayer p) {
        STATES.remove(p.getUUID());
        NEXT.remove(p.getUUID());
        for (UUID k : FairyManager.keys(p)) SAID.remove(k);
    }

    public static void forgetAll() { STATES.clear(); NEXT.clear(); SAID.clear(); POOLS.clear(); }
}
