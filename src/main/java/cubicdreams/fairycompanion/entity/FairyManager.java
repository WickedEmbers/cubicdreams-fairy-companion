package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.FairyData;
import cubicdreams.fairycompanion.data.FairyProfile;
import cubicdreams.fairycompanion.data.FairyTree;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.player.AdvancementEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerXpEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Keeps exactly one fairy next to every player whose FairyData says it is summoned.
 * Fairies are created on demand and removed on logout and server stop, so none are ever saved to the world.
 */
public final class FairyManager {
    private static final Map<UUID, FairyEntity> FAIRIES = new HashMap<>();
    /** Helper fairies out with the leader (phase 5), by player. */
    private static final Map<UUID, java.util.List<FairyEntity>> HELPERS = new HashMap<>();

    private FairyManager() {}

    @Nullable
    public static FairyEntity get(ServerPlayer player) {
        FairyEntity f = FAIRIES.get(player.getUUID());
        return f != null && !f.isRemoved() ? f : null;
    }

    /** Creates, moves or removes the player's fairy to match their data. */
    public static void ensure(ServerPlayer player) {
        FairyData data = player.getData(FairyCompanion.FAIRY_DATA);
        FairyEntity f = FAIRIES.get(player.getUUID());
        boolean wanted = data.summoned() && !data.resting() && data.leaderProfile() != null
                && player.isAlive() && !player.isSpectator() && !player.isRemoved();
        boolean valid = f != null && !f.isRemoved() && f.level() == player.level();
        ensureHelpers(player, data, wanted);
        if (!wanted) {
            if (f != null) { f.vanish(); FAIRIES.remove(player.getUUID()); }
            return;
        }
        if (valid) {
            if (!f.getProfileId().equals(data.leaderProfile().id())) { f.vanish(); FAIRIES.remove(player.getUUID()); }
            else return;
        }
        if (f != null) f.vanish();
        FairyEntity fairy = FairyCompanion.FAIRY.get().create(player.serverLevel());
        if (fairy == null) return;
        Vec3 eye = player.getEyePosition();
        fairy.moveTo(eye.x, eye.y + 0.3, eye.z, 0, 0);
        fairy.setup(player, data);
        player.serverLevel().addFreshEntity(fairy);
        fairy.teleportToOwner(player);
        FAIRIES.put(player.getUUID(), fairy);
    }

    public static void remove(ServerPlayer player) {
        FairyEntity f = FAIRIES.remove(player.getUUID());
        if (f != null) f.vanish();
        var hs = HELPERS.remove(player.getUUID());
        if (hs != null) hs.forEach(FairyEntity::vanish);
    }

    /** Keeps the helper fairies in the data next to the player (none while the leader is away). */
    private static void ensureHelpers(ServerPlayer player, FairyData data, boolean leaderOut) {
        java.util.List<FairyEntity> have = HELPERS.computeIfAbsent(player.getUUID(), k -> new java.util.ArrayList<>());
        java.util.List<FairyProfile> want = leaderOut ? data.helperProfiles() : java.util.List.of();
        have.removeIf(h -> {
            boolean keep = !h.isRemoved() && h.level() == player.level() && want.stream().anyMatch(w -> w.id().equals(h.getProfileId()));
            if (!keep) h.vanish();
            return !keep;
        });
        for (FairyProfile w : want) {
            if (have.stream().anyMatch(h -> w.id().equals(h.getProfileId()))) continue;
            FairyEntity h = FairyCompanion.FAIRY.get().create(player.serverLevel());
            if (h == null) continue;
            Vec3 eye = player.getEyePosition();
            h.moveTo(eye.x, eye.y + 0.3, eye.z, 0, 0);
            h.setupHelper(player, w);
            player.serverLevel().addFreshEntity(h);
            h.teleportToOwner(player);
            have.add(h);
        }
    }

