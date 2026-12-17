package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.Config;
import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.block.HeartStoneBlockEntity;
import cubicdreams.fairycompanion.data.FairyProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.Container;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.Items;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The 0.30.0 pranks (P1 to P7). They join the prank roll in {@link FairyTraining}, so they add variety, not more pranks.
 * <ul>
 *   <li><b>Hotbar shuffle</b> (grumpy): swaps two hotbar items, never the one in your hand, never in a fight.</li>
 *   <li><b>Flower pot</b> (happy, home): plants a small flower in an empty pot.</li>
 *   <li><b>Hide-and-seek</b> (happy): she vanishes within 16 blocks and giggles now and then (more often as you get near);
 *       look at her from 4 blocks or closer to find her (+10 happiness). The stop key makes her give up. Never in caves or
 *       near danger; she pops out if danger comes.</li>
 *   <li><b>Copycat</b> (happy): for 20 s she hovers in front of you and copies you: dips when you sneak, hops when you jump.</li>
 *   <li><b>Sheep dye</b> (happy, home, not with noGrief): dyes a white sheep; caught, it goes back to white.</li>
 *   <li><b>Chest shuffle</b> (grumpy, home): swaps a few slots in a chest; caught, or a Tidy fairy, puts them back.</li>
 *   <li><b>Hint</b>: after a grumpy prank she hints at why she's grumpy (broken stone, iron, no petting, else treats).</li>
 * </ul>
 * Everything that can be put back is put back when she's caught red-handed (the stop key during the prank).
 */
public final class FairyPranks {
    private FairyPranks() {}

    /** Hide-and-seek: how far she hides, how close you must be to find her, and how long she waits (2 minutes). */
    public static final int SEEK_FIND = 4, SEEK_TICKS = 2400, SEEK_JOY = 10;
    /** How far she hides: 8 to 14 blocks (tests make it nearer, so she stays inside their test area). */
    public static int SEEK_MIN = 8, SEEK_MAX = 14;
    public static final int COPY_TICKS = 400;
    /** A hint at most once every 5 minutes per fairy. */
    public static final long HINT_WAIT = 6000;

    /** Something to put back if she's caught; forgotten once the prank is over. */
    record Takeback(long until, Runnable action) {}
    /** A chest slot swap: put back if both slots still hold what she put there. */
    record Swap(ServerLevel level, BlockPos pos, int a, int b, ItemStack inA, ItemStack inB) {}

    /** Per fairy: chest swaps waiting for a Tidy fairy (or for her being caught). */
    private static final Map<UUID, List<Swap>> SWAPS = new HashMap<>();

    static boolean disabled(FairyTraining.Prank pr) {
        for (String s : Config.DISABLED_PRANKS.get()) if (s.equalsIgnoreCase(pr.name())) return true;
        return false;
    }

    // ------------------------------------------------------------------ P1 hotbar shuffle (grumpy)

    static boolean shuffle(ServerPlayer p, FairyEntity f, FairyTraining.Memory m) {
        if (p.isCreative() || FairyChatter.busy(p)) return false;
        var inv = p.getInventory();
        List<Integer> slots = new ArrayList<>();
        for (int i = 0; i < 9; i++) if (i != inv.selected) slots.add(i);
        java.util.Collections.shuffle(slots, new java.util.Random(p.getRandom().nextLong()));
        int a = -1, b = -1;
        outer:
        for (int i : slots) for (int j : slots)
            if (i < j && !(inv.getItem(i).isEmpty() && inv.getItem(j).isEmpty()) && !ItemStack.matches(inv.getItem(i), inv.getItem(j))) { a = i; b = j; break outer; }
        if (a < 0) return false;
        int sa = a, sb = b;
        return f.startWork(() -> p.getEyePosition().add(p.getLookAngle().scale(0.6)), 100, () -> {
            if (FairyChatter.busy(p) || inv.selected == sa || inv.selected == sb) return; // a fight started, or you picked one up: not now
            ItemStack x = inv.getItem(sa), y = inv.getItem(sb);
            inv.setItem(sa, y);
            inv.setItem(sb, x);
            f.playSound(FairyCompanion.SOUND_GIGGLE.get(), 0.6F, 1.6F);
            f.jingle();
            p.displayClientMessage(FairyVoice.msg(f, "message.cubicdreams_fairy_companion.prank.shuffle", f.getDisplayName()), true);
            m.takeback.add(new Takeback(p.serverLevel().getGameTime() + 200, () -> {
                if (ItemStack.matches(inv.getItem(sa), y) && ItemStack.matches(inv.getItem(sb), x)) { inv.setItem(sa, x); inv.setItem(sb, y); }
            }));
        });
    }

