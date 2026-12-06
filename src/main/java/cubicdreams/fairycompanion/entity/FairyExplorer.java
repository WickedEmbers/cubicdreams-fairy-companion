package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.Config;
import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.FairyData;
import cubicdreams.fairycompanion.data.FairyTree;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.entity.TrialSpawnerBlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.neoforged.neoforge.common.Tags;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * The Explorer branch beyond Wayfinder (phase 4): the menu's Find tab, night vision and the Errand.
 * <ul>
 *   <li>2 Biomes: "find me a jungle"; it leads the way along a sparkle trail.</li>
 *   <li>3 Ores and treasure: shows the nearest vein of a chosen ore (treasure sense already finds loot chests); night vision
 *       in dark caves.</li>
 *   <li>4 Buildings: any structure in the pack (from the game's registry, so modded ones too), plus the nearest spawner.</li>
 *   <li>5 Anything: any block in the loaded area, and the Errand: it flies off for a while and brings back a small bundle.</li>
 * </ul>
 * Searches for biomes and structures use the game's own locate code, limited in range and with a short cooldown so they
 * can't be spammed.
 */
public final class FairyExplorer {
    public enum Kind { BIOME, ORE, STRUCTURE, BLOCK }

    private static final Map<UUID, Long> NEXT_FIND = new HashMap<>(), NEXT_ERRAND = new HashMap<>();
    private static final int MAX_RESULTS = 40;

    private FairyExplorer() {}

    public static void forget(UUID player) { NEXT_FIND.remove(player); OUTSIDE.remove(player); }
    public static void forgetAll() { NEXT_FIND.clear(); NEXT_ERRAND.clear(); OUTSIDE.clear(); }

    public static int minTier(Kind k) {
        return switch (k) { case BIOME -> 2; case ORE -> 3; case STRUCTURE -> 4; case BLOCK -> 5; };
    }

    private static FairyTree.Ability ability(Kind k) {
        return switch (k) {
            case BIOME -> FairyTree.Ability.BIOMES;
            case ORE -> FairyTree.Ability.ORE_SIGHT;
            case STRUCTURE -> FairyTree.Ability.BUILDINGS;
            case BLOCK -> FairyTree.Ability.FIND_ANYTHING;
        };
    }

    private static boolean allowed(ServerPlayer p, Kind k) {
        FairyData d = p.getData(FairyCompanion.FAIRY_DATA);
        return d.tier(FairyTree.Branch.EXPLORER) >= minTier(k) && d.has(ability(k));
    }

    // ------------------------------------------------------------------ search (what can I look for?)

    /**
     * What matches the typed text among the kinds this fairy has learned: lines of "kind\tid". Matching is on the id with
     * spaces as underscores ("dark oak" finds dark_oak_log); the menu shows the translated names.
 */
    public static List<String> search(ServerPlayer p, String raw) {
        String q = raw.strip().toLowerCase(Locale.ROOT).replace(' ', '_');
        List<String> out = new ArrayList<>();
        if (q.length() < 2) return out;
        var reg = p.server.registryAccess();
        List<String[]> hits = new ArrayList<>();
        if (allowed(p, Kind.BIOME)) for (var k : reg.registryOrThrow(Registries.BIOME).keySet()) if (k.toString().contains(q)) hits.add(new String[]{"biome", k.toString()});
        if (allowed(p, Kind.STRUCTURE)) for (var k : reg.registryOrThrow(Registries.STRUCTURE).keySet()) if (k.toString().contains(q)) hits.add(new String[]{"structure", k.toString()});
        boolean any = allowed(p, Kind.BLOCK), ores = allowed(p, Kind.ORE);
        if (any || ores) for (Block b : BuiltInRegistries.BLOCK) {
            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(b);
            if (!id.toString().contains(q) || b.defaultBlockState().isAir()) continue;
            boolean ore = b.defaultBlockState().is(Tags.Blocks.ORES);
            if (ore && ores) hits.add(new String[]{"ore", id.toString()});
            else if (any) hits.add(new String[]{"block", id.toString()});
        }
        // the closest matches first: the path equal to the query, then starting with it, then the shortest
        hits.sort(Comparator.<String[]>comparingInt(h -> rank(h[1], q)).thenComparingInt(h -> h[1].length()));
        for (String[] h : hits) { if (out.size() >= MAX_RESULTS) break; out.add(h[0] + "\t" + h[1]); }
        return out;
    }

    private static int rank(String id, String q) {
        String path = id.substring(id.indexOf(':') + 1);
        return path.equals(q) ? 0 : path.startsWith(q) ? 1 : 2;
    }

    // ------------------------------------------------------------------ find

    /** Finds the nearest one and leads you there (or points it out if it's close). @return null on success, else why not. */
    @Nullable
    public static Component find(ServerPlayer p, String kindKey, String id) {
        Kind kind;
        try { kind = Kind.valueOf(kindKey.toUpperCase(Locale.ROOT)); } catch (IllegalArgumentException e) { return Component.translatable("message.cubicdreams_fairy_companion.find_unknown"); }
        FairyEntity f = FairyManager.get(p);
        if (f == null) return Component.translatable("commands.cubicdreams_fairy_companion.not_summoned");
        if (!allowed(p, kind)) return Component.translatable("message.cubicdreams_fairy_companion.find_locked", minTier(kind));
        ResourceLocation rl = ResourceLocation.tryParse(id);
        if (rl == null) return Component.translatable("message.cubicdreams_fairy_companion.find_unknown");
        long now = p.serverLevel().getGameTime();
        if (now < NEXT_FIND.getOrDefault(p.getUUID(), 0L)) return Component.translatable("message.cubicdreams_fairy_companion.find_wait");
        int cost = (int) Math.round((kind == Kind.STRUCTURE ? Config.FIND_COST.get() * 2 : Config.FIND_COST.get())
                * FairyTraits.findCost(p.getData(FairyCompanion.FAIRY_DATA).leaderProfile().traitEnum()));
        if (FairyManager.sparkle(p) < cost) return Component.translatable("message.cubicdreams_fairy_companion.find_tired", f.getDisplayName());
        NEXT_FIND.put(p.getUUID(), now + 60);
        if (!FairySpells.attempt(p, f, FairyTree.Branch.EXPLORER, cost)) return Component.translatable("message.cubicdreams_fairy_companion.find_fizzled", f.getDisplayName());
        ServerLevel level = p.serverLevel();
        return switch (kind) {
            case BIOME -> {
                var key = ResourceKey.create(Registries.BIOME, rl);
                var hit = level.findClosestBiome3d(h -> h.is(key), p.blockPosition(), Config.FIND_BIOME_RADIUS.get(), 32, 64);
                if (hit == null) yield Component.translatable("message.cubicdreams_fairy_companion.find_none", f.getDisplayName(), Config.FIND_BIOME_RADIUS.get());
                yield FairyPlaces.guide(p, GlobalPos.of(level.dimension(), hit.getFirst()), biomeName(rl), "biome");
            }
            case STRUCTURE -> {
                var holder = level.registryAccess().registryOrThrow(Registries.STRUCTURE).getHolder(ResourceKey.create(Registries.STRUCTURE, rl));
                if (holder.isEmpty()) yield Component.translatable("message.cubicdreams_fairy_companion.find_unknown");
                var hit = level.getChunkSource().getGenerator().findNearestMapStructure(level, HolderSet.direct(holder.get()), p.blockPosition(),
                        Config.FIND_STRUCTURE_RADIUS.get(), false);
                if (hit == null) yield Component.translatable("message.cubicdreams_fairy_companion.find_none", f.getDisplayName(), Config.FIND_STRUCTURE_RADIUS.get() * 16);
                BlockPos at = hit.getFirst();
                yield FairyPlaces.guide(p, GlobalPos.of(level.dimension(), new BlockPos(at.getX(), p.getBlockY(), at.getZ())),
                        Component.literal(pretty(rl)), "structure");
            }
            case ORE, BLOCK -> {
                if (!BuiltInRegistries.BLOCK.containsKey(rl)) yield Component.translatable("message.cubicdreams_fairy_companion.find_unknown");
                Block b = BuiltInRegistries.BLOCK.get(rl);
                if (kind == Kind.ORE && !b.defaultBlockState().is(Tags.Blocks.ORES)) yield Component.translatable("message.cubicdreams_fairy_companion.find_unknown");
                BlockPos at = nearestBlock(level, p.blockPosition(), b, kind == Kind.ORE ? Config.FIND_ORE_RADIUS.get() : Config.FIND_BLOCK_RADIUS.get());
                if (at == null) yield Component.translatable("message.cubicdreams_fairy_companion.find_none", f.getDisplayName(),
                        kind == Kind.ORE ? Config.FIND_ORE_RADIUS.get() : Config.FIND_BLOCK_RADIUS.get());
                yield show(p, f, at, b.getName());
            }
        };
    }

    /** Points at a nearby block (outlining the vein it belongs to), or leads the way when it's far. */
    @Nullable
    private static Component show(ServerPlayer p, FairyEntity f, BlockPos at, Component name) {
        if (at.distSqr(p.blockPosition()) > 24 * 24) {
            f.highlightVein(p, at);
            return FairyPlaces.guide(p, GlobalPos.of(p.level().dimension(), at), name, "block");
        }
        f.pointTo(p, at, name);
        return null;
    }

    /** The nearest spawner (mob or trial spawner) in the loaded chunks around you. */
    @Nullable
    public static Component spawner(ServerPlayer p) {
        FairyEntity f = FairyManager.get(p);
        if (f == null) return Component.translatable("commands.cubicdreams_fairy_companion.not_summoned");
        FairyData d = p.getData(FairyCompanion.FAIRY_DATA);
        if (d.tier(FairyTree.Branch.EXPLORER) < 4 || !d.has(FairyTree.Ability.BUILDINGS)) return Component.translatable("message.cubicdreams_fairy_companion.find_locked", 4);
        ServerLevel level = p.serverLevel();
        BlockPos c = p.blockPosition(), best = null;
        double bestD = Double.MAX_VALUE;
        int r = 4;
        for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
            if (!level.hasChunk((c.getX() >> 4) + dx, (c.getZ() >> 4) + dz)) continue;
            LevelChunk ch = level.getChunk((c.getX() >> 4) + dx, (c.getZ() >> 4) + dz);
            for (var e : ch.getBlockEntities().entrySet()) {
                if (!(e.getValue() instanceof SpawnerBlockEntity || e.getValue() instanceof TrialSpawnerBlockEntity)) continue;
                double dd = e.getKey().distSqr(c);
                if (dd < bestD) { bestD = dd; best = e.getKey(); }
            }
        }
        if (best == null) return Component.translatable("message.cubicdreams_fairy_companion.find_none", f.getDisplayName(), r * 16);
        return show(p, f, best, level.getBlockState(best).getBlock().getName());
    }

    /** The nearest block of this kind within r blocks (only loaded chunks; sections without it are skipped quickly). */
    @Nullable
    static BlockPos nearestBlock(ServerLevel level, BlockPos c, Block b, int r) {
        BlockPos best = null;
        double bestD = (double) r * r;
        int minY = Math.max(level.getMinBuildHeight(), c.getY() - r), maxY = Math.min(level.getMaxBuildHeight() - 1, c.getY() + r);
        for (int cx = (c.getX() - r) >> 4; cx <= (c.getX() + r) >> 4; cx++) for (int cz = (c.getZ() - r) >> 4; cz <= (c.getZ() + r) >> 4; cz++) {
            if (!level.hasChunk(cx, cz)) continue;
            LevelChunk ch = level.getChunk(cx, cz);
            for (int sy = level.getSectionIndex(minY); sy <= level.getSectionIndex(maxY); sy++) {
                LevelChunkSection sec = ch.getSection(sy);
                if (sec.hasOnlyAir() || !sec.getStates().maybeHas(s -> s.is(b))) continue;
                int baseY = level.getMinBuildHeight() + sy * 16;
                for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) {
                    if (!sec.getBlockState(x, y, z).is(b)) continue;
                    BlockPos q = new BlockPos((cx << 4) + x, baseY + y, (cz << 4) + z);
                    double d = q.distSqr(c);
                    if (d < bestD) { bestD = d; best = q; }
                }
            }
        }
        return best;
    }

    private static Component biomeName(ResourceLocation id) {
        return Component.translatableWithFallback("biome." + id.getNamespace() + "." + id.getPath(), pretty(id));
    }

    /** "minecraft:village_plains" becomes "Village plains". */
    public static String pretty(ResourceLocation id) {
        String s = id.getPath().replace('/', ' ').replace('_', ' ');
        return s.isEmpty() ? id.toString() : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    // ------------------------------------------------------------------ night vision (every second)

    private static final java.util.Map<java.util.UUID, Integer> OUTSIDE = new java.util.HashMap<>();
    private static int outside(ServerPlayer p) { return OUTSIDE.merge(p.getUUID(), 1, Integer::sum) ; }

    public static void tickSecond(ServerPlayer p) {
        FairyEntity f = FairyManager.get(p);
        FairyData d = p.getData(FairyCompanion.FAIRY_DATA);
        if (f == null || f.isStopped() || d.tier(FairyTree.Branch.EXPLORER) < 3 || !d.has(FairyTree.Ability.NIGHT_VISION)) return;
        ServerLevel level = p.serverLevel();
        BlockPos eye = BlockPos.containing(p.getEyePosition());
        // "underground" by sky light only: block light would count the fairy's own light and make it switch on and off
        boolean cave = level.dimensionType().hasSkyLight() && level.getBrightness(net.minecraft.world.level.LightLayer.SKY, eye) < 4 && !level.canSeeSky(eye);
        var nv = p.getEffect(MobEffects.NIGHT_VISION);
        boolean ours = nv != null && nv.isAmbient() && nv.getDuration() <= 400;
        if (cave) {
            // renewed well before the last 10 seconds, when vanilla starts flickering it
            if ((nv == null || ours && nv.getDuration() < 300) && FairyManager.spend(p, 1))
                p.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 400, 0, true, false, true), f);
        } else if (ours && outside(p) >= 3) {
            OUTSIDE.remove(p.getUUID());
            p.removeEffect(MobEffects.NIGHT_VISION); // out of the cave for 3 s: switched off cleanly, not left to flicker out
        }
        if (cave) OUTSIDE.remove(p.getUUID());
    }

    // ------------------------------------------------------------------ the Errand

    /** Minutes until the Errand can be run again (0 = ready). */
    public static long errandWaitMinutes(ServerPlayer p) {
        long left = NEXT_ERRAND.getOrDefault(p.getUUID(), 0L) - p.server.overworld().getGameTime();
        return left > 0 ? (left + 1199) / 1200 : 0;
    }

    /** The errand bundles from the config that exist in this game ("item=count"). The client reads the same synced config. */
    public static List<String> errandChoices() {
        return Config.ERRAND_ITEMS.get().stream().map(String::valueOf).filter(s -> parse(s) != null).toList();
    }

    @Nullable
    public static Component errand(ServerPlayer p) { return errand(p, ""); }

    /**
     * Calls the fairy back early from its errand: it brings a share of the bundle in proportion to how long it was away
     * (nothing if it barely left), and the rest time starts now.
 */
    public static void callBack(ServerPlayer p) {
        FairyData d = p.getData(FairyCompanion.FAIRY_DATA);
        if (!d.onErrand()) return;
        long total = Math.max(1, Config.ERRAND_MINUTES.get() * 1200L);
        double done = Math.max(0, Math.min(1, 1 - d.restTicks() / (double) total));
        ItemStack full = parse(d.errand());
        int n = full == null ? 0 : (int) Math.floor(full.getCount() * done);
        p.setData(FairyCompanion.FAIRY_DATA, d.withErrand(0, "").withSummoned(true));
        NEXT_ERRAND.put(p.getUUID(), p.server.overworld().getGameTime() + Config.ERRAND_COOLDOWN_MINUTES.get() * 1200L);
        FairyManager.ensure(p);
        cubicdreams.fairycompanion.FairyLog.log(p, "errand", "called back at %.0f%%, brings %d", done * 100, n);
        if (n > 0) returnFromErrand(p, BuiltInRegistries.ITEM.getKey(full.getItem()) + "=" + n);
        else p.displayClientMessage(Component.translatable("message.cubicdreams_fairy_companion.errand_early",
                FairyManager.displayName(p.getData(FairyCompanion.FAIRY_DATA))), false);
    }

    /** @param wish one of {@link #errandChoices()} to ask for, or empty for "whatever you find" (a random one). */
    @Nullable
    public static Component errand(ServerPlayer p, String wish) {
        FairyEntity f = FairyManager.get(p);
        if (f == null) return Component.translatable("commands.cubicdreams_fairy_companion.not_summoned");
        FairyData d = p.getData(FairyCompanion.FAIRY_DATA);
        if (d.tier(FairyTree.Branch.EXPLORER) < 5 || !d.has(FairyTree.Ability.ERRAND)) return Component.translatable("message.cubicdreams_fairy_companion.find_locked", 5);
        if (errandWaitMinutes(p) > 0) return Component.translatable("message.cubicdreams_fairy_companion.errand_wait", f.getDisplayName(), errandWaitMinutes(p));
        if (FairyManager.sparkle(p) < Config.ERRAND_COST.get()) return Component.translatable("message.cubicdreams_fairy_companion.find_tired", f.getDisplayName());
        List<String> items = errandChoices();
        if (items.isEmpty()) return Component.translatable("message.cubicdreams_fairy_companion.find_unknown");
        FairyManager.spend(p, Config.ERRAND_COST.get());
        String bundle = items.contains(wish) ? wish : items.get(p.getRandom().nextInt(items.size()));
        long ticks = Config.ERRAND_MINUTES.get() * 1200L;
        NEXT_ERRAND.put(p.getUUID(), p.server.overworld().getGameTime() + ticks + Config.ERRAND_COOLDOWN_MINUTES.get() * 1200L);
        p.setData(FairyCompanion.FAIRY_DATA, d.withErrand(ticks, bundle));
        cubicdreams.fairycompanion.FairyLog.log(p, "errand", "off for %s (asked for: %s), back in %d min", bundle, wish.isEmpty() ? "anything" : wish, Config.ERRAND_MINUTES.get());
        p.displayClientMessage(Component.translatable("message.cubicdreams_fairy_companion.errand_off", f.getDisplayName(), Config.ERRAND_MINUTES.get()), false);
        f.playSound(FairyCompanion.SOUND_WEE.get(), 0.9F, 1.2F);
        FairyManager.ensure(p); // it flies off (the entity goes away until it comes back)
        return null;
    }

    /** Called when the errand time is up: the bundle lands at your feet. */
    public static void returnFromErrand(ServerPlayer p, String bundle) {
        ItemStack stack = parse(bundle);
        cubicdreams.fairycompanion.FairyLog.log(p, "errand", "back with %s", stack == null ? "nothing (unknown item " + bundle + ")" : bundle);
        if (stack == null) return;
        var drop = new ItemEntity(p.level(), p.getX(), p.getY() + 0.3, p.getZ(), stack, 0, 0, 0);
        drop.setNoPickUpDelay();
        drop.setTarget(p.getUUID());
        p.level().addFreshEntity(drop);
        p.displayClientMessage(Component.translatable("message.cubicdreams_fairy_companion.errand_back",
                FairyManager.displayName(p.getData(FairyCompanion.FAIRY_DATA)), stack.getCount(), stack.getHoverName()), false);
    }

    /** "minecraft:oak_log=16" as a stack, or null if the item doesn't exist. */
    @Nullable
    public static ItemStack parse(String s) {
        int eq = s.indexOf('=');
        ResourceLocation id = ResourceLocation.tryParse((eq < 0 ? s : s.substring(0, eq)).strip());
        if (id == null || !BuiltInRegistries.ITEM.containsKey(id)) return null;
        int n = 1;
        if (eq >= 0) try { n = Integer.parseInt(s.substring(eq + 1).strip()); } catch (NumberFormatException e) { return null; }
        var item = BuiltInRegistries.ITEM.get(id);
        return new ItemStack(item, Math.max(1, Math.min(n, item.getDefaultMaxStackSize())));
    }
}
