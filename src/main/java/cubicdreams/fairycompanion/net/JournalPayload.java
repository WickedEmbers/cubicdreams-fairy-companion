package cubicdreams.fairycompanion.net;

import cubicdreams.fairycompanion.Config;
import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.FairyProfile;
import cubicdreams.fairycompanion.entity.*;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;

/** A private, bounded, read-only snapshot. No UUIDs, item data or coordinates on the wire. */
public record JournalPayload(String name,int color,String trait,List<String> friends,List<String> tales,
                             List<String> entries,List<String> letters) implements CustomPacketPayload {
    public static final Type<JournalPayload> TYPE=new Type<>(FairyCompanion.id("journal"));
    // The order and limits here must match on both sides: change them only together with the protocol number in FairyNetwork.
    public static final StreamCodec<FriendlyByteBuf,JournalPayload> CODEC=StreamCodec.of((b,j)->{
        b.writeUtf(j.name,128);
        b.writeInt(j.color);
        b.writeUtf(j.trait,64);
        for (var l:List.of(j.friends,j.tales,j.entries,j.letters)) {
            b.writeVarInt(l.size());
            for (String line:l) b.writeUtf(line,1024);
        }
    },b->new JournalPayload(b.readUtf(128),b.readInt(),b.readUtf(64),read(b,24),read(b,12),read(b,60),read(b,5)));

    /** Reads a list, but refuses an impossible length before making room for it. */
    private static List<String> read(FriendlyByteBuf b,int limit) {
        int n=b.readVarInt();
        if (n<0 || n>limit) throw new IllegalArgumentException("journal length");
        var lines=new ArrayList<String>(n);
        for(int i=0;i<n;i++) lines.add(b.readUtf(1024));
        return List.copyOf(lines);
    }

    @Override public Type<JournalPayload> type() { return TYPE; }

    private static String line(String key,Object... args) {
        return Component.translatable("journal.cubicdreams_fairy_companion."+key,args).getString();
    }

    /** Names and diary lines can hold anything players typed: remove colour and control codes, and cut to length without halving an emoji. */
    private static String plain(String s,int limit) {
        String x=s.replaceAll("[\\p{Cntrl}§]"," ").strip();
        if (x.length()<=limit) return x;
        int end=limit-1;
        if (Character.isHighSurrogate(x.charAt(end-1))) end--;
        return x.substring(0,end)+"…";
    }

    /** Builds the whole journal on the server from what is saved about her. Parts that are switched off in the config are left out. */
    public static JournalPayload snapshot(ServerPlayer p,FairyProfile q) {
        var bonds=new ArrayList<String>();
        long days=FairyMemories.days(p,q);
        bonds.add(days<1 ? line("begin") : line("days",days));
        if (Config.PALS.get()) {
            var friend=FairyPals.name(p,FairyPals.friend(q));
            var rival=FairyPals.name(p,FairyPals.rival(q));
            if (!friend.getString().isEmpty()) bonds.add(line("friend",friend));
            if (!rival.getString().isEmpty()) bonds.add(line("rival",rival));
        }
        if (FairyFavourite.on() && !q.extra(FairyFavourite.KEY).isEmpty())
            bonds.add(line("favourite",FairyFavourite.name(q.extra(FairyFavourite.KEY))));
        if (Config.HEART_MEMORIES.get()) {
            if (!q.extra("pet_name").isBlank()) bonds.add(line("pet",q.extra("pet_name")));
            String game=q.extra("favourite_game");
            if (game.equals("bells") || game.equals("tale"))
                bonds.add(line("game",Component.translatable("heart.cubicdreams_fairy_companion."+game)));
            if (!q.extra("saves").isEmpty()) bonds.add(line("saves",q.extra("saves")));
        }
        for (String move:List.of("guard","haven","embers","pincer","picnic"))
            if (q.extra("duet_"+move).equals("1")) bonds.add(line(move));
        bonds.add(Component.translatable("heart.cubicdreams_fairy_companion."+q.traitEnum().key()).getString());
        var stories=new ArrayList<String>();
        for (String hero:List.of("knight","star","spud")) for (String path:List.of("00","01","10","11")) {
            String id=hero+path;
            if (id.equals(q.extra("last_tale")) || q.extra("tale_"+id).equals("1")) {
                var tale=Component.translatable("story.cubicdreams_fairy_companion.start."+hero).append(" ")
                        .append(Component.translatable("story.cubicdreams_fairy_companion.middle."+hero+path.charAt(0))).append(" ")
                        .append(Component.translatable("story.cubicdreams_fairy_companion.end."+id));
                // the latest tale goes on the first page
                if (id.equals(q.extra("last_tale"))) stories.addFirst(plain(tale.getString(),1024));
                else stories.add(plain(tale.getString(),1024));
            }
        }
        var entries=FairyDiary.entries(q).reversed().stream().limit(60).map(e->plain(FairyDiary.text(e),1024)).toList();
        return new JournalPayload(plain(FairyManager.displayName(q.name()).getString(),128),q.color(),q.traitEnum().key(),
                bonds.stream().map(s->plain(s,1024)).toList(),List.copyOf(stories),entries,letters(p,q));
    }

    // Letters are reconstructed from existing facts. No world timer, inbox or login streak.
    private static List<String> letters(ServerPlayer p,FairyProfile q) {
        var letters=new ArrayList<String>();
        String signature=line("signed",FairyManager.displayName(q.name()));
        String first=line("letter."+q.traitEnum().key());
        var friend=FairyPals.name(p,FairyPals.friend(q));
        if (Config.HEART_MEMORIES.get() && !q.extra("saves").isEmpty()) first+=" "+line("letter.revive");
        else if (Config.HEART_MEMORIES.get() && !q.extra("pet_name").isEmpty()) first+=" "+line("letter.pet",q.extra("pet_name"));
        else if (Config.PALS.get() && !friend.getString().isEmpty()) first+=" "+line("letter.friend",friend);
        else if (Config.HEART_MEMORIES.get() && List.of("tale","bells").contains(q.extra("favourite_game")))
            first+=" "+line("letter.game",Component.translatable("heart.cubicdreams_fairy_companion."+q.extra("favourite_game")));
        letters.add(letter(line("beginletter"),first,signature));
        if (Config.MILESTONES.get()) {
            int latest;
            try { latest=Integer.parseInt(q.extra(FairyBond.MILESTONE)); }
            catch (NumberFormatException e) { latest=0; }
            for (int day:FairyBond.MILESTONES)
                if (day<=latest) letters.addFirst(letter(line("letter."+day),line("note."+day),signature));
        }
        return List.copyOf(letters);
    }

    /** Keeps a letter under the 1024 characters a line may have on the network, with room to spare. */
    private static String letter(String title,String body,String signed) {
        return plain(title,96)+"\n\n"+plain(body,720)+"\n\n"+plain(signed,140);
    }

    /** Opens the journal of the fairy selected in the menu. */
    public static boolean open(ServerPlayer p) {
        var q=FairyMenuPayload.viewed(p);
        if (!Config.DIARY.get() || q==null) {
            p.sendSystemMessage(Component.translatable("journal.cubicdreams_fairy_companion.closed"));
            return false;
        }
        PacketDistributor.sendToPlayer(p,snapshot(p,q));
        return true;
    }
}
