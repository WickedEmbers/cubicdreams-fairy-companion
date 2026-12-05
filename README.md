# CubicDreams - Fairy Companion

*A small dream from the CubicDreams collection, by WickedEmbers. Made with AI tools, for fun, and free for the community.*

A NeoForge mod for Minecraft 1.21.1: a small glowing fairy that follows you, lights up the area like a torch, perches on your shoulder, wanders off to look at things, and reacts to what you do. You can name it and colour it.

- **Mod id:** `cubicdreams_fairy_companion` · **Version:** 0.7.0 (stages 1 to 7 of the plan: everything in the plan except the optional mod hooks) · **Built:** 2026-12-05
- **Jar:** `cubicdreams_fairy_companion-1.21.1-0.7.0.jar`.
- **License:** LGPL-3.0-or-later. The texts are in `COPYING.LESSER` and `COPYING`.

## Purpose

A companion that feels like a small living creature rather than an orb glued to your head. It's built in stages; this version covers **stage 1 (the light companion)** and **stage 2 (XP, levels, Fairy Bottle, warnings, wayfinder, treasure sense)**. Later stages (highlighting, monster alerts, spells, resurrection, wild fairies) are listed in the design notes.

It's inspired by the fairies of a well-known adventure series, but it contains no names, sounds, textures or models from it. The glow texture was generated for this mod, and all sounds are **vanilla sound events played by name** (no sound files are copied).

## How it works

**The fairy**
- Craft a **Fairy Bottle** (shapeless: glass bottle + glow berries + amethyst shard + glowstone dust) and right-click it to let your fairy out; right-click again to call it back in to rest. The bottle is never used up. `/fairy summon` and `/fairy dismiss` do the same.
- You get one fairy. It's tied to you (one per player), comes back when you log in, after you die, and when you change dimension.
- It flies around you within about 4 blocks, in random swirls. The further away it is, the faster it flies. It bumps into blocks and steers around them like a bee or allay. If it falls more than 12 blocks behind, or gets stuck, it teleports to you, like a tamed wolf.
- It can't be hurt, can't be pushed, ignores arrows, can't be leashed and can't ride boats or minecarts. `/kill` still works; it comes back a moment later.
- **It is never saved to the world.** Its settings (summoned, name, colour, light on/off) are stored on your player, and the fairy is recreated from them. This means it can never be lost in an unloaded chunk or duplicated.

**Light**
- It places one invisible vanilla **light block** (level 14, the same as a torch) in the air where it is, and removes it as it moves. That's real block light: it lights the area, stops mobs spawning nearby like a torch would, and shaders treat it as normal light.
- It only ever places light in **empty air**, never replacing a block or water.
- Light is placed without neighbour updates, so **observers and redstone never notice it** (tested).
- Every light it places is recorded per dimension. It removes its light when it moves, when it's dismissed, when you log out, and when the server stops. If the game crashes, any leftover light blocks are removed the next time the world starts.

**Personality**
- **Curious:** every 15 to 60 seconds it may fly to a nearby animal, villager or golem and "boop" it (sound and particles only; the animal looks at it), or touch a flower, crop, lantern or exposed ore, or **pop a vanilla chest lid open and shut**. The chest is purely visual; items are never touched (tested), and if a player has the chest open it leaves it alone. It never touches redstone, levers, doors or buttons.
- **Perching:** when you stand still for about 4 seconds it may land on your shoulder (or a nearby flower, fence, wall or lantern). It takes off when you move, and gets restless after 15 to 40 seconds.
- **Moods** change its pulse, glow and speed: *happy* (after you eat or pet it), *sleepy* (at night in the Overworld or while you sleep: dimmer, slower, quieter), *jittery* (in the Nether or after you get hurt), *dancing* (near a playing jukebox: bobs and puffs music notes).
- **Reactions:** hearts when you eat or pet it, a spiral dance around you when you gain a level or a chat-announced advancement, a startled hop when you're hurt.
- **Sounds:** soft chimes and an occasional giggle now and then (amethyst chime, note-block chime and allay sounds at higher pitches). They play on the "Friendly creatures" volume slider.

