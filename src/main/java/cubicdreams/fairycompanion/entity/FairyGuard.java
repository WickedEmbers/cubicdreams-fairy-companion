package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.Config;
import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.FairyData;
import cubicdreams.fairycompanion.data.FairyTree;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import cubicdreams.fairycompanion.data.FairyProfile;
import cubicdreams.fairycompanion.effect.FairyBlessing;
import net.minecraft.core.BlockPos;
/**
 * The Hazards tree beyond the warnings themselves, per fairy, every 5 ticks. Warnings about lava,
 * drops and explosives are in FairyManager (one fairy speaks for the group).
 * <ol>
 *   <li>Lights in the dark: in dark places she now and then makes a small glowing sparkle light that fades within a minute.</li>
 *   <li>Featherfall (slows a long fall) and Air (air when you're about to drown); cooldowns 60 s.</li>
 *   <li>Watchful: watches your health and brings a morsel that suits the biome when you're low on health or food (the TNT
 *       warning is in FairyManager).</li>
 *   <li>Forethought: protects ahead of time, cast visibly: fire protection near lava, featherfall ready near a drop, water
 *       breathing in water, night vision in a dark cave.</li>
 *   <li>Safe haven: back to the last safe ground from lava, drowning or the void, with a big whoosh. No sparkle, 2 min.</li>
 * </ol>
 * Everything she gives you is part of Fairy's Blessing.
 */
public final class FairyGuard {
    private static final class Memory {
        long nextFeather, nextSnack, nextAir, nextHaven, nextLight, nextFire, nextReady, nextBreath, nextSight;
        boolean warnedHealth;
    }

    /** The last safe ground, per player (shared by all their fairies). */
    private static final class Safe {
        @Nullable Vec3 pos;
        @Nullable net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> level;
        /**
         * 1.0.4 (, lava never whisked her away): water breathing, the air bubble and fire
         * protection are now once per dive or lava visit for the whole group, not once per cooldown per fairy. With several
         * fairies each cast in turn, and a 40 s Forethought with a 20 s cooldown came back before it wore off, so it never ended
         * and Safe haven never had a reason to fire. They come back after 3 s out of the water, or 10 s away from lava.
 */
        boolean breathUsed, airUsed, fireUsed;
        long dryAt, noLavaAt;
    }

    /** Seconds out of the water, and away from lava, before her help for the next dive or lava visit is ready again. */
    public static final int DRY_SECONDS = 3, AWAY_FROM_LAVA_SECONDS = 10;

    private static void rearm(ServerPlayer p, Safe s, long now) {
        if (p.isUnderWater()) s.dryAt = now;
        else if (now - s.dryAt >= DRY_SECONDS * 20L) { s.breathUsed = false; s.airUsed = false; }
        if (p.isInLava() || lavaWithin(p, 4)) s.noLavaAt = now;
        else if (now - s.noLavaAt >= AWAY_FROM_LAVA_SECONDS * 20L) s.fireUsed = false;
    }

    private static final Map<UUID, Memory> MEMORY = new HashMap<>();
    private static final Map<UUID, Safe> SAFE = new HashMap<>();

    private FairyGuard() {}

    /** Tests: whether the dive's water breathing and air bubble, and the lava visit's fire protection, are used up. */
    public static boolean[] usedForTests(ServerPlayer p) { Safe s = SAFE.get(p.getUUID()); return s == null ? new boolean[3] : new boolean[]{s.breathUsed, s.airUsed, s.fireUsed}; }

    public static void forget(UUID key) { MEMORY.remove(key); SAFE.remove(key); }
    public static void forgetAll() { MEMORY.clear(); SAFE.clear(); GLIMMERS.clear(); }

