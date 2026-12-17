package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.Config;
import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.FairyData;
import cubicdreams.fairycompanion.data.FairyProfile;
import cubicdreams.fairycompanion.data.FairyTree;
import cubicdreams.fairycompanion.net.HighlightPayload;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Her nemesis and her courage against the dark (0.37.0; replaces 0.36.0's fear of her nemesis).
 * <p><b>Nemesis:</b> one monster she hates, picked at random from every non-boss monster (modded too) when you befriend
 * her; it never changes. She senses it (24 blocks, or her Combat tier's range) and says where, huffs at it, goes for it
 * first, hits it {@link Config#ARCH_DAMAGE} harder with pokes and sparks, and is happy when it dies.
 * <p><b>Dreads</b> ({@code cubicdreams_fairy_companion:dreads}) frighten fairies; one courage meter per fairy, against all of them:
 * <ul>
 *   <li><b>Scared</b> (start): warns you, trembles, darts away within 6 blocks, but still sneaks in a small poke about every
 *       5 s while it's after you.</li>
 *   <li><b>Wary</b> ({@link Config#COURAGE_WARY} dread kills): pokes normally; it glows and is slowed while close.</li>
 *   <li><b>Brave</b> ({@link Config#COURAGE_BRAVE}): fights it fully and goes for it first.</li>
 *   <li><b>Seasoned</b> ({@link Config#COURAGE_SEASONED}): pokes and sparks 25% stronger against dreads.</li>
 * </ul>
 * A dread killed in a fight you or she took part in, with her within 32 blocks, is one kill. When a dread kills you she
 * loses courage ({@link #setback}). Rally (Combat 4) makes her one stage braver for 10 s. If her nemesis is a dread, she
 * fears it like any dread, and her hate only shows once she's Brave.
 * <p>Warnings (0.37.0): once per monster while it stays around, plus once more when a dread or her nemesis comes close.
 */
public final class FairyArch {
    public static final TagKey<EntityType<?>> DREADS = TagKey.create(Registries.ENTITY_TYPE, FairyCompanion.id("dreads"));
    public static final TagKey<EntityType<?>> NEVER_DREAD = TagKey.create(Registries.ENTITY_TYPE, FairyCompanion.id("never_dread"));
    private static final int GLOW_TICKS = 40, FLEE = 6, CLOSE = 16;
    /** How long a monster must be gone before she warns about it again. */
    private static final long FORGET = 600;
    /** Scared: a small poke at a dread at most every 5 s. */
    public static final long TIMID_POKE = 100;
    /** Rally: 10 s, at most every 2 minutes. */
    public static final long RALLY_TICKS = 200, RALLY_WAIT = 2400;
    /** Per player and monster ("player/mob"): {last sensed, warned close (0/1)}. */
    private static final Map<String, long[]> SEEN = new HashMap<>();
    /** Per player: when she last apologised for darting away. */
    private static final Map<UUID, Long> SORRY = new HashMap<>();

    public enum Stage {
        SCARED, WARY, BRAVE, SEASONED;
        public String key() { return name().toLowerCase(java.util.Locale.ROOT); }
        Stage up() { return this == SEASONED ? this : values()[ordinal() + 1]; }
        Stage down(int n) { return values()[Math.max(0, ordinal() - n)]; }
        public boolean atLeast(Stage s) { return ordinal() >= s.ordinal(); }
    }

    private FairyArch() {}

    // ------------------------------------------------------------------ nemesis

    /** The fairy's nemesis, or null if none is set yet (or the type no longer exists). */
    @Nullable
    public static EntityType<?> enemy(FairyProfile f) {
        ResourceLocation id = ResourceLocation.tryParse(f.extra("enemy"));
        return id == null ? null : BuiltInRegistries.ENTITY_TYPE.getOptional(id).orElse(null);
    }

    public static boolean isEnemy(FairyProfile f, Entity e) {
        EntityType<?> t = enemy(f);
        return t != null && e.getType() == t;
    }

    /** Her hate shows: it's her nemesis, and if it's a dread, she's brave enough against dreads. */
    public static boolean hates(FairyProfile f, Entity e, long now) {
        return isEnemy(f, e) && (!isDread(e) || acting(f, now).atLeast(Stage.BRAVE));
    }

    /** The first nemesis for a newly befriended fairy. */
    public static FairyProfile firstEnemy(FairyProfile f, net.minecraft.util.RandomSource random) {
        return f.withExtra("enemy", randomEnemy(random));
    }

    /** 0.38.0 (review topic 12): her nemesis comes from the place you befriended her. */
    public static FairyProfile firstEnemy(FairyProfile f, net.minecraft.server.level.ServerLevel level, net.minecraft.core.BlockPos at, net.minecraft.util.RandomSource random) {
        return f.withExtra("enemy", homeEnemy(level, at, random));
    }

    /**
     * 0.38.0 (review topic 12): a monster that can really spawn where she was befriended: the live monster spawn list of
     * that biome (with every mod's additions), weighted like the spawns, never a boss or a never_target one. If that biome
     * has none (a mushroom field), any biome of the dimension; if still none, any monster (0.37.0 rule).
 */
    public static String homeEnemy(net.minecraft.server.level.ServerLevel level, net.minecraft.core.BlockPos at, net.minecraft.util.RandomSource random) {
        String id = fromSpawns(java.util.List.of(level.getBiome(at)), random);
        if (id == null) id = fromSpawns(new java.util.ArrayList<>(level.getChunkSource().getGenerator().getBiomeSource().possibleBiomes()), random);
        return id != null ? id : randomEnemy(random);
    }

    @javax.annotation.Nullable
    private static String fromSpawns(java.util.List<net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome>> biomes, net.minecraft.util.RandomSource random) {
        java.util.List<net.minecraft.world.level.biome.MobSpawnSettings.SpawnerData> l = new java.util.ArrayList<>();
        for (var b : biomes)
            for (var s : b.value().getMobSettings().getMobs(MobCategory.MONSTER).unwrap()) if (allowed(s.type)) l.add(s);
        if (l.isEmpty()) return null;
        int total = 0;
        for (var s : l) total += Math.max(1, s.getWeight().asInt());
        int roll = random.nextInt(total);
        for (var s : l) { roll -= Math.max(1, s.getWeight().asInt()); if (roll < 0) return BuiltInRegistries.ENTITY_TYPE.getKey(s.type).toString(); }
        return BuiltInRegistries.ENTITY_TYPE.getKey(l.get(0).type).toString();
    }

    /** 0.37.0: any monster may be her nemesis (modded too, never a boss or a never_target one); zombie if none. */
    public static String randomEnemy(net.minecraft.util.RandomSource random) {
        java.util.List<EntityType<?>> all = BuiltInRegistries.ENTITY_TYPE.stream().filter(FairyArch::allowed).toList();
        return BuiltInRegistries.ENTITY_TYPE.getKey(all.isEmpty() ? EntityType.ZOMBIE : all.get(random.nextInt(all.size()))).toString();
    }

    /** Whether a type may be a nemesis: a monster, not a boss. */
    public static boolean allowed(EntityType<?> t) {
        return t.getCategory() == MobCategory.MONSTER && !t.is(Tags.EntityTypes.BOSSES) && !t.is(FairyCombat.NEVER_TARGET);
    }

    // ------------------------------------------------------------------ courage against dreads

    public static boolean isDread(Entity e) { return Config.DREADS.get() && e.getType().is(DREADS) && !e.getType().is(NEVER_DREAD); }

    /** Dreads killed with her (0.37.0; 0.36.0's "courage" against her nemesis is left behind unread). */
    public static int courage(FairyProfile f) {
        try { return Math.max(0, Integer.parseInt(f.extra("dreadcourage"))); } catch (NumberFormatException e) { return 0; }
    }

    /** Kills at which a stage starts. */
    public static int start(Stage s) {
        return switch (s) {
            case SCARED -> 0;
            case WARY -> Config.COURAGE_WARY.get();
            case BRAVE -> Math.max(Config.COURAGE_WARY.get(), Config.COURAGE_BRAVE.get());
            case SEASONED -> Config.COURAGE_SEASONED.get() <= 0 ? Integer.MAX_VALUE : Math.max(start(Stage.BRAVE), Config.COURAGE_SEASONED.get());
        };
    }

    public static Stage stageOf(int kills) {
        if (kills >= start(Stage.SEASONED)) return Stage.SEASONED;
        if (kills >= start(Stage.BRAVE)) return Stage.BRAVE;
        if (kills >= start(Stage.WARY)) return Stage.WARY;
        return Stage.SCARED;
    }

    public static Stage stage(FairyProfile f) { return stageOf(courage(f)); }

    public static boolean rallying(FairyProfile f, long now) { return f.timer("rallyuntil") > now; }

    /** How she acts against dreads now: one stage braver while she rallies. */
    public static Stage acting(FairyProfile f, long now) { Stage s = stage(f); return rallying(f, now) ? s.up() : s; }

    /** Monsters she doesn't go for on her own: a dread while she's Scared (she still sneaks in a poke, see {@link #check}). */
    public static boolean avoids(FairyProfile f, Entity e, long now) { return isDread(e) && acting(f, now) == Stage.SCARED; }

    /** Wary of this dread: pokes only, no sparks, hexes, throws or Wild Magic. */
    public static boolean timid(FairyProfile f, Entity e, long now) { return isDread(e) && acting(f, now) == Stage.WARY; }

    /** Brave enough to go for this dread first. */
    public static boolean braveAgainst(FairyProfile f, Entity e, long now) { return isDread(e) && acting(f, now).atLeast(Stage.BRAVE); }

    /** Her damage multiplier against this monster: her nemesis, a dread once she's Seasoned, and Rally. */
    public static float mult(FairyProfile f, Entity e, long now) {
        float m = hates(f, e, now) ? Config.ARCH_DAMAGE.get().floatValue() : 1F;
        if (isDread(e) && acting(f, now) == Stage.SEASONED) m *= 1.25F;
        return rallying(f, now) ? m * 1.25F : m;
    }

    // ------------------------------------------------------------------ once a second

    /** Once a second for each fairy out: gives her a nemesis if she has none, Rally, dreads, her nemesis. */
    public static void check(ServerPlayer p) {
        FairyEntity f = FairyManager.get(p);
        FairyData d = p.getData(FairyCompanion.FAIRY_DATA);
        FairyProfile prof = d.leaderProfile();
        if (f == null || prof == null) return;
        if (enemy(prof) == null) {
            String id = homeEnemy(p.serverLevel(), p.blockPosition(), p.getRandom());
            FairyManager.updateFairy(p, prof.id(), q -> q.withExtra("enemy", id));
            return;
        }
        if (!Config.COMBAT.get() || f.isStopped() || FairyFocus.hiding(prof)) return;
        long now = p.level().getGameTime();
        if (rally(p, f, prof, now)) prof = p.getData(FairyCompanion.FAIRY_DATA).leaderProfile();
        if (prof == null) return;
        if (SEEN.size() > 512) SEEN.values().removeIf(v -> now - v[0] > FORGET);
        boolean warned = dreads(p, f, prof, now);
        nemesis(p, f, prof, now, warned); // 1.3.1 (self-test in ATM10): a dread's warning isn't overwritten in the same second
    }

    /** Rally (Combat 4): when you drop below a third of your health in a fight, she pushes through her fear for 10 s. */
    private static boolean rally(ServerPlayer p, FairyEntity f, FairyProfile prof, long now) {
        if (!prof.has(FairyTree.Ability.RALLY) || !prof.ready("rally", now) || p.getHealth() >= p.getMaxHealth() / 3
                || p.getLastHurtByMob() == null || p.tickCount - p.getLastHurtByMobTimestamp() > 200) return false;
        FairyManager.updateFairy(p, prof.id(), q -> q.withTimer("rallyuntil", now + RALLY_TICKS).withTimer("rally", now + RALLY_WAIT));
        f.react(FairyEntity.Reaction.LEVEL_UP);
        if (f.level() instanceof ServerLevel sl)
            FairyFx.particles(sl, ParticleTypes.ENCHANTED_HIT, f.getX(), f.getY() + 0.3, f.getZ(), 12, 0.3, 0.3, 0.3, 0.1);
        return true;
    }

    /** The nearest living monster of a kind within r blocks of the player, and its squared distance. */
    private record Near(@Nullable Mob mob, double distSq) {}

    private static Near nearest(ServerPlayer p, int r, java.util.function.Predicate<Mob> which) {
        Mob best = null;
        double bd = Double.MAX_VALUE;
        // 1.0.5 ( while at home): not more than senseHeight above or below you, unless it's after you
        int up = Config.SENSE_HEIGHT.get();
        for (Mob m : p.level().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(r), e -> e.isAlive() && which.test(e)
                && (Math.abs(e.getY() - p.getY()) <= up || FairyManager.isHostileTo(e, p)))) {
            double dd = m.distanceToSqr(p);
            if (dd <= (double) r * r && dd < bd) { bd = dd; best = m; }
        }
        return new Near(best, bd);
    }

    /**
     * 0.37.0 (): true the first time she senses this monster, and once more when it first comes
     * close; never again while it stays around. Gone for 30 s, it's forgotten.
 */
    static boolean warnOnce(ServerPlayer p, Mob m, long now, boolean close) {
        String k = p.getUUID() + "/" + m.getUUID();
        long[] v = SEEN.get(k);
        if (v == null || now - v[0] > FORGET) { SEEN.put(k, new long[]{now, close ? 1 : 0}); return true; }
        v[0] = now;
        if (close && v[1] == 0) { v[1] = 1; return true; }
        return false;
    }

    /** Wary (and Rally near a dread): it glows and is slowed while it's close and in sight. */
    private static void markAndSlow(ServerPlayer p, FairyEntity f, Mob m, double distSq) {
        if (distSq > CLOSE * CLOSE || !(f.hasLineOfSight(m) || p.hasLineOfSight(m))) return;
        HighlightPayload.sendEntities(p, FairyEntity.ALERT_MONSTER, GLOW_TICKS, java.util.List.of(m.getId()));
        m.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 0, false, true));
    }

    /** Scared: trembles while it's close, darts away (and says sorry, at most every 30 s) when it's within 6 blocks. */
    private static void tremble(ServerPlayer p, FairyEntity f, Mob m, double distSq, long now) {
        if (distSq > CLOSE * CLOSE) return;
        boolean flee = m.distanceToSqr(f) < FLEE * FLEE;
        f.frightened(m.position(), flee);
        if (f.level() instanceof ServerLevel sl) FairyFx.particles(sl, ParticleTypes.SPLASH, f.getX(), f.getY() + 0.3, f.getZ(), 3, 0.15, 0.1, 0.15, 0);
        if (!flee) return;
        UUID key = FairyManager.key(p);
        Long at = SORRY.get(key);
        if (at != null && now - at < FORGET) return;
        SORRY.put(key, now);
        p.displayClientMessage(FairyVoice.msg(f, "message.cubicdreams_fairy_companion.arch.flee", f.getDisplayName(), m.getType().getDescription()), true);
    }

    /**
     * Scared, but never useless (0.37.0): while a dread is after you and she's
     * within 16 blocks of it, a small poke every 5 s, then she zips back.
 */
    private static void timidPoke(ServerPlayer p, FairyEntity f, FairyProfile prof, Mob m, long now) {
        if (!prof.has(FairyTree.Ability.PESTER) || !prof.ready("timidpoke", now) || m.getTarget() != p || m.distanceToSqr(f) > CLOSE * CLOSE) return;
        if (m.getHealth() <= m.getMaxHealth() * 0.25F) return; // never the killing blow, like every poke
        int tier = Math.max(1, prof.tier(FairyTree.Branch.COMBAT));
        float dmg = Math.min(Config.POKE_DAMAGE.get().floatValue() * (1 + 0.25F * (tier - 1)) * mult(prof, m, now), m.getHealth() - m.getMaxHealth() * 0.25F);
        FairyManager.updateFairy(p, prof.id(), q -> q.withTimer("timidpoke", now + TIMID_POKE));
        var keep = m.getDeltaMovement();
        if (dmg > 0 && m.hurt(p.serverLevel().damageSources().indirectMagic(f, p), dmg)) {
            m.setDeltaMovement(keep);
            f.castOn(m, FairyEntity.Spell.POKE);
        }
        f.frightened(m.position(), true);
    }

    private static Component where(ServerPlayer p, FairyEntity f, String key, boolean urgent, Mob m, double distSq) {
        return FairyVoice.warn(f, key, urgent, f.getDisplayName(), m.getType().getDescription(),
                Component.translatable("message.cubicdreams_fairy_companion.dir." + direction(p, m)), (int) Math.sqrt(distSq));
    }

    /** Dreads: what she does depends on her courage. */
    /** @return true if she warned about it just now. */
    private static boolean dreads(ServerPlayer p, FairyEntity f, FairyProfile prof, long now) {
        Near dread = nearest(p, Config.DREAD_SENSE.get(), FairyArch::isDread);
        Mob m = dread.mob();
        if (m == null) return false;
        boolean close = dread.distSq() <= CLOSE * CLOSE;
        Stage s = acting(prof, now);
        String key = switch (s) {
            case SCARED -> { tremble(p, f, m, dread.distSq(), now); timidPoke(p, f, prof, m, now); yield "message.cubicdreams_fairy_companion.dread"; } // FairyVoice.warn family
            case WARY -> { markAndSlow(p, f, m, dread.distSq()); yield "message.cubicdreams_fairy_companion.arch.wary"; } // FairyVoice.warn family
            default -> "message.cubicdreams_fairy_companion.dread.brave"; // FairyVoice.warn family
        };
        if (!warnOnce(p, m, now, close)) return false;
        if (s.atLeast(Stage.BRAVE)) fume(f);
        else f.playSound(FairyCompanion.SOUND_ALERT.get(), 1.0F, close ? 1.9F : 1.4F);
        p.displayClientMessage(where(p, f, key, close, m, dread.distSq()), true);
        return true;
    }

    /** Her nemesis: she hates it. A dread nemesis is left to {@link #dreads} until she's Brave. */
    private static void nemesis(ServerPlayer p, FairyEntity f, FairyProfile prof, long now, boolean warned) {
        int tier = prof.tier(FairyTree.Branch.COMBAT);
        int r = tier >= 1 ? (int) Config.byTier(Config.ARCH_SENSE.get(), tier) : 24;
        EntityType<?> type = enemy(prof);
        Near n = nearest(p, r, e -> e.getType() == type);
        Mob m = n.mob();
        if (m == null || !hates(prof, m, now)) return;
        boolean close = n.distSq() <= CLOSE * CLOSE;
        if (close && now % 60 < 20) fume(f);
        if (tier >= 3 && (f.hasLineOfSight(m) || p.hasLineOfSight(m)))
            HighlightPayload.sendEntities(p, FairyEntity.ALERT_MONSTER, GLOW_TICKS, java.util.List.of(m.getId()));
        if (warned || !warnOnce(p, m, now, close)) return; // after a dread's warning, the nemesis waits for the next second
        fume(f);
        p.displayClientMessage(where(p, f, "message.cubicdreams_fairy_companion.arch.sensed", close, m, n.distSq()), true); // a FairyVoice.warn family
    }

    /** Where the monster is, seen from the player: ahead, behind, left, right, above or below. */
    static String direction(ServerPlayer p, Entity e) {
        Vec3 to = e.position().subtract(p.position());
        double flat = Math.hypot(to.x, to.z);
        if (Math.abs(to.y) > 6 && Math.abs(to.y) > flat) return to.y > 0 ? "above" : "below";
        Vec3 look = p.getViewVector(1F).multiply(1, 0, 1).normalize();
        Vec3 dir = new Vec3(to.x, 0, to.z).normalize();
        double dot = look.dot(dir), cross = look.x * dir.z - look.z * dir.x;
        if (dot > 0.7) return "ahead";
        if (dot < -0.7) return "behind";
        return cross > 0 ? "right" : "left";
    }

    /** Angry little puffs and a huff (0.35.0: her own allay voice; it was a cat hiss). */
    static void fume(FairyEntity f) {
        if (!(f.level() instanceof ServerLevel sl)) return;
        FairyFx.particles(sl, ParticleTypes.ANGRY_VILLAGER, f.getX(), f.getY() + 0.4, f.getZ(), 2, 0.2, 0.1, 0.2, 0);
        FairyFx.particles(sl, ParticleTypes.SMOKE, f.getX(), f.getY() + 0.2, f.getZ(), 4, 0.1, 0.1, 0.1, 0.01);
        f.level().playSound(null, f.getX(), f.getY(), f.getZ(), FairyCompanion.SOUND_HUFF.get(), SoundSource.NEUTRAL, 1.0F, 1.0F);
    }

    // ------------------------------------------------------------------ deaths

    /** A monster died: joy for every fairy out whose nemesis it was, a dread kill for every fairy out near a dead dread. */
    static void died(LivingEntity dead, net.minecraft.world.damagesource.DamageSource src) {
        if (!(dead.level() instanceof ServerLevel level)) return;
        boolean dread = isDread(dead);
        for (ServerPlayer p : level.players()) {
            if (p.distanceToSqr(dead) > 64 * 64) continue;
            Entity by = src.getEntity();
            boolean tookPart = by == p || by instanceof FairyEntity fe && p.getUUID().equals(fe.getOwnerId())
                    || dead.getLastHurtByMob() == p || dead instanceof Mob mob && mob.getTarget() == p;
            if (!tookPart) continue;
            long now = p.server.overworld().getGameTime();
            for (FairyEntity f : FairyManager.all(p)) {
                FairyProfile q = p.getData(FairyCompanion.FAIRY_DATA).profile(f.getProfileId());
                if (q == null || f.distanceToSqr(dead) > 32 * 32) continue;
                if (isEnemy(q, dead) && (!dread || stage(q).atLeast(Stage.BRAVE))) joy(p, f, q, dead, now);
                if (dread) countKill(p, f, q, dead);
            }
        }
    }

    /** Her nemesis is gone: a big burst of happiness (at most every few minutes) or a small one. */
    private static void joy(ServerPlayer p, FairyEntity f, FairyProfile q, LivingEntity dead, long now) {
        boolean big = q.ready("archjoy", now);
        int joy = big ? Config.ARCH_JOY.get() : Config.ARCH_JOY_SMALL.get();
        FairyManager.updateFairy(p, q.id(), x -> {
            FairyProfile n = x.withHappiness(Math.min(100, x.happiness() + joy));
            return big ? n.withTimer("archjoy", now + Config.ARCH_JOY_MINUTES.get() * 1200L) : n;
        });
        f.react(FairyEntity.Reaction.LEVEL_UP);
        if (!big) return;
        f.level().playSound(null, f.getX(), f.getY(), f.getZ(), SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.NEUTRAL, 0.7F, 1.5F);
        f.level().playSound(null, f.getX(), f.getY(), f.getZ(), SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.NEUTRAL, 0.7F, 2.0F);
        p.displayClientMessage(FairyVoice.msg(f, "message.cubicdreams_fairy_companion.arch.defeated", f.getDisplayName(), dead.getType().getDescription()), true);
    }

    /** A dread killed with her: one more for her courage, and a moment when she reaches a new stage. */
    static void countKill(ServerPlayer p, FairyEntity f, FairyProfile q, LivingEntity dead) {
        int before = courage(q), after = before + 1;
        Stage was = stageOf(before), is = stageOf(after);
        FairyManager.updateFairy(p, q.id(), x -> x.withExtra("dreadcourage", Integer.toString(after)));
        if (is == was) return;
        p.sendSystemMessage(FairyVoice.msg(f, "message.cubicdreams_fairy_companion.arch.stage." + is.key(), f.getDisplayName(), dead.getType().getDescription()));
        f.level().playSound(null, f.getX(), f.getY(), f.getZ(), SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.NEUTRAL, 0.8F, 1.0F);
        if (f.level() instanceof ServerLevel sl)
            FairyFx.particles(sl, is == Stage.SEASONED ? ParticleTypes.TOTEM_OF_UNDYING : ParticleTypes.HAPPY_VILLAGER,
                    f.getX(), f.getY() + 0.3, f.getZ(), 20, 0.3, 0.3, 0.3, 0.2);
    }

    /**
     * A dread killed you (0.36.0): every fairy out loses courage by her trait. Most drop two stages, a Shy fairy falls
     * back to Scared, a Bold one drops one; her kills go back to the start of her new stage.
 */
    public static void setback(ServerPlayer p, @Nullable Entity killer) {
        if (!Config.COURAGE_SETBACKS.get() || killer == null || !isDread(killer)) return;
        FairyData d = p.getData(FairyCompanion.FAIRY_DATA);
        for (FairyProfile q : d.outProfiles()) {
            int kills = courage(q);
            Stage s = stageOf(kills);
            Stage to = switch (q.traitEnum()) {
                case SHY -> Stage.SCARED;
                case BOLD -> s.down(1);
                default -> s.down(2);
            };
            int now = start(to);
            if (now >= kills) continue; // nothing to lose
            FairyManager.updateFairy(p, q.id(), x -> x.withExtra("dreadcourage", Integer.toString(now)));
            p.sendSystemMessage(FairyVoice.msg(q.traitEnum(), "message.cubicdreams_fairy_companion.arch.setback", FairyManager.displayName(q.name()),
                    killer.getType().getDescription(), Component.translatable("nemesis_stage.cubicdreams_fairy_companion." + to.key())));
        }
    }

    /** 0.40.0 (sweep): game times from one world mean nothing in the next (single player switches worlds). */
    public static void forgetAll() { SORRY.clear(); SEEN.clear(); }

    public static void forget(UUID key) { SORRY.remove(key); SEEN.keySet().removeIf(k -> k.startsWith(key + "/")); }

    public static void registerEvents(IEventBus bus) {
        bus.addListener(net.neoforged.bus.api.EventPriority.LOWEST, (LivingDeathEvent e) -> {
            if (e.isCanceled()) return;
            if (e.getEntity() instanceof ServerPlayer p) setback(p, e.getSource().getEntity());
            else died(e.getEntity(), e.getSource());
        });
    }
}
