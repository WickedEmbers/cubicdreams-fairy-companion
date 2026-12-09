package cubicdreams.fairycompanion.effect;

import cubicdreams.fairycompanion.FairyCompanion;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * The mod's own effects. 0.24.0 (each ability its own effect, not one bundle): every vanilla effect a fairy gives you
 * is added hidden, together with a visible <em>fairy mark</em> of the same length, named for the ability ("Fairy Night
 * Vision") and drawn as the vanilla icon inside a fairy frame (client: FairyEffectIcons). Steady and Ethereal show
 * themselves. {@link #BLESSING} is no longer given; it stays registered so worlds that still have it load.
 */
public final class FairyEffects {
    private static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(Registries.MOB_EFFECT, FairyCompanion.MODID);

    /** Fairy's Blessing: shown while any fairy-given effect lasts; its tooltip lists them. Does nothing itself. */
    public static final DeferredHolder<MobEffect, MobEffect> BLESSING = EFFECTS.register("blessing",
            () -> new Plain(MobEffectCategory.BENEFICIAL, 0xF7B6E8));
    /** Petal ward's steadiness (Healing 3+): knockback resistance; from level II also halves explosion damage (FairyBlessing). */
    public static final DeferredHolder<MobEffect, MobEffect> STEADY = EFFECTS.register("steady",
            () -> new Plain(MobEffectCategory.BENEFICIAL, 0xF9C8D8)
                    .addAttributeModifier(Attributes.KNOCKBACK_RESISTANCE, FairyCompanion.id("effect.steady"), 0.35, AttributeModifier.Operation.ADD_VALUE));
    /** Rekindle's ethereal state: monsters can't see or hurt you; acting ends it (FairyBlessing). */
    public static final DeferredHolder<MobEffect, MobEffect> ETHEREAL = EFFECTS.register("ethereal",
            () -> new Plain(MobEffectCategory.BENEFICIAL, 0xE8F4FF));

    /** Hex's armour break (Combat 4), put on monsters: a third less armour while it lasts. */
    public static final DeferredHolder<MobEffect, MobEffect> BRITTLE = EFFECTS.register("brittle",
            () -> new Plain(MobEffectCategory.HARMFUL, 0x8A8F99)
                    .addAttributeModifier(Attributes.ARMOR, FairyCompanion.id("effect.brittle"), -0.33, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));

    /**
     * 0.33.0: the shun after breaking a natural heart stone, shown as two effects with a countdown. They only show the
     * state, which FairyShun keeps (and puts back if milk or death took the icon away): Fairy Wrath for the minute the wild
     * fairies fight you, Shunned by Fairies for the whole shun (15 minutes by default). Milk doesn't cure them.
 */
    public static final DeferredHolder<MobEffect, MobEffect> FAIRY_WRATH = EFFECTS.register("fairy_wrath", () -> new Shown(0xE0506E));
    public static final DeferredHolder<MobEffect, MobEffect> SHUNNED = EFFECTS.register("shunned", () -> new Shown(0xB8AECB));

    /** The visible mark for each vanilla effect a fairy gives (does nothing itself; the hidden vanilla effect does the work). */
    public static final java.util.Map<Holder<MobEffect>, DeferredHolder<MobEffect, MobEffect>> MARKS = new java.util.LinkedHashMap<>();
    public static final DeferredHolder<MobEffect, MobEffect> FAIRY_NIGHT_VISION = mark("fairy_night_vision", net.minecraft.world.effect.MobEffects.NIGHT_VISION, 0xB8C8FF);
    public static final DeferredHolder<MobEffect, MobEffect> FAIRY_FEATHERFALL = mark("fairy_featherfall", net.minecraft.world.effect.MobEffects.SLOW_FALLING, 0xF7F0E0);
    public static final DeferredHolder<MobEffect, MobEffect> FAIRY_FIRE_WARD = mark("fairy_fire_ward", net.minecraft.world.effect.MobEffects.FIRE_RESISTANCE, 0xFFB070);
    public static final DeferredHolder<MobEffect, MobEffect> FAIRY_AIR = mark("fairy_air", net.minecraft.world.effect.MobEffects.WATER_BREATHING, 0x9FE0FF);
    public static final DeferredHolder<MobEffect, MobEffect> FAIRY_WARD = mark("fairy_ward", net.minecraft.world.effect.MobEffects.DAMAGE_RESISTANCE, 0xF9C8D8);
    public static final DeferredHolder<MobEffect, MobEffect> FAIRY_HEARTS = mark("fairy_hearts", net.minecraft.world.effect.MobEffects.ABSORPTION, 0xFFD86B);
    public static final DeferredHolder<MobEffect, MobEffect> FAIRY_BLOOM = mark("fairy_bloom", net.minecraft.world.effect.MobEffects.REGENERATION, 0xF7A0C8);

    private static DeferredHolder<MobEffect, MobEffect> mark(String name, Holder<MobEffect> base, int color) {
        DeferredHolder<MobEffect, MobEffect> h = EFFECTS.register(name, () -> new Plain(MobEffectCategory.BENEFICIAL, color));
        MARKS.put(base, h);
        return h;
    }

    /** The vanilla effect a mark stands for (client: drawn inside the frame), or null. */
    @javax.annotation.Nullable
    public static Holder<MobEffect> baseOf(MobEffect mark) {
        for (var e : MARKS.entrySet()) if (e.getValue().get() == mark) return e.getKey();
        return null;
    }

    /** The mark for a vanilla effect, or null when it has none. */
    @javax.annotation.Nullable
    public static Holder<MobEffect> markFor(Holder<MobEffect> base) {
        for (var e : MARKS.entrySet()) if (e.getKey().value() == base.value()) return e.getValue();
        return null;
    }

    private FairyEffects() {}



    public static void register(IEventBus modBus) { EFFECTS.register(modBus); }

    /** A harmful effect that only shows a state; nothing cures it but time. */
    private static final class Shown extends MobEffect {
        Shown(int color) { super(MobEffectCategory.HARMFUL, color); }
        @Override public void fillEffectCures(java.util.Set<net.neoforged.neoforge.common.EffectCure> cures, net.minecraft.world.effect.MobEffectInstance i) {}
    }

    /** MobEffect's constructor is protected. */
    private static final class Plain extends MobEffect {
        Plain(MobEffectCategory category, int color) { super(category, color); }
    }
}
