package cubicdreams.fairycompanion.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.UUIDUtil;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 1.1.0: things a fairy borrowed when you granted her precious wish. They're kept here, in your player data, not on her, so
 * nothing can lose them (a despawn, an unloaded chunk, a restart); she gives each back at {@code returnAt} (overworld time).
 */
public record FairyBorrowed(List<Loan> loans) {
    public record Loan(UUID fairy, String name, String trait, ItemStack item, long returnAt, boolean waiting) {
        public Loan(UUID fairy, String name, String trait, ItemStack item, long returnAt) {
            this(fairy, name, trait, item, returnAt, false);
        }
        public Loan retry(long now) {
            return new Loan(fairy, name, trait, item, now + 600L, true);
        }
        public static final Codec<Loan> CODEC = RecordCodecBuilder.create(i -> i.group(
                UUIDUtil.CODEC.fieldOf("fairy").forGetter(Loan::fairy),
                Codec.STRING.optionalFieldOf("name", "").forGetter(Loan::name),
                Codec.STRING.optionalFieldOf("trait", "").forGetter(Loan::trait),
                ItemStack.CODEC.fieldOf("item").forGetter(Loan::item),
                Codec.LONG.fieldOf("returnAt").forGetter(Loan::returnAt),
                Codec.BOOL.optionalFieldOf("waiting", false).forGetter(Loan::waiting)
        ).apply(i, Loan::new));
    }

    public static final FairyBorrowed EMPTY = new FairyBorrowed(List.of());
    public static final Codec<FairyBorrowed> CODEC = RecordCodecBuilder.create(i -> i.group(
            Loan.CODEC.listOf().optionalFieldOf("loans", List.of()).forGetter(FairyBorrowed::loans)
    ).apply(i, FairyBorrowed::new));

    public FairyBorrowed { loans = List.copyOf(loans); }

    public FairyBorrowed with(Loan l) { List<Loan> n = new ArrayList<>(loans); n.add(l); return new FairyBorrowed(n); }
    public FairyBorrowed without(Loan l) { List<Loan> n = new ArrayList<>(loans); n.remove(l); return new FairyBorrowed(n); }
}