    /**
     * A wild fairy whose five wishes were granted becomes this player's companion: the first one leads and comes out at once;
     * later ones join the roster (and come out as helpers while there's room). The player gets a Fairy Bottle if they have none.
 */
    public static void befriend(ServerPlayer p, int color) {
        FairyData d = p.getData(FairyCompanion.FAIRY_DATA);
        if (d.roster().size() >= FairyData.MAX_ROSTER) {
            p.displayClientMessage(Component.translatable("message.cubicdreams_fairy_companion.roster_full", FairyData.MAX_ROSTER), false);
            return;
        }
        boolean first = d.leaderProfile() == null;
        FairyProfile np = FairyProfile.create(p.getRandom()).withColor(color);
        d = d.withNewFairy(np);
        if (first) d = d.withSummoned(true);
        else if (d.summoned() && !d.resting() && d.outIds().size() <= FairyData.MAX_HELPERS) d = d.withOut(np.id(), true);
        p.setData(FairyCompanion.FAIRY_DATA, d);
        ensure(p);
        if (!p.getInventory().hasAnyMatching(st -> st.is(FairyCompanion.FAIRY_BOTTLE.get()))) {
            var bottle = new net.minecraft.world.item.ItemStack(FairyCompanion.FAIRY_BOTTLE.get());
            if (!p.getInventory().add(bottle)) p.drop(bottle, false);
        }
        p.sendSystemMessage(Component.translatable(first ? "message.cubicdreams_fairy_companion.befriended_first" : "message.cubicdreams_fairy_companion.befriended_more",
                Component.translatable("trait.cubicdreams_fairy_companion." + np.trait())).withStyle(net.minecraft.ChatFormatting.LIGHT_PURPLE));
        FairyEntity f = get(p);
        if (f != null) f.react(FairyEntity.Reaction.LEVEL_UP);
    }

    /** The helper fairies out right now. */
    public static java.util.List<FairyEntity> helpers(ServerPlayer player) {
        var hs = HELPERS.get(player.getUUID());
        return hs == null ? java.util.List.of() : hs.stream().filter(h -> !h.isRemoved()).toList();
    }

    /**
     * How much the helpers boost the leader: about +10% each (a bit more for well-trained ones), capped so nothing doubles.
     * Sparkle refills this much faster and cooldowns are this much shorter.
 */
    public static double helperBoost(ServerPlayer p) {
        if (helpers(p).isEmpty()) return 1.0;
        double b = 1.0;
        for (FairyProfile h : p.getData(FairyCompanion.FAIRY_DATA).helperProfiles()) b += h.spentPoints() >= 10 ? 0.15 : 0.1;
        return Math.min(b, 1.3);
    }

    // ---- rest after a sacrifice: counts down only while the player is online

    /** Called every second. */
    private static void tickRest(ServerPlayer p) {
        FairyData d = p.getData(FairyCompanion.FAIRY_DATA);
        if (!d.resting()) return;
        long left = d.restTicks() - 20;
        p.setData(FairyCompanion.FAIRY_DATA, left > 0 ? d.withRestTicks(left) : d.withErrand(0, "").withSummoned(true));
        if (left <= 0) {
            if (d.onErrand()) FairyExplorer.returnFromErrand(p, d.errand());
            else p.displayClientMessage(Component.translatable("message.cubicdreams_fairy_companion.recovered", displayName(d)), false);
            ensure(p);
        }
    }

    /** Minutes the fairy still rests after a sacrifice, or 0. */
    public static long restingMinutes(ServerPlayer p) {
        long left = p.getData(FairyCompanion.FAIRY_DATA).restTicks();
        return left > 0 ? (left + 1199) / 1200 : 0;
    }

    public static Component displayName(String name) {
        return name.isEmpty() ? Component.translatable("entity.cubicdreams_fairy_companion.fairy") : Component.literal(name);
    }

    /** The fairy entity out in the world for this profile (leader or helper), or null if it's resting. */
    @Nullable
    public static FairyEntity entityOf(ServerPlayer p, UUID profile) {
        FairyEntity f = get(p);
        if (f != null && profile.equals(f.getProfileId())) return f;
        for (FairyEntity h : helpers(p)) if (profile.equals(h.getProfileId())) return h;
        return null;
    }

    /** Changes one fairy's profile (leader, helper or resting) and shows the result on its entity if it's out. */
    public static void updateFairy(ServerPlayer p, UUID profile, java.util.function.UnaryOperator<FairyProfile> change) {
        FairyData d = p.getData(FairyCompanion.FAIRY_DATA);
        if (d.leaderProfile() != null && profile.equals(d.leaderProfile().id())) { updateLeader(p, change); return; }
        d = d.withProfile(profile, change);
        p.setData(FairyCompanion.FAIRY_DATA, d);
        FairyEntity e = entityOf(p, profile);
        FairyProfile np = d.profile(profile);
        if (e != null && np != null) e.syncProfile(np);
    }

    public static Component displayName(FairyData d) {
        return d.name().isEmpty() ? Component.translatable("entity.cubicdreams_fairy_companion.fairy") : Component.literal(d.name());
    }

    // ---- fairy XP: time together and jobs; it earns tree points

