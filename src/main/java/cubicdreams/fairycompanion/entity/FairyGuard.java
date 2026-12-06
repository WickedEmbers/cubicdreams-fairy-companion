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

/**
 * The Hazards branch beyond the warnings (phase 4). Runs on the server every 5 ticks per player.
 * <ul>
 *   <li>2 Featherfall: Slow Falling once you've fallen 3+ blocks. Snacks: a biome-flavoured snack when you're hungry.</li>
 *   <li>3 Ember veil: puts you out and gives brief Fire Resistance. Air bubble: refills your air when it runs low.</li>
 *   <li>4 Antidote: clears poison, wither, blindness, nausea and darkness.</li>
 *   <li>5 Safe haven: whisks you back to the last safe ground from lava, drowning or the void.</li>
 * </ul>
 */
public final class FairyGuard {
    private static final class Memory {
        long nextFeather, nextSnack, nextEmber, nextAir, nextAntidote, nextHaven;
        @Nullable Vec3 safe;
        @Nullable net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> safeLevel;
    }

    private static final Map<UUID, Memory> MEMORY = new HashMap<>();
    private static final List<Holder<MobEffect>> BAD = List.of(MobEffects.POISON, MobEffects.WITHER, MobEffects.BLINDNESS,
            MobEffects.CONFUSION, MobEffects.DARKNESS);

    private FairyGuard() {}

    public static void forget(UUID player) { MEMORY.remove(player); }
    public static void forgetAll() { MEMORY.clear(); }

