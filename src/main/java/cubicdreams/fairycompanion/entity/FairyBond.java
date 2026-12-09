package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.Config;
import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.FairyData;
import cubicdreams.fairycompanion.data.FairyProfile;
import cubicdreams.fairycompanion.data.FairyTree;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.level.SleepFinishedTimeEvent;

import javax.annotation.Nullable;
import java.time.LocalDate;
import java.time.MonthDay;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * The bond with your fairy (0.30.0):
 * <ul>
 *   <li><b>B1 milestones</b> at 7, 30, 100 and 365 Minecraft days together: a line, +1 skill point each and a diary entry.
 *       Fairies already past a milestone get it the first time 0.30.0 sees them.</li>
 *   <li><b>B2 likes</b>: a favourite kind of place, a favourite time of day and one gross mob, fixed by her id. +1 happiness a
 *       minute in each favourite; a line now and then; "ew" near the gross mob.</li>
 *   <li><b>B5 dreams</b>: after you sleep through the night, one fairy out tells you her dream (some come from her memories).</li>
 *   <li><b>B6 weather moods</b>: each trait reacts to rain, thunder and snow; happiness moves by 1 at most per spell. A Dreamy
 *       fairy loves rain, so the rain no longer makes her unhappy; a Shy one stays close in a thunderstorm.</li>
 *   <li><b>B7 special dates</b> by the server's calendar: New Year (1 January), Halloween (31 October), midwinter
 *       (21 December) and the anniversary of the day you befriended her.</li>
 * </ul>
 * Spoken lines are chatter (above her head), so they need her chatter switched on and chattiness not OFF.
 */
public final class FairyBond {
    private FairyBond() {}

    // ------------------------------------------------------------------ B1 milestones

    public static final int[] MILESTONES = {7, 30, 100, 365};
    public static final String MILESTONE = "milestone";

    /** Grants every milestone she has reached and not had yet. @return the highest one just reached, or 0. */
    public static int checkMilestones(ServerPlayer p, FairyProfile q) {
        if (!Config.MILESTONES.get()) return 0;
        long days = FairyMemories.days(p, q);
        if (days < 0) return 0;
        int had = parse(q.extra(MILESTONE)), got = 0, points = 0;
        for (int m : MILESTONES) if (days >= m && m > had) { got = m; points++; }
        if (got == 0) return 0;
        int top = got, pts = points;
        FairyManager.updateFairy(p, q.id(), x -> x.addBonusPoints(pts).withExtra(MILESTONE, Integer.toString(top)));
        for (int m : MILESTONES) if (m > had && m <= top) FairyDiary.add(p, q.id(), "milestone", Integer.toString(m));
        p.sendSystemMessage(FairyVoice.msg(q.traitEnum(), "message.cubicdreams_fairy_companion.milestone", FairyManager.displayName(q.name()), top));
        FairyEntity f = FairyManager.entityOf(p, q.id());
        if (f != null) {
            f.jingle();
            if (f.level() instanceof ServerLevel sl) cubicdreams.fairycompanion.entity.FairyFx.particles(sl, ParticleTypes.HEART, f.getX(), f.getY() + 0.3, f.getZ(), 8, 0.3, 0.3, 0.3, 0.02);
            speak(p, f, "milestone_" + top, Component.literal(Integer.toString(top)));
        }
        return top;
    }

    private static int parse(String s) { try { return Integer.parseInt(s); } catch (NumberFormatException e) { return 0; } }

    // ------------------------------------------------------------------ B2 likes

