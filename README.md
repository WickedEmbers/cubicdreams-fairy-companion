# CubicDreams - Fairy Companion

*A small dream from the CubicDreams collection, by WickedEmbers. Made with AI tools, for fun, and free for the community.*

A NeoForge mod for Minecraft 1.21.1: a small, fuzzy, winged fairy that follows you, lights the way, perches on your shoulder, has moods, and learns abilities from its own skill tree as you spend time together.

- **Mod id:** `cubicdreams_fairy_companion` · **Version:** 0.8.0 (phase 1, "foundation", of design 1.0.0) · **Built:** 2026-12-05
- **Jar:** `cubicdreams_fairy_companion-1.21.1-0.8.0.jar`.
- **License:** LGPL-3.0-or-later. The texts are in `COPYING.LESSER` and `COPYING`.

## Purpose

A companion that feels like a small living creature, not an orb glued to your head, and that grows from a playful little thing into a capable helper. The full design is the design notes (frozen); it's built in five phases, each a playable version. **This version is phase 1, the foundation:** sparkle (its energy), the fairy menu and skill tree, the stop key, colour alerts, moods and happiness, calmer movement, the new look and new sounds. The 0.7.0 abilities carry over, now unlocked through the tree. Phases 2 to 5 add the rest of the tree.

It's a fairy mod in its own right: no names, sounds, art or catchphrases from any other game. The textures are generated for this mod by `tools/make_textures.py`, and every sound is a **vanilla sound event played by name** (no sound files are copied).

## How it works

**The fairy**
- Right-click a **Fairy Bottle** to let your fairy out, and again to call it back in to rest. `/fairy summon` and `/fairy dismiss` do the same. (The bottle stays until phase 5, when befriending a wild fairy replaces it.)
- Each fairy has a name, colour, **trait** (Diligent, Shy, Bold, Cheeky or Dreamy, chosen at random; traits have no effect yet, they come in phase 5), its own skill tree, sparkle and happiness. All of it is stored **on your player** in a roster (room for 16; phase 1 uses one), so it survives death, logging out and changing dimension.
- **It's never saved to the world.** The fairy is rebuilt from your player data, so it can't be lost in an unloaded chunk or duplicated.
- It **can't be hurt** by anything (the optional health of 0.7.0 is gone: the design says it never dies). `/kill` removes it, and it comes back a moment later.
- An old 0.7.0 fairy is converted on first load: same name and colour, and its old level becomes points to spend (level 6 gives 6 points). If you had fetching off, it stays off.

**Movement**
- Calmer than 0.7.0: about a third of the old cruising speed by default (`movement.speed`, 0.6). It still speeds up to catch you, and teleports to you if it falls 12 blocks behind or gets stuck.
- It picks a new spot to drift to every 3.5 to 7 seconds instead of every 1.5 to 3.
- **Look at it** from close by and it stops, turns to you and bobs in place, sometimes with a giggle, so you can see it properly.
- Low on sparkle it flies slower (80% below a quarter, 60% below a tenth). Sleepy or sad, slower still.

**The look**
- A fuzzy ball in its colour with a lighter middle, mostly solid now (not see-through), with a soft glow around it.
- Two tiny wings that flap fast in flight, slowly when perched or sleepy.
- It dims when sad, sleepy or low on sparkle, and droops a little lower when sad.

**Colour alerts**
- It flashes **red** for monsters, **yellow** for hazards and warnings, and **blue-green** for loot and finds. The colour holds for 3 seconds and then fades back to its own colour over 1 second. Treasure outlines are blue-green too, and monster outlines red.

**Light**
- It places one invisible vanilla **light block** (level 14, like a torch) where it is and moves it along. Real block light: it lights the area and stops mobs spawning nearby. Only in empty air, never replacing a block or water, and without neighbour updates, so observers and redstone never notice it.
- Every light it places is recorded. It's removed when the fairy moves, is dismissed, when you log out and when the server stops; leftovers from a crash are removed when the world starts again.