    public static void check(ServerPlayer p) {
        Memory m = MEMORY.computeIfAbsent(p.getUUID(), k -> new Memory());
        ServerLevel level = p.serverLevel();
        long now = level.getGameTime();
        rememberSafeGround(p, m);
        FairyEntity f = FairyManager.get(p);
        FairyData data = p.getData(FairyCompanion.FAIRY_DATA);
        if (f == null || f.isStopped() || !p.isAlive() || p.isCreative() || p.isSpectator() || !Config.HAZARDS.get()) return;
        int tier = data.tier(FairyTree.Branch.HAZARDS);

        // Safe haven first: it is the last resort and the most urgent
        if (tier >= 5 && data.has(FairyTree.Ability.SAFE_HAVEN) && now >= m.nextHaven && m.safe != null && inMortalDanger(p)) {
            if (FairyManager.sparkle(p) >= Config.SAFE_HAVEN_COST.get()) {
                if (FairySpells.attempt(p, f, FairyTree.Branch.HAZARDS, Config.SAFE_HAVEN_COST.get())) {
                    haven(p, f, m);
                    m.nextHaven = now + FairySpells.cooldown(p, Config.SAFE_HAVEN_COOLDOWN.get(), tier);
                    return;
                }
                m.nextHaven = now + 20;
            }
        }
        if (tier >= 2 && data.has(FairyTree.Ability.FEATHERFALL) && now >= m.nextFeather && p.fallDistance >= 3 && !p.onGround()
                && p.getDeltaMovement().y < -0.3 && !p.isFallFlying() && !p.getAbilities().flying && !p.isInWater()
                && !p.hasEffect(MobEffects.SLOW_FALLING) && FairyManager.sparkle(p) >= Config.FEATHERFALL_COST.get()) {
            if (FairySpells.attempt(p, f, FairyTree.Branch.HAZARDS, Config.FEATHERFALL_COST.get())) {
                p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 60 + 20 * (tier - 2), 0, false, true, true), f);
                f.castOn(p, FairyEntity.Spell.LIFT);
                p.displayClientMessage(Component.translatable("message.cubicdreams_fairy_companion.featherfall", f.getDisplayName()), true);
                m.nextFeather = now + 40;
            } else m.nextFeather = now + 10;
        }
        if (tier >= 2 && data.has(FairyTree.Ability.SNACKS) && now >= m.nextSnack && p.getFoodData().getFoodLevel() <= 6
                && FairyManager.sparkle(p) >= Config.SNACK_COST.get()) {
            m.nextSnack = now + 20L * Config.SNACK_SECONDS.get();
            if (FairySpells.attempt(p, f, FairyTree.Branch.HAZARDS, Config.SNACK_COST.get())) snack(p, f, level);
        }
        if (tier >= 3 && data.has(FairyTree.Ability.EMBER_VEIL) && now >= m.nextEmber && p.isOnFire() && !p.fireImmune()
                && !p.hasEffect(MobEffects.FIRE_RESISTANCE) && FairyManager.sparkle(p) >= Config.EMBER_VEIL_COST.get()) {
            if (FairySpells.attempt(p, f, FairyTree.Branch.HAZARDS, Config.EMBER_VEIL_COST.get())) {
                p.clearFire();
                p.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 100 + 40 * (tier - 3), 0, false, true, true), f);
                level.sendParticles(ParticleTypes.SPLASH, p.getX(), p.getY() + 1, p.getZ(), 30, 0.4, 0.6, 0.4, 0.1);
                f.castOn(p, FairyEntity.Spell.SHIELD);
                p.displayClientMessage(Component.translatable("message.cubicdreams_fairy_companion.ember_veil", f.getDisplayName()), true);
                m.nextEmber = now + FairySpells.cooldown(p, Config.EMBER_VEIL_COOLDOWN.get(), tier);
            } else m.nextEmber = now + 20;
        }
        if (tier >= 3 && data.has(FairyTree.Ability.AIR_BUBBLE) && now >= m.nextAir && p.isUnderWater()
                && p.getAirSupply() < p.getMaxAirSupply() / 3 && FairyManager.sparkle(p) >= Config.AIR_BUBBLE_COST.get()) {
            if (FairySpells.attempt(p, f, FairyTree.Branch.HAZARDS, Config.AIR_BUBBLE_COST.get())) {
                p.setAirSupply(p.getMaxAirSupply());
                level.sendParticles(ParticleTypes.BUBBLE, p.getX(), p.getEyeY(), p.getZ(), 30, 0.3, 0.3, 0.3, 0.1);
                f.castOn(p, FairyEntity.Spell.SHIELD);
                p.displayClientMessage(Component.translatable("message.cubicdreams_fairy_companion.air_bubble", f.getDisplayName()), true);
                m.nextAir = now + FairySpells.cooldown(p, Config.AIR_BUBBLE_COOLDOWN.get(), tier);
            } else m.nextAir = now + 20;
        }
        if (tier >= 4 && data.has(FairyTree.Ability.ANTIDOTE) && now >= m.nextAntidote && BAD.stream().anyMatch(p::hasEffect)
                && FairyManager.sparkle(p) >= Config.ANTIDOTE_COST.get()) {
            if (FairySpells.attempt(p, f, FairyTree.Branch.HAZARDS, Config.ANTIDOTE_COST.get())) {
                for (Holder<MobEffect> e : BAD) p.removeEffect(e);
                f.castOn(p, FairyEntity.Spell.HEAL);
                p.displayClientMessage(Component.translatable("message.cubicdreams_fairy_companion.antidote", f.getDisplayName()), true);
                m.nextAntidote = now + FairySpells.cooldown(p, Config.ANTIDOTE_COOLDOWN.get(), tier);
            } else m.nextAntidote = now + 20;
        }
    }

    // ------------------------------------------------------------------ Safe haven

    /** Standing on solid ground, dry, not burning and with nothing harmful around: somewhere to come back to. */
    private static void rememberSafeGround(ServerPlayer p, Memory m) {
        if (!p.onGround() || p.isInWater() || p.isInLava() || p.isOnFire() || p.isPassenger() || p.getY() < p.level().getMinBuildHeight()) return;
        var below = p.blockPosition().below();
        var s = p.level().getBlockState(below);
        if (!s.isFaceSturdy(p.level(), below, net.minecraft.core.Direction.UP) || s.is(net.minecraft.world.level.block.Blocks.MAGMA_BLOCK)) return;
        m.safe = p.position();
        m.safeLevel = p.level().dimension();
    }

    /** In lava, out of air under water, or falling into the void. */
    public static boolean inMortalDanger(ServerPlayer p) {
        if (p.isInLava() && !p.fireImmune() && !p.hasEffect(MobEffects.FIRE_RESISTANCE)) return true;
        if (p.isUnderWater() && p.getAirSupply() <= 0 && !p.canBreatheUnderwater()) return true;
        return p.getY() < p.level().getMinBuildHeight() - 2;
    }

    private static void haven(ServerPlayer p, FairyEntity f, Memory m) {
        if (m.safeLevel != p.level().dimension() || m.safe == null) return;
        ServerLevel level = p.serverLevel();
        level.sendParticles(ParticleTypes.PORTAL, p.getX(), p.getY() + 1, p.getZ(), 40, 0.4, 0.8, 0.4, 0.3);
        p.stopRiding();
        p.moveTo(m.safe.x, m.safe.y, m.safe.z); // the server side at once; the teleport below tells the client
        p.teleportTo(m.safe.x, m.safe.y, m.safe.z);
        p.resetFallDistance();
        p.setDeltaMovement(Vec3.ZERO);
        p.hurtMarked = true;
        p.clearFire();
        p.setAirSupply(p.getMaxAirSupply());
        f.teleportToOwner(p);
        f.castOn(p, FairyEntity.Spell.WHISK);
        p.displayClientMessage(Component.translatable("message.cubicdreams_fairy_companion.safe_haven", f.getDisplayName()), true);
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

    private static void snack(ServerPlayer p, FairyEntity f, ServerLevel level) {
        ItemStack food = new ItemStack(snackFor(level, p.blockPosition()));
        var drop = new ItemEntity(level, p.getX(), p.getY() + 0.3, p.getZ(), food, 0, 0, 0);
        drop.setNoPickUpDelay();
        drop.setTarget(p.getUUID());
        level.addFreshEntity(drop);
        f.playSound(FairyCompanion.SOUND_HAPPY.get(), 0.6F, 1.4F);
        p.displayClientMessage(Component.translatable("message.cubicdreams_fairy_companion.snack", f.getDisplayName(), food.getHoverName()), true);
    }
}