**Levels and abilities (stage 2)**
- The fairy has its **own XP**, which never goes down. It gets XP when you **feed it** (`/fairy feed <levels>` turns your levels into fairy XP; right-clicking it with a **Bottle o' Enchanting** gives 10), and when it **catches stray XP orbs** (orbs more than 2.5 blocks from you; ones already flying to you are left alone).
- Levels 1 to 10. By default level 2 needs 100 XP, then 350, 800, 1,500, 2,500, 4,000, 6,000, 9,000 and 13,000. For scale, your levels 0 to 30 are worth 1,395 XP. `/fairy info` shows its level and abilities.
- A level-up gives a chat message, a little dance and the names of any newly learned abilities.

| Ability | Level | What it does |
|---|---|---|
| Warnings | 1 | When a held tool or worn armour has 5% durability left (at least 5 uses), or your hunger drops to 3 drumsticks, it flies in front of your face, flashes, chimes 3 times and says why above the hotbar. Once per item, until you swap or repair it. |
| Wayfinder | 2 | `/fairy guide <place>`: it flies about 7 blocks ahead toward the place, leaving a trail of sparkles in its colour, waits if you fall behind, and shows the distance every 2 seconds. When you arrive it celebrates. Places: your own marks (`/fairy mark home`), `bed`, `spawn`, `death` (your last death point), or coordinates. Same dimension only. It leads in a straight line and around nearby obstacles; it doesn't plan routes through caves or around mountains. |
| Treasure sense | 3 | Every 5 seconds it checks 8 blocks around you for **unopened loot chests and barrels** (including **Lootr** chests, which is what ATM10 uses) and **rare ores** (diamond, emerald, ancient debris, allthemodium, vibranium, unobtainium, configurable). It flies as close as it can get, jingles and sends sparkles toward the block for 5 seconds, and names it above the hotbar. It points each block out only once per session. |
| Hazard warnings | 1 | When you stand right next to lava, or walk toward lava within 2 blocks, it says "Careful, lava!", flies over the lava and gives off warm orange sparks. When you walk (not sneak) toward an edge with a drop of more than 8 blocks that doesn't end in water, it says "Watch out, that's a long drop!" and hovers over the edge. Each spot is announced once (again after a minute, or once you're 6+ blocks away), at most once every 5 seconds. Off in creative, while flying, gliding or riding, and with fire resistance (lava) or slow falling (drops). |
| Dark-spot finder | 2 | Hold a torch, lantern or any other block that gives off at least light 10, in either hand. The fairy **dims its own light** (otherwise it would hide the very spots it's looking for), marks every spot within 12 blocks where a monster could spawn with a soft square in its colour on the floor, and hovers over the nearest one. The squares update every 1.5 seconds as you place torches; when none are left it says "all lit up!". Put the light source away and it glows again. It uses the same rules as monster spawning: a floor monsters can stand on, room for two blocks, block light at or below the dimension's limit (0 in the Overworld) and overall light no more than the dimension allows. |
| Monster warnings | 3 | Twice a second it looks for monsters within 16 blocks that are **after you** (targeting you, or a neutral mob such as an enderman or piglin that's angry at you) and that you **can't see**: behind you, or out of sight round a corner or through a wall. It chimes, says "Zombie behind you!" or "Skeleton sneaking up, out of sight!", flies over the monster for 2.5 seconds and scatters dust in its colour on it. A creeper hissing within 6 blocks gets an urgent "Creeper! Run!" even if you can see it. Each monster is announced once per 30 seconds, and never one you're already fighting. Off in creative and on peaceful. |
| Fetching | 4 | Picks up items lying still on the ground within 10 blocks, carries them (you can see the item hanging under the glow) and puts them down at your feet, ready to pick up. It leaves alone: items a player threw, items meant for someone else, items in water or moving (so item farms and sorting lines are safe), items on or in a hopper, and anything on your ignore list. `/fairy fetch off` switches it off for you. It never loses an item: if it's dismissed, logs out with you or the server stops, it drops what it's carrying. |
| Healing | 4 | When your health drops to 40% or less it heals you by 4 hearts, with hearts and a chime. **Costs 30 of your XP points** (about level 0 to 3; one level near 30 is worth about 112), at most once every 45 seconds. If you don't have the XP it tells you, at most once a minute. |
| Pet care | 5 | Heals your own tamed animals (wolves, cats, parrots, horses and the like) within 16 blocks when they're at half health or below: 3 hearts for **10 XP points**, at most once per pet every 30 seconds. |
| Harvesting | 6 | **Off by default** (server setting `spells.harvest`), because it changes blocks. When on, it flies to fully grown crops within 6 blocks of you, harvests them with their normal drops and replants each from one of its own seeds. Free. Respects the `mobGriefing` game rule and anything that hooks into it. With fetching on, it then brings you the harvest. |
| Shield | 7 | When a monster has hurt you in the last 5 seconds and you're below 70% health, it gives you Resistance I for 8 seconds. **20 XP points**, at most once every 40 seconds. |
| Zap | 8 | Zaps the monster that's attacking you (or the one you're fighting, if it's after you) for 1.5 hearts of magic damage every 1.5 seconds. **2 XP points per zap.** Kills count as yours, so the monster drops its XP for you. Never zaps players, anyone's pets, or animals that aren't hostile. |
| Bringing you back | 10 | When you would die, the fairy brings you back at half health with Regeneration II (10 s), Resistance II (5 s) and Fire Resistance (30 s), in a burst of light and totem sparks. **Costs 50 levels** (levels, not points), then it rests for 20 minutes; `/fairy info` shows when it's ready and it tells you when it is. Order: a Totem of Undying always goes first (vanilla checks it before any death event), then other mods' death protection such as Charm of Undying (the fairy listens last and only if nobody saved you yet), then the fairy. It can't save you from `/kill` or the void, and does nothing with fewer than 50 levels. Respects `/fairy spells off`. |
| Monster outlines | 6 | Each monster warning also outlines **every** monster that's after you in red, through walls, for 5 seconds, following them as they move. Only you see it. |
| Highlighting | 5 | Treasure sense now also outlines what it found **through walls** for 10 seconds, in the fairy's colour: the whole ore vein (up to 64 connected blocks of the same ore), or the chest. Only you see it. The rest of the vein isn't announced again one block at a time. |

**Wild fairies** (no level needed)
- Small glowing orbs in soft pastel colours that drift around at night in flower forests, meadows, cherry groves and sunflower plains, and at any time in lush caves. They're rare, they can't be hurt, and they give no block light, so they never change the world. They despawn like bats when you're far away.
- Walk up to one while hurt and it heals you by 4 hearts, once, then flutters up and away.
- Right-click one with a **glass bottle** to catch it in a **Fairy Jar** (it keeps its colour). Use the jar to let it heal you (4 hearts; you get the bottle back), or sneak and use it to set the fairy free where you are; a released fairy stays put.
- Spawn egg: Creative inventory, Spawn Eggs tab.

**Optional fairy health** (server setting `companion.mortal`, off by default)
- Off: your companion can't be hurt, as before.
- On: it has 5 hearts and regains one health every 5 seconds. Monsters, arrows, explosions and other players can hurt it; you, falling, drowning, walls and fire can't. At zero it doesn't die: it **faints back into its bottle**, rests for 3 minutes (`companion.faintMinutes`) and comes back by itself. The bottle and `/fairy summon` tell you how long it still needs.

**Interacting**
- **Right-click** with an empty hand: pet it.
- **Sneak + right-click** with an empty hand: toggle **lantern mode** (it stays and hovers there as a light). If you walk more than 48 blocks away it returns to you.
- **Right-click with a dye:** recolour it (uses up the dye).
- **Right-click with a Bottle o' Enchanting:** feed it 10 XP (uses up the bottle).
- **Name tag:** names it, like any mob. The name is kept on your player.
- Only the owner can pet, dye or toggle it.

## Commands

All players can use these for their own fairy (no op needed).

| Command | Does |
|---|---|
| `/fairy summon` | Calls your fairy |
| `/fairy dismiss` | Sends it away (it rests until you summon it again) |
| `/fairy stay` / `/fairy follow` | Lantern mode on / off |
| `/fairy name <name>` | Names it (up to 32 characters). `/fairy name` on its own removes the name |
| `/fairy color <dye or #RRGGBB>` | Recolours it, e.g. `/fairy color light_blue` or `/fairy color #FF66CC` |
| `/fairy light on` / `off` | Your fairy's light on or off |
| `/fairy info` | Level, XP and abilities |
| `/fairy feed <levels>` | Turns some of your levels into fairy XP |
| `/fairy mark <name>` / `/fairy unmark <name>` / `/fairy marks` | Save, remove or list places for the wayfinder (up to 32; one word; stored in lower case) |
| `/fairy guide <name>` / `bed` / `spawn` / `death` / `<x y z>` / `stop` | Wayfinder (level 2) |
| `/fairy spells on` / `off` | Let your fairy spend your XP on healing, shields, zaps and pet care, or not (on by default) |
| `/fairy fetch on` / `off` | Fetching on or off for you (on by default once learned) |
| `/fairy fetch ignore [item]` / `unignore [item]` / `ignored` | Never fetch this item (the held item if you don't name one), allow it again, or list the ignore list (up to 64 items) |

## Config

`config/cubicdreams_fairy_companion-server.toml` in the instance (or server) folder, created on first start with comments. To give one world different settings, copy it into that world's `serverconfig/` folder (NeoForge's per-world override).

| Setting | Default | Range |
|---|---|---|
| `light.enabled` | true | Turns light off for every fairy |
| `light.level` | 14 | 1–15 |
| `movement.followRadius` | 4.0 | 1.5–8 blocks |
| `movement.teleportDistance` | 12 | 6–48 blocks |
| `movement.stayMaxDistance` | 48 | 16–128 blocks (lantern mode) |
| `personality.curiosity` | 1.0 | 0 = never strays, 4 = four times as often |
| `personality.chestPeeking` | true | |
| `personality.perching` | true | |
| `personality.moods` | true | |
| `personality.reactions` | true | |
| `personality.music` | true | |
| `personality.ambientSounds` | true | |
| `general.allowSummonCommand` | true | false = only the Fairy Bottle can let a fairy out |
| `levels.xpForLevel` | 100, 350, 800, 1500, 2500, 4000, 6000, 9000, 13000 | XP for levels 2 to 10 |
| `levels.warnings` / `levels.wayfinder` / `levels.treasureSense` | 1 / 2 / 3 | Level that unlocks each ability |
| `levels.hazards` / `levels.darkSpots` / `levels.fetch` / `levels.highlight` | 1 / 2 / 4 / 5 | Level that unlocks each stage 3 ability |
| `levels.monsterWarnings` / `levels.monsterOutlines` | 3 / 6 | Level that unlocks each stage 4 ability |
| `levels.heal` / `levels.petCare` / `levels.harvest` / `levels.shield` / `levels.zap` | 4 / 5 / 6 / 7 / 8 | Level that unlocks each stage 5 ability |
| `spells.heal` / `spells.petCare` / `spells.shield` / `spells.zap` | true | |
| `spells.harvest` | **false** | Harvesting changes blocks, so it's opt-in |
| `spells.healBelow` / `healAmount` / `healCost` / `healCooldown` | 0.4 / 8 / 30 / 45 | share of max health / health (2 = 1 heart) / XP points / seconds |
| `spells.petHealCost` | 10 | XP points |
| `spells.shieldCost` / `shieldCooldown` | 20 / 40 | XP points / seconds |
| `spells.zapDamage` / `zapCost` / `zapInterval` | 3.0 / 2 / 30 | health / XP points / ticks |
| `spells.harvestRadius` | 6 | 2–12 blocks |
| `levels.revive` | 10 | Level that unlocks bringing you back |
| `spells.revive` | true | |
| `spells.reviveCostLevels` / `spells.reviveCooldownMinutes` | 50 / 20 | levels / minutes |
| `companion.mortal` / `companion.faintMinutes` | **false** / 3 | Optional fairy health / minutes it rests after fainting |
| `wild.spawn` / `wild.healOnTouch` / `wild.catching` | true | Wild fairies appear / heal on touch / can be caught. Where they spawn is set by the data file `data/cubicdreams_fairy_companion/neoforge/biome_modifier/wild_fairies.json` (a datapack can override it) |
| `abilities.collectOrbs` | true | |
| `abilities.bottleXp` | 10 | XP per Bottle o' Enchanting, 0 = off |
| `abilities.warnings` / `abilities.wayfinder` / `abilities.treasureSense` | true | |
| `abilities.treasureRadius` | 8 | 3–16 blocks |
| `abilities.hazards` / `abilities.darkSpots` / `abilities.fetch` / `abilities.highlight` | true | |
| `abilities.monsterWarnings` | true | |
| `abilities.monsterRadius` | 16 | 6–32 blocks |
| `abilities.hazardDropHeight` | 8 | 4–64 blocks |
| `abilities.darkSpotRadius` | 12 | 4–24 blocks |
| `abilities.fetchRadius` | 10 | 3–16 blocks |
| `abilities.highlightSeconds` | 10 | 2–60 seconds |
| `abilities.treasureOreTags` | c:ores/diamond, emerald, netherite_scrap, allthemodium, vibranium, unobtainium | Block tags; missing tags are ignored |

## Dependencies and environment

| Item | Version | Where | Keep a local copy? |
|---|---|---|---|
| Minecraft | 1.21.1 | | |
| NeoForge | 21.1.266 (minimum this mod accepts: 21.1.266) | maven.neoforged.net | Comes with ATM10 8.6 |
| Java | 21 (built with OpenJDK 21.0.13) | | |
| Gradle | 9.2.1 (wrapper) | services.gradle.org | The wrapper downloads it |
| ModDevGradle | 2.0.149 | maven.neoforged.net | |
| Parchment mappings | 1.21.1 / 2024.11.17 | parchmentmc.org | |

**No other mods are required.** Works with ATM10 8.6. Needed on **both client and server**.

**Keep a local copy** of the jar and the source. The build pulls its tools from the internet; if those ever disappear, the jar still works on Minecraft 1.21.1.

## Install

1. Keep your main instance untouched. In your launcher, right-click the instance → **Copy**, and name it something like `Fairy Test`.
2. Put `cubicdreams_fairy_companion-1.21.1-0.7.0.jar` (and remove any older `cubicdreams_fairy_companion` jar) into the copy's `minecraft/mods/` folder.
3. Start the copy, open a **test world** (or a copy of your world), and run `/fairy summon`.
4. When you're happy with it, put the same jar into your main instance's `mods/` folder.

**What it changes:** one jar in `mods/`; one config file (`config/cubicdreams_fairy_companion-server.toml`); per-player fairy settings inside the world's player data; a small record file per dimension (`data/cubicdreams_fairy_companion_lights.dat`) used for light cleanup. The world gets no other blocks except the light block that travels with the fairy.

## Uninstall (cleanly)

1. Run `/fairy dismiss` (or just log out), then close the world normally. That removes the fairy and its light.
2. Remove the jar from `mods/`.
3. Optional: delete `config/cubicdreams_fairy_companion-server.toml`, and `data/cubicdreams_fairy_companion_lights.dat` from each world that used it.

If the game **crashed** while a fairy was out and you remove the mod before starting that world again, one invisible light block can be left where the fairy was. To be safe, start the world once with the mod still installed (that cleans up), then remove it. The leftover player settings are harmless; Minecraft ignores them without the mod.

## Build from source

    # needs Java 21
    unzip Fairy-Companion-Source_0.1.0.zip -d cubicdreams_fairy_companion && cd cubicdreams_fairy_companion
    ./gradlew build                 # jar appears in build/libs/
    ./gradlew runGameTestServer     # runs the 17 automated tests (prints "All 17 required tests passed")
    ./gradlew runClient             # dev client; runs a scripted visit and takes screenshots (see below)

`runClient` is set up for automated testing: it opens a world called `fairytest` from `run/saves/` (copy any world there, e.g. the `run/world` the test server creates), runs a scripted visit, saves screenshots to `run/screenshots/` and quits. Remove `sourceSet = sourceSets.gametest` and the two lines after it in `build.gradle` for a normal dev client.

To also test Lootr support, put `lootr-neoforge-1.21.1-1.11.38.127.jar` (from ATM10) into `run/mods/`; without it that one test passes trivially.

Test code (`src/gametest/`) is a separate source set and is **never** included in the mod jar.

## How it was tested (0.7.0)

| Test | Result |
|---|---|
| 7 automated game tests (light placed and recorded; dismiss and logout remove fairy and light; teleport when far, leaving no light behind; all commands incl. bad input; light never triggers an observer; crash cleanup removes leftovers and never replaces solid blocks; a 2-minute soak next to a chest of diamonds, flowers, a lantern, a fence and chickens: never more than one light, chest untouched, it got curious and perched) | Pass |
| 10 more for stage 2 (feed command and refusing to over-feed; Fairy Bottle out, in and not used up; catches a stray XP orb; points at a diamond buried in stone; points at an unopened loot chest without opening it; points at a Lootr chest; treasure sense and wayfinder locked at level 1; wayfinder: mark, reserved names refused, leads ahead toward home, stops on arrival, unmark; warns once about an almost broken pickaxe) | **17 of 17 pass**, 3 runs in a row, with Lootr 1.11.38 loaded |
| 8 more for stage 3 (lava beside you; a deep drop ahead, and none while sneaking; no warning on flat ground or at a step up; dark spots only on the floor of a closed room, the fairy's own light off meanwhile, spots gone after lighting the room, light back after putting the torch away; dark-spot finder locked at level 1; fetches a dropped diamond to the owner but leaves an ignored item and a thrown item alone; with fetching off the item stays, and dismissing the fairy while it carries something drops the item; a two-block diamond vein is announced only once) | **25 of 25 pass**, 3 runs in a row, with Lootr loaded |
| 4 more for stage 4 (a zombie behind you is announced and the fairy flies to it, but not again right away; none for a monster in plain sight; a monster behind a wall is announced; locked at level 2) | **29 of 29 pass**, 3 runs in a row |
| 5 more for stage 5 (heals at low health for exactly 30 points, then waits for the cooldown; no heal without XP or with spells off, and no XP spent; zaps the attacking zombie for 2 points but never a cow; heals a hurt tamed wolf; harvesting is off by default, and when switched on harvests ripe wheat, replants it and drops the wheat) | **34 of 34 pass**, 3 runs in a row |
| 2 more for stage 6 (a death is cancelled: back at half health with regeneration, 60 levels become 10, and it refuses again during the rest; no help against `/kill`, with 49 levels, or below fairy level 10, and nothing is spent when it fails) | **36 of 36 pass**, 3 runs in a row. A stage 1 test failed once in this round because it counted lights in a box that reached into the neighbouring test's area; the box now covers only its own path |
| 3 more for stage 7 (catching a wild fairy with a bottle gives a jar in its colour; the jar heals 4 hearts and returns the bottle; sneak-use frees the same-coloured fairy for good; a wild fairy heals a hurt player once and then vanishes; the companion can't be hurt by default, and with `companion.mortal` on the owner still can't hurt it, a monster makes it faint, it can't be summoned while resting and it comes back after resting) | **39 of 39 pass**, 4 runs in a row. The wayfinder test failed once in this round: blocks left by earlier tests in the same spot were in its way, so it now clears the area first |
| Headless client (software rendering, no shaders), stage 7 visit | Four wild fairies in different colours over a poppy field at night, and the Fairy Jar in hand. **Not tested:** natural spawning in real biomes (it needs long play in the right biomes); the spawn rule and biome list are simple, but how often they turn up in ATM10 is still to be seen |
| Headless client (software rendering, no shaders), stage 6 visit (a real `/damage` of 50 hearts in survival) | "Pip brought you back! (50 levels)", level 60 to 10, effects shown. A second fatal hit with a Totem of Undying in the off hand: the totem was used (the vanilla totem animation and advancement), and no levels were spent on resurrection |
| Headless client (software rendering, no shaders), stage 5 visit | "Pip healed you (30 XP)" with hearts after taking 7 hearts of damage, and the level counter dropping. A real zombie attack: the zap sparkles are small and hard to see in the screenshots, so the zap is confirmed by the automated test, not by eye. The script now holds this visit; earlier visits are in earlier source zips |
| Headless client (software rendering, no shaders), stage 4 visit (survival, normal difficulty, real zombies with their own AI) | "Pip: Zombie behind you!", the fairy flying to it, and red outlines on two zombies and a skeleton at once. Screenshots in `previews/`. The script in `src/gametest/.../ClientAutoTest.java` now holds this visit; the stage 3 visit is in the 0.3.0 source zip |
| Headless client (software rendering, no shaders), stage 3 visit | Dark-spot squares on the floor of a dark room (and gone after two torches); a three-block diamond vein outlined in pink through stone; "Pip: Careful, lava!" with orange sparks; "Pip: Watch out, that's a long drop!" with the fairy over the edge; a diamond fetched into the hotbar. Screenshots in `previews/`. **Not captured on screen:** the item hanging under the fairy while carried (the timing never lined up), so that drawing is untested by eye |
| Headless client (software rendering, no shaders), stage 2 visit | Bottle icon in hand and hotbar; level-up messages; fairy hovering against stone over a buried diamond; warning text and flash for an almost broken pickaxe; guiding ahead with "Pip: 40 blocks to home". Screenshots in `previews/` |
| Headless client (software rendering, no shaders), scripted night and day visit | Orb visible and coloured, perches on shoulder, light circle on the ground, light off removes it, name and colour commands work. Screenshots in `previews/` |
| ATM10 8.6 dedicated server (ServerFiles-8.6, NeoForge 21.1.266, 468 mods + this jar) | 0.1.0 to 0.6.0 and the final 0.7.0 jar all start cleanly (0.7.0 includes the wild fairy biome modifier, which loaded without errors) (0.3.0 also proves the new client-only highlight code is never loaded on a server). Upgrading from 0.2.0, NeoForge adds the new settings to the existing config and keeps the old file as `cubicdreams_fairy_companion-server-1.toml.bak`, with no errors from this mod; the config file is created and the server stops cleanly. The recipe loads |
| The 7 game tests inside the full ATM10 mod set | **Not possible here:** the test player has no network connection, and several ATM10 mods (JourneyMap, AppleSkin, Accessories) crash on that. A test-harness limit, not a problem with this mod |
| A larger set of extra mods, shaders, real gameplay feel | **Not tested yet:** needs testing in game |

## Known limits (0.7.0)

- The light moves in whole-block steps (that's how block light works).
- Light is real block light, so it stops mob spawning around you, like carrying torches would. Turn it off with `/fairy light off` if you want mobs, e.g. at a mob farm.
- The wayfinder can't guide across dimensions, and has no Waystones or JourneyMap hook yet.
- Treasure sense remembers what it has shown you only until you log out, so it may point out the same Lootr chest again in a later session (Lootr chests are per player, and the fairy can't tell whether you've opened yours).
- Warnings and treasure sense run on the server every 1 to 5 seconds over a small area, so they're cheap, but they're still work: turn them off in the config if a server is struggling.
- The optional Enhanced Celestials blood-moon reaction from the plan isn't in this version yet (it needs that mod's API checked first).
- **Highlights and shaders:** the outlines and floor squares are drawn after the world, with depth testing off, using vanilla's plain position-colour shader. That works without shaders; with Iris shader packs it's untested and may look different or not show. Please check with your shaders.
- Wild fairies spawn in the ambient group, which they share with bats, so in some places bats crowd them out. They're tied to five vanilla biomes; biomes from biome mods aren't included unless you add them to the biome modifier file.
- Wild fairies are a little faint next to your companion (smaller glow, no block light). That's on purpose, but easy to change.
- Not included on purpose: a caught fairy saving you automatically when you die. That's a signature mechanic of a well-known game series, and the companion's own resurrection already covers it.
- Resurrection was checked with a vanilla totem. Charm of Undying and similar mods should go first because they cancel the death event before the fairy's lowest-priority listener runs, but that hasn't been tested with those mods.
- The 20-minute rest is stored on your player and counts Overworld time, so it keeps counting while you're in other dimensions but not while the server is off.
- **Spell balance is a first guess.** The costs, amounts and cooldowns are all in the config. Play-testing will tell what feels right.
- Spells don't run in creative mode. Healing can't save you from a single hit that takes all your health; that's what resurrection (stage 6) is for.
- Harvesting knows crops built on vanilla's crop block (wheat, carrots, potatoes, beetroot and most modded crops). It doesn't harvest sugar cane, melons, pumpkins, cocoa, nether wart or crops from mods with their own crop logic.
- Monster warnings rely on the monster's own targeting: a monster that hasn't noticed you yet isn't announced (it isn't after you yet). Monsters from other mods count if they target you the vanilla way, which almost all do.
- Monster outlines are always red, so they don't get confused with your fairy's colour on ores.
- Fetching will also bring you monster drops such as rotten flesh. Add them with `/fairy fetch ignore minecraft:rotten_flesh` if you don't want them.
- Highlights show through walls, and so do dark-spot squares (a dark spot in the next cave shows too). That's on purpose: it's how you find them.
- Hazard warnings look at where you're walking every quarter second. They can't see a drop you sprint-jump off, and they only check lava within 2 blocks and drops up to 2 blocks ahead.
- Fetching puts items down at your feet instead of straight into your inventory, so other mods' pickup rules (backpack upgrades, filters) still apply. With a full inventory the item just stays there.
- Fetching can't tell an item you dropped by dying apart from any other. Inside claimed chunks of other players it still fetches (the FTB Chunks check is planned).
- Inside claimed chunks of *other* players (FTB Chunks), the fairy's light still appears. Multiplayer claim checks are planned for a later stage.

## Changelog

### 0.7.0 (2026-12-05): stage 7, wild fairies and optional health
- **New:**
  - Wild fairies (a new mob, spawn egg and biome modifier), which heal on touch and can be caught in a Fairy Jar (a new item with a two-layer texture, its glow tinted by the fairy's colour).
  - Optional companion health with fainting and recovery.
  - The fairy data now stores `faintUntil`.
- **Changed from the plan:**
  - Wild fairies don't give block light, so a meadow full of them never changes the world.
  - A caught fairy heals when you use it instead of reviving you automatically (see Known limits).
  - Optional health makes the fairy faint, not die, so you can never lose it, its levels or its name.
- **Refactored:** the glow drawing is now shared between the companion and wild fairies (`FairyRenderer.drawGlow`). The companion looks the same.
- **Bugs found by testing and fixed:** the flaky wayfinder test (see How it was tested).

### 0.6.0 (2026-12-04): stage 6, resurrection
- **New:**
  - Bringing you back from death (level 10, 50 levels, 20-minute rest), with an order that lets totems and other mods go first.
  - A new sound (a vanilla event).
  - A readiness line in `/fairy info`.
  - The fairy data now stores `reviveReadyAt`.
- **Changed from the plan:** none. It uses levels instead of points.
- **Bugs found by testing and fixed:** NeoForge's FakePlayer ignores `die()`, so the test fires the same death hook that a real player's death fires. The client visit confirms the real path.

### 0.5.0 (2026-12-04): stage 5, spells that cost XP
- **New:**
  - Healing (level 4), pet care (5), harvesting (6, off by default), shield (7) and zap (8).
  - Spells spend the player's XP points, and `/fairy spells off` stops all spending.
  - Three new sounds, which are vanilla events again: heal, zap and shield.
  - The fairy data now stores `spells` (on by default for old saves).
  - Level-up messages and `/fairy info` list abilities in level order.
- **Changed from the plan:**
  - Spells are automatic, not click-cast. Each one has a clear trigger (low health, being hit, a hurt pet, a ripe crop).
  - Costs are XP points, not levels. Levels get more expensive as you go up, so a cost in levels would hurt more at level 50 than at level 5.
  - "Support spells" became the shield (Resistance I). Speed or Strength buffs could come later.
- **Bugs found by testing and fixed:** none. The 5 new tests passed on the first run.

### 0.4.0 (2026-12-04): stage 4, monster warnings
- **New:**
  - Monster warnings (level 3) for monsters that are after you from behind or out of sight, plus an urgent warning for a hissing creeper.
  - Red outlines on every monster after you (level 6), only for you, following them as they move.
- **Changed from the plan:**
  - The plan said "warn of monsters". It's limited to monsters that are after you and that you can't see. In a pack like ATM10, warning about every monster nearby would chime all night. The ones you can already see don't need a warning.
- **Bugs found by testing and fixed:**
  - One new test failed because an earlier test had left a stone block in the same spot. The arena structure only stores its floor, so blocks from earlier tests can stay. The monster tests now clear the area first.

### 0.3.0 (2026-12-04): stage 3, safety and helping hands
- **New:**
  - Hazard warnings for lava and deep drops (level 1).
  - The dark-spot finder: hold a light source (level 2).
  - Fetching dropped items, with `/fairy fetch on|off|ignore|unignore|ignored` (level 4).
  - Highlighting of whole ore veins and chests through walls (level 5), sent only to the owner. Nothing is placed in the world, so nothing can be left behind.
  - The fairy data now also stores `fetch` and `ignore`. Old saves load with fetching on and an empty list.
- **Changed from the plan:**
  - The dark-spot finder starts when you hold a light source, instead of by command or click. That fits your "clicking is a bit silly" note, and it's exactly when you need it.
  - The fairy dims its own light while finding dark spots. Without that, its light hides the spots.
  - Highlights are drawn by the client from a small network message, instead of using glowing marker entities. Marker entities would be visible to every player and could be left in the world after a crash.
- **Bugs found by testing and fixed:**
  - The first highlight version drew boxes that walls hid. It was drawn mid-frame, and depth testing stayed in effect. It is now drawn after the whole level, with depth testing set to always pass, and the in-game screenshot shows the vein through stone.
  - In the client screenshots, lava and drop warnings never fired at first. The dev world was in creative mode, where they're off by design, and the scripted walk was slower than sneaking. The script now uses survival and a normal walking pace.
  - Three new tests failed because of test geometry, not the mod. The arena's floor is at y = −1 (one block lower than the tests assumed), so items fell a block and rooms had a gap under their walls. The tests now build their own floors and measure sideways distance.
- **Tried and rejected:** vanilla Display entities with the glowing outline, for highlights (visible to everyone, and they persist if not cleaned up).

### 0.2.0 (2026-12-04): stage 2, XP and the first abilities
- **New:**
  - The fairy now has its own XP and levels, from feeding (command or Bottle o' Enchanting) and stray XP orbs. Feeding levels it up for good, and abilities cost nothing yet.
  - The Fairy Bottle item, with a recipe and its own icon.
  - Abilities: warnings (level 1), wayfinder with marks, bed, spawn, last death and coordinates (level 2), and treasure sense for loot chests, Lootr chests and rare ores (level 3).
  - The `/fairy info`, `feed`, `mark`, `unmark`, `marks` and `guide` commands, three new sounds (still vanilla events), and new config options.
- **Changed from the plan:**
  - Abilities unlock at levels 1, 2 and 3, so you get something early. They're configurable.
  - Treasure sense also counts Lootr chests, because ATM10 turns world loot chests into Lootr chests and the feature would otherwise find almost nothing there.
- **Bugs found by testing and fixed:**
  - The wayfinder test failed at first. The cause was the test, not the mod: the test player was moved outside the loaded test area, and without a real player there the chunks don't tick. The test now stays inside the area.
  - The guide trail of white sparkles was too busy in the screenshots, so it now uses the fairy's own colour with an occasional white sparkle.

### 0.1.0 (2026-12-04): stage 1, the light companion
- First version: following, teleporting, curiosity, perching, moods, reactions, music, lantern mode, torch-level light with crash-safe cleanup, name and colour, commands, server config, English language file.
- **Changed from the plan:**
  - `/fairy recall` became `/fairy dismiss`, because "recall" could be read as "bring it back".
  - The fairy is never saved in the world but rebuilt from your player data. That's simpler and can't lose or duplicate fairies.
  - Lantern mode ends if you go more than 48 blocks away.
  - The blood-moon reaction is postponed.
- **Bugs found by testing and fixed before release:**
  - `/fairy color #12AB34` didn't parse (the `#` wasn't accepted).
  - The fairy stopped being curious once you'd stood still for 20 seconds, so it only ever perched. It now alternates, and gets restless on a perch after 15 to 40 seconds.
  - After the first screenshots the glow was too small and faint, so the halo and core were made bigger and brighter, and the shoulder spot moved forward so it's visible from both sides.
- **Tried and rejected:** running the game tests inside the full ATM10 pack with a network-less test player (see "How it was tested").

## Developer notes

For anyone who continues this mod:
- **Target:** NeoForge 21.1.266, Minecraft 1.21.1, Java 21, ModDevGradle 2.0.149, Gradle 9.2.1, Parchment 2024.11.17. Built from the official `NeoForgeMDKs/MDK-1.21.1-ModDevGradle` template.
- **Code map:** `FairyCompanion` (registration: entity, item `fairy_bottle`, attachment `fairy_data`, eight sound events, server config, command, events) · `entity/FairyEntity` (a `PathfinderMob` with `FlyingMoveControl` and `FlyingPathNavigation`; all behaviour is a state machine in `customServerAiStep`; states FOLLOW, CURIOUS, PERCH_SHOULDER, PERCH_BLOCK, STAY, CELEBRATE, GUIDE, POINT, COLLECT, ALERT, HAZARD, DARK, FETCH, MONSTER, HARVEST; `entity/WildFairyEntity` (ambient mob, wanders round its spawn point, heal-and-leave, caught with a glass bottle; colour in NBT `Color`) · `item/FairyJarItem` (colour in `custom_data`; tinted layer 1 via `RegisterColorHandlersEvent.Item`) · `data/cubicdreams_fairy_companion/neoforge/biome_modifier/wild_fairies.json` (`neoforge:add_spawns`); spawn placement registered in `FairyCompanion` with `RegisterSpawnPlacementsEvent`; the carried item is synced as an ItemStack; moods are synced as a byte) · `entity/FairyManager` (one fairy per player; `ensure()` every 10 ticks; removal on logout and server stop; reaction events) · `data/FairyData` (record stored on the player: summoned, name, colour, light, xp, marks, fetch, ignore; codec with optional fields so old saves load; `copyOnDeath`) · `net/HighlightPayload` (server to owner: style OUTLINE or FLOOR, colour, ticks, up to 128 positions; registered with `playToClient`; the handler lambda only touches the client class when it runs) · `client/ClientHighlights` (draws them in `RenderLevelStageEvent` stage AFTER_LEVEL, position-colour shader, depth function ALWAYS) · hazards live in `FairyManager.checkHazards` (every 5 ticks per player) spells in `entity/FairySpells` (also `tryRevive`, called from a `LivingDeathEvent` listener at `EventPriority.LOWEST` that skips cancelled events) (every 10 ticks; `points()` converts level + bar to XP points; paying uses `giveExperiencePoints(-cost)`; zaps use `indirectMagic(fairy, owner)` so kills credit the player), and monsters in `FairyManager.checkMonsters` (every 10 ticks; `HighlightPayload` style ENTITIES carries entity ids for the outlines) · `data/FairyLevels` (level curve and ability unlock levels) · `item/FairyBottleItem` · `META-INF/accesstransformer.cfg` (makes `ExperienceOrb.count` public, so merged orbs give their full XP) · `data/FairyLights` (SavedData of placed light positions; `place`, `remove` and `cleanup`; flags `UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE`) · `client/FairyRenderer` (camera-facing quads, `RenderType.eyes`, full-bright).
- **Tests:** `src/gametest/` with the `arena.nbt` structure (17×10×17; its stone floor is at relative y = −1, so build your own floor when a test depends on it). Hazard and monster checks are called directly from tests because FakePlayer doesn't tick. The arena keeps only its floor between tests, so clear the area (`clearArena`) when a test depends on empty air. Use NeoForge `FakePlayer` + `level.addNewPlayer`, not `makeMockServerPlayerInLevel`. Never add tick tasks (`onEachTick`) from inside a running task: the harness's hash map then re-runs tasks.
- **Design rules for this project:** no Nintendo names or assets; every other mod is an optional hook; the mod must work on plain NeoForge and dedicated servers; no telemetry; each ability gets a config switch. The stages and the XP design are in the design notes.

---

This mod was dreamed up and shaped by me, first for my own world and the friends I play with. It's a passion project, and I want to share it with the world in the hope that someone finds some joy in it.

I made it with AI tools, which did much of the heavy lifting: most of the code, textures and texts come from them. The direction and the play-testing are mine, and so are most of the ideas.

This mod is made purely for entertainment. Its characters and stories are fictional, and any resemblance to real people, places or events is coincidental. If you recognize your own work in here, please tell me in an [issue on GitHub](https://github.com/WickedEmbers/cubicdreams-fairy-companion/issues), and I'll credit or remove it.

Free and open under LGPL 3.0: use it, change it, carry it on, and keep it open for others.

– WickedEmbers

NOT AN OFFICIAL MINECRAFT PRODUCT. NOT APPROVED BY OR ASSOCIATED WITH MOJANG OR MICROSOFT.