**Moods and happiness**
- Moods: *happy* (after a pet, a treat or a spell), *sleepy* (Overworld nights, or while you sleep), *jittery* (Nether, or after you're hurt), *dancing* (near a playing jukebox), and new: ***sad***.
- **Happiness** goes from 0 to 100 and starts at 70. It goes up with petting (+4, at most once every 30 seconds), treats (+3) and time together (+1 a minute while you're active). It goes down when you haven't petted it for 30 minutes (−2 a minute), in the rain (−2 a minute) and in darkness (−1 a minute: no daylight and its own light off, or barely any light).
- **Below 25 it's sad:** a sighing sound now and then, a droopy dim glow and slow flight. **A pet cheers it up** (+10 when sad, and it's happy right away).
- Happy fairies sometimes do a **loop-the-loop** with a little "wee".
- When Rekindle fails (see the tree), it loses 25 happiness.
- Higher happiness will bring gifts in phase 5.

**Sparkle (its energy)**
- A pool of **100**, plus **4 for every node learned**. It refills **1 per second**, **twice as fast while perched**.
- **Treats** refill 25: any **flower**, sweet berries, glow berries, sugar, honeycomb or a honey bottle (you get the glass bottle back). Right-click the fairy with one. When it's full and fully happy it politely refuses and nothing is used up.
- Spells cost sparkle (see the tree). Tier 1 of each branch is free. When it can't afford a spell it doesn't cast it; Petal Balm falls back to the free Dewdrop.
- **Reliability:** spells work about **40 / 55 / 70 / 85 / 95%** of the time at branch tiers 1 to 5. A miss shows a grey puff and a fizzle sound, costs a fifth of the sparkle, and it tries again after 5 seconds instead of waiting for the full cooldown. Each tier above 1 also cuts the cooldowns by 5% (at most by half).

**The stop key**
- Press **Y** (change it in Options, Controls, "CubicDreams - Fairy Companion"). It drops what it's doing (hands you anything it carries), comes back and only follows for **10 seconds**: no spells, no fetching, no flying off to monsters (it still says the warnings). Also in the menu and as `/fairy stop`.

**The fairy menu** (sneak + right-click the fairy with an empty hand, or `/fairy menu`, or a key you can bind: "Open the fairy menu", unbound by default)
- **Fairy:** name (type, then Enter or Save), colour (16 dye swatches or a hex colour like `#FF66CC`), trait, sparkle and happiness bars, points, XP to the next point, and buttons for light on/off, stay here / follow me, and stop.
- **Behaviour:** every ability it has learned, each with an On/Off button.
- **Skill tree:** five columns (branches) of five tiers. Learned nodes are filled in the branch colour; the next one you can learn has a white border. Hover a node for its name, description and reliability; click to learn it. A small grey corner means "coming in a later version": you can learn it now, and it starts working when that phase arrives.

**Skill points**
- A new fairy starts with **1 point**. More points come from **fairy XP**: 1 XP for every minute you're active (not for AFK time: 5 minutes without moving or turning stops it), plus XP for doing its jobs (fetching, finding treasure, warning you, casting spells), capped at 20 job XP per 10 minutes.
- Point number *k* costs 40 + 16 × (*k* − 1) XP (40, 56, 72, ...). All 25 points take about 5,400 XP: roughly 30 to 90 hours of play, depending on how much it helps. That's the "slowly" from the design. All three numbers are in the config.
- Each tier must be learned in order. `/fairy forget` gives all points back.

**The tree in 0.8.0** (what each node does now; the rest of each node comes in its phase)

| Branch | Tier | Node | Works in 0.8.0 | Phase |
|---|---|---|---|---|
| Training | 1 | Curious | **Fetching:** picks up items lying still within 10 blocks and puts them down at your feet. Leaves alone items a player threw, items for someone else, items in water, moving or on a hopper, and your ignore list. Never loses an item. | Pranks and the untrained troublemaker: phase 3 |
| Training | 2 | On duty | Later | 3 |
| Training | 3 | Helpful | **Harvesting:** harvests ripe crops within 6 blocks and replants them from their own seeds. Respects `mobGriefing`. | Growth dust, XP orbs: phase 3 |
| Training | 4–5 | Tidy, Devoted | Later | 3 |
| Healing and protection | 1 | Dewdrop | When you're at 30% health or less: heals 1 heart, free, every 45 s. | 2 |
| Healing and protection | 2 | Petal Balm | At 40% or less: heals a quarter of your max health for 15 sparkle. **Petal ward:** Resistance I for 8 s when a monster hurt you in the last 5 s and you're below 70%, 20 sparkle, every 40 s. | 2 |
| Healing and protection | 3 | Kindred Glow | Heals your own tamed pets within 16 blocks at half health or less: 3 hearts for 10 sparkle, once per pet every 30 s. | Nearby players, petal hearts: phase 2 |
| Healing and protection | 4 | Heartsong | Later (stronger heals, healing over time). The name is a placeholder. | 2 |
| Healing and protection | 5 | Rekindle | When you would die: with **50+ sparkle** it casts (95%), you're back at half health with Regeneration II, Resistance II and Fire Resistance, and it drains all its sparkle. With **less**, it gives everything and **rests in its jar for 60 minutes of play** (always works). Then a 20-minute rest before it can do it again. Totems and other mods' death protection go first; never against `/kill` or the void. | 2 |
| Hazards | 1 | Warnings | Lava right beside you or ahead, and long drops (8+ blocks, not into water) ahead while you walk: it says so, glows yellow and hovers over the spot. | 4 |
| Hazards | 2–5 | Featherfall, Ember veil, Antidote, Safe haven | Later | 4 |
| Combat | 1 | Pester | Monsters after you that you can't see (behind you or out of sight), and hissing creepers: it says so, flashes red and hovers over the monster. Within 16 blocks. | 2 |
| Combat | 2 | Mark | Also outlines every monster after you in red, through walls, for 5 s. | 2 |
| Combat | 3 | Meddle | Later | 2 |
| Combat | 4 | Sting | **Spark shots** at the monster attacking you (or the one you're fighting while it's after you): 1.5 hearts every 1.5 s, 5 sparkle each. It keeps going for 30 s after your last hit. Never iron or snow golems, players or pets. | 2 |
| Combat | 5 | Wild Magic | Later | 2 |
| Explorer | 1 | Home | **Wayfinder:** `/fairy guide <mark / bed / spawn / death / x y z>`. **Dark spots:** hold a torch and it shows where monsters could spawn. | Biomes and the "what are you looking for" bar: phase 4 |
| Explorer | 2 | Biomes | Later | 4 |
| Explorer | 3 | Ores and treasure | **Treasure sense:** unopened loot chests (including Lootr) and rare ores within 8 blocks, with a blue-green flash. **Highlighting:** outlines the whole vein or chest through walls for 10 s. | Ore sight, night vision: phase 4 |
| Explorer | 4–5 | Buildings, Anything | Later | 4 |
| (free) | – | – | **Warnings** about a tool or armour piece about to break, and about hunger. | – |

**Wild fairies** (unchanged from 0.7.0; phase 5 reworks them)
- Small glowing fairies (now with the new look) at night in flower forests, meadows, cherry groves and sunflower plains, and any time in lush caves. Touch one while hurt and it heals you once; catch one with a glass bottle in a Fairy Jar.

**Interacting**
- **Right-click** with an empty hand: pet it.
- **Right-click with a treat:** sparkle and happiness.
- **Right-click with a dye:** recolour it (uses the dye).
- **Sneak + right-click** with an empty hand: the menu. (In 0.7.0 this toggled lantern mode; that's now the "Stay here" button and `/fairy stay`.)
- **Name tag:** names it.
- Only the owner can do these.

## Commands

All players can use these for their own fairy (no op needed), except `points add`.

| Command | Does |
|---|---|
| `/fairy summon` / `dismiss` | Calls your fairy / sends it to rest |
| `/fairy stop` | Same as the stop key |
| `/fairy menu` | Opens the menu |
| `/fairy stay` / `follow` | Lantern mode (it stays as a light; comes back if you go 48+ blocks away) / follow again |
| `/fairy name <name>` | Up to 32 characters; `/fairy name` alone removes it |
| `/fairy color <dye or #RRGGBB>` | e.g. `light_blue` or `#FF66CC` |
| `/fairy light on` / `off` | Its light |
| `/fairy info` | Trait, points, XP to the next point, sparkle, happiness, each branch's tier, Rekindle readiness |
| `/fairy learn <branch>` | Learns the next tier: `training`, `healing`, `hazards`, `combat`, `explorer` |
| `/fairy toggle <ability>` | Switches a learned ability on or off (tab-completes the names) |
| `/fairy forget` | Forgets everything learned; the points come back |
| `/fairy points add <n>` | **Operators only:** gives or takes points (for testing) |
| `/fairy mark` / `unmark` / `marks` | Places for the wayfinder |
| `/fairy guide <place>` / `stop` | Wayfinder (Explorer 1) |
| `/fairy fetch on` / `off` / `ignore [item]` / `unignore [item]` / `ignored` | Fetching on or off (same as the Behaviour tab), and the ignore list |

Removed: `/fairy feed` (XP no longer goes into the fairy) and `/fairy spells on|off` (switch abilities in the Behaviour tab).

## Config

`config/cubicdreams_fairy_companion-server.toml` in the instance (or server) folder, created on first start with comments. To give one world different settings, copy it into that world's `serverconfig/` folder (NeoForge's per-world override). On upgrade NeoForge corrects the file by itself: new settings are added, removed ones dropped, and the old file is kept as `cubicdreams_fairy_companion-server-N.toml.bak`. Settings you changed and that still exist keep your value.

| Setting | Default | Notes |
|---|---|---|
| `light.enabled` / `light.level` | true / 14 | |
| `movement.speed` | 0.6 | **New.** 0.2–2.0; 1.0 is the 0.7.0 speed |
| `movement.followRadius` / `teleportDistance` / `stayMaxDistance` | 4.0 / 12 / 48 | blocks |
| `personality.curiosity` | 1.0 | 0 = never strays, 4 = four times as often |
| `personality.chestPeeking` / `perching` / `moods` / `reactions` / `music` / `ambientSounds` | true | |
| `general.allowSummonCommand` | true | false = only the Fairy Bottle lets a fairy out |
| `tree.startingPoints` | 1 | **New.** Points a new fairy starts with |
| `tree.pointBase` / `tree.pointStep` | 40 / 16 | **New.** Point *k* costs base + step × (*k* − 1) fairy XP |
| `tree.xpPerMinute` / `tree.jobXpPer10Minutes` | 1 / 20 | **New.** Time XP while active / cap on job XP |
| `tree.reliability` | 0.40, 0.55, 0.70, 0.85, 0.95 | **New.** Spell success at branch tiers 1–5 |
| `sparkle.base` / `perNode` / `refillPerSecond` / `treat` | 100 / 4 / 1 / 25 | **New** |
| `abilities.warnings` / `wayfinder` / `treasureSense` / `hazards` / `darkSpots` / `fetch` / `highlight` / `monsterWarnings` | true | Server-wide switches |
| `abilities.treasureRadius` / `hazardDropHeight` / `darkSpotRadius` / `fetchRadius` / `highlightSeconds` | 8 / 8 / 12 / 10 / 10 | |
| `abilities.monsterRadius` | 16 | 4–64 blocks (the per-tier radius comes in phase 2) |
| `abilities.treasureOreTags` | c:ores/diamond, emerald, netherite_scrap, allthemodium, vibranium, unobtainium | Missing tags are ignored |
| `spells.heal` / `petCare` / `shield` / `zap` / `revive` | true | Server-wide switches |
| `spells.healBelow` / `healSmall` / `healShare` / `healSparkle` / `healCooldown` | 0.4 / 2.0 / 0.25 / 15 / 45 | Petal Balm threshold / Dewdrop amount (health) / Balm share of max health / sparkle / seconds |
| `spells.petHealSparkle` | 10 | |
| `spells.shieldSparkle` / `shieldCooldown` | 20 / 40 | |
| `spells.zapDamage` / `zapSparkle` / `zapInterval` / `zapMemorySeconds` | 3.0 / 5 / 30 / 30 | health / sparkle / ticks / seconds |
| `spells.harvestAllowed` / `harvestRadius` | **true** / 6 | **Renamed** from `spells.harvest`, now on: learning Helpful is the opt-in |
| `spells.reviveSparkle` / `reviveChance` / `reviveCooldownMinutes` / `sacrificeMinutes` | 50 / 0.95 / 20 / 60 | |
| `wild.spawn` / `healOnTouch` / `catching` | true | Spawn biomes: `data/cubicdreams_fairy_companion/neoforge/biome_modifier/wild_fairies.json` |

Removed in 0.8.0: `levels.*`, `abilities.collectOrbs`, `abilities.bottleXp`, `companion.mortal`, `companion.faintMinutes`, `spells.healAmount`, `spells.reviveCostLevels`. The XP-based costs (`healCost`, `petHealCost`, `shieldCost`, `zapCost`) were renamed to `...Sparkle`, so old XP numbers can't be mistaken for sparkle.

## Dependencies and environment

| Item | Version | Where | Keep a local copy? |
|---|---|---|---|
| Minecraft | 1.21.1 | | |
| NeoForge | 21.1.266 (minimum this mod accepts: 21.1.266) | maven.neoforged.net | Comes with ATM10 8.6 |
| Java | 21 (built with OpenJDK 21.0.13) | | |
| Gradle | 9.2.1 (wrapper) | services.gradle.org | The wrapper downloads it |
| ModDevGradle | 2.0.149 | maven.neoforged.net | |
| Parchment mappings | 1.21.1 / 2024.11.17 | parchmentmc.org | |
| Python 3 + Pillow | 13.0.0 (only to regenerate the textures) | | No |

**No other mods are required.** Works with ATM10 8.6. Needed on **both client and server** (the menu is client code; the server sends it its data).

**Keep a local copy** of the jar and the source. The build pulls its tools from the internet; if those ever disappear, the jar still works on Minecraft 1.21.1.

## Setup

1. Keep your main instance untouched. In your launcher, right-click the instance, **Copy**, and name it something like `Fairy Test` (or reuse the test copy from 0.7.0).
2. Remove the old `cubicdreams_fairy_companion-1.21.1-0.7.0.jar` from the copy's `minecraft/mods/` folder and put `cubicdreams_fairy_companion-1.21.1-0.8.0.jar` in.
3. Start the copy and open the test world. Your fairy comes back with its name and colour, and its old level as points to spend. Sneak + right-click it to open the menu.
4. Check **Options, Controls, Key Binds, "Fairy Companion"**: the stop key is **Y**. If Y is red there (another mod uses it), pick another key.
5. When you're happy with it, put the same jar into your main instance's `mods/` folder (and remove the old one).

**What it changes:** one jar in `mods/`; the config file `config/cubicdreams_fairy_companion-server.toml` (corrected on first start; the old one is kept as a `.bak` next to it); per-player fairy data inside the world's player data (converted from 0.7.0 on first load; **0.7.0 can't read the new form**, so keep a world backup if you might go back); a small record file per dimension (`data/cubicdreams_fairy_companion_lights.dat`) for light cleanup; the key binds in `options.txt`.