    // ------------------------------------------------------------------ P2 flower pot (happy, home)

    static boolean pot(ServerPlayer p, FairyEntity f, ServerLevel level) {
        if (!FairyManager.mayGrief(level, f)) return false;
        BlockPos pos = FairyTraining.nearestBlock(level, p.blockPosition(), 8, (q, s) -> s.is(Blocks.FLOWER_POT) && !s.is(FairyTraining.NEVER_TOUCH));
        if (pos == null) return false;
        List<Block> flowers = new ArrayList<>();
        ((FlowerPotBlock) Blocks.FLOWER_POT).getFullPotsView().forEach((k, v) -> {
            var plant = net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(k);
            if (plant.defaultBlockState().is(BlockTags.SMALL_FLOWERS)) flowers.add(v.get());
        });
        if (flowers.isEmpty()) return false;
        Block potted = flowers.get(level.random.nextInt(flowers.size()));
        return f.startWork(() -> Vec3.atCenterOf(pos).add(0, 0.7, 0), 120, () -> {
            if (!level.getBlockState(pos).is(Blocks.FLOWER_POT)) return;
            level.setBlock(pos, potted.defaultBlockState(), Block.UPDATE_ALL);
            cubicdreams.fairycompanion.entity.FairyFx.particles(level, ParticleTypes.HAPPY_VILLAGER, pos.getX() + 0.5, pos.getY() + 0.6, pos.getZ() + 0.5, 6, 0.2, 0.2, 0.2, 0.01);
            level.playSound(null, pos, SoundEvents.AZALEA_PLACE, SoundSource.BLOCKS, 0.7F, 1.4F);
            f.jingle();
            Block plant = potted instanceof FlowerPotBlock fp ? fp.getPotted() : potted;
            p.displayClientMessage(FairyVoice.msg(f, "message.cubicdreams_fairy_companion.prank.pot", f.getDisplayName(), plant.getName()), true);
        });
    }

    // ------------------------------------------------------------------ P3 hide-and-seek (happy)