    public static void check(ServerPlayer p) {
        Memory m = MEMORY.computeIfAbsent(FairyManager.key(p), k -> new Memory());
        Safe safe = SAFE.computeIfAbsent(p.getUUID(), k -> new Safe());
        ServerLevel level = p.serverLevel();
        long now = level.getGameTime();
        rememberSafeGround(p, safe);
        rearm(p, safe, now); // the same for every fairy's turn in a tick
        FairyEntity f = FairyManager.get(p);
        FairyData data = p.getData(FairyCompanion.FAIRY_DATA);
        FairyProfile me = data.leaderProfile();
        if (f == null || me == null || f.isStopped() || !p.isAlive() || p.isSpectator() || !Config.HAZARDS.get()) return;
        int tier = data.tier(FairyTree.Branch.HAZARDS);
        if (tier < 1) return;
        double focus = FairyFocus.mult(p);
        boolean playing = !p.isCreative();

        // Safe haven first: it is the last resort and the most urgent
        if (playing && data.has(FairyTree.Ability.SAFE_HAVEN) && me.ready("haven", now) && now >= m.nextHaven && safe.pos != null && inMortalDanger(p)) {
            if (FairySpells.attempt(p, f, FairyTree.Branch.HAZARDS, 0)) {
                haven(p, f, safe);
                FairyManager.updateLeader(p, x -> x.withTimer("haven", now + FairySpells.fullCooldown(Config.SAFE_HAVEN_SECONDS.get()))); // 0.39.0: not halved after a reunion
                return;
            }
            m.nextHaven = now + 20; // an emergency: try again in a second
        }
        double cd = Config.byTier(Config.HAZARD_COOLDOWN.get(), tier);
        // Featherfall: 3 blocks of falling at tier 2, from 2 blocks at tier 3
        float fallFrom = tier >= 3 ? 2F : 3F;
        if (playing && data.has(FairyTree.Ability.FEATHERFALL) && now >= m.nextFeather && !p.onGround()
                && (p.fallDistance >= fallFrom || tier>=3 && fallingIntoDrop(p))
                && !p.isFallFlying() && !p.getAbilities().flying && !p.isInWater() && !FairyBlessing.has(p,MobEffects.SLOW_FALLING)) {
            if (FairySpells.attempt(p, f, FairyTree.Branch.HAZARDS, Config.FEATHERFALL_COST.get())) {
                FairyBlessing.give(p, MobEffects.SLOW_FALLING, (int) (60 * focus), 0, f);
                f.castOn(p, FairyEntity.Spell.LIFT);
                say(p, FairyVoice.msg("message.cubicdreams_fairy_companion.featherfall", f.getDisplayName()));
                m.nextFeather = now + FairySpells.cooldown(p, cd);
            } else m.nextFeather = now + 20;
            return;
        }
        // Air: about to drown
        if (playing && data.has(FairyTree.Ability.AIR) && !safe.airUsed && now >= m.nextAir && p.isUnderWater() && !p.canBreatheUnderwater()
                && p.getAirSupply() < p.getMaxAirSupply() / 3) {
            if (FairySpells.attempt(p, f, FairyTree.Branch.HAZARDS, Config.AIR_BUBBLE_COST.get())) {
                p.setAirSupply(p.getMaxAirSupply());
                cubicdreams.fairycompanion.entity.FairyFx.particles(level, ParticleTypes.BUBBLE, p.getX(), p.getEyeY(), p.getZ(), 30, 0.3, 0.3, 0.3, 0.1);
                f.castOn(p, FairyEntity.Spell.SHIELD);
                say(p, FairyVoice.msg("message.cubicdreams_fairy_companion.air_bubble", f.getDisplayName()));
                safe.airUsed = true;
                m.nextAir = now + FairySpells.cooldown(p, cd);
            } else m.nextAir = now + 20;
            return;
        }
        // Watchful: your health, and a morsel when you're low on health or food
        if (playing && data.has(FairyTree.Ability.WATCHFUL)) {
            float hp = p.getHealth() / p.getMaxHealth();
            if (hp < 0.3F && !m.warnedHealth) {
                m.warnedHealth = true;
                f.alert(p, FairyVoice.warn(f, "message.cubicdreams_fairy_companion.warn_health", hp < 0.15F));
            } else if (hp > 0.6F) m.warnedHealth = false;
        }
        // Morsel (0.38.0: its own ability at Hazards 3)
        if (playing && data.has(FairyTree.Ability.MORSEL)) {
            float hp = p.getHealth() / p.getMaxHealth();
            if (now >= m.nextSnack && (p.getFoodData().getFoodLevel() <= 6 || hp < 0.4F)) {
                m.nextSnack = now + FairySpells.cooldown(p, Config.byTier(Config.MORSEL_SECONDS.get(), tier));
                if (FairySpells.attempt(p, f, FairyTree.Branch.HAZARDS, Config.SNACK_COST.get())) snack(p, f, level, tier >= 4 ? 2 : 1);
                return;
            }
        }
        // Forethought: protects ahead of time, longer than the emergency versions
        if (playing && data.has(FairyTree.Ability.FORETHOUGHT) && forethought(p, f, m, safe, now, tier, focus)) return;
        // Lights in the dark
        if (data.has(FairyTree.Ability.LIGHTS) && now >= m.nextLight) lights(p, f, m, me, now, tier);
    }