## Uninstall (cleanly)

1. Run `/fairy dismiss` (or just log out), then close the world normally. That removes the fairy and its light.
2. Remove the jar from `mods/`.
3. Optional: delete `config/cubicdreams_fairy_companion-server.toml` and its `.bak` files, and `data/cubicdreams_fairy_companion_lights.dat` from each world that used it.

If the game **crashed** while a fairy was out and you remove the mod before starting that world again, one invisible light block can be left where the fairy was. Start the world once with the mod still installed (that cleans up), then remove it. The leftover player data is harmless; Minecraft ignores it without the mod.

## Usage

Let it out, play, and pet it now and then. When `/fairy info` or the chat says it has a point, open the menu (sneak + right-click), go to **Skill tree** and click the next node in a branch. Switch anything off in **Behaviour**. Press **Y** whenever you want it to stop what it's doing. Feed it flowers when it's tired.

## Build from source

    # needs Java 21
    unzip Fairy-Companion-Source_0.8.0.zip -d cubicdreams_fairy_companion && cd cubicdreams_fairy_companion
    ./gradlew build                 # jar appears in build/libs/
    ./gradlew runGameTestServer     # runs the 45 automated tests (prints "All 45 required tests passed")
    ./gradlew runClient             # dev client; runs a scripted visit and takes screenshots (see below)
    python3 -I tools/make_textures.py src/main/resources/assets/cubicdreams_fairy_companion/textures/entity   # only to regenerate fairy.png

