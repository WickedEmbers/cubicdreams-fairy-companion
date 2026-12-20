# The first evening with Fairy Companion 2.0

Start with a copy of your save. Back up the world, player data, server settings and previous mod files together. Use Java 21, Minecraft 1.21.1 and NeoForge 21.1.266. Install only the 2.0.0 JAR for this mod, on the server and every client.

## Pick something fun

| When you feel like it | Try this | Look for |
| --- | --- | --- |
| A quiet minute | Bring out one fairy. Type /fairy thoughts and open her Journal. | Her own voice, a first letter, earlier diary entries. |
| A rainy afternoon | Press K, choose Play together and make up a story twice with different endings. | Both endings in Our tales, most recent first. A different fairy has her own collection. |
| Building | Enable Helping hand on a trained helper, keep blocks in your backpack, type /fairy refill. | A low stack tops up. The command also turns this off. |
| Around home | Leave a resident there. Have your wolf sit near the front door. Stay nearby through an ordinary night. | A silent lullaby, the wolf still sitting. On a full moon the party takes priority. |
| Exploring | Accept a portrait, compass or lost letter invitation if one appears. Reopen K partway through. | The current clue. A portrait needs the same animal for three observations. The letter consumes no flower. |
| A dangerous trip | Bring best friends or rivals with complementary skills. | A first duet in both diaries. Check the ability switches and stop key. Wait two minutes before another team move. |
| A battle | With a trained combat fairy and an enemy nearby, try Alt+Y. | The full Swarm entrance. Manual use shares the ten-minute emergency cooldown. |

No need to finish a list to keep a friendship. Choose Quiet for invitations and play on your own schedule. The 20-minute game timer affects relationship credit and favourite-game selection. Story endings save immediately.

## Before opening the server

1. Compare your roster, leader, abilities, names, pets, marks, homes, ongoing trips and inventories before and after a restart. Check long names, different GUI scales, keyboard binds, sound and a resource pack. The full journal is private. A copied physical diary can be shared.
2. Try two players in one base, one far away and two in different dimensions. Confirm different invitation times and no duplicate local calf when a friend declines. Check a disconnect during a story. Active games and invitations are session activities.
3. Try a safe ring destination. Guests sneak within 16 blocks of the caster. Keep loaded, following pets within 32 blocks of each owner. Check the arrival count. Sitting pets stay unless enabled. Leave tied pets, mounted passengers and occupied mounts out of the test. Verify your pack's ownership and claim mods.
4. Test your exact plain Allthemodium ingot in Fetch. Check the economy and excluded item tags. A trip borrows one sample and returns at most two ingots total for the Allthemodium namespace. Do not expect modified stacks to work.
5. Compare server tick time at your busiest base before and after the update, then repeat with several biome searches. Compare Swarm frame rates with full, reduced and minimal particles. Check for lag spikes on first login and after a dimension change.
6. If you roll back, restore the matching world backup and old mod files together. A JAR swap alone cannot restore overwritten data.

## Tuning

In the existing sections of the world server configuration, set any of these to false to disable that addition.

| Setting | Effect |
| --- | --- |
| adventures.duets | Cooperative skills. Existing friendship and solo skills remain. |
| personality.personalMemories | Additional pet, game and rescue tracking and personal responses. Existing diary entries remain. |
| house.play | Short household play scenes. |
| adventures.mysteries | The three new exploration invitations. |

The existing diary switch controls the reader and new tale archive flags. The milestone setting controls anniversary pages. For the earlier branch, travel and loot settings see SKILLS.md. For controls and invitations see ADVENTURES.md.

## Verification limits

The bundled server run uses Minecraft GameTests and simulated players. The client demonstration uses a disposable world and software rendering. Test fixtures deliberately populate the journal. A real server session with multiple people, the full modpack, optional JourneyMap integration, audio hardware and performance on your machines still need playtesting. Earlier complete tales without saved IDs cannot be reconstructed.
