package cubicdreams.fairycompanion.item;

import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.entity.WildFairyEntity;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import cubicdreams.fairycompanion.Config;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import javax.annotation.Nullable;
import java.util.List;

/**
 * A wild fairy caught in a glass bottle (0.28.0). For her first minute (wild.jarBefriendSeconds) sneak + use lets her
 * go and she makes her wishes; let go later, she just flies off. For wild.jarMinutes she'll heal you fully when you use the
 * jar (health, harmful effects, fire; not hunger) and fly off happy. After that she pops out by herself, pokes you and flies
 * off. The clock is world time from the catch, so a jar in a chest runs out too (she escapes the next time you carry it).
 * She knocks and complains in the action bar a minute and 15 seconds before the end, and 15 seconds before the befriending
 * minute is up. The tooltip counts down.
 */
public class FairyJarItem extends Item {
    public FairyJarItem(Properties props) { super(props); }

    public static void setColor(ItemStack stack, int color) { edit(stack, t -> t.putInt("Color", color)); }
    /** 0.31.0 (W1): her trait, as its key; jars from before have none (she gets one when let out). */
    public static void setTrait(ItemStack stack, String trait) { edit(stack, t -> t.putString("Trait", trait)); }
    public static String getTrait(ItemStack stack) { return tag(stack).getString("Trait"); }

    /** The world time she was caught. Jars from before 0.28.0 get it the first time they're carried. */
    public static void setCaught(ItemStack stack, long time) { edit(stack, t -> { t.putLong("Caught", time); t.remove("Warned"); t.remove("Taming"); }); }

