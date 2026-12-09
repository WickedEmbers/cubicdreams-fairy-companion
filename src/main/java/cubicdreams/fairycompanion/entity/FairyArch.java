package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.Config;
import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.FairyData;
import cubicdreams.fairycompanion.data.FairyProfile;
import cubicdreams.fairycompanion.data.FairyTree;
import cubicdreams.fairycompanion.net.HighlightPayload;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The arch enemy: every fairy hates one kind of monster, picked at random from the tag
 * {@code cubicdreams_fairy_companion:arch_enemies} and changeable from Combat 4 (once a day) to any monster you look at.
 * <ul>
 *   <li>Combat 1 to 2: hisses and fumes when it's near, senses it through walls (24, then 32 blocks) and says where it is.</li>
 *   <li>Combat 3: it glows when she can see it, and it's always her first target ({@link FairyCombat}).</li>
 *   <li>Combat 4: senses from 48; her sparks hit it harder and faster ({@link Config#ARCH_DAMAGE}); can be changed.</li>
 *   <li>Combat 5: senses from 64; Swarm's spirits go for it first.</li>
 * </ul>
 * When it dies in a fight she or you took part in, she's overjoyed: a big happiness boost at most once per
 * {@link Config#ARCH_JOY_MINUTES}, a small one for kills in between (so a mob farm can't pay for Focus).
 */
public final class FairyArch {
    public static final TagKey<EntityType<?>> ARCH_ENEMIES = TagKey.create(Registries.ENTITY_TYPE, FairyCompanion.id("arch_enemies"));
    private static final int WARN_TICKS = 600, GLOW_TICKS = 40;
    /** Per fairy: the last enemy warned about and when. */
    private static final Map<UUID, Long> WARNED = new HashMap<>();
    private static final Map<UUID, UUID> WARNED_MOB = new HashMap<>();

    private FairyArch() {}

    /** The fairy's arch enemy, or null if none is set yet (or the type no longer exists). */
    @Nullable
    public static EntityType<?> enemy(FairyProfile f) {
        ResourceLocation id = ResourceLocation.tryParse(f.extra("enemy"));
        return id == null ? null : BuiltInRegistries.ENTITY_TYPE.getOptional(id).orElse(null);
    }

    /** 0.33.0 (T4): a seasoned hunter of her current arch enemy (25 wins over it). */
    public static boolean seasoned(FairyProfile f) { return !f.extra("enemy").isEmpty() && f.extra("enemy").equals(f.extra("seasoned")); }

    /** Wins over her current arch enemy so far (they count at most every 30 s). */
    public static int wins(FairyProfile f) { try { return Integer.parseInt(f.extra("archwins")); } catch (NumberFormatException e) { return 0; } }

    public static boolean isEnemy(FairyProfile f, Entity e) {
        EntityType<?> t = enemy(f);
        return t != null && e.getType() == t;
    }

    /** Picks a random enemy from the tag (zombie if the tag is empty). */
    public static String randomEnemy(net.minecraft.util.RandomSource random) {
        var tag = BuiltInRegistries.ENTITY_TYPE.getTag(ARCH_ENEMIES);
        if (tag.isPresent() && tag.get().size() > 0) {
            var holder = tag.get().getRandomElement(random);
            if (holder.isPresent()) return BuiltInRegistries.ENTITY_TYPE.getKey(holder.get().value()).toString();
        }
        return "minecraft:zombie";
    }

    /** Whether a type may be an arch enemy: a monster, not a boss. */
    public static boolean allowed(EntityType<?> t) {
        return t.getCategory() == MobCategory.MONSTER && !t.is(Tags.EntityTypes.BOSSES) && !t.is(FairyCombat.NEVER_TARGET);
    }

    /**
     * Combat 4: makes the monster the player is looking at (within 32 blocks) her arch enemy, once per in-game day.
     * Returns an error to show, or null when it worked.
 */
    @Nullable
    public static Component change(ServerPlayer p, UUID fairy) {
        FairyData d = p.getData(FairyCompanion.FAIRY_DATA);
        FairyProfile f = d.profile(fairy);
        if (f == null) return null;
        boolean free = "1".equals(f.extra("freechange")); // T4: a seasoned hunter may pick a new enemy once, any tier, no wait
        if (f.tier(FairyTree.Branch.COMBAT) < 4 && !free) return FairyVoice.msg("message.cubicdreams_fairy_companion.arch.need_tier");
        long now = p.server.overworld().getGameTime();
        if (!free && !f.ready("enemy", now)) return FairyVoice.msg("message.cubicdreams_fairy_companion.arch.wait", (f.timer("enemy") - now) / 1200 + 1);
        Vec3 eye = p.getEyePosition(), end = eye.add(p.getViewVector(1F).scale(32));
        var hit = net.minecraft.world.entity.projectile.ProjectileUtil.getEntityHitResult(p.level(), p, eye, end,
                p.getBoundingBox().expandTowards(end.subtract(eye)).inflate(1), e -> e instanceof Mob && e.isAlive());
        if (hit == null || !(hit.getEntity() instanceof Mob mob)) return FairyVoice.msg("message.cubicdreams_fairy_companion.arch.look");
        if (!allowed(mob.getType())) return FairyVoice.msg("message.cubicdreams_fairy_companion.arch.not_allowed", mob.getType().getDescription());
        String id = BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).toString();
        FairyManager.updateFairy(p, fairy, q -> q.withExtra("enemy", id).withTimer("enemy", now + 24000).withExtra("freechange", "").withExtra("archwins", ""));
        p.displayClientMessage(FairyVoice.msg("message.cubicdreams_fairy_companion.arch.changed", FairyManager.displayName(f.name()),
                mob.getType().getDescription()), true);
        FairyEntity e = FairyManager.entityOf(p, fairy);
        if (e != null) fume(e);
        return null;
    }

    /** Once a second for each fairy out (acting): gives her an enemy if she has none, senses it, glows it. */
    public static void check(ServerPlayer p) {
        FairyEntity f = FairyManager.get(p);
        FairyData d = p.getData(FairyCompanion.FAIRY_DATA);
        FairyProfile prof = d.leaderProfile();
        if (f == null || prof == null) return;
        if (enemy(prof) == null) {
            String id = randomEnemy(p.getRandom());
            FairyManager.updateFairy(p, prof.id(), q -> q.withExtra("enemy", id));
            return;
        }
        int tier = prof.tier(FairyTree.Branch.COMBAT);
        if (tier < 1 || !prof.has(FairyTree.Ability.ARCH_ENEMY) || !Config.COMBAT.get() || f.isStopped() || FairyFocus.hiding(prof)) return;
        int r = (int) Config.byTier(Config.ARCH_SENSE.get(), tier);
        EntityType<?> type = enemy(prof);
        Mob nearest = null;
        double best = Double.MAX_VALUE;
        for (Mob m : p.level().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(r), e -> e.isAlive() && e.getType() == type)) {
            double dd = m.distanceToSqr(p);
            if (dd <= r * r && dd < best) { best = dd; nearest = m; }
        }
        if (nearest == null) return;
        long now = p.level().getGameTime();
        UUID key = FairyManager.key(p);
        // fumes while it's near (within combat sight), every few seconds
        if (best < 16 * 16 && now % 60 < 20) fume(f);
        // tier 3: glows when she (or you) can see it
        if (tier >= 3 && (f.hasLineOfSight(nearest) || p.hasLineOfSight(nearest)))
            HighlightPayload.sendEntities(p, FairyEntity.ALERT_MONSTER, GLOW_TICKS, java.util.List.of(nearest.getId()));
        // a warning with the direction, once per monster every 30 s
        Long at = WARNED.get(key);
        if (at == null || now - at > WARN_TICKS || !nearest.getUUID().equals(WARNED_MOB.get(key))) {
            WARNED.put(key, now);
            WARNED_MOB.put(key, nearest.getUUID());
            fume(f);
            p.displayClientMessage(FairyVoice.warn(f, "message.cubicdreams_fairy_companion.arch.sensed", best <= 16 * 16, f.getDisplayName(),
                    nearest.getType().getDescription(), Component.translatable("message.cubicdreams_fairy_companion.dir." + direction(p, nearest)),
                    (int) Math.sqrt(best)), true);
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
        if (!(f.level() instanceof net.minecraft.server.level.ServerLevel sl)) return;
        cubicdreams.fairycompanion.entity.FairyFx.particles(sl, ParticleTypes.ANGRY_VILLAGER, f.getX(), f.getY() + 0.4, f.getZ(), 2, 0.2, 0.1, 0.2, 0);
        cubicdreams.fairycompanion.entity.FairyFx.particles(sl, ParticleTypes.SMOKE, f.getX(), f.getY() + 0.2, f.getZ(), 4, 0.1, 0.1, 0.1, 0.01);
        f.level().playSound(null, f.getX(), f.getY(), f.getZ(), cubicdreams.fairycompanion.FairyCompanion.SOUND_HUFF.get(), SoundSource.NEUTRAL, 1.0F, 1.0F);
    }

    /** When a monster dies, every fairy out that hates its kind and whose player (or she) took part is overjoyed. */
    static void died(LivingEntity dead, net.minecraft.world.damagesource.DamageSource src) {
        if (!(dead.level() instanceof net.minecraft.server.level.ServerLevel level)) return;
        for (ServerPlayer p : level.players()) {
            if (p.distanceToSqr(dead) > 64 * 64) continue;
            Entity by = src.getEntity();
            boolean tookPart = by == p || by instanceof FairyEntity fe && p.getUUID().equals(fe.getOwnerId())
                    || dead.getLastHurtByMob() == p || dead instanceof Mob mob && mob.getTarget() == p;
            if (!tookPart) continue;
            long now = p.server.overworld().getGameTime();
            for (FairyEntity f : FairyManager.all(p)) {
                FairyProfile q = p.getData(FairyCompanion.FAIRY_DATA).profile(f.getProfileId());
                if (q == null || !isEnemy(q, dead)) continue;
                boolean big = q.ready("archjoy", now);
                int joy = big ? Config.ARCH_JOY.get() : Config.ARCH_JOY_SMALL.get();
                FairyManager.updateFairy(p, q.id(), x -> {
                    FairyProfile n = x.withHappiness(Math.min(100, x.happiness() + joy));
                    return big ? n.withTimer("archjoy", now + Config.ARCH_JOY_MINUTES.get() * 1200L) : n;
                });
                f.react(FairyEntity.Reaction.LEVEL_UP);
                countWin(p, f, q, dead, now);
                if (big) {
                    f.level().playSound(null, f.getX(), f.getY(), f.getZ(), SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.NEUTRAL, 0.7F, 1.5F);
                    f.level().playSound(null, f.getX(), f.getY(), f.getZ(), SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.NEUTRAL, 0.7F, 2.0F);
                    p.displayClientMessage(FairyVoice.msg(f, "message.cubicdreams_fairy_companion.arch.defeated", f.getDisplayName(), dead.getType().getDescription()), true);
                }
            }
        }
    }

    /** T4: counts a win (at most every 30 s); at {@code combat.archSeasonedWins} she becomes a seasoned hunter of that enemy. */
    static void countWin(ServerPlayer p, FairyEntity f, FairyProfile q, LivingEntity dead, long now) {
        int need = Config.ARCH_SEASONED_WINS.get();
        if (need <= 0 || seasoned(q) || !q.ready("archwin", now)) return;
        int wins = wins(q) + 1;
        boolean done = wins >= need;
        FairyManager.updateFairy(p, q.id(), x -> {
            FairyProfile n = x.withExtra("archwins", Integer.toString(wins)).withTimer("archwin", now + 600);
            return done ? n.withExtra("seasoned", x.extra("enemy")).withExtra("freechange", "1") : n;
        });
        if (!done) return;
        p.sendSystemMessage(FairyVoice.msg(f, "message.cubicdreams_fairy_companion.arch.seasoned", f.getDisplayName(), dead.getType().getDescription(), need));
        f.level().playSound(null, f.getX(), f.getY(), f.getZ(), SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.NEUTRAL, 0.8F, 1.0F);
        if (f.level() instanceof net.minecraft.server.level.ServerLevel sl)
            FairyFx.particles(sl, ParticleTypes.TOTEM_OF_UNDYING, f.getX(), f.getY() + 0.3, f.getZ(), 20, 0.3, 0.3, 0.3, 0.2);
    }

    public static void forget(UUID key) { WARNED.remove(key); WARNED_MOB.remove(key); }

    public static void registerEvents(IEventBus bus) {
        bus.addListener(net.neoforged.bus.api.EventPriority.LOWEST, (LivingDeathEvent e) -> {
            if (!e.isCanceled() && !(e.getEntity() instanceof net.minecraft.world.entity.player.Player)) died(e.getEntity(), e.getSource());
        });
    }
}
