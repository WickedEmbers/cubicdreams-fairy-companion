package cubicdreams.fairycompanion.block;

import cubicdreams.fairycompanion.data.FairyProfile;
import cubicdreams.fairycompanion.entity.FairyFx;
import cubicdreams.fairycompanion.entity.FairyScan;
import cubicdreams.fairycompanion.entity.WildFairyEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.Container;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.block.AbstractCandleBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * 1.2.0 (): what the fairies at home do besides the old chores. Each one has
 * a job (kept on her profile as {@code extra "job"}); she tries her own job's chore first, then helps with the others. Jobs
 * that change things only use what you put in the pantry (the chest beside the house), so nothing happens you didn't
 * set out for them. Also the busywork that makes the house look lived in, and the stations she likes to visit.
 */
public final class FairyHomeLife {
    /** Inclusive horizontal block coordinates, identical for work and monster prevention. */
    static boolean inside(BlockPos house, BlockPos at, int r) {
        long dx = (long) house.getX() - at.getX(), dz = (long) house.getZ() - at.getZ();
        return r > 0 && dx * dx + dz * dz <= (long) r * r;
    }

    /** Keep the section palette fast path and reject corners before collecting or acting on targets. */
    static void scan(ServerLevel level, BlockPos house, int r, int up, java.util.function.Predicate<BlockState> match,
                     java.util.function.BiConsumer<BlockPos, BlockState> visit) {
        if (r <= 0) return;
        FairyScan.box(level, house.offset(-r, -2, -r), house.offset(r, up, r), match,
                (q, s) -> { if (inside(house, q, r)) visit.accept(q, s); });
    }

    private FairyHomeLife() {}

    /** Her job at home. HELPER does a bit of everything (the old way). COOK is only ever chosen by you. */
    public enum Job {
        HELPER, FARMER, TIDIER, SHEPHERD, GARDENER, DECORATOR, GUARD, TINKERER, COOK, BREWER, MUSICIAN, SCHOLAR;
        public String key() { return name().toLowerCase(Locale.ROOT); }
        public Job next() { return values()[(ordinal() + 1) % values().length]; }
        static Job of(String s) { for (Job j : values()) if (j.key().equals(s)) return j; return null; }
        public static Job byKey(String s) { return of(s); }
    }

    /** Her job: the one you gave her, or her favourite. */
    public static Job job(FairyProfile q) {
        Job j = Job.of(q.extra("job"));
        return j != null ? j : favourite(q);
    }

    /** 1.3.0: her favourite job, from her trait. Doing it, she gets one more go each round. Never COOK (your wheat). */
    public static Job favourite(FairyProfile q) {
        return switch (q.traitEnum()) {
            case DILIGENT -> Job.FARMER;
            case SHY -> Job.TIDIER;
            case BOLD -> Job.GUARD;
            case DREAMY -> Job.GARDENER;
            case CHEEKY -> Job.DECORATOR;
        };
    }

    /** Counters, both for today's note and for the welcome-home report. */
    public static final String[] COUNTS = {"harvested", "picked_up", "fed", "grown", "planted", "decorated", "cooked", "guarded", "mended", "brewed", "played", "notes"};
    public static final int HARVESTED = 0, PICKED_UP = 1, FED = 2, GROWN = 3, PLANTED = 4, DECORATED = 5, COOKED = 6, GUARDED = 7, MENDED = 8,
            BREWED = 9, PLAYED = 10, NOTES = 11;

    // ------------------------------------------------------------------ Gardener

    /** Coaxes one crop, stem, berry bush or cocoa pod near home one stage on (never saplings, which may be decoration). */
    static boolean grow(ServerLevel level, BlockPos house, int r, WildFairyEntity w) {
        List<BlockPos> found = new ArrayList<>();
        scan(level, house, r, 2, FairyHomeLife::growable, (q, s) -> found.add(q.immutable()));
        if (found.isEmpty()) return false;
        BlockPos q = found.get(level.random.nextInt(found.size()));
        BlockState s = level.getBlockState(q);
        if (!(s.getBlock() instanceof BonemealableBlock b) || !b.isValidBonemealTarget(level, q, s)) return false;
        b.performBonemeal(level, level.random, q, s);
        FairyFx.particles(level, ParticleTypes.HAPPY_VILLAGER, q.getX() + 0.5, q.getY() + 0.5, q.getZ() + 0.5, 6, 0.3, 0.3, 0.3, 0);
        w.dartTo(Vec3.atCenterOf(q).add(0, 0.8, 0));
        return true;
    }