    private static void say(ServerPlayer p, Component c) { p.displayClientMessage(c, true); }

    // ------------------------------------------------------------------ Forethought

    /** Look below the actual flight path after a step off a cliff. Leave normal jumps, ladders and gliding alone. */
    static boolean fallingIntoDrop(ServerPlayer p) {
        if ((p.getDeltaMovement().y>-.18 && p.fallDistance<.5F) || p.isPassenger() || p.onClimbable() || p.isInWater()
                || p.isFallFlying() || p.getAbilities().flying) return false;
        var l=p.level();
        var start=p.blockPosition();
        for (int i=1;i<=5;i++) {
            var at=start.below(i);
            if (!l.isLoaded(at) || !l.getFluidState(at).isEmpty() || !l.getBlockState(at).getCollisionShape(l,at).isEmpty()) return false;
        }
        return true;
    }

    private static boolean forethought(ServerPlayer p, FairyEntity f, Memory m, Safe safe, long now, int tier, double focus) {
        int ticks = (int) (Config.byTier(Config.FORETHOUGHT_SECONDS.get(), tier) * 20 * focus);
        long cd = FairySpells.cooldown(p, Config.byTier(Config.HAZARD_COOLDOWN.get(), tier));
        if (!safe.fireUsed && now >= m.nextFire && !p.hasEffect(MobEffects.FIRE_RESISTANCE) && !p.fireImmune() && lavaWithin(p, 4)) {
            return cast(p, f, MobEffects.FIRE_RESISTANCE, ticks, FairyVoice.msg(f, "message.cubicdreams_fairy_companion.forethought_fire", f.getDisplayName()),
                    () -> { m.nextFire = now + cd; safe.fireUsed = true; }, () -> m.nextFire = now + 20);
        }
        if (!safe.breathUsed && now >= m.nextBreath && p.isUnderWater() && !p.canBreatheUnderwater() && !p.hasEffect(MobEffects.WATER_BREATHING)) {
            return cast(p, f, MobEffects.WATER_BREATHING, ticks, FairyVoice.msg(f, "message.cubicdreams_fairy_companion.forethought_water", f.getDisplayName()),
                    () -> { m.nextBreath = now + cd; safe.breathUsed = true; }, () -> m.nextBreath = now + 20);
        }
        if (now >= m.nextReady && !FairyBlessing.has(p,MobEffects.SLOW_FALLING) && p.onGround() && FairyManager.dropNear(p)) {
            return cast(p, f, MobEffects.SLOW_FALLING, Math.min(ticks, 200), FairyVoice.msg(f, "message.cubicdreams_fairy_companion.forethought_drop", f.getDisplayName()), () -> m.nextReady = now + cd, () -> m.nextReady = now + 20);
        }
        // 0.38.0 (review topic 9): no more night vision in dark caves; her lights and dark spots cover the dark
        return false;
    }

    private static boolean cast(ServerPlayer p, FairyEntity f, Holder<MobEffect> effect, int ticks, Component msg, Runnable ok, Runnable failed) {
        if (FairySpells.attempt(p, f, FairyTree.Branch.HAZARDS, 6)) {
            FairyBlessing.give(p, effect, ticks, 0, f);
            f.castOn(p, FairyEntity.Spell.SHIELD);
            say(p, msg); // 0.32.1: picked by FairyVoice (three wordings, .0 to .2); a bare key showed as raw text
            ok.run();
        } else failed.run();
        return true;
    }