    public static final String PLACE = "like_place", TIME = "like_time", GROSS = "gross";
    /** Kinds of place she can love, by common biome tag. */
    public static final Map<String, TagKey<Biome>> PLACES = new LinkedHashMap<>();
    static {
        PLACES.put("forest", Tags.Biomes.IS_FOREST);
        PLACES.put("flower_forest", Tags.Biomes.IS_FLOWER_FOREST);
        PLACES.put("plains", Tags.Biomes.IS_PLAINS);
        PLACES.put("jungle", Tags.Biomes.IS_JUNGLE);
        PLACES.put("swamp", Tags.Biomes.IS_SWAMP);
        PLACES.put("taiga", Tags.Biomes.IS_TAIGA);
        PLACES.put("savanna", Tags.Biomes.IS_SAVANNA);
        PLACES.put("beach", Tags.Biomes.IS_BEACH);
        PLACES.put("mountain", Tags.Biomes.IS_MOUNTAIN);
        PLACES.put("snowy", Tags.Biomes.IS_SNOWY);
        PLACES.put("lush", Tags.Biomes.IS_LUSH);
        PLACES.put("mushroom", Tags.Biomes.IS_MUSHROOM);
    }
    public static final List<String> TIMES = List.of("morning", "day", "dusk", "night");
    public static final List<String> GROSS_MOBS = List.of("minecraft:zombie", "minecraft:spider", "minecraft:slime", "minecraft:silverfish",
            "minecraft:drowned", "minecraft:cave_spider", "minecraft:magma_cube", "minecraft:phantom", "minecraft:endermite", "minecraft:husk");
    /** Ticks between two lines about her likes (20 minutes), and between two "ew"s (5 minutes). */
    static final long LIKE_WAIT = 24000, GROSS_WAIT = 6000;
    static final double GROSS_RANGE = 8;

    /** Her three likes, picked from her id the first time and saved: place, time of day, gross mob. */
    public static String[] likes(ServerPlayer p, FairyProfile q) {
        if (!q.extra(PLACE).isEmpty()) return new String[]{q.extra(PLACE), q.extra(TIME), q.extra(GROSS)};
        String[] l = pickLikes(q.id());
        FairyManager.updateFairy(p, q.id(), x -> x.withExtra(PLACE, l[0]).withExtra(TIME, l[1]).withExtra(GROSS, l[2]));
        return l;
    }

    public static String[] pickLikes(UUID id) {
        RandomSource r = RandomSource.create(id.getMostSignificantBits() * 31 + id.getLeastSignificantBits() + 7);
        List<String> places = List.copyOf(PLACES.keySet());
        return new String[]{places.get(r.nextInt(places.size())), TIMES.get(r.nextInt(TIMES.size())), GROSS_MOBS.get(r.nextInt(GROSS_MOBS.size()))};
    }

    /** The time of day now: morning 6 to 9, day 9 to 17, dusk 17 to 20, night 20 to 6 (Minecraft clock). */
    public static String timeOfDay(Level level) {
        long t = level.getDayTime() % 24000;
        return t < 3000 ? "morning" : t < 11000 ? "day" : t < 14000 ? "dusk" : t < 23000 ? "night" : "morning";
    }

    public static boolean inPlace(ServerPlayer p, String place) {
        TagKey<Biome> tag = PLACES.get(place);
        return tag != null && p.serverLevel().getBiome(p.blockPosition()).is(tag);
    }

    @Nullable
    public static EntityType<?> grossType(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        return rl == null || !BuiltInRegistries.ENTITY_TYPE.containsKey(rl) ? null : BuiltInRegistries.ENTITY_TYPE.get(rl);
    }

    /** Once a minute: +1 happiness in her favourite kind of place and +1 at her favourite time; now and then she says so. */
    static void likesMinute(ServerPlayer p, FairyEntity f, FairyProfile q, long now) {
        String[] l = likes(p, q);
        boolean place = inPlace(p, l[0]), time = timeOfDay(p.level()).equals(l[1]) && p.level().dimension() == Level.OVERWORLD;
        int joy = (place ? 1 : 0) + (time ? 1 : 0);
        if (joy == 0) return;
        FairyManager.updateFairy(p, q.id(), x -> x.withHappiness(Math.min(100, x.happiness() + joy)));
        if (!q.ready("like_said", now) || FairyChatter.busy(p) || p.getRandom().nextInt(4) != 0) return;
        boolean ok = place ? speak(p, f, "like_place", Component.translatable("like.cubicdreams_fairy_companion.place." + l[0]))
                : speak(p, f, "like_time_" + l[1], null);
        if (ok) FairyManager.updateFairy(p, q.id(), x -> x.withTimer("like_said", now + LIKE_WAIT));
    }

