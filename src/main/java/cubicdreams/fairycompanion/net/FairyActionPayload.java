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
    public static final byte OPEN = 0, STOP = 1, RENAME = 2, COLOR = 3, TOGGLE = 4, LEARN = 5, LIGHT = 6, STAY = 7,
            GUIDE = 8, GUIDE_STOP = 9, MARK = 10, UNMARK = 11, IGNORE_HELD = 12, UNIGNORE = 13,
            FIND_QUERY = 14, FIND = 15, SPAWNER = 16, OUT = 18, REST = 19, VIEW = 20, BIG_JOB = 22, FOCUS = 23, RESET = 24, STYLE = 25,
            RING = 26, FIRST = 27, ENEMY = 28, TRIP = 29, HOP = 30, DIARY = 31, IGNORE = 32, POUCH = 33, FAREWELL = 34, HOUSE = 35, TALK = 36, SWARM = 37, JOURNAL = 38;
    public static final int MAX_NAME = 32;
    public static final Type<FairyActionPayload> TYPE = new Type<>(FairyCompanion.id("action"));
    public static final StreamCodec<ByteBuf, FairyActionPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.BYTE, FairyActionPayload::action,
            ByteBufCodecs.stringUtf8(256), FairyActionPayload::arg,
            FairyActionPayload::new);

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }

    public static void handle(FairyActionPayload a, ServerPlayer p) {
        if (a.action == JOURNAL) { JournalPayload.open(p); return; }
        if (a.action == SWARM) { cubicdreams.fairycompanion.entity.FairySwarm.request(p); return; }
        if (a.action == TALK) { cubicdreams.fairycompanion.entity.Adventures.reply(p, a.arg); return; }
        if (a.action == HOP) { cubicdreams.fairycompanion.entity.FairyHelpers.hop(p); return; }
        if (a.action == HOUSE) { HouseMenuPayload.handle(p, a.arg); return; } // 1.3.0: the fairy house menu
        FairyData d = p.getData(FairyCompanion.FAIRY_DATA);
        FairyProfile prof = FairyMenuPayload.viewed(p); // name, colour, switches and learning go to the fairy the menu shows
        if (prof == null) return;
        java.util.UUID pid = prof.id();
        FairyEntity f = FairyManager.get(p);
        switch (a.action) {
            case OPEN -> { FairyMenuPayload.open(p); return; }
            case STOP -> { for (FairyEntity e : FairyManager.all(p)) e.stop(p); cubicdreams.fairycompanion.entity.FairyTraining.stop(p); return; }
            case BIG_JOB -> { cubicdreams.fairycompanion.entity.FairyTraining.bigJob(p); return; }
            case FAREWELL -> { // 1.1.0: the third click of "Say goodbye" on her Fairy tab
                cubicdreams.fairycompanion.entity.FairyFarewell.release(p, pid); // the menu closes on the client
                return;
            }
            case RENAME -> {
                String name = ChatFormatting.stripFormatting(a.arg).replaceAll("\\p{Cntrl}", "").strip();
                if (name.length() > MAX_NAME) name = name.substring(0, MAX_NAME);
                String n = name;
                FairyManager.updateFairy(p, pid, q -> q.withName(n));
            }
            case COLOR -> {
                try {
                    int c = Integer.parseInt(a.arg.startsWith("#") ? a.arg.substring(1) : a.arg, 16) & 0xFFFFFF;
                    FairyManager.updateFairy(p, pid, q -> q.withColor(c));
                } catch (NumberFormatException ignored) { return; }
            }
            case TOGGLE -> {
                FairyTree.Ability ab = FairyTree.Ability.byKey(a.arg);
                if (ab == null || !prof.knows(ab)) return;
                boolean on = !prof.has(ab);
                FairyManager.updateFairy(p, pid, q -> q.withEnabled(ab, on));
                if (ab == FairyTree.Ability.FETCH && !on && f != null) f.stopFetching();
            }
            case LEARN -> {
                FairyTree.Branch b = FairyTree.Branch.byKey(a.arg);
                if (b == null || prof.availablePoints() <= 0 || prof.tier(b) >= FairyTree.TIERS) return;
                FairyManager.updateFairy(p, pid, q -> q.learn(b));
                FairyData nd = p.getData(FairyCompanion.FAIRY_DATA);
                if (nd.outIds().contains(pid)) { p.setData(FairyCompanion.FAIRY_DATA, nd.withOut(pid, true)); FairyManager.ensure(p); } // the most trained leads
                p.displayClientMessage(cubicdreams.fairycompanion.entity.FairyVoice.msg("message.cubicdreams_fairy_companion.learned", FairyManager.displayName(prof.name()),
                        b.tierName(prof.tier(b) + 1)), true);
                FairyEntity learner = FairyManager.entityOf(p, pid);
                if (learner != null) learner.react(FairyEntity.Reaction.LEVEL_UP);
                p.playNotifySound(cubicdreams.fairycompanion.FairyCompanion.SOUND_TUNE_TIER.get(), net.minecraft.sounds.SoundSource.NEUTRAL, 1.0F, 1.0F); // 0.39.0
            }
            case LIGHT -> {
                boolean on = !d.light();
                p.setData(FairyCompanion.FAIRY_DATA, d.withLight(on));
                if (f != null) f.setLightOn(on);
            }
            case STAY -> { if (f != null) f.toggleStay(p); }
            case GUIDE -> {
                Component err = cubicdreams.fairycompanion.entity.FairyPlaces.guide(p, a.arg);
                if (err != null) p.displayClientMessage(err.copy().withStyle(ChatFormatting.RED), true);
            }
            case GUIDE_STOP -> { if (f != null) f.stopGuide(); }
            case MARK -> {
                Component err = cubicdreams.fairycompanion.entity.FairyPlaces.mark(p, a.arg);
                if (err != null) p.displayClientMessage(err.copy().withStyle(ChatFormatting.RED), true);
            }
            case UNMARK -> { p.setData(FairyCompanion.FAIRY_DATA, d.withoutMark(a.arg)); cubicdreams.fairycompanion.entity.FairyWaypoints.send(p); }
            case IGNORE_HELD -> {
                var item = p.getMainHandItem().getItem();
                if (item == net.minecraft.world.item.Items.AIR) {
                    p.displayClientMessage(Component.translatable("screen.cubicdreams_fairy_companion.hold_item").withStyle(ChatFormatting.RED), true);
                    return;
                }
                String id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item).toString();
                if (!d.ignore().contains(id) && d.ignore().size() >= FairyData.MAX_IGNORE) return;
                p.setData(FairyCompanion.FAIRY_DATA, d.withIgnored(id, true));
            }
            case UNIGNORE -> p.setData(FairyCompanion.FAIRY_DATA, d.withIgnored(a.arg, false));
            case POUCH -> cubicdreams.fairycompanion.entity.FairyPouch.giveBack(p, pid); // 0.33.0: the snack pouch, back to you
            case IGNORE -> { // 0.33.0: "Don't fetch" on an item found in the Find tab
                var rl = net.minecraft.resources.ResourceLocation.tryParse(a.arg);
                if (rl == null || !net.minecraft.core.registries.BuiltInRegistries.ITEM.containsKey(rl)) return;
                if (!d.ignore().contains(rl.toString()) && d.ignore().size() >= FairyData.MAX_IGNORE) {
                    p.displayClientMessage(Component.translatable("screen.cubicdreams_fairy_companion.ignore_full", FairyData.MAX_IGNORE).withStyle(ChatFormatting.RED), true);
                    return;
                }
                p.setData(FairyCompanion.FAIRY_DATA, d.withIgnored(rl.toString(), true));
            }
            case FIND_QUERY -> { FairyFindPayload.send(p, a.arg, cubicdreams.fairycompanion.entity.FairyExplorer.search(p, a.arg)); return; }
            case FIND -> {
                String[] kv = a.arg.split("\t", 2);
                Component err = kv.length < 2 ? null : cubicdreams.fairycompanion.entity.FairyExplorer.find(p, kv[0], kv[1]);
                if (err != null) p.displayClientMessage(err.copy().withStyle(ChatFormatting.RED), true);
            }
            case SPAWNER -> {
                Component err = cubicdreams.fairycompanion.entity.FairyExplorer.spawner(p);
                if (err != null) p.displayClientMessage(err.copy().withStyle(ChatFormatting.RED), true);
            }
            case VIEW -> {
                try {
                    var id = java.util.UUID.fromString(a.arg);
                    if (d.profile(id) == null) return;
                    FairyMenuPayload.view(p, id);
                } catch (IllegalArgumentException ignored) { return; }
            }
            case OUT, REST -> {
                try { setOut(p, java.util.UUID.fromString(a.arg), a.action == OUT); } catch (IllegalArgumentException ignored) { return; }
            }
            case FIRST -> {
                try {
                    var id = java.util.UUID.fromString(a.arg);
                    if (!d.outIds().contains(id)) return;
                    p.setData(FairyCompanion.FAIRY_DATA, d.withFirst(id));
                    FairyManager.ensure(p);
                } catch (IllegalArgumentException ignored) { return; }
            }
            case FOCUS -> cubicdreams.fairycompanion.entity.FairyFocus.toggle(p, pid);
            case TRIP -> {
                Component err = cubicdreams.fairycompanion.entity.FairyTrips.start(p, pid, "fetch".equals(a.arg) ? "fetch" : "treasure");
                if (err != null) p.displayClientMessage(err.copy().withStyle(ChatFormatting.RED), true);
            }
            case ENEMY -> {} // 0.36.0: her nemesis can no longer be changed (kept so old clients' clicks do nothing)
            case STYLE -> {
                var styles = FairyProfile.Style.values();
                FairyProfile.Style now = prof.style();
                FairyProfile.Style next = styles[(now.ordinal() + 1) % styles.length];
                FairyManager.updateFairy(p, pid, q -> q.withStyle(next));
            }
            case RESET -> {
                long now = p.server.overworld().getGameTime();
                if (!prof.ready("reset", now) || prof.spentPoints() == 0) return;
                FairyManager.updateFairy(p, pid, q -> q.forgetAll().withTimer("reset", now + cubicdreams.fairycompanion.Config.RESET_MINUTES.get() * 1200L));
                p.displayClientMessage(cubicdreams.fairycompanion.entity.FairyVoice.msg("message.cubicdreams_fairy_companion.tree_reset", FairyManager.displayName(prof.name())), true);
                FairyManager.ensure(p);
            }
            case DIARY -> { // 0.30.0 (B3): copy her diary into a book and quill
                Component msg = cubicdreams.fairycompanion.entity.FairyDiary.copy(p, prof);
                if (!msg.getString().isEmpty()) p.displayClientMessage(msg, true);
            }
            case RING -> {
                Component err = cubicdreams.fairycompanion.entity.FairyExplorer.ring(p, a.arg);
                if (err != null) p.displayClientMessage(err.copy().withStyle(ChatFormatting.RED), true);
            }
            default -> { return; }
        }
        FairyMenuPayload.refresh(p);
    }

    /** Brings one fairy out or puts her away (the Fairies tab and, 1.3.0, the house menu). */
    public static void setOut(ServerPlayer p, java.util.UUID id, boolean out) {
        FairyData d = p.getData(FairyCompanion.FAIRY_DATA);
        if (d.profile(id) == null) return;
        // 1.0.4 (): resting the last one puts them all in the
        // bottle, like /fairy dismiss; bringing one out when none are out calls her out first
        FairyData nd;
        if (!out && d.summoned() && d.outIds().size() == 1 && d.outIds().contains(id)) nd = d.withSummoned(false);
        else if (out && !d.summoned()) nd = d.withSummoned(true).withFirst(id);
        else nd = d.withOut(id, out);
        p.setData(FairyCompanion.FAIRY_DATA, nd);
        FairyManager.ensure(p);
    }
}