    private static boolean lavaWithin(ServerPlayer p, int r) {
        BlockPos feet = p.blockPosition();
        return FairyScan.any(p.level(), feet.offset(-r, -2, -r), feet.offset(r, 1, r), s -> s.getFluidState().is(net.minecraft.tags.FluidTags.LAVA)); // 0.32.0 (X1)
    }

    /** Underground (no sky) and dark around you. */
    static boolean inDarkCave(ServerPlayer p) {
        BlockPos at = p.blockPosition();
        var level = p.level();
        return !level.canSeeSky(at) && level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, at) <= 4
                && level.getBrightness(net.minecraft.world.level.LightLayer.SKY, at) <= 4;
    }

    // ------------------------------------------------------------------ Lights in the dark (replaces night vision)

    /** A temporary light: where, until when, whose. */
    private record Glimmer(net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> level, BlockPos pos, long until, UUID owner, int color) {}

    private static final List<Glimmer> GLIMMERS = new java.util.ArrayList<>();

    private static void lights(ServerPlayer p, FairyEntity f, Memory m, FairyProfile me, long now, int tier) {
        m.nextLight = now + 20; // looked at once a second
        BlockPos at = p.blockPosition();
        var level = p.serverLevel();
        // 0.24.0: her own glow (light.level, 14) always lit the spot you stand on, so this never found it dark and she never
        // made a light. Now only daylight counts here; the block light is checked where a light would go, out of her glow's reach.
        BlockPos glow = f.getLightPos();
        boolean dark = level.getBrightness(net.minecraft.world.level.LightLayer.SKY, at) - level.getSkyDarken() <= 4
                && (glow != null || level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, at) <= 4);
        if (!dark || !Config.LIGHT_ENABLED.get()) return;
        long mine = GLIMMERS.stream().filter(g -> g.owner.equals(p.getUUID())).count();
        if (mine >= Config.LIGHTS_MAX.get()) return;
        // about N per 10 minutes, more when she's happy (up to twice as often)
        double perSecond = Config.byTier(Config.LIGHTS_PER_10_MINUTES.get(), tier) / 600.0 * (0.5 + me.happiness() / 100.0);
        if (f.getRandom().nextDouble() >= perSecond) return;
        java.util.List<BlockPos> spots = lightSpots(p, glow);
        java.util.Collections.shuffle(spots, new java.util.Random(f.getRandom().nextLong()));
        for (BlockPos q : spots.subList(0, Math.min(8, spots.size()))) {
            if (!inSight(p, q)) continue; // one you can see, not some pocket behind rock
            if (!cubicdreams.fairycompanion.data.FairyLights.place(level, q, 11)) continue;
            GLIMMERS.add(new Glimmer(level.dimension(), q, now + 1200, p.getUUID(), f.getColor()));
            f.castOnBlock(q);
            return;
        }
    }

    /**
     * Where a light could go (0.24.0): air 6 to 10 blocks from you, on a cave wall, floor or ceiling, block light 4 or less, out
     * of reach of her own glow ({@code glow}, light.level − 4 blocks or more away, so a dark reading there is really dark), and
     * not within 6 blocks of another light. Every spot is looked at (a narrow tunnel has only a few). Visibility is checked later.
 */
    public static java.util.List<BlockPos> lightSpots(ServerPlayer p, @javax.annotation.Nullable BlockPos glow) {
        var level = p.serverLevel();
        BlockPos at = p.blockPosition();
        int reach = Config.LIGHT_LEVEL.get() - 4;
        java.util.List<BlockPos> spots = new java.util.ArrayList<>();
        for (BlockPos q : BlockPos.betweenClosed(at.offset(-10, -2, -10), at.offset(10, 3, 10))) {
            double d2 = q.distSqr(at);
            if (d2 < 6 * 6 || d2 > 10 * 10 || glow != null && q.distManhattan(glow) < reach) continue;
            if (!level.getBlockState(q).isAir() || level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, q) > 4) continue;
            if (!besideSolid(level, q)) continue;
            BlockPos fixed = q.immutable();
            if (GLIMMERS.stream().anyMatch(g -> g.pos.distSqr(fixed) < 6 * 6)) continue;
            spots.add(fixed);
        }
        return spots;
    }

    private static boolean besideSolid(ServerLevel level, BlockPos q) {
        for (var d : net.minecraft.core.Direction.values()) if (level.getBlockState(q.relative(d)).isSolidRender(level, q.relative(d))) return true;
        return false;
    }

    private static boolean inSight(ServerPlayer p, BlockPos q) {
        var hit = p.level().clip(new net.minecraft.world.level.ClipContext(p.getEyePosition(), net.minecraft.world.phys.Vec3.atCenterOf(q),
                net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, p));
        return hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS || hit.getBlockPos().equals(q);
    }

    /** Once a second: lights sparkle, and fade after their minute. */

    public static void tickGlimmers(net.minecraft.server.MinecraftServer server) {
        if (GLIMMERS.isEmpty()) return;
        long now = server.overworld().getGameTime();
        GLIMMERS.removeIf(g -> {
            ServerLevel l = server.getLevel(g.level);
            if (l == null) return true;
            if (now >= g.until) {
                if (!l.isLoaded(g.pos)) return false; // try again once it's loaded (the start-up cleanup covers crashes)
                cubicdreams.fairycompanion.data.FairyLights.remove(l, g.pos);
                cubicdreams.fairycompanion.entity.FairyFx.particles(l, ParticleTypes.END_ROD, g.pos.getX() + 0.5, g.pos.getY() + 0.5, g.pos.getZ() + 0.5, 4, 0.2, 0.2, 0.2, 0.01);
                return true;
            }
            if (l.isLoaded(g.pos)) {
                int c = g.color;
                cubicdreams.fairycompanion.entity.FairyFx.particles(l, new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(((c >> 16) & 255) / 255F, ((c >> 8) & 255) / 255F, (c & 255) / 255F), 0.8F),
                        g.pos.getX() + 0.5, g.pos.getY() + 0.5, g.pos.getZ() + 0.5, 3, 0.2, 0.2, 0.2, 0);
                cubicdreams.fairycompanion.entity.FairyFx.particles(l, ParticleTypes.GLOW, g.pos.getX() + 0.5, g.pos.getY() + 0.5, g.pos.getZ() + 0.5, 1, 0.15, 0.15, 0.15, 0);
            }
            return false;
        });
    }

    /** How many temporary lights this player has right now (tests). */
    public static int glimmers(ServerPlayer p) { return (int) GLIMMERS.stream().filter(g -> g.owner.equals(p.getUUID())).count(); }

    // ------------------------------------------------------------------ Safe haven

    /** Standing on solid ground, dry, not burning and with nothing harmful around: somewhere to come back to. */
    private static void rememberSafeGround(ServerPlayer p, Safe m) {
        if (!p.onGround() || p.isInWater() || p.isInLava() || p.isOnFire() || p.isPassenger() || p.getY() < p.level().getMinBuildHeight()) return;
        var below = p.blockPosition().below();
        var s = p.level().getBlockState(below);
        if (!s.isFaceSturdy(p.level(), below, net.minecraft.core.Direction.UP) || s.is(net.minecraft.world.level.block.Blocks.MAGMA_BLOCK)) return;
        m.pos = p.position();
        m.level = p.level().dimension();
    }

    /** In lava, out of air under water, or falling into the void. */
    public static boolean inMortalDanger(ServerPlayer p) {
        if (p.isInLava() && !p.fireImmune() && !p.hasEffect(MobEffects.FIRE_RESISTANCE)) return true;
        if (p.isUnderWater() && p.getAirSupply() <= 0 && !p.canBreatheUnderwater()) return true;
        return p.getY() < p.level().getMinBuildHeight() - 2;
    }

    private static void haven(ServerPlayer p, FairyEntity f, Safe m) {
        if (m.level != p.level().dimension() || m.pos == null) return;
        ServerLevel level = p.serverLevel();
        // the big whoosh: a spiral of sparkles where you were and where you land, and a rush of sound
        whoosh(level, p.position(), f.getColor());
        p.stopRiding();
        p.moveTo(m.pos.x, m.pos.y, m.pos.z); // the server side at once; the teleport below tells the client
        p.teleportTo(m.pos.x, m.pos.y, m.pos.z);
        p.resetFallDistance();
        p.setDeltaMovement(Vec3.ZERO);
        p.hurtMarked = true;
        p.clearFire();
        p.setAirSupply(p.getMaxAirSupply());
        whoosh(level, m.pos, f.getColor());
        level.playSound(null, p.blockPosition(), net.minecraft.sounds.SoundEvents.ALLAY_THROW, net.minecraft.sounds.SoundSource.PLAYERS, 1.0F, 0.6F);
        level.playSound(null, p.blockPosition(), FairyCompanion.SOUND_WEE.get(), net.minecraft.sounds.SoundSource.PLAYERS, 1.0F, 1.0F);
        for (FairyEntity e : FairyManager.all(p)) e.teleportToOwner(p);
        f.castOn(p, FairyEntity.Spell.WHISK);
        p.displayClientMessage(FairyVoice.msg("message.cubicdreams_fairy_companion.safe_haven", f.getDisplayName()), true);
    }

    private static void whoosh(ServerLevel level, Vec3 at, int c) {
        var dust = new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(((c >> 16) & 255) / 255F, ((c >> 8) & 255) / 255F, (c & 255) / 255F), 1.4F);
        for (int i = 0; i < 48; i++) {
            double a = i * Math.PI / 8, h = i * 0.06, r = 1.2 - i * 0.015;
            cubicdreams.fairycompanion.entity.FairyFx.particles(level, dust, at.x + Math.cos(a) * r, at.y + h, at.z + Math.sin(a) * r, 1, 0, 0, 0, 0);
        }
        cubicdreams.fairycompanion.entity.FairyFx.particles(level, ParticleTypes.END_ROD, at.x, at.y + 1, at.z, 24, 0.5, 0.8, 0.5, 0.08);
        cubicdreams.fairycompanion.entity.FairyFx.particles(level, ParticleTypes.CLOUD, at.x, at.y + 0.2, at.z, 16, 0.6, 0.1, 0.6, 0.05);
    }

    // ------------------------------------------------------------------ snacks

    /** The snack for this biome: the first entry of the config list that matches ("#tag" or biome id), else the "*" entry. */
    static Item snackFor(ServerLevel level, net.minecraft.core.BlockPos pos) {
        Holder<Biome> biome = level.getBiome(pos);
        Item fallback = Items.APPLE;
        for (String entry : Config.SNACKS.get()) {
            int eq = entry.indexOf('=');
            if (eq <= 0) continue;
            String key = entry.substring(0, eq).strip(), item = entry.substring(eq + 1).strip();
            ResourceLocation itemId = ResourceLocation.tryParse(item);
            if (itemId == null || !BuiltInRegistries.ITEM.containsKey(itemId)) continue;
            Item it = BuiltInRegistries.ITEM.get(itemId);
            if (key.equals("*")) { fallback = it; continue; }
            boolean match;
            if (key.startsWith("#")) {
                ResourceLocation tag = ResourceLocation.tryParse(key.substring(1));
                match = tag != null && biome.is(TagKey.create(Registries.BIOME, tag));
            } else {
                ResourceLocation id = ResourceLocation.tryParse(key);
                match = id != null && biome.is(id);
            }
            if (match) return it;
        }
        return fallback;
    }

    private static void snack(ServerPlayer p, FairyEntity f, ServerLevel level, int count) {
        ItemStack food = new ItemStack(snackFor(level, p.blockPosition()), count);
        var drop = new ItemEntity(level, p.getX(), p.getY() + 0.3, p.getZ(), food, 0, 0, 0);
        drop.setNoPickUpDelay();
        drop.setTarget(p.getUUID());
        level.addFreshEntity(drop);
        f.playSound(FairyCompanion.SOUND_HAPPY.get(), 0.6F, 1.4F);
        p.displayClientMessage(FairyVoice.msg("message.cubicdreams_fairy_companion.snack", f.getDisplayName(), food.getHoverName()), true);
    }
}
