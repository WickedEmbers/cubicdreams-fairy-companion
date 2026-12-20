package cubicdreams.fairycompanion.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import cubicdreams.fairycompanion.Config;
import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.data.FairyProfile;
import cubicdreams.fairycompanion.data.FairyTree;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import cubicdreams.fairycompanion.data.FairyData;
import cubicdreams.fairycompanion.entity.FairyEntity;
import cubicdreams.fairycompanion.entity.FairyManager;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.DyeColor;

import java.util.Arrays;
import java.util.Locale;
import java.util.function.UnaryOperator;

/**
 * /fairy summon | recall | dismiss | stop | menu | stay | follow | name | color | light | info | learn | toggle | forget | mark | unmark | marks
 * | guide | fetch, and /fairy points add (operators). Any player, own fairy only. The menu does the same; commands stay as a fallback.
 */
public final class FairyCommand {
    private static final SimpleCommandExceptionType NOT_SUMMONED =
            new SimpleCommandExceptionType(Component.translatable("commands.cubicdreams_fairy_companion.not_summoned"));
    private static final SimpleCommandExceptionType BAD_COLOR =
            new SimpleCommandExceptionType(Component.translatable("commands.cubicdreams_fairy_companion.bad_color"));
    public static final int MAX_NAME = 32;

