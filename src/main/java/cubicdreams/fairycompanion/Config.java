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
            .comment("Allow survival players to create a first fairy with /fairy summon. Normally requires cheats or Creative.",
                     "Set this to false on older worlds to use the new default. /fairy recall is always available for recovery.")
            .define("general.allowSummonCommand", false);

    public static final ModConfigSpec.DoubleValue SPEED = B
            .comment("Overall flight speed of the fairy. 1.0 was the speed of 0.7.0 and older, which players found too fast.")
            .defineInRange("movement.speed", 0.6, 0.2, 2.0);

    // ---- the skill tree
    public static final ModConfigSpec.IntValue STARTING_POINTS = B
            .comment("Tree points a new fairy starts with. 0.38.0: none; she earns her first point in her first half hour or so.")
            .defineInRange("tree.newFairyPoints", 0, 0, 25);
    public static final ModConfigSpec.IntValue POINT_BASE = B
            .comment("Fairy XP for the first earned point. Each further point costs 'pointXpStep' more.",
                     "She earns XP from time together, her jobs, fights, discoveries and your own work, faster when happy and at night.",
                     "With the defaults, all 25 points take 4,600 fairy XP: about 16 hours for a player who keeps busy.")
            .defineInRange("tree.firstPointXp", 100, 1, 100000);
    public static final ModConfigSpec.IntValue POINT_STEP = B
            .comment("Extra fairy XP for each further point.")
            .defineInRange("tree.pointXpStep", 7, 0, 100000);
    public static final ModConfigSpec.IntValue XP_PER_MINUTE = B
            .comment("Fairy XP for every minute it spends out with you (only while you are active, not AFK).")
            .defineInRange("tree.xpPerMinute", 1, 0, 1000);
    public static final ModConfigSpec.IntValue TOGETHER_XP_CAP = B
            .comment("Most raw fairy XP per fairy in 10 minutes from things done together: her jobs, fights, discoveries and your work",
                     "(placing lights, building, mining, picking up, fighting). Happiness and night still multiply it. Time and bosses don't count.")
            .defineInRange("tree.togetherXpPer10Minutes", 30, 0, 100000);
    public static final ModConfigSpec.ConfigValue<List<? extends Double>> RELIABILITY = B
            .comment("Chance that an ability works, by the tier its branch has reached (1 to 5). Focus adds to it.",
                     "A failed try shows as a fizzle; an emergency ability tries again after about a second. Rekindle's sacrifice never fails.")
            .defineList("tree.reliability", List.of(0.50, 0.60, 0.70, 0.80, 0.90), () -> 0.7, o -> o instanceof Double d && d >= 0 && d <= 1);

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
    public static final ModConfigSpec.BooleanValue HIGHLIGHT = B
            .comment("Whether treasure sense outlines what it found through walls (only the fairy's owner sees it).")
            .define("abilities.highlight", true);
    public static final ModConfigSpec.IntValue HIGHLIGHT_SECONDS = B
            .comment("How long highlights (and the fairy-dust trail to a find) stay visible (seconds).")
            .defineInRange("abilities.highlightSeconds", 30, 2, 120);


    public static final ModConfigSpec.BooleanValue MONSTER_WARNINGS = B
            .comment("Whether the fairy warns you about monsters that are after you from behind or out of sight, and about creepers about to explode.")
            .define("abilities.monsterWarnings", true);
    public static final ModConfigSpec.IntValue MONSTER_RADIUS = B
            .comment("How far (blocks) monster warnings reach.")
            .defineInRange("abilities.monsterRadius", 16, 4, 64);

    // ---- spells: they cost the fairy's own sparkle, never your XP. Healing tier 1 is free.
    public static final ModConfigSpec.BooleanValue HEAL = B.comment("Server-wide switch for healing (the Healing tree: Dewdrop, Petal Balm, Heartsong, Bloom). Rekindle has its own switch.").define("spells.heal", true);
    public static final ModConfigSpec.DoubleValue ZAP_DAMAGE = B.comment("Spark shots (Sting, Combat tier 3): damage per shot before fighting-style and arch-enemy bonuses (magic damage; 2 = one heart). Wild fairies and Swarm spirits do half.").defineInRange("spells.zapDamage", 3.0, 0.5, 40.0);
    public static final ModConfigSpec.IntValue ZAP_COST = B.comment("Sparkle per spark shot.").defineInRange("spells.zapSparkle", 5, 0, 1000);
    public static final ModConfigSpec.IntValue ZAP_INTERVAL = B.comment("Ticks between spark shots (20 = one second), before fighting-style changes.").defineInRange("spells.zapInterval", 30, 5, 400);
    public static final ModConfigSpec.BooleanValue HARVEST = B.comment("Server-wide switch for farm help: planting saplings, flowers and seeds (Companion 2); harvesting, shearing, milking, growth dust (Companion 3).").define("spells.harvestAllowed", true);

    public static final ModConfigSpec.ConfigValue<List<? extends String>> HANDS_OFF = B
            .comment("0.33.0: items fairies never plant, eat, wish for or take as treats: a mod id (all its items), an item id, or \"#tag\".",
                    "Mystical Agriculture's seeds are in the common seeds tag but are far too precious to eat or plant on a whim.")
            .defineListAllowEmpty("general.handsOff", List.of("mysticalagriculture", "mysticalagradditions", "mysticalcustomization", "#cubicdreams_fairy_companion:hands_off"),
                    () -> "mysticalagriculture", o -> o instanceof String s && !s.isBlank());

    // ---- hazards and explorer (phase 4)
    public static final ModConfigSpec.IntValue FEATHERFALL_COST = B.comment("Sparkle per Featherfall (Slow Falling once you've fallen 3+ blocks, 2+ from tier 3; Hazards tier 2).").defineInRange("hazards.featherfallSparkle", 6, 0, 1000);
    public static final ModConfigSpec.IntValue SNACK_COST = B.comment("Sparkle per morsel (Watchful, Hazards tier 3: when your food is at 3 drumsticks or less or your health below 40%; how often is hazards.morselCooldown).").defineInRange("hazards.snackSparkle", 10, 0, 1000);
    public static final ModConfigSpec.ConfigValue<List<? extends String>> SNACKS = B
            .comment("The morsel the fairy forages, by biome: \"#biome_tag=item\" or \"biome_id=item\"; the first match wins, \"*\" is for everywhere else.")
            .defineListAllowEmpty("hazards.snacks", List.of("minecraft:lush_caves=minecraft:glow_berries", "#minecraft:is_jungle=minecraft:melon_slice",
                    "#minecraft:is_taiga=minecraft:sweet_berries", "#c:is_snowy=minecraft:sweet_berries", "#minecraft:is_ocean=minecraft:dried_kelp",
                    "#minecraft:is_beach=minecraft:dried_kelp", "#minecraft:is_river=minecraft:dried_kelp", "minecraft:cherry_grove=minecraft:honey_bottle",
                    "#minecraft:is_savanna=minecraft:carrot", "#c:is_desert=minecraft:baked_potato", "#minecraft:is_nether=minecraft:baked_potato",
                    "*=minecraft:apple"), () -> "*=minecraft:apple", o -> o instanceof String s && s.contains("="));
    public static final ModConfigSpec.IntValue AIR_BUBBLE_COST = B.comment("Sparkle per Air bubble (refills your air under water; Hazards tier 2).").defineInRange("hazards.airBubbleSparkle", 10, 0, 1000);

    public static final ModConfigSpec.IntValue FIND_COST = B.comment("Sparkle per search in the Find tab (buildings cost double).").defineInRange("explorer.findSparkle", 10, 0, 1000);

    // ---- training (phase 3)
    public static final ModConfigSpec.BooleanValue PRANKS = B
            .comment("Whether untrained fairies play pranks (flip doors and gates, rummage in chests and toss out junk, nibble apples, poke you).",
                     "Pranks never touch redstone controls, iron doors, trapped or Lootr chests, or blocks in #cubicdreams_fairy_companion:never_touch.")
            .define("training.pranks", true);
    public static final ModConfigSpec.IntValue PRANK_HOME_RADIUS = B
            .comment("On a server (or a world opened to LAN), blocks are only pranked within this many blocks of the player's bed or marked",
                     "places, so a fairy never pranks someone else's base. Single-player worlds have no limit.")
            .defineInRange("training.prankHomeRadius", 48, 0, 512);
    public static final ModConfigSpec.IntValue GROWTH_DUST_SECONDS = B.comment("Seconds between sprinkles of growth dust (Companion tier 3, farm help).").defineInRange("training.growthDustSeconds", 30, 5, 3600);
    public static final ModConfigSpec.IntValue GROWTH_DUST_COST = B.comment("Sparkle per sprinkle of growth dust.").defineInRange("training.growthDustSparkle", 5, 0, 1000);

    // ---- combat (phase 2): the fairy meddles; your weapon still does the real work
    public static final ModConfigSpec.BooleanValue COMBAT = B
            .comment("Whether the fairy joins fights at all (pestering, marking, meddling, spark shots, Hex, Swarm, Wild Magic).",
                     "Each part can also be switched off per fairy in its menu.")
            .define("combat.enabled", true);
    public static final ModConfigSpec.ConfigValue<List<? extends Integer>> COMBAT_RADIUS = B
            .comment("How far (blocks) from you the fairy takes on monsters, by Combat tier 1 to 5. Monsters that aren't after you",
                     "are only pestered when you can see them and they are within 12 blocks.")
            .defineList("combat.radiusByTier", List.of(4, 8, 12, 16, 24), () -> 8, o -> o instanceof Integer i && i >= 2 && i <= 64);
    public static final ModConfigSpec.IntValue THISTLEDOWN_COST = B.comment("Sparkle per Thistledown (lift and drop, Combat tier 3+).").defineInRange("combat.thistledownSparkle", 8, 0, 1000);
    public static final ModConfigSpec.IntValue THISTLEDOWN_COOLDOWN = B.comment("Seconds between Thistledowns.").defineInRange("combat.thistledownCooldown", 18, 1, 600);
    public static final ModConfigSpec.IntValue PUSH_COST = B.comment("Sparkle per push (Meddle, Combat tier 2+: a monster right next to you is pushed back).").defineInRange("combat.pushSparkle", 4, 0, 1000);
    public static final ModConfigSpec.DoubleValue POKE_DAMAGE = B.comment("Damage of a poke (Combat tier 1+, free; +25% per tier above 1). Pokes never take a monster below a quarter of its health.")
            .defineInRange("combat.pokeDamage", 1.0, 0.0, 20.0);
    public static final ModConfigSpec.IntValue POKE_SECONDS = B.comment("Seconds between pokes.").defineInRange("combat.pokeSeconds", 2, 1, 60);
    public static final ModConfigSpec.IntValue PUSH_COOLDOWN
 = B.comment("Seconds between pushes.").defineInRange("combat.pushCooldown", 8, 1, 600);
    public static final ModConfigSpec.IntValue FIZZLE_COST = B.comment("Sparkle to fizzle a hissing creeper (Meddle).").defineInRange("combat.fizzleSparkle", 12, 0, 1000);
    public static final ModConfigSpec.IntValue FIZZLE_COOLDOWN = B.comment("Seconds between creeper fizzles.").defineInRange("combat.fizzleCooldown", 15, 1, 600);
    public static final ModConfigSpec.IntValue LURE_COST = B.comment("Sparkle to lure a monster away for a few seconds (Meddle).").defineInRange("combat.lureSparkle", 10, 0, 1000);
    public static final ModConfigSpec.IntValue LURE_COOLDOWN = B.comment("Seconds between lures.").defineInRange("combat.lureCooldown", 25, 1, 600);
    public static final ModConfigSpec.BooleanValue MAGELIGHT_LIGHT = B
            .comment("Whether marked monsters give off light (Magelight, Combat tier 2+), with the same invisible light blocks as the fairy's own light.")
            .define("combat.magelightLight", true);
    public static final ModConfigSpec.IntValue WILD_MAGIC_COST = B.comment("Sparkle per Wild Magic spell (Combat tier 5).").defineInRange("combat.wildMagicSparkle", 25, 0, 1000);
    public static final ModConfigSpec.IntValue WILD_MAGIC_COOLDOWN = B.comment("Seconds between Wild Magic spells.").defineInRange("combat.wildMagicCooldown", 30, 1, 600);

    public static final ModConfigSpec.BooleanValue REVIVE = B
            .comment("Whether the fairy can bring you back when you would die (Rekindle, Healing tier 5). A Totem of Undying and other",
                     "mods' death protection (for example Charm of Undying) always go first; the fairy only steps in when nothing else did.")
            .define("spells.revive", true);

    // ---- wild fairies
    public static final ModConfigSpec.BooleanValue WILD_FAIRIES = B
            .comment("Whether wild fairies appear (at night anywhere in the Overworld, more in flower forests, meadows, cherry groves and sunflower plains, and at any time in caves).")
            .define("wild.spawn", true);
    public static final ModConfigSpec.DoubleValue WILD_SPAWN_CHANCE = B
            .comment("Chance that a natural wild-fairy spawn try succeeds. Each success brings a group (wild.groupMin to wild.largestGroup).",
                     "Lower = rarer. 0.38.0 (review): 0.25, twice as many at night as before (was 0.125, key wild.spawnChance).")
            .defineInRange("wild.nightSpawnChance", 0.25, 0.0, 1.0);
    public static final ModConfigSpec.DoubleValue WILD_FULL_MOON = B
            .comment("On full-moon nights wild fairies spawn this many times as often, and fairy circles fill this many times faster. 1 = no boost.")
            .defineInRange("wild.fullMoonBoost", 3.0, 1.0, 10.0);
    public static final ModConfigSpec.IntValue WILD_GROUP_MIN = B.comment("Smallest group of wild fairies that spawns together (1 = some fly alone).").defineInRange("wild.groupMin", 1, 1, 8);
    public static final ModConfigSpec.IntValue WILD_GROUP_MAX = B.comment("Largest group of wild fairies that spawns together. 0.38.0: 2 (was 3, key wild.groupMax).").defineInRange("wild.largestGroup", 2, 1, 8);
    public static final ModConfigSpec.DoubleValue WILD_ALONE_CHANCE = B.comment("Chance that a spawn is a single fairy instead of a group.").defineInRange("wild.aloneChance", 0.15, 0.0, 1.0);
    public static final ModConfigSpec.BooleanValue WILD_HEAL = B.comment("Whether a wild fairy heals a hurt player who comes close (once, then it flies away).").define("wild.healOnTouch", true);
    public static final ModConfigSpec.BooleanValue BOTTLE_STARTS_FAIRY = B
            .comment("Whether an empty Fairy Bottle gives a player with no fairy a brand-new one (the 0.8 way). Off: fairies are befriended:",
                     "walk up to a wild fairy with an empty hand, right-click her and grant her wishes (a caught fairy in a jar is never befriended).")
            .define("wild.bottleStartsFairy", false);
    public static final ModConfigSpec.IntValue CIRCLE_SPACING = B.comment("0.35.0: how rare natural fairy circles are, like vanilla villages (34, or about 68 with Sparse Structures): one possible spot per this many by this many chunks, at least half that apart. Many spots stay empty when the biome or ground doesn't suit. Only affects chunks generated after the change.").defineInRange("wild.circleSpacing", 24, 8, 128);
    public static final ModConfigSpec.IntValue CIRCLE_FAIRIES = B.comment("0.35.0: how many wild fairies live at a natural circle at most. The first time a player comes near, it already has a crowd of about half to two thirds of this. 0.38.0: 24 (was 16, key wild.circleFairies); the sanctuary is 1 block per fairy.").defineInRange("wild.circleCrowd", 24, 4, 24);
    public static final ModConfigSpec.BooleanValue GUIDE_FROM_CIRCLE = B.comment("0.34.0: the first time a player steps into a fairy circle, its fairies give them \"A Fairy's Guide to Fairies\" (once per player). A book and a Fairy Treat craft another either way.").define("wild.guideFromCircle", true);
    public static final ModConfigSpec.IntValue GIFT_MINUTES = B
            .comment("Average minutes between gifts from a very happy fairy (happiness 100). Less happy fairies bring them less often;",
                     "below half happiness, none. 0 = no gifts.")
            .defineInRange("personality.giftMinutes", 10, 0, 600);
    public static final ModConfigSpec.BooleanValue WILD_CATCHING = B.comment("Whether wild fairies can be caught with a glass bottle.").define("wild.catching", true);
    public static final ModConfigSpec.IntValue WILD_WISHES_MIN = B.comment("Fewest rounds a fairy you're befriending asks for (one group each: flowers, sweets, fruit, shiny, seeds, colourful, soft, golden; five kinds of it, from things you've had).").defineInRange("wild.wishesMin", 3, 1, 8);
    public static final ModConfigSpec.IntValue WILD_WISHES_MAX = B.comment("Most rounds a released fairy asks for (picked at random between min and max for each fairy).").defineInRange("wild.wishesMax", 3, 1, 8);
    public static final ModConfigSpec.BooleanValue WILD_HOUSE_LURE = B.comment("Whether a fairy house draws wild fairies within 32 blocks: they circle it and slip inside now and then.").define("wild.houseLure", true);
    public static final ModConfigSpec.BooleanValue WILD_TRAITS = B.comment("0.31.0: whether wild fairies have a trait that changes befriending (Shy flees runners, Bold has longer rounds, Cheeky fakes one wish, Dreamy forgets once, Diligent shows her wishes slowly). The fairy keeps the trait when she becomes yours.").define("wild.traits", true);
    public static final ModConfigSpec.BooleanValue MOON_DANCE = B.comment("0.31.0: on full-moon nights the fairies of a natural circle dance in a ring; watch from just outside it for 30 seconds, without stepping in, for a night blessing (night vision and slow falling for 5 minutes).").define("wild.moonDance", true);
    public static final ModConfigSpec.DoubleValue MOON_DANCE_BEFRIEND = B.comment("0.31.0: chance that one of the dancers also befriends you when you earn the night blessing (only while 4 or more dance).").defineInRange("wild.moonDanceBefriendChance", 0.25, 0.0, 1.0);
    public static final ModConfigSpec.BooleanValue CIRCLE_STANDING = B.comment("0.31.0: each fairy circle remembers how you treat it (killing monsters near it, planting flowers, Fairy Treats on the stone; breaking blocks next to it costs). Higher standing: a bigger sanctuary for you, faster refilling, greetings and a small daily gift at the stone.").define("wild.circleStanding", true);
    public static final ModConfigSpec.BooleanValue CIRCLE_REQUESTS = B.comment("Let nearby wild circles invite players to help with a keepsake, a cobweb or a lost fairy.").define("wild.circleRequests", true);
    public static final ModConfigSpec.DoubleValue CIRCLE_REQUEST_CHANCE = B.comment("Chance per minute for a circle with a player within 48 blocks to offer help requests, subject to personal and nearby cooldowns.").defineInRange("wild.circleRequestChance", 0.05, 0.0, 1.0);
    public static final ModConfigSpec.BooleanValue CRIT_SPARK = B.comment("0.31.0: when you land a critical hit on a monster, the fairy out who knows Sting (Combat 3) follows it up with a small spark (at most every 2 seconds, half a spark's sparkle and 60% of its damage).").define("combat.critSpark", true);
    public static final ModConfigSpec.BooleanValue SWARM_GATHER = B.comment("0.31.0: Swarm spirits ring above you for 1.5 seconds, then dive in together (the Swarm lasts that much longer).").define("combat.swarmGather", true);
    public static final ModConfigSpec.BooleanValue ELYTRA_FORMATION = B.comment("0.31.0: while you fly with an elytra, your fairies fly in a V behind you.").define("companion.elytraFormation", true);
    public static final ModConfigSpec.BooleanValue ELYTRA_BOOST = B.comment("0.31.0: with Hazards 2, a fairy gives you a small push while you glide, once a minute, when you're slowing down.").define("hazards.elytraBoost", true);
    public static final ModConfigSpec.BooleanValue FOCUS_VISIBLE = B.comment("0.31.0: in Focus a fairy glows with a slow pulse and doesn't chatter while idle (warnings and reactions still come).").define("companion.focusVisible", true);
    public enum Preset { CALM, NORMAL, CHAOTIC }
    public static final ModConfigSpec.EnumValue<Preset> PRESET = B
            .comment("0.32.0: how lively fairies are overall. CALM: pranks a third as often, chatter half as often, half as curious.",
                     "NORMAL: as set below. CHAOTIC: pranks twice as often, chatter more often, half again as curious.",
                     "Only settings still at their default follow the preset: a value you changed yourself always wins.")
            .defineEnum("general.preset", Preset.NORMAL);

    /** {@code value}, scaled by the preset when it is still at its default. */
    private static double preset(ModConfigSpec.ConfigValue<? extends Number> v, double calm, double chaotic) {
        double x = v.get().doubleValue();
        if (x != v.getDefault().doubleValue()) return x;
        return switch (PRESET.get()) { case CALM -> x * calm; case CHAOTIC -> x * chaotic; case NORMAL -> x; };
    }
    /** Average minutes between pranks, after the preset. */
    public static double prankMinutes() { return preset(PRANK_MINUTES, 3.0, 0.5); }
    /** Minutes between chatter, after the preset (at least 1). */
    public static int chatterMinutes() { return Math.max(1, (int) Math.round(preset(CHATTER_MINUTES, 2.0, 0.6))); }
    /** How curious, after the preset. */
    public static double curiosity() { return preset(CURIOSITY, 0.5, 1.5); }

    public static final ModConfigSpec.BooleanValue RESPECT_CLAIMS = B.comment("0.32.0: pranks only change blocks you could break yourself (asks land-claim mods such as FTB Chunks through the normal block-break event, without breaking anything).").define("general.respectClaims", true);
    public static final ModConfigSpec.IntValue WILD_STRIKES = B.comment("Wrong gifts (anything not on her wish list) before a fairy you're befriending flies off. Iron sends her off at once.").defineInRange("wild.wrongGifts", 3, 1, 20);
    public static final ModConfigSpec.BooleanValue IRON_BOTHERS = B.comment("Whether fairies mind iron you wear or hold: wild ones keep 2 blocks away plus 2 per piece, yours lose a little happiness (never below 50) and grumble now and then.").define("wild.ironBothers", true);
    public static final ModConfigSpec.IntValue WILD_GIFT_MEMORY = B.comment("How many of your latest gifts that won a round fairies remember (fairies gossip): their kinds are left out of new wish lists while other kinds are left.").defineInRange("wild.giftMemory", 10, 0, 100);

    public static final ModConfigSpec.IntValue WILD_ROUND_MINUTES = B
            .comment("0.28.0: minutes a fairy you're befriending waits for each wish (she follows you meanwhile); the clock starts again when a round is won. She warns you one",
                     "minute before, then flies off. 0 = no limit.")
            .defineInRange("wild.roundMinutes", 5, 0, 600);
    public static final ModConfigSpec.DoubleValue JAR_HEAL_SHARE = B
            .comment("0.38.0 (review): share of your max health a fairy in a jar heals (she also cures every harmful effect and puts out fire).",
                     "Was a full heal. 0.38.0 also removed wild.jarBefriendSeconds: befriending starts by right-clicking a wild fairy with an empty hand.")
            .defineInRange("wild.jarHealShare", 0.5, 0.05, 1.0);
    public static final ModConfigSpec.IntValue JAR_MINUTES = B
            .comment("0.28.0: minutes a fairy stays in a jar, ready to heal you fully (use the jar). Then she pops out, pokes you and flies off.")
            .defineInRange("wild.jarMinutes", 15, 1, 600);
    public static final ModConfigSpec.IntValue SHUN_MINUTES = B
            .comment("0.28.0: breaking a natural fairy circle's heart stone: minutes no fairy befriends you, the circles push you out and angry fairies pester you.",
                     "0.38.0 (review): 30 (was 15, key wild.shunMinutes). Each further crime while shunned adds this much again, up to wild.shunMostMinutes.")
            .defineInRange("wild.shunLength", 30, 0, 600);
    public static final ModConfigSpec.IntValue SHUN_MAX_MINUTES = B
            .comment("0.38.0: the longest a shun can stack up to, in minutes.")
            .defineInRange("wild.shunMostMinutes", 120, 0, 6000);
    public static final ModConfigSpec.DoubleValue SWARM_STING = B
            .comment("0.38.0: the most damage per second a swarm of angry fairies does to you (a hostile circle, or the minute after you break a heart stone).",
                     "Half a point per fairy within 6 blocks, up to this. No health floor: run!")
            .defineInRange("wild.swarmSting", 3.0, 0.0, 100.0);

    public static final ModConfigSpec.BooleanValue NO_GRIEF = B
            .comment("No-grief mode: when true, fairies follow the mobGriefing game rule and protection mods that use it, so harvesting,",
                     "shearing and other work that changes blocks stops where mobs may not grief. Off by default: fairies work everywhere.")
            .define("general.noGrief", false);

    public static final ModConfigSpec.BooleanValue DEBUG_LOG = B
            .comment("Play-test log: writes what the fairy decides and why (targets, warnings, items it skips, spells, errands) to logs/latest.log,",
                     "in lines starting with [FairyDebug]. Players show as a short tag, never by name. Off by default; changes apply at once.")
            .define("debug.log", false);

    // ================================================================== 1.0
    public static final ModConfigSpec.IntValue MAX_OUT = B
            .comment("How many fairies a player can have out at once (1 to 8). Each one is her own companion with her own skills.",
                     "1.0.0 (play test 3): default 5 and up to 8 (was 4 and up to 5, key general.fairiesOut).")
            .defineInRange("general.fairiesOutAtOnce", 5, 1, 8);
    public static final ModConfigSpec.IntValue RESET_MINUTES = B
            .comment("Minutes between two tree resets of the same fairy (the Reset button in her Tree tab).")
            .defineInRange("tree.resetMinutes", 60, 0, 100000);

    /** The value for a tier (1 to 5) from a per-tier list; the last value repeats, tier 0 gives the first. */
    public static double byTier(List<? extends Number> l, int tier) {
        if (l.isEmpty()) return 0;
        return l.get(Math.max(0, Math.min(l.size() - 1, tier - 1))).doubleValue();
    }

    private static ModConfigSpec.ConfigValue<List<? extends Double>> doubles(String path, List<Double> def, String... comment) {
        return B.comment(comment).defineList(path, def, () -> 0.0, o -> o instanceof Number n && n.doubleValue() >= 0);
    }

    private static ModConfigSpec.ConfigValue<List<? extends Integer>> ints(String path, List<Integer> def, String... comment) {
        return B.comment(comment).defineList(path, def, () -> 0, o -> o instanceof Integer n && n >= 0);
    }

    // ---- Healing and protection
    public static final ModConfigSpec.ConfigValue<List<? extends Double>> DEWDROP_PERCENT = doubles("healing.dewdropHeal",
            List.of(8.0, 9.0, 10.0, 11.0, 12.0), "Dewdrop heal in percent of max health, by Healing tier 1 to 5. Free. (1.3.0, skills review: was 5 to 12 under the key dewdropHealPercent; 0.38.0: was 5 to 18)");
    public static final ModConfigSpec.ConfigValue<List<? extends Integer>> DEWDROP_COOLDOWN = ints("healing.dewdropWait",
            List.of(45, 40, 35, 32, 30), "Seconds between Dewdrops, by Healing tier 1 to 5. (1.3.0, skills review: was 60 to 30 under the key dewdropSeconds; 0.38.0: was 60 to 20)");
    public static final ModConfigSpec.IntValue BALM_SPARKLE = B.comment("Sparkle Petal Balm costs (puts out fire, cures poison; more from tier 3).")
            .defineInRange("healing.balmSparkle", 10, 0, 1000);
    public static final ModConfigSpec.ConfigValue<List<? extends Integer>> BALM_COOLDOWN = ints("healing.balmCooldown",
            List.of(30, 30, 20, 20, 15), "Seconds between Balms, by Healing tier 1 to 5.");
    public static final ModConfigSpec.IntValue WARD_SPARKLE = B.comment("Sparkle Petal ward costs (a shield as a fight starts).")
            .defineInRange("healing.wardSparkle", 12, 0, 1000);
    public static final ModConfigSpec.IntValue WARD_COOLDOWN = B.comment("Seconds between Petal wards (0.38.0: was 40).")
            .defineInRange("healing.wardCooldownSeconds", 90, 1, 3600);
    public static final ModConfigSpec.IntValue WARD_SECONDS = B.comment("How long Petal ward (Resistance I) lasts, in seconds. 0.38.0: the same at every tier; hearts, steadiness",
                    "and explosion protection are now their own abilities (Rooted, Petal hearts, Blast guard).")
            .defineInRange("healing.wardLengthSeconds", 15, 1, 600);
    public static final ModConfigSpec.IntValue ROOTED_COOLDOWN = B.comment("0.38.0: seconds between Rooted (Healing 3: knockback resistance when a fight starts near a drop, lava or deep water).")
            .defineInRange("healing.rootedCooldownSeconds", 90, 1, 3600);
    public static final ModConfigSpec.IntValue HEARTS_COOLDOWN = B.comment("0.38.0: seconds between Petal hearts (Healing 4: two golden hearts when you drop below half health in a fight).")
            .defineInRange("healing.petalHeartsCooldownSeconds", 120, 1, 3600);
    public static final ModConfigSpec.IntValue BLAST_COOLDOWN = B.comment("0.38.0: seconds between Blast guards (Healing 4: explosions hurt half as much when a creeper hisses or TNT is lit near you).")
            .defineInRange("healing.blastGuardCooldownSeconds", 60, 1, 3600);
    public static final ModConfigSpec.IntValue REKINDLE_LOCK = B.comment("0.38.0: after any of your fairies Rekindles you, no other can for this many minutes.")
            .defineInRange("healing.rekindleLockMinutes", 10, 0, 1440);
    public static final ModConfigSpec.IntValue HEARTSONG_SPARKLE = B.comment("Sparkle Heartsong (group heal, Healing 3) costs.")
            .defineInRange("healing.heartsongSparkle", 20, 0, 1000);
    public static final ModConfigSpec.IntValue HEARTSONG_COOLDOWN = B.comment("Seconds between Heartsongs (0.38.0: was 45).")
            .defineInRange("healing.heartsongCooldownSeconds", 60, 1, 3600);
    public static final ModConfigSpec.ConfigValue<List<? extends Integer>> HEARTSONG_RADIUS = ints("healing.heartsongRadius",
            List.of(8, 8, 8, 12, 16), "Heartsong radius in blocks, by Healing tier 1 to 5 (it starts at tier 3).");
    public static final ModConfigSpec.ConfigValue<List<? extends Double>> HEARTSONG_PERCENT = doubles("healing.heartsongPercent",
            List.of(15.0, 15.0, 15.0, 20.0, 25.0), "Heartsong heal in percent of each creature's max health, by Healing tier.");
    public static final ModConfigSpec.ConfigValue<List<? extends Integer>> BLOOM_SECONDS = ints("healing.bloomSeconds",
            List.of(0, 0, 0, 5, 8), "Bloom: seconds every heal keeps healing (Regeneration), by Healing tier (from 4).");
    public static final ModConfigSpec.IntValue EXHAUSTED_MINUTES = B.comment("Minutes a fairy is exhausted after Rekindle: sparkle at 0 and not refilling, so no spells",
                    "and no second Rekindle. She stays out with you.")
            .defineInRange("healing.exhaustedMinutes", 30, 1, 1440);
    public static final ModConfigSpec.IntValue ETHEREAL_SECONDS = B.comment("Seconds of the ethereal state after Rekindle: monsters can't see or hurt you; acting ends it.")
            .defineInRange("healing.etherealSeconds", 30, 0, 600);
    public static final ModConfigSpec.IntValue EXHAUSTED_HOUSE_MINUTES = B.comment("Minutes of exhaustion after Rekindle when you have a fairy house (instead of healing.exhaustedMinutes).")
            .defineInRange("healing.exhaustedMinutesAtHouse", 15, 1, 1440);

    // ---- Companion: Focus
    public static final ModConfigSpec.ConfigValue<List<? extends Integer>> FOCUS_SECONDS = ints("companion.focusSeconds",
            List.of(0, 60, 120, 180, 300), "How long Focus lasts from full happiness, by Companion tier (from 2). It costs happiness only.");
    public static final ModConfigSpec.ConfigValue<List<? extends Integer>> FOCUS_BONUS = ints("companion.focusBonus",
            List.of(0, 10, 15, 20, 25), "Focus bonus in percent (everything she does) and in success points, by Companion tier.");

    // ---- Companion
    public static final ModConfigSpec.ConfigValue<List<? extends Integer>> FETCH_RADIUS = ints("companion.fetchReach",
            List.of(6, 10, 16, 20, 24), "How far (blocks) from you she fetches items lying still, by Companion tier 1 to 5. 0.39.1 (play test): up to 24 (was 14; key was companion.fetchRadius).");
    public static final ModConfigSpec.ConfigValue<List<? extends Integer>> FETCH_SECONDS = ints("companion.fetchPause",
            List.of(10, 4, 2, 1, 1), "Seconds she waits between two fetches, by Companion tier (tier 1 fetches only now and then).");
    public static final ModConfigSpec.DoubleValue PRANK_MINUTES = B
            .comment("Average minutes between pranks of an untrained fairy at 50% happiness. Unhappy fairies prank up to twice as often,",
                     "happy ones less. The Companion tiers reduce it (companion.prankReduction). 0 = never.")
            .defineInRange("companion.prankMinutes", 4.0, 0.0, 1000.0);
    // 0.37.0: training in any tree makes pranks rarer (was by Companion tier only, companion.prankReduction)
    public static final ModConfigSpec.IntValue PRANK_CUT_PER_STEP = B.comment("0.37.0: percent fewer pranks for every step she has learned, in any tree. No pranks at all in Focus.")
            .defineInRange("companion.prankCutPerStep", 5, 0, 100);
    public static final ModConfigSpec.IntValue PRANK_CUT_MAX = B.comment("0.37.0: the most pranks can be cut by training, in percent (100 = a fully trained fairy plays none).")
            .defineInRange("companion.prankCutMax", 85, 0, 100);
    // 0.41.0 (play test 2): happiness has to be earned, not bought with a stack of seeds
    public static final ModConfigSpec.IntValue SNACK_JOY_MINUTES = B.comment("0.41.0: snacks and the Fairy Treat make her happier at most once in this many minutes (per fairy).",
            "In between, snacks still refill her sparkle. 0 = every snack counts.")
            .defineInRange("companion.snackJoyMinutes", 1, 0, 1440);
    public static final ModConfigSpec.IntValue PET_JOY_MINUTES = B.comment("0.41.0: petting makes her happier at most once in this many minutes (per fairy). You can always pet her.")
            .defineInRange("companion.petJoyMinutes", 3, 0, 1440);
    public static final ModConfigSpec.IntValue COMPANY_JOY_CAP = B.comment("0.41.0: being out with you (+1 a minute while you're active) lifts her happiness up to this.",
            "Above it, only snacks, petting, the Fairy Treat, her favourite thing and play raise it.")
            .defineInRange("companion.companyJoyCap", 75, 0, 100);
    // 0.41.0 (play test 2): the hum duet and the playdate, shared by all of a player's fairies and anyone's fairies nearby
    public static final ModConfigSpec.IntValue HUM_MINUTES = B.comment("0.41.0: at most one hum duet in this many minutes per player, and none while a fairy within 16 blocks hummed that recently.")
            .defineInRange("personality.humMinutes", 5, 0, 1440);
    public static final ModConfigSpec.IntValue PLAYDATE_MINUTES = B.comment("0.41.0: at most one playdate (the ring dance) in this many minutes per player, whatever the number of fairies.")
            .defineInRange("personality.playdateMinutes", 5, 0, 1440);
    public static final ModConfigSpec.ConfigValue<List<? extends Integer>> FARM_RADIUS = ints("companion.farmRadius",
            List.of(0, 0, 8, 12, 12), "How far (blocks) from you farm help works, by Companion tier (from 3).");
    public static final ModConfigSpec.ConfigValue<List<? extends Double>> HELPING_DROPS = doubles("companion.helpingHandDrops",
            List.of(0.0, 0.0, 0.0, 4.0, 6.0), "Helping hand: percent chance of 1 to 2 extra drops when you dig, chop or mine, by Companion tier (from 4).");
    public static final ModConfigSpec.ConfigValue<List<? extends Double>> HELPING_ENCHANT = doubles("companion.helpingHandEnchant",
            List.of(0.0, 0.0, 0.0, 3.0, 6.0), "Helping hand: percent chance of a low-level enchantment (never a curse) on gear you craft by hand, by Companion tier (from 4).");
    public static final ModConfigSpec.IntValue DOOR_SECONDS = B.comment("Tidy: seconds after you walk away before she closes a door or gate you left open (never trapdoors).")
            .defineInRange("companion.closeDoorSeconds", 8, 1, 600);
    public static final ModConfigSpec.IntValue BIG_JOB_MAX = B.comment("Big job: most blocks in one job (the connected group of the block you point at).")
            .defineInRange("companion.bigJobMaxBlocks", 64, 1, 512);
    public static final ModConfigSpec.IntValue BIG_JOB_REACH = B.comment("0.38.0: Big job: how far (blocks) you can point at the block to start it (in plain sight).")
            .defineInRange("companion.bigJobReach", 32, 4, 64);
    public static final ModConfigSpec.IntValue BIG_JOB_RANGE = B.comment("Big job: only blocks within this many blocks of the block you point at count (0.38.0: of the block, was of you).",
                    "0.39.1 (play test): 32 (was 16; key was companion.bigJobRange).")
            .defineInRange("companion.bigJobSpread", 32, 4, 64);
    public static final ModConfigSpec.IntValue BIG_JOB_COOLDOWN = B.comment("Big job: the longest rest in minutes (0.32.1: the rest grows with the blocks done, see bigJobBlocksPerMinute), counted from when the job finishes. No sparkle.")
            .defineInRange("companion.bigJobCooldownMinutes", 15, 0, 1440);
    public static final ModConfigSpec.IntValue BIG_JOB_BLOCKS_PER_MINUTE = B.comment("0.32.1: Big job rest is one minute per this many blocks (started), at least 1 minute, at most bigJobCooldownMinutes.",
            "0.38.0: divided by the number of fairies who helped (more fairies, shorter rest).")
            .defineInRange("companion.bigJobBlocksPerMinute", 4, 1, 64);
    public static final ModConfigSpec.DoubleValue BIG_JOB_SPEED = B.comment("Big job: blocks per second per fairy.")
            .defineInRange("companion.bigJobBlocksPerSecond", 1.0, 0.1, 10.0);

    // ---- Explorer
    public static final ModConfigSpec.ConfigValue<List<? extends Integer>> FIND_BIOME_RADIUS = ints("explorer.biomeSearchBlocks",
            List.of(3000, 4000, 6000, 8000, 10000), "How far (blocks) a biome search reaches, by Explorer tier. 0.38.0: the search runs a little every tick,",
            "so a big one takes a few seconds (she shows she's searching) instead of freezing the server.");
    public static final ModConfigSpec.ConfigValue<List<? extends Integer>> FIND_STRUCTURE_RADIUS = ints("explorer.structureSearchChunks",
            List.of(64, 64, 64, 80, 100), "How far (chunks) a building search reaches, by Explorer tier (from 3). Bigger searches take longer.");
    public static final ModConfigSpec.ConfigValue<List<? extends Integer>> SIGHT_RADIUS = ints("explorer.sightRadius",
            List.of(0, 0, 0, 24, 32), "Sight (Explorer 4): how far (blocks) she highlights a group or block through walls (loaded chunks only).");
    public static final ModConfigSpec.ConfigValue<List<? extends Integer>> RING_MINUTES = ints("explorer.fairyRingCooldownMinutes",
            List.of(60, 60, 60, 50, 40), "Fairy ring cooldown (minutes) by Explorer tier: 3 own places, 4 also biomes, 5 also structures. No sparkle.");

    // ---- Hazards
    public static final ModConfigSpec.ConfigValue<List<? extends Integer>> HAZARD_RADIUS = ints("hazards.radius",
            List.of(8, 12, 16, 24, 32), "How far (blocks) she watches for lava and explosives, by Hazards tier 1 to 5.");
    public static final ModConfigSpec.ConfigValue<List<? extends Integer>> HAZARD_COOLDOWN = ints("hazards.cooldown",
            List.of(60, 60, 45, 30, 20), "Seconds between two Featherfalls (and between two Air bubbles), by Hazards tier.");
    public static final ModConfigSpec.ConfigValue<List<? extends Integer>> FORETHOUGHT_SECONDS = ints("hazards.forethoughtSeconds",
            List.of(0, 0, 0, 20, 40), "Forethought (Hazards 4): how long a protection cast ahead of time lasts, by tier.");
    public static final ModConfigSpec.ConfigValue<List<? extends Integer>> LIGHTS_PER_10_MINUTES = ints("hazards.lightsPer10Minutes",
            List.of(20, 30, 30, 36, 40), "Lights in the dark: about how many lights one fairy makes in 10 minutes of darkness, by Hazards tier (more when happy).");
    public static final ModConfigSpec.IntValue LIGHTS_MAX = B.comment("Most temporary fairy lights per player at once. Each lasts at most a minute.")
            .defineInRange("hazards.lightsMax", 6, 0, 32);
    public static final ModConfigSpec.IntValue SAFE_HAVEN_SECONDS = B.comment("Seconds between two Safe havens of the same fairy (no sparkle; it's an emergency). 0.38.0: 10 minutes (was 2).")
            .defineInRange("hazards.safeHavenCooldownSeconds", 600, 1, 7200);
    public static final ModConfigSpec.ConfigValue<List<? extends Integer>> MORSEL_SECONDS = ints("hazards.morselCooldown",
            List.of(300, 300, 300, 180, 120), "Seconds between morsels she brings when you're low on health or food, by Hazards tier (from 3).");

    // ---- Combat rework
    public static final ModConfigSpec.ConfigValue<List<? extends Integer>> HEX_SECONDS = ints("combat.hexCooldown",
            List.of(0, 0, 0, 6, 4), "Hex (Combat 4): seconds between two debuffs; each cast puts one debuff (slowness, weakness, brittle) on one monster.");
    public static final ModConfigSpec.IntValue HEX_COST = B.comment("Sparkle per Hex debuff.").defineInRange("combat.hexSparkle", 4, 0, 1000);
    public static final ModConfigSpec.IntValue HEX_TICKS = B.comment("How long a Hex debuff lasts, in ticks.").defineInRange("combat.hexTicks", 160, 20, 2400);
    public static final ModConfigSpec.IntValue SWARM_SPIRITS = B.comment("Swarm (Combat 5 ultimate): how many wild fairies come to help (0.33.0: real wild fairies; afterwards 1 or 2 stay around, the rest fly off).").defineInRange("combat.swarmSpirits", 12, 1, 16);
    public static final ModConfigSpec.IntValue SWARM_SECONDS = B.comment("Swarm: how long the spirits stay.").defineInRange("combat.swarmSeconds", 6, 1, 30);
    public static final ModConfigSpec.DoubleValue SWARM_HEALTH = B.comment("0.28.0 Swarm rule 1: it fires when you're below this share of your health and a monster is after you (or just hit you). 0.38.0: 0.35 (was 0.6).")
            .defineInRange("combat.swarmBelowHealth", 0.35, 0.05, 1.0);
    public static final ModConfigSpec.IntValue SWARM_CROWD = B.comment("0.28.0 Swarm rule 2: it fires when this many monsters are after you within swarmCrowdRadius.")
            .defineInRange("combat.swarmCrowd", 6, 1, 100);
    public static final ModConfigSpec.IntValue SWARM_CROWD_RADIUS = B.comment("0.28.0 Swarm rule 2: blocks around you counted for the crowd.").defineInRange("combat.swarmCrowdRadius", 8, 2, 32);
    public static final ModConfigSpec.ConfigValue<List<? extends Integer>> SWARM_BOSS_DELAY = ints("combat.swarmBossDelay",
            List.of(5, 20), "0.28.0 Swarm rule 3: seconds a boss (tag c:bosses) fights near you before the Swarm comes, picked at random between the two numbers. Rules 1 and 2 don't wait.");
    public static final ModConfigSpec.IntValue SWARM_DAZE = B.comment("0.28.0: seconds every monster within 24 blocks is dazed (can't move or attack) when the Swarm bursts in. 0 = off.")
            .defineInRange("combat.swarmDazeSeconds", 1, 0, 10);
    public static final ModConfigSpec.IntValue SWARM_COOLDOWN = B.comment("Swarm: minutes of cooldown. 0.38.0: shared by all your fairies (one Swarm per player per cooldown). No sparkle.").defineInRange("combat.swarmCooldownMinutes", 10, 0, 1440);
    public static final ModConfigSpec.ConfigValue<List<? extends Integer>> ARCH_SENSE = ints("combat.archEnemySense",
            List.of(24, 32, 32, 48, 64), "Nemesis (was arch enemy): how far (blocks, through walls) she senses her nemesis, by Combat tier (24 below Combat 1).");
    public static final ModConfigSpec.IntValue ARCH_JOY = B.comment("Nemesis: happiness when it dies in a fight she or you took part in (at most once per archJoyMinutes).")
            .defineInRange("combat.archJoy", 20, 0, 100);
    public static final ModConfigSpec.IntValue ARCH_JOY_SMALL = B.comment("Nemesis: happiness for kills in between.").defineInRange("combat.archJoySmall", 3, 0, 100);
    public static final ModConfigSpec.IntValue ARCH_JOY_MINUTES = B.comment("Nemesis: minutes between two full happiness boosts (so a mob farm can't pay for Focus).")
            .defineInRange("combat.archJoyMinutes", 5, 0, 1440);
    /** 0.37.0: a new key (was combat.archDamage, 1.5 from Combat 4), so existing worlds get the new default without editing. */
    public static final ModConfigSpec.DoubleValue ARCH_DAMAGE = B.comment("0.37.0: Nemesis (a monster she hates): damage multiplier of her pokes and sparks against it, at any Combat tier.")
            .defineInRange("combat.nemesisDamage", 1.25, 1.0, 10.0);
    // 0.37.0: courage against the dark, one meter per fairy against all dreads (replaces 0.36.0's fear of her nemesis).
    // New keys (were combat.courageWary/courageBrave/archSeasonedWins), so existing worlds get the new defaults.
    public static final ModConfigSpec.IntValue COURAGE_WARY = B.comment("0.37.0: dread kills until she's Wary of dreads (pokes normally, marks and slows them).").defineInRange("combat.dreadWary", 1, 1, 1000);
    public static final ModConfigSpec.IntValue COURAGE_BRAVE = B.comment("0.37.0: dread kills until she's Brave (fights dreads fully and goes for them first).").defineInRange("combat.dreadBrave", 3, 1, 1000);
    public static final ModConfigSpec.IntValue COURAGE_SEASONED = B.comment("0.37.0: dread kills until she's Seasoned (pokes and sparks 25% stronger against dreads). 0 = never.").defineInRange("combat.dreadSeasoned", 6, 0, 1000);
    public static final ModConfigSpec.BooleanValue COURAGE_SETBACKS = B.comment("0.36.0: when a dread kills you, she loses courage: two stages, a Shy fairy all of it, a Bold one stage.").define("combat.courageSetbacks", true);
    public static final ModConfigSpec.BooleanValue DREADS = B.comment("0.36.0: fairies fear dreads (tag cubicdreams_fairy_companion:dreads, e.g. the Warden and the Nightmare Stalker): she senses them",
                    "through walls and warns you; how she fights them depends on her courage.").define("combat.dreads", true);
    public static final ModConfigSpec.BooleanValue RIDDLES = B.comment("1.1.0: one befriending in three, one of her wishes is a children's riddle: click her while the right answer shows.")
            .define("wild.riddles", true);
    public static final ModConfigSpec.DoubleValue PRECIOUS_CHANCE = B.comment("1.1.0: chance that a fairy you start befriending also wishes for one of your most precious things (give it: befriended at once, she gives it back a game day later; show it for 3 s: two wishes).")
            .defineInRange("wild.preciousChance", 0.2, 0.0, 1.0);
    public static final ModConfigSpec.BooleanValue QUESTS = B.comment("Personal, exploration and home invitations from happy fairies. The player chooses whether to start.")
            .define("quests.enabled", true);
    public static final ModConfigSpec.IntValue QUEST_CHANCE = B.comment("After the initial delay or cooldown, roll about once per minute with a 1 in this many chance in Normal mode.")
            .defineInRange("quests.chance", 20, 1, 1000);
    public static final ModConfigSpec.IntValue ADVENTURE_GAP_MINUTES = B.comment("1.3.1 (play test): after a quest or an event ends, no new quest or event starts for this many minutes. 0 turns the shared pause off.")
            .defineInRange("quests.gapMinutes", 20, 0, 1440);
    public static final ModConfigSpec.BooleanValue EVENTS = B.comment("Ambient tea parties and fireflies, and temporary animal visitors who can be helped by choice.")
            .define("events.enabled", true);
    public static final ModConfigSpec.IntValue EVENT_MIN_MINUTES = B.comment("1.3.0: the shortest pause between two events, in minutes.")
            .defineInRange("events.minMinutes", 40, 1, 1440);
    public static final ModConfigSpec.IntValue EVENT_MAX_MINUTES = B.comment("1.3.0: the longest pause between two events, in minutes (if below the shortest, the shortest is used).")
            .defineInRange("events.maxMinutes", 60, 1, 1440);
    public static final ModConfigSpec.IntValue RING_PEOPLE = B.comment("Sneaking players within this distance of the caster may travel.")
            .defineInRange("explorer.ringPlayerRadius",16,1,64);
    public static final ModConfigSpec.IntValue RING_PETS = B.comment("Look for loaded pets around each traveling owner.")
            .defineInRange("explorer.ringPetRadius",32,1,96);
    public static final ModConfigSpec.BooleanValue RING_SITTING = B.comment("Include pets ordered to sit. They stay seated at the destination.")
            .define("explorer.ringSeatedPets",false);
    public static final ModConfigSpec.BooleanValue EXTENDED_SEARCH = B.comment("Extend the original default biome range to 10000/12000/14000/16000 blocks from tier 2. Also increase Sight to 32/48 blocks and the spawner scan to 4/6/8 loaded chunks. Custom range lists take precedence.")
            .define("explorer.extendedSearch",true);
    public static final ModConfigSpec.IntValue COMPANION_CUT = B.comment("Extra percentage points of prank reduction per Companion step, within the usual cap.")
            .defineInRange("companion.trainingBonus",5,0,20);
    public static final ModConfigSpec.BooleanValue MANUAL_SWARM = B.comment("Permit trained companions to answer a manual Swarm call in battle.")
            .define("combat.manualSwarm",true);
    public static final ModConfigSpec.BooleanValue TREASURE_BONUS = B.comment("Give one additional useful supply bundle on each treasure hunt.")
            .define("trips.treasureBonus",true);
    public static final ModConfigSpec.BooleanValue FETCH_INGOTS = B.comment("Let Fetch gamble plain tagged ingots, the three Allthemodium ingots included. The never_found item tag always wins.")
            .define("trips.fetchIngots",true);
    public static final ModConfigSpec.BooleanValue RING_COMPANIONS = B.comment("Take sneaking friends and eligible pets of every traveler through the ring.")
            .define("explorer.ringCompanions", true);
    public static final ModConfigSpec.BooleanValue PORTAL_WAYPOINTS = B.comment("1.1.0: arriving in another dimension through a portal, a fairy marks it as the place \"Portal home: <dimension>\" (one per dimension).")
            .define("explorer.portalWaypoints", true);
    public static final ModConfigSpec.BooleanValue OPEN_DOORS = B.comment("1.1.0: fairies open wooden doors and trapdoors the way villagers do, fly through and close them behind them (never iron ones, never in someone else's claim).")
            .define("movement.fairiesOpenDoors", true);
    public static final ModConfigSpec.IntValue SENSE_HEIGHT = B.comment("1.0.5: her nemesis and dreads are sensed only this far above or below you (blocks), unless one is already after you.")
            .defineInRange("combat.senseHeight", 16, 4, 128);
    public static final ModConfigSpec.IntValue DREAD_SENSE = B.comment("0.36.0: how far (blocks, through walls) fairies sense a dread.").defineInRange("combat.dreadSense", 48, 8, 128);
    public static final ModConfigSpec.IntValue SPARKLE_RESERVE = B.comment("0.39.1 (play test): sparkle a fairy who knows any Healing or Hazards step keeps back from Combat spells,",
                    "so a long fight never leaves her unable to save you (Featherfall, Air, Safe haven, the Ward). Rekindle needs none. 0 = off.")
            .defineInRange("combat.sparkleReserve", 25, 0, 200);

    // ---- Fairy house, circles, grave watch
    public static final ModConfigSpec.IntValue HOUSES_PER_PLAYER = B.comment("Fairy houses each player may have.").defineInRange("house.perPlayer", 1, 0, 16);
    public static final ModConfigSpec.BooleanValue HOUSE_CHORES = B.comment("0.31.0: with a chest right beside (or under) the house, your parked fairies do small chores within the home radius every 30 seconds: harvest and replant ripe crops, pick up things left on the ground, feed pairs of animals with food from the chest. What they gather goes in the chest, with a note.").define("house.chores", true);
    public static final ModConfigSpec.BooleanValue HOUSE_DECORATIONS = B.comment("0.31.0: decorations within 6 blocks of the house make it cosier (flowers or plants, lanterns or candles, bookshelves, carpets or wool, banners): parked fairies refill and cheer up faster with each kind.").define("house.decorations", true);
    public static final ModConfigSpec.BooleanValue HOUSE_JOBS = B.comment("1.2.0: each fairy at home has a job (helper, farmer, tidier, shepherd, gardener, decorator, guard, tinkerer, cook, brewer, musician, scholar) and does that chore first; her favourite (from her trait) gets one more go each round. Change jobs in the fairy house menu (right-click the house) or with sneak + right-click on her. Gardeners and decorators only use flowers you put in the chest; guards make monsters near the house glow and call you; tinkerers mend worn things in the chest at a crafting table or anvil; cooks need a furnace, smoker or lit campfire nearby and always leave 8 wheat.").define("house.jobs", true);
    public static final ModConfigSpec.BooleanValue HOUSE_BUSYWORK = B.comment("1.2.0: fairies at home fly over to lecterns, composters, cauldrons, note blocks, flower pots, crafting tables, beds and the like nearby and fuss over them (sparkles and small sounds only).").define("house.busywork", true);
    public static final ModConfigSpec.BooleanValue HOUSE_PLAY = B.comment("Short visual scenes between chores when you are home.").define("house.play", true);
    public static final ModConfigSpec.BooleanValue HOUSE_MOMENTS = B.comment("1.3.0: home moments: at dusk your fairies at home light the candles nearby and leave a flower on your bed (if it's near the house); on full-moon nights they dance in a ring around the house.").define("house.moments", true);
    public static final ModConfigSpec.IntValue HOUSE_MIN_RADIUS = B.comment("Minimum horizontal reach in blocks for a house with residents. An empty house has no reach.").defineInRange("house.minRadius", 4, 1, 128);
    public static final ModConfigSpec.IntValue HOUSE_RADIUS_PER_FAIRY = B.comment("Multiply by the number of assigned residents, then apply the minimum and cap. Set to 0 for a fixed minimum.").defineInRange("house.radiusPerFairy", 2, 0, 128);
    public static final ModConfigSpec.IntValue HOUSE_NO_SPAWN_RADIUS = B.comment("Maximum shared radius for chores and monster spawn prevention. Protection extends 16 blocks up and down. 0 disables only spawn prevention and leaves chores capped at 32. Larger values increase search costs.").defineInRange("house.noSpawnRadius", 32, 0, 128);
    public static final ModConfigSpec.IntValue HOUSE_MUSIC_MINUTES = B.comment("1.3.2: a musician at home plays one song, then waits this many minutes before the next.").defineInRange("house.musicMinutes", 30, 1, 1440);
    public static final ModConfigSpec.BooleanValue HOUSE_WELCOME = B.comment("1.2.0: come home after at least 5 minutes more than 48 blocks away and your fairies at home fly out to greet you, with a report of what they did while you were gone.").define("house.welcome", true);
    public static final ModConfigSpec.IntValue HOUSE_CAPACITY = B.comment("Residence slots per house. Each assigned fairy keeps her place while out or travelling. Unassigned friends stay on the roster.")
            .defineInRange("house.capacity", 16, 0, 64);
    public static final ModConfigSpec.IntValue RECOVERY_MINUTES = B.comment("Grave watch: minutes of 'welcome back' after the reunion (no sparkle cost, cooldowns halved). 0 = off.")
            .defineInRange("grave.recoveryMinutes", 5, 0, 60);
    public static final ModConfigSpec.IntValue RECOVERY_EVERY = B.comment("Grave watch: the welcome back comes at most once per this many minutes.")
            .defineInRange("grave.recoveryEveryMinutes", 30, 0, 1440);

    // ---- Treasure hunter and Fetch
    public static final ModConfigSpec.IntValue TREASURE_MINUTES = B.comment("Treasure hunter: minutes she's away (played time).").defineInRange("trips.treasureMinutes", 10, 1, 120);
    public static final ModConfigSpec.IntValue FETCH_TRIP_MINUTES = B.comment("Fetch: minutes she's away.").defineInRange("trips.fetchMinutes", 15, 1, 120);
    public static final ModConfigSpec.IntValue FETCH_COOLDOWN_MINUTES = B.comment("Fetch: minutes of cooldown after she's back.").defineInRange("trips.fetchCooldownMinutes", 30, 0, 1440);

    public static final ModConfigSpec.DoubleValue HOP_SPARKLE = B.comment("Fairy hop: sparkle each mid-air hop costs the fairy giving it.")
            .defineInRange("helpers.hopSparkle", 2.0, 0.0, 100.0);
    public static final ModConfigSpec.IntValue CAUGHT_MINUTES = B.comment("Caught red-handed (stop key mid-prank): minutes with no pranks afterwards.")
            .defineInRange("companion.caughtMinutes", 10, 0, 1440);

    public static final ModConfigSpec.BooleanValue FAVOURITES = B.comment("0.27.0: each fairy has a favourite thing (the item she loved while you befriended her; older fairies get one).",
                    "Giving it to her: +15 happiness and some sparkle, at most every 10 minutes. Shown in her Fairy tab and in Jade.")
            .define("personality.favourites", true);
    public static final ModConfigSpec.BooleanValue MOON_GIFTS = B.comment("0.28.0: on each full-moon night one of your fairies out brings you a gift (they take turns), something you've never had first.")
            .define("personality.moonGifts", true);
    public static final ModConfigSpec.BooleanValue MORE_CROPS = B.comment("0.27.0: farm help also harvests nether wart, cocoa and sweet berry bushes (and replants them).")
            .define("companion.moreCrops", true);
    public enum Chattiness { OFF, IMPORTANT, CHATTY }
    public static final ModConfigSpec.EnumValue<Chattiness> CHATTINESS = B.comment("How much the fairies talk: OFF (only warnings in the action bar),",
                    "IMPORTANT (also apologies and cheering you up), CHATTY (also chatter and comments on the world).")
            .defineEnum("personality.chattiness", Chattiness.CHATTY);
    public static final ModConfigSpec.IntValue CHATTER_MINUTES = B.comment("Chatter: a fairy says something every this many to twice this many minutes.")
            .defineInRange("personality.chatterMinutes", 5, 1, 120);

    // ---- 0.30.0: pranks and bond
    public static final ModConfigSpec.ConfigValue<List<? extends String>> DISABLED_PRANKS = B
            .comment("0.30.0: pranks that are never played, by name. Grumpy: door, rummage, nibble, candle, shuffle (hotbar), chest.",
                     "Happy: poke, hide, tickle, bell, note, cookie, button, pot (flower pot), seek (hide-and-seek), copycat, dye (sheep).")
            .defineListAllowEmpty("training.disabledPranks", List.of(), () -> "seek", o -> o instanceof String);
    public static final ModConfigSpec.BooleanValue MILESTONES = B.comment("0.30.0: friendship milestones at 7, 30, 100 and 365 (Minecraft) days: a line and +1 skill point each.")
            .define("bond.milestones", true);
    public static final ModConfigSpec.BooleanValue LIKES = B.comment("0.30.0: each fairy has a favourite kind of place, a favourite time of day and one mob she finds gross.",
                    "In her favourites she gets a little happier (+1 a minute); near the gross mob she says so.")
            .define("bond.likes", true);
    public static final ModConfigSpec.BooleanValue DIARY = B.comment("0.30.0: each fairy keeps a diary (Copy diary in her Fairy tab turns a book and quill into a written book).")
            .define("bond.diary", true);
    public static final ModConfigSpec.BooleanValue HEART_MEMORIES = B.comment("Remember favourite games, a cherished pet and Rekindle.").define("personality.personalMemories", true);
    public static final ModConfigSpec.BooleanValue DUETS = B.comment("Allow bonded friends and friendly rivals to combine learned skills.").define("adventures.duets", true);
    public static final ModConfigSpec.BooleanValue PALS = B.comment("0.30.0: fairies out together for an hour become best friends or friendly rivals.")
            .define("bond.pals", true);
    public static final ModConfigSpec.BooleanValue DREAMS = B.comment("0.30.0: after you sleep through the night, a fairy tells you what she dreamt.")
            .define("bond.dreams", true);
    public static final ModConfigSpec.BooleanValue WEATHER_MOODS = B.comment("0.30.0: each trait reacts to rain, thunder and snow its own way (happiness moves by 1 at most per spell).")
            .define("bond.weatherMoods", true);
    public static final ModConfigSpec.BooleanValue SPECIAL_DATES = B.comment("0.30.0: lines on New Year, Halloween, midwinter and the anniversary of befriending her (the server's calendar date).")
            .define("bond.specialDates", true);

    public static final ModConfigSpec.IntValue STORY_QUEST_MIN = B.comment("Earliest first invitation (minutes).").defineInRange("adventures.firstQuestMin", 10, 0, 1440);
    public static final ModConfigSpec.IntValue STORY_QUEST_MAX = B.comment("Latest first invitation (minutes).").defineInRange("adventures.firstQuestMax", 40, 0, 1440);
    public static final ModConfigSpec.IntValue STORY_EVENT_MIN = B.comment("Earliest first encounter (minutes).").defineInRange("adventures.firstEventMin", 10, 0, 1440);
    public static final ModConfigSpec.IntValue STORY_EVENT_MAX = B.comment("Latest first encounter (minutes).").defineInRange("adventures.firstEventMax", 35, 0, 1440);
    public static final ModConfigSpec.BooleanValue MYSTERIES = B.comment("Include post, compass and portrait adventures in the existing invitation pool.").define("adventures.mysteries", true);
    public static final ModConfigSpec.IntValue STORY_QUEST_WAIT = B.comment("Cooldown between personal adventures.").defineInRange("adventures.questMinutes", 60, 1, 1440);
    public static final ModConfigSpec.IntValue STORY_RANGE = B.comment("Avoid overlapping stories within this many blocks in the same dimension. Zero disables.").defineInRange("adventures.nearbyRadius", 256, 0, 2048);
    public static final ModConfigSpec.IntValue STORY_DUPLICATE = B.comment("Minimum interval for the same adventure nearby.").defineInRange("adventures.nearbyRepeatMinutes", 30, 0, 1440);
    public static final ModConfigSpec.IntValue STORY_STAGGER = B.comment("Minimum interval between different nearby invitations.").defineInRange("adventures.nearbyGapMinutes", 5, 0, 1440);
    public static final ModConfigSpec.IntValue STORY_REPEAT = B.comment("Personal cooldown per adventure type.").defineInRange("adventures.repeatMinutes", 90, 0, 1440);
    public static final ModConfigSpec.IntValue STORY_HISTORY = B.comment("Recent stories retained for each player.").defineInRange("adventures.historySize", 10, 1, 50);
    public static final ModConfigSpec.IntValue STORY_FAIRY = B.comment("Give each fairy a break after asking.").defineInRange("adventures.fairyMinutes", 90, 0, 1440);
    public static final ModConfigSpec.IntValue STORY_SPECIES = B.comment("Personal cooldown per wildlife species.").defineInRange("adventures.speciesMinutes", 120, 0, 1440);
    public static final ModConfigSpec.IntValue STORY_WILD_TIME = B.comment("Minutes to help a visitor after accepting.").defineInRange("adventures.wildlifeMinutes", 15, 1, 60);
    public static final ModConfigSpec.IntValue STORY_TASK_TIME = B.comment("Minutes for a new personal or community task.").defineInRange("adventures.personalMinutes", 30, 1, 180);
    public static final ModConfigSpec.IntValue STORY_TRAVEL_TIME = B.comment("Minutes for exploration.").defineInRange("adventures.explorationMinutes", 60, 1, 180);
    public static final ModConfigSpec.IntValue STORY_FOLLOW = B.comment("Chance of a later recollection after an adventure.").defineInRange("adventures.followUpPercent", 15, 0, 100);
    public static final ModConfigSpec.IntValue STORY_RETURN = B.comment("Chance a rescued visitor returns.").defineInRange("adventures.visitorPercent", 10, 0, 100);
    public static final ModConfigSpec.IntValue STORY_OFFER = B.comment("Invitation lifetime before it fades quietly.").defineInRange("adventures.offerSeconds", 30, 10, 180);
    public static final ModConfigSpec.IntValue STORY_REST_MIN = B.comment("Shortest shared rest.").defineInRange("adventures.quietMinSeconds", 30, 5, 180);
    public static final ModConfigSpec.IntValue STORY_REST_MAX = B.comment("Longest shared rest.").defineInRange("adventures.quietMaxSeconds", 90, 5, 180);
    public static final ModConfigSpec.IntValue STORY_BOND = B.comment("Sparkle per nearby teammate each minute, at most three contributions. Zero disables team magic.").defineInRange("adventures.bondSparkle", 2, 0, 10);
    public static final ModConfigSpec.BooleanValue STORY_HOME = B.comment("Residents may approach near home.").define("adventures.homeInvitations", true);
    public static final ModConfigSpec.BooleanValue STORY_TRAIL = B.comment("Show direct guidance even without Explorer training.").define("adventures.alwaysGuide", false);
    public static final ModConfigSpec.BooleanValue STORY_LATER = B.comment("Allow one reminder after 10 to 20 minutes.").define("adventures.allowLater", true);
    public static final ModConfigSpec.BooleanValue STORY_ICONS = B.comment("Show a private marker above the speaker.").define("adventures.showIcons", true);
    public static final ModConfigSpec.BooleanValue STORY_WILD = B.comment("Allow temporary animal visitors.").define("adventures.wildlife", true);

    public static final ModConfigSpec SPEC = B.build();

    private Config() {}
}
