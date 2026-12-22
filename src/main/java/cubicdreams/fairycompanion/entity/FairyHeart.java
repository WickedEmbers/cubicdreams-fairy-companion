package cubicdreams.fairycompanion.entity;

import cubicdreams.fairycompanion.Config;
import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.FairyProfile;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Small autobiographical facts. No ticking, loaded-entity references or growing lists. */
public final class FairyHeart {
    private FairyHeart() {}

    /** Reads a saved number. Anything damaged counts as 0, so an edited save can't crash the game. */
    static int count(FairyProfile q,String id) {
        try { return Math.clamp(Integer.parseInt(q.extra(id)),0,9999); }
        catch (NumberFormatException ignored) { return 0; }
    }

    /** A game was played together. The first kind to reach three becomes her favourite, and that stays. */
    static void game(ServerPlayer p, UUID id, String kind) {
        if (!Config.HEART_MEMORIES.get()) return;
        var q=p.getData(FairyCompanion.FAIRY_DATA).profile(id);
        String key="played_"+kind;
        int n=Math.min(9999,count(q,key)+1);
        boolean first=n==3 && q.extra("favourite_game").isEmpty();
        FairyManager.updateFairy(p,id,x -> {
            var next=x.withExtra(key,Integer.toString(n));
            return first ? next.withExtra("favourite_game",kind) : next;
        });
        if (first) FairyDiary.add(p,id,"favourite_game","#heart.cubicdreams_fairy_companion."+kind);
    }

    /** She brought you back with Rekindle. */
    static void rescue(ServerPlayer p, UUID id) {
        if (!Config.HEART_MEMORIES.get()) return;
        var q=p.getData(FairyCompanion.FAIRY_DATA).profile(id);
        int n=Math.min(9999,count(q,"saves")+1);
        FairyManager.updateFairy(p,id,x->x.withExtra("saves",Integer.toString(n)));
        if (n==1) FairyDiary.add(p,id,"rekindled");
    }

    /** She healed a pet of yours that has a name. The first one becomes "her" pet; after that only its new names are noted. */
    static void healed(ServerPlayer p, UUID id, LivingEntity pet) {
        if (!Config.HEART_MEMORIES.get() || !(pet instanceof TamableAnimal animal)
                || !animal.isOwnedBy(p) || !pet.hasCustomName()) return;
        var q=p.getData(FairyCompanion.FAIRY_DATA).profile(id);
        if (!q.extra("pet_id").isEmpty() && !q.extra("pet_id").equals(pet.getStringUUID())) return;
        // "|" separates fields in saved diary lines, and control and colour codes would spoil the text.
        String name=pet.getName().getString().replaceAll("[\\p{Cntrl}§|]"," ").strip();
        if (name.isBlank()) return;
        // Cut to 32 characters, counted so that an emoji is never cut in half.
        String label=name.substring(0,name.offsetByCodePoints(0,Math.min(32,name.codePointCount(0,name.length()))));
        if (label.equals(q.extra("pet_name"))) return;
        FairyManager.updateFairy(p,id,x -> x.withExtra("pet_id",pet.getStringUUID()).withExtra("pet_name",label));
        if (q.extra("pet_id").isEmpty()) FairyDiary.add(p,id,"beloved",label);
    }

    /** The memories she can talk about. The first text names the group of chatter lines. */
    static List<FairyMemories.Memory> memories(FairyProfile q) {
        List<FairyMemories.Memory> list=new ArrayList<>();
        if (!Config.HEART_MEMORIES.get()) return list;
        if (!q.extra("pet_name").isBlank())
            list.add(new FairyMemories.Memory("memory_pet",Component.literal(q.extra("pet_name"))));
        if (count(q,"saves")>0)
            list.add(new FairyMemories.Memory("memory_rekindle",Component.empty()));
        String game=q.extra("favourite_game");
        if (game.equals("bells") || game.equals("tale"))
            list.add(new FairyMemories.Memory("memory_game",Component.translatable("heart.cubicdreams_fairy_companion."+game)));
        if ("1".equals(q.extra("duet_embers")))
            list.add(new FairyMemories.Memory("memory_embers",Component.empty()));
        return list;
    }

    /** /fairy thoughts: each fairy nearby who knows Chatter says a memory or something that suits her trait. Returns how many spoke. */
    public static int thoughts(ServerPlayer p) {
        int n=0;
        var d=p.getData(FairyCompanion.FAIRY_DATA);
        for (var f:FairyTeam.nearby(p)) {
            var q=d.profile(f.getProfileId());
            if (!Config.HEART_MEMORIES.get() || !q.has(cubicdreams.fairycompanion.data.FairyTree.Ability.CHATTER)) continue;
            var memories=memories(q);
            int pick=p.getRandom().nextInt(memories.size()+1);
            Component line;
            if (pick==memories.size())
                line=Component.translatable("heart.cubicdreams_fairy_companion."+q.traitEnum().key());
            else {
                var m=memories.get(pick);
                line=Component.translatable("chatter.cubicdreams_fairy_companion."+m.pool()+"."+(1+p.getRandom().nextInt(3)),
                        (Object[]) FairyChatter.args(p,f,null,null,null,m.subject()));
            }
            p.sendSystemMessage(Component.translatable("heart.cubicdreams_fairy_companion.voice",f.getDisplayName(),line));
            n++;
        }
        if (n==0) p.sendSystemMessage(Component.translatable("heart.cubicdreams_fairy_companion.quiet"));
        return n;
    }
}