`runClient` is set up for automated testing: it opens a world called `fairytest` from `run/saves/` (copy any world there, e.g. the `run/world` the test server creates), runs a scripted visit, saves screenshots to `run/screenshots/` and quits. Remove `sourceSet = sourceSets.gametest` and the two lines after it in `build.gradle` for a normal dev client. Headless, it runs under `xvfb-run -a -s "-screen 0 1280x720x24"` with `LIBGL_ALWAYS_SOFTWARE=1`.

To also test Lootr support, put `lootr-neoforge-1.21.1-1.11.38.127.jar` (from ATM10) into `run/mods/`; without it that one test passes trivially.

Test code (`src/gametest/`) is a separate source set and is **never** included in the mod jar.

## How it was tested (0.8.0)

| Test | Result |
|---|---|
| 45 automated game tests: the 0.7.0 behaviour tests, now unlocked through the tree (each "locked" test checks the tier below), plus new ones: learning spends points, fairy XP earns them, the pool grows, forgetting gives them back; switching an ability off and on; a 0.7.0 save converts (name, colour, level 6 to 6 points, fetching off kept) and saves and loads again in the new form; a flower gives 25 sparkle and happiness, and a pet cheers up a sad fairy; sparkle refills 1 a second and the client sees the level; the stop key stops spells; Dewdrop is free and Petal Balm costs 15; no Balm without sparkle and nothing when switched off; failed spells fizzle and cost a fifth, and a failed Rekindle drains everything and makes it sad; Rekindle casts with sparkle, then rests; the sacrifice with low sparkle puts it in its jar for 60 minutes, it can't be summoned meanwhile and comes back by itself; no Rekindle against `/kill` or below tier 5; the companion can't be hurt | **45 of 45 pass** on all 5 runs after the fixes, the last one on the final code. Spells are tested with reliability set to 100% (and 0% for the fizzle test) |
| Headless client (software rendering, no shaders) | Screenshots in `previews/`: the new look by night and day, the red and blue-green alerts, the sad fairy, and the three menu tabs. These showed two layout bugs, now fixed (see Changelog) |
| ATM10 8.6 dedicated server (ServerFiles-8.6, NeoForge 21.1.266, 468 mods + this jar) | Starts cleanly ("Done") and stops cleanly, also with the 0.7.0 config file in place: NeoForge corrected it (old keys dropped, new ones added with defaults, `.bak` kept) with no errors from this mod |
| Large modpacks, extra mods, shaders, real play | **Not tested yet:** needs a real game. Especially: the look with shaders, whether Y is free, speed and sparkle balance, and the menu at your GUI scale |