    private static boolean growable(BlockState s) {
        if (s.is(BlockTags.SAPLINGS) || !(s.getBlock() instanceof BonemealableBlock)) return false;
        if (s.getBlock() instanceof net.minecraft.world.level.block.CropBlock c) return !c.isMaxAge(s);
        return s.getBlock() instanceof net.minecraft.world.level.block.StemBlock || s.getBlock() instanceof net.minecraft.world.level.block.SweetBerryBushBlock && s.getValue(net.minecraft.world.level.block.SweetBerryBushBlock.AGE) < 3
                || s.getBlock() instanceof net.minecraft.world.level.block.CocoaBlock && s.getValue(net.minecraft.world.level.block.CocoaBlock.AGE) < 2;
    }

    /** Most flowers she plants around one house, so the lawn doesn't turn into a meadow. */
    public static final int MAX_FLOWERS = 24;

    /** Plants a small flower from the pantry on open grass or dirt near home. */
    static boolean plant(ServerLevel level, BlockPos house, int r, Container c, WildFairyEntity w) {
        int slot = -1;
        for (int i = 0; i < c.getContainerSize() && slot < 0; i++) { ItemStack s = c.getItem(i); if (s.is(ItemTags.SMALL_FLOWERS) && s.getItem() instanceof BlockItem) slot = i; }
        if (slot < 0) return false;
        int[] flowers = {0};
        List<BlockPos> spots = new ArrayList<>();
        scan(level, house, r, 2, s -> s.is(BlockTags.FLOWERS) || s.is(Blocks.GRASS_BLOCK) || s.is(Blocks.DIRT) || s.is(Blocks.PODZOL) || s.is(Blocks.COARSE_DIRT),
                (q, s) -> { if (s.is(BlockTags.FLOWERS)) flowers[0]++; else if (level.getBlockState(q.above()).isAir()) spots.add(q.above().immutable()); });
        if (flowers[0] >= MAX_FLOWERS || spots.isEmpty()) return false;
        ItemStack seed = c.getItem(slot);
        BlockState flower = ((BlockItem) seed.getItem()).getBlock().defaultBlockState();
        for (int tries = 0; tries < 6; tries++) {
            BlockPos q = spots.get(level.random.nextInt(spots.size()));
            if (!flower.canSurvive(level, q) || q.closerThan(house, 1.5)) continue;
            level.setBlock(q, flower, 3);
            seed.shrink(1);
            c.setChanged();
            level.playSound(null, q, SoundEvents.GRASS_PLACE, SoundSource.BLOCKS, 0.6F, 1.4F);
            FairyFx.particles(level, ParticleTypes.HAPPY_VILLAGER, q.getX() + 0.5, q.getY() + 0.3, q.getZ() + 0.5, 5, 0.25, 0.2, 0.25, 0);
            w.dartTo(Vec3.atCenterOf(q).add(0, 0.8, 0));
            return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ Decorator

    /** Puts a flower (or sapling, fern, mushroom...) from the pantry into an empty flower pot, or lights an unlit candle. */
    static boolean decorate(ServerLevel level, BlockPos house, int r, Container c, WildFairyEntity w) {
        List<BlockPos> pots = new ArrayList<>(), candles = new ArrayList<>();
        scan(level, house, r, 3,
                s -> s.is(Blocks.FLOWER_POT) || isCandle(s),
                (q, s) -> { if (s.is(Blocks.FLOWER_POT)) pots.add(q.immutable()); else if (s.getValue(AbstractCandleBlock.LIT) != shouldBeLit(level, q)) candles.add(q.immutable()); });
        if (!pots.isEmpty()) {
            var full = ((FlowerPotBlock) Blocks.FLOWER_POT).getFullPotsView();
            for (int i = 0; i < c.getContainerSize(); i++) {
                ItemStack s = c.getItem(i);
                if (!(s.getItem() instanceof BlockItem bi)) continue;
                var pot = full.get(BuiltInRegistries.BLOCK.getKey(bi.getBlock()));
                if (pot == null || pot.get() == Blocks.AIR) continue;
                BlockPos q = pots.get(level.random.nextInt(pots.size()));
                level.setBlock(q, pot.get().defaultBlockState(), 3);
                s.shrink(1);
                c.setChanged();
                level.playSound(null, q, SoundEvents.CROP_PLANTED, SoundSource.BLOCKS, 0.7F, 1.3F);
                FairyFx.particles(level, ParticleTypes.HAPPY_VILLAGER, q.getX() + 0.5, q.getY() + 0.6, q.getZ() + 0.5, 5, 0.2, 0.2, 0.2, 0);
                w.dartTo(Vec3.atCenterOf(q).add(0, 0.8, 0));
                return true;
            }
        }
        if (candles.isEmpty()) return false;
        BlockPos q = candles.get(level.random.nextInt(candles.size()));
        setCandle(level, q, shouldBeLit(level, q)); // 1.3.2: lit in the dark, put out in bright daylight
        w.dartTo(Vec3.atCenterOf(q).add(0, 0.8, 0));
        return true;
    }

    // ------------------------------------------------------------------ Cook

    /** Wheat the cook always leaves in the pantry for the animals. */
    public static final int KEEP_WHEAT = 8;
    /** Most portions she cooks in one go. */
    public static final int BATCH = 4;

    /** Is there something to cook on near home: a furnace, smoker or blast furnace, or a lit campfire? */
    @Nullable
    static BlockPos stove(ServerLevel level, BlockPos house, int r) {
        BlockPos[] at = {null};
        scan(level, house, r, 2,
                s -> s.getBlock() instanceof net.minecraft.world.level.block.AbstractFurnaceBlock || s.is(BlockTags.CAMPFIRES) && s.getValue(CampfireBlock.LIT),
                (q, s) -> { if (at[0] == null) at[0] = q.immutable(); });
        return at[0];
    }

    /** Cooks raw food from the pantry (up to {@link #BATCH}), or bakes bread, cookies or a pumpkin pie. @return portions made. */
    static int cook(ServerLevel level, BlockPos house, int r, Container c, WildFairyEntity w) {
        BlockPos stove = stove(level, house, r);
        if (stove == null) return 0;
        int made = pie(c); // 1.3.1 (self-test in ATM10): pie first, or a mod's recipe for smoked berries eats the pie berries
        for (int i = 0; i < c.getContainerSize() && made == 0; i++) {
            ItemStack raw = c.getItem(i);
            if (raw.isEmpty() || !raw.has(DataComponents.FOOD)) continue;
            ItemStack out = cooked(level, raw);
            if (out.isEmpty() || !out.has(DataComponents.FOOD)) continue;
            int n = Math.min(BATCH, raw.getCount());
            ItemStack all = out.copyWithCount(out.getCount() * n);
            if (!fits(c, all)) continue;
            raw.shrink(n);
            store(c, all);
            made = n;
        }
        if (made == 0) made = bake(c);
        if (made == 0) return 0;
        level.playSound(null, stove, SoundEvents.FURNACE_FIRE_CRACKLE, SoundSource.BLOCKS, 0.8F, 1.2F);
        FairyFx.particles(level, ParticleTypes.SMOKE, stove.getX() + 0.5, stove.getY() + 1.1, stove.getZ() + 0.5, 6, 0.2, 0.1, 0.2, 0.01);
        FairyFx.particles(level, ParticleTypes.HEART, stove.getX() + 0.5, stove.getY() + 1.4, stove.getZ() + 0.5, 1, 0.1, 0.1, 0.1, 0);
        w.dartTo(Vec3.atCenterOf(stove).add(0, 1.0, 0));
        return made;
    }

    private static ItemStack cooked(ServerLevel level, ItemStack raw) {
        var in = new SingleRecipeInput(raw.copyWithCount(1));
        var rm = level.getRecipeManager();
        var r = rm.getRecipeFor(RecipeType.SMOKING, in, level);
        if (r.isEmpty()) r = rm.getRecipeFor(RecipeType.SMELTING, in, level).map(h -> (net.minecraft.world.item.crafting.RecipeHolder) h);
        return r.map(h -> ((net.minecraft.world.item.crafting.Recipe<?>) h.value()).getResultItem(level.registryAccess()).copy()).orElse(ItemStack.EMPTY); // any recipe class, modded ones too
    }

    /** 1.3.0: Fairy Pie (sweet berries, sugar, egg, wheat), the fairies' favourite. @return 1 if she baked one. */
    private static int pie(Container c) {
        if (count(c, Items.SWEET_BERRIES) >= 1 && count(c, Items.SUGAR) >= 1 && count(c, Items.EGG) >= 1 && count(c, Items.WHEAT) - KEEP_WHEAT >= 1
                && fits(c, new ItemStack(cubicdreams.fairycompanion.FairyCompanion.FAIRY_PIE.get()))) {
            take(c, Items.SWEET_BERRIES, 1); take(c, Items.SUGAR, 1); take(c, Items.EGG, 1); take(c, Items.WHEAT, 1);
            store(c, new ItemStack(cubicdreams.fairycompanion.FairyCompanion.FAIRY_PIE.get()));
            return 1;
        }
        return 0;
    }

    /** Bread (3 wheat), cookies (2 wheat and cocoa beans: 8) or pumpkin pie (pumpkin, sugar, egg). Keeps some wheat. */
    private static int bake(Container c) {
        if (pie(c) > 0) return 1;
        if (count(c, Items.PUMPKIN) >= 1 && count(c, Items.SUGAR) >= 1 && count(c, Items.EGG) >= 1 && fits(c, new ItemStack(Items.PUMPKIN_PIE))) {
            take(c, Items.PUMPKIN, 1); take(c, Items.SUGAR, 1); take(c, Items.EGG, 1);
            store(c, new ItemStack(Items.PUMPKIN_PIE));
            return 1;
        }
        int wheat = count(c, Items.WHEAT) - KEEP_WHEAT;
        if (wheat >= 2 && count(c, Items.COCOA_BEANS) >= 1 && fits(c, new ItemStack(Items.COOKIE, 8))) {
            take(c, Items.WHEAT, 2); take(c, Items.COCOA_BEANS, 1);
            store(c, new ItemStack(Items.COOKIE, 8));
            return 8;
        }
        int loaves = Math.min(BATCH, wheat / 3);
        if (loaves > 0 && fits(c, new ItemStack(Items.BREAD, loaves))) {
            take(c, Items.WHEAT, loaves * 3);
            store(c, new ItemStack(Items.BREAD, loaves));
            return loaves;
        }
        return 0;
    }

    static int count(Container c, net.minecraft.world.item.Item it) {
        int n = 0;
        for (int i = 0; i < c.getContainerSize(); i++) if (c.getItem(i).is(it)) n += c.getItem(i).getCount();
        return n;
    }

    private static void take(Container c, net.minecraft.world.item.Item it, int n) {
        for (int i = 0; i < c.getContainerSize() && n > 0; i++) {
            ItemStack s = c.getItem(i);
            if (!s.is(it)) continue;
            int k = Math.min(n, s.getCount());
            s.shrink(k);
            n -= k;
        }
        c.setChanged();
    }

    static void store(Container c, ItemStack s) {
        for (int i = 0; i < c.getContainerSize() && !s.isEmpty(); i++) {
            ItemStack in = c.getItem(i);
            if (in.isEmpty()) { c.setItem(i, s.copy()); s.setCount(0); }
            else if (ItemStack.isSameItemSameComponents(in, s) && in.getCount() < in.getMaxStackSize()) {
                int n = Math.min(s.getCount(), in.getMaxStackSize() - in.getCount());
                in.grow(n);
                s.shrink(n);
            }
        }
        c.setChanged();
    }

    /** Whether all of {@code s} fits. */
    static boolean fits(Container c, ItemStack s) {
        int room = 0;
        for (int i = 0; i < c.getContainerSize() && room < s.getCount(); i++) {
            ItemStack in = c.getItem(i);
            if (in.isEmpty()) room += s.getMaxStackSize();
            else if (ItemStack.isSameItemSameComponents(in, s)) room += in.getMaxStackSize() - in.getCount();
        }
        return room >= s.getCount();
    }

    // ------------------------------------------------------------------ Guard

    /** How far past the chores' reach she keeps watch, and how high or low (the Combat warnings' 16-block limit). */
    public static final int GUARD_EXTRA = 8, GUARD_HEIGHT = 16;

    /** The nearest monster close to home, if any. */
    @Nullable
    static net.minecraft.world.entity.Mob intruder(ServerLevel level, BlockPos house, int r) {
        var box = new net.minecraft.world.phys.AABB(house).inflate(r + GUARD_EXTRA, GUARD_HEIGHT, r + GUARD_EXTRA);
        var c = Vec3.atCenterOf(house);
        return level.getEntitiesOfClass(net.minecraft.world.entity.Mob.class, box, m -> inside(house, m.blockPosition(), r + GUARD_EXTRA) && m.isAlive() && m instanceof net.minecraft.world.entity.monster.Enemy && !m.hasEffect(net.minecraft.world.effect.MobEffects.GLOWING))
                .stream().min(java.util.Comparator.comparingDouble(m -> m.distanceToSqr(c))).orElse(null);
    }

    /** She flies at it, makes it glow so you can see it, and shouts for you. @return the monster, or null. */
    @Nullable
    static net.minecraft.world.entity.Mob guard(ServerLevel level, BlockPos house, int r, WildFairyEntity w) {
        var m = intruder(level, house, r);
        if (m == null) return null;
        m.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.GLOWING, 20 * 20, 0, false, false));
        w.dartTo(m.position().add(0, m.getBbHeight() + 1.2, 0));
        FairyFx.particles(level, ParticleTypes.ANGRY_VILLAGER, m.getX(), m.getY() + m.getBbHeight() + 0.4, m.getZ(), 2, 0.2, 0.1, 0.2, 0);
        level.playSound(null, m.blockPosition(), net.minecraft.sounds.SoundEvents.BELL_BLOCK, SoundSource.NEUTRAL, 0.5F, 1.8F);
        return m;
    }

