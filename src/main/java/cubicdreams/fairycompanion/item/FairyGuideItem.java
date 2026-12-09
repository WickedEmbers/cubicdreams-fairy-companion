package cubicdreams.fairycompanion.item;

import cubicdreams.fairycompanion.FairyCompanion;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * 0.34.0: "A Fairy's Guide to Fairies", written by Pipwhistle, a fairy. Use it to read it in the vanilla book screen.
 * The pages are language keys (book.cubicdreams_fairy_companion.guide.page.N, built from tools/guide/guide_en.txt), read when the book
 * opens, so every copy shows the guide of the mod version you're running. A natural or built circle gives it once per
 * player, the first time they step into its sanctuary; a book and a Fairy Treat craft another.
 */
public class FairyGuideItem extends Item {
    /** The page keys: PAGE + 1, PAGE + 2 and so on, without gaps. */
    public static final String PAGE = "book.cubicdreams_fairy_companion.guide.page.";

    public FairyGuideItem(Properties props) { super(props); }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (level.isClientSide) cubicdreams.fairycompanion.client.ClientGuide.open();
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
    }

    /** The first time a player steps into a fairy circle: a circle fairy hands them the guide (once, ever, per player). */
    public static boolean giveOnce(ServerPlayer p) {
        if (!cubicdreams.fairycompanion.Config.GUIDE_FROM_CIRCLE.get() || p.getData(FairyCompanion.GOT_GUIDE)) return false;
        p.setData(FairyCompanion.GOT_GUIDE, true);
        ItemStack book = new ItemStack(FairyCompanion.FAIRY_GUIDE.get());
        if (!p.getInventory().add(book)) p.drop(book, false);
        p.level().playSound(null, p.blockPosition(), FairyCompanion.SOUND_ATTENTION.get(), SoundSource.PLAYERS, 1.0F, 1.0F);
        cubicdreams.fairycompanion.entity.FairyFx.particles(p.serverLevel(), net.minecraft.core.particles.ParticleTypes.END_ROD,
                p.getX(), p.getY() + 1.2, p.getZ(), 12, 0.4, 0.4, 0.4, 0.02);
        p.displayClientMessage(cubicdreams.fairycompanion.entity.FairyVoice.msg("message.cubicdreams_fairy_companion.guide_given"), false);
        return true;
    }
}
