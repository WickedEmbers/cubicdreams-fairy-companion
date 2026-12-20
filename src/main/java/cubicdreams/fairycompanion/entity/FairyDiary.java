package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.Config;
import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.FairyProfile;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.WrittenBookContent;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/**
 * Her diary (0.30.0, B3): short entries about what you've been through together, kept in her profile (the last
 * {@link #MAX} entries). "Copy diary" on her Fairy tab turns a book and quill from your inventory into a written book. The
 * book's text is written out in full when it's copied, so it stays readable without the mod. Off with {@code bond.diary}.
 * <p>An entry is stored as {@code day|kind|arg|arg...}; an argument starting with '#' is a translation key.
 */
public final class FairyDiary {
    private FairyDiary() {}

    public static final String KEY = "diary";
    public static final int MAX = 60;
    /** Kinds of entries, each with its line {@code diary.cubicdreams_fairy_companion.<kind>}. */
    public static final List<String> KINDS = List.of("met", "met_plain", "start", "milestone", "boss", "death", "death_mob", "dream", "date", "best_friend", "rival", "seek", "adventure", "shared", "bells", "tale", "duet_guard", "duet_haven", "duet_pincer", "duet_picnic", "duet_embers", "beloved", "rekindled", "favourite_game");
    /** Characters per page, entries per page and pages at most (a written book holds 100). */
    static final int PAGE_CHARS = 230, PAGE_ENTRIES = 3, PAGES = 100;

    public static List<String> entries(FairyProfile q) {
        String s = q.extra(KEY);
        return s.isEmpty() ? List.of() : Arrays.asList(s.split("\n"));
    }

    /** Writes an entry for this fairy (today's day of your friendship); keeps the last {@link #MAX}. */
    public static void add(ServerPlayer p, UUID id, String kind, String... args) {
        if (!Config.DIARY.get()) return;
        FairyProfile q = p.getData(FairyCompanion.FAIRY_DATA).profile(id);
        if (q == null) return;
        StringBuilder e = new StringBuilder().append(Math.max(0, FairyMemories.days(p, q))).append('|').append(kind);
        for (String a : args) e.append('|').append(a.replace("|", "/").replace("\n", " "));
        List<String> l = new ArrayList<>(entries(q));
        if (l.isEmpty() && !kind.startsWith("met") && !kind.equals("start"))
            l.add(Math.max(0, FairyMemories.days(p, q)) + "|start"); // an older fairy starts her diary now
        l.add(e.toString());
        while (l.size() > MAX) l.remove(l.get(0).matches("\\d+\\|(met|met_plain|start)(\\|.*)?") ? 1 : 0); // keep the first page: how you met (or when she started)
        String v = String.join("\n", l);
        FairyManager.updateFairy(p, id, x -> x.withExtra(KEY, v));
    }

    /** One entry as text: "Day N: ..." in the server's language. */
    public static String text(String entry) {
        String[] f = entry.split("\\|", -1);
        if (f.length < 2) return entry;
        Object[] args = new Object[f.length - 2];
        for (int i = 2; i < f.length; i++) args[i - 2] = f[i].startsWith("#") ? Component.translatable(f[i].substring(1)) : Component.literal(f[i]);
        Component body = Component.translatable("diary.cubicdreams_fairy_companion." + f[1], args);
        return Component.translatable("diary.cubicdreams_fairy_companion.day", f[0], body).getString();
    }

    /** The book's pages: a title page, then the entries, a few to a page. */
    public static List<String> pages(FairyProfile q) {
        List<String> pages = new ArrayList<>();
        pages.add(Component.translatable("diary.cubicdreams_fairy_companion.cover", FairyManager.displayName(q.name())).getString());
        StringBuilder page = new StringBuilder();
        int n = 0;
        for (String e : entries(q)) {
            String t = text(e);
            if (n > 0 && (n >= PAGE_ENTRIES || page.length() + t.length() + 2 > PAGE_CHARS)) { pages.add(page.toString()); page.setLength(0); n = 0; }
            if (n > 0) page.append("\n\n");
            page.append(t);
            n++;
        }
        if (n > 0) pages.add(page.toString());
        return pages.size() > PAGES ? pages.subList(pages.size() - PAGES, pages.size()) : pages;
    }

    /** Copy diary: a book and quill from your inventory becomes her diary. @return the message to show. */
    public static Component copy(ServerPlayer p, FairyProfile q) {
        if (!Config.DIARY.get()) return Component.empty();
        if (entries(q).isEmpty()) return FairyVoice.msg(q.traitEnum(), "message.cubicdreams_fairy_companion.diary_empty", FairyManager.displayName(q.name()));
        var inv = p.getInventory();
        int slot = inv.getSelected().is(Items.WRITABLE_BOOK) ? inv.selected : -1;
        for (int i = 0; i < inv.getContainerSize() && slot < 0; i++) if (inv.getItem(i).is(Items.WRITABLE_BOOK)) slot = i;
        if (slot < 0) return FairyVoice.msg(q.traitEnum(), "message.cubicdreams_fairy_companion.diary_no_book", FairyManager.displayName(q.name()));
        ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
        String title = Component.translatable("diary.cubicdreams_fairy_companion.title", FairyManager.displayName(q.name())).getString();
        if (title.length() > WrittenBookContent.TITLE_MAX_LENGTH) title = title.substring(0, WrittenBookContent.TITLE_MAX_LENGTH);
        List<Filterable<Component>> pages = pages(q).stream().map(s -> Filterable.passThrough((Component) Component.literal(s))).toList();
        book.set(DataComponents.WRITTEN_BOOK_CONTENT, new WrittenBookContent(Filterable.passThrough(title),
                FairyManager.displayName(q.name()).getString(), 0, pages, true));
        inv.getItem(slot).shrink(1);
        if (inv.getItem(slot).isEmpty()) inv.setItem(slot, book);
        else if (!inv.add(book)) p.drop(book, false);
        return FairyVoice.msg(q.traitEnum(), "message.cubicdreams_fairy_companion.diary_copied", FairyManager.displayName(q.name()));
    }
}