    // ------------------------------------------------------------------ Tinkerer

    /** A crafting table or an anvil near home to work at. */
    @Nullable
    static BlockPos bench(ServerLevel level, BlockPos house, int r) {
        BlockPos[] at = {null};
        scan(level, house, r, 2, s -> s.is(Blocks.CRAFTING_TABLE) || s.is(BlockTags.ANVIL) || s.is(Blocks.SMITHING_TABLE),
                (q, s) -> { if (at[0] == null) at[0] = q.immutable(); });
        return at[0];
    }

    /** How much she mends at a time: a fortieth of its durability (at least 1 point), so a worn-out tool takes about 20 minutes. */
    public static final int MEND_PARTS = 40;

    /** Mends a little of a worn tool or armour piece in the pantry, at a bench near home. */
    static boolean mend(ServerLevel level, BlockPos house, int r, Container c, WildFairyEntity w) {
        BlockPos bench = null;
        for (int i = 0; i < c.getContainerSize(); i++) {
            ItemStack s = c.getItem(i);
            if (!s.isDamageableItem() || !s.isDamaged()) continue;
            if (bench == null && (bench = bench(level, house, r)) == null) return false;
            s.setDamageValue(Math.max(0, s.getDamageValue() - Math.max(1, s.getMaxDamage() / MEND_PARTS)));
            c.setChanged();
            level.playSound(null, bench, SoundEvents.ANVIL_USE, SoundSource.BLOCKS, 0.25F, 1.9F);
            FairyFx.particles(level, ParticleTypes.WAX_ON, bench.getX() + 0.5, bench.getY() + 1.1, bench.getZ() + 0.5, 6, 0.25, 0.1, 0.25, 0.05);
            w.dartTo(Vec3.atCenterOf(bench).add(0, 1.0, 0));
            return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ 1.3.0 Brewer

    @Nullable
    static BlockPos brewery(ServerLevel level, BlockPos house, int r) {
        BlockPos[] at = {null};
        scan(level, house, r, 2, s -> s.is(Blocks.BREWING_STAND) || s.is(BlockTags.CAULDRONS),
                (q, s) -> { if (at[0] == null) at[0] = q.immutable(); });
        return at[0];
    }

    /** Brews a Fairy Tea at a brewing stand or cauldron from a small flower, sweet or glow berries and a glass bottle in the pantry. */
    static boolean brew(ServerLevel level, BlockPos house, int r, Container c, WildFairyEntity w) {
        int flower = -1;
        for (int i = 0; i < c.getContainerSize() && flower < 0; i++) if (c.getItem(i).is(ItemTags.SMALL_FLOWERS)) flower = i;
        boolean berries = count(c, Items.SWEET_BERRIES) > 0 || count(c, Items.GLOW_BERRIES) > 0;
        ItemStack tea = new ItemStack(cubicdreams.fairycompanion.FairyCompanion.FAIRY_TEA.get());
        if (flower < 0 || !berries || count(c, Items.GLASS_BOTTLE) < 1 || !fits(c, tea)) return false;
        BlockPos at = brewery(level, house, r);
        if (at == null) return false;
        c.getItem(flower).shrink(1);
        take(c, count(c, Items.SWEET_BERRIES) > 0 ? Items.SWEET_BERRIES : Items.GLOW_BERRIES, 1);
        take(c, Items.GLASS_BOTTLE, 1);
        store(c, tea);
        level.playSound(null, at, SoundEvents.BREWING_STAND_BREW, SoundSource.BLOCKS, 0.6F, 1.4F);
        FairyFx.particles(level, ParticleTypes.EFFECT, at.getX() + 0.5, at.getY() + 1.0, at.getZ() + 0.5, 8, 0.2, 0.2, 0.2, 0.02);
        w.dartTo(Vec3.atCenterOf(at).add(0, 1.0, 0));
        return true;
    }

    // ------------------------------------------------------------------ 1.3.0 Musician

    /** Puts a music disc from the pantry into an empty jukebox near home. @return the jukebox, or null. */
    @Nullable
    static BlockPos play(ServerLevel level, BlockPos house, int r, Container c, WildFairyEntity w) {
        int disc = -1;
        for (int i = 0; i < c.getContainerSize() && disc < 0; i++) if (c.getItem(i).has(DataComponents.JUKEBOX_PLAYABLE)) disc = i;
        if (disc < 0) return null;
        BlockPos[] at = {null};
        scan(level, house, r, 2, s -> s.is(Blocks.JUKEBOX),
                (q, s) -> { if (at[0] == null && level.getBlockEntity(q) instanceof net.minecraft.world.level.block.entity.JukeboxBlockEntity j && j.getTheItem().isEmpty()) at[0] = q.immutable(); });
        if (at[0] == null || !(level.getBlockEntity(at[0]) instanceof net.minecraft.world.level.block.entity.JukeboxBlockEntity j)) return null;
        j.setTheItem(c.getItem(disc).split(1));
        c.setChanged();
        FairyFx.particles(level, ParticleTypes.NOTE, at[0].getX() + 0.5, at[0].getY() + 1.2, at[0].getZ() + 0.5, 3, 0.3, 0.1, 0.3, 1);
        w.dartTo(Vec3.atCenterOf(at[0]).add(0, 1.0, 0));
        return at[0];
    }

    /** Her song is over: the disc goes back in the pantry. @return whether she's done with that jukebox (back, or you took it). */
    static boolean putBack(ServerLevel level, BlockPos at, Container c) {
        if (!level.isLoaded(at) || !(level.getBlockEntity(at) instanceof net.minecraft.world.level.block.entity.JukeboxBlockEntity j)) return true;
        if (j.getTheItem().isEmpty()) return true; // you took it
        if (j.getSongPlayer().isPlaying()) return false;
        ItemStack disc = j.getTheItem().copy();
        if (!fits(c, disc)) return false;
        j.setTheItem(ItemStack.EMPTY);
        store(c, disc);
        return true;
    }

    // ------------------------------------------------------------------ 1.3.0 Scholar

    @Nullable
    static BlockPos study(ServerLevel level, BlockPos house, int r) {
        BlockPos[] at = {null};
        scan(level, house, r, 3, s -> s.is(Blocks.LECTERN) || s.is(net.neoforged.neoforge.common.Tags.Blocks.BOOKSHELVES) || s.is(Blocks.CHISELED_BOOKSHELF),
                (q, s) -> { if (at[0] == null) at[0] = q.immutable(); });
        return at[0];
    }

    /**
     * Once a day: a note in the pantry with something she "heard": a different kind of land 200 to 600 blocks away (read
     * from the world generator's biome map, which loads nothing), or a fairy fact.
 */
    static boolean note(ServerLevel level, BlockPos house, int r, Container c, WildFairyEntity w, net.minecraft.network.chat.Component name) {
        BlockPos at = study(level, house, r);
        if (at == null) return false;
        ItemStack paper = new ItemStack(Items.PAPER);
        var home = level.getBiome(house).unwrapKey().orElse(null);
        var src = level.getChunkSource().getGenerator().getBiomeSource();
        var sampler = level.getChunkSource().randomState().sampler();
        net.minecraft.network.chat.Component line = null;
        for (int t = 0; t < 12 && line == null; t++) {
            double a = level.random.nextDouble() * Math.PI * 2, d = 200 + level.random.nextInt(400);
            int x = house.getX() + (int) (Math.cos(a) * d), z = house.getZ() + (int) (Math.sin(a) * d);
            var b = src.getNoiseBiome(x >> 2, house.getY() >> 2, z >> 2, sampler).unwrapKey().orElse(null);
            if (b == null || b.equals(home)) continue;
            String dir = compass(x - house.getX(), z - house.getZ());
            line = net.minecraft.network.chat.Component.translatable("note.cubicdreams_fairy_companion.scholar_biome", name,
                    net.minecraft.network.chat.Component.translatable("biome." + b.location().getNamespace() + "." + b.location().getPath()),
                    (int) (Math.round(d / 50.0) * 50), net.minecraft.network.chat.Component.translatable("note.cubicdreams_fairy_companion.dir." + dir));
        }
        if (line == null) line = cubicdreams.fairycompanion.entity.FairyVoice.msg("note.cubicdreams_fairy_companion.scholar_fact", name);
        var style = net.minecraft.network.chat.Style.EMPTY.withItalic(false).withColor(net.minecraft.ChatFormatting.GRAY);
        paper.set(DataComponents.ITEM_NAME, net.minecraft.network.chat.Component.translatable("item.cubicdreams_fairy_companion.scholar_note"));
        paper.set(DataComponents.LORE, new net.minecraft.world.item.component.ItemLore(List.of(line.copy().withStyle(style),
                net.minecraft.network.chat.Component.translatable("note.cubicdreams_fairy_companion.scholar_sign", name).withStyle(style.withColor(net.minecraft.ChatFormatting.LIGHT_PURPLE)))));
        if (!fits(c, paper)) return false;
        store(c, paper);
        level.playSound(null, at, SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, 0.7F, 1.3F);
        FairyFx.particles(level, ParticleTypes.ENCHANT, at.getX() + 0.5, at.getY() + 1.2, at.getZ() + 0.5, 10, 0.3, 0.2, 0.3, 0.5);
        w.dartTo(Vec3.atCenterOf(at).add(0, 1.0, 0));
        return true;
    }

    /** North, north-east... from an offset (north is -z). */
    public static String compass(int dx, int dz) {
        String[] k = {"east", "south_east", "south", "south_west", "west", "north_west", "north", "north_east"};
        double a = Math.atan2(dz, dx);
        int i = (int) Math.round(a / (Math.PI / 4));
        return k[(i + 8) % 8];
    }

    // ------------------------------------------------------------------ 1.3.0 home moments

    /** Lights up to {@code max} unlit candles near home (dusk). @return how many. */
    // ------------------------------------------------------------------ 1.3.2 candles ()

    /** A candle or candle cake that can be lit (not under water). */
    static boolean isCandle(net.minecraft.world.level.block.state.BlockState s) {
        return (s.is(BlockTags.CANDLES) || s.is(BlockTags.CANDLE_CAKES)) && s.hasProperty(AbstractCandleBlock.LIT)
                && !(s.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED) && s.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED));
    }

