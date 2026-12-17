package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.FairyData;
import cubicdreams.fairycompanion.data.FairyFarewells;
import cubicdreams.fairycompanion.data.FairyProfile;
import cubicdreams.fairycompanion.item.FairyKeepsakeItem;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 1.1.0 (): saying goodbye to a fairy, and meeting her again.
 * <ul>
 * <li>Goodbye (three clicks in the menu): she leaves the roster, and her whole profile is kept in {@link FairyFarewells}.
 * What she says and leaves grows with your days together: under {@link #MID_DAYS}, a flower; then a pressed-flower keepsake
 * and a memory; from {@link #LONG_DAYS}, a farewell circle, the keepsake, her favourite thing and a Fairy Locket.</li>
 * <li>Reunions, only for her former owner, about once a game week in the Overworld: a fly-by with a wave, or "HEY! It's
 * you!" (one click brings her home exactly as she was). When you start befriending a wild fairy while a reunion is due,
 * she may rush in instead.</li>
 * </ul>
 */
public final class FairyFarewell {
    private FairyFarewell() {}

    public static final int MID_DAYS = 3, LONG_DAYS = 30;
    /** A game week, and how far a reunion's time may vary around it. */
    static final long WEEK = 7 * 24000L;
    /** Test hook: reunions come every second while set. */
    public static volatile boolean FAST_FOR_TESTS = false;

    private static final Item[] FLOWERS = {Items.POPPY, Items.DANDELION, Items.CORNFLOWER, Items.OXEYE_DAISY, Items.ALLIUM,
            Items.AZURE_BLUET, Items.LILY_OF_THE_VALLEY, Items.PINK_TULIP, Items.BLUE_ORCHID};

    public static FairyFarewells of(ServerPlayer p) { return p.getData(FairyCompanion.FAREWELLS); }

    /** 0, 1 or 2: under 3 days, 3 to 29 days, 30 days or more. */
    public static int tier(long days) { return days >= LONG_DAYS ? 2 : days >= MID_DAYS ? 1 : 0; }

    /**
     * Says goodbye to this fairy. Refused (with a line) if she's your only fairy or away on a trip.
     * @return whether she left
 */
    public static boolean release(ServerPlayer p, UUID id) {
        FairyData d = p.getData(FairyCompanion.FAIRY_DATA);
        FairyProfile q = d.profile(id);
        if (q == null) return false;
        Component name = FairyManager.displayName(q.name());
        if (d.roster().size() < 2) { p.displayClientMessage(FairyVoice.msg(q.traitEnum(), "message.cubicdreams_fairy_companion.farewell_only", name), false); return false; }
        if (q.isAway()) { p.displayClientMessage(FairyVoice.msg(q.traitEnum(), "message.cubicdreams_fairy_companion.farewell_away", name), false); return false; }
        long days = Math.max(0, FairyMemories.days(p, q));
        int tier = tier(days);
        FairyEntity e = FairyManager.entityOf(p, id);
        Vec3 at = e != null ? e.position() : p.getEyePosition().add(p.getLookAngle().scale(1.5));
        List<ItemStack> gifts = gifts(p, q, tier, days);
        Component memory = tier >= 1 ? memory(q) : null;
        // she leaves first, so nothing can act on her any more; then she plays her goodbye as a visitor
        p.setData(FairyCompanion.FAIRY_DATA, d.withoutFairy(id));
        FairyFarewells f = of(p).with(q.withAway("", 0));
        if (f.nextReunion() == 0) f = f.withNext(nextTime(p));
        p.setData(FairyCompanion.FAREWELLS, f);
        FairyManager.ensure(p);
        WildFairyEntity.farewell(p, at, q, tier, gifts, memory);
        return true;
    }

    /** What she leaves you. */
    static List<ItemStack> gifts(ServerPlayer p, FairyProfile q, int tier, long days) {
        List<ItemStack> l = new ArrayList<>();
        if (tier == 0) { l.add(new ItemStack(FLOWERS[p.getRandom().nextInt(FLOWERS.length)])); return l; }
        l.add(FairyKeepsakeItem.of(FairyCompanion.PRESSED_FLOWER.get(), q.name(), q.trait(), days, q.color()));
        if (tier == 2) {
            ItemStack fav = favourite(q);
            if (!fav.isEmpty()) l.add(fav);
            l.add(FairyKeepsakeItem.of(FairyCompanion.FAIRY_LOCKET.get(), q.name(), q.trait(), days, q.color()));
        }
        return l;
    }

    private static ItemStack favourite(FairyProfile q) {
        String id = q.extra(FairyFavourite.KEY);
        ResourceLocation rl = id.isEmpty() ? null : ResourceLocation.tryParse(id);
        if (rl == null || !BuiltInRegistries.ITEM.containsKey(rl)) return ItemStack.EMPTY;
        return new ItemStack(BuiltInRegistries.ITEM.get(rl));
    }

    /** Where you met, if she knows. */
    @Nullable
    private static Component memory(FairyProfile q) {
        String biome = q.extra(FairyMemories.MET_BIOME);
        return biome.isEmpty() ? null : Component.translatable(biome);
    }

    /** Into your inventory, or at your feet. */
    static void give(ServerPlayer p, ItemStack s) {
        ItemStack c = s.copy();
        if (!p.getInventory().add(c)) p.drop(c, false);
    }

    private static long nextTime(ServerPlayer p) {
        long now = p.server.overworld().getGameTime();
        return now + (long) (WEEK * (0.7 + p.getRandom().nextDouble() * 0.6));
    }

    /** Called every second: a reunion when one is due and the moment fits (Overworld, sky above, no monster after you). */
    public static void tickSecond(ServerPlayer p) {
        FairyFarewells f = of(p);
        if (f.released().isEmpty()) return;
        long now = p.server.overworld().getGameTime();
        if (!FAST_FOR_TESTS && now < f.nextReunion()) return;
        if (!fits(p)) return;
        FairyProfile q = f.released().get(p.getRandom().nextInt(f.released().size()));
        p.setData(FairyCompanion.FAREWELLS, f.withNext(nextTime(p)));
        WildFairyEntity.reunion(p, q, p.getRandom().nextBoolean() ? WildFairyEntity.FLYBY : WildFairyEntity.HEY);
    }

    static boolean fits(ServerPlayer p) {
        if (p.level().dimension() != Level.OVERWORLD || p.isSpectator() || p.isSleeping() || p.isUnderWater()) return false;
        if (!FAST_FOR_TESTS && !p.level().canSeeSky(p.blockPosition().above())) return false;
        return p.level().getEntitiesOfClass(net.minecraft.world.entity.Mob.class, p.getBoundingBox().inflate(16), m -> m.isAlive() && FairyManager.isHostileTo(m, p)).isEmpty();
    }

    /**
     * You start befriending a wild fairy: if a reunion is due within two game days, one in two times a fairy you said goodbye
     * to rushes in first ("Wait! It's me!").
 */
    static void befriending(ServerPlayer p) {
        FairyFarewells f = of(p);
        if (f.released().isEmpty() || p.level().dimension() != Level.OVERWORLD) return;
        long now = p.server.overworld().getGameTime();
        if (!FAST_FOR_TESTS && (now < f.nextReunion() - 2 * 24000L || p.getRandom().nextBoolean())) return;
        FairyProfile q = f.released().get(p.getRandom().nextInt(f.released().size()));
        p.setData(FairyCompanion.FAREWELLS, f.withNext(nextTime(p)));
        WildFairyEntity.reunion(p, q, WildFairyEntity.GROUP);
    }

    /** One click on her at a reunion: she comes home exactly as she was, if there's room. */
    public static boolean rejoin(ServerPlayer p, UUID id) {
        FairyFarewells f = of(p);
        FairyProfile q = f.find(id);
        if (q == null) return true; // already back (another click): just let her go
        FairyData d = p.getData(FairyCompanion.FAIRY_DATA);
        Component name = FairyManager.displayName(q.name());
        if (d.roster().size() >= FairyData.MAX_ROSTER) {
            p.displayClientMessage(FairyVoice.msg(q.traitEnum(), "message.cubicdreams_fairy_companion.reunion_full", name, FairyData.MAX_ROSTER), false);
            return false;
        }
        p.setData(FairyCompanion.FAREWELLS, f.without(id));
        boolean first = d.firstProfile() == null;
        d = d.withNewFairy(q);
        if (first) d = d.withSummoned(true);
        else if (d.chosenIds().size() < FairyData.maxOut()) d = d.withOut(q.id(), true);
        p.setData(FairyCompanion.FAIRY_DATA, d);
        FairyManager.ensure(p);
        p.displayClientMessage(FairyVoice.msg(q.traitEnum(), "message.cubicdreams_fairy_companion.reunion_home", name), false);
        p.playNotifySound(FairyCompanion.SOUND_TUNE_BEFRIEND.get(), SoundSource.NEUTRAL, 1.0F, 1.0F);
        FairyEntity e = FairyManager.entityOf(p, q.id());
        if (e != null) e.react(FairyEntity.Reaction.LEVEL_UP);
        return true;
    }

    /** While you carry a Fairy Locket, a wild fairy needs one wish fewer (at least one). */
    public static int locketWishes(net.minecraft.world.entity.player.Player p, int wishes) {
        boolean has = p.getInventory().hasAnyMatching(s -> s.is(FairyCompanion.FAIRY_LOCKET.get()));
        return has ? Math.max(1, wishes - 1) : wishes;
    }
}
