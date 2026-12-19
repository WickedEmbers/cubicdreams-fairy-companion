# CubicDreams - Fairy Companion design decisions

These decisions describe the intended player experience. Preserve them when extending the mod.

## 1.3.4

1. **A harvest is one operation.** Two different drops could both count the final empty slot as available. A farmer rolls the drops once per attempt, sets aside a seed and plans all slot changes before writing anything. If space or a seed is missing, leave the crop intact. Dropping overflow would expose it to despawning.
2. **Borrowing must preserve trust.** Returning a rare tool to the ground can destroy it in lava. Keep the original stack on the player attachment until a normal inventory slot is available, even in Creative. A persistent flag limits the explanation to once per loan. Retry after 600 game ticks. No repeated chat, no manual reclaim step.
3. **Housework belongs to the house.** Unloading the chunk should never erase work. The daily tally follows the day in that dimension. The longer report clears after a welcome. The scholar remembers the last note day. Removing and replacing a house starts fresh. No offline work or chunk tickets.
4. **Rest is part of the relationship.** At zero happiness a fairy hides. Once hidden she needs 10 to emerge. Visible residents below 25 may relax, chat and recover but cannot work, guard or provide healing. The house itself still prevents natural monster spawns. Recovery must remain independent of doing chores.
5. **XP belongs to the fairy.** A 12,000-tick allowance follows each profile. Store the expiry and hundredths of raw XP in the existing long map. Time and boss XP stay outside the allowance. The Overworld clock advances while the server ticks, even when a player is offline. An old profile starts fresh.

The five fixes have regression cases in PlayTest7Tests. Keep the dialogue in the language file and rebuild the guide from tools/guide/guide_en.txt.

## 1.4.0

6. Assign a single persistent residence to preserve individual identity, avoid simultaneous labour and support specialized settlements. The owner chooses the destination. Unloaded homes remain valid. A removed house frees its residents. This changes menu behaviour and deserves a feature release.
7. Reserve first-fairy creation for cheats, Creative or an explicit server override. Give everyone a separate recall command for stranded companions. Recovery must respect ownership, selections, hiding, trips and grave watch.

### Why an assigned home

The owner wanted individual companions and specialized settlements. Mirroring every parked fairy at every house gave a single fairy multiple jobs simultaneously. Even distribution would move someone the player deliberately assigned. Restricting everyone to one house would remove an existing server option.

The player chooses by visiting the destination and clicking **Move here**. A stored address includes the dimension and block position. The owner and fairy UUIDs identify the assignment in the world data. This lets a house be removed while its owner is offline. The fairy's identity, memories and job remain on the player. A missing assignment cannot delete her profile.

Keep valid assignments first. On migration, place parked fairies first, then travellers, in roster order using the first house with space in placement order. A traveller keeps a place. A full destination declines a move without evicting anyone. Reducing capacity retains the earliest valid residents in roster order. Excess companions can still travel. A house must be loaded for labour and decoration bonuses. Preserve recovery while resting even when the home is unloaded.

### Why separate summon and recall

Granting the first companion is a cheat. Survival players should encounter the wishes and riddles. A recovery tool should never require cheats, create a profile, choose a replacement party or waive the cost of an expedition. Recall reconciles the existing selection, ends Stay and moves available entities to their owner. It leaves already active entities intact where possible, including their carried items. Repeated summon attempts direct the player to recall.

Creative and permission level 2 can create a first fairy. Existing server overrides remain respected to avoid silently changing a modpack's policy. Check old server files because the previous default allowed free creation. The command override and starter bottle setting are independent.

### Follow-up checks for maintainers

Use a backed-up test world with two houses and a second player. Check the current address tooltip, click Move here, log out and reload, then break the destination house. Confirm the fairy returns to a single home with her name, job and diary intact. Test with one house in another dimension. Try recall with a dismissed party and while one fairy is on a trip. Check Creative and non-operator Survival separately. Also verify the ten personality lines and inventory return with your modpack's equipment.