    /** Bright: daytime and open to the sky (full sky light), or (1.3.3) a lamp
     *  nearby, at any time. Everywhere else, and at night, a candle should burn. */
    public static boolean shouldBeLit(ServerLevel level, BlockPos q) {
        return !(level.isDay() && level.getBrightness(net.minecraft.world.level.LightLayer.SKY, q) >= 15) && !lampNear(level, q);
    }

    /** 1.3.3: how far a lamp lights up a candle's spot. */
    public static final int LAMP_REACH = 4, LAMP_LIGHT = 10;

    /** 1.3.3: a bright light that isn't a candle (torch, lantern, lamp, glowstone, a modded light...) within {@link #LAMP_REACH} blocks. */
    static boolean lampNear(ServerLevel level, BlockPos q) { return lampAt(level, q) != null; }

    /** The first such light found, for tests and debugging; null if none. */
    @Nullable public static String lampAt(ServerLevel level, BlockPos q) {
        for (BlockPos b : BlockPos.betweenClosed(q.offset(-LAMP_REACH, -LAMP_REACH, -LAMP_REACH), q.offset(LAMP_REACH, LAMP_REACH, LAMP_REACH))) {
            if (!level.isLoaded(b)) continue;
            var st = level.getBlockState(b);
            // not the invisible light blocks a fairy carries with her
            if (!st.isAir() && !st.is(Blocks.LIGHT) && st.getLightEmission(level, b) >= LAMP_LIGHT && !isCandle(st)) return st + " at " + b.subtract(q).toShortString();
        }
        return null;
    }

