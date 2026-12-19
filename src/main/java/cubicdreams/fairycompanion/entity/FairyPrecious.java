package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.FairyBorrowed;
import cubicdreams.fairycompanion.data.FairyProfile;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;

import javax.annotation.Nullable;

/**
 * 1.1.0 (): a wild fairy you start
 * befriending may make a precious wish for one of your best things. Give it and she's yours at once; she only borrows it
 * and gives it back about a game day later. Showing it to her for 3 seconds counts as two wishes.
 */
public final class FairyPrecious {
    private FairyPrecious() {}

    /** How long she borrows it (a game day), and how long the wish stands (a minute). */
    public static final long LOAN = 24000L;
    public static final int WISH_TICKS = 1200, SHOW_TICKS = 60;

    /** Your most precious thing (worn, on your hotbar or in your inventory), or empty: enchanted, rare or very durable. */
    public static ItemStack pick(Player p) {
        ItemStack best = ItemStack.EMPTY;
        int bestScore = 0;
        for (ItemStack s : p.getInventory().items) { int sc = score(s); if (sc > bestScore) { bestScore = sc; best = s; } }
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (slot.getType() == EquipmentSlot.Type.ANIMAL_ARMOR) continue;
            ItemStack s = p.getItemBySlot(slot);
            int sc = score(s);
            if (sc > bestScore) { bestScore = sc; best = s; }
        }
        return best;
    }

    /** 0 for anything she wouldn't call precious. */
    public static int score(ItemStack s) {
        if (s.isEmpty() || s.getMaxStackSize() > 1 || FairyWishes.isIron(s) || FairyWishes.handsOff(s)) return 0;
        if (s.getItem().getDescriptionId().startsWith("item.cubicdreams_fairy_companion") || s.getItem().getDescriptionId().startsWith("block.cubicdreams_fairy_companion")) return 0;
        int sc = 0;
        if (s.isEnchanted()) sc += 4 + s.getEnchantments().size();
        Rarity r = s.getRarity();
        if (r == Rarity.RARE) sc += 4; else if (r == Rarity.EPIC) sc += 6; else if (r == Rarity.UNCOMMON) sc += 1;
        if (s.getMaxDamage() >= 1500) sc += 3; // diamond and better tools, paxels
        return sc >= 3 ? sc : 0;
    }

    public static boolean matches(ItemStack held, ItemStack wish) {
        return !held.isEmpty() && !wish.isEmpty() && ItemStack.isSameItemSameComponents(held, wish);
    }

    /** Holding it, or wearing it. */
    public static boolean showing(Player p, ItemStack wish) {
        if (matches(p.getMainHandItem(), wish) || matches(p.getOffhandItem(), wish)) return true;
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET})
            if (matches(p.getItemBySlot(slot), wish)) return true;
        return false;
    }

    /** She borrows it: kept in your player data until she gives it back. */
    public static void lend(ServerPlayer p, ItemStack item, @Nullable FairyProfile who) {
        long back = p.server.overworld().getGameTime() + LOAN;
        var loan = new FairyBorrowed.Loan(who == null ? new java.util.UUID(0, 0) : who.id(), who == null ? "" : who.name(),
                who == null ? "" : who.trait(), item.copy(), back);
        p.setData(FairyCompanion.BORROWED, p.getData(FairyCompanion.BORROWED).with(loan));
    }

    /** Every second: anything due comes back, with a line from her. */
    public static void tickSecond(ServerPlayer p) {
        FairyBorrowed b = p.getData(FairyCompanion.BORROWED);
        if (b.loans().isEmpty()) return;
        long now = p.server.overworld().getGameTime();
        for (FairyBorrowed.Loan l : b.loans()) {
            if (now < l.returnAt()) continue;
            FairyProfile q = p.getData(FairyCompanion.FAIRY_DATA).profile(l.fairy());
            Component name = FairyManager.displayName(q != null ? q.name() : l.name());
            FairyProfile.Trait t = q == null ? null : q.traitEnum();
            // Precious wishes borrow one unstackable item. Reserve a real slot even in Creative,
            // where Inventory.add can report success by discarding an item when full.
            int slot = p.getInventory().getFreeSlot();
            b = b.without(l);
            if (slot < 0) {
                b = b.with(l.retry(now));
                p.setData(FairyCompanion.BORROWED, b);
                if (!l.waiting()) {
                    String trait = t == null ? l.trait() : t.key();
                    if (trait.isEmpty()) trait = "diligent";
                    p.displayClientMessage(Component.translatable("message.cubicdreams_fairy_companion.loan_wait." + trait, name), false);
                }
                continue;
            }
            p.getInventory().setItem(slot, l.item().copy());
            p.getInventory().setChanged();
            p.setData(FairyCompanion.BORROWED, b);
            p.displayClientMessage(FairyVoice.msg(t, "message.cubicdreams_fairy_companion.precious_return", name, l.item().getHoverName()), false);
            p.playNotifySound(FairyCompanion.SOUND_HAPPY.get(), SoundSource.NEUTRAL, 0.8F, 1.4F);
            FairyEntity e = q == null ? null : FairyManager.entityOf(p, q.id());
            if (e != null) e.react(FairyEntity.Reaction.LEVEL_UP);
        }
    }
}