## Known limits (0.8.0)

- **Phase 1 only:** the tree has all 25 nodes, but 12 of them don't do anything yet (marked "coming in a later version"). Traits, gifts, faster refill at night, the iron dislike, pranks, the duty toggle and the "what are you looking for" bar come in later phases.
- **The node list isn't a datapack file yet.** The design says "a data file a datapack can override". In 0.8.0 the names and descriptions are in the language file (a resource pack can change them) and all numbers are in the config; the structure (5 × 5, which ability sits where) is in code. A real data file is planned with phase 2, when the nodes get their own numbers.
- Happiness has no effect yet besides moods, sounds and the glow (gifts come in phase 5). It drops in the rain even under a roof if the fairy itself is out in it.
- The "ignored for 30 minutes" clock restarts whenever the fairy is recreated (logging in, changing dimension, respawning), so in practice it mostly applies to long sessions.
- The look-at pause works within 6 blocks and needs you to look almost straight at it.
- The colour picker is 16 dye swatches plus a hex box, not a free colour wheel.
- The menu tree has no scrolling and no icons per node; that's fine for 25 nodes.
- Highlights, the new body and the wings are drawn with vanilla render types; with Iris shader packs they're untested.
- The light moves in whole-block steps, and it stops mob spawning around you like torches would (turn it off at a mob farm).
- The wayfinder can't guide across dimensions. Treasure sense forgets what it showed you when you log out.
- Harvesting knows crops built on vanilla's crop block; not sugar cane, melons, pumpkins, cocoa or nether wart.
- Fetching also brings monster drops; add them to the ignore list if you don't want them. It puts items at your feet, not in your inventory.
- Inside other players' claimed chunks (FTB Chunks) it still fetches and lights. Claim checks come later (design guard rails).
- Wild fairies share the ambient spawn group with bats, and only use five vanilla biomes (phase 5 reworks them).

