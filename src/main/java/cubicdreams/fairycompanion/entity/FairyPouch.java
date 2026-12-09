package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.Config;
import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.FairyProfile;
import cubicdreams.fairycompanion.net.ChatterPayload;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 0.33.0: her snack pouch. Three slots of up to {@link #SLOT_SIZE} treats each (flowers, berries, sweets, fruit,
 * seeds: anything {@link FairyEntity#isTreat} takes), for her own snacks only. Sneak + right-click her with a treat to fill
 * it; when her sparkle runs low she nibbles one (at most every 30 s). 0.38.0 (review): the pouch refills **sparkle
 * only**, never happiness: happiness has to come from you. The Snack pouch button on her Fairy tab gives them all back. Kept in her profile as {@code extra "pouch"}: "id*count|id*count".
 */
public final class FairyPouch {
    private FairyPouch() {}

    public static final int SLOTS = 3, SLOT_SIZE = 16;
    private static final String KEY = "pouch";
    /** Ticks between snacks from the pouch. */
    public static final int SNACK_TICKS = 600;

    public static List<ItemStack> read(FairyProfile f) {
        List<ItemStack> out = new ArrayList<>();
        for (String part : f.extra(KEY).split("\\|")) {
            int star = part.lastIndexOf('*');
            if (star <= 0) continue;
            var rl = ResourceLocation.tryParse(part.substring(0, star));
            if (rl == null || !BuiltInRegistries.ITEM.containsKey(rl)) continue;
            try { out.add(new ItemStack(BuiltInRegistries.ITEM.get(rl), Math.max(1, Math.min(SLOT_SIZE, Integer.parseInt(part.substring(star + 1)))))); }
            catch (NumberFormatException ignored) { /* a broken entry is dropped */ }
        }
        return out;
    }

    static String write(List<ItemStack> l) {
        StringBuilder b = new StringBuilder();
        for (ItemStack s : l) if (!s.isEmpty()) b.append(b.isEmpty() ? "" : "|").append(BuiltInRegistries.ITEM.getKey(s.getItem())).append('*').append(s.getCount());
        return b.toString();
    }

    public static int count(FairyProfile f) { return read(f).stream().mapToInt(ItemStack::getCount).sum(); }

    /** For the menu: "id*count" per slot, tab-separated. */
    public static String line(FairyProfile f) { return f.extra(KEY).replace('|', '\t'); }

    /** Puts as many of the held treats as fit into her pouch. False if it isn't a treat (so the click does something else). */
    public static boolean fill(ServerPlayer p, FairyEntity e, ItemStack held) {
        if (!FairyEntity.isTreat(held) || held.is(Items.HONEY_BOTTLE)) return false; // a bottle in a pouch: no
        FairyProfile f = p.getData(FairyCompanion.FAIRY_DATA).profile(e.getProfileId());
        if (f == null) return false;
        List<ItemStack> l = read(f);
        int moved = 0;
        for (ItemStack s : l) {
            if (!ItemStack.isSameItem(s, held)) continue;
            int n = Math.min(SLOT_SIZE - s.getCount(), held.getCount() - moved);
            s.grow(n); moved += n;
        }
        if (moved < held.getCount() && l.size() < SLOTS) {
            int n = Math.min(SLOT_SIZE, held.getCount() - moved);
            l.add(held.copyWithCount(n)); moved += n;
        }
        if (moved == 0) { say(e, FairyVoice.msg(e, "message.cubicdreams_fairy_companion.pouch_full")); return true; }
        var name = held.getHoverName();
        held.consume(moved, p);
        FairyManager.updateFairy(p, f.id(), q -> q.withExtra(KEY, write(l)));
        e.playSound(FairyCompanion.SOUND_HAPPY.get(), 0.5F, 1.5F);
        say(e, FairyVoice.msg(e, "message.cubicdreams_fairy_companion.pouch_in", name, moved));
        return true;
    }

    /** Once a second: a fairy out whose sparkle is low nibbles a snack from her pouch (0.38.0: sparkle only). */
    public static void tickSecond(ServerPlayer p) {
        long now = p.server.overworld().getGameTime();
        for (FairyEntity e : FairyManager.all(p)) {
            FairyProfile f = p.getData(FairyCompanion.FAIRY_DATA).profile(e.getProfileId());
            if (f == null || f.extra(KEY).isEmpty() || !f.ready("pouchsnack", now)) continue;
            if (f.sparkleFraction() >= 0.4F) continue;
            List<ItemStack> l = read(f);
            if (l.isEmpty()) continue;
            ItemStack one = l.get(0).copyWithCount(1);
            l.get(0).shrink(1);
            if (l.get(0).isEmpty()) l.remove(0);
            FairyManager.updateFairy(p, f.id(), q -> q.withExtra(KEY, write(l)).withTimer("pouchsnack", now + SNACK_TICKS)
                    .withSparkle((float) (q.currentSparkle() + Config.SPARKLE_TREAT.get())));
            e.snackFx();
            say(e, FairyVoice.msg(e, "message.cubicdreams_fairy_companion.pouch_snack", one.getHoverName()));
        }
    }

    /** The Snack pouch button: every treat back to you (what doesn't fit drops at your feet). */
    public static void giveBack(ServerPlayer p, UUID fairy) {
        FairyProfile f = p.getData(FairyCompanion.FAIRY_DATA).profile(fairy);
        if (f == null) return;
        List<ItemStack> l = read(f);
        if (l.isEmpty()) return;
        FairyManager.updateFairy(p, fairy, q -> q.withExtra(KEY, ""));
        for (ItemStack s : l) if (!p.getInventory().add(s)) p.drop(s, false);
    }

    private static void say(FairyEntity e, net.minecraft.network.chat.Component line) { ChatterPayload.send(e, line, 80); }
}