    static void setCandle(ServerLevel level, BlockPos q, boolean lit) {
        level.setBlock(q, level.getBlockState(q).setValue(AbstractCandleBlock.LIT, lit), 11);
        if (lit) FairyFx.particles(level, ParticleTypes.SMALL_FLAME, q.getX() + 0.5, q.getY() + 0.6, q.getZ() + 0.5, 2, 0.1, 0.1, 0.1, 0.01);
        else FairyFx.particles(level, ParticleTypes.SMOKE, q.getX() + 0.5, q.getY() + 0.6, q.getZ() + 0.5, 2, 0.05, 0.05, 0.05, 0.01);
        level.playSound(null, q, lit ? SoundEvents.FLINTANDSTEEL_USE : SoundEvents.CANDLE_EXTINGUISH, SoundSource.BLOCKS, 0.4F, 1.7F);
    }

    /** Dusk lights (not where a lamp shines), dawn puts out: up to max candles near home that aren't as they should be (lit = which way). @return how many. */
    static int tendCandles(ServerLevel level, BlockPos house, int r, int max, boolean lit) {
        List<BlockPos> candles = new ArrayList<>();
        scan(level, house, r, 3, FairyHomeLife::isCandle,
                (q, s) -> { if (candles.size() < max && s.getValue(AbstractCandleBlock.LIT) != lit && (lit ? !lampNear(level, q) : !shouldBeLit(level, q))) candles.add(q.immutable()); });
        for (BlockPos q : candles) setCandle(level, q, lit);
        return candles.size();
    }

