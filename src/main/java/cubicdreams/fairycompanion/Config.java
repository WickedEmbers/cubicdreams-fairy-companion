package cubicdreams.fairycompanion;

import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.List;

/** Server config: config/cubicdreams_fairy_companion-server.toml (a copy in a world's serverconfig/ folder overrides it for that world). */
public final class Config {
    private static final ModConfigSpec.Builder B = new ModConfigSpec.Builder();

    public static final ModConfigSpec.BooleanValue LIGHT_ENABLED = B
            .comment("Fairies give off light by placing an invisible vanilla light block where they are.",
                     "Players can still switch their own fairy's light off with /fairy light off.")
            .define("light.enabled", true);
    public static final ModConfigSpec.IntValue LIGHT_LEVEL = B
            .comment("Light level of the fairy (a torch is 14).")
            .defineInRange("light.level", 14, 1, 15);

    public static final ModConfigSpec.DoubleValue FOLLOW_RADIUS = B
            .comment("How far (blocks) the fairy roams around its player while following.")
            .defineInRange("movement.followRadius", 4.0, 1.5, 8.0);
    public static final ModConfigSpec.IntValue TELEPORT_DISTANCE = B
            .comment("The fairy teleports to its player when further away than this (blocks).")
            .defineInRange("movement.teleportDistance", 12, 6, 48);
    public static final ModConfigSpec.IntValue STAY_MAX_DISTANCE = B
            .comment("In lantern mode (/fairy stay) the fairy returns to its player when they go further than this (blocks).")
            .defineInRange("movement.stayMaxDistance", 48, 16, 128);

    public static final ModConfigSpec.DoubleValue CURIOSITY = B
            .comment("How often the fairy strays to look at nearby creatures and blocks. 1.0 = default, 0 = never, 2.0 = twice as often.")
            .defineInRange("personality.curiosity", 1.0, 0.0, 4.0);
    public static final ModConfigSpec.BooleanValue CHEST_PEEKING = B
            .comment("Whether a curious fairy may pop vanilla chest lids open and shut (purely visual, never touches items).")
            .define("personality.chestPeeking", true);
    public static final ModConfigSpec.BooleanValue PERCHING = B
            .comment("Whether the fairy lands on your shoulder or a nearby block when you stand still.")
            .define("personality.perching", true);
    public static final ModConfigSpec.BooleanValue MOODS = B
            .comment("Whether the fairy's glow and speed change with its mood (sleepy at night, jittery in the Nether, bouncy when happy).")
            .define("personality.moods", true);
    public static final ModConfigSpec.BooleanValue REACTIONS = B
            .comment("Whether the fairy reacts when you eat, level up, earn an advancement or get hurt.")
            .define("personality.reactions", true);
    public static final ModConfigSpec.BooleanValue MUSIC = B
            .comment("Whether the fairy dances near a playing jukebox.")
            .define("personality.music", true);
    public static final ModConfigSpec.BooleanValue AMBIENT_SOUNDS = B
            .comment("Whether the fairy chimes and giggles now and then.")
            .define("personality.ambientSounds", true);

    public static final ModConfigSpec.BooleanValue ALLOW_SUMMON_COMMAND = B
            .comment("Whether /fairy summon works without a Fairy Bottle. Turn off for survival servers where the bottle must be crafted.")
            .define("general.allowSummonCommand", true);

    // ---- levels
    public static final ModConfigSpec.ConfigValue<List<? extends Integer>> LEVEL_XP = B
            .comment("Total fairy XP needed for levels 2, 3, 4 ... 10 (fairy XP never goes down).",
                     "For scale: one Bottle o' Enchanting feeds 'bottleXp' points, and player levels 0 to 30 are worth 1395 points.")
            .defineList("levels.xpForLevel", List.of(100, 350, 800, 1500, 2500, 4000, 6000, 9000, 13000),
                    () -> 100, o -> o instanceof Integer i && i > 0);
    public static final ModConfigSpec.IntValue LEVEL_WARNINGS = B
            .comment("Fairy level that unlocks warnings (tool about to break, very hungry).")
            .defineInRange("levels.warnings", 1, 1, 10);
    public static final ModConfigSpec.IntValue LEVEL_WAYFINDER = B
            .comment("Fairy level that unlocks the wayfinder (/fairy guide).")
            .defineInRange("levels.wayfinder", 2, 1, 10);
    public static final ModConfigSpec.IntValue LEVEL_TREASURE_SENSE = B
            .comment("Fairy level that unlocks treasure sense (points out unopened loot chests and rare ores).")
            .defineInRange("levels.treasureSense", 3, 1, 10);

    // ---- abilities
    public static final ModConfigSpec.BooleanValue COLLECT_ORBS = B
            .comment("Whether the fairy catches stray XP orbs (ones not already close to you) as its own XP.")
            .define("abilities.collectOrbs", true);
    public static final ModConfigSpec.IntValue BOTTLE_XP = B
            .comment("Fairy XP for each Bottle o' Enchanting you give it (right-click the fairy with one).")
            .defineInRange("abilities.bottleXp", 10, 0, 1000);
    public static final ModConfigSpec.BooleanValue WARNINGS = B
            .comment("Whether the fairy warns you when a held tool or worn armour is about to break, or you are very hungry.")
            .define("abilities.warnings", true);
    public static final ModConfigSpec.BooleanValue WAYFINDER = B
            .comment("Whether /fairy guide is available.")
            .define("abilities.wayfinder", true);
    public static final ModConfigSpec.BooleanValue TREASURE_SENSE = B
            .comment("Whether the fairy points out unopened loot chests and rare ores near you.")
            .define("abilities.treasureSense", true);
    public static final ModConfigSpec.IntValue TREASURE_RADIUS = B
            .comment("How far (blocks) treasure sense reaches around you.")
            .defineInRange("abilities.treasureRadius", 8, 3, 16);
    public static final ModConfigSpec.ConfigValue<List<? extends String>> TREASURE_ORES = B
            .comment("Block tags counted as rare ores for treasure sense. Tags that do not exist are ignored.")
            .defineList("abilities.treasureOreTags", List.of("c:ores/diamond", "c:ores/emerald", "c:ores/netherite_scrap",
                    "c:ores/allthemodium", "c:ores/vibranium", "c:ores/unobtainium"), () -> "c:ores/diamond", o -> o instanceof String);

    public static final ModConfigSpec SPEC = B.build();

    private Config() {}
}
