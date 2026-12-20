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

## 1.5.0 — One area for each home

The aim is for each new resident to extend the area a community can tend and protect. The old work area was a square based on visible helpers. Every house blocked spawns in a fixed cylinder, even when empty. A shared circle gives players a reliable boundary. A crop four blocks east and four north is outside a four-block radius, then comes within reach at six.

**Who counts.** Use the saved 1.4.0 residence map, keyed by owner, fairy and dimension-qualified home. A second saved count in the house could become stale when moving a fairy away from an unloaded house. Each house recovers the count on its first tick, refreshes it once a second and updates it on a move. Offline owners need no player data lookup to restore assignments. Hiding, adventuring and travel preserve protection. Work still requires an eligible helper. An empty house provides no free protection.

**Progression and compatibility.** Two blocks per resident let a full default house reach the previous 32-block limit. Four blocks gives the first resident room to work. The cap takes precedence over the minimum. Reuse the server's existing positive noSpawnRadius as the cap to respect custom limits. Zero keeps its previous meaning of disabling spawn prevention alone. In that case chores retain a 32-block cap. Special guard, candle and flower distances keep their existing additions to the shared radius. Existing fixed ranges remain separate.

**Server cost.** Doubling a radius roughly quadruples the horizontal search area. The spawn check uses per-dimension cached counts. Searches skip unloaded chunks and irrelevant block palettes, then reject corners before collecting candidates. Test larger custom settings on a copy of a populated server. The automated timing check covers a simulated house and cannot predict a modpack's tick cost.

**Review on upgrade.** Verify the boundary at four and six blocks as a third resident moves in. Take a resident travelling and reload while another player keeps the area loaded. Check a cellar 16 blocks below and the level immediately beneath it. Review nearby fields and dropped items, especially along claim boundaries. Older worlds without assignments must first populate them when the owner returns.

## 1.6.0 — A little time together

1. **Reserve when the player sees the invitation.** Random times alone still let two people at the same base meet the same calf. `AdventureClock` stores independent first opportunities and recent offers in `FairyWorldData.Adventures`. The server records dimension, position, kind and overworld game tick before ticking the next player. Declining cannot hand the same story to the next person. At defaults the exclusion is local, so distant friends can still play independently. One trade-off is fewer stories per person at crowded bases.
2. **Only the player can start a favour.** A prompt is a chime, a marker and a short greeting. The server checks the current player, invitation ID, speaker and deadline. The old quest and circle routines run after consent. A preview animal exists so the player can approach it. Its family appears only after acceptance. Tea parties and fireflies remain ambient. Busy keeps those surprises, Quiet also suppresses them and routine chatter.
3. **Respect a no.** A timeout or refusal cannot cost affection. One optional reminder is enough. Original accepted quests retain their own completion rules and reminders. A successful reunion still earns the treat and cheer. No daily login, friendship decay or additional upkeep was added.
4. **The visit has an end.** Each encounter tracks its temporary entities by UUID and tag. Cleanup uses the original dimension and loaded entities. An orphan loaded from disk is discarded. A returning visitor uses a remembered species and nickname. No animal is kept ticking offscreen or promoted to livestock. This intentionally changes the old lost-family event, which left extra animals in a shared base.
5. **Reward being together.** Existing friendships and friendly rivalries count equally toward a small, capped sparkle bonus. Two fairies involved in a story get a little time toward their relationship even if the player does not keep them flying together for hours. The benefit stops at three contributions per recipient to avoid making a full party mandatory. Solo abilities and the 1.5.0 home radius are unchanged.
6. **A memory can be small.** A named keepsake, a diary entry or a line much later can make a moment feel personal. The first version uses short objectives and a single pending recollection per fairy. Some exploration stories share a trail and a short crouch. The next playtest should check whether those feel distinct, how often friends in a busy settlement see invitations and whether the sparkle rate feels useful.
7. **Save the durable pieces.** Timers, preferences, place memories, diary entries and partner progress persist. Active scenes and reminders are session state. After disconnect or a restart the game does not attempt to resume a scene against missing entities. Old worlds create the schedule on first use. See ADVENTURES.md for remaining playtest work.

## 1.7.0 — Play together

