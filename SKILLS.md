# Five ways to be a good friend · 1.8.0

Each fairy keeps her own five branches and five tiers. This review keeps the original skill costs, unlocks, saved progress, ability switches and ultimate identities. It changes what several learned abilities can do. No respec is needed.

## What to try first

- **A group trip.** Mark a flat clearing in the same dimension. Have friends sneak within 16 blocks of the caster. Bring each traveler's following pets within 32 blocks of that pet's owner. Clear the destination of hazards and leave space for the group. Use Fairy ring and check the arrival count.
- **A material run.** Hold a plain gold ingot or an Allthemodium ingot, select your Explorer 5 fairy and choose Fetch held on the Find tab. She takes one and may lose it. After 15 minutes of played time, right-click her with an empty hand. The sample is part of the returned total.
- **A last stand.** In a fight, try Alt+Y or `/fairy swarm`. The manual and automatic calls spend the same ten-minute cooldown. If you want the emergency rescue available, save the call. Rebind it under Fairy Companion in Controls.
- **A long build.** With Helping hand enabled, type `/fairy refill` once. Hold a low stack of plain building blocks and keep matching stacks in the backpack. Say the command again to turn it off.

## Companion · From mischief to dependable help

| Tier | Skill review | 1.8.0 decision |
| --- | --- | --- |
| 1 | Fetch is useful immediately. It has to stay distinct from the long Explorer trip. | Keep pickup of loose items and its ignore list. Each Companion step now cuts prank frequency by ten percentage points at defaults, twice the weight of other steps. The combined cap stays 85%. |
| 2 | Focus lets a player choose a serious moment. Planting turns curiosity into care. | Keep the happiness trade and protections for precious seeds. A fairy can still be playful outside Focus. |
| 3 | Farm help, Tidy and Close doors suit a responsible companion. | Keep harvest and replant together, return her own mess and use matching containers. Leave door permissions and container safeguards intact. |
| 4 | Helping hand's extra drops and crafting help can be hard to notice. | Add an opt-in refill visible during normal building. No items appear from nowhere. |
| 5 | Big job makes the whole party useful. | Keep the pointed target, existing limits, permission checks and Ctrl+Y. Automatic large-scale breaking would put player builds at risk. |

Refill is off by default and remembered per player. At or below one quarter of a stack, an available, willing helper can move matching plain block items from the 27 backpack slots to the main hand. It leaves empty slots, the offhand, other hotbar slots, modified stacks, open containers, active use and Creative mode alone. It cannot refill the last block after the slot has emptied. It creates no XP.

## Healing · Keep the player and their friends alive

| Tier | Skill review | 1.8.0 decision |
| --- | --- | --- |
| 1 | Dewdrop provides steady healing without draining sparkle. | Keep its existing progression from 8% every 45 seconds to 12% every 30 seconds. Correct the obsolete guide numbers. |
| 2 | Balm and Ward handle different risks. A flat Ward wait left later training less noticeable. | Keep Balm's fire and poison response. Ward remains Resistance I for 15 seconds. Its normal wait becomes 90, 81, 72 and 63 seconds at tiers 2–5. |
| 3 | Heartsong and Rooted protect a party and prevent a dangerous knockback. | Heartsong now responds to a single pet of yours below 60%, 67.5% or 75% health at tiers 3–5. Its existing range grows from 8 to 12 to 16. Other allies keep their threshold. Rooted still protects at an edge. |
| 4 | Bloom, Petal hearts and Blast guard cover recovery, sudden damage and explosions. | Keep the separate switches, gradual recovery and emergency defenses. Stronger Ward levels would overlap here. |
| 5 | Rekindle is the big rescue. | Keep resurrection and the brief ethereal window. Deliberate actions still end the protection. Training also brings the fastest Ward and widest Heartsong. |

## Hazards · Teach her to look ahead

| Tier | Skill review | 1.8.0 decision |
| --- | --- | --- |
| 1 | Hazard warnings, Lights and Dark spots help a player read the terrain. | Keep the early warning and temporary lighting. No automatic flight or terrain changes. |
| 2 | Lava, Featherfall and Air are the first targeted saves. | Keep lava detection, the normal falling threshold and air refill. Short hops should still feel like Minecraft. |
| 3 | Watchful and Morsel address explosives, low health and hunger. | Add an earlier Featherfall check when descending above five clear, dry blocks. The existing spell cost and cooldown still apply. Ordinary steps, climbing and elytra flight do not activate the new check. |
| 4 | Forethought already prepares protection at a cliff, by lava and underwater. | Keep that anticipation. The new tier 3 check catches descents when no edge preparation happened. |
| 5 | Safe haven is the final rescue from lava, drowning or the void. | Keep its last safe ground and cooldown. It remains separate from Rekindle and voluntary travel. |

## Combat · From warnings to a fighting party

| Tier | Skill review | 1.8.0 decision |
| --- | --- | --- |
| 1 | Pester and Arch enemy give the fairy an opinion about a fight. | Keep warnings, nonlethal pokes and her personal enemy. |
| 2 | Mark, Meddle and Lure create room to react. | Keep outlines, pushes and pulling a chaser away. These help before she gains real offensive spells. |
| 3 | Sting and Thistledown make her a fighter. | Keep direct attacks, lift and drop, and existing division of targets across fairies. |
| 4 | Hex, Rally and Fizzle give her an answer to armor, fear and hissing creepers. | Preserve the separate controls and timing. Keep room for the player to fight too. |
| 5 | Swarm is spectacular but can be hard to see on demand. Wild Magic provides variety between calls. | Add a deliberate call during a fight. Keep automatic low-health, crowd and boss triggers, real fighters, daze, survivors and Wild Magic. |

