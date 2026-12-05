package cubicdreams.fairycompanion;

import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.List;

/** Server config: config/cubicdreams_fairy_companion-server.toml in the instance folder (it applies to every world). */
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
            .comment("Whether the fairy's glow and speed change with its mood (sleepy, jittery in the Nether, bouncy when happy, droopy when sad).")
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
            .comment("Whether /fairy summon works for a player who has never had a fairy. Turn off for survival servers where the bottle must be crafted.")
            .define("general.allowSummonCommand", true);

    public static final ModConfigSpec.DoubleValue SPEED = B
            .comment("Overall flight speed of the fairy. 1.0 was the speed of 0.7.0 and older, which players found too fast.")
            .defineInRange("movement.speed", 0.6, 0.2, 2.0);

    // ---- the skill tree
    public static final ModConfigSpec.IntValue STARTING_POINTS = B
            .comment("Tree points a new fairy starts with (so it can learn its first tier right away).")
            .defineInRange("tree.startingPoints", 1, 0, 25);
    public static final ModConfigSpec.IntValue POINT_BASE = B
            .comment("Fairy XP for the first earned point. Each further point costs 'pointStep' more.",
                     "The fairy earns XP from time together (1 per minute) and from doing its jobs.",
                     "With the defaults, all 25 points take roughly 5,800 fairy XP: a long playthrough.")
            .defineInRange("tree.pointBase", 40, 1, 100000);
    public static final ModConfigSpec.IntValue POINT_STEP = B
            .comment("Extra fairy XP for each further point.")
            .defineInRange("tree.pointStep", 16, 0, 100000);
    public static final ModConfigSpec.IntValue XP_PER_MINUTE = B
            .comment("Fairy XP for every minute it spends out with you (only while you are active, not AFK).")
            .defineInRange("tree.xpPerMinute", 1, 0, 1000);
    public static final ModConfigSpec.IntValue JOB_XP_CAP = B
            .comment("Most fairy XP its jobs (fetching, warnings, finds, spells) can earn in 10 minutes, so nothing can be farmed.")
            .defineInRange("tree.jobXpPer10Minutes", 20, 0, 100000);
    public static final ModConfigSpec.ConfigValue<List<? extends Double>> RELIABILITY = B
            .comment("Chance that a spell (heal, shield, zap, pet care) works, by the tier its branch has reached (1 to 5).",
                     "A failed try shows as a fizzle, costs a little sparkle and can be retried soon.")
            .defineList("tree.reliability", List.of(0.40, 0.55, 0.70, 0.85, 0.95), () -> 0.7, o -> o instanceof Double d && d >= 0 && d <= 1);

    // ---- sparkle (the fairy's energy)
    public static final ModConfigSpec.DoubleValue SPARKLE_BASE = B
            .comment("Sparkle pool of a fairy that has learned nothing yet.")
            .defineInRange("sparkle.base", 100.0, 1.0, 100000.0);
    public static final ModConfigSpec.DoubleValue SPARKLE_PER_NODE = B
            .comment("Extra sparkle pool for every tier the fairy has learned.")
            .defineInRange("sparkle.perNode", 4.0, 0.0, 10000.0);
    public static final ModConfigSpec.DoubleValue SPARKLE_REFILL = B
            .comment("Sparkle refilled per second (twice as fast while it perches).")
            .defineInRange("sparkle.refillPerSecond", 1.0, 0.0, 1000.0);
    public static final ModConfigSpec.DoubleValue SPARKLE_TREAT = B
            .comment("Sparkle a treat gives (a flower, sweet berries, sugar or a honey bottle; right-click the fairy with it).")
            .defineInRange("sparkle.treat", 25.0, 0.0, 10000.0);

    // ---- abilities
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
            .defineInRange("abilities.monsterRadius", 16, 4, 64);

    // ---- spells: they cost the fairy's own sparkle, never your XP. Healing tier 1 is free.
    public static final ModConfigSpec.BooleanValue HEAL = B.comment("Whether the fairy heals you when your health is low.").define("spells.heal", true);
    public static final ModConfigSpec.DoubleValue HEAL_BELOW = B.comment("Heal when your health is at or below this share of your maximum (0.4 = 40%). Tier 1 waits until 30%.").defineInRange("spells.healBelow", 0.4, 0.1, 0.9);
    public static final ModConfigSpec.DoubleValue HEAL_SMALL = B.comment("Tier 1 (Dewdrop, free): health restored (2 = one heart).").defineInRange("spells.healSmall", 2.0, 0.5, 40.0);
    public static final ModConfigSpec.DoubleValue HEAL_SHARE = B.comment("Tier 2 and up (Petal Balm): share of your maximum health restored.").defineInRange("spells.healShare", 0.25, 0.01, 1.0);
    public static final ModConfigSpec.IntValue HEAL_COST = B.comment("Sparkle one Petal Balm heal costs.").defineInRange("spells.healSparkle", 15, 0, 10000);
    public static final ModConfigSpec.IntValue HEAL_COOLDOWN = B.comment("Seconds between heals (each higher Healing tier shortens it a little).").defineInRange("spells.healCooldown", 45, 1, 3600);
    public static final ModConfigSpec.BooleanValue PET_CARE = B.comment("Whether the fairy heals your hurt tamed pets nearby.").define("spells.petCare", true);
    public static final ModConfigSpec.IntValue PET_HEAL_COST = B.comment("Sparkle one pet heal costs.").defineInRange("spells.petHealSparkle", 10, 0, 10000);
    public static final ModConfigSpec.BooleanValue SHIELD = B.comment("Whether the fairy shields you (Resistance I for 8 s) when monsters hurt you and your health is below 70%.").define("spells.shield", true);
    public static final ModConfigSpec.IntValue SHIELD_COST = B.comment("Sparkle one shield costs.").defineInRange("spells.shieldSparkle", 20, 0, 10000);
    public static final ModConfigSpec.IntValue SHIELD_COOLDOWN = B.comment("Seconds between shields.").defineInRange("spells.shieldCooldown", 40, 1, 3600);
    public static final ModConfigSpec.BooleanValue ZAP = B.comment("Whether the fairy zaps monsters that attack you. Never players, pets, peaceful animals or iron and snow golems.").define("spells.zap", true);
    public static final ModConfigSpec.DoubleValue ZAP_DAMAGE = B.comment("Damage per zap (magic damage; 2 = one heart).").defineInRange("spells.zapDamage", 3.0, 0.5, 40.0);
    public static final ModConfigSpec.IntValue ZAP_COST = B.comment("Sparkle per zap.").defineInRange("spells.zapSparkle", 5, 0, 1000);
    public static final ModConfigSpec.IntValue ZAP_INTERVAL = B.comment("Ticks between zaps (20 = one second).").defineInRange("spells.zapInterval", 30, 5, 400);
    public static final ModConfigSpec.IntValue ZAP_MEMORY = B.comment("Seconds the fairy keeps zapping a monster that is still after you, after it last hit you or you hit it.").defineInRange("spells.zapMemorySeconds", 30, 5, 600);
    public static final ModConfigSpec.BooleanValue HARVEST = B.comment("Server-wide switch for harvesting. A fairy only harvests once it has learned Training tier 3 (Helpful) and it is switched on in its menu.").define("spells.harvestAllowed", true);
    public static final ModConfigSpec.IntValue HARVEST_RADIUS = B.comment("How far (blocks) from you the fairy harvests.").defineInRange("spells.harvestRadius", 6, 2, 12);

    public static final ModConfigSpec.BooleanValue REVIVE = B
            .comment("Whether the fairy can bring you back when you would die (Rekindle, Healing tier 5). A Totem of Undying and other",
                     "mods' death protection (for example Charm of Undying) always go first; the fairy only steps in when nothing else did.")
            .define("spells.revive", true);
    public static final ModConfigSpec.IntValue REVIVE_SPARKLE = B
            .comment("Sparkle needed to cast Rekindle (it then uses all of it). With less, the fairy sacrifices itself instead:",
                     "it always saves you, then rests in its jar for 'sacrificeMinutes'.")
            .defineInRange("spells.reviveSparkle", 50, 0, 100000);
    public static final ModConfigSpec.DoubleValue REVIVE_CHANCE = B.comment("Chance that a Rekindle cast works (a sacrifice always works).").defineInRange("spells.reviveChance", 0.95, 0.0, 1.0);
    public static final ModConfigSpec.IntValue REVIVE_COOLDOWN = B.comment("Minutes before it can cast Rekindle again.").defineInRange("spells.reviveCooldownMinutes", 20, 0, 1440);
    public static final ModConfigSpec.IntValue SACRIFICE_MINUTES = B.comment("Minutes of online play the fairy rests after sacrificing itself.").defineInRange("spells.sacrificeMinutes", 60, 1, 1440);

    // ---- wild fairies
    public static final ModConfigSpec.BooleanValue WILD_FAIRIES = B
            .comment("Whether wild fairies appear (at night in flower forests, meadows, cherry groves and sunflower plains, and in lush caves).")
            .define("wild.spawn", true);
    public static final ModConfigSpec.BooleanValue WILD_HEAL = B.comment("Whether a wild fairy heals a hurt player who comes close (once, then it flies away).").define("wild.healOnTouch", true);
    public static final ModConfigSpec.BooleanValue WILD_CATCHING = B.comment("Whether wild fairies can be caught with a glass bottle.").define("wild.catching", true);

    public static final ModConfigSpec SPEC = B.build();

    private Config() {}
}