1. **Let the player ask first.** An adventure schedule can fix repetition but cannot give someone a way to seek company at the end of a long mining trip. Play belongs on the idle Adventures card, even in Quiet. A game neither draws from the request schedule nor changes its deadlines. No invitation can begin during a game. We keep a single active screen, so an unresolved adventure still takes priority.
2. **Make retries part of the game.** A short sequence grows by one note per round. The player can read numbers, see the corresponding buttons light up or listen to the pitches. Mistakes keep the same sequence. The client controls presentation and the server owns the sequence, current page, response and session. Every page gets a fresh ID. A game is casual and carries no item or XP prize.
3. **Keep a specific memory.** A fairy remembers one finished story as a compact choice code in her profile. She can retell it in the client's language. The code is checked before looking up a line. An abandoned story never overwrites a finished one. Different fairies can remember different stories.
4. **Friends get a turn.** A nearby best friend or rival has first choice of the second seat. A completed duet or story counts for five minutes together and can trigger the shared heart flight. Both fairies have a twenty-minute credit timer. Changing the leader cannot circumvent it. Diary entries for each game have their own twenty-minute pacing. A solo player sees the same endings and songs.
5. **A local game should stay local.** The house race now rolls its turn near the house. Only that race can count its turn beyond the ordinary sixteen-block task limit. The resident and house still need to be there. This is independent of the home protection radius.

## 1.8.0 — Wings at work

1. **Count pets per owner.** The old ring gathered nearby players but checked animal ownership against the caster alone. Increasing a single radius could never bring a friend's dog. The new party is collected once, with separate ranges for players and pets. It reserves a landing space for each party member before paying the cooldown. We preserve the common use of sitting as a stay command. See SKILLS.md for exceptions and the server option.
2. **A rare sample is a sign of progress.** Local random sampling excluded the Allthemodium namespace and the natural-material tags missed ingots. Accepted trips then had a separate one-in-five loss roll. Plain ingots now have an explicit eligibility path and each new trip guarantees an extra material. A sample, the original time away, a return cooldown and the deny tag remain. An economy server should review this source of materials.
3. **Keep treasure interesting without an empty trip.** Preserve local sampling and supplement it with a small tier-specific bundle. No boss items or guaranteed ATM metals. Each tier has a different use. Watch the value of blaze rods and diamonds in early progression.
4. **Use different budgets for different searches.** Sample biomes over multiple ticks and share the sampling budget across searches. For Sight retain the nearest matches in a bounded queue. Spawners use existing loaded block entities. The vanilla structure API can run synchronously, so its configured range stays separate.
5. **A deliberate rescue spends the emergency option.** Both versions of Swarm use one cast implementation and the same party timers. A synced flag tells the renderer when to draw extra wing sprites in the existing sprite batch. Changing the visual scale adds no attack rolls. The client can reduce or suppress the effect.
6. **Build on the early skills.** Companion gets extra prank reduction and a reversible building option. Ward keeps its original strength but recovers sooner. Heartsong notices injured pets earlier. Featherfall checks for clear space during descent. Existing Forethought, Safe haven and Rekindle retain distinct jobs. SKILLS.md records the review of all 25 tiers.

## 1.9.0 — Fairy Bonds

Use the existing mutual relationship IDs. Never spend a solo spell charge or start its cooldown. Shared personal timers prevent swapping leaders to repeat a rescue. Reject stopped, distant, hidden, unhappy and absent partners. The two fairies must both be within 16 blocks of you and one another. Guard the owner during a poke because the supporting fairy has no ordinary health bar to shield. Give rivals a different rhythm without making rivalry mandatory. A picnic leaves the helper at home with the player so an expedition never takes a second companion without permission. Record only each first move to protect ordinary diary pages.

The candle test once measured full skylight under a newly placed roof. Let the light engine finish within the original timeout before the unchanged assertions. No candle rules changed.

## 1.10.0 — Living Personalities

Pick from personal memories within the existing chatter window so there is no extra interruption. A player can explicitly ask for a line, even in a quiet moment. The first pet is keyed by UUID. The saved name is bounded plain text and can refresh after another heal. Count games on their existing twenty-minute timers. There is no maintenance, affection loss or daily goal. Persist only a small set of fields on the corresponding fairy. Keep exhaustion consistent with the existing Rekindle rule.

## 1.11.0 — A Living Fairy Home

Use one or two resident actors, their usual flight controller and a handful of particles. Offset start times between houses and keep clear of chore and busywork seconds. No persistent actors, decoration edits, additional chat, loot or damage. A short flight can be interrupted if somebody leaves or an obstacle blocks a destination. Pick a friend or rival when available. Let a solo resident take part too.

