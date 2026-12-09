package cubicdreams.fairycompanion.compat;

import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.FairyProfile;
import cubicdreams.fairycompanion.entity.FairyEntity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import snownee.jade.api.EntityAccessor;
import snownee.jade.api.IEntityComponentProvider;
import snownee.jade.api.IServerDataProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaCommonRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.WailaPlugin;
import snownee.jade.api.config.IPluginConfig;

/**
 * Jade link, built against Jade 15.10.6 (ATM10 8.6): looking at a fairy shows her trait, happiness and sparkle.
 * Jade finds this class by its annotation and only when it's installed; nothing else in the mod refers to it.
 */
@WailaPlugin(FairyCompanion.MODID)
public class JadeLink implements IWailaPlugin {
    static final ResourceLocation UID = FairyCompanion.id("fairy");

    @Override public void register(IWailaCommonRegistration r) { r.registerEntityDataProvider(Provider.INSTANCE, FairyEntity.class); }

    @Override public void registerClient(IWailaClientRegistration r) {
        r.registerEntityComponent(Provider.INSTANCE, FairyEntity.class);
        r.registerEntityComponent(Wild.INSTANCE, cubicdreams.fairycompanion.entity.WildFairyEntity.class);
    }

    /** 0.31.0 (W1): a wild fairy's trait and what it means for befriending her (synced with the entity, no server data). */
    enum Wild implements IEntityComponentProvider {
        INSTANCE;
        @Override public ResourceLocation getUid() { return FairyCompanion.id("wild_fairy"); }
        @Override
        public void appendTooltip(ITooltip tip, EntityAccessor a, IPluginConfig config) {
            if (!(a.getEntity() instanceof cubicdreams.fairycompanion.entity.WildFairyEntity w) || !w.isFree() || !cubicdreams.fairycompanion.Config.WILD_TRAITS.get()) return;
            var t = w.shownTrait();
            if (t == null) return;
            tip.add(Component.translatable("jade.cubicdreams_fairy_companion.trait", Component.translatable("trait.cubicdreams_fairy_companion." + t.key())));
            tip.add(Component.translatable("wild_trait.cubicdreams_fairy_companion." + t.key()).withStyle(net.minecraft.ChatFormatting.GRAY));
        }
    }

    enum Provider implements IEntityComponentProvider, IServerDataProvider<EntityAccessor> {
        INSTANCE;

        @Override public ResourceLocation getUid() { return UID; }

        @Override
        public void appendServerData(CompoundTag tag, EntityAccessor a) {
            if (!(a.getEntity() instanceof FairyEntity f) || !(f.getOwner() instanceof ServerPlayer owner)) return;
            FairyProfile q = owner.getData(FairyCompanion.FAIRY_DATA).profile(f.getProfileId());
            if (q == null) return;
            tag.putString("fc_trait", q.trait());
            if (cubicdreams.fairycompanion.entity.FairyKnacks.active(q)) tag.putBoolean("fc_knack", true); // 0.38.0
            tag.putInt("fc_happy", q.happiness());
            tag.putInt("fc_sparkle", Math.round(q.currentSparkle()));
            tag.putInt("fc_sparkle_max", Math.round(q.maxSparkle()));
            if (cubicdreams.fairycompanion.entity.FairyFavourite.on()) tag.putString("fc_fav", q.extra(cubicdreams.fairycompanion.entity.FairyFavourite.KEY));
        }

        @Override
        public void appendTooltip(ITooltip tip, EntityAccessor a, IPluginConfig config) {
            CompoundTag t = a.getServerData();
            if (!t.contains("fc_happy")) return;
            tip.add(Component.translatable("jade.cubicdreams_fairy_companion.trait", Component.translatable("trait.cubicdreams_fairy_companion." + t.getString("fc_trait"))));
            if (t.getBoolean("fc_knack")) tip.add(Component.translatable("jade.cubicdreams_fairy_companion.knack",
                    Component.translatable("knack.cubicdreams_fairy_companion." + t.getString("fc_trait"))).withStyle(net.minecraft.ChatFormatting.GRAY));
            tip.add(Component.translatable("jade.cubicdreams_fairy_companion.happiness", t.getInt("fc_happy")));
            tip.add(Component.translatable("jade.cubicdreams_fairy_companion.sparkle", t.getInt("fc_sparkle"), t.getInt("fc_sparkle_max")));
            Component fav = cubicdreams.fairycompanion.entity.FairyFavourite.name(t.getString("fc_fav")); // 0.27.0
            if (!fav.getString().isEmpty()) tip.add(Component.translatable("jade.cubicdreams_fairy_companion.favourite", fav));
        }
    }
}