    private static final class Progress {
        Vec3 lastPos = Vec3.ZERO;
        float lastYaw;
        int activeTicksAgo = 99999;
        long windowStart;
        int jobXp;
    }

    private static final Map<UUID, Progress> PROGRESS = new HashMap<>();

    /** Gives the leading fairy XP and announces new tree points. */
    public static void addXp(ServerPlayer player, int amount) {
        if (amount <= 0) return;
        FairyData before = player.getData(FairyCompanion.FAIRY_DATA);
        FairyProfile p = before.leaderProfile();
        if (p == null) return;
        int earnedBefore = p.earnedPoints();
        FairyData after = before.withLeader(x -> x.addXp(amount));
        player.setData(FairyCompanion.FAIRY_DATA, after);
        if (after.leaderProfile().earnedPoints() > earnedBefore) announcePoint(player);
    }

    public static void announcePoint(ServerPlayer player) {
        FairyEntity f = get(player);
        FairyData d = player.getData(FairyCompanion.FAIRY_DATA);
        player.sendSystemMessage(Component.translatable("message.cubicdreams_fairy_companion.new_point", displayName(d)));
        if (f != null) f.react(FairyEntity.Reaction.LEVEL_UP);
    }

    /** XP for doing a job (fetching, a warning, a find, a spell), capped per 10 minutes so it can't be farmed. */
    public static void jobXp(ServerPlayer player, int amount) {
        Progress pr = PROGRESS.computeIfAbsent(player.getUUID(), k -> new Progress());
        long now = player.server.overworld().getGameTime();
        if (now - pr.windowStart >= 12000) { pr.windowStart = now; pr.jobXp = 0; }
        FairyProfile lead = player.getData(FairyCompanion.FAIRY_DATA).leaderProfile();
        if (lead != null) amount = (int) Math.round(amount * FairyTraits.jobXp(lead.traitEnum()));
        int allowed = Math.min(amount, cubicdreams.fairycompanion.Config.JOB_XP_CAP.get() - pr.jobXp);
        if (allowed <= 0) return;
        pr.jobXp += allowed;
        addXp(player, allowed);
    }

    /** Called every second: tracks activity, gives a minute's XP, refills sparkle, nudges happiness. */
    /** Once a second per player: rest, activity, sparkle refill and (once a minute) happiness and fairy XP. Public for the tests. */
    public static void tickSecond(ServerPlayer p) {
        tickRest(p);
        Progress pr = PROGRESS.computeIfAbsent(p.getUUID(), k -> new Progress());
        boolean moved = p.position().distanceToSqr(pr.lastPos) > 0.01 || Math.abs(p.getYRot() - pr.lastYaw) > 1;
        pr.lastPos = p.position();
        pr.lastYaw = p.getYRot();
        pr.activeTicksAgo = moved ? 0 : pr.activeTicksAgo + 20;
        FairyEntity f = get(p);
        if (f == null) return;
        FairyExplorer.tickSecond(p);
        FairyLife.tickSecond(p);
        boolean active = pr.activeTicksAgo < 5 * 60 * 20;
        FairyData d = p.getData(FairyCompanion.FAIRY_DATA);
        FairyProfile prof = d.leaderProfile();
        if (prof == null) return;
        float refill = (float) (cubicdreams.fairycompanion.Config.SPARKLE_REFILL.get() * (f.isPerched() ? 2 : 1) * helperBoost(p)
                * FairyTraits.refill(prof.traitEnum(), p.serverLevel()) * moonlight(p));
        FairyProfile next = prof.withSparkle(prof.currentSparkle() + refill);
        if (p.tickCount % 1200 < 20) {
            // once a minute: happiness drifts up with company, down when ignored, in the rain or in the dark
            int h = next.happiness();
            if (f.secondsSincePetted() > 30 * 60) h -= 2;
            else if (active) h += 1;
            if (f.isRainedOn()) h -= 2;
            if (f.isInDarkness()) h -= 1;
            next = next.withHappiness(h);
        }
        FairyProfile finalNext = next;
        p.setData(FairyCompanion.FAIRY_DATA, d.withLeader(x -> finalNext));
        f.syncProfile(finalNext);
        if (p.tickCount % 1200 < 20 && active) addXp(p, cubicdreams.fairycompanion.Config.XP_PER_MINUTE.get());
    }

    // ---- sparkle