    /** Safe to play: open sky, not hurt, no monster within 10 blocks or after you within 16. */
    public static boolean seekSafe(ServerPlayer p) {
        if (FairyChatter.busy(p) || p.getHealth() < p.getMaxHealth() * 0.6F || !p.level().canSeeSky(p.blockPosition().above())) return false;
        return p.serverLevel().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(16),
                e -> e instanceof Enemy && e.isAlive() && (e.getTarget() == p || e.distanceToSqr(p) < 10 * 10)).isEmpty();
    }

    /** Where she hides: just above the ground 8 to 14 blocks away, near your height. Null if no spot fits. */
    @Nullable
    static Vec3 seekSpot(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        for (int t = 0; t < 12; t++) {
            double ang = level.random.nextDouble() * Math.PI * 2, r = SEEK_MIN + level.random.nextDouble() * (SEEK_MAX - SEEK_MIN);
            int x = (int) Math.floor(p.getX() + Math.cos(ang) * r), z = (int) Math.floor(p.getZ() + Math.sin(ang) * r);
            // the ground there, near your height: an open block with something solid under it
            for (int y = p.getBlockY() + 3; y >= p.getBlockY() - 4; y--) {
                BlockPos at = new BlockPos(x, y, z);
                if (level.getBlockState(at).isAir() && level.getBlockState(at.above()).isAir() && !level.getBlockState(at.below()).getCollisionShape(level, at.below()).isEmpty())
                    return new Vec3(x + 0.5, y + 0.6, z + 0.5);
            }
        }
        return null;
    }

    /** How the last game of hide-and-seek ended: found, danger, far, giveup or timeout (tests). */
    public static volatile String lastSeekEnd = "";

    static boolean seek(ServerPlayer p, FairyEntity f) {
        if (!seekSafe(p)) return false;
        Vec3 spot = seekSpot(p);
        if (spot == null) return false;
        ServerLevel level = p.serverLevel();
        String[] how = {""}; // why it ended: found, danger, far, or "" (the stop key or anything else)
        boolean started = f.play(new FairyEntity.Routine() {
            int nextGiggle = 40;
            boolean placed;
            @Override public Vec3 at(int t) {
                if (!placed) { // poof: gone, and already in her hiding spot
                    placed = true;
                    cubicdreams.fairycompanion.entity.FairyFx.particles(level, ParticleTypes.END_ROD, f.getX(), f.getY() + 0.2, f.getZ(), 10, 0.2, 0.2, 0.2, 0.05);
                    f.setPos(spot.x, spot.y, spot.z);
                    f.setInvisible(true);
                }
                if (!p.isAlive() || p.level() != f.level()) { how[0] = "far"; return null; }
                double d = p.getEyePosition().distanceTo(f.position());
                if (d > SEEK_MAX + 10) { how[0] = "far"; return null; }
                if (t % 20 == 0 && !seekSafe(p)) { how[0] = "danger"; return null; }
                Vec3 to = f.position().subtract(p.getEyePosition()).normalize();
                if (t > 20 && d <= SEEK_FIND && p.getLookAngle().dot(to) > 0.85) { how[0] = "found"; return null; }
                return spot;
            }
            @Override public void tick(int t) {
                if (!f.isInvisible()) f.setInvisible(true);
                if (t < nextGiggle) return;
                double d = p.position().distanceTo(f.position());
                f.playSound(FairyCompanion.SOUND_GIGGLE.get(), 0.7F, 1.5F + f.getRandom().nextFloat() * 0.2F);
                nextGiggle = t + (d < 6 ? 25 : d < 10 ? 45 : 70); // more often as you get near
            }
            @Override public void end() {
                f.setInvisible(false);
                cubicdreams.fairycompanion.entity.FairyFx.particles(level, ParticleTypes.END_ROD, f.getX(), f.getY() + 0.2, f.getZ(), 10, 0.2, 0.2, 0.2, 0.05);
                f.playSound(FairyCompanion.SOUND_GIGGLE.get(), 0.7F, 1.6F);
                lastSeekEnd = how[0].isEmpty() ? (f.isStopped() ? "giveup" : "timeout") : how[0];
                String key = switch (how[0]) {
                    case "found" -> "seek_found";
                    case "danger" -> "seek_danger";
                    case "far" -> "seek_timeout";
                    default -> f.isStopped() ? "seek_giveup" : "seek_timeout";
                };
                if (how[0].equals("found")) {
                    FairyManager.updateFairy(p, f.getProfileId(), x -> x.withHappiness(Math.min(100, x.happiness() + SEEK_JOY)));
                    FairyDiary.add(p, f.getProfileId(), "seek");
                    f.jingle();
                }
                Component line = FairyVoice.msg(f, "message.cubicdreams_fairy_companion.prank." + key, f.getDisplayName());
                if (key.equals("seek_giveup")) FairyTraining.later(p, level, p.blockPosition(), 5, () -> p.displayClientMessage(line, true)); // after "stopped"
                else p.displayClientMessage(line, true);
            }
            @Override public double speed() { return 2.0; }
            @Override public double leash() { return SEEK_MAX + 12; }
        }, SEEK_TICKS);
        if (started) p.displayClientMessage(FairyVoice.msg(f, "message.cubicdreams_fairy_companion.prank.seek", f.getDisplayName()), true);
        return started;
    }

    // ------------------------------------------------------------------ P4 copycat (happy)

    /** Where the copycat hovers this tick: in front of you, lower while you sneak, higher while you jump. */
    public static Vec3 copySpot(ServerPlayer p, boolean jumping) {
        Vec3 look = p.getLookAngle().multiply(1, 0, 1);
        if (look.lengthSqr() < 1.0E-4) look = new Vec3(0, 0, 1);
        double y = p.isShiftKeyDown() ? -0.55 : jumping ? 0.7 : 0;
        return p.getEyePosition().add(look.normalize().scale(1.8)).add(0, y, 0);
    }

    static boolean copycat(ServerPlayer p, FairyEntity f) {
        if (FairyChatter.busy(p)) return false;
        boolean started = f.play(new FairyEntity.Routine() {
            double lastY = p.getY();
            int hop;
            @Override public Vec3 at(int t) {
                if (!p.isAlive() || p.level() != f.level()) return null;
                boolean up = !p.onGround() && p.getY() > lastY + 0.05;
                lastY = p.getY();
                hop = up ? 8 : Math.max(0, hop - 1);
                return copySpot(p, hop > 0);
            }
            @Override public void tick(int t) {
                if (t % 30 == 0 && f.level() instanceof ServerLevel sl)
                    cubicdreams.fairycompanion.entity.FairyFx.particles(sl, ParticleTypes.NOTE, f.getX(), f.getY() + 0.4, f.getZ(), 1, 0, 0, 0, 0.5);
            }
            @Override public void end() {
                f.playSound(FairyCompanion.SOUND_GIGGLE.get(), 0.6F, 1.5F);
                p.displayClientMessage(FairyVoice.msg(f, "message.cubicdreams_fairy_companion.prank.copycat_end", f.getDisplayName()), true);
            }
            @Override public double speed() { return 2.2; }
        }, COPY_TICKS);
        if (started) {
            f.jingle();
            p.displayClientMessage(FairyVoice.msg(f, "message.cubicdreams_fairy_companion.prank.copycat", f.getDisplayName()), true);
        }
        return started;
    }

    // ------------------------------------------------------------------ P5 sheep dye (happy, home)

    static boolean dye(ServerPlayer p, FairyEntity f, ServerLevel level, FairyTraining.Memory m) {
        if (!FairyManager.mayGrief(level, f)) return false;
        Sheep sheep = level.getEntitiesOfClass(Sheep.class, p.getBoundingBox().inflate(10), s -> s.isAlive() && s.getColor() == DyeColor.WHITE && FairyClaims.mayChange(p, s.blockPosition()))
                .stream().min(java.util.Comparator.comparingDouble(s -> s.distanceToSqr(p))).orElse(null);
        if (sheep == null) return false;
        DyeColor[] all = DyeColor.values();
        DyeColor c = all[1 + level.random.nextInt(all.length - 1)]; // never white (index 0)
        return f.startWork(() -> sheep.isAlive() ? sheep.position().add(0, sheep.getBbHeight() + 0.3, 0) : null, 160, () -> {
            if (!sheep.isAlive() || sheep.getColor() != DyeColor.WHITE) return;
            sheep.setColor(c);
            cubicdreams.fairycompanion.entity.FairyFx.particles(level, ParticleTypes.HAPPY_VILLAGER, sheep.getX(), sheep.getY() + 1, sheep.getZ(), 8, 0.4, 0.3, 0.4, 0.01);
            level.playSound(null, sheep.blockPosition(), SoundEvents.DYE_USE, SoundSource.NEUTRAL, 0.8F, 1.3F);
            f.jingle();
            p.displayClientMessage(FairyVoice.msg(f, "message.cubicdreams_fairy_companion.prank.dye", f.getDisplayName(),
                    Component.translatable("color.minecraft." + c.getName())), true);
            m.takeback.add(new Takeback(level.getGameTime() + 200, () -> { if (sheep.isAlive() && sheep.getColor() == c) sheep.setColor(DyeColor.WHITE); }));
        });
    }

    // ------------------------------------------------------------------ P6 chest shuffle (grumpy, home)

    static boolean chest(ServerPlayer p, FairyEntity f, ServerLevel level, FairyTraining.Memory m) {
        BlockPos pos = FairyTraining.nearestBlock(level, p.blockPosition(), 6, (q, s) -> s.is(FairyTraining.PRANK_CONTAINERS)
                && FairyTraining.allowedContainer(level, q) && level.getBlockEntity(q) instanceof Container c && filled(c) >= 2);
        if (pos == null) return false;
        UUID key = f.getProfileId();
        return f.startWork(() -> Vec3.atCenterOf(pos).add(0, 0.9, 0), 120, () -> {
            if (!FairyTraining.allowedContainer(level, pos) || !(level.getBlockEntity(pos) instanceof Container c)) return;
            List<Integer> full = new ArrayList<>(), any = new ArrayList<>();
            for (int i = 0; i < c.getContainerSize(); i++) { any.add(i); if (!c.getItem(i).isEmpty()) full.add(i); }
            if (full.size() < 2) return;
            var rnd = new java.util.Random(level.random.nextLong());
            java.util.Collections.shuffle(full, rnd);
            java.util.Collections.shuffle(any, rnd);
            List<Swap> list = SWAPS.computeIfAbsent(key, k -> new ArrayList<>());
            int swaps = 2 + rnd.nextInt(2);
            for (int n = 0; n < swaps && n < full.size(); n++) {
                int a = full.get(n), b = any.get(n);
                if (b == a) b = any.get((n + 1) % any.size());
                ItemStack x = c.getItem(a), y = c.getItem(b);
                c.setItem(a, y);
                c.setItem(b, x);
                list.add(new Swap(level, pos, a, b, y.copy(), x.copy()));
            }
            while (list.size() > 24) list.remove(0);
            c.setChanged();
            FairyTraining.lidPulse(p, level, pos);
            f.jingle();
            p.displayClientMessage(FairyVoice.msg(f, "message.cubicdreams_fairy_companion.prank.chest", f.getDisplayName()), true);
        });
    }

    private static int filled(Container c) {
        int n = 0;
        for (int i = 0; i < c.getContainerSize() && n < 2; i++) if (!c.getItem(i).isEmpty()) n++;
        return n;
    }

    /** Whether she has chest swaps waiting to be put back. */
    public static boolean hasSwaps(UUID fairy) { List<Swap> l = SWAPS.get(fairy); return l != null && !l.isEmpty(); }

    /** Puts every swap back (newest first) where the slots still hold what she put there. @return swaps undone. */
    public static int untangle(UUID fairy) {
        List<Swap> l = SWAPS.remove(fairy);
        if (l == null) return 0;
        int n = 0;
        for (int i = l.size() - 1; i >= 0; i--) {
            Swap s = l.get(i);
            if (!s.level().isLoaded(s.pos()) || !(s.level().getBlockEntity(s.pos()) instanceof Container c)) continue;
            if (s.a() >= c.getContainerSize() || s.b() >= c.getContainerSize()) continue;
            if (!ItemStack.matches(c.getItem(s.a()), s.inA()) || !ItemStack.matches(c.getItem(s.b()), s.inB())) continue;
            c.setItem(s.a(), s.inB().copy());
            c.setItem(s.b(), s.inA().copy());
            c.setChanged();
            n++;
        }
        return n;
    }

    /** Tidy: flies to the chest she muddled and sorts it out again. */
    static boolean tidySwaps(ServerPlayer p, FairyEntity f) {
        List<Swap> l = SWAPS.get(f.getProfileId());
        if (l == null || l.isEmpty()) return false;
        Swap last = l.get(l.size() - 1);
        if (last.level() != p.level() || last.pos().distSqr(p.blockPosition()) > 32 * 32) return false;
        UUID key = f.getProfileId();
        return f.startWork(() -> Vec3.atCenterOf(last.pos()).add(0, 0.9, 0), 160, () -> {
            if (untangle(key) > 0) {
                FairyTraining.lidPulse(p, last.level(), last.pos());
                f.jingle();
                p.displayClientMessage(FairyVoice.msg(f, "message.cubicdreams_fairy_companion.prank.chest_undo", f.getDisplayName()), true);
            }
        });
    }

    // ------------------------------------------------------------------ P7 hints after a grumpy prank

    /** Why she's grumpy, as a chatter pool: a broken heart stone or the shun, iron, no petting for 30 minutes, else treats. */
    public static String hintCause(ServerPlayer p, FairyEntity f) {
        if (FairyShun.shunned(p) || HeartStoneBlockEntity.angryNear(p.serverLevel(), p.blockPosition())) return "hint_stone";
        if (FairyWishes.ironPieces(p) >= 2) return "hint_iron";
        if (f.secondsSincePetted() > 30 * 60) return "hint_petting";
        return "hint_treats";
    }

    /** After a grumpy prank: a hint 3 s later, at most once every 5 minutes, while she's below 50 happiness. */
    static void hintLater(ServerPlayer p, FairyEntity f, FairyProfile me) {
        long now = p.server.overworld().getGameTime();
        if (me.happiness() >= 50 || !me.ready("hint", now) || !FairyChatter.important()) return;
        FairyManager.updateFairy(p, me.id(), x -> x.withTimer("hint", now + HINT_WAIT));
        FairyTraining.later(p, p.serverLevel(), p.blockPosition(), 60, () -> hint(p, f));
    }

    public static boolean hint(ServerPlayer p, FairyEntity f) {
        if (f.isRemoved() || !FairyChatter.important()) return false;
        return FairyChatter.say(p, f, hintCause(p, f), FairyChatter.args(p, f, null, null, null, null));
    }

    public static void forget(UUID fairy) { SWAPS.remove(fairy); }
    public static void forgetAll() { SWAPS.clear(); LATER.clear(); STEPS.clear(); }

    // ------------------------------------------------------------------ 1.2.0: more pranks

    /** Little things to do a moment later, per player (a cloud raining, a tune, the pumpkin coming off). */
    private record Later(long at, Runnable run) {}
    private static final Map<UUID, List<Later>> LATER = new HashMap<>();
    /** Sparkly footsteps: until when, per player. */
    private static final Map<UUID, Long> STEPS = new HashMap<>();
    public static final int LACES_TICKS = 100, PUMPKIN_TICKS = 200, CLOUD_TICKS = 160, STEPS_TICKS = 1200;
    private static final String PUMPKIN_TAG = "cubicdreams_fairy_companion_prank_pumpkin";

    private static void later(ServerPlayer p, int ticks, Runnable r) {
        LATER.computeIfAbsent(p.getUUID(), k -> new ArrayList<>()).add(new Later(p.serverLevel().getGameTime() + ticks, r));
    }

    /** Every 5 ticks per player: what's due, and the sparkly steps. */
    public static void tick(ServerPlayer p) {
        long now = p.serverLevel().getGameTime();
        List<Later> l = LATER.get(p.getUUID());
        if (l != null) {
            List<Later> due = new ArrayList<>();
            l.removeIf(x -> { if (x.at <= now) { due.add(x); return true; } return false; });
            if (l.isEmpty()) LATER.remove(p.getUUID());
            for (Later x : due) x.run.run();
        }
        Long until = STEPS.get(p.getUUID());
        if (until != null) {
            if (until < now) STEPS.remove(p.getUUID());
            else if (p.onGround() && p.getDeltaMovement().horizontalDistanceSqr() > 1.0E-3)
                FairyFx.particles(p.serverLevel(), ParticleTypes.WAX_ON, p.getX(), p.getY() + 0.05, p.getZ(), 2, 0.15, 0.02, 0.15, 0.01);
        }
    }

    /** Logged out: anything still on (the pumpkin) comes off now. */
    public static void loggedOut(ServerPlayer p) {
        List<Later> l = LATER.remove(p.getUUID());
        if (l != null) for (Later x : l) x.run.run();
        STEPS.remove(p.getUUID());
    }

    /** Mean: ties your bootlaces together. A few seconds of Slowness; caught, she unties them. Never in a fight or in the air. */
    static boolean laces(ServerPlayer p, FairyEntity f, FairyTraining.Memory m) {
        if (p.isCreative() || FairyChatter.busy(p) || !p.onGround() || p.isFallFlying() || p.hasEffect(MobEffects.MOVEMENT_SLOWDOWN)) return false;
        return f.startWork(() -> p.position().add(0, 0.2, 0), 100, () -> {
            if (FairyChatter.busy(p)) return;
            p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, LACES_TICKS, 0, false, false, true));
            f.playSound(FairyCompanion.SOUND_GIGGLE.get(), 0.7F, 1.5F);
            p.displayClientMessage(FairyVoice.msg(f, "message.cubicdreams_fairy_companion.prank.laces", f.getDisplayName()), true);
            m.takeback.add(new Takeback(p.serverLevel().getGameTime() + LACES_TICKS, () -> p.removeEffect(MobEffects.MOVEMENT_SLOWDOWN)));
        });
    }

    /** Mean: pops a carved pumpkin on your head for 10 s (only with nothing on your head). It comes off by itself. */
    static boolean pumpkin(ServerPlayer p, FairyEntity f, FairyTraining.Memory m) {
        if (p.isCreative() || FairyChatter.busy(p) || !p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).isEmpty()) return false;
        return f.startWork(() -> p.getEyePosition().add(0, 0.6, 0), 100, () -> {
            if (FairyChatter.busy(p) || !p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).isEmpty()) return;
            ItemStack pk = new ItemStack(Items.CARVED_PUMPKIN);
            pk.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA, net.minecraft.world.item.component.CustomData.of(tagged()));
            p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, pk);
            p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.ARMOR_EQUIP_LEATHER.value(), SoundSource.PLAYERS, 0.8F, 1.4F);
            f.playSound(FairyCompanion.SOUND_GIGGLE.get(), 0.8F, 1.4F);
            p.displayClientMessage(FairyVoice.msg(f, "message.cubicdreams_fairy_companion.prank.pumpkin", f.getDisplayName()), true);
            Runnable off = () -> takePumpkin(p, f);
            later(p, PUMPKIN_TICKS, off);
            m.takeback.add(new Takeback(p.serverLevel().getGameTime() + PUMPKIN_TICKS, off));
        });
    }

    private static net.minecraft.nbt.CompoundTag tagged() { var t = new net.minecraft.nbt.CompoundTag(); t.putBoolean(PUMPKIN_TAG, true); return t; }

    public static boolean isPrankPumpkin(ItemStack s) {
        return s.is(Items.CARVED_PUMPKIN) && s.getOrDefault(net.minecraft.core.component.DataComponents.CUSTOM_DATA, net.minecraft.world.item.component.CustomData.EMPTY).copyTag().getBoolean(PUMPKIN_TAG);
    }

    /** Wherever you put it (head, inventory), her pumpkin goes. */
    private static void takePumpkin(ServerPlayer p, @Nullable FairyEntity f) {
        boolean any = false;
        if (isPrankPumpkin(p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD))) { p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, ItemStack.EMPTY); any = true; }
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) if (isPrankPumpkin(inv.getItem(i))) { inv.setItem(i, ItemStack.EMPTY); any = true; }
        if (any && f != null && f.isAlive()) p.displayClientMessage(FairyVoice.msg(f, "message.cubicdreams_fairy_companion.prank.pumpkin_off", f.getDisplayName()), true);
    }

    /** Mean: a tiny grey cloud follows you and rains on your head for 8 s. Only looks wet. */
    static boolean raincloud(ServerPlayer p, FairyEntity f) {
        if (FairyChatter.busy(p) || !p.level().canSeeSky(p.blockPosition().above()) || p.level().isRaining()) return false;
        return f.startWork(() -> p.getEyePosition().add(0, 1.2, 0), 100, () -> {
            f.playSound(FairyCompanion.SOUND_GIGGLE.get(), 0.6F, 1.7F);
            p.displayClientMessage(FairyVoice.msg(f, "message.cubicdreams_fairy_companion.prank.raincloud", f.getDisplayName()), true);
            for (int t = 0; t < CLOUD_TICKS; t += 10) later(p, t, () -> {
                var lv = p.serverLevel();
                FairyFx.particles(lv, ParticleTypes.CLOUD, p.getX(), p.getY() + 2.6, p.getZ(), 4, 0.3, 0.05, 0.3, 0);
                FairyFx.particles(lv, ParticleTypes.FALLING_WATER, p.getX(), p.getY() + 2.4, p.getZ(), 6, 0.25, 0.05, 0.25, 0);
            });
            later(p, 40, () -> p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.WEATHER_RAIN, SoundSource.WEATHER, 0.15F, 1.6F));
        });
    }

    /** Happy: draws a flower in sparkles in the air in front of you. */
    static boolean doodle(ServerPlayer p, FairyEntity f, ServerLevel level) {
        if (FairyChatter.busy(p)) return false;
        Vec3 look = p.getLookAngle().multiply(1, 0, 1);
        if (look.lengthSqr() < 1.0E-4) return false;
        Vec3 c = p.getEyePosition().add(look.normalize().scale(2.5));
        Vec3 side = new Vec3(-look.normalize().z, 0, look.normalize().x);
        int rgb = f.getColor();
        return f.startWork(() -> c.add(0, 0.8, 0), 100, () -> {
            var dust = new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(((rgb >> 16) & 255) / 255F, ((rgb >> 8) & 255) / 255F, (rgb & 255) / 255F), 0.8F);
            for (int k = 0; k < 5; k++) { // five petals
                double a = k * Math.PI * 2 / 5;
                for (int i = 0; i < 8; i++) {
                    double r = 0.15 + 0.45 * Math.sin(i * Math.PI / 8);
                    double aa = a + (i - 4) * 0.05;
                    Vec3 q = c.add(side.scale(Math.cos(aa) * r)).add(0, Math.sin(aa) * r + 0.2, 0);
                    FairyFx.particles(level, dust, q.x, q.y, q.z, 1, 0, 0, 0, 0);
                }
            }
            FairyFx.particles(level, ParticleTypes.WAX_ON, c.x, c.y + 0.2, c.z, 3, 0.05, 0.05, 0.05, 0);
            for (int i = 0; i < 6; i++) FairyFx.particles(level, ParticleTypes.HAPPY_VILLAGER, c.x, c.y - 0.3 - i * 0.12, c.z, 1, 0, 0, 0, 0); // the stem
            f.jingle();
            p.displayClientMessage(FairyVoice.msg(f, "message.cubicdreams_fairy_companion.prank.doodle", f.getDisplayName()), true);
        });
    }

    /** Happy: your footsteps sparkle for a minute. */
    static boolean sparkle(ServerPlayer p, FairyEntity f) {
        if (STEPS.containsKey(p.getUUID())) return false;
        return f.startWork(() -> p.position().add(0, 0.3, 0), 100, () -> {
            STEPS.put(p.getUUID(), p.serverLevel().getGameTime() + STEPS_TICKS);
            f.jingle();
            p.displayClientMessage(FairyVoice.msg(f, "message.cubicdreams_fairy_companion.prank.sparkle", f.getDisplayName()), true);
        });
    }

    public static boolean sparkling(ServerPlayer p) { return STEPS.containsKey(p.getUUID()); }

    /** Happy: she hums you a little tune, five notes, one every half second. */
    static boolean serenade(ServerPlayer p, FairyEntity f) {
        if (FairyChatter.busy(p)) return false;
        float[][] tunes = {{1.0F, 1.12F, 1.26F, 1.5F, 1.33F}, {1.5F, 1.33F, 1.26F, 1.12F, 1.0F}, {1.0F, 1.26F, 1.0F, 1.5F, 1.68F}, {1.33F, 1.33F, 1.5F, 1.26F, 1.12F}};
        float[] tune = tunes[p.getRandom().nextInt(tunes.length)];
        return f.startWork(() -> p.getEyePosition().add(p.getLookAngle().scale(1.2)), 100, () -> {
            p.displayClientMessage(FairyVoice.msg(f, "message.cubicdreams_fairy_companion.prank.serenade", f.getDisplayName()), true);
            for (int i = 0; i < tune.length; i++) {
                float pitch = tune[i];
                later(p, i * 10, () -> {
                    if (!f.isAlive()) return;
                    f.level().playSound(null, f.blockPosition(), SoundEvents.NOTE_BLOCK_FLUTE.value(), SoundSource.NEUTRAL, 0.6F, pitch);
                    FairyFx.particles(p.serverLevel(), ParticleTypes.NOTE, f.getX(), f.getY() + 0.5, f.getZ(), 1, 0, 0, 0, pitch - 0.5);
                });
            }
        });
    }
}
