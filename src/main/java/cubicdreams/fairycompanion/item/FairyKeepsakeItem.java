package cubicdreams.fairycompanion.item;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;

import java.util.List;

/**
 * 1.1.0 (): what a fairy leaves when you say goodbye. The pressed flower remembers
 * her name, trait and the days you spent together; the Fairy Locket (30 days or more) does too, and while you carry it a
 * wild fairy needs one wish fewer before she befriends you.
 */
public class FairyKeepsakeItem extends Item {
    private final boolean locket;

    public FairyKeepsakeItem(Properties props, boolean locket) { super(props); this.locket = locket; }

    public boolean isLocket() { return locket; }

    /** A keepsake (or locket) for this fairy. */
    public static ItemStack of(Item item, String name, String trait, long days, int color) {
        ItemStack s = new ItemStack(item);
        CompoundTag t = new CompoundTag();
        t.putString("Fairy", name);
        t.putString("Trait", trait);
        t.putLong("Days", days);
        t.putInt("Color", color);
        s.set(DataComponents.CUSTOM_DATA, CustomData.of(t));
        return s;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tooltip, TooltipFlag flag) {
        CompoundTag t = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        String base = "item.cubicdreams_fairy_companion." + (locket ? "fairy_locket" : "pressed_flower");
        if (t.contains("Fairy")) {
            String name = t.getString("Fairy");
            Component who = name.isEmpty() ? Component.translatable("entity.cubicdreams_fairy_companion.fairy") : Component.literal(name);
            int color = t.getInt("Color") & 0xFFFFFF;
            tooltip.add(Component.translatable(base + ".who", who.copy().withStyle(s -> s.withColor(color == 0 ? 0xFFFFFF : color)),
                    Component.translatable("trait.cubicdreams_fairy_companion." + t.getString("Trait"))).withStyle(ChatFormatting.GRAY));
            long d = t.getLong("Days");
            tooltip.add(Component.translatable(d == 1 ? base + ".day" : base + ".days", d).withStyle(ChatFormatting.GRAY));
        }
        tooltip.add(Component.translatable(base + ".tooltip").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
    }
}
