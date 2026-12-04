# CubicDreams - Fairy Companion

*A small dream from the CubicDreams collection, by WickedEmbers. Made with AI tools, for fun, and free for the community.*

A NeoForge mod for Minecraft 1.21.1: a small glowing fairy that follows you, lights up the area like a torch, perches on your shoulder, wanders off to look at things, and reacts to what you do. You can name it and colour it.

- **Mod id:** `cubicdreams_fairy_companion` · **Version:** 0.1.0 (stage 1 of the plan) · **Built:** 2026-12-04
- **Jar:** `cubicdreams_fairy_companion-1.21.1-0.1.0.jar`.
- **License:** LGPL-3.0-or-later. The texts are in `COPYING.LESSER` and `COPYING`.

## Purpose

A companion that feels like a small living creature rather than an orb glued to your head. It's built in stages; this version is **stage 1, the light companion**. Later stages (XP, alerts, wayfinder, spells, resurrection, wild fairies) are listed in the design notes.

It's inspired by the fairies of a well-known adventure series, but it contains no names, sounds, textures or models from it. The glow texture was generated for this mod, and all sounds are **vanilla sound events played by name** (no sound files are copied).

## How it works

**The fairy**
- `/fairy summon` gives you a fairy. It's tied to you (one per player), comes back when you log in, after you die, and when you change dimension.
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

**Interacting**
- **Right-click** with an empty hand: pet it.
- **Sneak + right-click** with an empty hand: toggle **lantern mode** (it stays and hovers there as a light). If you walk more than 48 blocks away it returns to you.
- **Right-click with a dye:** recolour it (uses up the dye).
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
2. Put `cubicdreams_fairy_companion-1.21.1-0.1.0.jar` into the copy's `minecraft/mods/` folder.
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
    ./gradlew runGameTestServer     # runs the 7 automated tests (prints "All 7 required tests passed")
    ./gradlew runClient             # dev client; runs a scripted visit and takes screenshots (see below)

`runClient` is set up for automated testing: it opens a world called `fairytest` from `run/saves/` (copy any world there, e.g. the `run/world` the test server creates), runs a scripted visit, saves screenshots to `run/screenshots/` and quits. Remove `sourceSet = sourceSets.gametest` and the two lines after it in `build.gradle` for a normal dev client.

Test code (`src/gametest/`) is a separate source set and is **never** included in the mod jar.

## How it was tested (0.1.0)

| Test | Result |
|---|---|
| 7 automated game tests (light placed and recorded; dismiss and logout remove fairy and light; teleport when far, leaving no light behind; all commands incl. bad input; light never triggers an observer; crash cleanup removes leftovers and never replaces solid blocks; a 2-minute soak next to a chest of diamonds, flowers, a lantern, a fence and chickens: never more than one light, chest untouched, it got curious and perched) | Pass, 6 runs in a row on plain NeoForge 21.1.266 |
| Headless client (software rendering, no shaders), scripted night and day visit | Orb visible and coloured, perches on shoulder, light circle on the ground, light off removes it, name and colour commands work. Screenshots in `previews/` |
| ATM10 8.6 dedicated server (ServerFiles-8.6, NeoForge 21.1.266, 468 mods + this jar) | Starts cleanly twice (first start 14.7 s, final jar 3.5 s), no errors from this mod, config file created, stops cleanly |
| The 7 game tests inside the full ATM10 mod set | **Not possible here:** the test player has no network connection, and several ATM10 mods (JourneyMap, AppleSkin, Accessories) crash on that. A test-harness limit, not a problem with this mod |
| A larger set of extra mods, shaders, real gameplay feel | **Not tested yet:** needs testing in game |

## Known limits (0.1.0)

- The light moves in whole-block steps (that's how block light works).
- Light is real block light, so it stops mob spawning around you, like carrying torches would. Turn it off with `/fairy light off` if you want mobs, e.g. at a mob farm.
- The fairy only follows and lights up; leveling and abilities come in later stages.
- The optional Enhanced Celestials blood-moon reaction from the plan isn't in this version yet (it needs that mod's API checked first).
- Inside claimed chunks of *other* players (FTB Chunks), the fairy's light still appears. Multiplayer claim checks are planned for a later stage.

## Changelog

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
- **Code map:** `FairyCompanion` (registration: entity, attachment `fairy_data`, five sound events, server config, command, events) · `entity/FairyEntity` (a `PathfinderMob` with `FlyingMoveControl` and `FlyingPathNavigation`; all behaviour is a state machine in `customServerAiStep`; states FOLLOW, CURIOUS, PERCH_SHOULDER, PERCH_BLOCK, STAY, CELEBRATE; moods are synced as a byte) · `entity/FairyManager` (one fairy per player; `ensure()` every 10 ticks; removal on logout and server stop; reaction events) · `data/FairyData` (record stored on the player, codec, `copyOnDeath`) · `data/FairyLights` (SavedData of placed light positions; `place`, `remove` and `cleanup`; flags `UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE`) · `client/FairyRenderer` (camera-facing quads, `RenderType.eyes`, full-bright).
- **Tests:** `src/gametest/` with the `arena.nbt` structure (17×10×17, stone floor). Use NeoForge `FakePlayer` + `level.addNewPlayer`, not `makeMockServerPlayerInLevel`. Never add tick tasks (`onEachTick`) from inside a running task: the harness's hash map then re-runs tasks.
- **Design rules for this project:** no Nintendo names or assets; every other mod is an optional hook; the mod must work on plain NeoForge and dedicated servers; no telemetry; each ability gets a config switch. The stages and the XP design are in the design notes.

---

This mod was dreamed up and shaped by me, first for my own world and the friends I play with. It's a passion project, and I want to share it with the world in the hope that someone finds some joy in it.

I made it with AI tools, which did much of the heavy lifting: most of the code, textures and texts come from them. The direction and the play-testing are mine, and so are most of the ideas.

This mod is made purely for entertainment. Its characters and stories are fictional, and any resemblance to real people, places or events is coincidental. If you recognize your own work in here, please tell me in an [issue on GitHub](https://github.com/WickedEmbers/cubicdreams-fairy-companion/issues), and I'll credit or remove it.

Free and open under LGPL 3.0: use it, change it, carry it on, and keep it open for others.

– WickedEmbers

NOT AN OFFICIAL MINECRAFT PRODUCT. NOT APPROVED BY OR ASSOCIATED WITH MOJANG OR MICROSOFT.
