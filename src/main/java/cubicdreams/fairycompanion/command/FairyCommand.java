package cubicdreams.fairycompanion.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import cubicdreams.fairycompanion.FairyCompanion;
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

/** /fairy summon | dismiss | stay | follow | name [text] | color <#hex|dye> | light <on|off>. Any player, own fairy only. */
public final class FairyCommand {
    private static final SimpleCommandExceptionType NOT_SUMMONED =
            new SimpleCommandExceptionType(Component.translatable("commands.cubicdreams_fairy_companion.not_summoned"));
    private static final SimpleCommandExceptionType BAD_COLOR =
            new SimpleCommandExceptionType(Component.translatable("commands.cubicdreams_fairy_companion.bad_color"));
    public static final int MAX_NAME = 32;

    private FairyCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> d) {
        d.register(Commands.literal("fairy")
                .then(Commands.literal("summon").executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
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
                        .then(Commands.literal("off").executes(c -> light(c, false)))));
    }

    private static FairyData update(ServerPlayer p, UnaryOperator<FairyData> change) {
        FairyData d = change.apply(p.getData(FairyCompanion.FAIRY_DATA));
        p.setData(FairyCompanion.FAIRY_DATA, d);
        return d;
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