An active, trained fairy needs Swarm enabled and a nearby enemy that passes the ordinary combat target filter. A peaceful call costs nothing. A newly added party member cannot bypass a timer on another member. The server can disable deliberate calls with `combat.manualSwarm = false`.

The normal twelve attackers can each carry sixteen extra animated silhouettes at close range, up to 204 visible figures under ideal conditions. They share the real spirit's flight and tint. There are no extra hits, loot, AI ticks or separate position messages for the silhouettes. The extra sprites taper with distance, disappear close to the camera and turn off with minimal particles or the mod's reduced-effects preference. Actual frame rate depends on the client and the number of simultaneous swarms.

## Explorer · Reach the destination together

| Tier | Skill review | 1.8.0 decision |
| --- | --- | --- |
| 1 | Wayfinder gives personal places and lost pets value. | Keep saved marks, home and pet guidance, including the existing safety rules. |
| 2 | Biomes and Treasure hunter should make a first trip worthwhile. | Start at a 10,000-block biome search range. Add supplies even when local sampling is sparse. |
| 3 | Buildings and Fairy ring connect places with the people who share them. | 12,000-block biome range, four loaded chunks each way for spawners, and group travel to marks. |
| 4 | Sight and Treasure sense distinguish searching the landscape from looking through a wall. | 14,000-block biome range, six chunks for spawners and 32 blocks of Sight. Keep chest sensing and ring trips to biomes. |
| 5 | Fetch held and the ring to structures should feel worth the training. | 16,000-block biome range, eight chunks for spawners, 48 blocks of Sight and a Fetch gamble that takes any plain material. Keep the structure ring cooldown. |

### Search limits

Biome searches sample the world's climate in steps, sharing the per-tick budget among active searches. The outer step reaches the configured edge. This is a sampled square search, so a narrow biome can still fall between samples. Long or simultaneous searches can take time. It does not generate distant chunks to check biomes. Spawner and Sight scans use loaded chunks. Sight retains only the nearest results for its existing highlight limit. Vanilla structure location still uses its own search algorithm and configured limits. Expanding that synchronous call to a biome-sized area could stall the server. Landing at a distant destination can still load or generate terrain.

### Who comes through a ring

The group is fixed before anyone moves. A sneaking friend cannot pull in another player outside the caster's radius. Each participating owner gets a separate pet search. Sitting pets stay by default. A server can include them with `explorer.ringSeatedPets = true`. This affects **all** sitting pets in range, including those left to guard a house. Unloaded animals, passengers, occupied mounts, animals tied to a fence or an absent leash holder, and pets of nonparticipants stay behind. Get out of vehicles and gather the pack first. The message counts travelers and included pets. It cannot detect a missing dog outside the scan.

The ring checks distinct nearby landing spaces for the eligible group. If the available spaces are insufficient, the trip stops before the cast and cooldown. A flat clearing is preferable for a large pack. This is a preflight check. Other mods can still interfere with teleportation.

### What comes home

Treasure retains local loot, its ten-minute default duration, cost of three happiness and tier cooldown. It adds one bundle chosen from these pools. A denied item is skipped. If the entire pool is denied there is no bonus.

| Tier | One bonus |
| --- | --- |
| 2 | Four experience bottles, two gold ingots or two emeralds |
| 3 | Three ender pearls, three amethyst shards or six experience bottles |
| 4 | A golden apple, four emeralds or four blaze rods |
| 5 | A diamond, a golden apple or ten experience bottles |

Fetch uses the held sample as evidence that you already obtained the material. The trip generates the return without mining the world or touching other players' chests. A trip is a gamble with equal odds: she loses the sample, brings only it back, or returns with two, three or four in all. This is the same for every material, Allthemodium included. Existing trips retain the roll saved when they departed. Default time away is 15 played minutes and cooldown after return is 30 minutes.

Plain stackable ingots in `c:ingots`, plus explicit `allthemodium:allthemodium_ingot`, `allthemodium:vibranium_ingot` and `allthemodium:unobtainium_ingot` paths, work with ingot trips enabled. The explicit paths do not depend on local ore sampling. Other materials (raw materials, ores, gems, nuggets, dusts, plates, gears, rods, clumps, crystals and shards) are listed in `cubicdreams_fairy_companion:fetch_materials` and work in any dimension. Storage blocks are not included. Logs, plants, stone and mob drops use tags and local sources. The server can deny a material with the `cubicdreams_fairy_companion:never_found` item tag or allow an additional plain material with `cubicdreams_fairy_companion:fetch_materials`. Denials, Nether stars, dragon eggs, nonstackable items, damaged gear, modified stacks and containers with item data are excluded first. Other mods can define unusual items, so check modpack progression before enabling rare materials on an economy server.

### Server settings

Edit the existing sections in the world's `serverconfig/cubicdreams_fairy_companion-server.toml`.

| Key | Default | Meaning |
| --- | --- | --- |
| companion.trainingBonus | 5 | Extra percentage points of prank reduction per Companion step. Zero restores the old weighting. |
| combat.manualSwarm | true | Let the player call Swarm in battle. |
| explorer.extendedSearch | true | Extend stock biome and Sight lists and grow the spawner scan. Custom lists win. False restores the old ranges. |
| explorer.ringCompanions | true | Take a group. False sends only the caster and their active fairies. |
| explorer.ringPlayerRadius | 16 | Blocks from the caster, 1–64. |
| explorer.ringPetRadius | 32 | Blocks from each traveling owner, 1–96. |
| explorer.ringSeatedPets | false | Include pets ordered to sit. |
| trips.fetchIngots | true | Allow plain ingots, including the explicit ATM paths. |
| trips.treasureBonus | true | Add the supply bundle. |

To preserve the previous stock search lists exactly, set extendedSearch to false. An explicitly saved list identical to the old default is indistinguishable from an automatically generated one.
