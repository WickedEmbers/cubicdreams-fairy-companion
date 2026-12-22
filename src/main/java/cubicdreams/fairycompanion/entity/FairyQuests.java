package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.Config;
import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.FairyProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 1.2.0: little quests from your own fairy while she's out with you and happy.
 * <ul>
 *   <li><b>bottle</b>: "some jerk stuffed my friend into a bottle". A corked bottle lies 16 to 32 blocks away, wobbling,
 *   with a trail to it. Sneak next to it to pull the cork: the wild fairy pops out, thanks you with a gift, and stays
 *   around to be befriended if you like.</li>
 *   <li><b>nemesis</b>: one of her nemesis kind ran off with her favourite thing. It is always her nemesis and always her
 *   favourite thing. It turns up 24 to 48 blocks away holding it, glowing, with a trail. The thing is held by the
 *   quest, not by the monster: however the monster goes (killed, burnt, despawned), the thing drops where it was last seen
 *   and she cheers you on. Pick it up and she has it back: a big happiness boost and a skill point.</li>
 *   <li><b>fetch</b> (1.3.0): "fetch me three things". Three easy things that can be found right here (she looks around
 *   first: flowers, seeds from grass, berries, sticks from leaves, sand, flint from gravel and so on). A trail leads to the
 *   nearest place for the next one. Bring her a new one of each (more than you had when she asked): she takes one of each
 *   and gives you a Fairy Treat. 15 minutes.</li>
 * </ul>
 * Safeguards: one quest at a time, none in combat, none on Peaceful (nemesis), and the monster only appears where it can
 * stay (at night, or out of the sky's light) so it doesn't burn up at once. If no spot is found, she asks again later.
 * Anything a quest put in the world is tagged and taken away when the quest ends, the player logs out, or (orphans after
 * a restart) when it's loaded again.
 */
public final class FairyQuests {
    private FairyQuests() {}

    public static final String TAG = "cubicdreams_fairy_companion_quest";
    /** Time to complete the original quests. AdventureClock controls the next offer. */
    public static int TICKS = 12000;
    public static final int JOY = 30, SULK = 5;
    /** How far away the bottle and the thief turn up (tests have a small arena). */
    public static int BOTTLE_MIN = 16, BOTTLE_MAX = 32, NEMESIS_MIN = 24, NEMESIS_MAX = 48;
    /** Happiness she needs to ask. */
    public static final int MIN_HAPPINESS = 50;

    public static final class Quest {
        public final String kind;
        public final UUID fairy;
        public UUID target;
        public final ItemStack item;
        public Vec3 lastPos;
        public long until; // not final: tests let the time run out
        public boolean dropped;
        long nextRemind;
        /** 1.3.2 (): chat reminders so far. */
        int reminders;
        /** 1.3.0 fetch: the three things, the fewest of each you've had since she asked, and which she has seen. */
        public java.util.List<net.minecraft.world.item.Item> wants = java.util.List.of();
        int[] fewest = new int[0];
        public boolean[] got = new boolean[0];
        @Nullable BlockPos trailAt;
        /** Stress-test fix (1.3.1): the world the quest is in. Go to another one and it ends quietly, and is cleaned up there. */
        public net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dim = net.minecraft.world.level.Level.OVERWORLD;
        Quest(String kind, UUID fairy, UUID target, ItemStack item, Vec3 at, long until) {
            this.kind = kind; this.fairy = fairy; this.target = target; this.item = item; this.lastPos = at; this.until = until;
        }
    }

    /** 1.3.2: at most this many chat reminders, at a third and two thirds of the time; then only the final message. */
    public static final int MAX_REMINDERS = 2;

    /** 1.3.2: true (and counted) when the next chat reminder is due. */
    public static boolean remindDue(Quest q, long now, long total) {
        if (q.reminders >= MAX_REMINDERS || now >= q.until) return false;
        if (now < q.until - total + total * (q.reminders + 1) / (MAX_REMINDERS + 1)) return false;
        q.reminders++;
        return true;
    }

    private static final Map<UUID, Quest> QUESTS = new HashMap<>();
    /** 1.3.1: profile timer; while it runs, the fairy whose quest you finished gets happier every minute. */
    public static final String GLOW = "questglow";
    public static final int GLOW_JOY = 2, GLOW_MINUTES = 5;

    /** 1.3.1: true once the shared pause after the last quest or event is over. */
    public static boolean gapOver(ServerPlayer p) {
        Long last = AdventureClock.last(p);
        return last == null || p.server.overworld().getGameTime() - last >= Config.ADVENTURE_GAP_MINUTES.get() * 1200L;
    }

    /** 1.3.1: a quest or an event just ended. */
    public static void markEnded(ServerPlayer p) { AdventureClock.ended(p); }

    @Nullable public static Quest of(ServerPlayer p) { return QUESTS.get(p.getUUID()); }

    /** Once a second per player. */
    public static void tickSecond(ServerPlayer p) {
        Quest q = QUESTS.get(p.getUUID());
        ServerLevel level = p.serverLevel();
        long now = level.getGameTime();
        if (q != null) {
            if (q.dim != level.dimension()) { end(p, false); return; } // you left for another world: no thief dropping things in the Nether
            tick(p, q, level, now);
        }
    }

    // ------------------------------------------------------------------ the bottled friend

    /** Puts a corked bottle with a wild fairy in it somewhere near. Public for the tests. */
    public static boolean startBottle(ServerPlayer p, FairyEntity f) {
        ServerLevel level = p.serverLevel();
        BlockPos at = spot(level, p.blockPosition(), BOTTLE_MIN, BOTTLE_MAX, EntityType.ITEM, false);
        if (at == null) return false;
        ItemStack jar = new ItemStack(FairyCompanion.FAIRY_JAR.get());
        int color = WildFairyEntity.PALETTE[level.random.nextInt(WildFairyEntity.PALETTE.length)];
        cubicdreams.fairycompanion.item.FairyJarItem.setColor(jar, color);
        jar.set(DataComponents.CUSTOM_DATA, jar.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).update(t -> t.putBoolean(TAG, true)));
        ItemEntity e = new ItemEntity(level, at.getX() + 0.5, at.getY() + 0.1, at.getZ() + 0.5, jar, 0, 0, 0);
        e.setNeverPickUp();
        e.setUnlimitedLifetime();
        e.addTag(TAG);
        e.setGlowingTag(true);
        if (!level.addFreshEntity(e)) return false;
        Quest q = new Quest("bottle", f.getProfileId(), e.getUUID(), ItemStack.EMPTY, e.position(), level.getGameTime() + TICKS);
        q.dim = level.dimension();
        QUESTS.put(p.getUUID(), q);
        FairyTrails.toEntity(p, e, color, TICKS);
        p.displayClientMessage(FairyVoice.msg(f, "message.cubicdreams_fairy_companion.quest_bottle_ask", f.getDisplayName(), FairyTrails.where(p, e.position())), false);
        cue(level, f);
        return true;
    }

    // ------------------------------------------------------------------ her nemesis has her favourite thing

    /** Her nemesis turns up holding her favourite thing. Public for the tests. */
    public static boolean startNemesis(ServerPlayer p, FairyEntity f) {
        ServerLevel level = p.serverLevel();
        if (level.getDifficulty() == Difficulty.PEACEFUL) return false;
        FairyProfile q = p.getData(FairyCompanion.FAIRY_DATA).profile(f.getProfileId());
        if (q == null) return false;
        EntityType<?> type = FairyArch.enemy(q);
        String fav = FairyFavourite.of(p, q);
        ResourceLocation rl = ResourceLocation.tryParse(fav);
        if (type == null || rl == null || !BuiltInRegistries.ITEM.containsKey(rl) || !FairyArch.allowed(type)) return false;
        BlockPos at = spot(level, p.blockPosition(), NEMESIS_MIN, NEMESIS_MAX, type, true);
        if (at == null) return false;
        if (!(type.create(level) instanceof Mob m)) return false;
        ItemStack thing = new ItemStack(BuiltInRegistries.ITEM.get(rl));
        m.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, level.random.nextFloat() * 360, 0);
        m.finalizeSpawn(level, level.getCurrentDifficultyAt(at), MobSpawnType.EVENT, null);
        m.setItemSlot(EquipmentSlot.MAINHAND, thing.copy());
        m.setDropChance(EquipmentSlot.MAINHAND, 0);
        m.setCanPickUpLoot(false); // it keeps holding her thing
        m.setPersistenceRequired(); // safeguard 2: the normal despawn doesn't take it
        m.addTag(TAG);
        m.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.GLOWING, TICKS, 0, false, false));
        m.setCustomName(Component.translatable("entity.cubicdreams_fairy_companion.thief", m.getType().getDescription()));
        if (!level.addFreshEntity(m)) return false;
        holdHerThing(m, thing);
        Quest qq = new Quest("nemesis", f.getProfileId(), m.getUUID(), thing, m.position(), level.getGameTime() + TICKS);
        qq.nextRemind = level.getGameTime() + 2400;
        qq.dim = level.dimension();
        QUESTS.put(p.getUUID(), qq);
        FairyTrails.toEntity(p, m, q.color(), TICKS);
        p.displayClientMessage(FairyVoice.msg(f, "message.cubicdreams_fairy_companion.quest_nemesis_ask", f.getDisplayName(), m.getType().getDescription(), thing.getHoverName(), FairyTrails.where(p, m.position())), false);
        cue(level, f);
        return true;
    }

    /**
     * 2.0.2: puts her thing back in the thief's hand if something swapped it. Other mods re-equip monsters every time they join
     * the world, also when a chunk loads again: Born in Chaos does it to zombies around New Year.
 */
    static void holdHerThing(Mob thief, ItemStack thing) {
        if (ItemStack.isSameItem(thief.getMainHandItem(), thing)) return;
        thief.setItemSlot(EquipmentSlot.MAINHAND, thing.copy());
        thief.setDropChance(EquipmentSlot.MAINHAND, 0);
    }

    // ------------------------------------------------------------------ 1.3.0: fetch me three things

    /** Ticks for the fetch quest (15 minutes), and how far she looks for the things (tests change these). */
    public static int FETCH_TICKS = 18000, FETCH_RANGE = 24;

    /** What she may ask for, and the blocks it comes from. Only easy things, all found on the surface. */
    record Find(net.minecraft.world.item.Item item, java.util.function.Predicate<net.minecraft.world.level.block.state.BlockState> from) {}
    static final java.util.List<Find> FINDS = java.util.List.of(
            new Find(net.minecraft.world.item.Items.WHEAT_SEEDS, b -> b.is(net.minecraft.world.level.block.Blocks.SHORT_GRASS) || b.is(net.minecraft.world.level.block.Blocks.TALL_GRASS)),
            new Find(net.minecraft.world.item.Items.STICK, b -> b.is(net.minecraft.tags.BlockTags.LEAVES)),
            new Find(net.minecraft.world.item.Items.SWEET_BERRIES, b -> b.is(net.minecraft.world.level.block.Blocks.SWEET_BERRY_BUSH)),
            new Find(net.minecraft.world.item.Items.SUGAR_CANE, b -> b.is(net.minecraft.world.level.block.Blocks.SUGAR_CANE)),
            new Find(net.minecraft.world.item.Items.SAND, b -> b.is(net.minecraft.world.level.block.Blocks.SAND)),
            new Find(net.minecraft.world.item.Items.FLINT, b -> b.is(net.minecraft.world.level.block.Blocks.GRAVEL)),
            new Find(net.minecraft.world.item.Items.CLAY_BALL, b -> b.is(net.minecraft.world.level.block.Blocks.CLAY)),
            new Find(net.minecraft.world.item.Items.DANDELION, b -> b.is(net.minecraft.world.level.block.Blocks.DANDELION)),
            new Find(net.minecraft.world.item.Items.POPPY, b -> b.is(net.minecraft.world.level.block.Blocks.POPPY)),
            new Find(net.minecraft.world.item.Items.CORNFLOWER, b -> b.is(net.minecraft.world.level.block.Blocks.CORNFLOWER)),
            new Find(net.minecraft.world.item.Items.OXEYE_DAISY, b -> b.is(net.minecraft.world.level.block.Blocks.OXEYE_DAISY)),
            new Find(net.minecraft.world.item.Items.BROWN_MUSHROOM, b -> b.is(net.minecraft.world.level.block.Blocks.BROWN_MUSHROOM)),
            new Find(net.minecraft.world.item.Items.RED_MUSHROOM, b -> b.is(net.minecraft.world.level.block.Blocks.RED_MUSHROOM)),
            new Find(net.minecraft.world.item.Items.PUMPKIN, b -> b.is(net.minecraft.world.level.block.Blocks.PUMPKIN)),
            new Find(net.minecraft.world.item.Items.MELON_SLICE, b -> b.is(net.minecraft.world.level.block.Blocks.MELON)),
            new Find(net.minecraft.world.item.Items.LILY_PAD, b -> b.is(net.minecraft.world.level.block.Blocks.LILY_PAD)),
            new Find(net.minecraft.world.item.Items.CACTUS, b -> b.is(net.minecraft.world.level.block.Blocks.CACTUS)),
            new Find(net.minecraft.world.item.Items.GLOW_BERRIES, b -> b.is(net.minecraft.world.level.block.Blocks.CAVE_VINES) || b.is(net.minecraft.world.level.block.Blocks.CAVE_VINES_PLANT)),
            new Find(net.minecraft.world.item.Items.COBBLESTONE, b -> b.is(net.minecraft.world.level.block.Blocks.STONE)));

    /** The nearest block (within the fetch range, 8 up or down) that gives this thing, or null. */
    @Nullable
    static BlockPos nearest(ServerLevel level, BlockPos from, Find f) {
        BlockPos best = null;
        double bd = Double.MAX_VALUE;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int dx = -FETCH_RANGE; dx <= FETCH_RANGE; dx++) for (int dz = -FETCH_RANGE; dz <= FETCH_RANGE; dz++) for (int dy = -8; dy <= 8; dy++) {
            m.set(from.getX() + dx, from.getY() + dy, from.getZ() + dz);
            if (!level.isLoaded(m) || !f.from().test(level.getBlockState(m))) continue;
            double d = m.distSqr(from);
            if (d < bd) { bd = d; best = m.immutable(); }
        }
        return best;
    }

    private static int count(ServerPlayer p, net.minecraft.world.item.Item it) {
        var inv = p.getInventory();
        int n = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) if (inv.getItem(i).is(it)) n += inv.getItem(i).getCount();
        return n;
    }

    /** What she could ask for around here: one sweep of the loaded blocks within the fetch range, 8 up or down. */
    private static java.util.List<Find> around(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        java.util.List<Find> found = new java.util.ArrayList<>();
        BlockPos from = p.blockPosition();
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        java.util.Set<Find> seen = new java.util.HashSet<>();
        for (int dx = -FETCH_RANGE; dx <= FETCH_RANGE && seen.size() < FINDS.size(); dx++) for (int dz = -FETCH_RANGE; dz <= FETCH_RANGE; dz++) for (int dy = -8; dy <= 8; dy++) {
            m.set(from.getX() + dx, from.getY() + dy, from.getZ() + dz);
            if (!level.isLoaded(m)) continue;
            var st = level.getBlockState(m);
            if (st.isAir()) continue;
            for (Find fi : FINDS) if (!seen.contains(fi) && fi.from().test(st)) { seen.add(fi); found.add(fi); }
        }
        return found;
    }

    /** 2.0.2: whether she can ask for three things here, so an invitation is only made when it can be kept. */
    static boolean canFetch(ServerPlayer p) { return around(p).size() >= 3; }

    /** Asks for three things found around here. Public for the tests. */
    public static boolean startFetch(ServerPlayer p, FairyEntity f) {
        ServerLevel level = p.serverLevel();
        java.util.List<Find> found = around(p);
        if (found.size() < 3) return false;
        java.util.Collections.shuffle(found, new java.util.Random(level.random.nextLong()));
        java.util.List<net.minecraft.world.item.Item> wants = new java.util.ArrayList<>();
        for (int i = 0; i < 3; i++) wants.add(found.get(i).item());
        Quest q = new Quest("fetch", f.getProfileId(), null, ItemStack.EMPTY, p.position(), level.getGameTime() + FETCH_TICKS);
        q.wants = java.util.List.copyOf(wants);
        q.fewest = new int[3];
        q.got = new boolean[3];
        for (int i = 0; i < 3; i++) q.fewest[i] = count(p, wants.get(i));
        q.nextRemind = level.getGameTime() + 2400;
        q.dim = level.dimension();
        QUESTS.put(p.getUUID(), q);
        trailNext(p, q, level);
        p.displayClientMessage(FairyVoice.msg(f, "message.cubicdreams_fairy_companion.quest_fetch_ask", f.getDisplayName(),
                new ItemStack(wants.get(0)).getHoverName(), new ItemStack(wants.get(1)).getHoverName(), new ItemStack(wants.get(2)).getHoverName()), false);
        cue(level, f);
        return true;
    }

    /** The trail goes to the nearest place for the first thing you don't have yet. */
    private static void trailNext(ServerPlayer p, Quest q, ServerLevel level) {
        if (q.trailAt != null) { FairyTrails.stop(p, q.trailAt); q.trailAt = null; }
        for (int i = 0; i < q.wants.size(); i++) {
            if (q.got[i]) continue;
            net.minecraft.world.item.Item it = q.wants.get(i);
            for (Find fi : FINDS) if (fi.item() == it) { q.trailAt = nearest(level, p.blockPosition(), fi); break; }
            if (q.trailAt != null) {
                FairyProfile pr = p.getData(FairyCompanion.FAIRY_DATA).profile(q.fairy);
                FairyTrails.toBlock(p, q.trailAt, pr == null ? 0xFFE38A : pr.color(), (int) Math.max(200, q.until - level.getGameTime()));
            }
            return;
        }
    }

    private static Component missing(Quest q) {
        net.minecraft.network.chat.MutableComponent c = Component.empty();
        boolean first = true;
        for (int i = 0; i < q.wants.size(); i++) {
            if (q.got[i]) continue;
            if (!first) c.append(Component.translatable("report.cubicdreams_fairy_companion.and"));
            c.append(new ItemStack(q.wants.get(i)).getHoverName());
            first = false;
        }
        return c;
    }

    private static void tickFetch(ServerPlayer p, Quest q, ServerLevel level, long now, @Nullable FairyEntity f, Component name) {
        boolean changed = false;
        for (int i = 0; i < q.wants.size(); i++) {
            int n = count(p, q.wants.get(i));
            if (n < q.fewest[i]) q.fewest[i] = n; // used some up: what counts is a new one
            if (!q.got[i] && n > q.fewest[i]) {
                q.got[i] = true;
                changed = true;
                int left = 0;
                for (boolean g : q.got) if (!g) left++;
                if (left > 0) p.displayClientMessage(FairyVoice.msg(f, "message.cubicdreams_fairy_companion.quest_fetch_got", name, new ItemStack(q.wants.get(i)).getHoverName(), missing(q)), false);
            }
        }
        boolean all = true;
        for (boolean g : q.got) all &= g;
        if (all) {
            for (int i = 0; i < q.wants.size(); i++) { // she takes one of each
                var inv = p.getInventory();
                for (int s = 0; s < inv.getContainerSize(); s++) if (inv.getItem(s).is(q.wants.get(i))) { inv.getItem(s).shrink(1); break; }
            }
            ItemStack gift = new ItemStack(FairyCompanion.FAIRY_TREAT.get());
            if (!p.getInventory().add(gift)) p.drop(gift, false);
            p.displayClientMessage(FairyVoice.msg(f, "message.cubicdreams_fairy_companion.quest_fetch_done", name), false);
            FairyManager.updateFairy(p, q.fairy, x -> x.withHappiness(Math.min(100, x.happiness() + JOY / 2)));
            FairyXp.earn(p, q.fairy, FairyXp.Source.JOB, 25);
            if (f != null) FairyFx.particles(level, ParticleTypes.HEART, f.getX(), f.getY() + 0.4, f.getZ(), 5, 0.3, 0.3, 0.3, 0);
            level.playSound(null, p.blockPosition(), FairyCompanion.SOUND_HAPPY.get(), SoundSource.NEUTRAL, 1.0F, 1.3F);
            end(p, true);
            return;
        }
        if (changed) trailNext(p, q, level);
        else if (q.trailAt != null && p.blockPosition().distSqr(q.trailAt) < 9) { FairyTrails.stop(p, q.trailAt); q.trailAt = null; } // you're there
        if (remindDue(q, now, FETCH_TICKS)) {
            p.displayClientMessage(FairyVoice.msg(f, "message.cubicdreams_fairy_companion.quest_fetch_remind", name, missing(q)), false);
            if (q.trailAt == null) trailNext(p, q, level);
        }
        if (now > q.until) {
            p.displayClientMessage(FairyVoice.msg(f, "message.cubicdreams_fairy_companion.quest_fetch_late", name), false);
            end(p, false);
        }
    }

    // ------------------------------------------------------------------ every second while one is on

    private static void tick(ServerPlayer p, Quest q, ServerLevel level, long now) {
        FairyEntity f = speaker(p, q);
        Component name = f != null ? f.getDisplayName() : Component.translatable("entity.cubicdreams_fairy_companion.fairy");
        if (q.kind.equals("fetch")) { tickFetch(p, q, level, now, f, name); return; }
        if (q.kind.equals("bottle")) {
            if (!(level.getEntity(q.target) instanceof ItemEntity e) || !e.isAlive()) { end(p, false); return; }
            if (now % 3 == 0) { // it wobbles
                e.setDeltaMovement((level.random.nextDouble() - 0.5) * 0.1, 0.18, (level.random.nextDouble() - 0.5) * 0.1);
                level.playSound(null, e.blockPosition(), SoundEvents.BOTTLE_FILL, SoundSource.NEUTRAL, 0.3F, 1.8F + level.random.nextFloat() * 0.2F);
            }
            FairyFx.particles(level, ParticleTypes.END_ROD, e.getX(), e.getY() + 0.4, e.getZ(), 1, 0.1, 0.1, 0.1, 0.01);
            double d2 = p.distanceToSqr(e);
            if (d2 < 2.2 * 2.2 && p.isShiftKeyDown()) { uncork(p, q, e, f); return; }
            if (d2 < 6 * 6 && q.nextRemind < now) {
                q.nextRemind = now + 600;
                p.displayClientMessage(FairyVoice.msg(f, "message.cubicdreams_fairy_companion.quest_bottle_near", name), true);
            }
        } else {
            if (!q.dropped) {
                Entity m = level.getEntity(q.target);
                if (m instanceof Mob mob && mob.isAlive()) { q.lastPos = mob.position(); holdHerThing(mob, q.item); }
                else if (level.isLoaded(BlockPos.containing(q.lastPos))) { drop(p, q, level, f, name); return; } // safeguard 3
            } else if (taken(p, q)) { finish(p, q, f, name); return; }
            if (remindDue(q, now, TICKS)) {
                p.displayClientMessage(FairyVoice.msg(f, q.dropped ? "message.cubicdreams_fairy_companion.quest_nemesis_pick" : "message.cubicdreams_fairy_companion.quest_nemesis_remind",
                            name, q.item.getHoverName(), FairyTrails.where(p, q.lastPos)), false);
            }
        }
        if (now > q.until) {
            p.displayClientMessage(FairyVoice.msg(f, q.kind.equals("bottle") ? "message.cubicdreams_fairy_companion.quest_bottle_late" : "message.cubicdreams_fairy_companion.quest_nemesis_gone", name, q.item.getHoverName()), false);
            sulk(p, q);
            end(p, false);
        }
    }

    private static void uncork(ServerPlayer p, Quest q, ItemEntity e, @Nullable FairyEntity f) {
        ServerLevel level = p.serverLevel();
        int color = cubicdreams.fairycompanion.item.FairyJarItem.getColor(e.getItem());
        Vec3 at = e.position();
        e.discard();
        level.playSound(null, BlockPos.containing(at), SoundEvents.BOTTLE_EMPTY, SoundSource.NEUTRAL, 1.0F, 1.4F);
        level.playSound(null, BlockPos.containing(at), FairyCompanion.SOUND_HAPPY.get(), SoundSource.NEUTRAL, 0.9F, 1.5F);
        FairyFx.particles(level, ParticleTypes.POOF, at.x, at.y + 0.3, at.z, 6, 0.2, 0.2, 0.2, 0.02);
        FairyFx.particles(level, ParticleTypes.HEART, at.x, at.y + 0.8, at.z, 4, 0.3, 0.3, 0.3, 0);
        WildFairyEntity w = FairyCompanion.WILD_FAIRY.get().create(level);
        if (w != null) {
            w.moveTo(at.x, at.y + 1.0, at.z, 0, 0);
            w.finalizeSpawn(level, level.getCurrentDifficultyAt(BlockPos.containing(at)), MobSpawnType.EVENT, null);
            w.setColor(color);
            level.addFreshEntity(w);
        }
        ItemStack gift = new ItemStack(FairyCompanion.FAIRY_TREAT.get(), 2);
        if (!p.getInventory().add(gift)) p.drop(gift, false);
        Component name = f != null ? f.getDisplayName() : Component.translatable("entity.cubicdreams_fairy_companion.fairy");
        p.displayClientMessage(FairyVoice.msg(f, "message.cubicdreams_fairy_companion.quest_bottle_freed", name), false);
        p.displayClientMessage(FairyVoice.msg("message.cubicdreams_fairy_companion.quest_bottle_friend"), false);
        FairyManager.updateFairy(p, q.fairy, x -> x.withHappiness(Math.min(100, x.happiness() + JOY / 2)));
        FairyXp.earn(p, q.fairy, FairyXp.Source.JOB, 20);
        end(p, true);
    }

    private static void drop(ServerPlayer p, Quest q, ServerLevel level, @Nullable FairyEntity f, Component name) {
        ItemStack s = q.item.copy();
        s.set(DataComponents.CUSTOM_DATA, s.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).update(t -> t.putUUID(TAG, p.getUUID())));
        ItemEntity e = new ItemEntity(level, q.lastPos.x, q.lastPos.y + 0.5, q.lastPos.z, s, 0, 0.2, 0);
        e.setUnlimitedLifetime();
        e.setGlowingTag(true);
        e.addTag(TAG);
        level.addFreshEntity(e);
        q.dropped = true;
        q.target = e.getUUID();
        FairyTrails.toEntity(p, e, 0xFFE38A, (int) Math.max(200, q.until - level.getGameTime()));
        p.displayClientMessage(FairyVoice.msg(f, "message.cubicdreams_fairy_companion.quest_nemesis_dropped", name, q.item.getHoverName()), false);
    }

    /** Whether you picked her thing up (it's in your inventory); takes it back for her. */
    private static boolean taken(ServerPlayer p, Quest q) {
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (!s.isEmpty() && isQuestThing(s, p.getUUID())) { s.shrink(1); return true; }
        }
        return false;
    }

    public static boolean isQuestThing(ItemStack s, UUID player) {
        CompoundTag t = s.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        return t.hasUUID(TAG) && t.getUUID(TAG).equals(player);
    }

    private static void finish(ServerPlayer p, Quest q, @Nullable FairyEntity f, Component name) {
        p.displayClientMessage(FairyVoice.msg(f, "message.cubicdreams_fairy_companion.quest_nemesis_back", name, q.item.getHoverName()), false);
        FairyManager.updateFairy(p, q.fairy, x -> x.withHappiness(Math.min(100, x.happiness() + JOY)).addBonusPoints(1));
        FairyXp.earn(p, q.fairy, FairyXp.Source.JOB, 40);
        if (f != null) {
            f.react(FairyEntity.Reaction.LEVEL_UP);
            FairyFx.particles(p.serverLevel(), ParticleTypes.HEART, f.getX(), f.getY() + 0.4, f.getZ(), 6, 0.3, 0.3, 0.3, 0);
        }
        p.serverLevel().playSound(null, p.blockPosition(), FairyCompanion.SOUND_HAPPY.get(), SoundSource.NEUTRAL, 1.0F, 1.3F);
        end(p, true);
    }

    /** 2.0.3: she's a little sad when her stolen thing stays gone. Other quests cost nothing. */
    private static void sulk(ServerPlayer p, Quest q) {
        if (q.kind.equals("nemesis")) FairyManager.updateFairy(p, q.fairy, x -> x.withHappiness(Math.max(0, x.happiness() - SULK)));
    }

    /** You gave up in the adventure menu. Logging out or changing worlds only ends the quest, without making her sad. */
    static void giveUp(ServerPlayer p) {
        Quest q = QUESTS.get(p.getUUID());
        if (q == null) return;
        if (q.kind.equals("nemesis")) {
            FairyEntity f = speaker(p, q);
            Component name = f != null ? f.getDisplayName() : Component.translatable("entity.cubicdreams_fairy_companion.fairy");
            p.displayClientMessage(FairyVoice.msg(f, "message.cubicdreams_fairy_companion.quest_nemesis_gone", name, q.item.getHoverName()), false);
            sulk(p, q);
        }
        end(p, false);
    }

    /** Ends the quest and takes away what it put in the world (the bottle, the monster, the dropped thing). */
    public static void end(ServerPlayer p, boolean done) {
        Quest q = QUESTS.remove(p.getUUID());
        if (q == null) return;
        AdventureClock.afterQuest(p);
        markEnded(p);
        if (done) { // 1.3.1 (play test): she glows with it for a while
            long until = p.server.overworld().getGameTime() + GLOW_MINUTES * 1200L;
            FairyManager.updateFairy(p, q.fairy, x -> x.withTimer(GLOW, until));
        }
        if (q.trailAt != null) FairyTrails.stop(p, q.trailAt);
        if (q.target == null) return;
        ServerLevel ql = p.server.getLevel(q.dim);
        if (ql == null) return;
        Entity e = ql.getEntity(q.target);
        if (e != null && e.getTags().contains(TAG)) {
            if (e instanceof Mob) FairyFx.particles(ql, ParticleTypes.POOF, e.getX(), e.getY() + 0.5, e.getZ(), 8, 0.3, 0.4, 0.3, 0.02);
            FairyTrails.stopEntity(p, e);
            e.discard();
        }
    }

    @Nullable
    private static FairyEntity speaker(ServerPlayer p, Quest q) {
        for (FairyEntity f : FairyManager.all(p)) if (q.fairy.equals(f.getProfileId())) return f;
        return FairyManager.get(p);
    }

    private static void cue(ServerLevel level, FairyEntity f) {
        level.playSound(null, f.blockPosition(), FairyCompanion.SOUND_CHIME.get(), SoundSource.NEUTRAL, 0.9F, 0.9F);
        FairyFx.particles(level, ParticleTypes.ENCHANT, f.getX(), f.getY() + 0.3, f.getZ(), 8, 0.2, 0.2, 0.2, 0.3);
    }

    /**
     * A free spot {@code min} to {@code max} blocks away, within 8 blocks up or down: solid ground, room for the entity,
     * no liquid. With {@code shy}, also out of the sky's light by day (safeguard 1: every monster is treated as light-shy).
 */
    @Nullable
    public static BlockPos spot(ServerLevel level, BlockPos from, int min, int max, EntityType<?> type, boolean shy) {
        var r = level.random;
        for (int tries = 0; tries < 32; tries++) {
            double a = r.nextDouble() * Math.PI * 2, d = min + r.nextDouble() * (max - min);
            int x = from.getX() + (int) Math.round(Math.cos(a) * d), z = from.getZ() + (int) Math.round(Math.sin(a) * d);
            if (!level.isLoaded(new BlockPos(x, from.getY(), z))) continue;
            for (int dy = 8; dy >= -8; dy--) {
                BlockPos q = new BlockPos(x, from.getY() + dy, z);
                if (!level.getBlockState(q.below()).isFaceSturdy(level, q.below(), net.minecraft.core.Direction.UP)) continue;
                if (!level.getFluidState(q).isEmpty() || !level.noCollision(type.getSpawnAABB(x + 0.5, q.getY(), z + 0.5))) continue;
                if (shy && !canStay(level, q)) continue;
                return q;
            }
        }
        return null;
    }

    /** Safeguard 1: a monster may only turn up at night, or by day out of the sky's light. Tests can turn it off. */
    public static boolean LIGHT_SHY = true;
    public static boolean canStay(ServerLevel level, BlockPos q) {
        return !LIGHT_SHY || !level.isDay() || level.getBrightness(LightLayer.SKY, q) <= 7;
    }

    public static void forget(ServerPlayer p) { end(p, false); }
    public static void forgetAll() { QUESTS.clear(); }

    /** Orphans from before a restart (the quest itself is gone): taken away as soon as they load. */
    public static void registerEvents(IEventBus bus) {
        bus.addListener((EntityJoinLevelEvent e) -> {
            if (e.getLevel().isClientSide() || !e.getEntity().getTags().contains(TAG)) return;
            UUID id = e.getEntity().getUUID();
            for (Quest q : QUESTS.values()) if (id.equals(q.target)) return;
            if (!e.loadedFromDisk()) return; // just put there by a quest
            e.setCanceled(true);
        });
    }
}
