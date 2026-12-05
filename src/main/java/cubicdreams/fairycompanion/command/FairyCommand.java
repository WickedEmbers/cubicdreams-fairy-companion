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
import cubicdreams.fairycompanion.data.FairyLevels;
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

/** /fairy summon | dismiss | stay | follow | name | color | light | info | feed | mark | unmark | marks | guide | fetch | spells. Any player, own fairy only. */
public final class FairyCommand {
    private static final SimpleCommandExceptionType NOT_SUMMONED =
            new SimpleCommandExceptionType(Component.translatable("commands.cubicdreams_fairy_companion.not_summoned"));
    private static final SimpleCommandExceptionType BAD_COLOR =
            new SimpleCommandExceptionType(Component.translatable("commands.cubicdreams_fairy_companion.bad_color"));
    public static final int MAX_NAME = 32;

    private FairyCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> d, CommandBuildContext ctx) {
        d.register(Commands.literal("fairy")
                .then(Commands.literal("summon").executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    if (!Config.ALLOW_SUMMON_COMMAND.get() && !p.getData(FairyCompanion.FAIRY_DATA).summoned()) throw NEED_BOTTLE.create();
                    if (FairyManager.restingMinutes(p) > 0) throw RESTING.create(FairyManager.restingMinutes(p));
                    update(p, x -> x.withSummoned(true));
                    FairyManager.ensure(p);
                    return ok(c, "summon");
                }))
                .then(Commands.literal("dismiss").executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    update(p, x -> x.withSummoned(false));
                    FairyManager.ensure(p);
                    return ok(c, "dismiss");
                }))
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
                .then(Commands.literal("feed")
                        .then(Commands.argument("levels", IntegerArgumentType.integer(1, 1000))
                                .executes(c -> feed(c, IntegerArgumentType.getInteger(c, "levels")))))
                .then(Commands.literal("mark")
                        .then(Commands.argument("place", StringArgumentType.word())
                                .executes(c -> mark(c, StringArgumentType.getString(c, "place")))))
                .then(Commands.literal("unmark")
                        .then(Commands.argument("place", StringArgumentType.word()).suggests(FairyCommand::suggestMarks)
                                .executes(c -> unmark(c, StringArgumentType.getString(c, "place")))))
                .then(Commands.literal("marks").executes(FairyCommand::marks))
                .then(Commands.literal("spells")
                        .then(Commands.literal("on").executes(c -> { update(c.getSource().getPlayerOrException(), x -> x.withSpells(true)); return ok(c, "spells_on"); }))
                        .then(Commands.literal("off").executes(c -> { update(c.getSource().getPlayerOrException(), x -> x.withSpells(false)); return ok(c, "spells_off"); })))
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

    private static final java.util.Set<String> RESERVED = java.util.Set.of("stop", "bed", "spawn", "death");
    private static final SimpleCommandExceptionType NEED_BOTTLE =
            new SimpleCommandExceptionType(Component.translatable("commands.cubicdreams_fairy_companion.need_bottle"));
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
    private static final DynamicCommandExceptionType NOT_ENOUGH_LEVELS =
            new DynamicCommandExceptionType(n -> Component.translatable("commands.cubicdreams_fairy_companion.not_enough_levels", n));

    private static java.util.concurrent.CompletableFuture<com.mojang.brigadier.suggestion.Suggestions> suggestMarks(
            CommandContext<CommandSourceStack> c, com.mojang.brigadier.suggestion.SuggestionsBuilder b) {
        ServerPlayer p = c.getSource().getPlayer();
        return SharedSuggestionProvider.suggest(p == null ? java.util.List.of() : p.getData(FairyCompanion.FAIRY_DATA).marks().keySet(), b);
    }

    private static int info(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        FairyData d = p.getData(FairyCompanion.FAIRY_DATA);
        int level = d.level(), next = FairyLevels.xpForNext(level);
        Component name = d.name().isEmpty() ? Component.translatable("entity.cubicdreams_fairy_companion.fairy") : Component.literal(d.name());
        c.getSource().sendSuccess(() -> next < 0
                ? Component.translatable("commands.cubicdreams_fairy_companion.info_max", name, level, d.xp())
                : Component.translatable("commands.cubicdreams_fairy_companion.info", name, level, d.xp(), next), false);
        if (FairyLevels.has(level, FairyLevels.Ability.REVIVE) && Config.REVIVE.get()) {
            long wait = d.reviveReadyAt() - p.server.overworld().getGameTime();
            c.getSource().sendSuccess(() -> wait > 0
                    ? Component.translatable("commands.cubicdreams_fairy_companion.info_revive_wait", (wait + 1199) / 1200)
                    : Component.translatable("commands.cubicdreams_fairy_companion.info_revive_ready", Config.REVIVE_COST_LEVELS.get(), p.experienceLevel), false);
        }
        for (FairyLevels.Ability a : FairyLevels.Ability.byLevel()) {
            boolean has = level >= a.level();
            c.getSource().sendSuccess(() -> Component.translatable(has ? "commands.cubicdreams_fairy_companion.info_has" : "commands.cubicdreams_fairy_companion.info_locked",
                    a.displayName(), a.level()).withStyle(has ? net.minecraft.ChatFormatting.GREEN : net.minecraft.ChatFormatting.GRAY), false);
        }
        return level;
    }

    private static int feed(CommandContext<CommandSourceStack> c, int levels) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        if (p.experienceLevel < levels) throw NOT_ENOUGH_LEVELS.create(levels);
        long points = FairyLevels.playerPointsBetween(p.experienceLevel - levels, p.experienceLevel);
        p.giveExperienceLevels(-levels);
        FairyManager.addXp(p, (int) Math.min(Integer.MAX_VALUE, points));
        FairyEntity f = FairyManager.get(p);
        if (f != null) f.react(FairyEntity.Reaction.EAT);
        return ok(c, "fed", levels, points);
    }

    private static int mark(CommandContext<CommandSourceStack> c, String raw) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        String key = raw.toLowerCase(Locale.ROOT);
        if (RESERVED.contains(key)) throw RESERVED_MARK.create();
        FairyData d = p.getData(FairyCompanion.FAIRY_DATA);
        if (!d.marks().containsKey(key) && d.marks().size() >= FairyData.MAX_MARKS) throw TOO_MANY_MARKS.create();
        BlockPos pos = p.blockPosition();
        update(p, x -> x.withMark(key, GlobalPos.of(p.level().dimension(), pos)));
        return ok(c, "marked", key, pos.getX() + " " + pos.getY() + " " + pos.getZ());
    }

    private static int unmark(CommandContext<CommandSourceStack> c, String raw) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        String key = raw.toLowerCase(Locale.ROOT);
        if (!p.getData(FairyCompanion.FAIRY_DATA).marks().containsKey(key)) throw UNKNOWN_MARK.create(key);
        update(p, x -> x.withoutMark(key));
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
        FairyEntity f = FairyManager.get(p);
        if (f == null) throw NOT_SUMMONED.create();
        if (!Config.WAYFINDER.get() || !FairyLevels.has(p.getData(FairyCompanion.FAIRY_DATA).level(), FairyLevels.Ability.WAYFINDER))
            throw NOT_YET.create(FairyLevels.Ability.WAYFINDER.level());
        if (!target.dimension().equals(p.level().dimension())) {
            c.getSource().sendFailure(Component.translatable("message.cubicdreams_fairy_companion.guide_other_dimension", f.getDisplayName(), label));
            return 0;
        }
        f.startGuide(target, label);
        return ok(c, "guide", f.getDisplayName(), label);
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

    private static final DynamicCommandExceptionType RESTING =
            new DynamicCommandExceptionType(m -> Component.translatable("commands.cubicdreams_fairy_companion.resting", m));
    private static final SimpleCommandExceptionType NOTHING_HELD =
            new SimpleCommandExceptionType(Component.translatable("commands.cubicdreams_fairy_companion.nothing_held"));
    private static final SimpleCommandExceptionType TOO_MANY_IGNORED =
            new SimpleCommandExceptionType(Component.translatable("commands.cubicdreams_fairy_companion.too_many_ignored", FairyData.MAX_IGNORE));

    private static int fetch(CommandContext<CommandSourceStack> c, boolean on) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        update(p, x -> x.withFetch(on));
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
        FairyData d = update(p, x -> x.withName(fn));
        FairyEntity f = FairyManager.get(p);
        if (f != null) f.applyData(d);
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
        FairyData d = update(p, x -> x.withColor(rgb));
        FairyEntity f = FairyManager.get(p);
        if (f != null) f.applyData(d);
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