    /** Sparkle refills faster at night under the open sky, fastest under a full moon (overworld). */
    public static double moonlight(ServerPlayer p) {
        var level = p.serverLevel();
        if (!level.dimensionType().hasSkyLight() || !level.isNight() || !level.canSeeSky(p.blockPosition().above())) return 1.0;
        return 1.25 + 0.75 * level.getMoonBrightness(); // 1.25 (new moon) to 2.0 (full moon)
    }

    /** Spends sparkle if there is enough. Free costs always succeed. */
    public static boolean spend(ServerPlayer p, float cost) {
        if (cost <= 0) return true;
        FairyData d = p.getData(FairyCompanion.FAIRY_DATA);
        FairyProfile prof = d.leaderProfile();
        if (prof == null || prof.currentSparkle() < cost) return false;
        FairyProfile next = prof.withSparkle(prof.currentSparkle() - cost);
        p.setData(FairyCompanion.FAIRY_DATA, d.withLeader(x -> next));
        FairyEntity f = get(p);
        if (f != null) f.syncProfile(next);
        return true;
    }

    public static float sparkle(ServerPlayer p) {
        FairyProfile prof = p.getData(FairyCompanion.FAIRY_DATA).leaderProfile();
        return prof == null ? 0 : prof.currentSparkle();
    }

    /** Applies a change to the leading fairy and updates the entity. */
    public static void updateLeader(ServerPlayer p, java.util.function.UnaryOperator<FairyProfile> change) {
        FairyData d = p.getData(FairyCompanion.FAIRY_DATA).withLeader(change);
        p.setData(FairyCompanion.FAIRY_DATA, d);
        FairyEntity f = get(p);
        if (f != null && d.leaderProfile() != null) { f.applyData(d); f.syncProfile(d.leaderProfile()); }
    }

    // ---- warnings: tool or armour about to break, very hungry

    private static final Map<UUID, java.util.Set<String>> WARNED = new HashMap<>();

