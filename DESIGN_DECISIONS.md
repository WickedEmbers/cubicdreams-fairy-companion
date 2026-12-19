# CubicDreams - Fairy Companion design decisions

These decisions describe the intended player experience. Preserve them when extending the mod.

## 1.3.4

1. **A harvest is one operation.** Two different drops could both count the final empty slot as available. A farmer rolls the drops once per attempt, sets aside a seed and plans all slot changes before writing anything. If space or a seed is missing, leave the crop intact. Dropping overflow would expose it to despawning.
2. **Borrowing must preserve trust.** Returning a rare tool to the ground can destroy it in lava. Keep the original stack on the player attachment until a normal inventory slot is available, even in Creative. A persistent flag limits the explanation to once per loan. Retry after 600 game ticks. No repeated chat, no manual reclaim step.
3. **Housework belongs to the house.** Unloading the chunk should never erase work. The daily tally follows the day in that dimension. The longer report clears after a welcome. The scholar remembers the last note day. Removing and replacing a house starts fresh. No offline work or chunk tickets.
4. **Rest is part of the relationship.** At zero happiness a fairy hides. Once hidden she needs 10 to emerge. Visible residents below 25 may relax, chat and recover but cannot work, guard or provide healing. The house itself still prevents natural monster spawns. Recovery must remain independent of doing chores.
5. **XP belongs to the fairy.** A 12,000-tick allowance follows each profile. Store the expiry and hundredths of raw XP in the existing long map. Time and boss XP stay outside the allowance. The Overworld clock advances while the server ticks, even when a player is offline. An old profile starts fresh.

The five fixes have regression cases in PlayTest7Tests. Keep the dialogue in the language file and rebuild the guide from tools/guide/guide_en.txt.

## Planned for 1.4.0

6. Assign a single persistent residence to preserve individual identity, avoid simultaneous labour and support specialized settlements. The owner chooses the destination. Unloaded homes remain valid. A removed house frees its residents. This changes menu behaviour and deserves a feature release.
7. Reserve first-fairy creation for cheats, Creative or an explicit server override. Give everyone a separate recall command for stranded companions. Recovery must respect ownership, selections, hiding, trips and grave watch.
