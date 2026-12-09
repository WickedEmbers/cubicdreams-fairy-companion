package cubicdreams.fairycompanion.client;

import cubicdreams.fairycompanion.FairyCompanion;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.BookViewScreen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** 0.34.0: opens the fairy guide in the vanilla book screen, with the pages of the language you play in. */
public final class ClientGuide {
    private ClientGuide() {}

    private static final String PAGE = cubicdreams.fairycompanion.item.FairyGuideItem.PAGE;

    public static void open() {
        String version = net.neoforged.fml.ModList.get().getModContainerById(FairyCompanion.MODID)
                .map(c -> c.getModInfo().getVersion().toString()).orElse("");
        List<Component> pages = new ArrayList<>();
        for (int i = 1; I18n.exists(PAGE + i); i++) pages.add(Component.translatable(PAGE + i, version));
        Minecraft.getInstance().setScreen(new BookViewScreen(new BookViewScreen.BookAccess(pages)));
    }
}
