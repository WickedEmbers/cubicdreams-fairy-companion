# A little time together · 1.7.0

## A game whenever you feel like it

Bring an active companion close. Between adventures press the Talk key, **;** (semicolon), then **Play together**. It works in Quiet and Busy, and during the pause between requests. If several fairies are nearby, **Next fairy** changes who leads. Her best friend or friendly rival gets the first chance to join. With a single fairy you can still play everything.

**Echo Bells** starts with two notes and grows to four. Watch the lit buttons and numbers or listen. When it says Your turn, repeat the pattern with the buttons or number keys 1, 2 and 3. The sequence gains one note each round. A wrong note gets you a friendly retry of the same tune. Hear it again restarts the current round.

**Make up a story** lets you choose a hero, decide what happens and pick a tender or silly ending. Ask for Our last story later and that fairy will tell it back to you. A new completed story replaces her previous one. Her diary may keep an earlier ending.

You can leave by pressing Escape. The world keeps moving. Damage, a threat, moving apart or three minutes without a page change can end the session. No materials are consumed and nothing is taken from your inventory. Your usual adventure clock keeps running. There is no catch-up list of games to finish.

## The 1.6.0 adventure system

## Your first invitation

A chime, a small marker and a line from your fairy are the whole interruption. Press **;** or right-click the marked fairy with an empty hand. If you see a visiting animal, right-click the little visitor to hear what it needs. You can also use **Adventures** on the fairy roster. Rebind Talk / Adventures in Controls if K is taken.

A fairy first says hello. **Hear her out** shows what she has in mind. Use the buttons or their number keys, left to right. Escape closes the card. Time keeps moving and damage closes it too. Walking away is fine. The offer normally fades after 30 seconds. **Ask me later** gives a fairy one more chance 10–20 minutes later if she is still around. Animals cannot wait that long.

Once you've said yes, the Talk key brings back your objective. Leaving an adventure takes a second confirmation. There's no affection penalty, with one exception: if her stolen treasure stays gone, because you gave up or time ran out, she loses 5 happiness. A snack or potion you already used stays used. Invitations, active scenes and pending reminders end on disconnect. Preferences and cooldowns carry over.

## What they might get up to

| Who | Ideas |
| --- | --- |
| Your companions | Copy the sparkle of a friend's favourite object, pick a special place, face a fear in small steps, bring a reminder of home, chase a shiny thing, revisit a memory, find a dream flower or sit together. |
| Little expeditions | Follow lights at night, uncover a cache, watch a sunset, investigate humming stone, admire a flower or find a messenger. Several of these use a trail and a short crouch at the destination. |
| At home | Improve comfort, hold a surprise picnic, show two fairies a workstation, race out and back, stock wheat or welcome a newcomer. Stay near the house. The race lasts one minute. |
| Visitors | Reunite a family, feed a hungry animal, help an injured one, remove fluff, shelter from rain or help a shy fairy make a friend. |
| Old favourites | The bottle, the stolen favourite, fetch and the three circle requests still use their original objectives. Tea parties and fireflies can appear without a conversation. |

For an injured visitor, use one healing potion, give one bite and stay nearby, or try an empty hand with a nearby Dewdrop healer who has four sparkle. For lost babies, walk slowly within 24 blocks. Listen for the parent and look for the little sparks. Wayfinder adds a direct trail. Show a renamed name tag of up to 32 characters during the visit to give the animal a nickname. You keep the tag. Visitors leave after the scene. A later visit can remember the name and species.

## Fairy teamwork

Your own active companions within 16 blocks of you and one another share sparkle. Each eligible neighbour adds two sparkle per minute. A best friend or friendly rival counts twice. The default cap is six extra sparkle per fairy per minute. A stopped, absent, hiding or very unhappy companion sits out. A solo fairy keeps her usual abilities.

When two fairies share a successful task, they can each record it in their diaries and gain five minutes of time together toward their existing friendship or rivalry. If both are free to fly, watch how their two little trails meet. A fairy can also mention an old adventure much later. Some finds are named keepsakes. Check a Cheeky fairy's treasure carefully.

## Setting the pace

Use the Talk key when idle or choose Preferences on the conversation card. **Normal** is the default. **Adventurous** increases personal invitation odds while respecting the pauses. **Busy** pauses invitations, including for a timed 15, 30 or 60 minutes. The timed option returns to the previous setting. **Quiet** also suppresses ambient events and routine chatter. Existing work and accepted tasks continue.

Server owners can tune the world's `serverconfig/cubicdreams_fairy_companion-server.toml`. Under `[adventures]` these are the main defaults. Times count server game ticks, so a stopped server pauses the clock. A first roll is an opportunity. A suitable fairy, location and successful roll are still needed.

| Setting | Default | Effect |
| --- | --- | --- |
| firstQuestMin / firstQuestMax | 10 / 40 min | Personal first opportunity, independently drawn for each player |
| firstEventMin / firstEventMax | 10 / 35 min | First ambient or wildlife opportunity |
| nearbyRadius | 256 blocks | Measured from the previous offer, including the boundary, within a dimension. Zero turns off nearby spacing. |
| nearbyGapMinutes / nearbyRepeatMinutes | 5 / 30 | Different and repeated story types near any player. All lost babies count as one type. |
| questMinutes / fairyMinutes | 60 / 90 | Pause between personal invitations and between asks by one fairy |
| repeatMinutes / speciesMinutes | 90 / 120 | Per player, for each story and species |
| personalMinutes / explorationMinutes / wildlifeMinutes | 30 / 60 / 15 | Time to help on new tasks, with shorter special cases such as the race |
| bondSparkle | 2 | Sparkle per contribution. Zero disables the bonus. |
| followUpPercent / visitorPercent | 15 / 10 | Chance of a later recollection or a returning visitor when eligible |

Existing settings still matter, including `quests.enabled`, `quests.chance`, `quests.gapMinutes` (20 by default), `events.enabled`, `events.minMinutes`, `events.maxMinutes` and `wild.circleRequests`. A decline uses the pause too. A quiet neighbourhood does not guarantee an invitation.

## Playtest on a copy

1. Upgrade a copy of a 1.5.0 world. Check fairy names, residences, the shared home radius, skills, diaries and the old Y shortcuts. Test the Talk key at your usual GUI scale.
2. Play near another person. Confirm only the recipient sees the private card. Both players may see the physical visitor. Try walking away, postponing and declining. Check that the next player does not immediately inherit the offer.
3. Try an accepted adventure, quit and rejoin, then check for stray visitors and retained preferences. Try going through a portal and returning. Look for a family reunion in uneven terrain and a rain shelter under a roof.
4. Compare a solo companion with two friends at less than full sparkle. Watch for the shared celebration, diary entries and later recollections. Check that the pace feels pleasant during ordinary building and mining.
5. Verify the chime volume and key conflicts in your actual modpack. Report any unreachable targets with the biome, terrain, objective and dimension. Paths use local terrain and an animal may need you to walk around obstacles.

6. In Quiet, try Echo Bells with the sound off. Replay a pattern, enter a wrong note and finish all three rounds. Switch leaders and check that you cannot repeat the pair credit immediately. Try a different story with each fairy and reopen both after reconnecting. Press Escape mid-story and check the previous ending is still there.