## Changelog

### 0.8.0 (2026-12-05): phase 1, the foundation
- **Why:** the 0.7.0 play-test and the redesign (design 1.0.0). It was too fast and hard to see, the piano sounds didn't fit, levels and XP feeding felt wrong, and it needed a skill tree, an energy bar with cooldowns, a way to stop it, colour alerts and a fuzzier look with tiny wings.
- **New:**
  - The roster data model: each fairy is a profile (id, name, colour, trait, fairy XP, bonus points, learned tiers, sparkle, happiness, switched-off abilities, Rekindle readiness) in a list on the player, with a leader. 0.7.0 saves convert on load.
  - The skill tree: 5 branches × 5 tiers, points from time together and jobs, learning in order, forgetting. The 0.7.0 abilities moved onto it (see the table above).
  - Sparkle: a pool that grows with learning, refills (faster when perched), treats, costs, and slower flight when low.
  - Reliability per tier, with fizzles.
  - The fairy menu with three tabs, opened by sneak + right-click, `/fairy menu` or a key. Two new network messages (menu data to the player, actions to the server; the server checks every action).
  - The stop key (Y) and `/fairy stop`.
  - Colour alerts (red, yellow, blue-green), fading back.
  - Happiness and a sad mood, petting and treats, a loop-the-loop when happy.
  - Look-at pause.
  - The new look: one generated sprite sheet (`fairy.png`: fuzzy body and wing), drawn as glow, two flapping wings and the body with a lighter middle. Wild fairies use it too.
  - Commands `stop`, `menu`, `learn`, `toggle`, `forget`, `points add`; a new `/fairy info`.
  - Three new sound events: `fairy.fizzle`, `fairy.sad`, `fairy.wee`.