## 1.12.0 — Adventures and Discovery

Use a fictional post office so this works in an existing world without generating structures or touching claims. Keep the flower, leave the animal alone and save the outcome in the existing diary. The portrait checks sight, distance, crouching and the same animal across observations. Store the original position for a return trail and replace the player's first trail when the letter is read. Multiplayer spacing uses the existing reservation at invitation time. No new timer or automatic pop-up.

## 1.13.0 — The Fairy Journal

The owner requests the view. The server selects the profile from that player's roster. Send only bounded display strings and portrait information. Lay out pages using the actual client font. A chapter remembers the owner's last story first and lists each other ending once, reconstructed from stable choices. Old saves need no conversion. Leave the original physical diary for gifts and shared books. Disabling the diary suppresses the reader and new archive flags. Text in the snapshot uses the server language, as the original diary does.

## 2.0.0 — The Companion Experience

The major version marks the completion of this companion roadmap. The new journal chapter changes the network format. It has no world conversion step. Derive four milestone letters from the existing earned milestone, plus a first letter shaped by the fairy's trait and shared experiences. Thus a long-time player keeps earlier milestones and a solo player receives letters too. The first page can change as her life changes. Her earned letters stay available. No real-time login or daily check.

The previous block presence check stopped testing new states after a hit, but still visited later positions and sections. Give the underlying loop a real early exit. Full scans still invoke every visitor in the original order. A deterministic fixture compares 1,176 matches against the single successful visit. This establishes work avoided, not a measured frame rate. Preserve player-specific particle preferences when sending the new effects.

## 2.0.1 — Safe Returns

### One owner for each item

The trip profile already owns the full reward. In 2.0.0 a single display copy also occupied the cargo slot. Normal cleanup could drop the copy, and taking a reward could erase real cargo. The renderer now reads a separate display stack when there is no cargo. Giving the reward clears the saved claim before calling inventory and drop handlers. The cargo follows its original delivery and cancellation paths. A protocol bump prevents mismatched clients from reading the new synchronized entity field. No profile fields changed. Automatic historical corrections could destroy legitimate items, so review any known past losses against backups.

### Leave a crop standing when planting is uncertain

A crop can yield produce without yielding its planting item. Treat a failed roll as a skipped chore. Never borrow extra seeds or generate free harvests on failure. A location and dimension key avoids repeated attempts at the nearest unsupported plant for 600 ticks. Job XP follows a successful edit. Home farmers reserve all storage slots, attempt replacement and only then commit their slot plan. Both paths skip block entities and the never_touch tag. Specialized plants with their own inventory or a different pick-block item need explicit integration. The bush still gives berries and keeps growing.

Permanent lighting matters. The vanilla crop survival check uses the actual light at that moment, which can include temporary light. A later block update in darkness can still uproot a valid planting. Avoid permanent light placement and automatic changes to the owner's farm.

### Travel and settings

The caster and companions share a landing check. The unsafe_ring tag lets packs describe hazards with no collision shape. Extend it with a data pack at data/cubicdreams_fairy_companion/tags/block/unsafe_ring.json using replace set to false. Check height, borders, the passenger's body and occupied passenger positions before paying for a trip. A first client run landed beside a Wither Rose. The player was initially healthy, but later saved with Wither and a position overlapping the edge of the plant. A centre-block check missed that contact. The final search checks neighbouring blocks at foot and head height, clears motion and caches terrain checks locally while planning each group. Solid magma walls do not belong in the proximity tag. They prevent contact and remain forbidden as a floor. Treating them as a proximity hazard caused the Ring to search outside an enclosed destination with insufficient room. This buffer reduces risk at arrival. It cannot protect against walking or being pushed into danger later. Stop pauses direct orders as well as a pending biome Ring. The existing group size, pet rules, cooldown and all-or-nothing refusal remain in place.

Biome sampling now starts within the dimension and saves its position inside the current vertical column. This keeps a small shared budget from expanding into several samples per player. The search range and nearest-ring order are unchanged. Haven checks the healing setting after the separate lava rescue path, keeping independent protection available.

### Regression coverage

The test classes ending in 200Tests reproduce failures from the 2.0.0 audit. StabilityTests and HarvestCommitTests cover additional boundaries. These use the development GameTest source set. The normal release excludes these classes. The older sparkle test now accounts for moonlight and the candle test allows more time for sky lighting to propagate.