    public static void checkWarnings(ServerPlayer p) {
        FairyEntity f = get(p);
        if (f == null || !cubicdreams.fairycompanion.Config.WARNINGS.get()) return;
        java.util.Set<String> warned = WARNED.computeIfAbsent(p.getUUID(), k -> new java.util.HashSet<>());
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (slot.getType() == EquipmentSlot.Type.ANIMAL_ARMOR) continue;
            ItemStack s = p.getItemBySlot(slot);
            String key = slot.getName();
            if (s.isDamageableItem() && s.getMaxDamage() - s.getDamageValue() <= Math.max(5, s.getMaxDamage() / 20)) {
                String id = key + "|" + BuiltInRegistries.ITEM.getKey(s.getItem());
                if (warned.add(id)) { warned.removeIf(w -> w.startsWith(key + "|") && !w.equals(id)); f.alert(p, Component.translatable("message.cubicdreams_fairy_companion.warn_durability", s.getHoverName())); return; }
            } else warned.removeIf(w -> w.startsWith(key + "|"));
        }
        int food = p.getFoodData().getFoodLevel();
        if (food <= 6 && !p.isCreative()) {
            if (warned.add("food")) f.alert(p, Component.translatable("message.cubicdreams_fairy_companion.warn_hunger"));
        } else if (food > 10) warned.remove("food");
    }

    // ---- hazards: lava right next to you, a deep drop ahead

    private static final class HazardMemory {
        Vec3 lastPos = Vec3.ZERO;
        long quietUntil;
        @Nullable net.minecraft.core.BlockPos active;
        boolean activeLava;
        long lastOutline;
        final java.util.Set<net.minecraft.core.BlockPos> explosivesSeen = new java.util.HashSet<>();
    }

    /** Blocks that blow up: TNT, plus whatever a pack adds to the tag. */
    public static final net.minecraft.tags.TagKey<net.minecraft.world.level.block.Block> EXPLOSIVES =
            net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.BLOCK, net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(FairyCompanion.MODID, "explosives"));
    private static final int EXPLOSIVE_RADIUS = 8;

    /**
     * Every second: explosives within 8 blocks stay outlined while you're near them, and the first time it sees new ones
     * the fairy says so and flies over. Spots are forgotten once you're 24 blocks away, so it warns again when you come back.
 */
    private static void checkExplosives(ServerPlayer p, FairyEntity f, HazardMemory h) {
        net.minecraft.core.BlockPos feet = p.blockPosition();
        h.explosivesSeen.removeIf(q -> q.distSqr(feet) > 24 * 24);
        java.util.List<net.minecraft.core.BlockPos> found = new java.util.ArrayList<>();
        for (net.minecraft.core.BlockPos q : net.minecraft.core.BlockPos.betweenClosed(feet.offset(-EXPLOSIVE_RADIUS, -EXPLOSIVE_RADIUS, -EXPLOSIVE_RADIUS), feet.offset(EXPLOSIVE_RADIUS, EXPLOSIVE_RADIUS, EXPLOSIVE_RADIUS)))
            if (p.level().getBlockState(q).is(EXPLOSIVES)) found.add(q.immutable());
        if (found.isEmpty()) return;
        cubicdreams.fairycompanion.net.HighlightPayload.send(p, cubicdreams.fairycompanion.net.HighlightPayload.OUTLINE, FairyEntity.ALERT_HAZARD, 30, found);
        net.minecraft.core.BlockPos fresh = found.stream().filter(q -> !h.explosivesSeen.contains(q))
                .min(java.util.Comparator.comparingDouble(q -> q.distSqr(feet))).orElse(null);
        h.explosivesSeen.addAll(found);
        if (fresh == null || h.active != null) return;
        f.warnHazard(p, fresh, Component.translatable("message.cubicdreams_fairy_companion.warn_explosive", p.level().getBlockState(fresh).getBlock().getName()));
        jobXp(p, 1);
    }

    private static final Map<UUID, HazardMemory> HAZARDS = new HashMap<>();

    /** Called every 5 ticks. Each spot is announced once (again only after a minute or 6+ blocks away), at most once per 5 s. */
    public static void checkHazards(ServerPlayer p) {
        FairyEntity f = get(p);
        HazardMemory h = HAZARDS.computeIfAbsent(p.getUUID(), k -> new HazardMemory());
        Vec3 pos = p.position();
        Vec3 move = new Vec3(pos.x - h.lastPos.x, 0, pos.z - h.lastPos.z);
        h.lastPos = pos;
        if (move.lengthSqr() > 4) { h.active = null; return; } // teleported
        if (f == null || f.isBusyForHazard() || !cubicdreams.fairycompanion.Config.HAZARDS.get()
                || !p.getData(FairyCompanion.FAIRY_DATA).has(FairyTree.Ability.HAZARDS)) { h.active = null; return; }
        if (p.isCreative() || p.isSpectator() || p.getAbilities().flying || p.isFallFlying() || p.isPassenger()) { h.active = null; return; }
        long now = p.serverLevel().getGameTime();
        if (p.tickCount % 20 == 0) checkExplosives(p, f, h);

        // keep watching the danger it warned about while you stay near it: it hovers there, glowing, until you move away
        if (h.active != null) {
            boolean still = !h.activeLava || p.level().getFluidState(h.active).is(net.minecraft.tags.FluidTags.LAVA);
            double d = Math.sqrt(h.active.distToCenterSqr(p.position()));
            if (still && d <= RELEASE_DISTANCE) {
                f.holdHazard(h.active, d);
                if (now - h.lastOutline >= 10) {
                    h.lastOutline = now;
                    cubicdreams.fairycompanion.net.HighlightPayload.send(p, cubicdreams.fairycompanion.net.HighlightPayload.OUTLINE, FairyEntity.ALERT_HAZARD, 15, java.util.List.of(h.active));
                }
                return;
            }
            h.active = null;
            h.quietUntil = now + 40; // a moment's pause, so it doesn't flicker at the edge of the range
        }
        if (now < h.quietUntil) return;

        net.minecraft.core.BlockPos lava = p.fireImmune() || p.hasEffect(net.minecraft.world.effect.MobEffects.FIRE_RESISTANCE) ? null : nearbyLava(p, move);
        net.minecraft.core.BlockPos spot = lava != null ? lava : dropAhead(p, move);
        if (spot == null) return;
        h.active = spot;
        h.activeLava = lava != null;
        h.lastOutline = now;
        f.warnHazard(p, spot, Component.translatable(lava != null ? "message.cubicdreams_fairy_companion.warn_lava" : "message.cubicdreams_fairy_companion.warn_drop"));
        cubicdreams.fairycompanion.net.HighlightPayload.send(p, cubicdreams.fairycompanion.net.HighlightPayload.OUTLINE, FairyEntity.ALERT_HAZARD, 15, java.util.List.of(spot));
        jobXp(p, 1);
    }

    /** Whether a fairy may change blocks here: always, unless no-grief mode is on (then the mobGriefing rule and protection mods decide). */
    public static boolean mayGrief(net.minecraft.server.level.ServerLevel level, net.minecraft.world.entity.Entity fairy) {
        return !cubicdreams.fairycompanion.Config.NO_GRIEF.get() || net.neoforged.neoforge.event.EventHooks.canEntityGrief(level, fairy);
    }

    /** How far (blocks) you can walk away from a danger before the fairy stops watching it. */
    public static final double RELEASE_DISTANCE = 7;

    /** Nothing solid between this lava and the player's feet level (so you could actually step or fall into it). */
    private static boolean openAbove(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos lava, int feetY) {
        for (int y = lava.getY() + 1; y <= feetY; y++) {
            net.minecraft.core.BlockPos c = new net.minecraft.core.BlockPos(lava.getX(), y, lava.getZ());
            if (!level.getBlockState(c).getCollisionShape(level, c).isEmpty()) return false;
        }
        return true;
    }

    /** Lava within 3 blocks (from 4 below the feet to head height) that is right beside you or that you are walking toward. */
    @Nullable
    private static net.minecraft.core.BlockPos nearbyLava(ServerPlayer p, Vec3 move) {
        net.minecraft.core.BlockPos feet = p.blockPosition(), best = null;
        double bestD = Double.MAX_VALUE;
        // from 4 below the feet: a lava pit sunk into the ground counts too, not just lava at your own level
        for (net.minecraft.core.BlockPos q : net.minecraft.core.BlockPos.betweenClosed(feet.offset(-3, -4, -3), feet.offset(3, 1, 3))) {
            if (!p.level().getFluidState(q).is(net.minecraft.tags.FluidTags.LAVA)) continue;
            if (q.getY() < feet.getY() && !openAbove(p.level(), q, feet.getY())) continue; // lava under the floor isn't a danger
            Vec3 to = new Vec3(q.getX() + 0.5 - p.getX(), 0, q.getZ() + 0.5 - p.getZ());
            double d = to.length();
            boolean beside = d <= 1.6;
            boolean toward = move.lengthSqr() > 0.04 && move.normalize().dot(to.normalize()) > 0.5;
            if ((beside || toward) && d < bestD) { bestD = d; best = q.immutable(); }
        }
        return best;
    }

    /**
     * Walking (not sneaking) toward a drop of at least hazardDropHeight blocks that doesn't end in water: the edge of a chasm,
     * or a hole in the floor, even one block wide. It looks up to 2.5 blocks ahead, in a fan a little to each side, and also
     * right beside you, and picks the closest such spot.
 */
    @Nullable
    private static net.minecraft.core.BlockPos dropAhead(ServerPlayer p, Vec3 move) {
        if (!p.onGround() || p.isShiftKeyDown() || p.hasEffect(net.minecraft.world.effect.MobEffects.SLOW_FALLING) || move.lengthSqr() < 0.3 * 0.3) return null;
        var level = p.level();
        int need = cubicdreams.fairycompanion.Config.HAZARD_DROP_HEIGHT.get();
        Vec3 dir = move.normalize(), side = new Vec3(-dir.z, 0, dir.x);
        int feetY = net.minecraft.core.BlockPos.containing(p.getX(), p.getY() + 0.1, p.getZ()).getY();
        net.minecraft.core.BlockPos best = null;
        double bestD = Double.MAX_VALUE;
        java.util.Set<Long> seen = new java.util.HashSet<>();
        for (double d = 0.6; d <= 2.5; d += 0.35) {
            for (double s = -1; s <= 1; s += 0.5) {
                if (Math.abs(s) > d) continue; // a narrow fan close by, wider further out
                double x = p.getX() + dir.x * d + side.x * s, z = p.getZ() + dir.z * d + side.z * s;
                net.minecraft.core.BlockPos q = net.minecraft.core.BlockPos.containing(x, feetY, z);
                if (!seen.add(q.asLong()) || q.equals(p.blockPosition())) continue;
                if (!level.getBlockState(q).getCollisionShape(level, q).isEmpty()) continue; // a wall, not a hole
                int fall = 0;
                net.minecraft.core.BlockPos c = q;
                boolean water = false;
                while (fall <= need && level.isInWorldBounds(c)) {
                    var st = level.getBlockState(c);
                    if (!st.getFluidState().isEmpty()) { water = st.getFluidState().is(net.minecraft.tags.FluidTags.WATER); break; }
                    if (!st.getCollisionShape(level, c).isEmpty()) break;
                    fall++;
                    c = c.below();
                }
                if (water) continue;
                if (fall > need || (fall > 1 && !level.isInWorldBounds(c))) { // fall counts the air at feet level too
                    double dd = q.distToCenterSqr(p.position());
                    if (dd < bestD) { bestD = dd; best = q.immutable(); }
                }
            }
        }
        return best;
    }

    // ---- monsters: something that is after you from behind or out of sight, or a creeper about to blow

    private static final Map<UUID, Map<Integer, Long>> MONSTERS_WARNED = new HashMap<>();

    /** Called every 10 ticks. Each monster is announced once per 30 s (a hissing creeper again after 3 s). */
    public static void checkMonsters(ServerPlayer p) {
        FairyEntity f = get(p);
        FairyData data = p.getData(FairyCompanion.FAIRY_DATA);
        if (f == null || !cubicdreams.fairycompanion.Config.MONSTER_WARNINGS.get() || !data.has(FairyTree.Ability.MONSTERS)) return;
        if (p.isCreative() || p.isSpectator() || p.level().getDifficulty() == net.minecraft.world.Difficulty.PEACEFUL) return;
        long now = p.serverLevel().getGameTime();
        Map<Integer, Long> warned = MONSTERS_WARNED.computeIfAbsent(p.getUUID(), k -> new HashMap<>());
        warned.values().removeIf(t -> now - t > 600);
        int r = Math.max(4, cubicdreams.fairycompanion.Config.MONSTER_RADIUS.get() + FairyTraits.warningRadius(data.leaderProfile().traitEnum()));
        java.util.List<net.minecraft.world.entity.LivingEntity> after = new java.util.ArrayList<>();
        net.minecraft.world.entity.LivingEntity pick = null;
        boolean pickUrgent = false;
        double pickD = Double.MAX_VALUE;
        for (var m : p.level().getEntitiesOfClass(net.minecraft.world.entity.Mob.class, p.getBoundingBox().inflate(r), m -> m.isAlive() && isHostileTo(m, p))) {
            after.add(m);
            boolean urgent = m instanceof net.minecraft.world.entity.monster.Creeper c && c.getSwellDir() > 0 && c.distanceToSqr(p) < 6 * 6;
            if (!urgent && (warned.containsKey(m.getId()) || p.getLastHurtMob() == m || p.getLastHurtByMob() == m && p.tickCount - p.getLastHurtByMobTimestamp() < 100)) continue;
            if (urgent && warned.containsKey(m.getId()) && now - warned.get(m.getId()) < 60) continue;
            if (!urgent && !sneaky(p, m)) continue;
            double d = m.distanceToSqr(p) * (urgent ? 0.01 : 1);
            if (d < pickD) { pickD = d; pick = m; pickUrgent = urgent; }
        }
        if (pick == null) return;
        warned.put(pick.getId(), now);
        Component msg = pickUrgent ? Component.translatable("message.cubicdreams_fairy_companion.warn_creeper", pick.getName())
                : Component.translatable(behind(p, pick) ? "message.cubicdreams_fairy_companion.warn_monster_behind" : "message.cubicdreams_fairy_companion.warn_monster_hidden", pick.getName());
        f.warnMonster(p, pick, msg, pickUrgent);
        jobXp(p, 1);
        if (data.has(FairyTree.Ability.MONSTER_OUTLINES))
            cubicdreams.fairycompanion.net.HighlightPayload.sendEntities(p, FairyEntity.ALERT_MONSTER, 100, after.stream().map(net.minecraft.world.entity.Entity::getId).toList());
    }

    /** A monster that is targeting you, or an angry neutral mob (enderman, piglin, wolf ...) that is angry at you. */
    private static boolean isHostileTo(net.minecraft.world.entity.Mob m, ServerPlayer p) {
        if (m.getTarget() == p) return true;
        return m instanceof net.minecraft.world.entity.NeutralMob n && n.isAngryAt(p);
    }

    private static boolean behind(ServerPlayer p, net.minecraft.world.entity.Entity m) {
        Vec3 to = m.position().subtract(p.position()).multiply(1, 0, 1);
        Vec3 look = p.getLookAngle().multiply(1, 0, 1);
        return to.lengthSqr() > 1.0E-4 && look.lengthSqr() > 1.0E-4 && look.normalize().dot(to.normalize()) < 0.2;
    }

    /** Behind you, or somewhere you can't see it (round a corner, through a wall). */
    private static boolean sneaky(ServerPlayer p, net.minecraft.world.entity.Mob m) {
        return behind(p, m) || !p.hasLineOfSight(m);
    }

    private static void react(Object entity, FairyEntity.Reaction r) {
        if (entity instanceof ServerPlayer sp) {
            FairyEntity f = get(sp);
            if (f != null) f.react(r);
        }
    }

    public static void registerEvents(IEventBus bus) {
        bus.addListener((PlayerTickEvent.Post e) -> {
            if (e.getEntity() instanceof ServerPlayer sp && sp.tickCount % 10 == 0) {
                if (sp.tickCount % 20 == 0) tickSecond(sp);
                ensure(sp);
                if (sp.tickCount % 20 == 0) checkWarnings(sp);
            }
            if (e.getEntity() instanceof ServerPlayer sp && sp.tickCount % 5 == 0) { checkHazards(sp); FairyGuard.check(sp); }
            if (e.getEntity() instanceof ServerPlayer sp && sp.tickCount % 10 == 3) checkMonsters(sp);
            if (e.getEntity() instanceof ServerPlayer sp && sp.tickCount % 10 == 6) FairySpells.check(sp);
            if (e.getEntity() instanceof ServerPlayer sp && sp.tickCount % 10 == 8) FairyCombat.check(sp);
            if (e.getEntity() instanceof ServerPlayer sp && sp.tickCount % 10 == 1) FairyTraining.check(sp);
        });
        bus.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> { if (e.getEntity() instanceof ServerPlayer sp) { remove(sp); WARNED.remove(sp.getUUID()); HAZARDS.remove(sp.getUUID()); MONSTERS_WARNED.remove(sp.getUUID()); PROGRESS.remove(sp.getUUID()); FairySpells.forget(sp.getUUID()); FairyCombat.forget(sp); FairyTraining.forget(sp); FairyGuard.forget(sp.getUUID()); FairyExplorer.forget(sp.getUUID()); cubicdreams.fairycompanion.net.FairyMenuPayload.forget(sp); } });
        bus.addListener((PlayerEvent.PlayerChangedDimensionEvent e) -> { if (e.getEntity() instanceof ServerPlayer sp) ensure(sp); });
        bus.addListener((PlayerEvent.PlayerRespawnEvent e) -> {
            if (!(e.getEntity() instanceof ServerPlayer sp)) return;
            ensure(sp);
            FairyEntity f = get(sp);
            if (f != null && !e.isEndConquered()) { // back from a real death: it zooms over, overjoyed
                f.react(FairyEntity.Reaction.LEVEL_UP);
                boolean way = sp.getData(FairyCompanion.FAIRY_DATA).has(FairyTree.Ability.WAYFINDER) && sp.getLastDeathLocation().isPresent();
                sp.displayClientMessage(Component.translatable(way ? "message.cubicdreams_fairy_companion.respawn_joy_guide" : "message.cubicdreams_fairy_companion.respawn_joy",
                        f.getDisplayName()), false);
            }
        });
        bus.addListener((ServerStoppingEvent e) -> {
            FairyCombat.forgetAll(e.getServer());
            FairyTraining.forgetAll(e.getServer());
            FAIRIES.values().forEach(FairyEntity::vanish);
            FAIRIES.clear();
            HELPERS.values().forEach(l -> l.forEach(FairyEntity::vanish));
            HELPERS.clear();
        });
        bus.addListener((ServerStoppedEvent e) -> { FAIRIES.clear(); HELPERS.clear(); WARNED.clear(); HAZARDS.clear(); MONSTERS_WARNED.clear(); PROGRESS.clear(); FairySpells.forgetAll(); FairyGuard.forgetAll(); FairyExplorer.forgetAll(); });

        bus.addListener((LivingEntityUseItemEvent.Finish e) -> {
            if (e.getItem().has(DataComponents.FOOD)) react(e.getEntity(), FairyEntity.Reaction.EAT);
        });
        bus.addListener((PlayerXpEvent.LevelChange e) -> { if (e.getLevels() > 0) react(e.getEntity(), FairyEntity.Reaction.LEVEL_UP); });
        bus.addListener((AdvancementEvent.AdvancementEarnEvent e) -> {
            var display = e.getAdvancement().value().display();
            if (display.isPresent() && display.get().shouldAnnounceChat()) react(e.getEntity(), FairyEntity.Reaction.LEVEL_UP);
        });
        bus.addListener(net.neoforged.bus.api.EventPriority.LOWEST, (net.neoforged.neoforge.event.entity.living.LivingDeathEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer sp && FairySpells.tryRevive(sp, e.getSource())) e.setCanceled(true);
        });
        bus.addListener((LivingDamageEvent.Post e) -> { if (e.getNewDamage() > 0) react(e.getEntity(), FairyEntity.Reaction.HURT); });
    }
}