    private static void edit(ItemStack stack, java.util.function.Consumer<CompoundTag> f) {
        CompoundTag t = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        f.accept(t);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(t));
    }

    private static CompoundTag tag(ItemStack stack) { return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag(); }

    public static int getColor(ItemStack stack) {
        CompoundTag t = tag(stack);
        return t.contains("Color") ? t.getInt("Color") : WildFairyEntity.PALETTE[0];
    }

    /** Ticks since she was caught, or -1 when the jar doesn't know yet. */
    public static long age(ItemStack stack, @Nullable Level level) {
        CompoundTag t = tag(stack);
        return level == null || !t.contains("Caught") ? -1 : Math.max(0, level.getGameTime() - t.getLong("Caught"));
    }

    public static long befriendTicks() { return Config.JAR_BEFRIEND_SECONDS.get() * 20L; }
    public static long jarTicks() { return Config.JAR_MINUTES.get() * 1200L; }

    /** Whether letting her go now starts befriending. */
    public static boolean canBefriend(ItemStack stack, Level level) { long a = age(stack, level); return a >= 0 && a < befriendTicks(); }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (!(level instanceof ServerLevel sl) || !(entity instanceof ServerPlayer p)) return;
        long a = age(stack, level);
        if (a < 0) { setCaught(stack, level.getGameTime()); return; }
        if (a >= jarTicks()) { escape(sl, p, stack); return; }
        int warned = tag(stack).getInt("Warned");
        long left = jarTicks() - a, window = befriendTicks() - a;
        if ((warned & 1) == 0 && window <= 300 && window > 0) { warn(sl, p, stack, warned | 1, "jar_window", 1.0F); return; }
        if ((warned & 2) == 0 && left <= 1200 && left > 300) { warn(sl, p, stack, warned | 2, "jar_restless", 0.7F); return; }
        if ((warned & 4) == 0 && left <= 300) warn(sl, p, stack, warned | 6, "jar_restless_more", 1.0F);
    }

    /** A muffled knock on the glass and a line in her voice, in the action bar: it needs your attention. */
    private static void warn(ServerLevel sl, ServerPlayer p, ItemStack stack, int warned, String key, float knock) {
        edit(stack, t -> t.putInt("Warned", warned));
        p.displayClientMessage(WildFairyEntity.line(p.getRandom(), key), true);
        p.playNotifySound(SoundEvents.GLASS_HIT, SoundSource.PLAYERS, knock, 1.6F);
        if (knock >= 1.0F) p.playNotifySound(SoundEvents.GLASS_HIT, SoundSource.PLAYERS, knock, 1.4F);
    }

    /** Time's up (or you broke a fairy circle's heart stone): she pops out, pokes you, complains and flies off. */
    public static void escape(ServerLevel sl, ServerPlayer p, ItemStack stack) {
        WildFairyEntity f = spawnBy(sl, p, stack);
        int n = stack.getCount();
        stack.setCount(0);
        ItemStack bottles = new ItemStack(Items.GLASS_BOTTLE, n);
        if (!p.getInventory().add(bottles)) p.drop(bottles, false);
        if (f != null) f.popOut(p);
        p.displayClientMessage(WildFairyEntity.line(p.getRandom(), "jar_escape"), true);
        sl.playSound(null, p.blockPosition(), SoundEvents.BOTTLE_EMPTY, SoundSource.PLAYERS, 0.8F, 1.6F);
    }

    @Nullable
    private static WildFairyEntity spawnBy(ServerLevel sl, Player player, ItemStack stack) {
        WildFairyEntity f = FairyCompanion.WILD_FAIRY.get().create(sl);
        if (f == null) return null;
        Vec3 at = player.getEyePosition().add(player.getLookAngle());
        f.moveTo(at.x, at.y, at.z, 0, 0);
        f.setColor(getColor(stack));
        for (var t : cubicdreams.fairycompanion.data.FairyProfile.Trait.values()) if (t.key().equals(getTrait(stack))) f.setTrait(t);
        sl.addFreshEntity(f);
        return f;
    }

    /** Hurt, burning or with a harmful effect: something her healing would fix. */
    private static boolean needsHealing(Player p) {
        return p.getHealth() < p.getMaxHealth() || p.isOnFire()
                || p.getActiveEffects().stream().anyMatch(e -> e.getEffect().value().getCategory() == MobEffectCategory.HARMFUL);
    }

    /** Her healing (0.28.0): full health, every harmful effect gone, the fire out. Hunger stays food's job. */
    public static void healFully(Player p) {
        p.setHealth(p.getMaxHealth());
        p.getActiveEffects().stream().filter(e -> e.getEffect().value().getCategory() == MobEffectCategory.HARMFUL)
                .map(MobEffectInstance::getEffect).toList().forEach(p::removeEffect);
        p.clearFire();
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        boolean release = player.isShiftKeyDown();
        if (!release && !needsHealing(player)) {
            if (!level.isClientSide) player.displayClientMessage(Component.translatable("item.cubicdreams_fairy_companion.fairy_jar.not_hurt"), true);
            return InteractionResultHolder.fail(stack);
        }
        if (level instanceof ServerLevel sl) {
            if (age(stack, level) < 0) setCaught(stack, level.getGameTime());
            if (release) {
                boolean befriend = canBefriend(stack, level);
                WildFairyEntity f = spawnBy(sl, player, stack);
                if (f != null && befriend && cubicdreams.fairycompanion.block.HeartStoneBlockEntity.shunned(player)) {
                    player.displayClientMessage(WildFairyEntity.line(player.getRandom(), "shunned"), false);
                    f.zoomOff();
                } else if (f != null && befriend) { // she stays where you let her go and makes her wishes
                    f.befriendBy(player);
                    player.displayClientMessage(WildFairyEntity.line(player.getRandom(), "wish_first", f.askName()), false);
                    if (Config.WILD_ROUND_MINUTES.get() > 0) // in her words, no numbers (0.25.0)
                        player.displayClientMessage(WildFairyEntity.line(player.getRandom(), "wish_timer"), false);
                } else if (f != null) { // too late to be friends: she's off
                    player.displayClientMessage(WildFairyEntity.line(player.getRandom(), "jar_too_late"), true);
                    f.zoomOff();
                }
                sl.playSound(null, player.blockPosition(), SoundEvents.BOTTLE_EMPTY, SoundSource.PLAYERS, 0.8F, 1.6F);
            } else {
                healFully(player);
                cubicdreams.fairycompanion.entity.FairyFx.particles(sl, ParticleTypes.HEART, player.getX(), player.getY() + 1.2, player.getZ(), 8, 0.4, 0.4, 0.4, 0);
                cubicdreams.fairycompanion.entity.FairyFx.particles(sl, ParticleTypes.END_ROD, player.getX(), player.getY() + 1.0, player.getZ(), 12, 0.4, 0.6, 0.4, 0.02);
                sl.playSound(null, player.blockPosition(), FairyCompanion.SOUND_HEAL.get(), SoundSource.PLAYERS, 0.9F, 1.4F);
                WildFairyEntity f = spawnBy(sl, player, stack);
                if (f != null) f.zoomOff(); // she flies off happy
            }
        }
        ItemStack bottle = new ItemStack(Items.GLASS_BOTTLE);
        if (player.getAbilities().instabuild) return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        stack.shrink(1);
        if (stack.isEmpty()) return InteractionResultHolder.sidedSuccess(bottle, level.isClientSide);
        if (!player.getInventory().add(bottle)) player.drop(bottle, false);
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    /** A live countdown (0.28.0): how long she'd still be your friend, then how long she'll still heal you. */
    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tooltip, TooltipFlag flag) {
        long a = age(stack, ctx.level());
        var gray = net.minecraft.ChatFormatting.GRAY;
        String trait = getTrait(stack);
        if (!trait.isEmpty() && Config.WILD_TRAITS.get()) { // 0.31.0 (W1): who she is, and what that means for befriending her
            tooltip.add(Component.translatable("item.cubicdreams_fairy_companion.fairy_jar.tooltip_trait", Component.translatable("trait.cubicdreams_fairy_companion." + trait)).withStyle(net.minecraft.ChatFormatting.AQUA));
            tooltip.add(Component.translatable("wild_trait.cubicdreams_fairy_companion." + trait).withStyle(gray));
        }
        if (a >= 0 && a < befriendTicks())
            tooltip.add(Component.translatable("item.cubicdreams_fairy_companion.fairy_jar.tooltip_befriend", clock(befriendTicks() - a)).withStyle(net.minecraft.ChatFormatting.LIGHT_PURPLE));
        if (a < 0 || a < jarTicks()) {
            long left = a < 0 ? jarTicks() : jarTicks() - a;
            tooltip.add(Component.translatable(left <= 1200 ? "item.cubicdreams_fairy_companion.fairy_jar.tooltip_restless" : "item.cubicdreams_fairy_companion.fairy_jar.tooltip_heal",
                    clock(left)).withStyle(left <= 1200 ? net.minecraft.ChatFormatting.GOLD : gray));
        }
        tooltip.add(Component.translatable("item.cubicdreams_fairy_companion.fairy_jar.tooltip").withStyle(gray));
    }

    private static String clock(long ticks) {
        long s = (ticks + 19) / 20;
        return s / 60 + ":" + String.format(java.util.Locale.ROOT, "%02d", s % 60);
    }
}
