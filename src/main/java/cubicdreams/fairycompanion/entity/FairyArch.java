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
 * Her nemesis (0.36.0; was the arch enemy): every fairy fears one kind of monster, picked at random from the
 * tag {@code cubicdreams_fairy_companion:nemesis} when you befriend her, and grows braver against it through courage points.
 * <ul>
 *   <li><b>Scared</b> (start): senses it (24 blocks, or her Combat tier's range), warns you, trembles near it, darts away and
 *       apologises when it gets within 6 blocks, never attacks it.</li>
 *   <li><b>Wary</b> ({@link Config#COURAGE_WARY} points): no fleeing; she makes it glow and slows it while it's close.</li>
 *   <li><b>Brave</b> ({@link Config#COURAGE_BRAVE}): fumes at it, goes for it first, hits it harder from Combat 4.</li>
 *   <li><b>Seasoned</b> ({@link Config#ARCH_SEASONED_WINS}): pokes 25% stronger against it.</li>
 * </ul>
 * A win (it dies in a fight you or she took part in, she within 32 blocks) is 1 point for a monster in
 * {@code cubicdreams_fairy_companion:nemesis_common}, else 2, at most one a day. When her nemesis kills you she loses courage
 * ({@link #setback}). Rally (Combat 4) makes her one stage braver for 10 s when you're low.
 * <p>Dreads ({@code cubicdreams_fairy_companion:dreads}) frighten every fairy whatever her nemesis; a big threat (a monster with
 * {@link Config#BIG_THREAT_HEALTH} or more) makes her warn you and keep her distance.
 */
public final class FairyArch {
    public static final TagKey<EntityType<?>> NEMESES = TagKey.create(Registries.ENTITY_TYPE, FairyCompanion.id("nemesis"));
    public static final TagKey<EntityType<?>> COMMON = TagKey.create(Registries.ENTITY_TYPE, FairyCompanion.id("nemesis_common"));
    public static final TagKey<EntityType<?>> DREADS = TagKey.create(Registries.ENTITY_TYPE, FairyCompanion.id("dreads"));
    public static final TagKey<EntityType<?>> NEVER_DREAD = TagKey.create(Registries.ENTITY_TYPE, FairyCompanion.id("never_dread"));
    private static final int WARN_TICKS = 600, GLOW_TICKS = 40, FLEE = 6, CLOSE = 16;
    /** A win counts at most once per in-game day. */
    public static final long WIN_WAIT = 24000;
    /** Rally: 10 s, at most every 2 minutes. */
    public static final long RALLY_TICKS = 200, RALLY_WAIT = 2400;
    /** Per player: the last nemesis warned about and when. */
    private static final Map<UUID, Long> WARNED = new HashMap<>();
    private static final Map<UUID, UUID> WARNED_MOB = new HashMap<>();
    /** Per player and monster ("player/mob"): when she last warned about that dread or big threat. */
    private static final Map<String, Long> WARNED_DREAD = new HashMap<>();
    /** Per player: when she last apologised for darting away. */
    private static final Map<UUID, Long> SORRY = new HashMap<>();

    public enum Stage {
        SCARED, WARY, BRAVE, SEASONED;
        public String key() { return name().toLowerCase(java.util.Locale.ROOT); }
        Stage up() { return this == SEASONED ? this : values()[ordinal() + 1]; }
        Stage down(int n) { return values()[Math.max(0, ordinal() - n)]; }
    }

    private FairyArch() {}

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

    /** Wins recorded before 0.36.0 (they counted at most every 30 s). */
    static int legacyWins(FairyProfile f) { try { return Integer.parseInt(f.extra("archwins")); } catch (NumberFormatException e) { return 0; } }

    /** Points a win over this kind of monster is worth: 1 for a common one, else 2. */
    public static int weight(@Nullable EntityType<?> t) { return t != null && t.is(COMMON) ? 1 : 2; }

    /**
     * Her courage points against her nemesis. A fairy from before 0.36.0 has none stored yet (): her
     * recorded wins become points, and a seasoned hunter keeps that rank.
 */
    public static int courage(FairyProfile f) {
        String c = f.extra("courage");
        if (!c.isEmpty()) try { return Math.max(0, Integer.parseInt(c)); } catch (NumberFormatException ignored) {}
        int pts = legacyWins(f) * weight(enemy(f));
        if (!f.extra("enemy").isEmpty() && f.extra("enemy").equals(f.extra("seasoned"))) pts = Math.max(pts, start(Stage.SEASONED));
        return pts;
    }

    /** Points at which a stage starts. */
    public static int start(Stage s) {
        return switch (s) {
            case SCARED -> 0;
            case WARY -> Config.COURAGE_WARY.get();
            case BRAVE -> Math.max(Config.COURAGE_WARY.get(), Config.COURAGE_BRAVE.get());
            case SEASONED -> Config.ARCH_SEASONED_WINS.get() <= 0 ? Integer.MAX_VALUE : Math.max(start(Stage.BRAVE), Config.ARCH_SEASONED_WINS.get());
        };
    }

    public static Stage stageOf(int pts) {
        if (pts >= start(Stage.SEASONED)) return Stage.SEASONED;
        if (pts >= start(Stage.BRAVE)) return Stage.BRAVE;
        if (pts >= start(Stage.WARY)) return Stage.WARY;
        return Stage.SCARED;
    }

    public static Stage stage(FairyProfile f) { return stageOf(courage(f)); }

    public static boolean rallying(FairyProfile f, long now) { return f.timer("rallyuntil") > now; }

    /** How she acts against her nemesis now: one stage braver while she rallies. */
    public static Stage acting(FairyProfile f, long now) { Stage s = stage(f); return rallying(f, now) ? s.up() : s; }

    /** 0.33.0 (T4): a seasoned hunter of her nemesis. */
    public static boolean seasoned(FairyProfile f) { return stage(f) == Stage.SEASONED; }

    /** Whether she'll fight her nemesis now (Brave or better, or rallying from Wary). */
    public static boolean fights(FairyProfile f, long now) { return acting(f, now).ordinal() >= Stage.BRAVE.ordinal(); }

    public static boolean isDread(Entity e) { return Config.DREADS.get() && e.getType().is(DREADS) && !e.getType().is(NEVER_DREAD); }

    /** A big threat: a monster with a lot of health that's neither a boss nor a dread (or in never_dread). */
    public static boolean isBigThreat(Entity e) {
        int hp = Config.BIG_THREAT_HEALTH.get();
        return hp > 0 && e instanceof Enemy && e instanceof LivingEntity l && l.getMaxHealth() >= hp
                && !e.getType().is(Tags.EntityTypes.BOSSES) && !e.getType().is(NEVER_DREAD) && !isDread(e);
    }

    /** Monsters she never goes for: dreads, big threats, and her nemesis until she's brave enough. */
    public static boolean avoids(FairyProfile f, Entity e, long now) {
        return isDread(e) || isBigThreat(e) || isEnemy(f, e) && !fights(f, now);
    }

    /** The first nemesis for a newly befriended fairy: a random one, and she starts Scared. */
    public static FairyProfile firstEnemy(FairyProfile f, net.minecraft.util.RandomSource random) {
        return f.withExtra("enemy", randomEnemy(random)).withExtra("courage", "0");
    }

    /** Picks a random nemesis from the tag (zombie if the tag is empty). */
    public static String randomEnemy(net.minecraft.util.RandomSource random) {
        var tag = BuiltInRegistries.ENTITY_TYPE.getTag(NEMESES);
        if (tag.isPresent() && tag.get().size() > 0) {
            var holder = tag.get().getRandomElement(random);
            if (holder.isPresent()) return BuiltInRegistries.ENTITY_TYPE.getKey(holder.get().value()).toString();
        }
        return "minecraft:zombie";
    }

    /** Whether a type may be a nemesis: a monster, not a boss. */
    public static boolean allowed(EntityType<?> t) {
        return t.getCategory() == MobCategory.MONSTER && !t.is(Tags.EntityTypes.BOSSES) && !t.is(FairyCombat.NEVER_TARGET);
    }

    /** Once a second for the first fairy out: gives her a nemesis if she has none, Rally, dreads and big threats, her nemesis. */
    public static void check(ServerPlayer p) {
        FairyEntity f = FairyManager.get(p);
        FairyData d = p.getData(FairyCompanion.FAIRY_DATA);
        FairyProfile prof = d.leaderProfile();
        if (f == null || prof == null) return;
        if (enemy(prof) == null) {
            String id = randomEnemy(p.getRandom());
            FairyManager.updateFairy(p, prof.id(), q -> q.withExtra("enemy", id).withExtra("courage", "0"));
            return;
        }
        if (!Config.COMBAT.get() || f.isStopped() || FairyFocus.hiding(prof)) return;
        long now = p.level().getGameTime();
        if (rally(p, f, prof, now)) prof = p.getData(FairyCompanion.FAIRY_DATA).leaderProfile();
        if (prof == null) return;
        dreads(p, f, prof, now);
        nemesis(p, f, prof, now);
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
        for (Mob m : p.level().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(r), e -> e.isAlive() && which.test(e))) {
            double dd = m.distanceToSqr(p);
            if (dd <= (double) r * r && dd < bd) { bd = dd; best = m; }
        }
        return new Near(best, bd);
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
        if (at != null && now - at < WARN_TICKS) return;
        SORRY.put(key, now);
        p.displayClientMessage(FairyVoice.msg(f, "message.cubicdreams_fairy_companion.arch.flee", f.getDisplayName(), m.getType().getDescription()), true);
    }

    private static Component where(ServerPlayer p, FairyEntity f, String key, boolean urgent, Mob m, double distSq) {
        return FairyVoice.warn(f, key, urgent, f.getDisplayName(), m.getType().getDescription(),
                Component.translatable("message.cubicdreams_fairy_companion.dir." + direction(p, m)), (int) Math.sqrt(distSq));
    }

    private static boolean warnDue(ServerPlayer p, Mob m, long now, long every) {
        String k = p.getUUID() + "/" + m.getUUID();
        Long at = WARNED_DREAD.get(k);
        if (at != null && now - at < every) return false;
        if (WARNED_DREAD.size() > 256) WARNED_DREAD.values().removeIf(t -> now - t > 2400);
        WARNED_DREAD.put(k, now);
        return true;
    }

    /** Dreads frighten every fairy; big threats get a calm early warning. */
    private static void dreads(ServerPlayer p, FairyEntity f, FairyProfile prof, long now) {
        Near dread = nearest(p, Config.DREAD_SENSE.get(), FairyArch::isDread);
        if (dread.mob() != null) {
            Mob m = dread.mob();
            boolean close = dread.distSq() <= CLOSE * CLOSE;
            if (rallying(prof, now)) markAndSlow(p, f, m, dread.distSq());
            else tremble(p, f, m, dread.distSq(), now);
            if (warnDue(p, m, now, WARN_TICKS)) {
                f.playSound(FairyCompanion.SOUND_ALERT.get(), 1.0F, close ? 1.9F : 1.4F); // the urgent alert (existing sounds for now)
                p.displayClientMessage(where(p, f, "message.cubicdreams_fairy_companion.dread", close, m, dread.distSq()), true); // a FairyVoice.warn family
            }
            return;
        }
        Near big = nearest(p, 32, FairyArch::isBigThreat);
        if (big.mob() != null && warnDue(p, big.mob(), now, WARN_TICKS * 2)) {
            f.playSound(FairyCompanion.SOUND_ALERT.get(), 0.8F, 1.4F);
            p.displayClientMessage(where(p, f, "message.cubicdreams_fairy_companion.big_threat", false, big.mob(), big.distSq()), true); // a FairyVoice.warn family
        }
    }

    /** Her nemesis: what she does depends on her courage stage. */
    private static void nemesis(ServerPlayer p, FairyEntity f, FairyProfile prof, long now) {
        int tier = prof.tier(FairyTree.Branch.COMBAT);
        int r = tier >= 1 ? (int) Config.byTier(Config.ARCH_SENSE.get(), tier) : 24;
        EntityType<?> type = enemy(prof);
        Near n = nearest(p, r, e -> e.getType() == type);
        if (n.mob() == null) return;
        Mob m = n.mob();
        Stage s = acting(prof, now);
        boolean close = n.distSq() <= CLOSE * CLOSE;
        String key = switch (s) {
            case SCARED -> { tremble(p, f, m, n.distSq(), now); yield "message.cubicdreams_fairy_companion.arch.afraid"; } // FairyVoice.warn family
            case WARY -> { markAndSlow(p, f, m, n.distSq()); yield "message.cubicdreams_fairy_companion.arch.wary"; } // FairyVoice.warn family
            default -> {
                if (close && now % 60 < 20) fume(f);
                if (tier >= 3 && (f.hasLineOfSight(m) || p.hasLineOfSight(m)))
                    HighlightPayload.sendEntities(p, FairyEntity.ALERT_MONSTER, GLOW_TICKS, java.util.List.of(m.getId()));
                yield "message.cubicdreams_fairy_companion.arch.sensed"; // FairyVoice.warn family
            }
        };
        UUID pk = FairyManager.key(p);
        Long at = WARNED.get(pk);
        if (at == null || now - at > WARN_TICKS || !m.getUUID().equals(WARNED_MOB.get(pk))) {
            WARNED.put(pk, now);
            WARNED_MOB.put(pk, m.getUUID());
            if (s.ordinal() >= Stage.BRAVE.ordinal()) fume(f);
            else f.playSound(FairyCompanion.SOUND_ALERT.get(), close ? 1.0F : 0.8F, close ? 1.9F : 1.4F);
            p.displayClientMessage(where(p, f, key, close, m, n.distSq()), true);
        }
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

    /** When a monster dies, every fairy out whose nemesis it is, within 32 blocks, and whose player (or she) took part, counts a win. */
    static void died(LivingEntity dead, net.minecraft.world.damagesource.DamageSource src) {
        if (!(dead.level() instanceof ServerLevel level)) return;
        for (ServerPlayer p : level.players()) {
            if (p.distanceToSqr(dead) > 64 * 64) continue;
            Entity by = src.getEntity();
            boolean tookPart = by == p || by instanceof FairyEntity fe && p.getUUID().equals(fe.getOwnerId())
                    || dead.getLastHurtByMob() == p || dead instanceof Mob mob && mob.getTarget() == p;
            if (!tookPart) continue;
            long now = p.server.overworld().getGameTime();
            for (FairyEntity f : FairyManager.all(p)) {
                FairyProfile q = p.getData(FairyCompanion.FAIRY_DATA).profile(f.getProfileId());
                if (q == null || !isEnemy(q, dead) || f.distanceToSqr(dead) > 32 * 32) continue;
                boolean brave = stage(q).ordinal() >= Stage.BRAVE.ordinal();
                boolean big = brave && q.ready("archjoy", now);
                int joy = big ? Config.ARCH_JOY.get() : Config.ARCH_JOY_SMALL.get();
                FairyManager.updateFairy(p, q.id(), x -> {
                    FairyProfile n = x.withHappiness(Math.min(100, x.happiness() + joy));
                    return big ? n.withTimer("archjoy", now + Config.ARCH_JOY_MINUTES.get() * 1200L) : n;
                });
                f.react(FairyEntity.Reaction.LEVEL_UP);
                if (big) {
                    f.level().playSound(null, f.getX(), f.getY(), f.getZ(), SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.NEUTRAL, 0.7F, 1.5F);
                    f.level().playSound(null, f.getX(), f.getY(), f.getZ(), SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.NEUTRAL, 0.7F, 2.0F);
                    p.displayClientMessage(FairyVoice.msg(f, "message.cubicdreams_fairy_companion.arch.defeated", f.getDisplayName(), dead.getType().getDescription()), true);
                }
                countWin(p, f, q, dead, now);
            }
        }
    }

    /** A win: courage points (at most once a day), and a moment when she reaches a new stage. */
    static void countWin(ServerPlayer p, FairyEntity f, FairyProfile q, LivingEntity dead, long now) {
        if (!q.ready("archwin", now)) return;
        int before = courage(q), after = before + weight(dead.getType());
        Stage was = stageOf(before), is = stageOf(after);
        FairyManager.updateFairy(p, q.id(), x -> x.withExtra("courage", Integer.toString(after)).withTimer("archwin", now + WIN_WAIT));
        if (is == was) return;
        p.sendSystemMessage(FairyVoice.msg(f, "message.cubicdreams_fairy_companion.arch.stage." + is.key(), f.getDisplayName(), dead.getType().getDescription()));
        f.level().playSound(null, f.getX(), f.getY(), f.getZ(), SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.NEUTRAL, 0.8F, 1.0F);
        if (f.level() instanceof ServerLevel sl)
            FairyFx.particles(sl, is == Stage.SEASONED ? ParticleTypes.TOTEM_OF_UNDYING : ParticleTypes.HAPPY_VILLAGER,
                    f.getX(), f.getY() + 0.3, f.getZ(), 20, 0.3, 0.3, 0.3, 0.2);
    }

    /**
     * Her nemesis killed you (0.36.0): she loses courage by her trait. Most drop two stages, a Shy fairy falls back to
     * Scared, a Bold one drops one; her points go back to the start of her new stage.
 */
    public static void setback(ServerPlayer p, Entity killer) {
        if (!Config.COURAGE_SETBACKS.get() || killer == null) return;
        FairyData d = p.getData(FairyCompanion.FAIRY_DATA);
        for (FairyProfile q : d.outProfiles()) {
            if (!isEnemy(q, killer)) continue;
            int pts = courage(q);
            Stage s = stageOf(pts);
            Stage to = switch (q.traitEnum()) {
                case SHY -> Stage.SCARED;
                case BOLD -> s.down(1);
                default -> s.down(2);
            };
            int now = start(to);
            if (now >= pts) continue; // nothing to lose
            FairyManager.updateFairy(p, q.id(), x -> x.withExtra("courage", Integer.toString(now)));
            p.sendSystemMessage(FairyVoice.msg(q.traitEnum(), "message.cubicdreams_fairy_companion.arch.setback", FairyManager.displayName(q.name()),
                    killer.getType().getDescription(), Component.translatable("nemesis_stage.cubicdreams_fairy_companion." + to.key())));
        }
    }

    public static void forget(UUID key) { WARNED.remove(key); WARNED_MOB.remove(key); SORRY.remove(key); }

    public static void registerEvents(IEventBus bus) {
        bus.addListener(net.neoforged.bus.api.EventPriority.LOWEST, (LivingDeathEvent e) -> {
            if (e.isCanceled()) return;
            if (e.getEntity() instanceof ServerPlayer p) setback(p, e.getSource().getEntity());
            else died(e.getEntity(), e.getSource());
        });
    }
}