- **Changed:**
  - Sounds: the note-block chime, pling and bell (the "piano") are replaced with allay sounds (ambient, item taken, item thrown, item given, hurt at a low pitch for sad). The fizzle uses the vanilla fire-extinguish sound. Petting keeps the giggle you liked.
  - Speed: new `movement.speed` (0.6) on all flying, and calmer drifting (new spot every 3.5–7 s).
  - Spells now cost sparkle, not your XP; Rekindle drains sparkle or sacrifices itself, instead of costing 50 levels.
  - Sneak + right-click opens the menu instead of toggling lantern mode.
  - Harvesting is on by default at the server level (`spells.harvestAllowed`), because learning Helpful is now the opt-in.
  - The fairy can never be hurt (optional health removed).
  - `FairyManager.tickSecond` handles resting, AFK detection, refill and the once-a-minute happiness and XP.
- **Removed:** fairy levels (`FairyLevels`), `/fairy feed`, the Bottle o' Enchanting feeding, catching XP orbs for itself (it comes back as Helpful's orb gathering in phase 3, for you), `/fairy spells`, optional health and fainting, the unused access transformer.
- **Deviations from the design, for you to check:**
  - The node list is language file + config + code, not yet a datapack data file (see Known limits).
  - The Fairy Bottle stays until phase 5.
  - Healing tier 4 is named "Heartsong" as a placeholder (the design leaves it unnamed; you liked the name earlier).
  - Kindred Glow heals pets only for now; nearby players and petal hearts come in phase 2.
- **Bugs found by testing and fixed:**
  - Lava and drop warnings, and harvesting, failed their first test run: the tests didn't teach Hazards 1, and the test world's config still had the 0.7.0 `harvest = false`. That second one would also have hit existing worlds, so the setting was renamed.
  - A fairy back from its 60-minute rest didn't reappear until the next check; it now comes out right away.
  - The first menu screenshots showed the Behaviour tab's two columns overlapping and the "next point" text overlapping the points line. Behaviour now uses one column while it fits (two with shortened names after that), and "next point" has its own line.
  - Old XP costs (`healCost = 30`, `zapCost = 2`) would have carried over into sparkle costs on upgrade. The keys were renamed, so the new defaults apply.
