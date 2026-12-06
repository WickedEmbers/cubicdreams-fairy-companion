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
    public static final ModConfigSpec.BooleanValue PETAL_HEARTS = B.comment("Whether the fairy gives you absorption hearts when a fight starts (Healing tier 3).").define("spells.petalHearts", true);
    public static final ModConfigSpec.IntValue PETAL_HEARTS_COST = B.comment("Sparkle per Petal hearts.").defineInRange("spells.petalHeartsSparkle", 12, 0, 10000);
    public static final ModConfigSpec.IntValue PETAL_HEARTS_COOLDOWN = B.comment("Seconds between Petal hearts.").defineInRange("spells.petalHeartsCooldown", 60, 1, 3600);
    public static final ModConfigSpec.IntValue HEARTSONG_SECONDS = B.comment("Heartsong (Healing tier 4): seconds of Regeneration I after each Petal Balm. 0 = off.").defineInRange("spells.heartsongSeconds", 5, 0, 60);
    public static final ModConfigSpec.BooleanValue HARVEST = B.comment("Server-wide switch for harvesting. A fairy only harvests once it has learned Training tier 3 (Helpful) and it is switched on in its menu.").define("spells.harvestAllowed", true);
    public static final ModConfigSpec.IntValue HARVEST_RADIUS = B.comment("How far (blocks) from you the fairy harvests.").defineInRange("spells.harvestRadius", 6, 2, 12);

    // ---- hazards and explorer (phase 4)
    public static final ModConfigSpec.IntValue FEATHERFALL_COST = B.comment("Sparkle per Featherfall (Slow Falling once you've fallen 3+ blocks, Hazards tier 2).").defineInRange("hazards.featherfallSparkle", 6, 0, 1000);
    public static final ModConfigSpec.IntValue SNACK_COST = B.comment("Sparkle per foraged snack (Hazards tier 2, when your hunger is at 3 drumsticks or less).").defineInRange("hazards.snackSparkle", 10, 0, 1000);
    public static final ModConfigSpec.IntValue SNACK_SECONDS = B.comment("Seconds between snacks.").defineInRange("hazards.snackSeconds", 300, 10, 36000);
    public static final ModConfigSpec.ConfigValue<List<? extends String>> SNACKS = B
            .comment("The snack the fairy forages, by biome: \"#biome_tag=item\" or \"biome_id=item\"; the first match wins, \"*\" is for everywhere else.")
            .defineListAllowEmpty("hazards.snacks", List.of("minecraft:lush_caves=minecraft:glow_berries", "#minecraft:is_jungle=minecraft:melon_slice",
                    "#minecraft:is_taiga=minecraft:sweet_berries", "#c:is_snowy=minecraft:sweet_berries", "#minecraft:is_ocean=minecraft:dried_kelp",
                    "#minecraft:is_beach=minecraft:dried_kelp", "#minecraft:is_river=minecraft:dried_kelp", "minecraft:cherry_grove=minecraft:honey_bottle",
                    "#minecraft:is_savanna=minecraft:carrot", "#c:is_desert=minecraft:baked_potato", "#minecraft:is_nether=minecraft:baked_potato",
                    "*=minecraft:apple"), () -> "*=minecraft:apple", o -> o instanceof String s && s.contains("="));
    public static final ModConfigSpec.IntValue EMBER_VEIL_COST = B.comment("Sparkle per Ember veil (puts you out, brief Fire Resistance; Hazards tier 3).").defineInRange("hazards.emberVeilSparkle", 12, 0, 1000);
    public static final ModConfigSpec.IntValue EMBER_VEIL_COOLDOWN = B.comment("Seconds between Ember veils.").defineInRange("hazards.emberVeilCooldown", 30, 1, 3600);
    public static final ModConfigSpec.IntValue AIR_BUBBLE_COST = B.comment("Sparkle per Air bubble (refills your air under water; Hazards tier 3).").defineInRange("hazards.airBubbleSparkle", 10, 0, 1000);
    public static final ModConfigSpec.IntValue AIR_BUBBLE_COOLDOWN = B.comment("Seconds between Air bubbles.").defineInRange("hazards.airBubbleCooldown", 20, 1, 3600);
    public static final ModConfigSpec.IntValue ANTIDOTE_COST = B.comment("Sparkle per Antidote (clears poison, wither, blindness, nausea, darkness; Hazards tier 4).").defineInRange("hazards.antidoteSparkle", 10, 0, 1000);
    public static final ModConfigSpec.IntValue ANTIDOTE_COOLDOWN = B.comment("Seconds between Antidotes.").defineInRange("hazards.antidoteCooldown", 20, 1, 3600);
    public static final ModConfigSpec.IntValue SAFE_HAVEN_COST = B.comment("Sparkle per Safe haven (back to safe ground from lava, drowning or the void; Hazards tier 5).").defineInRange("hazards.safeHavenSparkle", 30, 0, 1000);
    public static final ModConfigSpec.IntValue SAFE_HAVEN_COOLDOWN = B.comment("Seconds between Safe havens.").defineInRange("hazards.safeHavenCooldown", 60, 1, 3600);

    public static final ModConfigSpec.IntValue FIND_COST = B.comment("Sparkle per search in the Find tab (buildings cost double).").defineInRange("explorer.findSparkle", 10, 0, 1000);
    public static final ModConfigSpec.IntValue FIND_BIOME_RADIUS = B.comment("How far (blocks) a biome search reaches. Bigger searches take longer.").defineInRange("explorer.biomeRadius", 2048, 256, 6400);
    public static final ModConfigSpec.IntValue FIND_STRUCTURE_RADIUS = B.comment("How far (chunks) a building search reaches. Bigger searches take longer.").defineInRange("explorer.structureRadiusChunks", 48, 8, 100);
    public static final ModConfigSpec.IntValue FIND_ORE_RADIUS = B.comment("How far (blocks) an ore search reaches (loaded chunks only).").defineInRange("explorer.oreRadius", 32, 8, 64);
    public static final ModConfigSpec.IntValue FIND_BLOCK_RADIUS = B.comment("How far (blocks) a search for any block reaches (loaded chunks only).").defineInRange("explorer.blockRadius", 48, 8, 96);
    public static final ModConfigSpec.IntValue ERRAND_MINUTES = B.comment("Minutes of play the fairy is away on an errand (Explorer tier 5).").defineInRange("explorer.errandMinutes", 20, 1, 600);
    public static final ModConfigSpec.IntValue ERRAND_COOLDOWN_MINUTES = B.comment("Minutes after it comes back before the next errand.").defineInRange("explorer.errandCooldownMinutes", 40, 0, 6000);
    public static final ModConfigSpec.IntValue ERRAND_COST = B.comment("Sparkle an errand costs.").defineInRange("explorer.errandSparkle", 60, 0, 10000);
    public static final ModConfigSpec.ConfigValue<List<? extends String>> ERRAND_ITEMS = B
            .comment("What an errand can bring back (\"item=count\"), one picked at random.")
            .defineListAllowEmpty("explorer.errandItems", List.of("minecraft:oak_log=16", "minecraft:cobblestone=32", "minecraft:coal=8",
                    "minecraft:iron_ingot=4", "minecraft:bread=6", "minecraft:string=8", "minecraft:arrow=16", "minecraft:wheat_seeds=16",
                    "minecraft:feather=8", "minecraft:clay_ball=16"), () -> "minecraft:apple=4", o -> o instanceof String s && !s.isBlank());

    // ---- training (phase 3)
    public static final ModConfigSpec.BooleanValue PRANKS = B
            .comment("Whether untrained fairies play pranks (flip doors and gates, rummage in chests and toss out junk, nibble apples, poke you).",
                     "Pranks never touch redstone controls, iron doors, trapped or Lootr chests, or blocks in #cubicdreams_fairy_companion:never_touch.")
            .define("training.pranks", true);
    public static final ModConfigSpec.ConfigValue<List<? extends Double>> PRANK_MINUTES = B
            .comment("Average minutes between pranks by Training tier 0 (untrained) to 5. 0 = never. On duty it never pranks.")
            .defineList("training.prankMinutesByTier", List.of(3.0, 10.0, 10.0, 10.0, 15.0, 30.0), () -> 10.0, o -> o instanceof Double d && d >= 0 && d <= 1000);
    public static final ModConfigSpec.IntValue PRANK_HOME_RADIUS = B
            .comment("On a server (or a world opened to LAN), blocks are only pranked within this many blocks of the player's bed or marked",
                     "places, so a fairy never pranks someone else's base. Single-player worlds have no limit.")
            .defineInRange("training.prankHomeRadius", 48, 0, 512);
    public static final ModConfigSpec.ConfigValue<List<? extends Double>> DUTY_DRAIN = B
            .comment("Sparkle per second that being on duty costs, by Training tier 2 to 5. The fairy refills about 1 per second, so above",
                     "1 duty is short; it goes off duty below 30% sparkle and back on at 90%.")
            .defineList("training.dutyDrainByTier", List.of(2.0, 1.6, 1.3, 0.0), () -> 1.0, o -> o instanceof Double d && d >= 0 && d <= 100);
    public static final ModConfigSpec.IntValue GROWTH_DUST_SECONDS = B.comment("Seconds between sprinkles of growth dust (Training tier 3, on duty).").defineInRange("training.growthDustSeconds", 30, 5, 3600);
    public static final ModConfigSpec.IntValue GROWTH_DUST_COST = B.comment("Sparkle per sprinkle of growth dust.").defineInRange("training.growthDustSparkle", 5, 0, 1000);
    public static final ModConfigSpec.BooleanValue TRAINING_LUCK = B.comment("Whether a Devoted fairy (Training tier 5) gives you Luck while it's out.").define("training.luck", true);

    // ---- combat (phase 2): the fairy meddles; your weapon still does the real work
    public static final ModConfigSpec.BooleanValue COMBAT = B
            .comment("Whether the fairy joins fights at all (pestering, marking, meddling, Wild Magic). Each part can also be switched off",
                     "per fairy in its menu. Spark shots have their own switch (spells.zap).")
            .define("combat.enabled", true);
    public static final ModConfigSpec.ConfigValue<List<? extends Integer>> COMBAT_RADIUS = B
            .comment("How far (blocks) from you the fairy takes on monsters, by Combat tier 1 to 5. Monsters that aren't after you",
                     "are only pestered when you can see them and they are within 12 blocks.")
            .defineList("combat.radiusByTier", List.of(4, 8, 16, 24, 32), () -> 8, o -> o instanceof Integer i && i >= 2 && i <= 64);
    public static final ModConfigSpec.IntValue THISTLEDOWN_COST = B.comment("Sparkle per Thistledown (lift and drop, Combat tier 2+).").defineInRange("combat.thistledownSparkle", 8, 0, 1000);
    public static final ModConfigSpec.IntValue THISTLEDOWN_COOLDOWN = B.comment("Seconds between Thistledowns.").defineInRange("combat.thistledownCooldown", 18, 1, 600);
    public static final ModConfigSpec.IntValue PUSH_COST = B.comment("Sparkle per push (Meddle, Combat tier 3+: a monster right next to you is pushed back).").defineInRange("combat.pushSparkle", 4, 0, 1000);
    public static final ModConfigSpec.IntValue PUSH_COOLDOWN = B.comment("Seconds between pushes.").defineInRange("combat.pushCooldown", 8, 1, 600);
    public static final ModConfigSpec.IntValue FIZZLE_COST = B.comment("Sparkle to fizzle a hissing creeper (Meddle).").defineInRange("combat.fizzleSparkle", 12, 0, 1000);
    public static final ModConfigSpec.IntValue FIZZLE_COOLDOWN = B.comment("Seconds between creeper fizzles.").defineInRange("combat.fizzleCooldown", 15, 1, 600);
    public static final ModConfigSpec.IntValue LURE_COST = B.comment("Sparkle to lure a monster away for a few seconds (Meddle).").defineInRange("combat.lureSparkle", 10, 0, 1000);
    public static final ModConfigSpec.IntValue LURE_COOLDOWN = B.comment("Seconds between lures.").defineInRange("combat.lureCooldown", 25, 1, 600);
    public static final ModConfigSpec.BooleanValue MAGELIGHT_LIGHT = B
            .comment("Whether marked monsters give off light (Magelight, Combat tier 3+), with the same invisible light blocks as the fairy's own light.")
            .define("combat.magelightLight", true);
    public static final ModConfigSpec.IntValue WILD_MAGIC_COST = B.comment("Sparkle per Wild Magic spell (Combat tier 5).").defineInRange("combat.wildMagicSparkle", 25, 0, 1000);
    public static final ModConfigSpec.IntValue WILD_MAGIC_COOLDOWN = B.comment("Seconds between Wild Magic spells.").defineInRange("combat.wildMagicCooldown", 30, 1, 600);

    public static final ModConfigSpec.BooleanValue REVIVE = B
            .comment("Whether the fairy can bring you back when you would die (Rekindle, Healing tier 5). A Totem of Undying and other",
                     "mods' death protection (for example Charm of Undying) always go first; the fairy only steps in when nothing else did.")
            .define("spells.revive", true);
    public static final ModConfigSpec.IntValue REVIVE_SPARKLE = B
            .comment("Sparkle needed to cast Rekindle (it then uses all of it). With less, the fairy sacrifices itself instead:",
                     "it always saves you, then rests in its jar for 'sacrificeMinutes'.")
            .defineInRange("spells.reviveSparkle", 50, 0, 100000);
    public static final ModConfigSpec.DoubleValue REVIVE_CHANCE = B.comment("Chance that a Rekindle cast works (a sacrifice always works).").defineInRange("spells.reviveChance", 0.95, 0.0, 1.0);
    public static final ModConfigSpec.IntValue REVIVE_COOLDOWN = B.comment("Extra seconds before Rekindle can be cast again. 0 by default: casting drains all sparkle, so a second death soon after makes it sacrifice itself instead.").defineInRange("spells.reviveCooldownSeconds", 0, 0, 86400);
    public static final ModConfigSpec.IntValue SACRIFICE_MINUTES = B.comment("Minutes of online play the fairy rests after sacrificing itself.").defineInRange("spells.sacrificeMinutes", 60, 1, 1440);

    // ---- wild fairies
    public static final ModConfigSpec.BooleanValue WILD_FAIRIES = B
            .comment("Whether wild fairies appear (at night in flower forests, meadows, cherry groves and sunflower plains, and in lush caves).")
            .define("wild.spawn", true);
    public static final ModConfigSpec.BooleanValue WILD_HEAL = B.comment("Whether a wild fairy heals a hurt player who comes close (once, then it flies away).").define("wild.healOnTouch", true);
    public static final ModConfigSpec.BooleanValue BOTTLE_STARTS_FAIRY = B
            .comment("Whether an empty Fairy Bottle gives a player with no fairy a brand-new one (the 0.8 way). Off: fairies are befriended:",
                     "catch a wild fairy in a glass bottle, release it (sneak + use the jar) and grant its five flower wishes.")
            .define("wild.bottleStartsFairy", false);
    public static final ModConfigSpec.IntValue GIFT_MINUTES = B
            .comment("Average minutes between gifts from a very happy fairy (happiness 100). Less happy fairies bring them less often;",
                     "below half happiness, none. 0 = no gifts.")
            .defineInRange("personality.giftMinutes", 10, 0, 600);
    public static final ModConfigSpec.BooleanValue WILD_CATCHING = B.comment("Whether wild fairies can be caught with a glass bottle.").define("wild.catching", true);

    public static final ModConfigSpec.BooleanValue NO_GRIEF = B
            .comment("No-grief mode: when true, fairies follow the mobGriefing game rule and protection mods that use it, so harvesting,",
                     "shearing and other work that changes blocks stops where mobs may not grief. Off by default: fairies work everywhere.")
            .define("general.noGrief", false);

    public static final ModConfigSpec.BooleanValue DEBUG_LOG = B
            .comment("Play-test log: writes what the fairy decides and why (targets, warnings, items it skips, spells, errands) to logs/latest.log,",
                     "in lines starting with [FairyDebug]. Players show as a short tag, never by name. Off by default; changes apply at once.")
            .define("debug.log", false);

    public static final ModConfigSpec SPEC = B.build();

    private Config() {}
}