    static int lightCandles(ServerLevel level, BlockPos house, int r, int max) { return tendCandles(level, house, r, max, true); }

    public static final String BED_FLOWER = "cubicdreams_fairy_companion_bed_flower";
    private static final net.minecraft.world.item.Item[] BED_FLOWERS = {Items.POPPY, Items.DANDELION, Items.CORNFLOWER, Items.ALLIUM, Items.AZURE_BLUET, Items.OXEYE_DAISY, Items.LILY_OF_THE_VALLEY, Items.PINK_TULIP};

    /** Leaves a flower on your bed (one at a time; yesterday's is taken away if you left it). @return whether she did. */
    static boolean bedFlower(ServerLevel level, BlockPos bed, WildFairyEntity w) {
        if (!level.isLoaded(bed) || !level.getBlockState(bed).is(BlockTags.BEDS)) return false;
        for (var old : level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(bed).inflate(3), e -> e.getTags().contains(BED_FLOWER))) old.discard();
        ItemStack f = new ItemStack(BED_FLOWERS[level.random.nextInt(BED_FLOWERS.length)]);
        var e = new net.minecraft.world.entity.item.ItemEntity(level, bed.getX() + 0.5, bed.getY() + 0.7, bed.getZ() + 0.5, f, 0, 0, 0);
        e.setUnlimitedLifetime();
        e.addTag(BED_FLOWER);
        level.addFreshEntity(e);
        FairyFx.particles(level, ParticleTypes.HEART, bed.getX() + 0.5, bed.getY() + 1.0, bed.getZ() + 0.5, 2, 0.2, 0.1, 0.2, 0);
        w.dartTo(Vec3.atCenterOf(bed).add(0, 1.0, 0));
        return true;
    }

    /** Full moon (phase 0) and night. */
    public static boolean fullMoonNight(ServerLevel level) {
        long t = level.getDayTime() % 24000L;
        return level.getMoonPhase() == 0 && t >= 13000 && t <= 23000 && level.dimensionType().hasSkyLight() && !level.dimensionType().hasFixedTime();
    }

    // ------------------------------------------------------------------ Busywork

    /** A block she likes to fuss over near home, and the sparkle it gets. */
    @Nullable
    static ParticleOptions station(BlockState s) {
        if (s.is(Blocks.LECTERN) || s.is(Blocks.ENCHANTING_TABLE) || s.is(net.neoforged.neoforge.common.Tags.Blocks.BOOKSHELVES) || s.is(Blocks.CHISELED_BOOKSHELF)) return ParticleTypes.ENCHANT;
        if (s.is(Blocks.COMPOSTER)) return ParticleTypes.COMPOSTER;
        if (s.is(BlockTags.CAULDRONS) || s.is(Blocks.BREWING_STAND)) return ParticleTypes.BUBBLE_POP;
        if (s.is(Blocks.NOTE_BLOCK) || s.is(Blocks.JUKEBOX)) return ParticleTypes.NOTE;
        if (s.is(BlockTags.FLOWER_POTS) || s.is(BlockTags.FLOWERS)) return ParticleTypes.HAPPY_VILLAGER;
        if (s.is(Blocks.CRAFTING_TABLE) || s.is(Blocks.LOOM) || s.is(Blocks.CARTOGRAPHY_TABLE) || s.is(Blocks.FLETCHING_TABLE) || s.is(Blocks.SMITHING_TABLE)) return ParticleTypes.WAX_ON;
        if (s.is(BlockTags.BEDS) || s.is(BlockTags.WOOL_CARPETS)) return ParticleTypes.CHERRY_LEAVES;
        if (s.is(Blocks.BELL) || s.is(BlockTags.CANDLES) || s.is(Blocks.LANTERN)) return ParticleTypes.END_ROD;
        return null;
    }

    /** Stations near the house (at most 32), looked up every 30 s. */
    static List<BlockPos> stations(ServerLevel level, BlockPos house, int r) {
        List<BlockPos> l = new ArrayList<>();
        scan(level, house, r, 3, s -> station(s) != null, (q, s) -> { if (l.size() < 32) l.add(q.immutable()); });
        return l;
    }

    /** She flies over to one of them and fusses: sparkles, a page turned, a note hummed. */
    static void fuss(ServerLevel level, BlockPos at, WildFairyEntity w) {
        BlockState s = level.getBlockState(at);
        ParticleOptions fx = station(s);
        if (fx == null) return;
        w.dartTo(Vec3.atCenterOf(at).add(0, 0.9, 0));
        FairyFx.particles(level, fx, at.getX() + 0.5, at.getY() + 1.1, at.getZ() + 0.5, 4, 0.25, 0.15, 0.25, fx == ParticleTypes.NOTE ? 1 : 0.02);
        if (s.is(Blocks.LECTERN) || s.is(net.neoforged.neoforge.common.Tags.Blocks.BOOKSHELVES)) level.playSound(null, at, SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, 0.5F, 1.4F);
        else if (s.is(Blocks.NOTE_BLOCK)) level.playSound(null, at, SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.BLOCKS, 0.4F, 0.8F + level.random.nextFloat() * 0.8F);
        else if (s.is(Blocks.COMPOSTER)) level.playSound(null, at, SoundEvents.COMPOSTER_FILL, SoundSource.BLOCKS, 0.4F, 1.5F);
        else if (s.is(BlockTags.BEDS)) { // 1.3.0: she plumps the pillow
            level.playSound(null, at, SoundEvents.WOOL_PLACE, SoundSource.BLOCKS, 0.5F, 1.4F);
            FairyFx.particles(level, ParticleTypes.POOF, at.getX() + 0.5, at.getY() + 0.7, at.getZ() + 0.5, 3, 0.2, 0.05, 0.2, 0.01);
        }
    }

    /** For the tests. */
    public static boolean isStation(BlockState s) { return station(s) != null; }
}