- **Tried and rejected:** Pufferfish's Skills for the tree (decided in the design discussion: the mod should work on its own). Separate render types for the body and the wings: the game may draw them in either order, so the wings could end up in front of the body; one sprite sheet keeps them in one batch.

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
- **Target:** NeoForge 21.1.266, Minecraft 1.21.1, Java 21, ModDevGradle 2.0.149, Gradle 9.2.1, Parchment 2024.11.17. Built from the official `NeoForgeMDKs/MDK-1.21.1-ModDevGradle` template. Design: the design notes (frozen; phases 1–5). This is phase 1.
- **Data:** `data/FairyData` (record on the player, attachment `fairy_data`, `copyOnDeath`): summoned, light, marks, ignore, `roster` (list of `FairyProfile`, max 16), `leader` (UUID), `restTicks` (online ticks left in the jar after a sacrifice). Its codec reads the 0.7.0 fields (`name`, `color`, `xp`, `fetch`) once and converts them (level from the old thresholds becomes bonus points). `data/FairyProfile`: id, name, colour, trait, xp, bonusPoints, tiers (branch key → 0..5), sparkle (−1 = full), happiness (0..100, default 70), disabled ability keys, reviveReadyAt. `data/FairyTree`: `Branch` (icon item and colour), `Ability` (branch + tier; `implemented()` = some ability sits on that node), point costs, reliability from config. Lang keys: `branch.cubicdreams_fairy_companion.<b>`, `node.cubicdreams_fairy_companion.<b>.<t>` (+ `.desc`), `ability.cubicdreams_fairy_companion.<a>`, `trait.cubicdreams_fairy_companion.<t>`.
- **Server logic:** `entity/FairyManager` (one fairy per player; `ensure()` respawns it when the leader changes; `tickSecond` once a second: rest, AFK, refill, happiness and XP once a minute; `addXp`, `jobXp` (capped per 10 minutes), `spend`, `sparkle`, `updateLeader` which also syncs the entity; hazards and monsters checks). `entity/FairySpells` (every 10 ticks: Dewdrop / Petal Balm, Petal ward, Sting zaps, pet care, all through `attempt()` = sparkle check + reliability roll + fizzle; `tryRevive` at `LivingDeathEvent` LOWEST: cast with ≥ reviveSparkle or sacrifice). `entity/FairyEntity` (a `PathfinderMob` with `FlyingMoveControl`; state machine in `customServerAiStep`; synced data: COLOR, MOOD, PERCHED, CARRIED, SPARKLE (0..1 in 2% steps), ALERT (`(counter << 24) | rgb`, 0 = none; the client restarts its fade in `onSyncedDataUpdated`); `flyTo` multiplies every speed by `movement.speed`; the FlyingMoveControl's speed effect is roughly quadratic, so 0.6 is about a third of the old cruising speed; `stop()`, `fizzle()`, `pet()`, treats in `mobInteract`).
- **Network:** `net/FairyNetwork` registers all payloads (registrar version "2"): `HighlightPayload` (S2C), `FairyMenuPayload` (S2C snapshot; `open` flag), `FairyActionPayload` (C2S: OPEN, STOP, RENAME, COLOR, TOGGLE, LEARN, LIGHT, STAY; the server validates everything). Client handlers sit in lambdas so client classes never load on a server.
- **Client:** `client/FairyScreen` (tabs; tree layout constants NODE 22, COL_W 56, ROW_H 28; panel 300 × 210), `client/ClientKeys` (stop = Y, menu = unbound; category `key.categories.cubicdreams_fairy_companion`), `client/FairyRenderer.drawFairy` (additive halo with `fairy_glow.png` via `RenderType.eyes`, then wings and body from `fairy.png` (128 × 64: body left, wing right) via `RenderType.entityTranslucentEmissive`, full bright; shared with `WildFairyRenderer`), `client/ClientHighlights` (AFTER_LEVEL, depth ALWAYS). Textures come from `tools/make_textures.py` (Pillow, fixed seed).
- **Tests:** `src/gametest/` with the `arena.nbt` structure (floor at relative y = −1). Helpers: `player()` (FakePlayer + `addNewPlayer`; also sets reliability and Rekindle chance to 100%), `teach(p, branch, tier)`, `summon`, `setSparkle`, `fairy(p)`. FakePlayers don't tick, so call `FairyManager.tickSecond`, `checkHazards`, `checkMonsters` and `FairySpells.check` directly. Don't add `onEachTick` from inside a running task. The test world's config persists in `run/config/` between runs, so set any config a test depends on. `devclient/ClientAutoTest` is the scripted screenshot visit (`-Dcubicdreams_fairy_companion.autotest=true`).
- **Rules for this project:** no Nintendo names or assets ("a fairy mod, not a Zelda mod"); every other mod is an optional hook; plain NeoForge and dedicated servers must work; no telemetry.  Next: phase 2 (Combat, and Healing and protection), per the design.

---

This mod was dreamed up and shaped by me, first for my own world and the friends I play with. It's a passion project, and I want to share it with the world in the hope that someone finds some joy in it.

I made it with AI tools, which did much of the heavy lifting: most of the code, textures and texts come from them. The direction and the play-testing are mine, and so are most of the ideas.

This mod is made purely for entertainment. Its characters and stories are fictional, and any resemblance to real people, places or events is coincidental. If you recognize your own work in here, please tell me in an [issue on GitHub](https://github.com/WickedEmbers/cubicdreams-fairy-companion/issues), and I'll credit or remove it.

Free and open under LGPL 3.0: use it, change it, carry it on, and keep it open for others.

– WickedEmbers

NOT AN OFFICIAL MINECRAFT PRODUCT. NOT APPROVED BY OR ASSOCIATED WITH MOJANG OR MICROSOFT.
