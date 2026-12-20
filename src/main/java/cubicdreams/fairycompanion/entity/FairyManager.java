package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.FairyData;
import cubicdreams.fairycompanion.data.FairyProfile;
import cubicdreams.fairycompanion.data.FairyTree;
import cubicdreams.fairycompanion.data.Acting;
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
    /** Every fairy out, by player, then by profile id, first fairy first. */
    private static final Map<UUID, java.util.LinkedHashMap<UUID, FairyEntity>> FAIRIES = new HashMap<>();

    private FairyManager() {}

    // ------------------------------------------------------------------ which fairy

    /**
     * The fairy acting right now ({@link Acting}), or the player's first fairy out. Per-fairy code calls this and gets
     * "this fairy"; menus and messages get the first one.
 */
    @Nullable
    public static FairyEntity get(ServerPlayer player) {
        var m = FAIRIES.get(player.getUUID());
        if (m == null) return null;
        UUID acting = Acting.current();
        if (acting != null) { FairyEntity f = m.get(acting); if (f != null && !f.isRemoved()) return f; }
        for (FairyEntity f : m.values()) if (!f.isRemoved()) return f;
        return null;
    }

    /** Every fairy out for this player, first one first. */
    public static java.util.List<FairyEntity> all(ServerPlayer player) {
        var m = FAIRIES.get(player.getUUID());
        return m == null ? java.util.List.of() : m.values().stream().filter(f -> !f.isRemoved()).toList();
    }

    /** The fairies out besides the first one. */
    public static java.util.List<FairyEntity> helpers(ServerPlayer player) {
        var l = all(player);
        return l.size() <= 1 ? java.util.List.of() : l.subList(1, l.size());
    }

    /** Key for per-fairy memories (cooldowns, targets): the acting fairy, or the first one, or the player. */
    public static UUID key(ServerPlayer p) {
        UUID a = Acting.current();
        if (a != null) return a;
        FairyProfile first = p.getData(FairyCompanion.FAIRY_DATA).firstProfile();
        return first != null ? first.id() : p.getUUID();
    }

    /** Every memory key this player may have used (roster ids and the player's own id), for cleaning up on log out. */
    public static java.util.List<UUID> keys(ServerPlayer p) {
        java.util.List<UUID> l = new java.util.ArrayList<>();
        l.add(p.getUUID());
        for (FairyProfile q : p.getData(FairyCompanion.FAIRY_DATA).roster()) l.add(q.id());
        return l;
    }

    /** Runs {@code action} once for every fairy out, with that fairy acting. */
    public static void forEachOut(ServerPlayer p, java.util.function.Consumer<FairyEntity> action) {
        for (FairyEntity f : all(p)) Acting.as(f.getProfileId(), () -> action.accept(f));
    }

    /**
     * The fairy that should speak or act for the whole group: the one out with the highest tier in {@code branch} who has
     * {@code ability} (any fairy when {@code ability} is free). Ties go to the first fairy. Null if none has it.
 */
    @Nullable
    public static FairyEntity best(ServerPlayer p, @Nullable FairyTree.Branch branch, FairyTree.Ability ability) {
        FairyData d = p.getData(FairyCompanion.FAIRY_DATA);
        FairyEntity best = null;
        int bestTier = -1;
        for (FairyEntity f : all(p)) {
            FairyProfile q = d.profile(f.getProfileId());
            if (q == null || !q.has(ability) || q.happiness() <= 0) continue;
            int t = branch == null ? 0 : q.tier(branch);
            if (t > bestTier) { bestTier = t; best = f; }
        }
        return best;
    }

    /** Runs {@code action} as the best fairy for this job (see {@link #best}); does nothing if no fairy out has it. */
    public static void asBest(ServerPlayer p, @Nullable FairyTree.Branch branch, FairyTree.Ability ability, Runnable action) {
        FairyEntity f = best(p, branch, ability);
        if (f != null) Acting.as(f.getProfileId(), action);
    }

    // ------------------------------------------------------------------ keeping the fairies out

    /** Creates, moves or removes the player's fairies to match their data. */
    public static void ensure(ServerPlayer player) {
        FairyData data = player.getData(FairyCompanion.FAIRY_DATA);
        var have = FAIRIES.computeIfAbsent(player.getUUID(), k -> new java.util.LinkedHashMap<>());
        boolean alive = player.isAlive() && !player.isSpectator() && !player.isRemoved() && !FairyGrave.watching(player); // grave watch: they stay at the spot
        java.util.List<UUID> want = alive ? data.outIds() : java.util.List.of();
        have.entrySet().removeIf(e -> {
            FairyEntity f = e.getValue();
            boolean keep = !f.isRemoved() && f.level() == player.level() && want.contains(e.getKey()) && !lost(f, player);
            if (!keep) f.vanish();
            return !keep;
        });
        java.util.LinkedHashMap<UUID, FairyEntity> ordered = new java.util.LinkedHashMap<>();
        for (int i = 0; i < want.size(); i++) {
            UUID id = want.get(i);
            FairyProfile prof = data.profile(id);
            FairyEntity f = have.get(id);
            if (f == null) {
                f = FairyCompanion.FAIRY.get().create(player.serverLevel());
                if (f == null || prof == null) continue;
                Vec3 eye = player.getEyePosition();
                f.moveTo(eye.x, eye.y + 0.3, eye.z, 0, 0);
                f.setup(player, prof, data.light());
                player.serverLevel().addFreshEntity(f);
                f.teleportToOwner(player);
            }
            f.setLightOn(i == 0 && data.light()); // one light per player is plenty
            ordered.put(id, f);
        }
        have.clear();
        have.putAll(ordered);
    }

    /** Further than this from you, a fairy counts as left behind (even in lantern mode or on a Big job she's closer). */
    public static final double LOST_DISTANCE = 96;

    /**
     * 1.0.4 (play test: after a Fairy ring trip home every fairy was missing until put to rest and brought out):
     * a long teleport can move a fairy into a part of the world that doesn't tick yet, or leave her far behind, and then she
     * hangs there, frozen, while the mod still counts her as out. Such a fairy is replaced by a fresh one at your side: when
     * she's more than {@link #LOST_DISTANCE} blocks away, or isn't ticking while you are.
 */
    static boolean lost(FairyEntity f, ServerPlayer player) {
        if (f.distanceToSqr(player) > LOST_DISTANCE * LOST_DISTANCE) return true;
        net.minecraft.server.level.ServerLevel level = player.serverLevel();
        return level.isPositionEntityTicking(player.blockPosition()) && !level.isPositionEntityTicking(f.blockPosition());
    }

    public static void remove(ServerPlayer player) {
        var m = FAIRIES.remove(player.getUUID());
        if (m != null) m.values().forEach(FairyEntity::vanish);
    }

    /**
     * A wild fairy you tamed (her rounds won, or her love given) becomes this player's companion: the first one comes out at once, later
     * ones join the roster and come out while there's room. The player gets a Fairy Bottle if they have none.
 */
    public static void befriend(ServerPlayer p, int color) { befriend(p, color, ""); }

    /** 0.27.0: {@code love} (an item id, may be empty) becomes her favourite thing. */
    public static void befriend(ServerPlayer p, int color, String love) { befriend(p, color, love, null); }

    /** 0.31.0 (W1): {@code trait} (may be null: random) is the trait she had in the wild. */
    public static void befriend(ServerPlayer p, int color, String love, @javax.annotation.Nullable FairyProfile.Trait trait) {
        FairyData d = p.getData(FairyCompanion.FAIRY_DATA);
        if (d.roster().size() >= FairyData.MAX_ROSTER) {
            p.displayClientMessage(FairyVoice.msg("message.cubicdreams_fairy_companion.roster_full", FairyData.MAX_ROSTER), false);
            return;
        }
        boolean first = d.firstProfile() == null;
        FairyProfile made0 = FairyProfile.create(p.getRandom());
        FairyProfile made = (trait == null ? made0 : made0.withTrait(trait)).withColor(color);
        made = FairyArch.firstEnemy(made, p.serverLevel(), p.blockPosition(), p.getRandom()); // 0.38.0: from where you befriended her
        FairyProfile np = love.isEmpty() ? made : made.withExtra(FairyFavourite.KEY, love);
        d = d.withNewFairy(np);
        if (first) d = d.withSummoned(true);
        else if (d.chosenIds().size() < FairyData.maxOut()) d = d.withOut(np.id(), true);
        p.setData(FairyCompanion.FAIRY_DATA, d);
        ensure(p);
        if (!p.getInventory().hasAnyMatching(st -> st.is(FairyCompanion.FAIRY_BOTTLE.get()))) {
            var bottle = new net.minecraft.world.item.ItemStack(FairyCompanion.FAIRY_BOTTLE.get());
            if (!p.getInventory().add(bottle)) p.drop(bottle, false);
        }
        p.sendSystemMessage(FairyVoice.msg(first ? "message.cubicdreams_fairy_companion.befriended_first" : "message.cubicdreams_fairy_companion.befriended_more",
                Component.translatable("trait.cubicdreams_fairy_companion." + np.trait())).withStyle(net.minecraft.ChatFormatting.LIGHT_PURPLE));
        FairyMemories.befriended(p, np.id());
        p.playNotifySound(FairyCompanion.SOUND_TUNE_BEFRIEND.get(), net.minecraft.sounds.SoundSource.NEUTRAL, 1.0F, 1.0F); // 0.39.0
        FairyEntity f = entityOf(p, np.id());
        if (f != null) f.react(FairyEntity.Reaction.LEVEL_UP);
    }

    /** No more boosting a leader: kept at 1 for older call sites. */
    public static double helperBoost(ServerPlayer p) { return 1.0; }

    // ---- trips and rest: count down only while the player is online

    /** Called every second for every fairy in the roster. */
    private static void tickAway(ServerPlayer p) {
        FairyData d = p.getData(FairyCompanion.FAIRY_DATA);
        boolean changed = false;
        java.util.List<FairyProfile> back = new java.util.ArrayList<>();
        for (FairyProfile q : d.roster()) {
            if (!q.isAway()) continue;
            long left = q.awayTicks() - 20;
            d = d.withProfile(q.id(), x -> x.withAway(left > 0 ? x.away() : "", Math.max(0, left)));
            changed = true;
            if (left <= 0) back.add(q);
        }
        if (!changed) return;
        p.setData(FairyCompanion.FAIRY_DATA, d);
        for (FairyProfile q : back) {
            if ("rest".equals(q.away())) p.displayClientMessage(FairyVoice.msg(q.traitEnum(), "message.cubicdreams_fairy_companion.recovered", displayName(q.name())), false);
            else FairyTrips.returned(p, q);
        }
        if (!back.isEmpty()) ensure(p);
    }

    /** Minutes the first fairy still rests after a sacrifice, or 0. */
    public static long restingMinutes(ServerPlayer p) {
        FairyProfile q = p.getData(FairyCompanion.FAIRY_DATA).firstProfile();
        long left = q == null || !"rest".equals(q.away()) ? 0 : q.awayTicks();
        return left > 0 ? (left + 1199) / 1200 : 0;
    }

    public static Component displayName(String name) {
        return name.isEmpty() ? Component.translatable("entity.cubicdreams_fairy_companion.fairy") : Component.literal(name);
    }

    /** The fairy entity out in the world for this profile, or null if she isn't out. */
    @Nullable
    public static FairyEntity entityOf(ServerPlayer p, UUID profile) {
        var m = FAIRIES.get(p.getUUID());
        FairyEntity f = m == null ? null : m.get(profile);
        return f != null && !f.isRemoved() ? f : null;
    }

    /** Changes one fairy's profile and shows the result on her entity if she's out. */
    /** 1.0.2 (play test 3): being ignored, rain and darkness can't take her below this on their own. */
    public static final int WEATHER_FLOOR = 25;

    /** Happiness after these minute losses: they stop at {@link #WEATHER_FLOOR}, and never lower her if she's already below it. */
    public static int weatherLoss(int h, int loss) { return h <= WEATHER_FLOOR ? h : Math.max(WEATHER_FLOOR, h - loss); }

    public static void updateFairy(ServerPlayer p, UUID profile, java.util.function.UnaryOperator<FairyProfile> change) {
        FairyData d = p.getData(FairyCompanion.FAIRY_DATA).withProfile(profile, change);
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
    }

    private static final Map<UUID, Progress> PROGRESS = new HashMap<>();

    /** Gives the acting fairy XP and announces new tree points. */
    public static void addXp(ServerPlayer player, int amount) {
        if (amount <= 0) return;
        FairyData before = player.getData(FairyCompanion.FAIRY_DATA);
        FairyProfile p = before.leaderProfile();
        if (p == null) return;
        int earnedBefore = p.earnedPoints();
        FairyData after = before.withProfile(p.id(), x -> x.addXp(amount));
        player.setData(FairyCompanion.FAIRY_DATA, after);
        FairyProfile np = after.profile(p.id());
        if (np != null && np.earnedPoints() > earnedBefore) announcePoint(player, np);
    }

    public static void announcePoint(ServerPlayer player) {
        FairyProfile q = player.getData(FairyCompanion.FAIRY_DATA).leaderProfile();
        if (q != null) announcePoint(player, q);
    }

    private static void announcePoint(ServerPlayer player, FairyProfile q) {
        player.sendSystemMessage(FairyVoice.msg("message.cubicdreams_fairy_companion.new_point", displayName(q.name())));
        FairyEntity f = entityOf(player, q.id());
        if (f != null) f.react(FairyEntity.Reaction.LEVEL_UP);
    }

    /** XP for doing a job (fetching, a warning, a find, a spell) for the acting fairy; 0.38.0: shares the together cap ({@link FairyXp}). */
    public static void jobXp(ServerPlayer player, int amount) {
        FairyProfile lead = player.getData(FairyCompanion.FAIRY_DATA).leaderProfile();
        if (lead != null) FairyXp.earn(player, lead.id(), FairyXp.Source.JOB, amount);
    }

    /** Once a second per player: trips, activity, sparkle refill and (once a minute) happiness and fairy XP. Public for the tests. */
    /** 0.38.0: the happiness a fairy parked at home drifts toward, and how many minutes per point she sinks above it. */
    public static int HOME_HAPPINESS = 50, HOME_SINK_MINUTES = 5;

    public static void tickSecond(ServerPlayer p) {
        tickAway(p);
        FairyFarewell.tickSecond(p); // 1.1.0: reunions
        FairyPrecious.tickSecond(p); // 1.1.0: borrowed things come back
        FairyQuests.tickSecond(p); // 1.2.0: little quests
        FairyEvents.tickSecond(p); // 1.3.0: random events
        Adventures.tick(p);
        Progress pr = PROGRESS.computeIfAbsent(p.getUUID(), k -> new Progress());
        boolean moved = p.position().distanceToSqr(pr.lastPos) > 0.01 || Math.abs(p.getYRot() - pr.lastYaw) > 1;
        pr.lastPos = p.position();
        pr.lastYaw = p.getYRot();
        pr.activeTicksAgo = moved ? 0 : pr.activeTicksAgo + 20;
        boolean active = pr.activeTicksAgo < 5 * 60 * 20;
        boolean minute = p.server.getTickCount() % 1200 < 20;
        FairyData d = p.getData(FairyCompanion.FAIRY_DATA);
        if (d.roster().isEmpty()) return;
        double moon = moonlight(p);
        int bestSpent = 0;
        for (FairyProfile q : d.outProfiles()) bestSpent = Math.max(bestSpent, q.spentPoints());
        java.util.List<UUID> out = d.outIds();
        var homes = FairyHouse.residences(p);
        for (FairyProfile prof : d.roster()) {
            var residence = homes.get(prof.id());
            boolean home = residence != null && !out.contains(prof.id()) && !prof.isAway();
            FairyEntity f = entityOf(p, prof.id());
            double refill = cubicdreams.fairycompanion.Config.SPARKLE_REFILL.get() * FairyTraits.refill(prof.traitEnum(), p.serverLevel());
            if (f != null) refill *= (f.isPerched() ? 2 : 1) * moon;
            else if (home) refill *= 2 + 0.2 * FairyHouse.comfortAt(p, residence);   // the fairy house; 0.31.0 (W6): cosier with decorations
            if (FairySpells.exhausted(prof, p.server.overworld().getGameTime())) refill = 0; // 0.24.0: after a Rekindle
            FairyProfile next = prof.withSparkle(prof.currentSparkle() + (float) refill);
            next = FairyFocus.checkHide(p, FairyFocus.tickSecond(p, next));
            if (minute && f != null) {
                // once a minute: happiness drifts up with company, down when ignored, in the rain or in the dark
                int h = next.happiness();
                int loss = 0;
                if (f.secondsSincePetted() > 30 * 60) loss += 2;
                else if (active && h < cubicdreams.fairycompanion.Config.COMPANY_JOY_CAP.get()) h += 1; // 0.41.0 (play test 2): company only up to 75
                if (f.isRainedOn() && !FairyBond.lovesRain(prof)) loss += 2; // 0.30.0 (B6): a Dreamy fairy loves the rain
                if (f.isInDarkness()) loss += 1;
                h = weatherLoss(h, loss);
                int iron = FairyWishes.ironPieces(p); // 0.26.0: iron bothers her, but never below 50 from that alone
                if (iron >= 2 && h > 50) h = Math.max(50, h - iron / 2);
                next = next.withHappiness(h);
            } else if (minute && home) {
                // 0.38.0 (review): home pulls her toward a content 50 from both sides. Below, she cheers up (faster when
                // it's cosy); above, she slowly misses you (1 point every 5 minutes). Above 50 takes you.
                int h = next.happiness();
                if (h < HOME_HAPPINESS) h = Math.min(HOME_HAPPINESS, h + 2 + FairyHouse.comfortAt(p, residence) / 2);
                else if (h > HOME_HAPPINESS && p.server.overworld().getGameTime() / 1200 % HOME_SINK_MINUTES == 0) h--;
                next = next.withHappiness(h);
            }
            if (minute && !next.ready(FairyQuests.GLOW, p.server.overworld().getGameTime())) // 1.3.1: glowing after a finished quest
                next = next.withHappiness(Math.min(100, next.happiness() + FairyQuests.GLOW_JOY));
            FairyProfile n = next;
            d = d.withProfile(prof.id(), x -> n);
            if (f != null) f.syncProfile(n);
            if (f != null && out.contains(prof.id())) FairyKnacks.tickSecond(p, f, n); // 0.38.0: trait knacks before the real ability
        }
        p.setData(FairyCompanion.FAIRY_DATA, d);
        if (minute && active) {
            // learning together: a new fairy learns half again as fast while a much more experienced one is out with her
            for (UUID id : out) {
                FairyProfile q = p.getData(FairyCompanion.FAIRY_DATA).profile(id);
                if (q == null) continue;
                double xp = cubicdreams.fairycompanion.Config.XP_PER_MINUTE.get();
                if (bestSpent - q.spentPoints() >= 5) xp *= 1.5;
                FairyEntity e = entityOf(p, id);
                FairyXp.earn(p, id, FairyXp.Source.TIME, xp, e != null && e.distanceToSqr(p) <= 36);
            }
        }
        FairyEntity first = get(p);
        if (first != null) {
            FairyLife.tickSecond(p);
        }
    }

    // ---- sparkle

    /** Sparkle refills faster at night under the open sky, fastest under a full moon (overworld). */
    public static double moonlight(ServerPlayer p) {
        var level = p.serverLevel();
        if (!level.dimensionType().hasSkyLight() || !level.isNight() || !level.canSeeSky(p.blockPosition().above())) return 1.0;
        return 1.25 + 0.75 * level.getMoonBrightness(); // 1.25 (new moon) to 2.0 (full moon)
    }

    /** Spends the acting fairy's sparkle if there is enough. Free costs always succeed; death recovery makes everything free. */
    public static boolean spend(ServerPlayer p, float cost) {
        if (cost <= 0 || FairyGrave.recoveryActive(p)) return true;
        FairyData d = p.getData(FairyCompanion.FAIRY_DATA);
        FairyProfile prof = d.leaderProfile();
        if (prof == null || prof.currentSparkle() < cost) return false;
        FairyProfile next = prof.withSparkle(prof.currentSparkle() - cost);
        p.setData(FairyCompanion.FAIRY_DATA, d.withProfile(prof.id(), x -> next));
        FairyEntity f = entityOf(p, prof.id());
        if (f != null) f.syncProfile(next);
        return true;
    }

    /** The acting fairy's sparkle (unlimited during death recovery). */
    public static float sparkle(ServerPlayer p) {
        if (FairyGrave.recoveryActive(p)) return 100000F;
        FairyProfile prof = p.getData(FairyCompanion.FAIRY_DATA).leaderProfile();
        return prof == null ? 0 : prof.currentSparkle();
    }

    /** Applies a change to the acting fairy and updates her entity. */
    public static void updateLeader(ServerPlayer p, java.util.function.UnaryOperator<FairyProfile> change) {
        FairyProfile q = p.getData(FairyCompanion.FAIRY_DATA).leaderProfile();
        if (q != null) updateFairy(p, q.id(), change);
    }

    // ---- warnings: tool or armour about to break, very hungry

    private static final Map<UUID, java.util.Set<String>> WARNED = new HashMap<>();

    public static void checkWarnings(ServerPlayer p) {
        FairyEntity f = best(p, null, FairyTree.Ability.WARNINGS); // switched off on every fairy out: no gear and hunger warnings
        if (f == null || !cubicdreams.fairycompanion.Config.WARNINGS.get()) return;
        java.util.Set<String> warned = WARNED.computeIfAbsent(p.getUUID(), k -> new java.util.HashSet<>());
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (slot.getType() == EquipmentSlot.Type.ANIMAL_ARMOR) continue;
            ItemStack s = p.getItemBySlot(slot);
            String key = slot.getName();
            if (s.isDamageableItem() && s.getMaxDamage() - s.getDamageValue() <= Math.max(5, s.getMaxDamage() / 20)) {
                String id = key + "|" + BuiltInRegistries.ITEM.getKey(s.getItem());
                if (warned.add(id)) { warned.removeIf(w -> w.startsWith(key + "|") && !w.equals(id)); f.alert(p, FairyVoice.warn(f, "message.cubicdreams_fairy_companion.warn_durability", s.getMaxDamage() - s.getDamageValue() <= Math.max(2, s.getMaxDamage() / 100), s.getHoverName())); return; }
            } else warned.removeIf(w -> w.startsWith(key + "|"));
        }
        int food = p.getFoodData().getFoodLevel();
        if (food <= 6 && !p.isCreative()) {
            if (warned.add("food")) f.alert(p, FairyVoice.warn(f, "message.cubicdreams_fairy_companion.warn_hunger", food <= 2));
        } else if (food > 10) warned.remove("food");
    }

    // ---- hazards: lava right next to you, a deep drop ahead

    private static final class HazardMemory {
        Vec3 lastPos = Vec3.ZERO;
        long quietUntil;
        @Nullable net.minecraft.core.BlockPos active;
        java.util.List<net.minecraft.core.BlockPos> outline = java.util.List.of();
        boolean activeLava;
        long lastOutline;
        final java.util.Set<net.minecraft.core.BlockPos> explosivesSeen = new java.util.HashSet<>();
    }

    /** Blocks that blow up: TNT, plus whatever a pack adds to the tag. */
    public static final net.minecraft.tags.TagKey<net.minecraft.world.level.block.Block> EXPLOSIVES =
            net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.BLOCK, net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(FairyCompanion.MODID, "explosives"));
    private static int explosiveRadius(ServerPlayer p) {
        return Math.min(16, (int) cubicdreams.fairycompanion.Config.byTier(cubicdreams.fairycompanion.Config.HAZARD_RADIUS.get(), p.getData(FairyCompanion.FAIRY_DATA).tier(FairyTree.Branch.HAZARDS)));
    }

    /**
     * Every second: explosives within 8 blocks stay outlined while you're near them, and the first time it sees new ones
     * the fairy says so and flies over. Spots are forgotten once you're 24 blocks away, so it warns again when you come back.
 */
    private static void checkExplosives(ServerPlayer p, FairyEntity f, HazardMemory h) {
        net.minecraft.core.BlockPos feet = p.blockPosition();
        int EXPLOSIVE_RADIUS = explosiveRadius(p);
        h.explosivesSeen.removeIf(q -> q.distSqr(feet) > (EXPLOSIVE_RADIUS + 16) * (EXPLOSIVE_RADIUS + 16));
        java.util.List<net.minecraft.core.BlockPos> found = new java.util.ArrayList<>();
        // 0.32.0 (X1): up to 33×33×33 blocks every second; sections without explosives are skipped
        FairyScan.box(p.level(), feet.offset(-EXPLOSIVE_RADIUS, -EXPLOSIVE_RADIUS, -EXPLOSIVE_RADIUS), feet.offset(EXPLOSIVE_RADIUS, EXPLOSIVE_RADIUS, EXPLOSIVE_RADIUS),
                s -> s.is(EXPLOSIVES), (q, s) -> found.add(q.immutable()));
        if (found.isEmpty()) return;
        cubicdreams.fairycompanion.net.HighlightPayload.send(p, cubicdreams.fairycompanion.net.HighlightPayload.OUTLINE, FairyEntity.ALERT_HAZARD, 30, found);
        net.minecraft.core.BlockPos fresh = found.stream().filter(q -> !h.explosivesSeen.contains(q))
                .min(java.util.Comparator.comparingDouble(q -> q.distSqr(feet))).orElse(null);
        h.explosivesSeen.addAll(found);
        if (fresh == null || h.active != null) return;
        f.warnHazard(p, fresh, FairyVoice.warn(f, "message.cubicdreams_fairy_companion.warn_explosive", fresh.distSqr(feet) <= 16, p.level().getBlockState(fresh).getBlock().getName(),
                FairyTrails.where(p, net.minecraft.world.phys.Vec3.atCenterOf(fresh))));
        FairyTrails.toBlock(p, fresh, FairyEntity.ALERT_HAZARD, 100);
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
        if (p.tickCount % 20 == 0 && p.getData(FairyCompanion.FAIRY_DATA).has(FairyTree.Ability.WATCHFUL)) checkExplosives(p, f, h);

        // keep watching the danger it warned about while you stay near it: it hovers there, glowing, until you move away
        if (h.active != null) {
            boolean still = !h.activeLava || p.level().getFluidState(h.active).is(net.minecraft.tags.FluidTags.LAVA);
            double d = Math.sqrt(h.active.distToCenterSqr(p.position()));
            if (still && d <= RELEASE_DISTANCE) {
                f.holdHazard(h.active, d);
                if (now - h.lastOutline >= 10) {
                    h.lastOutline = now;
                    cubicdreams.fairycompanion.net.HighlightPayload.send(p, cubicdreams.fairycompanion.net.HighlightPayload.OUTLINE, FairyEntity.ALERT_HAZARD, 15, h.outline);
                    FairyTrails.toBlock(p, h.active, FairyEntity.ALERT_HAZARD, 15);
                }
                return;
            }
            FairyTrails.stop(p, h.active);
            h.active = null;
            h.quietUntil = now + 40; // a moment's pause, so it doesn't flicker at the edge of the range
        }
        if (now < h.quietUntil) return;

        int radius = (int) cubicdreams.fairycompanion.Config.byTier(cubicdreams.fairycompanion.Config.HAZARD_RADIUS.get(), p.getData(FairyCompanion.FAIRY_DATA).tier(FairyTree.Branch.HAZARDS));
        boolean noFire = p.fireImmune() || p.hasEffect(net.minecraft.world.effect.MobEffects.FIRE_RESISTANCE)
                || !p.getData(FairyCompanion.FAIRY_DATA).has(FairyTree.Ability.LAVA); // 0.38.0: lava from Hazards 2
        net.minecraft.core.BlockPos lava = noFire ? null : nearbyLava(p, move, 3);
        // further out (the tier's radius), once a second: lava you're heading towards
        if (lava == null && !noFire && radius > 3 && p.tickCount % 20 == 0 && move.lengthSqr() > 0.04) lava = nearbyLava(p, move, radius);
        net.minecraft.core.BlockPos spot = lava != null ? lava : dropAhead(p, move);
        if (spot == null) return;
        h.active = spot;
        h.activeLava = lava != null;
        h.lastOutline = now;
        // the whole pool or the whole edge, not just one block (0.24.0)
        h.outline = lava != null ? lavaPool(p.level(), spot, 16) : dropEdge(p.level(), spot, 16);
        f.warnHazard(p, spot, FairyVoice.warn(f, lava != null ? "message.cubicdreams_fairy_companion.warn_lava" : "message.cubicdreams_fairy_companion.warn_drop",
                lava != null ? spot.distToCenterSqr(p.position()) <= 3.5 * 3.5 : p.isSprinting(),
                FairyTrails.where(p, net.minecraft.world.phys.Vec3.atCenterOf(spot))));
        cubicdreams.fairycompanion.net.HighlightPayload.send(p, cubicdreams.fairycompanion.net.HighlightPayload.OUTLINE, FairyEntity.ALERT_HAZARD, 15, h.outline);
        FairyTrails.toBlock(p, spot, FairyEntity.ALERT_HAZARD, 15);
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
    private static net.minecraft.core.BlockPos nearbyLava(ServerPlayer p, Vec3 move, int r) {
        net.minecraft.core.BlockPos feet = p.blockPosition(), best = null;
        double bestD = Double.MAX_VALUE;
        // from 4 below the feet: a lava pit sunk into the ground counts too, not just lava at your own level
        java.util.List<net.minecraft.core.BlockPos> lava = new java.util.ArrayList<>(); // 0.32.0 (X1): sections without lava are skipped
        FairyScan.box(p.level(), feet.offset(-r, -4, -r), feet.offset(r, 1, r), s -> s.getFluidState().is(net.minecraft.tags.FluidTags.LAVA), (q, s) -> lava.add(q.immutable()));
        for (net.minecraft.core.BlockPos q : lava) {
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

    /** The lava touching this block (same level or one up or down), nearest first, up to {@code max}: the whole pool to outline. */
    public static java.util.List<net.minecraft.core.BlockPos> lavaPool(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos start, int max) {
        return flood(start, max, 1, q -> level.getFluidState(q).is(net.minecraft.tags.FluidTags.LAVA));
    }

    /** The open drop spots along the same edge as this one (same level, each a drop of hazardDropHeight or more), up to {@code max}. */
    public static java.util.List<net.minecraft.core.BlockPos> dropEdge(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos start, int max) {
        int need = cubicdreams.fairycompanion.Config.HAZARD_DROP_HEIGHT.get();
        // 0.32.1 (F3): walk along the rim (open spots with ground beside them), one block up or down to follow a sloping edge, and
        // across short stretches where the fall is shallow, so a long ravine edge is marked as a whole and not just the one
        // block she measured. Only the deep spots are marked.
        java.util.function.Predicate<net.minecraft.core.BlockPos> rim = q -> {
            if (!level.isInWorldBounds(q) || !level.getBlockState(q).getCollisionShape(level, q).isEmpty() || !level.getFluidState(q).isEmpty()) return false;
            if (level.getBlockState(q.below()).getCollisionShape(level, q.below()).isEmpty() == false) return false; // ground under it: not over the drop
            for (var dir : net.minecraft.core.Direction.Plane.HORIZONTAL) {
                var n = q.relative(dir); // a spot you could stand on beside it: open, with ground under it
                if (level.getBlockState(n).getCollisionShape(level, n).isEmpty() && !level.getBlockState(n.below()).getCollisionShape(level, n.below()).isEmpty()) return true;
            }
            return false;
        };
        java.util.function.Predicate<net.minecraft.core.BlockPos> deep = q -> {
            int fall = 0;
            var c = q;
            while (fall <= need && level.isInWorldBounds(c) && level.getBlockState(c).getCollisionShape(level, c).isEmpty() && level.getFluidState(c).isEmpty()) { fall++; c = c.below(); }
            return fall > need || !level.isInWorldBounds(c);
        };
        java.util.List<net.minecraft.core.BlockPos> out = new java.util.ArrayList<>(java.util.List.of(start));
        java.util.ArrayDeque<net.minecraft.core.BlockPos> queue = new java.util.ArrayDeque<>(out);
        java.util.Set<net.minecraft.core.BlockPos> seen = new java.util.HashSet<>(out);
        while (!queue.isEmpty() && out.size() < max) {
            var q = queue.poll();
            for (int y = -1; y <= 1; y++)
                for (var dir : net.minecraft.core.Direction.Plane.HORIZONTAL) {
                    var n = q.relative(dir).above(y);
                    if (Math.abs(n.getX() - start.getX()) + Math.abs(n.getZ() - start.getZ()) > max || !seen.add(n) || !rim.test(n)) continue;
                    queue.add(n);
                    if (deep.test(n)) { out.add(n); if (out.size() >= max) return out; }
                }
        }
        return out;
    }

    /** Breadth-first from {@code start} through horizontal neighbours (and up to {@code dy} up or down), nearest first. */
    private static java.util.List<net.minecraft.core.BlockPos> flood(net.minecraft.core.BlockPos start, int max, int dy, java.util.function.Predicate<net.minecraft.core.BlockPos> ok) {
        java.util.List<net.minecraft.core.BlockPos> out = new java.util.ArrayList<>(java.util.List.of(start));
        java.util.ArrayDeque<net.minecraft.core.BlockPos> queue = new java.util.ArrayDeque<>(out);
        java.util.Set<net.minecraft.core.BlockPos> seen = new java.util.HashSet<>(out);
        while (!queue.isEmpty() && out.size() < max) {
            var q = queue.poll();
            for (int y = -dy; y <= dy; y++)
                for (var dir : net.minecraft.core.Direction.Plane.HORIZONTAL) {
                    var n = q.relative(dir).above(y);
                    if (n.distManhattan(start) > max || !seen.add(n) || !ok.test(n)) continue;
                    out.add(n);
                    queue.add(n);
                    if (out.size() >= max) return out;
                }
        }
        return out;
    }

    /** Standing at the edge of a dangerous drop (for Forethought: featherfall ready), even without moving. */

    static boolean dropNear(ServerPlayer p) {
        var level = p.level();
        int need = cubicdreams.fairycompanion.Config.HAZARD_DROP_HEIGHT.get();
        net.minecraft.core.BlockPos feet = net.minecraft.core.BlockPos.containing(p.getX(), p.getY() + 0.1, p.getZ());
        for (var dir : net.minecraft.core.Direction.Plane.HORIZONTAL) {
            net.minecraft.core.BlockPos q = feet.relative(dir);
            if (!level.getBlockState(q).getCollisionShape(level, q).isEmpty()) continue;
            int fall = 0;
            net.minecraft.core.BlockPos c = q;
            while (fall <= need && level.isInWorldBounds(c) && level.getBlockState(c).getCollisionShape(level, c).isEmpty() && level.getFluidState(c).isEmpty()) { fall++; c = c.below(); }
            if (fall > need) return true;
        }
        return false;
    }

    // ---- monsters: something that is after you from behind or out of sight, or a creeper about to blow

    private static final Map<UUID, Map<Integer, Long>> MONSTERS_WARNED = new HashMap<>();
    /** Per player: when she last warned about each hissing creeper (again after 3 s). */
    private static final Map<UUID, Map<Integer, Long>> HISS_WARNED = new HashMap<>();

    /**
     * Called every 10 ticks. 0.37.0 (): each monster is announced once while it stays around;
     * gone (out of range) for 30 s, it's forgotten. A hissing creeper next to you is warned about every 3 s.
 */
    public static void checkMonsters(ServerPlayer p) {
        FairyEntity f = get(p);
        FairyData data = p.getData(FairyCompanion.FAIRY_DATA);
        if (f == null || !cubicdreams.fairycompanion.Config.MONSTER_WARNINGS.get() || !data.has(FairyTree.Ability.PESTER)) return;
        if (p.isCreative() || p.isSpectator() || p.level().getDifficulty() == net.minecraft.world.Difficulty.PEACEFUL) return;
        long now = p.serverLevel().getGameTime();
        Map<Integer, Long> warned = MONSTERS_WARNED.computeIfAbsent(p.getUUID(), k -> new HashMap<>());
        Map<Integer, Long> hissed = HISS_WARNED.computeIfAbsent(p.getUUID(), k -> new HashMap<>());
        warned.values().removeIf(t -> now - t > 600);
        hissed.values().removeIf(t -> now - t > 60);
        int r = warnRadius(data);
        java.util.List<net.minecraft.world.entity.LivingEntity> after = new java.util.ArrayList<>();
        net.minecraft.world.entity.LivingEntity pick = null;
        boolean pickUrgent = false;
        double pickD = Double.MAX_VALUE;
        for (var m : p.level().getEntitiesOfClass(net.minecraft.world.entity.Mob.class, p.getBoundingBox().inflate(r), m -> m.isAlive() && isHostileTo(m, p))) {
            after.add(m);
            boolean urgent = m instanceof net.minecraft.world.entity.monster.Creeper c && c.getSwellDir() > 0 && c.distanceToSqr(p) < 6 * 6;
            if (warned.containsKey(m.getId())) { warned.put(m.getId(), now); if (!urgent) continue; } // still around: no repeat
            if (!urgent && (p.getLastHurtMob() == m || p.getLastHurtByMob() == m && p.tickCount - p.getLastHurtByMobTimestamp() < 100)) { warned.put(m.getId(), now); continue; } // you know about it
            if (urgent && hissed.containsKey(m.getId())) continue;
            if (!urgent && !sneaky(p, m)) { warned.put(m.getId(), now); continue; } // 0.37.0: in front of you and in sight: you've seen it
            double d = m.distanceToSqr(p) * (urgent ? 0.01 : 1);
            if (d < pickD) { pickD = d; pick = m; pickUrgent = urgent; }
        }
        if (pick == null) return;
        warned.put(pick.getId(), now);
        if (pickUrgent) hissed.put(pick.getId(), now);
        Component dir = FairyTrails.where(p, pick.position().add(0, pick.getBbHeight() * 0.5, 0));
        double dist = pick.distanceTo(p);
        Component msg = pickUrgent ? FairyVoice.warn(f, "message.cubicdreams_fairy_companion.warn_creeper", true, pick.getName(), dir)
                : behind(p, pick) ? FairyVoice.warn(f, "message.cubicdreams_fairy_companion.warn_monster_behind", dist <= 5, pick.getName())
                : FairyVoice.warn(f, "message.cubicdreams_fairy_companion.warn_monster_hidden", dist <= 8, pick.getName(), dir);
        f.warnMonster(p, pick, msg, pickUrgent);
        FairyTrails.toEntity(p, pick, FairyEntity.ALERT_MONSTER, 160);
        jobXp(p, 1);
        if (data.has(FairyTree.Ability.MARK))
            cubicdreams.fairycompanion.net.HighlightPayload.sendEntities(p, FairyEntity.ALERT_MONSTER, 100, after.stream().map(net.minecraft.world.entity.Entity::getId).toList());
    }

    /** How far she warns about monsters: the config radius, her trait, and 4 blocks more from Combat 2 ("warns earlier", 0.26.2). */
    public static int warnRadius(FairyData data) {
        FairyProfile q = data.leaderProfile();
        int r = cubicdreams.fairycompanion.Config.MONSTER_RADIUS.get() + (q == null ? 0 : FairyTraits.warningRadius(q.traitEnum()));
        if (data.tier(FairyTree.Branch.COMBAT) >= 2) r += 4;
        return Math.max(4, r);
    }

    /** A monster that is targeting you, or an angry neutral mob (enderman, piglin, wolf ...) that is angry at you. */
    static boolean isHostileTo(net.minecraft.world.entity.Mob m, ServerPlayer p) {
        if (m.getTarget() == p) return true;
        return m instanceof net.minecraft.world.entity.NeutralMob n && n.isAngryAt(p);
    }

    private static boolean behind(ServerPlayer p, net.minecraft.world.entity.Entity m) {
        Vec3 to = m.position().subtract(p.position()).multiply(1, 0, 1);
        Vec3 look = p.getLookAngle().multiply(1, 0, 1);
        return to.lengthSqr() > 1.0E-4 && look.lengthSqr() > 1.0E-4 && look.normalize().dot(to.normalize()) < 0.2;
    }

    /** Behind you, or somewhere you can't see it (round a corner, through a wall). */
    static boolean sneaky(ServerPlayer p, net.minecraft.world.entity.Mob m) {
        return behind(p, m) || !p.hasLineOfSight(m);
    }

    private static void react(Object entity, FairyEntity.Reaction r) {
        if (entity instanceof ServerPlayer sp) {
            FairyEntity f = get(sp);
            if (f != null) f.react(r);
        }
    }

    public static void registerEvents(IEventBus bus) {
        FairyTraining.registerEvents(bus);
        FairyArch.registerEvents(bus);
        FairyXp.registerEvents(bus);
        FairyMemories.registerEvents(bus);
        FairyMoments.registerEvents(bus);
        FairyBond.registerEvents(bus);
        cubicdreams.fairycompanion.block.HeartStoneBlockEntity.registerEvents(bus);
        cubicdreams.fairycompanion.block.FairyHouseBlockEntity.registerEvents(bus); // 1.3.3: no monsters spawn near the fairy house
        FairyHelpers.registerEvents(bus);
        FairyQuests.registerEvents(bus);
        Adventures.register(bus);
        FairyEvents.registerEvents(bus);
        bus.addListener((PlayerTickEvent.Post e) -> {
            if (!(e.getEntity() instanceof ServerPlayer sp)) return;
            int t = sp.tickCount;
            FairyHelpers.tick(sp);
            FairyExplorer.tickSearch(sp); // 0.38.0: biome searches, a little every tick
            if (t % 20 == 13) FairyDuets.rescue(sp);
            if (t % 5 == 0) FairyPranks.tick(sp); // 1.2.0: pranks that play out over a few seconds
            if (t % 10 == 0) {
                FairyTrails.tick(sp);
                if (t % 20 == 0) { tickSecond(sp); FairyGrave.tickSecond(sp); FairyTrips.tickSecond(sp); FairyChatter.tickSecond(sp); FairyMoments.tickSecond(sp); FairyPersonality.tickSecond(sp); FairyShun.tickSecond(sp); FairyCircleWrath.tickSecond(sp); if (t % 100 == 0) FairyXp.checkDiscoveries(sp); FairyMoonGift.tickSecond(sp); FairyBond.tickSecond(sp); FairyPouch.tickSecond(sp); }
                ensure(sp);
                if (t % 20 == 0) checkWarnings(sp);
            }
            // checks done once for the whole group, by the fairy best at them (only one fairy speaks a warning)
            if (t % 5 == 0) asBest(sp, FairyTree.Branch.HAZARDS, FairyTree.Ability.HAZARDS, () -> checkHazards(sp));
            if (t % 10 == 3) asBest(sp, FairyTree.Branch.COMBAT, FairyTree.Ability.PESTER, () -> checkMonsters(sp));
            // each fairy does what she has learned, on her own
            if (t % 5 == 0) forEachOut(sp, f -> FairyGuard.check(sp));
            if (t % 10 == 6) forEachOut(sp, f -> FairySpells.check(sp));
            if (t % 10 == 8) forEachOut(sp, f -> FairyCombat.check(sp));
            if (t % 10 == 1) forEachOut(sp, f -> FairyTraining.check(sp));
            if (t % 20 == 11) forEachOut(sp, f -> FairyArch.check(sp));
            if (t % 2 == 0) FairySwarm.tick(sp);
            FairyCombat.tickCrit(sp); // 0.31.0 (T1)
            FairyCombat.tickFlings(sp); // 0.33.0: Thistledown throws from Combat 4
            if (t % 20 == 13) FairyFlight.tickSecond(sp); // 0.31.0 (T3)
        });
        // 0.31.0 (T1): your critical hit, followed up by her spark
        bus.addListener((net.neoforged.neoforge.event.entity.player.CriticalHitEvent e) -> {
            if (e.isCriticalHit() && e.getEntity() instanceof ServerPlayer sp && e.getTarget() instanceof net.minecraft.world.entity.LivingEntity le) FairyCombat.criticalHit(sp, le);
        });
        bus.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> {
            if (!(e.getEntity() instanceof ServerPlayer sp)) return;
            java.util.List<UUID> keys = keys(sp);
            remove(sp); WARNED.remove(sp.getUUID()); HAZARDS.remove(sp.getUUID()); MONSTERS_WARNED.remove(sp.getUUID()); HISS_WARNED.remove(sp.getUUID()); PROGRESS.remove(sp.getUUID());
            for (UUID k : keys) { FairyArch.forget(k); FairyKnacks.forget(k); FairySpells.forget(k); FairyGuard.forget(k); FairyExplorer.forget(k); }
            FairyCombat.forget(sp); FairySwarm.forget(sp); FairyShun.forget(sp); FairyCircleWrath.forget(sp); FairyXp.forget(sp); FairyTrails.forget(sp); FairyHelpers.forget(sp); FairyChatter.forget(sp); FairyMoments.forget(sp); FairyBond.forget(sp); FairyPersonality.forget(sp); FairyWaypoints.forget(sp); FairyGrave.loggedOut(sp); Adventures.forget(sp); FairyQuests.forget(sp); FairyEvents.forget(sp); FairyPranks.loggedOut(sp); FairyTraining.forget(sp); cubicdreams.fairycompanion.net.FairyMenuPayload.forget(sp); FairyFx.forget(sp);
        });
        bus.addListener((net.neoforged.neoforge.event.tick.ServerTickEvent.Post e) -> {
            if (e.getServer().getTickCount() % 20 == 0) FairyGuard.tickGlimmers(e.getServer());
            FairyMischief.serverTick(e.getServer());
            if (e.getServer().getTickCount() % 2 == 0) FairySwarm.tickDazed(e.getServer());
        });
        // a monster dazed by a Swarm can't hurt anyone (its arrows neither) until the daze ends
        bus.addListener(net.neoforged.bus.api.EventPriority.HIGH, (net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent e) -> {
            if (FairySwarm.dazed(e.getSource().getEntity()) || FairySwarm.dazed(e.getSource().getDirectEntity())) e.setCanceled(true);
        });
        // no mob ever targets a fairy (build check: the Nightmare Stalker would buff itself by hitting one)
        bus.addListener((net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent e) -> {
            if (e.getNewAboutToBeSetTarget() instanceof FairyEntity || e.getNewAboutToBeSetTarget() instanceof WildFairyEntity) e.setCanceled(true);
        });
        bus.addListener((PlayerEvent.PlayerChangedDimensionEvent e) -> { if (e.getEntity() instanceof ServerPlayer sp) { ensure(sp); FairyWaypoints.arrived(sp, e.getFrom()); } });
        bus.addListener((PlayerEvent.PlayerLoggedInEvent e) -> { if (e.getEntity() instanceof ServerPlayer sp) FairyWaypoints.send(sp); });
        bus.addListener((PlayerEvent.PlayerRespawnEvent e) -> {
            if (!(e.getEntity() instanceof ServerPlayer sp)) return;
            ensure(sp);
            if (!e.isEndConquered()) FairyGrave.respawned(sp);
        });
        bus.addListener((ServerStoppingEvent e) -> {
            FairyCombat.forgetAll(e.getServer());
            FairyMischief.undoAll();
            FairyTraining.forgetAll(e.getServer());
            FAIRIES.values().forEach(m -> m.values().forEach(FairyEntity::vanish));
            FAIRIES.clear();
            FairyDoors.forgetAll(); // after they vanished and closed their doors
        });
        bus.addListener((ServerStoppedEvent e) -> { FairyArch.forgetAll(); FairyLife.forgetAll(); FairyCircleWrath.forgetAll(); FairyXp.forgetAll(); FairyKnacks.forgetAll(); WildFairyEntity.forgetScares(); FAIRIES.clear(); WARNED.clear(); HAZARDS.clear(); MONSTERS_WARNED.clear(); HISS_WARNED.clear(); PROGRESS.clear(); FairySpells.forgetAll(); FairySwarm.forgetAll(); FairyShun.forgetAll(); FairyTrails.forgetAll();
 FairyHelpers.forgetAll(); FairyChatter.forgetAll(); FairyVoice.forgetAll(); FairyMoments.forgetAll(); FairyBond.forgetAll(); FairyPersonality.forgetAll(); FairyWaypoints.forgetAll(); FairyGrave.forgetAll(); cubicdreams.fairycompanion.block.HeartStoneBlockEntity.forgetAll(); cubicdreams.fairycompanion.block.FairyHouseBlockEntity.forgetGuarded(); FairyGuard.forgetAll(); FairyExplorer.forgetAll(); FairyRequests.forgetAll(); Adventures.clear(); FairyQuests.forgetAll(); FairyEvents.forgetAll(); FairyFx.forgetAll(); });

        bus.addListener((LivingEntityUseItemEvent.Finish e) -> {
            if (e.getItem().has(DataComponents.FOOD)) react(e.getEntity(), FairyEntity.Reaction.EAT);
        });
        bus.addListener((PlayerXpEvent.LevelChange e) -> { if (e.getLevels() > 0) react(e.getEntity(), FairyEntity.Reaction.LEVEL_UP); });
        bus.addListener((AdvancementEvent.AdvancementEarnEvent e) -> {
            var display = e.getAdvancement().value().display();
            if (display.isPresent() && display.get().shouldAnnounceChat()) react(e.getEntity(), FairyEntity.Reaction.LEVEL_UP);
        });
        // death order: a totem or another mod's save first (vanilla checks totems before this event; other mods
        // cancel it at normal priority), then Rekindle, then a fairy's sacrifice, then grave watch
        // 0.39.1 (play test: a death Rekindle didn't stop): log the death as it starts, so the debug log shows whether it reached us
        bus.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, (net.neoforged.neoforge.event.entity.living.LivingDeathEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer sp && cubicdreams.fairycompanion.FairyLog.on())
                cubicdreams.fairycompanion.FairyLog.log(sp, "death", "dying from %s (%s)", e.getSource().getMsgId(), e.getSource().typeHolder().getRegisteredName());
        });
        bus.addListener(net.neoforged.bus.api.EventPriority.LOWEST, (net.neoforged.neoforge.event.entity.living.LivingDeathEvent e) -> {
            if (!(e.getEntity() instanceof ServerPlayer sp) || e.isCanceled()) return;
            if (FairySpells.tryRevive(sp, e.getSource())) e.setCanceled(true);
            else FairyGrave.died(sp, e.getSource());
        });
        bus.addListener((LivingDamageEvent.Post e) -> {
            if (e.getNewDamage() <= 0) return;
            react(e.getEntity(), FairyEntity.Reaction.HURT);
            if (e.getEntity() instanceof ServerPlayer sp && sp.isAlive()) FairyCombat.hurtCheck(sp);
        });
    }
}
