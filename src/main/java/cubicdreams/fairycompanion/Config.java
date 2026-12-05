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

    public static final ModConfigSpec.IntValue LEVEL_HAZARDS = B
            .comment("Fairy level that unlocks hazard warnings (lava next to you, a deep drop ahead).")
            .defineInRange("levels.hazards", 1, 1, 10);
    public static final ModConfigSpec.IntValue LEVEL_DARK_SPOTS = B
            .comment("Fairy level that unlocks the dark-spot finder (hold a torch or other light block).")
            .defineInRange("levels.darkSpots", 2, 1, 10);
    public static final ModConfigSpec.IntValue LEVEL_FETCH = B
            .comment("Fairy level that unlocks item fetching (brings dropped items lying nearby to you).")
            .defineInRange("levels.fetch", 4, 1, 10);
    public static final ModConfigSpec.IntValue LEVEL_HIGHLIGHT = B
            .comment("Fairy level that unlocks highlighting: treasure sense outlines the whole ore vein or chest through walls.")
            .defineInRange("levels.highlight", 5, 1, 10);

    public static final ModConfigSpec.IntValue LEVEL_MONSTERS = B
            .comment("Fairy level that unlocks monster warnings (a monster behind you or out of sight that is after you).")
            .defineInRange("levels.monsterWarnings", 3, 1, 10);
    public static final ModConfigSpec.IntValue LEVEL_MONSTER_OUTLINES = B
            .comment("Fairy level at which monster warnings also outline every monster that is after you, through walls.")
            .defineInRange("levels.monsterOutlines", 6, 1, 10);

    public static final ModConfigSpec.IntValue LEVEL_HEAL = B.comment("Fairy level that unlocks healing you.").defineInRange("levels.heal", 4, 1, 10);
    public static final ModConfigSpec.IntValue LEVEL_PET_CARE = B.comment("Fairy level that unlocks healing your tamed pets.").defineInRange("levels.petCare", 5, 1, 10);
    public static final ModConfigSpec.IntValue LEVEL_HARVEST = B.comment("Fairy level that unlocks harvesting (also needs spells.harvest = true).").defineInRange("levels.harvest", 6, 1, 10);
    public static final ModConfigSpec.IntValue LEVEL_SHIELD = B.comment("Fairy level that unlocks shielding you in a fight.").defineInRange("levels.shield", 7, 1, 10);
    public static final ModConfigSpec.IntValue LEVEL_ZAP = B.comment("Fairy level that unlocks zapping monsters that attack you.").defineInRange("levels.zap", 8, 1, 10);

    public static final ModConfigSpec.IntValue LEVEL_REVIVE = B.comment("Fairy level that unlocks bringing you back from death.").defineInRange("levels.revive", 10, 1, 10);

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

    public static final ModConfigSpec.BooleanValue HAZARDS = B
            .comment("Whether the fairy warns you about lava right next to you and deep drops you are walking toward.")
            .define("abilities.hazards", true);
    public static final ModConfigSpec.IntValue HAZARD_DROP_HEIGHT = B
            .comment("A drop counts as dangerous from this many blocks (fall damage starts after 3).")
            .defineInRange("abilities.hazardDropHeight", 8, 4, 64);
    public static final ModConfigSpec.BooleanValue DARK_SPOTS = B
            .comment("Whether the fairy shows where monsters could spawn while you hold a torch or another light-giving block.",
                     "It dims its own light while doing so, so that it does not hide the dark spots.")
            .define("abilities.darkSpots", true);
    public static final ModConfigSpec.IntValue DARK_SPOT_RADIUS = B
            .comment("How far (blocks) the dark-spot finder looks around you.")
            .defineInRange("abilities.darkSpotRadius", 12, 4, 24);
    public static final ModConfigSpec.BooleanValue FETCH = B
            .comment("Whether fairies may fetch items (players can still switch it off for themselves with /fairy fetch off).",
                     "Only items lying still on the ground are fetched; items a player threw, items in water streams and items on the ignore list are left alone.")
            .define("abilities.fetch", true);
    public static final ModConfigSpec.IntValue FETCH_RADIUS = B
            .comment("How far (blocks) from you the fairy fetches items.")
            .defineInRange("abilities.fetchRadius", 10, 3, 16);
    public static final ModConfigSpec.BooleanValue HIGHLIGHT = B
            .comment("Whether treasure sense outlines what it found through walls (only the fairy's owner sees it).")
            .define("abilities.highlight", true);
    public static final ModConfigSpec.IntValue HIGHLIGHT_SECONDS = B
            .comment("How long highlights stay visible (seconds).")
            .defineInRange("abilities.highlightSeconds", 10, 2, 60);

    public static final ModConfigSpec.BooleanValue MONSTER_WARNINGS = B
            .comment("Whether the fairy warns you about monsters that are after you from behind or out of sight, and about creepers about to explode.")
            .define("abilities.monsterWarnings", true);
    public static final ModConfigSpec.IntValue MONSTER_RADIUS = B
            .comment("How far (blocks) monster warnings reach.")
            .defineInRange("abilities.monsterRadius", 16, 6, 32);

    // ---- spells: they spend the player's own XP points (not levels; 7 points is about level 0 to 1, 1395 points is level 0 to 30)
    public static final ModConfigSpec.BooleanValue HEAL = B.comment("Whether the fairy heals you when your health is low.").define("spells.heal", true);
    public static final ModConfigSpec.DoubleValue HEAL_BELOW = B.comment("Heal when your health is at or below this share of your maximum (0.4 = 40%).").defineInRange("spells.healBelow", 0.4, 0.1, 0.9);
    public static final ModConfigSpec.IntValue HEAL_AMOUNT = B.comment("Health restored (2 = one heart).").defineInRange("spells.healAmount", 8, 1, 40);
    public static final ModConfigSpec.IntValue HEAL_COST = B.comment("XP points one heal costs.").defineInRange("spells.healCost", 30, 0, 10000);
    public static final ModConfigSpec.IntValue HEAL_COOLDOWN = B.comment("Seconds between heals.").defineInRange("spells.healCooldown", 45, 1, 3600);
    public static final ModConfigSpec.BooleanValue PET_CARE = B.comment("Whether the fairy heals your hurt tamed pets nearby.").define("spells.petCare", true);
    public static final ModConfigSpec.IntValue PET_HEAL_COST = B.comment("XP points one pet heal costs.").defineInRange("spells.petHealCost", 10, 0, 10000);
    public static final ModConfigSpec.BooleanValue SHIELD = B.comment("Whether the fairy shields you (Resistance I for 8 s) when monsters hurt you and your health is below 70%.").define("spells.shield", true);
    public static final ModConfigSpec.IntValue SHIELD_COST = B.comment("XP points one shield costs.").defineInRange("spells.shieldCost", 20, 0, 10000);
    public static final ModConfigSpec.IntValue SHIELD_COOLDOWN = B.comment("Seconds between shields.").defineInRange("spells.shieldCooldown", 40, 1, 3600);
    public static final ModConfigSpec.BooleanValue ZAP = B.comment("Whether the fairy zaps monsters that attack you. Never players, pets or peaceful animals.").define("spells.zap", true);
    public static final ModConfigSpec.DoubleValue ZAP_DAMAGE = B.comment("Damage per zap (magic damage; 2 = one heart).").defineInRange("spells.zapDamage", 3.0, 0.5, 40.0);
    public static final ModConfigSpec.IntValue ZAP_COST = B.comment("XP points per zap.").defineInRange("spells.zapCost", 2, 0, 1000);
    public static final ModConfigSpec.IntValue ZAP_INTERVAL = B.comment("Ticks between zaps (20 = one second).").defineInRange("spells.zapInterval", 30, 5, 400);
    public static final ModConfigSpec.BooleanValue HARVEST = B.comment("Whether the fairy harvests ripe crops near you and replants them. Off by default: it changes blocks.").define("spells.harvest", false);
    public static final ModConfigSpec.IntValue HARVEST_RADIUS = B.comment("How far (blocks) from you the fairy harvests.").defineInRange("spells.harvestRadius", 6, 2, 12);

    public static final ModConfigSpec.BooleanValue REVIVE = B
            .comment("Whether the fairy can bring you back when you would die. A Totem of Undying and other mods' death protection",
                     "(for example Charm of Undying) always go first; the fairy only steps in when nothing else did.")
            .define("spells.revive", true);
    public static final ModConfigSpec.IntValue REVIVE_COST_LEVELS = B.comment("XP levels (not points) it costs.").defineInRange("spells.reviveCostLevels", 50, 0, 10000);
    public static final ModConfigSpec.IntValue REVIVE_COOLDOWN = B.comment("Minutes before it can do it again.").defineInRange("spells.reviveCooldownMinutes", 20, 0, 1440);

    // ---- companion health
    public static final ModConfigSpec.BooleanValue MORTAL = B
            .comment("Optional health for companions. Off: the fairy can't be hurt. On: it has 5 hearts and can be hurt by monsters,",
                     "arrows, explosions and other players (never by its owner, falling, drowning or fire). At 0 it doesn't die:",
                     "it faints back into its bottle and rests for 'faintMinutes', then comes back by itself. It regains 1 health every 5 s.")
            .define("companion.mortal", false);
    public static final ModConfigSpec.IntValue FAINT_MINUTES = B.comment("Minutes a fainted fairy rests.").defineInRange("companion.faintMinutes", 3, 1, 120);

    // ---- wild fairies
    public static final ModConfigSpec.BooleanValue WILD_FAIRIES = B
            .comment("Whether wild fairies appear (at night in flower forests, meadows, cherry groves and sunflower plains, and in lush caves).")
            .define("wild.spawn", true);
    public static final ModConfigSpec.BooleanValue WILD_HEAL = B.comment("Whether a wild fairy heals a hurt player who comes close (once, then it flies away).").define("wild.healOnTouch", true);
    public static final ModConfigSpec.BooleanValue WILD_CATCHING = B.comment("Whether wild fairies can be caught with a glass bottle.").define("wild.catching", true);

    public static final ModConfigSpec SPEC = B.build();

    private Config() {}
}