    /** "Ew!": the first fairy out who finds a mob within 8 blocks gross says so, at most every 5 minutes each. */
    static void grossCheck(ServerPlayer p, long now) {
        FairyData d = p.getData(FairyCompanion.FAIRY_DATA);
        for (FairyEntity f : FairyManager.all(p)) {
            FairyProfile q = d.profile(f.getProfileId());
            if (q == null || !q.ready("gross_said", now)) continue;
            EntityType<?> t = grossType(likes(p, q)[2]);
            if (t == null) continue;
            List<LivingEntity> near = p.serverLevel().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(GROSS_RANGE), e -> e.isAlive() && e.getType() == t);
            if (near.isEmpty()) continue;
            if (speakMob(p, f, "gross", near.get(0).getType().getDescription())) {
                FairyManager.updateFairy(p, q.id(), x -> x.withTimer("gross_said", now + GROSS_WAIT));
                return;
            }
        }
    }

    // ------------------------------------------------------------------ B5 dreams

    private static final class State {
        long dreamAt = -1;
        final Map<UUID, String> weather = new HashMap<>();
        long nextPal;
    }
    private static final Map<UUID, State> STATES = new HashMap<>();
    static State state(ServerPlayer p) { return STATES.computeIfAbsent(p.getUUID(), k -> new State()); }
    static long nextPal(ServerPlayer p) { return state(p).nextPal; }
    static void nextPal(ServerPlayer p, long at) { state(p).nextPal = at; }

    /** You slept through the night: a dream in 5 seconds. */
    public static void sleptThrough(ServerPlayer p) {
        if (Config.DREAMS.get()) state(p).dreamAt = p.serverLevel().getGameTime() + 100;
    }

    /** One fairy out tells a dream: one in three times about a place you've been or a boss you beat together. */
    public static boolean dream(ServerPlayer p) {
        FairyEntity f = FairyMoments.speaker(p, null);
        if (f == null || !FairyChatter.important()) return false;
        FairyProfile q = p.getData(FairyCompanion.FAIRY_DATA).profile(f.getProfileId());
        if (q == null) return false;
        String pool = "dream";
        Component subject = null;
        if (p.getRandom().nextInt(3) == 0) {
            String boss = q.extra(FairyMemories.BOSS), met = q.extra(FairyMemories.MET_BIOME);
            ResourceLocation rl = boss.isEmpty() ? null : ResourceLocation.tryParse(boss);
            if (rl != null && BuiltInRegistries.ENTITY_TYPE.containsKey(rl) && p.getRandom().nextBoolean()) {
                pool = "dream_boss";
                subject = BuiltInRegistries.ENTITY_TYPE.get(rl).getDescription();
            } else if (!met.isEmpty()) {
                pool = "dream_place";
                subject = Component.translatable(met);
            }
        }
        Component[] args = FairyChatter.args(p, f, null, null, null, subject);
        if (!FairyChatter.say(p, f, pool, args)) return false;
        String said = FairyChatter.lastKey(p);
        if (said != null) FairyDiary.add(p, q.id(), "dream", Component.translatable(said, (Object[]) args).getString()); // the dream as she told it
        return true;
    }

    // ------------------------------------------------------------------ B6 weather moods

    /** The weather where she is: thunder, rain, snow or clear. */
    public static String weather(FairyEntity f) {
        Level level = f.level();
        BlockPos pos = f.blockPosition();
        if (!level.isRaining() || !level.canSeeSky(pos)) return "clear";
        Holder<Biome> b = level.getBiome(pos);
        if (b.value().getPrecipitationAt(pos) == Biome.Precipitation.SNOW) return "snow";
        if (b.value().getPrecipitationAt(pos) == Biome.Precipitation.NONE) return "clear";
        return level.isThundering() ? "thunder" : "rain";
    }

    /** Happiness by trait and weather: at most 1 up or down per spell. */
    public static int weatherJoy(FairyProfile.Trait t, String w) {
        return switch (w) {
            case "rain" -> t == FairyProfile.Trait.DREAMY ? 1 : t == FairyProfile.Trait.DILIGENT ? -1 : 0;
            case "thunder" -> t == FairyProfile.Trait.BOLD ? 1 : t == FairyProfile.Trait.SHY ? -1 : 0;
            case "snow" -> t == FairyProfile.Trait.CHEEKY || t == FairyProfile.Trait.DREAMY ? 1 : t == FairyProfile.Trait.DILIGENT ? -1 : 0;
            default -> 0;
        };
    }

    /** A Dreamy fairy loves the rain: it doesn't make her unhappy (FairyManager's minute check asks). */
    public static boolean lovesRain(FairyProfile q) { return Config.WEATHER_MOODS.get() && q.traitEnum() == FairyProfile.Trait.DREAMY; }

    /** A Shy fairy stays close in a thunderstorm: her follow distance is halved. */
    public static double followScale(FairyEntity f) {
        return Config.WEATHER_MOODS.get() && f.trait() == FairyProfile.Trait.SHY && f.level().isThundering() && weather(f).equals("thunder") ? 0.5 : 1;
    }

    /** A new spell of weather where she is: her trait's reaction (a line and up to 1 happiness), once per spell. */
    static void weatherCheck(ServerPlayer p, FairyEntity f, FairyProfile q) {
        State s = state(p);
        String w = weather(f), was = s.weather.put(q.id(), w);
        if (was == null || w.equals(was) || w.equals("clear")) return;
        int joy = weatherJoy(q.traitEnum(), w);
        if (joy != 0) FairyManager.updateFairy(p, q.id(), x -> x.withHappiness(Math.max(0, Math.min(100, x.happiness() + joy))));
        if (!FairyChatter.busy(p)) speak(p, f, "weather_" + w + "_" + q.traitEnum().key(), null);
    }

    // ------------------------------------------------------------------ B7 special dates

    /** Today by the server's clock (tests replace it). */
    public static Supplier<LocalDate> TODAY = LocalDate::now;
    public static final String MET_DATE = "met_date", DATE_SAID = "date_said";
    static final MonthDay NEW_YEAR = MonthDay.of(1, 1), HALLOWEEN = MonthDay.of(10, 31), MIDWINTER = MonthDay.of(12, 21);

    /** The special date today for her: "anniversary", "newyear", "halloween", "midwinter", or null. */
    @Nullable
    public static String specialDate(FairyProfile q, LocalDate today) {
        try {
            LocalDate met = LocalDate.parse(q.extra(MET_DATE));
            if (met.getMonth() == today.getMonth() && met.getDayOfMonth() == today.getDayOfMonth() && today.getYear() > met.getYear()) return "anniversary";
        } catch (java.time.format.DateTimeParseException ignored) {}
        MonthDay md = MonthDay.from(today);
        return md.equals(NEW_YEAR) ? "newyear" : md.equals(HALLOWEEN) ? "halloween" : md.equals(MIDWINTER) ? "midwinter" : null;
    }

    /** Once per real day and fairy: her line for today's special date, if there is one. */
    static void dateCheck(ServerPlayer p, FairyEntity f, FairyProfile q) {
        if (!Config.SPECIAL_DATES.get()) return;
        LocalDate today = TODAY.get();
        if (q.extra(MET_DATE).isEmpty()) { FairyManager.updateFairy(p, q.id(), x -> x.withExtra(MET_DATE, today.toString())); return; }
        if (q.extra(DATE_SAID).equals(today.toString())) return;
        String kind = specialDate(q, today);
        if (kind == null || FairyChatter.busy(p)) return;
        int years = today.getYear() - parseYear(q.extra(MET_DATE));
        String pool = kind.equals("anniversary") && years > 1 ? "date_anniversary_more" : "date_" + kind;
        if (!speak(p, f, pool, kind.equals("anniversary") ? Component.literal(Integer.toString(years)) : null)) return;
        FairyManager.updateFairy(p, q.id(), x -> x.withExtra(DATE_SAID, today.toString()));
        FairyDiary.add(p, q.id(), "date", "#date.cubicdreams_fairy_companion." + kind);
    }

    private static int parseYear(String iso) { try { return LocalDate.parse(iso).getYear(); } catch (Exception e) { return TODAY.get().getYear(); } }

    // ------------------------------------------------------------------ the ticks

    /** Once a second per player; most checks once a minute. */
    public static void tickSecond(ServerPlayer p) {
        FairyData d = p.getData(FairyCompanion.FAIRY_DATA);
        if (d.roster().isEmpty()) return;
        long now = p.server.overworld().getGameTime();
        State s = state(p);
        if (s.dreamAt >= 0 && now >= s.dreamAt) { s.dreamAt = -1; if (!p.isSleeping()) dream(p); }
        if (Config.LIKES.get() && p.tickCount % 100 < 20) grossCheck(p, now);
        if (p.tickCount % 1200 >= 20) return;
        for (FairyProfile q : d.roster()) {
            FairyMemories.ensureCounting(p, q);
            FairyProfile cur = p.getData(FairyCompanion.FAIRY_DATA).profile(q.id());
            if (cur != null) checkMilestones(p, cur);
        }
        for (FairyEntity f : FairyManager.all(p)) {
            FairyProfile q = p.getData(FairyCompanion.FAIRY_DATA).profile(f.getProfileId());
            if (q == null) continue;
            if (Config.LIKES.get()) likesMinute(p, f, q, now);
            if (Config.WEATHER_MOODS.get()) weatherCheck(p, f, q);
            q = p.getData(FairyCompanion.FAIRY_DATA).profile(f.getProfileId());
            if (q != null) dateCheck(p, f, q);
        }
        FairyPals.minute(p);
    }

    // ------------------------------------------------------------------ speaking

    /** Says a line from {@code pool} (her trait's version when there is one) if her chatter is on and she's free to talk. */
    static boolean speak(ServerPlayer p, FairyEntity f, String pool, @Nullable Component subject) {
        return mayTalk(p, f) && FairyChatter.say(p, f, pool, FairyChatter.args(p, f, null, null, null, subject));
    }

    static boolean speakMob(ServerPlayer p, FairyEntity f, String pool, Component mob) {
        return mayTalk(p, f) && FairyChatter.say(p, f, pool, FairyChatter.args(p, f, null, null, mob, null));
    }

    static boolean mayTalk(ServerPlayer p, FairyEntity f) {
        if (!FairyChatter.important()) return false;
        FairyProfile q = p.getData(FairyCompanion.FAIRY_DATA).profile(f.getProfileId());
        return q != null && q.has(FairyTree.Ability.CHATTER) && !f.isSulking() && !f.isStopped() && !FairyFocus.hiding(q)
                && !(cubicdreams.fairycompanion.Config.FOCUS_VISIBLE.get() && FairyFocus.on(q)); // 0.31.0 (T5)
    }

    public static void registerEvents(IEventBus bus) {
        bus.addListener((SleepFinishedTimeEvent e) -> {
            if (!(e.getLevel() instanceof ServerLevel sl)) return;
            for (ServerPlayer sp : sl.players()) if (sp.isSleeping()) sleptThrough(sp);
        });
    }

    public static void forget(ServerPlayer p) { STATES.remove(p.getUUID()); }
    public static void forgetAll() { STATES.clear(); }
}