    private FairyCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> d, CommandBuildContext ctx) {
        d.register(Commands.literal("fairy")
                .then(Commands.literal("summon").requires(source -> source.hasPermission(2)
                        || source.getEntity() instanceof ServerPlayer player && (player.isCreative() || Config.ALLOW_SUMMON_COMMAND.get()))
                        .executes(c -> {
                            ServerPlayer p = c.getSource().getPlayerOrException();
                            if (!p.getData(FairyCompanion.FAIRY_DATA).roster().isEmpty()) throw ALREADY_OWNED.create();
                            FairyManager.befriend(p, FairyProfile.DEFAULT_COLOR);
                            return ok(c, "summon");
                        }))
                .then(Commands.literal("journal").executes(c ->
                        cubicdreams.fairycompanion.net.JournalPayload.open(c.getSource().getPlayerOrException()) ? 1 : 0))
                .then(Commands.literal("thoughts").executes(c ->
                        cubicdreams.fairycompanion.entity.FairyHeart.thoughts(c.getSource().getPlayerOrException())))
                .then(Commands.literal("refill").executes(c -> {
                    cubicdreams.fairycompanion.entity.FairyTraining.toggleRefill(c.getSource().getPlayerOrException());
                    return 1;
                }))
                .then(Commands.literal("swarm").executes(c ->
                        cubicdreams.fairycompanion.entity.FairySwarm.request(c.getSource().getPlayerOrException()) ? 1 : 0))
                .then(Commands.literal("recall").executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    FairyData partyData = p.getData(FairyCompanion.FAIRY_DATA);
                    if (partyData.roster().isEmpty()) throw NO_ROSTER.create();
                    if (partyData.withSummoned(true).outIds().isEmpty() || !p.isAlive() || p.isSpectator()
                            || cubicdreams.fairycompanion.entity.FairyGrave.watching(p)) throw UNAVAILABLE.create();
                    if (!partyData.summoned()) p.setData(FairyCompanion.FAIRY_DATA, partyData.withSummoned(true));
                    // Reconcile missing, distant or stale entities. Keep live entities and the items they carry.
                    FairyManager.ensure(p);
                    var party = FairyManager.all(p);
                    if (party.isEmpty()) throw UNAVAILABLE.create();
                    for (FairyEntity f : party) {
                        f.setStaying(false, p);
                        f.teleportToOwner(p);
                    }
                    return ok(c, "recall", party.size());
                }))
                .then(Commands.literal("dismiss").executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    update(p, x -> x.withSummoned(false));
                    FairyManager.ensure(p);
                    return ok(c, "dismiss");
                }))
                .then(Commands.literal("stop").executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    FairyEntity f = FairyManager.get(p);
                    if (f == null) throw NOT_SUMMONED.create();
                    f.stop(p);
                    return 1;
                }))
                .then(Commands.literal("menu").executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    if (p.getData(FairyCompanion.FAIRY_DATA).leaderProfile() == null) throw NO_FAIRY.create();
                    cubicdreams.fairycompanion.net.FairyMenuPayload.open(p);
                    return 1;
                }))
                .then(Commands.literal("learn")
                        .then(Commands.argument("branch", StringArgumentType.word())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(Arrays.stream(FairyTree.Branch.values()).map(FairyTree.Branch::key), b))
                                .executes(c -> learn(c, StringArgumentType.getString(c, "branch")))))
                .then(Commands.literal("toggle")
                        .then(Commands.argument("ability", StringArgumentType.word())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(Arrays.stream(FairyTree.Ability.values())
                                        .filter(a -> a.branch != null).map(FairyTree.Ability::key), b))
                                .executes(c -> toggle(c, StringArgumentType.getString(c, "ability")))))
                .then(Commands.literal("forget").executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    if (p.getData(FairyCompanion.FAIRY_DATA).leaderProfile() == null) throw NO_FAIRY.create();
                    FairyManager.updateLeader(p, FairyProfile::forgetAll);
                    return ok(c, "forgot");
                }))
                .then(Commands.literal("points").requires(s -> s.hasPermission(2))
                        .then(Commands.literal("add")
                                .then(Commands.argument("points", IntegerArgumentType.integer(-FairyTree.NODES, FairyTree.NODES))
                                        .executes(c -> {
                                            ServerPlayer p = c.getSource().getPlayerOrException();
                                            if (p.getData(FairyCompanion.FAIRY_DATA).leaderProfile() == null) throw NO_FAIRY.create();
                                            int n = IntegerArgumentType.getInteger(c, "points");
                                            FairyManager.updateLeader(p, q -> q.addBonusPoints(n));
                                            return ok(c, "points_added", n);
                                        }))))
                .then(Commands.literal("stay").executes(c -> stay(c, true)))
                .then(Commands.literal("follow").executes(c -> stay(c, false)))
                .then(Commands.literal("name")
                        .executes(c -> name(c, ""))
                        .then(Commands.argument("name", StringArgumentType.greedyString())
                                .executes(c -> name(c, StringArgumentType.getString(c, "name")))))
                .then(Commands.literal("color")
                        .then(Commands.argument("color", StringArgumentType.greedyString())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(
                                        Arrays.stream(DyeColor.values()).map(DyeColor::getName), b))
                                .executes(c -> color(c, StringArgumentType.getString(c, "color").strip()))))
                .then(Commands.literal("light")
                        .then(Commands.literal("on").executes(c -> light(c, true)))
                        .then(Commands.literal("off").executes(c -> light(c, false))))
                .then(Commands.literal("info").executes(FairyCommand::info))
                .then(Commands.literal("wishes").executes(FairyCommand::wishes)
                        .then(Commands.literal("sample").executes(FairyCommand::wishSample)))
                .then(Commands.literal("mark")
                        .then(Commands.argument("place", StringArgumentType.word())
                                .executes(c -> mark(c, StringArgumentType.getString(c, "place")))))
                .then(Commands.literal("unmark")
                        .then(Commands.argument("place", StringArgumentType.word()).suggests(FairyCommand::suggestMarks)
                                .executes(c -> unmark(c, StringArgumentType.getString(c, "place")))))
                .then(Commands.literal("marks").executes(FairyCommand::marks))
                .then(Commands.literal("fetch")
                        .then(Commands.literal("on").executes(c -> fetch(c, true)))
                        .then(Commands.literal("off").executes(c -> fetch(c, false)))
                        .then(Commands.literal("ignored").executes(FairyCommand::ignored))
                        .then(Commands.literal("ignore")
                                .executes(c -> ignore(c, c.getSource().getPlayerOrException().getMainHandItem().getItem(), true))
                                .then(Commands.argument("item", net.minecraft.commands.arguments.item.ItemArgument.item(ctx))
                                        .executes(c -> ignore(c, net.minecraft.commands.arguments.item.ItemArgument.getItem(c, "item").getItem(), true))))
                        .then(Commands.literal("unignore")
                                .executes(c -> ignore(c, c.getSource().getPlayerOrException().getMainHandItem().getItem(), false))
                                .then(Commands.argument("item", net.minecraft.commands.arguments.item.ItemArgument.item(ctx))
                                        .executes(c -> ignore(c, net.minecraft.commands.arguments.item.ItemArgument.getItem(c, "item").getItem(), false)))))
                .then(Commands.literal("guide")
                        .then(Commands.literal("stop").executes(FairyCommand::guideStop))
                        .then(Commands.literal("bed").executes(c -> guideBed(c)))
                        .then(Commands.literal("spawn").executes(c -> {
                            ServerPlayer p = c.getSource().getPlayerOrException();
                            var lvl = p.server.overworld();
                            return guide(c, GlobalPos.of(lvl.dimension(), lvl.getSharedSpawnPos()), Component.translatable("place.cubicdreams_fairy_companion.spawn"));
                        }))
                        .then(Commands.literal("death").executes(c -> {
                            ServerPlayer p = c.getSource().getPlayerOrException();
                            GlobalPos death = p.getLastDeathLocation().orElseThrow(() -> NO_DEATH.create());
                            return guide(c, death, Component.translatable("place.cubicdreams_fairy_companion.death"));
                        }))
                        .then(Commands.argument("pos", BlockPosArgument.blockPos())
                                .executes(c -> {
                                    BlockPos pos = BlockPosArgument.getBlockPos(c, "pos");
                                    ServerPlayer p = c.getSource().getPlayerOrException();
                                    return guide(c, GlobalPos.of(p.level().dimension(), pos),
                                            Component.literal(pos.getX() + " " + pos.getY() + " " + pos.getZ()));
                                }))
                        .then(Commands.argument("place", StringArgumentType.word()).suggests(FairyCommand::suggestMarks)
                                .executes(c -> {
                                    String key = StringArgumentType.getString(c, "place").toLowerCase(Locale.ROOT);
                                    ServerPlayer p = c.getSource().getPlayerOrException();
                                    GlobalPos gp = p.getData(FairyCompanion.FAIRY_DATA).marks().get(key);
                                    if (gp == null) throw UNKNOWN_MARK.create(key);
                                    return guide(c, gp, Component.literal(key));
                                }))));
    }

    private static final java.util.Set<String> RESERVED = cubicdreams.fairycompanion.entity.FairyPlaces.RESERVED;
    private static final SimpleCommandExceptionType NO_ROSTER =
            new SimpleCommandExceptionType(Component.translatable("commands.cubicdreams_fairy_companion.no_roster"));
    private static final SimpleCommandExceptionType ALREADY_OWNED =
            new SimpleCommandExceptionType(Component.translatable("commands.cubicdreams_fairy_companion.already_owned"));
    private static final SimpleCommandExceptionType UNAVAILABLE =
            new SimpleCommandExceptionType(Component.translatable("commands.cubicdreams_fairy_companion.unavailable"));
    private static final SimpleCommandExceptionType NO_DEATH =
            new SimpleCommandExceptionType(Component.translatable("commands.cubicdreams_fairy_companion.no_death"));
    private static final SimpleCommandExceptionType NO_BED =
            new SimpleCommandExceptionType(Component.translatable("commands.cubicdreams_fairy_companion.no_bed"));
    private static final SimpleCommandExceptionType RESERVED_MARK =
            new SimpleCommandExceptionType(Component.translatable("commands.cubicdreams_fairy_companion.reserved_mark"));
    private static final SimpleCommandExceptionType TOO_MANY_MARKS =
            new SimpleCommandExceptionType(Component.translatable("commands.cubicdreams_fairy_companion.too_many_marks", FairyData.MAX_MARKS));
    private static final DynamicCommandExceptionType UNKNOWN_MARK =
            new DynamicCommandExceptionType(k -> Component.translatable("commands.cubicdreams_fairy_companion.unknown_mark", k));
    private static final DynamicCommandExceptionType NOT_YET =
            new DynamicCommandExceptionType(a -> Component.translatable("commands.cubicdreams_fairy_companion.not_yet", a));
    private static final SimpleCommandExceptionType NO_FAIRY =
            new SimpleCommandExceptionType(Component.translatable("commands.cubicdreams_fairy_companion.no_fairy"));
    private static final DynamicCommandExceptionType UNKNOWN_BRANCH =
            new DynamicCommandExceptionType(k -> Component.translatable("commands.cubicdreams_fairy_companion.unknown_branch", k));
    private static final DynamicCommandExceptionType UNKNOWN_ABILITY =
            new DynamicCommandExceptionType(k -> Component.translatable("commands.cubicdreams_fairy_companion.unknown_ability", k));
    private static final SimpleCommandExceptionType NO_POINTS =
            new SimpleCommandExceptionType(Component.translatable("commands.cubicdreams_fairy_companion.no_points"));
    private static final SimpleCommandExceptionType MAXED =
            new SimpleCommandExceptionType(Component.translatable("commands.cubicdreams_fairy_companion.maxed"));

    private static java.util.concurrent.CompletableFuture<com.mojang.brigadier.suggestion.Suggestions> suggestMarks(
            CommandContext<CommandSourceStack> c, com.mojang.brigadier.suggestion.SuggestionsBuilder b) {
        ServerPlayer p = c.getSource().getPlayer();
        return SharedSuggestionProvider.suggest(p == null ? java.util.List.of() : p.getData(FairyCompanion.FAIRY_DATA).marks().keySet(), b);
    }

    private static FairyProfile leader(ServerPlayer p) throws CommandSyntaxException {
        FairyProfile f = p.getData(FairyCompanion.FAIRY_DATA).leaderProfile();
        if (f == null) throw NO_FAIRY.create();
        return f;
    }

    private static int info(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        FairyProfile f = leader(p);
        Component name = FairyManager.displayName(p.getData(FairyCompanion.FAIRY_DATA));
        var src = c.getSource();
        int next = FairyTree.xpToNextPoint(f.xp());
        src.sendSuccess(() -> Component.translatable("commands.cubicdreams_fairy_companion.info", name,
                Component.translatable("trait.cubicdreams_fairy_companion." + f.trait()), f.availablePoints(), f.earnedPoints(),
                next < 0 ? Component.translatable("commands.cubicdreams_fairy_companion.info_all_points") : Component.translatable("commands.cubicdreams_fairy_companion.info_next", next)), false);
        src.sendSuccess(() -> Component.translatable("commands.cubicdreams_fairy_companion.info_sparkle", Math.round(f.currentSparkle()), Math.round(f.maxSparkle()), f.happiness()), false);
        for (FairyTree.Branch b : FairyTree.Branch.values()) {
            int t = f.tier(b);
            src.sendSuccess(() -> Component.translatable("commands.cubicdreams_fairy_companion.info_branch", b.displayName(), t,
                    t == 0 ? Component.translatable("commands.cubicdreams_fairy_companion.info_untrained") : b.tierName(t))
                    .withStyle(t > 0 ? net.minecraft.ChatFormatting.GREEN : net.minecraft.ChatFormatting.GRAY), false);
        }
        if (f.knows(FairyTree.Ability.REKINDLE) || !FairyManager.all(p).isEmpty()) { // 0.39.1: says why not, lock included
            String why = cubicdreams.fairycompanion.entity.FairySpells.whyNoRekindle(p, null);
            src.sendSuccess(() -> why == null
                    ? Component.translatable("commands.cubicdreams_fairy_companion.info_revive_ready")
                    : Component.translatable("commands.cubicdreams_fairy_companion.info_revive_not", why), false);
        }
        return f.earnedPoints();
    }

    /** 0.39.1 (play test): every befriending group with how many items it holds in this pack; the full lists go to the log. */
    private static int wishes(CommandContext<CommandSourceStack> c) {
        var log = com.mojang.logging.LogUtils.getLogger();
        int total = 0;
        for (cubicdreams.fairycompanion.entity.FairyWishes.Group g : cubicdreams.fairycompanion.entity.FairyWishes.Group.values()) {
            var items = g.items();
            total += items.size();
            String ids = String.join(", ", items.stream().map(i -> net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(i).toString()).sorted().toList());
            log.info("[FairyWishes] {} ({} items): {}", g.key(), items.size(), ids);
            c.getSource().sendSuccess(() -> Component.translatable("commands.cubicdreams_fairy_companion.wishes_group",
                    Component.translatable("wish.cubicdreams_fairy_companion.group." + g.key()), items.size()), false);
        }
        c.getSource().sendSuccess(() -> Component.translatable("commands.cubicdreams_fairy_companion.wishes_log"), false);
        if (c.getSource().getPlayer() instanceof ServerPlayer p) for (var g : cubicdreams.fairycompanion.entity.FairyWishes.Group.values()) {
            int n = cubicdreams.fairycompanion.entity.FairyWishes.hadKinds(g, p).size();
            c.getSource().sendSuccess(() -> Component.translatable("commands.cubicdreams_fairy_companion.wishes_known",
                    Component.translatable("wish.cubicdreams_fairy_companion.group." + g.key()), n), false);
        }
        return total;
    }

    /** 0.39.1: ten wish lists a wild fairy would make for you right now, to check the befriending in a real world. */
    private static int wishSample(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        var rnd = p.getRandom();
        var gifts = cubicdreams.fairycompanion.entity.WildFairyEntity.gifts(p);
        for (int i = 0; i < 10; i++) {
            var g = cubicdreams.fairycompanion.entity.FairyWishes.pick(java.util.List.of(), p, rnd);
            var l = cubicdreams.fairycompanion.entity.FairyWishes.wishList(g, p, gifts, rnd);
            var names = Component.empty();
            for (int k = 0; k < l.size(); k++) {
                var it = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse(l.get(k)));
                boolean had = cubicdreams.fairycompanion.entity.FairyWishes.hadBefore(p, it);
                if (k > 0) names.append(", ");
                names.append(it.getDescription().copy().withStyle(had ? net.minecraft.ChatFormatting.GREEN : net.minecraft.ChatFormatting.GRAY));
            }
            c.getSource().sendSuccess(() -> Component.translatable("commands.cubicdreams_fairy_companion.wishes_sample",
                    Component.translatable("wish.cubicdreams_fairy_companion.group." + g.key()), names), false);
        }
        c.getSource().sendSuccess(() -> Component.translatable("commands.cubicdreams_fairy_companion.wishes_sample_key"), false);
        return 10;
    }

    private static int learn(CommandContext<CommandSourceStack> c, String key) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        FairyProfile f = leader(p);
        FairyTree.Branch b = FairyTree.Branch.byKey(key.toLowerCase(Locale.ROOT));
        if (b == null) throw UNKNOWN_BRANCH.create(key);
        if (f.tier(b) >= FairyTree.TIERS) throw MAXED.create();
        if (f.availablePoints() <= 0) throw NO_POINTS.create();
        int t = f.tier(b) + 1;
        FairyManager.updateLeader(p, q -> q.learn(b));
        FairyEntity e = FairyManager.get(p);
        if (e != null) e.react(FairyEntity.Reaction.LEVEL_UP);
        p.playNotifySound(cubicdreams.fairycompanion.FairyCompanion.SOUND_TUNE_TIER.get(), net.minecraft.sounds.SoundSource.NEUTRAL, 1.0F, 1.0F); // 0.39.0
        return ok(c, FairyTree.implemented(b, t) ? "learned" : "learned_later", b.displayName(), b.tierName(t));
    }

    private static int toggle(CommandContext<CommandSourceStack> c, String key) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        FairyProfile f = leader(p);
        FairyTree.Ability a = FairyTree.Ability.byKey(key.toLowerCase(Locale.ROOT));
        if (a == null || a.branch == null) throw UNKNOWN_ABILITY.create(key);
        boolean on = !f.has(a);
        FairyManager.updateLeader(p, q -> q.withEnabled(a, on));
        if (a == FairyTree.Ability.FETCH && !on) { FairyEntity e = FairyManager.get(p); if (e != null) e.stopFetching(); }
        return ok(c, on ? "ability_on" : "ability_off", a.displayName());
    }

    private static int mark(CommandContext<CommandSourceStack> c, String raw) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        Component err = cubicdreams.fairycompanion.entity.FairyPlaces.mark(p, raw);
        if (err != null) { c.getSource().sendFailure(err); return 0; }
        return 1;
    }

    private static int unmark(CommandContext<CommandSourceStack> c, String raw) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        String key = raw.toLowerCase(Locale.ROOT);
        if (!p.getData(FairyCompanion.FAIRY_DATA).marks().containsKey(key)) throw UNKNOWN_MARK.create(key);
        update(p, x -> x.withoutMark(key));
        cubicdreams.fairycompanion.entity.FairyWaypoints.send(p);
        return ok(c, "unmarked", key);
    }

    private static int marks(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        var m = p.getData(FairyCompanion.FAIRY_DATA).marks();
        if (m.isEmpty()) return ok(c, "no_marks");
        m.forEach((k, gp) -> c.getSource().sendSuccess(() -> Component.translatable("commands.cubicdreams_fairy_companion.mark_line", k,
                gp.pos().getX() + " " + gp.pos().getY() + " " + gp.pos().getZ(), gp.dimension().location().toString()), false));
        return m.size();
    }

    private static int guideBed(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        BlockPos bed = p.getRespawnPosition();
        if (bed == null) throw NO_BED.create();
        return guide(c, GlobalPos.of(p.getRespawnDimension(), bed), Component.translatable("place.cubicdreams_fairy_companion.bed"));
    }

    private static int guide(CommandContext<CommandSourceStack> c, GlobalPos target, Component label) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        Component err = cubicdreams.fairycompanion.entity.FairyPlaces.guide(p, target, label, "");
        if (err != null) { c.getSource().sendFailure(err); return 0; }
        return 1;
    }

    private static int guideStop(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        FairyEntity f = FairyManager.get(p);
        if (f == null) throw NOT_SUMMONED.create();
        f.stopGuide();
        return ok(c, "guide_stop");
    }

    private static FairyData update(ServerPlayer p, UnaryOperator<FairyData> change) {
        FairyData d = change.apply(p.getData(FairyCompanion.FAIRY_DATA));
        p.setData(FairyCompanion.FAIRY_DATA, d);
        return d;
    }

    private static final SimpleCommandExceptionType NOTHING_HELD =
            new SimpleCommandExceptionType(Component.translatable("commands.cubicdreams_fairy_companion.nothing_held"));
    private static final SimpleCommandExceptionType TOO_MANY_IGNORED =
            new SimpleCommandExceptionType(Component.translatable("commands.cubicdreams_fairy_companion.too_many_ignored", FairyData.MAX_IGNORE));

    private static int fetch(CommandContext<CommandSourceStack> c, boolean on) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        leader(p);
        FairyManager.updateLeader(p, q -> q.withEnabled(FairyTree.Ability.FETCH, on));
        if (!on) { FairyEntity f = FairyManager.get(p); if (f != null) f.stopFetching(); }
        return ok(c, on ? "fetch_on" : "fetch_off");
    }

    private static int ignore(CommandContext<CommandSourceStack> c, net.minecraft.world.item.Item item, boolean add) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        if (item == net.minecraft.world.item.Items.AIR) throw NOTHING_HELD.create();
        String id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item).toString();
        FairyData d = p.getData(FairyCompanion.FAIRY_DATA);
        if (add && !d.ignore().contains(id) && d.ignore().size() >= FairyData.MAX_IGNORE) throw TOO_MANY_IGNORED.create();
        update(p, x -> x.withIgnored(id, add));
        return ok(c, add ? "ignore" : "unignore", item.getDescription());
    }

    private static int ignored(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        java.util.List<String> list = c.getSource().getPlayerOrException().getData(FairyCompanion.FAIRY_DATA).ignore();
        return ok(c, list.isEmpty() ? "ignored_none" : "ignored", String.join(", ", list));
    }

    private static int ok(CommandContext<CommandSourceStack> c, String key, Object... args) {
        c.getSource().sendSuccess(() -> Component.translatable("commands.cubicdreams_fairy_companion." + key, args), false);
        return 1;
    }

    private static int stay(CommandContext<CommandSourceStack> c, boolean stay) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        FairyEntity f = FairyManager.get(p);
        if (f == null) throw NOT_SUMMONED.create();
        f.setStaying(stay, p);
        return 1;
    }

    private static int name(CommandContext<CommandSourceStack> c, String name) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        String n = name.strip();
        if (n.length() > MAX_NAME) n = n.substring(0, MAX_NAME);
        final String fn = n;
        leader(p);
        FairyManager.updateLeader(p, q -> q.withName(fn));
        return n.isEmpty() ? ok(c, "name_cleared") : ok(c, "name", n);
    }

    private static int color(CommandContext<CommandSourceStack> c, String s) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        int rgb;
        DyeColor dye = DyeColor.byName(s.toLowerCase(Locale.ROOT), null);
        if (dye != null) rgb = dye.getTextureDiffuseColor() & 0xFFFFFF;
        else {
            String hex = s.startsWith("#") ? s.substring(1) : s;
            if (!hex.matches("[0-9a-fA-F]{6}")) throw BAD_COLOR.create();
            rgb = Integer.parseInt(hex, 16);
        }
        leader(p);
        FairyManager.updateLeader(p, q -> q.withColor(rgb));
        return ok(c, "color", String.format("#%06X", rgb));
    }

    private static int light(CommandContext<CommandSourceStack> c, boolean on) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        update(p, x -> x.withLight(on));
        FairyEntity f = FairyManager.get(p);
        if (f != null) f.setLightOn(on);
        return ok(c, on ? "light_on" : "light_off");
    }
}
