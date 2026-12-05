package cubicdreams.fairycompanion.net;

import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.FairyData;
import cubicdreams.fairycompanion.data.FairyProfile;
import cubicdreams.fairycompanion.data.FairyTree;
import cubicdreams.fairycompanion.entity.FairyEntity;
import cubicdreams.fairycompanion.entity.FairyManager;
import io.netty.buffer.ByteBuf;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

/**
 * Client to server: something done in the menu or with a key. The server checks everything (the player can only change
 * their own fairy, names are cleaned and capped, points must be available).
 */
public record FairyActionPayload(byte action, String arg) implements CustomPacketPayload {
    public static final byte OPEN = 0, STOP = 1, RENAME = 2, COLOR = 3, TOGGLE = 4, LEARN = 5, LIGHT = 6, STAY = 7;
    public static final int MAX_NAME = 32;
    public static final Type<FairyActionPayload> TYPE = new Type<>(FairyCompanion.id("action"));
    public static final StreamCodec<ByteBuf, FairyActionPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.BYTE, FairyActionPayload::action,
            ByteBufCodecs.stringUtf8(64), FairyActionPayload::arg,
            FairyActionPayload::new);

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }

    public static void handle(FairyActionPayload a, ServerPlayer p) {
        FairyData d = p.getData(FairyCompanion.FAIRY_DATA);
        FairyProfile prof = d.leaderProfile();
        if (prof == null) return;
        FairyEntity f = FairyManager.get(p);
        switch (a.action) {
            case OPEN -> { FairyMenuPayload.open(p); return; }
            case STOP -> { if (f != null) f.stop(p); return; }
            case RENAME -> {
                String name = ChatFormatting.stripFormatting(a.arg).replaceAll("\\p{Cntrl}", "").strip();
                if (name.length() > MAX_NAME) name = name.substring(0, MAX_NAME);
                String n = name;
                FairyManager.updateLeader(p, q -> q.withName(n));
            }
            case COLOR -> {
                try {
                    int c = Integer.parseInt(a.arg.startsWith("#") ? a.arg.substring(1) : a.arg, 16) & 0xFFFFFF;
                    FairyManager.updateLeader(p, q -> q.withColor(c));
                } catch (NumberFormatException ignored) { return; }
            }
            case TOGGLE -> {
                FairyTree.Ability ab = FairyTree.Ability.byKey(a.arg);
                if (ab == null || !prof.knows(ab)) return;
                boolean on = !prof.has(ab);
                FairyManager.updateLeader(p, q -> q.withEnabled(ab, on));
                if (ab == FairyTree.Ability.FETCH && !on && f != null) f.stopFetching();
            }
            case LEARN -> {
                FairyTree.Branch b = FairyTree.Branch.byKey(a.arg);
                if (b == null || prof.availablePoints() <= 0 || prof.tier(b) >= FairyTree.TIERS) return;
                FairyManager.updateLeader(p, q -> q.learn(b));
                p.displayClientMessage(Component.translatable("message.cubicdreams_fairy_companion.learned", FairyManager.displayName(p.getData(FairyCompanion.FAIRY_DATA)),
                        b.tierName(prof.tier(b) + 1)), true);
                if (f != null) f.react(FairyEntity.Reaction.LEVEL_UP);
            }
            case LIGHT -> {
                boolean on = !d.light();
                p.setData(FairyCompanion.FAIRY_DATA, d.withLight(on));
                if (f != null) f.setLightOn(on);
            }
            case STAY -> { if (f != null) f.toggleStay(p); }
            default -> { return; }
        }
        FairyMenuPayload.refresh(p);
    }
}
