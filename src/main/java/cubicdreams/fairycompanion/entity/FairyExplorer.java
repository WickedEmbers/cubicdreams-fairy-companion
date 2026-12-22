package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.Config;
import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.Acting;
import cubicdreams.fairycompanion.data.FairyData;
import cubicdreams.fairycompanion.data.FairyProfile;
import cubicdreams.fairycompanion.data.FairyTree;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.phys.AABB;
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
 * The Explorer tree beyond Waypoints: the menu's Find tab, Sight and the Fairy ring.
 * <ul>
 *   <li>2 Biomes: "find me a jungle"; she leads the way along a sparkle trail.</li>
 *   <li>3 Buildings: any structure in the pack (from the game's registry, so modded ones too), plus the nearest spawner.
 *       Fairy ring to your own places.</li>
 *   <li>4 Sight: highlights a group (ores, wood, plants) or one block through walls, ATM metals included. Fairy ring reaches
 *       biomes.</li>
 *   <li>5 Fairy ring reaches structures. (Treasure hunter and Fetch come with their own trips.)</li>
 * </ul>
 * Searches use the game's own locate code, limited in range by tier and with a short cooldown so they can't be spammed.
 */
public final class FairyExplorer {
    public enum Kind { BIOME, STRUCTURE, BLOCK, GROUP }

    /** Sight groups: name and the block tags in it. */
    public static final Map<String, List<TagKey<Block>>> GROUPS = new java.util.LinkedHashMap<>();
    static {
        GROUPS.put("ores", List.of(Tags.Blocks.ORES));
        GROUPS.put("wood", List.of(BlockTags.LOGS));
        GROUPS.put("plants", List.of(BlockTags.FLOWERS, BlockTags.CROPS, BlockTags.SAPLINGS, BlockTags.CAVE_VINES,
                TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath("c", "mushrooms"))));
    }

    private static final Map<UUID, Long> NEXT_FIND = new HashMap<>();
    private static final int MAX_RESULTS = 40;

    private FairyExplorer() {}

    public static void forget(UUID player) { NEXT_FIND.remove(player); SEARCHES.remove(player); }
    public static void forgetAll() { NEXT_FIND.clear(); SEARCHES.clear(); }

    // ------------------------------------------------------------------ 0.38.0: biome searches spread over ticks

    /** Biome samples per tick for one search (each is one climate lookup). Public for the tests. */
    public static int SAMPLES_PER_TICK = 1000;

    /** A biome search in progress: square rings around where you stood, nearest ring first; done at the first ring with a hit. */
    private static final class BiomeSearch {
        final UUID fairy;
        final ServerLevel level;
        final java.util.function.Predicate<net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome>> match;
        final int ox, oz, step, rings, range;
        final int[] ys;
        final java.util.function.Consumer<BlockPos> done;
        int ring, idx, heightIndex;
        BlockPos best;
        double bestD = Double.MAX_VALUE;

        BiomeSearch(ServerPlayer p, UUID fairy, ResourceLocation rl, int radius, java.util.function.Consumer<BlockPos> done) {
            this.fairy = fairy;
            this.level = p.serverLevel();
            var key = ResourceKey.create(Registries.BIOME, rl);
            this.match = h -> h.is(key);
            this.ox = p.getBlockX(); this.oz = p.getBlockZ();
            this.range = radius;
            this.step = radius > 4096 ? 64 : 32;
            this.rings = Math.max(1, (radius + step - 1) / step);
            int low = level.getMinBuildHeight() + 1, high = level.getMaxBuildHeight() - 1;
            this.ys = net.minecraft.util.Mth.outFromOrigin(Math.clamp(p.getBlockY(), low, high), low, high, 64).toArray();
            this.done = done;
        }

        /** Runs up to {@code budget} samples. @return true when finished (found or not). */
        boolean run(int budget) {
            var src = level.getChunkSource().getGenerator().getBiomeSource();
            var sampler = level.getChunkSource().randomState().sampler();
            while (budget > 0) {
                int count = ring == 0 ? 1 : 8 * ring;
                if (idx >= count) {
                    if (best != null || ring >= rings) return true;
                    ring++; idx = 0; continue;
                }
                int dx, dz;
                if (ring == 0) { dx = 0; dz = 0; }
                else {
                    int side = idx / (2 * ring), off = idx % (2 * ring);
                    switch (side) {
                        case 0 -> { dx = -ring + off; dz = -ring; }
                        case 1 -> { dx = ring; dz = -ring + off; }
                        case 2 -> { dx = ring - off; dz = ring; }
                        default -> { dx = -ring; dz = ring - off; }
                    }
                }
                int x = ox + Math.clamp(dx * step, -range, range), z = oz + Math.clamp(dz * step, -range, range);
                if (!level.getWorldBorder().isWithinBounds(new BlockPos(x,0,z))) {
                    idx++; heightIndex = 0; budget--; continue;
                }
                // Carry a partial column across ticks instead of exceeding a small shared budget.
                while (heightIndex < ys.length) {
                    if (budget == 0) return false;
                    int y = ys[heightIndex++];
                    budget--;
                    if (match.test(src.getNoiseBiome(net.minecraft.core.QuartPos.fromBlock(x), net.minecraft.core.QuartPos.fromBlock(y), net.minecraft.core.QuartPos.fromBlock(z), sampler))) {
                        double d = (double) (x - ox) * (x - ox) + (double) (z - oz) * (z - oz);
                        if (d < bestD) { bestD = d; best = new BlockPos(x, y, z); }
                        break;
                    }
                }
                idx++;
                heightIndex = 0;
            }
            return false;
        }

        int reach() { return Math.min(range,ring * step); }
    }

    private static final Map<UUID, BiomeSearch> SEARCHES = new HashMap<>();

    public static boolean searching(ServerPlayer p) { return SEARCHES.containsKey(p.getUUID()); }

    /** Starts a biome search; {@code done} gets the spot or null. False if one is already running for this player. */
    static boolean searchBiome(ServerPlayer p, FairyEntity f, ResourceLocation rl, int radius, java.util.function.Consumer<BlockPos> done) {
        if (SEARCHES.containsKey(p.getUUID())) return false;
        SEARCHES.put(p.getUUID(), new BiomeSearch(p, f.getProfileId(), rl, radius, done));
        p.displayClientMessage(FairyVoice.msg("message.cubicdreams_fairy_companion.find_searching", f.getDisplayName()), true);
        return true;
    }

    /** Every tick: runs the player's search a little; once a second she shows she's busy (sparkles, a chime, how far she's looked). */
    public static void tickSearch(ServerPlayer p) {
        BiomeSearch s = SEARCHES.get(p.getUUID());
        if (s == null) return;
        if (p.isRemoved() || p.serverLevel() != s.level) { SEARCHES.remove(p.getUUID()); return; }
        boolean finished = s.run(Math.max(1,SAMPLES_PER_TICK / Math.max(1, SEARCHES.size())));
        FairyEntity f = FairyManager.entityOf(p, s.fairy);
        if (!finished) {
            if (p.tickCount % 20 == 0 && f != null) {
                FairyFx.particles(p.serverLevel(), net.minecraft.core.particles.ParticleTypes.END_ROD, f.getX(), f.getY() + 0.4, f.getZ(), 6, 0.3, 0.3, 0.3, 0.02);
                f.playSound(net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_CHIME, 0.4F, 1.6F);
                p.displayClientMessage(Component.translatable("message.cubicdreams_fairy_companion.find_searching_far", f.getDisplayName(), s.reach()), true);
            }
            return;
        }
        SEARCHES.remove(p.getUUID());
        BlockPos hit = s.best;
        Acting.as(s.fairy, () -> s.done.accept(hit));
    }

    /** Test hook: runs a search to the end at once. */
    public static BlockPos searchNow(ServerPlayer p, ResourceLocation rl, int radius) {
        BlockPos[] out = new BlockPos[1];
        BiomeSearch s = new BiomeSearch(p, p.getUUID(), rl, radius, x -> out[0] = x);
        while (!s.run(Integer.MAX_VALUE / 2)) { }
        return s.best;
    }

    public static int minTier(Kind k) {
        return switch (k) { case BIOME -> 2; case STRUCTURE -> 3; case BLOCK, GROUP -> 4; };
    }

    private static FairyTree.Ability ability(Kind k) {
        return switch (k) {
            case BIOME -> FairyTree.Ability.BIOMES;
            case STRUCTURE -> FairyTree.Ability.BUILDINGS;
            case BLOCK, GROUP -> FairyTree.Ability.SIGHT;
        };
    }

    /** The out fairy best at Explorer who has this ability, or null. */
    @Nullable
    private static FairyEntity finder(ServerPlayer p, Kind k) {
        FairyEntity f = FairyManager.best(p, FairyTree.Branch.EXPLORER, ability(k));
        if (f == null) return null;
        FairyProfile q = p.getData(FairyCompanion.FAIRY_DATA).profile(f.getProfileId());
        return q != null && q.tier(FairyTree.Branch.EXPLORER) >= minTier(k) ? f : null;
    }

    private static boolean allowed(ServerPlayer p, Kind k) { return finder(p, k) != null; }

    private static int explorerTier(ServerPlayer p, FairyEntity f) {
        FairyProfile q = p.getData(FairyCompanion.FAIRY_DATA).profile(f.getProfileId());
        return q == null ? 0 : q.tier(FairyTree.Branch.EXPLORER);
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
        if (allowed(p, Kind.BLOCK)) {
            for (String g : GROUPS.keySet()) if (g.contains(q)) hits.add(new String[]{"group", g});
            for (Block b : BuiltInRegistries.BLOCK) {
                ResourceLocation id = BuiltInRegistries.BLOCK.getKey(b);
                if (id.toString().contains(q) && !b.defaultBlockState().isAir()) hits.add(new String[]{"block", id.toString()});
            }
        }
        // 0.33.0: items, for everyone (Fetch is Companion 1): a "Don't fetch" button sits on these rows
        for (var it : BuiltInRegistries.ITEM) {
            ResourceLocation id = BuiltInRegistries.ITEM.getKey(it);
            if (it != net.minecraft.world.item.Items.AIR && id.toString().contains(q)) hits.add(new String[]{"item", id.toString()});
        }
        // the closest matches first: the path equal to the query, then starting with it, then the shortest
        // 0.33.0: items after what she can find, so they don't crowd out biomes, buildings and blocks
        hits.sort(Comparator.<String[]>comparingInt(h -> rank(h[1], q) + (h[0].equals("item") ? 3 : 0)).thenComparingInt(h -> h[1].length()));
        for (String[] h : hits) { if (out.size() >= MAX_RESULTS) break; out.add(h[0] + "\t" + h[1]); }
        return out;
    }

    private static int rank(String id, String q) {
        String path = id.substring(id.indexOf(':') + 1);
        if (id.indexOf(':') < 0) return -1; // Sight groups first
        return path.equals(q) ? 0 : path.startsWith(q) ? 1 : 2;
    }

    // ------------------------------------------------------------------ find

    /** Biome search radius (blocks) by Explorer tier: farther from tier 3. */
    /** Search distance for biomes. The longer distances only apply while the server still uses the original values. */
    static int biomeRadius(int tier) {
        var values = Config.FIND_BIOME_RADIUS.get();
        if (Config.EXTENDED_SEARCH.get() && values.equals(Config.FIND_BIOME_RADIUS.getDefault()))
            return (int) Config.byTier(List.of(3000,10000,12000,14000,16000),tier);
        return (int) Config.byTier(values,tier);
    }
    /** Structure search radius (chunks) by Explorer tier: farther from tier 4. */
    static int structureRadius(int tier) { return (int) Config.byTier(Config.FIND_STRUCTURE_RADIUS.get(), tier); }
    /** Sight radius (blocks) by Explorer tier. */
    /** As with biomes: a distance somebody set by hand is never overruled. */
    static int sightRadius(int tier) {
        var values=Config.SIGHT_RADIUS.get();
        if (Config.EXTENDED_SEARCH.get() && values.equals(Config.SIGHT_RADIUS.getDefault()))
            return (int)Config.byTier(List.of(0,0,0,32,48),tier);
        return (int)Config.byTier(values,tier);
    }

    /** Where the nearest biome or structure is (same dimension), or null. For structures, the y is yours. */
    @Nullable
    static BlockPos locate(ServerPlayer p, Kind kind, ResourceLocation rl, int tier) {
        ServerLevel level = p.serverLevel();
        if (kind == Kind.BIOME) {
            var key = ResourceKey.create(Registries.BIOME, rl);
            var hit = level.findClosestBiome3d(h -> h.is(key), p.blockPosition(), biomeRadius(tier), 32, 64);
            return hit == null ? null : hit.getFirst();
        }
        var holder = level.registryAccess().registryOrThrow(Registries.STRUCTURE).getHolder(ResourceKey.create(Registries.STRUCTURE, rl));
        if (holder.isEmpty()) return null;
        var hit = level.getChunkSource().getGenerator().findNearestMapStructure(level, HolderSet.direct(holder.get()), p.blockPosition(),
                structureRadius(tier), false);
        return hit == null ? null : new BlockPos(hit.getFirst().getX(), p.getBlockY(), hit.getFirst().getZ());
    }

    /** Finds the nearest one and leads you there, or (Sight) highlights them. @return null on success, else why not. */
    @Nullable
    public static Component find(ServerPlayer p, String kindKey, String id) {
        Kind kind;
        try { kind = Kind.valueOf(kindKey.toUpperCase(Locale.ROOT)); } catch (IllegalArgumentException e) { return FairyVoice.msg("message.cubicdreams_fairy_companion.find_unknown"); }
        if (FairyManager.get(p) == null) return Component.translatable("commands.cubicdreams_fairy_companion.not_summoned");
        FairyEntity f = finder(p, kind);
        if (f == null) return FairyVoice.msg("message.cubicdreams_fairy_companion.find_locked", minTier(kind));
        int tier = explorerTier(p, f);
        ResourceLocation rl = kind == Kind.GROUP ? null : ResourceLocation.tryParse(id);
        if (kind == Kind.GROUP ? !GROUPS.containsKey(id) : rl == null) return FairyVoice.msg("message.cubicdreams_fairy_companion.find_unknown");
        long now = p.serverLevel().getGameTime();
        if (now < NEXT_FIND.getOrDefault(p.getUUID(), 0L)) return FairyVoice.msg("message.cubicdreams_fairy_companion.find_wait");
        FairyProfile q = p.getData(FairyCompanion.FAIRY_DATA).profile(f.getProfileId());
        int cost = (int) Math.round((kind == Kind.STRUCTURE ? Config.FIND_COST.get() * 2 : Config.FIND_COST.get())
                * FairyTraits.findCost(q.traitEnum()));
        return Acting.as(f.getProfileId(), () -> {
            if (FairyManager.sparkle(p) < cost) return FairyVoice.msg("message.cubicdreams_fairy_companion.find_tired", f.getDisplayName());
            NEXT_FIND.put(p.getUUID(), now + (tier >= 5 ? 30 : 60)); // all searches faster at tier 5
            if (!FairySpells.attempt(p, f, FairyTree.Branch.EXPLORER, cost)) return FairyVoice.msg("message.cubicdreams_fairy_companion.find_fizzled", f.getDisplayName());
            ServerLevel level = p.serverLevel();
            return switch (kind) {
                case BIOME -> {
                    // 0.38.0 (review topic 11): spread over ticks, so a 10,000-block search never freezes the server
                    int radius = biomeRadius(tier);
                    if (!searchBiome(p, f, rl, radius, hit -> {
                        Component err = hit == null ? FairyVoice.msg("message.cubicdreams_fairy_companion.find_none", f.getDisplayName(), radius)
                                : FairyPlaces.guide(p, GlobalPos.of(level.dimension(), hit), biomeName(rl), "biome");
                        if (err != null) p.displayClientMessage(err.copy().withStyle(net.minecraft.ChatFormatting.RED), true);
                    })) yield FairyVoice.msg("message.cubicdreams_fairy_companion.find_wait");
                    yield null;
                }
                case STRUCTURE -> {
                    BlockPos hit = locate(p, kind, rl, tier);
                    if (hit == null) yield FairyVoice.msg("message.cubicdreams_fairy_companion.find_none", f.getDisplayName(), structureRadius(tier) * 16);
                    yield FairyPlaces.guide(p, GlobalPos.of(level.dimension(), hit), Component.literal(pretty(rl)), "structure");
                }
                case BLOCK, GROUP -> sight(p, f, kind, id, tier);
            };
        });
    }

    /** Sight: every matching block within the radius is outlined through walls; she points at the nearest one. */
    @Nullable
    private static Component sight(ServerPlayer p, FairyEntity f, Kind kind, String id, int tier) {
        java.util.function.Predicate<net.minecraft.world.level.block.state.BlockState> match;
        Component name;
        if (kind == Kind.GROUP) {
            List<TagKey<Block>> tags = GROUPS.get(id);
            match = s -> { for (TagKey<Block> t : tags) if (s.is(t)) return true; return false; };
            name = Component.translatable("screen.cubicdreams_fairy_companion.group." + id);
        } else {
            ResourceLocation rl = ResourceLocation.tryParse(id);
            if (rl == null || !BuiltInRegistries.BLOCK.containsKey(rl)) return FairyVoice.msg("message.cubicdreams_fairy_companion.find_unknown");
            Block b = BuiltInRegistries.BLOCK.get(rl);
            match = s -> s.is(b);
            name = b.getName();
        }
        int r = sightRadius(tier);
        List<BlockPos> all = blocksNear(p.serverLevel(), p.blockPosition(), match, r, cubicdreams.fairycompanion.net.HighlightPayload.MAX_BLOCKS);
        if (all.isEmpty()) return FairyVoice.msg("message.cubicdreams_fairy_companion.find_none", f.getDisplayName(), r);
        cubicdreams.fairycompanion.net.HighlightPayload.send(p, cubicdreams.fairycompanion.net.HighlightPayload.OUTLINE, FairyEntity.ALERT_FIND,
                Config.HIGHLIGHT_SECONDS.get() * 20, all);
        f.pointTo(p, all.get(0), name);
        p.displayClientMessage(FairyVoice.msg("message.cubicdreams_fairy_companion.sight", f.getDisplayName(), all.size(), name), true);
        return null;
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
        if (FairyManager.get(p) == null) return Component.translatable("commands.cubicdreams_fairy_companion.not_summoned");
        FairyEntity f = finder(p, Kind.STRUCTURE);
        if (f == null) return FairyVoice.msg("message.cubicdreams_fairy_companion.find_locked", minTier(Kind.STRUCTURE));
        ServerLevel level = p.serverLevel();
        BlockPos c = p.blockPosition(), best = null;
        double bestD = Double.MAX_VALUE;
        int r = Config.EXTENDED_SEARCH.get() ? 4+2*Math.clamp(explorerTier(p,f)-3,0,2) : 4;
        for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
            if (!level.hasChunk((c.getX() >> 4) + dx, (c.getZ() >> 4) + dz)) continue;
            LevelChunk ch = level.getChunk((c.getX() >> 4) + dx, (c.getZ() >> 4) + dz);
            for (var e : ch.getBlockEntities().entrySet()) {
                if (!(e.getValue() instanceof SpawnerBlockEntity || e.getValue() instanceof TrialSpawnerBlockEntity)) continue;
                double dd = e.getKey().distSqr(c);
                if (dd < bestD) { bestD = dd; best = e.getKey(); }
            }
        }
        if (best == null) return FairyVoice.msg("message.cubicdreams_fairy_companion.find_none", f.getDisplayName(), r * 16);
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

    /** Matching blocks within r blocks, nearest first, at most {@code max} (only loaded chunks; empty sections skipped quickly). */
    static List<BlockPos> blocksNear(ServerLevel level, BlockPos c, java.util.function.Predicate<net.minecraft.world.level.block.state.BlockState> match, int r, int max) {
        if (max<=0) return List.of();
        Comparator<BlockPos> nearest=Comparator.comparingDouble(q -> q.distSqr(c));
        var keep=new java.util.PriorityQueue<BlockPos>(nearest.reversed());
        var q=new BlockPos.MutableBlockPos();
        int minY = Math.max(level.getMinBuildHeight(), c.getY() - r), maxY = Math.min(level.getMaxBuildHeight() - 1, c.getY() + r);
        double rr = (double) r * r;
        for (int cx = (c.getX() - r) >> 4; cx <= (c.getX() + r) >> 4; cx++) for (int cz = (c.getZ() - r) >> 4; cz <= (c.getZ() + r) >> 4; cz++) {
            if (!level.hasChunk(cx, cz)) continue;
            LevelChunk ch = level.getChunk(cx, cz);
            for (int sy = level.getSectionIndex(minY); sy <= level.getSectionIndex(maxY); sy++) {
                LevelChunkSection sec = ch.getSection(sy);
                if (sec.hasOnlyAir() || !sec.getStates().maybeHas(match)) continue;
                int baseY = level.getMinBuildHeight() + sy * 16;
                for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) {
                    if (!match.test(sec.getBlockState(x, y, z))) continue;
                    q.set((cx << 4) + x, baseY + y, (cz << 4) + z);
                    if (q.distSqr(c)>rr || keep.size()==max && nearest.compare(q,keep.element())>=0) continue;
                    if (keep.size()==max) keep.remove();
                    keep.add(q.immutable());
                }
            }
        }
        var out=new ArrayList<>(keep);
        out.sort(nearest);
        return out;
    }

    private static Component biomeName(ResourceLocation id) {
        return Component.translatableWithFallback("biome." + id.getNamespace() + "." + id.getPath(), pretty(id));
    }

    /** "minecraft:village_plains" becomes "Village plains". */
    public static String pretty(ResourceLocation id) {
        String s = id.getPath().replace('/', ' ').replace('_', ' ');
        return s.isEmpty() ? id.toString() : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    // ------------------------------------------------------------------ Fairy ring (tiers 3 to 5)

    /** The highest place kind the ring reaches at this Explorer tier: 3 own places, 4 biomes, 5 structures. */
    public static int ringTier(String kind) { return switch (kind) { case "biome" -> 4; case "structure" -> 5; default -> 3; }; }

    /** Minutes until the ring is ready for the fairy best at it (0 = ready, -1 = nobody knows it). */
    public static long ringWaitMinutes(ServerPlayer p) {
        FairyEntity f = ringFairy(p, 0);
        if (f == null) return -1;
        FairyProfile q = p.getData(FairyCompanion.FAIRY_DATA).profile(f.getProfileId());
        long left = q == null ? 0 : q.timer("ring") - p.server.overworld().getGameTime();
        return left > 0 ? (left + 1199) / 1200 : 0;
    }

    /**
     * 1.0.2 (): every fairy keeps her own ring cooldown, and
     * the ring now asks one who is ready: the most skilled ready one with at least {@code minTier} in Explorer, else (to say
     * how long to wait) the one ready soonest. Public for the tests.
 */
    @Nullable
    public static FairyEntity ringFairy(ServerPlayer p, int minTier) {
        var d = p.getData(FairyCompanion.FAIRY_DATA);
        long now = p.server.overworld().getGameTime();
        FairyEntity ready = null, soonest = null;
        int readyTier = -1;
        long soonestAt = Long.MAX_VALUE;
        for (FairyEntity f : FairyManager.all(p)) {
            FairyProfile q = d.profile(f.getProfileId());
            if (q == null || !q.has(FairyTree.Ability.FAIRY_RING) || q.happiness() <= 0 || q.tier(FairyTree.Branch.EXPLORER) < minTier) continue;
            if (q.ready("ring", now)) { if (q.tier(FairyTree.Branch.EXPLORER) > readyTier) { readyTier = q.tier(FairyTree.Branch.EXPLORER); ready = f; } }
            else if (q.timer("ring") < soonestAt) { soonestAt = q.timer("ring"); soonest = f; }
        }
        return ready != null ? ready : soonest;
    }

    /**
     * The Fairy ring: teleports you and your party to a place in this dimension. {@code arg} is "place:&lt;key&gt;",
     * "biome:&lt;id&gt;" or "structure:&lt;id&gt;". No sparkle; a long cooldown by her tier (60/50/40 min). You land on solid
     * ground at the surface near the target, never in water, lava or mid-air, and outside a structure rather than inside.
     * @return null on success, else why not.
 */
    @Nullable
    public static Component ring(ServerPlayer p, String arg) {
        int colon = arg.indexOf(':');
        if (colon < 0) return FairyVoice.msg("message.cubicdreams_fairy_companion.find_unknown");
        String kind = arg.substring(0, colon), what = arg.substring(colon + 1);
        FairyEntity f = ringFairy(p, ringTier(kind));
        if (f != null && (f.isStopped() || !p.isAlive() || p.isSpectator()))
            return Component.translatable("skills.cubicdreams_fairy_companion.ring_changed");
        if (f == null) return FairyManager.best(p, FairyTree.Branch.EXPLORER, FairyTree.Ability.FAIRY_RING) == null
                ? FairyVoice.msg("message.cubicdreams_fairy_companion.find_locked", 3) : FairyVoice.msg("message.cubicdreams_fairy_companion.find_locked", ringTier(kind));
        FairyProfile q = p.getData(FairyCompanion.FAIRY_DATA).profile(f.getProfileId());
        int tier = q.tier(FairyTree.Branch.EXPLORER);
        long now = p.server.overworld().getGameTime();
        if (!q.ready("ring", now)) return FairyVoice.msg("message.cubicdreams_fairy_companion.ring_wait", f.getDisplayName(), (q.timer("ring") - now + 1199) / 1200);
        ServerLevel level = p.serverLevel();
        BlockPos target;
        Component label;
        if (kind.equals("place")) {
            if (what.startsWith("pet:")) return FairyVoice.msg("message.cubicdreams_fairy_companion.find_unknown");
            GlobalPos g = FairyPlaces.resolve(p, what);
            if (g == null) return Component.translatable("commands.cubicdreams_fairy_companion.unknown_mark", FairyPlaces.label(what));
            if (!g.dimension().equals(level.dimension())) return FairyVoice.msg("message.cubicdreams_fairy_companion.ring_other_dimension", f.getDisplayName());
            target = g.pos();
            label = FairyPlaces.label(what);
        } else {
            ResourceLocation rl = ResourceLocation.tryParse(what);
            Kind k = kind.equals("biome") ? Kind.BIOME : kind.equals("structure") ? Kind.STRUCTURE : null;
            if (rl == null || k == null) return FairyVoice.msg("message.cubicdreams_fairy_companion.find_unknown");
            label = k == Kind.BIOME ? biomeName(rl) : Component.literal(pretty(rl));
            if (k == Kind.BIOME) {
                int radius = biomeRadius(tier);
                if (!searchBiome(p, f, rl, radius, hit -> {
                    Component err = hit == null ? FairyVoice.msg("message.cubicdreams_fairy_companion.find_none", f.getDisplayName(), radius)
                            : completeBiomeRing(p, f, level, hit, label);
                    if (err != null) p.displayClientMessage(err.copy().withStyle(net.minecraft.ChatFormatting.RED), true);
                })) return FairyVoice.msg("message.cubicdreams_fairy_companion.find_wait");
                return null;
            }
            target = locate(p, k, rl, tier);
            if (target == null) return FairyVoice.msg("message.cubicdreams_fairy_companion.find_none", f.getDisplayName(), structureRadius(tier) * 16);
        }
        return ringTo(p, f, tier, level, target, kind, label, now);
    }

    /** A large biome search can outlive the fairy's deployment or another cast. */
    @Nullable
    static Component completeBiomeRing(ServerPlayer p,FairyEntity f,ServerLevel level,BlockPos hit,Component label) {
        var q=p.getData(FairyCompanion.FAIRY_DATA).profile(f.getProfileId());
        long now=p.server.overworld().getGameTime();
        if (p.isRemoved() || !p.isAlive() || p.isSpectator() || p.serverLevel()!=level || !f.isAlive()
                || f.level()!=level || FairyManager.entityOf(p,f.getProfileId())!=f || f.isStopped()
                || q==null || q.isAway() || q.happiness()<=0 || !q.has(FairyTree.Ability.FAIRY_RING)
                || q.tier(FairyTree.Branch.EXPLORER)<ringTier("biome"))
            return Component.translatable("skills.cubicdreams_fairy_companion.ring_changed");
        if (!q.ready("ring",now)) return FairyVoice.msg("message.cubicdreams_fairy_companion.ring_wait",f.getDisplayName(),
                (q.timer("ring")-now+1199)/1200);
        return ringTo(p,f,q.tier(FairyTree.Branch.EXPLORER),level,hit,"biome",label,now);
    }

    /** Snapshot the players before searching around each owner. Friends cannot recruit further players. */
    public static List<Entity> ringCompanions(ServerPlayer p) {
        int friends=Config.RING_PEOPLE.get(), pets=Config.RING_PETS.get();
        var level=p.serverLevel();
        List<ServerPlayer> owners=new ArrayList<>();
        owners.add(p);
        for (ServerPlayer other:level.players()) {
            if (other!=p && other.isAlive() && !other.isSpectator() && other.isShiftKeyDown()
                    && !other.isPassenger() && !other.isSleeping() && other.distanceToSqr(p)<=friends*friends)
                owners.add(other);
        }
        List<Entity> party=new ArrayList<>(owners.subList(1,owners.size()));
        for (ServerPlayer owner:owners) {
            for (Mob e:level.getEntitiesOfClass(Mob.class,owner.getBoundingBox().inflate(pets))) {
                if (!(e instanceof OwnableEntity owned) || !owner.getUUID().equals(owned.getOwnerUUID())
                        || e instanceof FairyEntity || !e.isAlive() || e.isPassenger() || e.isVehicle()
                        || e.distanceToSqr(owner)>pets*pets) continue;
                if (!Config.RING_SITTING.get() && e instanceof TamableAnimal animal && animal.isOrderedToSit()) continue;
                if (e.isLeashed() && !owners.contains(e.getLeashHolder())) continue;
                party.add(e);
            }
        }
        return party;
    }

    /** Check distinct, loaded, dry landing spaces before anyone moves or the shared trip starts. */
    static List<BlockPos> seats(ServerLevel level,BlockPos land,List<Entity> party) {
        var positions=new ArrayList<BlockPos>();
        var used=new ArrayList<AABB>();
        Map<BlockPos,Boolean> terrain = new HashMap<>();
        used.add(new AABB(land).expandTowards(0,1,0));
        // Reserve space once for bystanders. Party members will vacate their old spots.
        if (!party.isEmpty()) {
            for (var bystander : level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,
                    new AABB(land).inflate(10, 5, 10), e -> e.isAlive() && !e.isSpectator() && !party.contains(e)))
                used.add(bystander.getBoundingBox());
        }
        for (Entity traveler:party) {
            BlockPos chosen=null;
            search: for (int r=1;r<=8;r++) for (int dx=-r;dx<=r;dx++) for (int dz=-r;dz<=r;dz++) {
                if (Math.max(Math.abs(dx),Math.abs(dz))!=r) continue;
                for (int dy:HEIGHTS) {
                    BlockPos feet=land.offset(dx,dy,dz);
                    if (!terrain.computeIfAbsent(feet, at -> level.isLoaded(at) && standable(level,at))) continue;
                    AABB box=traveler.getDimensions(net.minecraft.world.entity.Pose.STANDING)
                            .makeBoundingBox(feet.getX()+.5,feet.getY(),feet.getZ()+.5);
                    if (!level.getWorldBorder().isWithinBounds(box) || used.stream().anyMatch(box::intersects)
                            || !level.noCollision(traveler,box) || !clearOfHazards(level, box)) continue;
                    chosen=feet;
                    used.add(box);
                    break search;
                }
            }
            if (chosen==null) return null;
            positions.add(chosen);
        }
        return positions;
    }
    private static final int[] HEIGHTS={0,1,-1,2,-2};

    @Nullable
    private static Component ringTo(ServerPlayer p, FairyEntity f, int tier, ServerLevel level, BlockPos target, String kind, Component label, long now) {
        BlockPos land = safeLanding(level, target, kind.equals("structure") ? 24 : 0);
        if (land == null || !level.getWorldBorder().isWithinBounds(land)) return FairyVoice.msg("message.cubicdreams_fairy_companion.ring_no_ground", f.getDisplayName());
        List<Entity> along=Config.RING_COMPANIONS.get()?ringCompanions(p):List.of();
        var spaces=seats(level,land,along);
        if (spaces==null) return Component.translatable("skills.cubicdreams_fairy_companion.no_room");
        boolean cast = Acting.as(f.getProfileId(), () -> FairySpells.attempt(p, f, FairyTree.Branch.EXPLORER, 0));
        if (!cast) return FairyVoice.msg("message.cubicdreams_fairy_companion.find_fizzled", f.getDisplayName()); // no cooldown: try again
        long cd = FairySpells.fullCooldown(Config.byTier(Config.RING_MINUTES.get(), tier) * 60.0); // 0.39.0: not halved after a reunion
        FairyManager.updateFairy(p, f.getProfileId(), x -> x.withTimer("ring", now + cd));
        ringEffect(level, p.position());
        p.teleportTo(level, land.getX() + 0.5, land.getY(), land.getZ() + 0.5, p.getYRot(), p.getXRot());
        p.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
        p.resetFallDistance();
        ringEffect(level, p.position());
        int i = 0;
        for (Entity e : along) {
            BlockPos spot=spaces.get(i++);
            if (e instanceof ServerPlayer other) {
                other.teleportTo(level, spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, other.getYRot(), other.getXRot());
                other.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
                other.resetFallDistance();
                other.displayClientMessage(FairyVoice.msg(f, "message.cubicdreams_fairy_companion.ring_along", f.getDisplayName(), p.getDisplayName()), false);
                FairyManager.ensure(other);
                for (FairyEntity fe : FairyManager.all(other)) fe.teleportToOwner(other);
            } else {
                if (e instanceof Mob pet) pet.getNavigation().stop();
                e.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
                e.teleportTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5);
                e.resetFallDistance();
            }
        }
        if (!along.isEmpty()) {
            long friends=along.stream().filter(ServerPlayer.class::isInstance).count();
            p.displayClientMessage(Component.translatable("skills.cubicdreams_fairy_companion.arrived",friends+1,along.size()-friends),false);
        }
        FairyManager.ensure(p);
        for (FairyEntity e : FairyManager.all(p)) e.teleportToOwner(p);
        p.displayClientMessage(FairyVoice.msg("message.cubicdreams_fairy_companion.ring", f.getDisplayName(), label), false);
        FairyManager.jobXp(p, 3);
        return null;
    }

    /** A ring of mushrooms and sparkles around a spot (particles only: no blocks are placed), with a chime. */
    private static void ringEffect(ServerLevel level, net.minecraft.world.phys.Vec3 at) {
        var red = new net.minecraft.core.particles.ItemParticleOption(net.minecraft.core.particles.ParticleTypes.ITEM, new ItemStack(net.minecraft.world.item.Items.RED_MUSHROOM));
        var brown = new net.minecraft.core.particles.ItemParticleOption(net.minecraft.core.particles.ParticleTypes.ITEM, new ItemStack(net.minecraft.world.item.Items.BROWN_MUSHROOM));
        for (int i = 0; i < 16; i++) {
            double a = Math.PI * 2 * i / 16, x = at.x + Math.cos(a) * 1.6, z = at.z + Math.sin(a) * 1.6;
            cubicdreams.fairycompanion.entity.FairyFx.particles(level, i % 2 == 0 ? red : brown, x, at.y + 0.1, z, 3, 0.05, 0.02, 0.05, 0.02);
            cubicdreams.fairycompanion.entity.FairyFx.particles(level, net.minecraft.core.particles.ParticleTypes.END_ROD, x, at.y + 0.3, z, 2, 0.05, 0.4, 0.05, 0.01);
        }
        cubicdreams.fairycompanion.entity.FairyFx.particles(level, net.minecraft.core.particles.ParticleTypes.SPORE_BLOSSOM_AIR, at.x, at.y + 1, at.z, 40, 1.2, 0.8, 1.2, 0);
        level.playSound(null, at.x, at.y, at.z, net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_RESONATE, net.minecraft.sounds.SoundSource.PLAYERS, 1.0F, 1.3F);
        level.playSound(null, at.x, at.y, at.z, net.minecraft.sounds.SoundEvents.CHORUS_FRUIT_TELEPORT, net.minecraft.sounds.SoundSource.PLAYERS, 0.8F, 1.2F);
    }

    /**
     * Solid ground near the target to stand on: two blocks of air above a sturdy, dry top, not on leaves, not in a fluid.
     * Own places first try the spot itself (within 2 blocks across and 3 up or down). Otherwise it spirals outwards from {@code minDist} (structures: land outside, not inside) up to 48 blocks. Loads the chunks it
     * needs (far, new land is generated once: a short hitch). Works under a ceiling (the Nether) by scanning down.
 */
    @Nullable
    public static BlockPos safeLanding(ServerLevel level, BlockPos target, int minDist) {
        if (minDist == 0) {
            // a place you marked (or your bed, a death spot): right there if it's safe, even underground
            level.getChunk(target.getX() >> 4, target.getZ() >> 4);
            BlockPos best = null;
            for (BlockPos q : BlockPos.betweenClosed(target.offset(-2, -3, -2), target.offset(2, 3, 2)))
                if (standable(level, q) && (best == null || q.distSqr(target) < best.distSqr(target))) best = q.immutable();
            if (best != null) return best;
        }
        for (int r = minDist; r <= minDist + 48; r += 4) {
            int steps = r == 0 ? 1 : Math.max(8, r);
            for (int i = 0; i < steps; i++) {
                double a = Math.PI * 2 * i / steps;
                int x = target.getX() + (int) Math.round(Math.cos(a) * r), z = target.getZ() + (int) Math.round(Math.sin(a) * r);
                BlockPos at = standOn(level, x, z, target.getY());
                if (at != null) return at;
            }
        }
        return null;
    }

    @Nullable
    private static BlockPos standOn(ServerLevel level, int x, int z, int nearY) {
        level.getChunk(x >> 4, z >> 4); // generate or load it
        if (!level.dimensionType().hasCeiling()) {
            int y = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            BlockPos feet = new BlockPos(x, y, z);
            return standable(level, feet) ? feet : null;
        }
        int top = Math.min(level.getMinBuildHeight() + level.dimensionType().logicalHeight() - 3, Math.max(nearY + 16, level.getMinBuildHeight() + 8));
        for (int y = top; y > level.getMinBuildHeight() + 1; y--) {
            BlockPos feet = new BlockPos(x, y, z);
            if (standable(level, feet)) return feet;
        }
        return null;
    }

    private static final TagKey<Block> UNSAFE_RING = TagKey.create(Registries.BLOCK, FairyCompanion.id("unsafe_ring"));

    /** Nothing dangerous or liquid anywhere in the space the body takes up. */
    private static boolean clearOfHazards(ServerLevel level, AABB box) {
        AABB inner = box.deflate(1.0e-6);
        for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(inner.minX, inner.minY, inner.minZ),
                BlockPos.containing(inner.maxX, inner.maxY, inner.maxZ))) {
            if (!level.isLoaded(pos)) return false;
            var state = level.getBlockState(pos);
            if (state.is(UNSAFE_RING) || state.is(BlockTags.FIRE) || !state.getFluidState().isEmpty()) return false;
        }
        return true;
    }

    private static boolean standable(ServerLevel level, BlockPos feet) {
        if (level.isOutsideBuildHeight(feet.below()) || level.isOutsideBuildHeight(feet.above())
                || !level.getWorldBorder().isWithinBounds(feet)) return false;
        BlockPos below = feet.below();
        var ground = level.getBlockState(below);
        if (ground.is(UNSAFE_RING) || !ground.isFaceSturdy(level, below, net.minecraft.core.Direction.UP) || ground.is(BlockTags.LEAVES) || !ground.getFluidState().isEmpty()
                || ground.is(net.minecraft.world.level.block.Blocks.MAGMA_BLOCK) || ground.is(BlockTags.FIRE) || ground.is(net.minecraft.world.level.block.Blocks.BEDROCK)) return false;
        for (BlockPos q : List.of(feet, feet.above())) {
            var s = level.getBlockState(q);
            if (s.is(UNSAFE_RING) || !s.getCollisionShape(level, q).isEmpty() || !s.getFluidState().isEmpty() || s.is(BlockTags.FIRE)
                    || s.is(net.minecraft.world.level.block.Blocks.POWDER_SNOW) || s.is(net.minecraft.world.level.block.Blocks.SWEET_BERRY_BUSH)) return false;
        }
        // A small shove or retained motion can put a corner of the body into the next cell.
        // Require a one-block buffer around both body layers. Never load a passenger chunk here.
        for (BlockPos near : BlockPos.betweenClosed(feet.offset(-1,0,-1), feet.offset(1,1,1))) {
            if (!level.isLoaded(near)) return false;
            var neighbor = level.getBlockState(near);
            if (neighbor.is(UNSAFE_RING) || neighbor.is(BlockTags.FIRE)
                    || neighbor.getFluidState().is(net.minecraft.tags.FluidTags.LAVA)) return false;
        }
        return true;
    }

}
