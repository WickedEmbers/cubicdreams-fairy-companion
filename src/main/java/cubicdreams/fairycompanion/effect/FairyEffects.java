package cubicdreams.fairycompanion.effect;

import cubicdreams.fairycompanion.FairyCompanion;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * The mod's own effects. Only {@link #BLESSING} is ever shown: it is the one icon for everything fairies give you
 *; the real effects under it are added hidden ({@link FairyBlessing}).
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

    private FairyEffects() {}

    public static void register(IEventBus modBus) { EFFECTS.register(modBus); }

    /** MobEffect's constructor is protected. */
    private static final class Plain extends MobEffect {
        Plain(MobEffectCategory category, int color) { super(category, color); }
    }
}
