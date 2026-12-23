# CubicDreams - Fairy Companion: changelog

Every version, newest first.

### 2.1.3 (2026-12-23) — A Quieter Key

- **Talk / Adventures** is now on **;** (semicolon) instead of K. Some modpacks open their skill trees with K, and then a fairy's invitation didn't show. If you already changed or saved this key, your choice stays: look under Options, Controls, Key Binds.
- The guide book, the journal and the documentation name the new key.
- Nothing else changed in how the fairies play. Worlds and settings from 2.1.2 carry over.

### 2.1.2 (2026-12-23) — One Name

- **CubicDreams - Fairy Companion** by **WickedEmbers** is part of CubicDreams, a collection of Minecraft mods. Every version, back to 0.1.0, carries the same name, mod ID (`cubicdreams_fairy_companion`) and package.
- The mod is now open source under LGPL-3.0-or-later.
- The documentation and code comments no longer refer to planning notes that aren't part of this project.
- Nothing changed in how the fairies play. Worlds and settings from 2.0.3 carry over.
- 2.1.0 and 2.1.1 were never published.

### 2.0.3 (2026-12-22) — Fetch and Feelings

- Fetch is a gamble again, with equal odds: she loses your item, brings only it back, or returns with two, three or four in all.
- Fetch takes any plain material, from any dimension: ingots, raw materials, ores, gems, nuggets, dusts, plates, gears, rods, clumps, crystals and shards. Allthemodium, Vibranium and Unobtainium ingots are included, with the same odds. Storage blocks, Nether stars, dragon eggs, tools and changed items stay out. Packs can adjust the item tags `cubicdreams_fairy_companion:fetch_materials` and `cubicdreams_fairy_companion:never_found`.
- When you give up on her stolen thing or time runs out, she is a little sad again and loses 5 happiness. Logging out or changing worlds costs nothing.

### 2.0.2 (2026-12-22) — Hold On Tight

- The monster that steals your fairy's favourite thing keeps showing it. Mods that hand weapons to new monsters used to take it out of its hand. In one large pack this was the winter event of Born in Chaos (21 December to 10 January), and it changed 36 of 60 thieves in a test. The item itself was never lost.
- She no longer invites you to fetch something when there is nothing nearby that she could ask for. Before, saying yes did nothing and still used up the waiting time.
- A fairy house with a full pantry checks at most 16 ripe plants per chore, starting at a random one. Before, it could work out the harvest of every ripe plant in range, each time, and keep none of it.
- This JAR includes the JourneyMap waypoints again: marked places, fairy houses, known fairy circles, graves and finds. JourneyMap is still optional. The 1.3.4 to 2.0.1 JARs were built without them.
- Works together with 2.0.1 on the other side (protocol 24), but install the same version everywhere anyway. No save migration. The first time you load a 1.8.0 or older save, a fairy who was showing a pending reward may give you one extra piece of it, once.
- For developers: the self-test inside a modpack now finds every test class by itself. Before, 15 of 29 classes were missing from its list.

### 2.0.1 (2026-12-20) — Safe Returns

- Fetch and treasure previews stay separate from items the fairy is actually carrying. Stop, dismissal, combat and cancelling loose-item Fetch no longer produce extra loot. Claim a reward during Tidy and the original cargo stays with the fairy.
- A traveling companion leaves a mature crop standing if its harvest provides no matching seed or the replacement cannot survive. She tries other plants and can return after 30 seconds. No seeds are taken from your inventory. Home farmers check storage space and successful replacement before depositing produce.
- Fairy Ring leaves a one-block margin beside Wither Roses, fire, lava and tagged hazards. It clears travel momentum and checks passenger spots for bystanders. After Stop, give your fairy ten seconds before casting again. A refused trip spends no cooldown. Packs can extend the block tag `cubicdreams_fairy_companion:unsafe_ring`.
- Haven respects the server's `spells.heal` switch for owners and pets. The separate Rekindle and fire protection rules are unchanged.
- Biome searches work above and below the world's build limits and can pause halfway through a vertical column to respect the sample budget.
- Install matching 2.0.1 builds on the server and every client for protocol 24. Back up the world, configuration and player files first. No save migration is required. Existing pending rewards are preserved. Older duplicate or lost items cannot be identified or corrected automatically.

### 2.0.0 (2026-12-20) — The Companion Experience

- Open Journal on your fairy's tab. Chapter four holds a personal letter shaped by her trait and your memories. When she reaches 7, 30, 100 and 365 Minecraft days, she keeps another letter for you. No inbox, deadlines or extra requests.
- Use 1–4 to switch chapters. Turn pages with the mouse wheel, buttons or arrow keys. The original Copy action still makes a physical diary.
- Presence checks for blocks now finish at the first match. Home scenes, team magic and mystery clues honour the reduced-particle setting.
- Read PLAYTEST.md for the upgrade checklist and server controls. Back up the whole save. Install matching 2.0.0 builds on both sides for protocol 23. Existing profile and skill data carry forward.

### 1.13.0 (2026-12-20) — The Fairy Journal

- Choose Journal on the Fairy tab, or use **/fairy journal**. It opens the selected fairy's private Friendship, Our tales and Diary chapters. Press 1–3 or click the tabs, then turn pages with the arrow keys or buttons.
- Our tales keeps up to twelve different endings per fairy. A previous save brings its most recent full story. Earlier endings without saved story IDs cannot be recovered.
- The Copy button beside Journal still uses a book and quill. Reading costs nothing. Matching clients and server required for protocol 22.

### 1.12.0 (2026-12-20) — Adventures and Discovery

- The post of Thimblewick has a letter for you. A flower or an empty hand decides the ending. Follow the golden thread back to your starting place.
- A curious compass asks you to read the sky and choose your horizon. A portrait asks you to look closely at one animal for three seconds. Eight possible endings across three adventures.
- Press K to check the current clue. Existing timing, nearby duplicate protection and voluntary acceptance apply. Set `adventures.mysteries` to false to remove these from the pool.

### 1.11.0 (2026-12-20) — A Living Fairy Home

- Look for seven seconds of play each minute around a home with available residents while its owner is within 32 blocks. A lone fairy can chase a firefly. Two can play tag or hold a mock duel. Watch for a swirl of petals.
- A sitting pet within three blocks can have a silent lullaby. Fairies recognise a favourite patient from Heartsong. No pet is moved, awakened or made to follow.
- Welcomes and full-moon parties take priority. Turn off `house.play` or `house.moments` to skip the new scenes.

### 1.10.0 (2026-12-20) — Living Personalities

- Ask **/fairy thoughts** for a private response from nearby talkative companions. Each has a line shaped by her personality and can recall meaningful events during ordinary chatter.
- The first game she leads three credited times becomes her favourite. A successful Heartsong can give her a favourite named pet. She remembers Rekindle and a team rescue in lava.
- Firsts go in her diary. Disable the new memories with `personality.personalMemories`. Fairies recovering from Rekindle also rest from team spells.

### 1.9.0 (2026-12-20) — Fairy Bonds

- Nearby best friends and friendly rivals can combine enabled abilities. Each fairy rests two minutes between team moves. Stop still works. The first use of each move earns a diary entry.
- Lava and Ward give six seconds of fire resistance in lava. Dewdrop and Heartsong give regeneration at 35% health or below and heal injured pets within six blocks by one heart.
- A successful Pester poke can trigger Ward for four seconds of resistance when you are hurt. Otherwise Meddle can slow the target. Friendly rivals slow harder for half as long.
- A Tidy partner packs three golden carrots on a treasure hunt and stays with you. The usual treasure bonus and item exclusions apply. Disable team moves under `adventures.duets`.

### 1.8.0 (2026-12-19) — Wings at work

- The Fairy ring now finds sneaking players within 16 blocks and eligible pets within 32 of **each traveling owner**. Seating is checked before casting. A server option includes sitting pets. Long biome trips recheck the original fairy and cooldown before departure.
- Fetch held borrows one plain material and returns two to four in total. Ingot support includes Allthemodium, Vibranium and Unobtainium. The Allthemodium namespace is capped at two total. Trips already in progress retain their saved results. Treasure hunter adds a tier-based supply bundle.
- Default biome searches now reach 10,000 to 16,000 blocks. Sight grows to 32 and 48 blocks. Spawner searches expand in loaded chunks. Custom ranges remain available.
- Call Swarm with Alt+Y or /fairy swarm during a fight. It shares the automatic rescue cooldown. Client-only winged figures give the twelve fighters a much bigger entrance.
- Companion training calms pranks faster. Use /fairy refill to opt into building help. Ward recovers faster, Heartsong responds sooner to your injured pet and Featherfall checks deep drops earlier.
- Bottle and stolen-item requests now check whether the target actually spawned before starting.
- Review SKILLS.md for all five branches, configuration and balance. Back up before updating clients and server to network protocol 21. Existing skills carry over.

### 1.7.0 (2026-12-19) — Play together

- Between adventures, press K and choose Play together. Bring at least one nearby, active companion. Quiet and Busy still let you start games. There are no automatic game requests.
- **Echo Bells** starts with two notes and grows to four. Watch the numbers, listen or do both. Replay the pattern as often as you want. Mistakes keep the tune and cost nothing.
- **Make up a story** offers three heroes, six paths and twelve endings. Each fairy remembers your latest story together. Switch fairy to hear someone else's. Your favourite potato can now have a career in politics.
- A nearby friend or rival can join in. Shared play can count toward friendship once per twenty minutes. No item cost or loot. Rest, danger and distance can end play.
- Fixed a home race that could send the player outside the area where the turn counted. The course now starts from the house's location.
- Update both sides for network protocol 20. Old worlds need no manual edits. Back up your world before upgrading.

### 1.6.0 (2026-12-19) — A little time together

- Fairy and wild circle requests start when you say yes. Open a conversation with K or an empty-hand right-click. Decline, let it fade or ask for one reminder. The stolen-item quest no longer costs happiness on timeout.
- Each player has a separate clock. Within 256 blocks in one dimension, invitations are spaced by at least five minutes and the same kind waits thirty. Switching the lost animal from a calf to a lamb still counts as the same story.
- Eight personal stories, six outings and six home activities join the original quests. Six wildlife encounters include the revised lost baby. Visiting animals leave after the encounter. Existing livestock is untouched.
- Nearby companions help replenish sparkle. Shared adventures can build friendships and leave diary entries. Watch for the occasional callback or suspiciously shiny potato.
- Choose Normal, Adventurous, Busy or Quiet from Adventures. The server adds an `[adventures]` section. The in-game guide covers the controls and choices.
- Back up the world. Update both clients and server together for protocol 19. Existing profiles and house assignments remain. Adventure cooldowns persist, active scenes end when you disconnect.

### 1.5.0 (2026-12-19) — A growing Fairy Home

- Chores and monster spawn prevention share a circular boundary. The default radius is two blocks per assigned fairy, at least four for occupied houses and at most 32. Protection extends 16 blocks up and down.
- Assigned fairies still count during travel and logout. Only available fairies work. Moving a resident updates both loaded homes.
- **Upgrade warning** — Empty homes lose protection. Light the outer parts of smaller settlements and check which farms and dropped items larger settlements can reach. Back up the world and update both sides.
- Configure `house.minRadius` and `house.radiusPerFairy`. The existing `house.noSpawnRadius` now caps the shared area. Zero still disables only spawn prevention, leaving the chore cap at 32.
- Updated the in-game guide. The existing residence save format and network protocol 18 are unchanged.

### 1.4.0 (2026-12-19) — A home of her own

- Each companion can have one residence. Open the destination house and select **Move here**. Assigned places survive trips and restarts. Existing worlds assign available places automatically. The default is still one house per player.
- Use `/fairy recall` to recover your selected party. It cannot create companions, cancel a trip, end grave watch or bring a fairy out of hiding.
- `/fairy summon` creates a first fairy only. Default access is Creative or cheats (permission 2). Servers upgrading from an older version should set `general.allowSummonCommand` to `false` if it was previously saved as `true`.
- Protocol 18 requires both sides to upgrade. Back up your world before updating. Includes all 1.3.4 fixes.
- Four new GameTests cover the command split, unavailable fairies, house moves and capacity.


### 1.3.4 (2026-12-19) — Household and companion fixes

- A farmer reserves a seed and checks the entire harvest together. A full pantry leaves the crop untouched.
- A fairy with borrowed gear waits for a free slot, explains once in her own voice and retries every 30 seconds.
- The house saves daily chores, welcome reports and the last scholar note day. Moving the block starts fresh.
- Hiding fairies stay in the bottle until happiness reaches 10. Resting residents resume work at 25.
  Five new resting lines and five loan reminders reflect the fairy's personality.
- Each fairy keeps her ten-minute activity XP allowance across sessions. The first award on an older profile starts a new window.
- Added five GameTests. Old saves need no manual conversion. Back up before upgrading.


### 1.3.3 (2026-12-18): no monsters spawn near the fairy house; lamp-lit candles count as bright

- **New: a no-spawn zone around the fairy house** (a small mega torch). Monsters don't spawn by themselves (natural spawns, spawns at chunk generation, patrols) within 32 blocks of any loaded fairy house, 16 blocks up or down, so cellars and the caves just under the base are covered. New setting `house.noSpawnRadius` (0 to 128, 0 = off). Not stopped: spawners, raids, summoned monsters, and monsters walking in from outside (the home guard still pushes those away). It works like the heart stone's sanctuary. 32 is half a Torchmaster mega torch; the coverage is a cylinder, not a cube.
- **Candles: lamp-lit spots count as bright.** A candle with a bright light that isn't a candle (light 10 or more: torch, lantern, lamp, glowstone, a modded light, a heart stone) within 4 blocks is put out at any time, day or night, and dusk no longer lights it. The invisible light blocks that fairies carry with them don't count. Daylight under open sky still counts as bright by day, and dark spots keep their candles lit.
- Tests: 343 (1 new for the zone; the candle test also checks a candle by glowstone; the dusk test allows a neighbouring test's candle).

### 1.3.2 (2026-12-17): fewer quest reminders, rarer music, candles by the light

- **Quest reminders: twice at most**. A quest reminds you in chat at about a third and at two thirds of its time, then only the final message when time runs out (that message was already there: "too late", "it got away", "never mind"). Before, she reminded you every 2 minutes: 4 times for the bottle and nemesis (10 minutes), 7 for the fetch quest (15). The sparkle trail stays the whole time. The bottle's "it's right here" hint, when you are within 6 blocks, is unchanged. A failed nemesis quest still costs her 5 happiness, as before.
- **Music: rarely**. The musician plays one song, puts the record back, then waits 30 minutes (new setting `house.musicMinutes`, 1 to 1440). Before, she played it again on her next chore round after it ended, so nearly nonstop.
- **Candles follow the light**. In daytime, a candle open to the sky (full sky light) is put out; anywhere darker, and at night, candles are lit and kept lit. The decorator follows this rule at any time; the dusk moment lights every candle as before; a new dawn moment (in-game morning, up to 8 candles) puts out the ones in the sun. Known limit: a candle you put out in a dark spot is relit, because the fairies can't tell "on purpose" from "burnt out".
- Not changed: the full-moon ring dance (to be play-tested first; if it's too much, the fix would be chimes only for the first minute), the house menu opening on any right-click, the baby animal not following beyond 24 blocks.
- Guide: the musician and home-moments pages mention the pause and the candle rule. Tests: 342 (2 new: at most two reminders at a third and two thirds; candles by the light. 2 adjusted: the decorator's candle now sits under a roof; the musician now waits before the second song).

### 1.3.1 (2026-12-17): a pause between quests and events, a happy glow, and fixes from the ATM10 stress test

- **New: a shared pause between adventures**. After a quest or an event ends, in any way, no new quest or event starts for 20 minutes (setting `quests.gapMinutes`, 0 to 1440; 0 turns it off). Before, quests and events had separate timers, so one could follow the other at once. A quest also no longer starts while an event is running (an event already waited for a quest).
- **New: a happy glow after a quest**. The fairy whose quest you finish gets +2 happiness every minute for 5 minutes (+10 in all, up to 100), on top of the quest's own reward, whether she stays out or goes home. A quest that runs out gives no glow.
- **Fixed: leaving for another dimension mid-quest or mid-event** (found by the new stress tests). The quest or event now ends quietly and its things are cleaned up in the world they were in. Before, the thief or bottle could be looked up in the wrong world and left behind, and an event's animals stayed tagged.
- **Fixed: the cook could use up the Fairy Pie berries** (found only with ATM10's recipes): a mod's smoking recipe for sweet berries came first. She now bakes the pie before cooking anything else.
- **Fixed: a dread warning could be hidden** by her nemesis's warning in the same second; the nemesis now waits a second.
- **Fixed: wild fairies could finish off a monster** when another mod makes magic damage stronger. They still never take it below a quarter of its health.
- **Testing:** a self-test jar (`selftestJar` Gradle task; not for players) runs all game tests inside a real ATM10 8.6 server (`-Dcubicdreams_fairy_companion.selftest=true`, flat throwaway world). All 340 tests pass in dev, on plain ATM10 8.6, and on ATM10 8.6 plus 29 extra mods. 7 new stress tests (many players and houses, logging out or changing dimension mid-quest, junk sent to the house menu) and 4 new tests for the pause and the glow. Three tests were made independent of the pack (an Oritech advancement under "minecraft", a test spot below the "mountains" height, a nemesis kind that other tests don't spawn).
- The guide's quest page mentions the glow and the pause: 126 pages. No network change (protocol 17), so 1.3.0 and 1.3.1 can play together, but the server decides, so update the server.
- Left for later: wild fairies moving into the house.

### 1.3.0 (2026-12-17): the fairy house menu, favourite jobs, three new jobs, Fairy Tea and Pie, home moments, a third quest, random events

- **New: the fairy house menu**. Right-click your own fairy house: every fairy you have, where she is (at home, resting, with you, on a trip), her job with a star on her favourite, her happiness, and what the fairies at home did today. Click a job to give her the next one (sneak-click for the one before); "Take out" brings her out, "Send home" parks her. The server checks every click: only your own house, only from within 8 blocks. Someone else's house just tells you whose it is. The old sneak + right-click on a fairy still works.
- **New: favourite jobs**. Each fairy's favourite job comes from her trait (diligent farmer, shy tidier, bold guard, dreamy gardener, cheeky decorator). Doing it, she gets one more go each round, so she's better at it. You can still give her any job. Before, the trait only set her first job.
- **New jobs:**
  - **Brewer:** at a brewing stand or cauldron near the house, makes Fairy Tea from a small flower, sweet or glow berries and a glass bottle in the pantry.
  - **Musician:** puts a music disc from the pantry into an empty jukebox near the house, and puts it back in the pantry when the song ends (if you took it out, she lets it be).
  - **Scholar:** at a lectern or bookshelf near the house, leaves one note a day in the pantry: "A Fairy's Note" with a different kind of land she "heard" about 200 to 600 blocks away (read from the world generator's biome map, which loads no chunks), or one of ten fairy facts.
  - Brewer, musician and scholar are only ever chosen by you. The cook now bakes Fairy Pie first when the pantry has the ingredients (still leaving 8 wheat).
- **New items:** **Fairy Tea** (drink: 5 s of Regeneration, the fairies out within 8 blocks get +5 happiness, the glass bottle comes back; stacks to 16) and **Fairy Pie** (food 8, saturation 0.6; shapeless recipe: sweet berries, sugar, an egg and wheat). Fairy Pie counts as a sweet, so your fairy takes it as a treat and wild fairies may wish for it. It is not a Fairy Treat ingredient.
- **New: home moments** (setting `house.moments`). At dusk the fairies at home light up to 8 unlit candles near the house, and one leaves a flower on your bed if it's within 12 blocks of the chores' reach (yesterday's flower makes way). On full-moon nights they dance in a ring around the house with music, and tell you once if you're near.
- **New quest: fetch me three things.** She looks around (24 blocks, 8 up or down) and asks for three easy things found right there: seeds from grass, sticks from leaves, berries, sugar cane, sand, flint from gravel, clay, flowers, mushrooms, pumpkin, melon, lily pads, cactus, glow berries or cobblestone. A trail leads to the nearest spot for the next one. Bring a new one of each (things you already had don't count, and using some up doesn't hurt): she takes one of each and gives you a Fairy Treat, +15 happiness and some XP. 15 minutes; nothing happens if you don't. It joins the bottle and the nemesis in the quest roll.
- **New: random events** (settings `events.enabled`, `events.minMinutes` 40, `events.maxMinutes` 60). At most one every 40 to 60 minutes per player, never in a fight or during a quest:
  - **Tea party:** by day, near flowers (3 or more within 6 blocks, any mod's flowers), four wild fairies have a tea party 12 to 24 blocks away, with a trail. Sneak within 3 blocks for 3 seconds to join: a Fairy Tea and +10 happiness for the fairies out. 3 minutes, then they fly off.
  - **Firefly night:** at dusk in a forest (biome tag, or lots of leaves around), fireflies glow around you for 2 minutes; your fairies get +5 happiness.
  - **Lost baby animal:** a baby cow, sheep, pig or chicken follows you, crying; its two parents are 30 to 40 blocks away, with a trail. Bring it within 6 blocks of them in 10 minutes: hearts, a Fairy Treat, +10 happiness. The animals stay as ordinary animals afterwards. Anything an event put in the world is tagged and cleaned up like quest things.
- **Skills review**:
  - **Dewdrop is stronger early:** 8, 9, 10, 11, 12% of your health (was 5, 7, 9, 10, 12) every 45, 40, 35, 32, 30 seconds (was 60, 50, 45, 35, 30). New keys `healing.dewdropHeal` and `healing.dewdropWait`, so existing worlds get them by themselves.
  - **Skills help at home:** a fairy at home with Companion 3 or more does one more chore each round; one with Healing 3 or more gives you 10 s of Regeneration when she welcomes you home.
  - **"Home" waypoint:** the Places tab has a "Your fairy house" entry, and your fairy guides you there (the house in this dimension first).
  - **Clearer names:** Hazards 3 is "Watchful and Morsels", Combat 3 "Sting and Thistledown" (each tier has two skills; the names now say so).
- Rejected or left out: fairy kinds by biome; the Fairy Pie as a Fairy Treat ingredient (it was briefly added to `treat_sweet` and taken out again, because that tag is the Fairy Treat recipe and nobody asked for that).
- The guide has 8 new pages (the menu, favourite jobs, more jobs, the new jobs, tea and pie, home moments, the fetch quest, little surprises) and mentions the Home waypoint: 125 pages. 121 new language lines, three wordings for every message.
- Network protocol 17 (the menu carries the Home waypoint, and the house menu is a new payload): server and every player need 1.3.0.
- 329 game tests (17 new in `PlayTest7Tests`; three older tests adjusted: Dewdrop's new default, the 1.2.0 job tests pick a trait that doesn't love the tested job, and the dev menu screenshot's payload), and the ATM10 8.6 server starts with it (no fairy errors).

### 1.2.0 (2026-12-17): home life, little quests, the ring takes friends along, new pranks, more chatter

- **New: jobs at home**. Each fairy at the fairy house has a job, kept on her profile: helper (the old mix), farmer, tidier, shepherd, gardener, decorator, guard, tinkerer or cook. She does her own job's chore first, then helps with the old ones. Right-click her at home to say hello (a line about her job); sneak + right-click to give her the next job. Her first job comes from her trait (diligent farmer, shy tidier, bold guard, dreamy gardener, cheeky decorator); helper, shepherd, tinkerer and cook are only ever chosen by you. Setting `house.jobs`.
  - **Gardener:** sings a crop, stem, berry bush or cocoa pod near the house one stage on (never saplings, which may be decoration), and plants small flowers from the pantry on open grass or dirt (at most 24 flowers around one house).
  - **Decorator:** puts a flower (or sapling, fern, mushroom) from the pantry into an empty flower pot, and lights unlit candles (never under water).
  - **Guard:** flies at a monster near the house (up to 8 blocks past the chores' reach, 16 up or down), makes it glow for 20 s and calls you if you're within 96 blocks (one call per house every 3 minutes, so a mob farm next door doesn't spam). Works without a chest.
  - **Tinkerer:** at a crafting table, smithing table or anvil near the house, mends a worn tool or armour piece in the pantry by a fortieth of its durability each time (about 20 minutes from broken to new).
  - **Cook:** with a furnace, smoker, blast furnace or lit campfire nearby, cooks raw food from the pantry (smoking or smelting recipes, any mod's; up to 4 at a time), or bakes bread (3 wheat), cookies (2 wheat and cocoa beans: 8) or pumpkin pie. Always leaves 8 wheat for the shepherd and the animals. Never chosen by trait, because it would use up your wheat.
  - Only the pantry (the chest beside the house, as since 0.31.0) is ever used; the plan's "mark a pantry with a Fairy Bottle" was not built, because the chest beside the house already does that job. Jobs are set by sneak-click, not on the Fairies tab (no menu change, so no new payload).
- **New: busywork**. Fairies at home fly over to lecterns, bookshelves, composters, cauldrons, brewing stands, note blocks, jukeboxes, flower pots, crafting tables, beds, bells, candles and lanterns near the house and fuss over them: sparkles, a page turning, a hummed note. It changes nothing. Setting `house.busywork`.
- **New: welcome home**. Come home after at least 5 minutes more than 48 blocks away, and once you're within 16 blocks your fairies at home fly out to meet you, with a line and a report of what they did while you were away ("While you were away: 3 crops harvested, 4 yummy things cooked!"), or a "nothing happened, we guarded the house very hard". Only real counts go in. Setting `house.welcome`. The note in the chest lists the new jobs too.
- **New: the Fairy ring takes others along**. Your tamed animals within 8 blocks (not sitting, not tied to a fence post) and players within 5 blocks who are sneaking come along in a little ring around you; a friend's fairies come with them. Setting `explorer.ringCompanions`.
- **New: little quests**. Now and then a happy fairy out with you (happiness 50 or more, not in a fight, at most one an hour, one at a time) asks for help. You can always ignore it; the quest ends after 10 minutes. Settings `quests.enabled`, `quests.chance` (1 in 20 each minute once the hour is over).
  - **A friend in a bottle** ("some jerk stuffed her into a bottle"): a corked, glowing, wobbling bottle 16 to 32 blocks away with a sparkle trail. Sneak next to it to pull the cork: a wild fairy pops out (she stays around to be befriended), two Fairy Treats for you, and your fairy is happier.
  - **Her nemesis has her favourite thing**: one of her nemesis kind, named "<monster> Thief", turns up 24 to 48 blocks away holding it, glowing, with a trail. The thing belongs to the quest, not the monster: however the monster goes (killed, burnt, despawned), it drops where it was last seen and she cheers you on ("It dropped my apple! Now's our chance, quick!"). Pick it up and she has it back: +30 happiness and a skill point. Ignored, it wanders off and she sulks a little (-5). Safeguards as planned: never on Peaceful; the monster only appears at night or out of the sky's light (every monster is treated as light-shy); it's kept from despawning and can't pick up loot; with no spot, she asks again 2 minutes later. Wording differs per trait.
  - Clean-up: the bottle, the thief and the dropped thing are tagged and taken away when the quest ends or you log out; one left in a saved chunk after a crash is removed when it loads.
- **New pranks**. Grumpy: **bootlaces** (5 s of Slowness; never in a fight or in the air), **pumpkin hat** (a carved pumpkin on your head for 10 s, only with nothing on your head; it comes off by itself, wherever you put it), **rain cloud** (a little cloud rains on your head for 8 s; looks only). Happy: **doodle** (a flower drawn in sparkles in front of you), **sparkly steps** (a minute of glittering footsteps), **serenade** (a five-note tune). Caught red-handed (Y) she undoes them. They join the prank roll (more variety, not more pranks); switch any off with `training.disabledPranks` (`LACES`, `PUMPKIN`, `RAINCLOUD`, `DOODLE`, `SPARKLE`, `SERENADE`).
- **Flavour pass**: 123 new chatter lines: 19 new animals (sheep, cow, pig, chicken, wolf, horse, rabbit, turtle, goat, sniffer, armadillo, camel, panda, llama, mooshroom, polar bear, ocelot, donkey, strider), weather lines per trait (rain, snow, thunder), times of day, boredom, low moods, milestones, snacks; 200 new message lines for the new features (three wordings each, several per trait).
- **Skills review**. One mistake fixed: the Companion tier names were never swapped when Tidy moved to tier 3 in 0.36.0, so the tree said tier 3 "Helpful" and tier 4 "Tidy" while tier 4 is really Helping hand. Now: tier 3 "Helpful and Tidy", tier 4 "Helping hand". No skill's numbers were changed without a play test.
- The guide has nine new pages (jobs at home, the jobs, more about jobs, welcome home, little quests, and lines for the ring, the pranks): 117 pages.
- Network protocol 16 (no payload changed, but the new lines and pranks must not mix with 1.1.0): server and every player need 1.2.0.
- 312 game tests (15 new in `PlayTest6Tests`), and the ATM10 8.6 server starts with it (Done in 22.4 s, no fairy errors).

### 1.1.0 (2026-12-17): goodbyes and reunions, precious wishes, riddles, doors, a portal waypoint

- **New: say goodbye to a fairy.** "Say goodbye" on her Fairy tab, then "Are you sure?", then "Goodbye, <name>", each within 5 seconds. She leaves the roster and plays a goodbye that grows with your days together: under 3 days a "nice to meet you" and a flower; 3 to 29 days a memory line (where you met) and a **Pressed Flower** keepsake (name, trait, days together); 30 days or more a slow circle around you, a moment on your shoulder, her thanks, the keepsake, her favourite thing and a **Fairy Locket** (while you carry it, a wild fairy needs one wish fewer), then she rises slowly in her own colour. Not for your only fairy, or one away on a trip.
- **New: reunions.** A fairy you said goodbye to is kept exactly as she was. About once a game week, in the Overworld under open sky with no monster after you, one of them flies past and waves, or stops in front of you ("HEY! It's you!") and waits a minute: one click brings her home, exactly as she was (skills, name, colour, trait, happiness, memories). When you start befriending a wild fairy while a reunion is near, she may rush in first. Only her former owner sees her.
- **New: precious wishes**. One befriending in five (`wild.preciousChance`), she also wishes for one of your most precious things (enchanted, rare or very durable; never iron, never fairy items). Give it and she's yours at once; she only borrows it and gives it back a game day later with a line in her own voice ("Hey! Thank you for that. But I don't need it any more!"). While she has it, it's kept in your player data, so nothing can lose it. Showing it to her (held or worn) for 3 seconds counts as two wishes. After a minute she pouts and goes on with her other wishes.
- **New: riddles.** One befriending in three (`wild.riddles`), one of her wishes is a children's riddle (31, written for the mod). Her bubble shows three answers, 3 seconds each; click her with an empty hand on the right one. A wrong answer gets one more try, a second turns it into an ordinary wish; it never counts as a wrong gift. Rejected: a riddle every time (with up to 64 fairies it would repeat and become a chore).
- **New: doors.** Fairies open wooden doors and trapdoors on their way, the way villagers do (only when the door is actually in their way), fly through and close them behind them, never iron ones and never where you may not change blocks. Fairies at the fairy house now and then open and shut a door just for fun. Setting `movement.fairiesOpenDoors`. This also helps fairies stuck outside in the rain.
- **New: "Portal home".** Arriving in another dimension through a portal with a fairy out, she marks it as the place "Portal home: Nether" (one per dimension, replaced by the next portal you arrive through). It's an ordinary place: Places tab, JourneyMap, deletable. Setting `explorer.portalWaypoints`.
- **Fix: wild fairies flew too high**. Cause: a wild fairy picked her height from where she first appeared, not from the ground under her. Now she flies 1 to 8 blocks above whatever is below (ground, water or tree tops), with a high swoop now and then, and when you come within 12 blocks holding a glass bottle, a Fairy Treat or something she likes, she comes down to your eye level and stays near you.
- The guide has five new pages (precious wishes, riddles, saying goodbye, meeting again, doors and portals): 108 pages.
- Network protocol 15 (new items and the goodbye action): server and every player need 1.1.0.
- 297 game tests (12 new in `PlayTest5Tests`).

### 1.0.5 (2026-12-17): heart stone helper, quieter warnings from far below, ATM ores in the Big job

- **New: the jar fairy helps build the heart stone.** When you craft a heart stone, the fairy from the bottle pops out over the crafting table in her own colour, giggles, says a line, circles the table for a few seconds and flies off. The recipe and the fairy house cost are unchanged.
- **Change: warnings ignore monsters far above or below you.** The nemesis and dread warnings skipped nothing by height, so a zombie in a cave 63 blocks under your house kept warning you. Now a monster more than 16 blocks above or below you is ignored unless it is after you. New setting `combat.senseHeight` (16, range 4 to 128). 16 was picked, and a flyer that targets you is always counted.
- **Fix: the Big job refused vibranium and other Allthemodium ores** ("Your fairies can't take that apart"). Why: all Allthemodium ores have hardness -1 (unbreakable without the mod's own tools), and Allthemodium also cancels the break event for them. Checked with Allthemodium 3.2.1 (CurseForge file 9143638, with GeckoLib 4.9.6) in a dev run: vibranium, Allthemodium and unobtainium ores were all refused before. Now the new block tag `cubicdreams_fairy_companion:big_job_unbreakable_ok` (optional entries `#c:ores/allthemodium`, `#c:ores/vibranium`, `#c:ores/unobtainium`) lets the Big job take them apart, with no tool needed. Protection is still asked: for these blocks the claim check asks about the spot as if it were stone, so claimed land stays safe. Bedrock and other unbreakable blocks are still never touched. Verified in the dev run: a vibranium ore was taken apart and dropped 2 raw vibranium.
- Kept as they are: learning speed, the Fairy Treat sharing the snack minute, the sound button.
- 285 game tests (2 new in `PlayTest4Tests`: the jar fairy appears when the heart stone is crafted; the Big job may take apart tagged unbreakable ores, never bedrock, and the height limit defaults to 16).

### 1.0.4 (2026-12-17): menu layout, and fixes from the play test

- **Menu layout review.** Every tab was screenshotted in a headless test client with long names, every skill learned and full lists. Fixed: on the Fairy tab the Big job line was drawn over the snack pouch button, and the favourite thing ran over the buttons below; the right column now has room for both, the nemesis and favourite lines are wider, and anything still too long ends in "…" with the full text on hover. On the Fairies tab the columns are cut to fit (the status ran into the Rest button). Long mark names on Places and long item names on Fetch end in "…" with the full name on hover. Two help lines (Fairies, Skills) were cut off after two lines and are shorter now. The name box shows the start of a long name.
- **Fix: water breathing never ran out.** Forethought's water breathing lasted 40 s and came back every 20 s, and every fairy out cast it in turn, so you could stay under water for ever. Now water breathing and the Air bubble come once per dive for the whole group, and again after 3 s out of the water.
- **Fix: falling into lava never "whisked you away".** The same thing happened with fire protection: Forethought kept you protected near lava, so you were never in danger and Safe haven (Hazards 5) had nothing to do. Now fire protection comes once per lava visit, and again after 10 s away from lava. In lava without fire protection, Safe haven brings you back. Without Hazards 5 there's no Safe haven.
- **Fix: fairies missing after a Fairy ring trip.** A long teleport could leave a fairy frozen in a part of the world that doesn't run yet, while the mod still counted her as out. A fairy more than 96 blocks away, or one that isn't ticking while you are, is now replaced by a fresh one at your side within half a second. This also covers other teleports (waystones, commands).
- **Fix: the last fairy couldn't be put to rest from the menu.** Rest on the last fairy out now puts her in her bottle (like `/fairy dismiss`), and Bring out calls a fairy when none are out.
- **Fix: a crafted heart stone acted like a wild circle.** Breaking blocks near your own stone, holding a bottle or catching its fairies got the "that's our home" warning. Only natural circles guard their area now.
- Noted for 1.1, not built: a waypoint for the portal you arrive through in another dimension.
- 283 game tests (2 new in `PlayTest4Tests`: fire protection once per lava visit for two fairies; a fairy left far behind comes back).

### 1.0.3 (2026-12-16): colour preview before Apply

- **Fix: clicking a colour swatch changed her colour at once.** It wasn't a preview: the click went straight to the server, and Apply only applied the hex box. Now a swatch (or typing a hex code) only picks a colour, and her colour changes when you press Apply. Closing the menu without Apply changes nothing. Rejected: changing her colour and reverting it after 30 seconds or on close; picking first needs no timer and nothing to undo.
- **New: a small fairy on the Fairy tab** in the colour you picked (where the colour dot was), drawn the same way as in the world, so you see her glow and wings before you apply. The tab's border still shows her real colour.
- Checked, not changed: the name only changes when you press Save.
- Client-side only, no network change (protocol still "14"). Checked in a headless test client with screenshots.
- 281 game tests (none new: the game tests run on a server and can't open screens).

### 1.0.2 (2026-12-16): abilities with several fairies, Big job range, a happiness floor

- **Fix: the Fairy ring with several fairies.** Each fairy already had her own rest, but the ring always asked the most skilled one, so when she rested nobody could ring. Now it asks a ready fairy who knows enough for that kind of target (most skilled first), and the wait message names the fairy who is ready soonest.
- **Change: one Big job per rested Big-job fairy.** A job starts if any Big-job fairy out is rested. She leads, every fairy out helps, and only she rests afterwards (the rest is still shorter the more Big-job fairies helped). Before, every Big-job fairy rested after each job. Rejected: a separate job per fairy, which is a bigger rework for 1.1.
- **Fix: Big job range.** While working on a Big job a fairy may now be up to 64 blocks from you (was the normal 12), and hovering at her block no longer counts as being stuck. Why: fairies flew out, were pulled back to you, flew out again, and only got the work done once you walked close. The job still stops if you go more than 40 blocks from where it started, so a block can be up to about 72 blocks away at the very edge; such a block goes back in the queue and is tried again.
- **Change: a happiness floor.** Being ignored (not petted for 30 minutes), rain and darkness can't take her below 25 on their own; if she's already below 25 they don't lower her further. Why: two fairies dropped to 0 while stuck outside in the rain, which was punishing for something the player didn't notice. Other causes still lower her as before.
- Not changed yet (1.1): fairies opening doors or slipping through them, the Fairy ring taking pets and team players along, home decorating.
- 281 game tests (3 new in `PlayTest4Tests`).

### 1.0.1 (2026-12-16): no more fairy copies after the Nether

**Fix**.
- **Fairies no longer go through portals by themselves**, your own and wild ones. Why: they hover around you, so they flew into the portal while you waited in it. The game then made an untracked copy in the other dimension on each pass. Your real fairies always came along through the mod's own dimension change, so the copies piled up, frozen, and weren't saved (which is why a reload cleared them).
- **Safety net:** a fairy that her owner's record doesn't point to (a stray copy, or one whose owner is gone) removes herself within a second.
- Not tested in a real portal (game tests can't use one); please check one Nether round trip.
- 278 game tests (1 new: neither kind of fairy uses portals, and a stray copy goes while your own fairy stays).

### 1.0.0 (2026-12-15): play test 3 fixes, and 1.0

- **Fix: a fairy stayed behind at your grave.** Why: Tombstone can place its grave a few blocks from where you fell, or just after this mod looks, so the watch stayed on the old spot. Picking up the grave never counted as coming back, and her stand-in stayed, untouchable. Now the watch moves onto the grave, collecting it is the reunion, and touching your guarding fairy brings her back.
- **Improvement: "help my friend" is clearer.** The fairy who asked glows until it's done, and a sparkle trail only you can see points to what to do next. Why: with many fairies around, it was hard to tell who asked or where to go.
- **Change: more fairies.** 5 out at once by default (was 4), and the setting goes up to 8 (was 5), on the new key `general.fairiesOutAtOnce`. Up to 64 fairy friends (was 16). Why: running through the world with several fairies is fun.
- **Known limit:** the Fairies tab doesn't know your server's setting, so its "Bring out" button stays active up to 8. The server still stops at its own number.
- 277 game tests (3 new in `PlayTest3Tests`; the four-out test and the keepsake request test were updated for 5 out and the glow).

### 0.41.1 (2026-12-12): a sound button

- **New: a sound button** on her Fairy tab: All, Alerts (only her warnings) or Off. It's client-side only, so each player picks their own, and there's no network change (protocol still "14"). Why client-side: a per-fairy mute kept on the server would need new saved data and a protocol change, for the same result. Not muted: vanilla sounds a fairy causes (a note block, a cat's hiss).
- **Checked, not changed: the Fairy ring.** The code moves only you and your own fairies. Pets jumping after you is the pets' own follow-the-owner behaviour (vanilla and Doggy Talents). Other players coming along isn't explained by this mod's code yet; that needs more details.
- 274 game tests (1 new: the sound button's rules).

### 0.41.0 (2026-12-12): play test 2 fixes: earned happiness, rarer hum duets, Skills

- **Change: happiness has to be earned, not bought with a stack of seeds.** Why: a stack of seeds took her to 100% in about a minute, and at 100% every prank is a happy one, so nobody saw a mean prank. Snacks give +3 at most once a minute per fairy (they still refill sparkle in between). The Fairy Treat shares that minute. Petting counts once every 3 minutes (was 30 s). Company (+1 a minute) stops at 75. Considered and not chosen: capping all snack joy at 75; weaker snacks only (company still took her to 100 within an hour).
- **Fix: the hum duet played every few seconds with 3 to 5 fairies.** Why: each fairy picks an idle activity every 20 to 60 s, and the duet only needs a second fairy, so it came up almost every time. Now at most one duet every 5 minutes per player, none while any fairy within 16 blocks hummed that recently (so two players' fairies don't double it), and the tune repeats every 8 s instead of 4. The ring dance (playdate) gets the same shared 5-minute clock. The sound itself is unchanged; allay versions were rendered as samples and not chosen.
- **Wording: "Tree" is now "Skills"** in the menu tab, the Reset button ("Reset skills"), messages and the guidebook. Code names and config keys are unchanged.
- **Docs fixes:** README header version and jar name, Setup step 2 (no fixed version any more), network protocol "14" (was written as "12").
- 273 game tests (6 new in `PlayTest2Tests`).

### 0.40.4 (2026-12-10): machines can't catch or befriend fairies

**Change**.
- **Machines that act as a stand-in player** (Create's Deployer, which is in ATM10, plus Mekanism, Industrial Foregoing and others) are now ignored by wild fairies, your fairies, heart stones, the Fairy Jar and the Fairy Bottle, and they don't count as you opening a chest. Why: a Deployer could catch wild fairies by the jarful, start befriending one for nobody (she'd hover at the machine; with `roundMinutes = 0` forever), win a fairy for a player who doesn't exist, or anger a circle for every real player nearby.
- Real players: nothing changes (all 266 earlier tests unchanged and passing).
- Kept for a public release: Xaero's map icons, the Carry On blacklist, and the capture-mod tag (assessment items 2 to 4).
- 267 game tests (1 new: a machine can't catch or befriend her, a real player still can).

### 0.40.3 (2026-12-10): fairy icons on the maps

**Change**.
- **Map icons:** a 16x16 fairy (glowing body, two pale wings, dark rim) for your fairies (pink) and wild fairies (green). JourneyMap 6 reads `assets/journeymap/icon/entity/cubicdreams_fairy_companion/<fairy|wild_fairy>.png` and `_outlined.png` for its outlined style; FTB Chunks reads FTB Library's `assets/ftblibrary/textures/faces/cubicdreams_fairy_companion/<fairy|wild_fairy>.png`. Made by `tools/make_map_icons.py`. Paths taken from the JourneyMap 6.0 docs and the JourneyMap 6.0.9 and FTB Library 2101.1.39 jars in ATM10 8.6.
- **Misread in 0.40.2:** "Icons for maps?" meant these icons, not waypoints. The house and circle waypoints from 0.40.2 stay.
- **Dropped:** a full-moon swarm. Full moon already triples spawns.
- 266 game tests (1 new: the icon files are in the jar).

### 0.40.2 (2026-12-10): Rekindle's safe start, and houses and circles on the map

**Change**.
- **Rekindle:** the first 5 s of the ethereal state hold whatever you do; after that, attacking, breaking, placing or using something ends it as before. Why: a stray click right after being saved ended the protection.
- **JourneyMap waypoints:** your fairy house(s) (lavender) and every natural fairy circle you've been within 24 blocks of (green, the last 16). A circle whose heart stone is gone leaves the map. Marked places still fill the rest of the 40 waypoints.
- **Not built: a full-moon swarm**. Full moon already triples wild fairy spawns; more could crowd ATM10's mob cap, and it needs a play test to judge. Left on the 1.1 list.
- 265 game tests (2 new in `ReviewTests`).

### 0.40.1 (2026-12-10): sweep part 2: wording left over from the jar days

**Change**.
- **No fairy yet:** commands answered "Use a Fairy Bottle", which only gives a fairy with `wild.bottleStartsFairy` on (off by default). Now they say how to befriend one.
- **Config comment** for `wild.bottleStartsFairy` described the old way (catch, release from the jar). Updated.
- Checked and unchanged: claim protection (Big job and pranks ask protection mods first), XP farming (the shared 10-minute cap holds), the sparkle economy, spell order, tooltips on every item and block.

### 0.40.0 (2026-12-10): sweep part 1: befriending edge cases, iron, and world switching

**Change**.
- **One befriending at a time:** a second fairy now says you're busy instead of starting a second game. Why: two fairies trailed you and talked over each other.
- **Sixteen friends:** a fairy says your roster is full before the game, not after three rounds of gifts.
- **Stuck while following:** more than 16 blocks behind and unable to see you (a wall, a cave bend), she pops over to you. Why: she got stuck and gave up at 32 blocks.
- **Her favourite thing** is the item you actually gave when you hit her love, not the item her bubble showed (any wool counts, so the shown red wool could become your blue one).
- **Calling it off:** the double click that starts the game no longer counts as a "call it off" tap (2 s grace).
- **Iron when fetching:** she sneezes once at each iron item lying in reach that she won't fetch, so you see why she leaves it.
- **Single player, switching worlds:** the dread and nemesis memory, the "she flees" line and sneezes kept the old world's clock and could stay silent in another world; now cleared when the world closes.
- **Wording:** config comments for befriending updated; the 0.39.1 note on the sparkle reserve corrected (Rekindle needs no sparkle; the reserve is for heals, Featherfall, Air, Safe haven and the Ward).
- 263 game tests (3 new in `ReviewTests`; the tap test now also checks the double click).

### 0.39.1 (2026-12-10): play test 1 fixes, and befriending you can actually win

**Change**.
- **Befriending: kinds you've had before.** Why: in ATM10 8.6 the groups hold 37 to 734 items (Chipped alone adds 640 soft ones), her 5 exact wishes were drawn from all of them, and since 0.38.0 she stayed put, so you could almost never win without luck or cheats. Now:
  - Each wish is a **kind**: any wool for wool, any bed, any carpet, any colour of a dye, any golden tool or armour piece, any gold ore. Other items: the same item in any colour ("tulip").
  - Her 5 wishes are kinds **you've had before** (picked up, crafted or smelted, mined, or in your inventory now), shown as an item you had. Fewer than 5: the **easiest vanilla kinds** of the group fill the gaps (wool before bed, poppy before peony).
  - She only asks for a **group you've had at least 2 kinds of**. If none qualifies, the group(s) you've had most kinds of, never golden or shiny for a newcomer.
  - **She follows you** through the round, so you can go and get it. Left behind past 16 blocks she calls after you; past 32, or another dimension, she gives up (no strike).
  - **Three empty-hand taps** within 5 s call it off, no strike, no grudge.
  - Gossip now leaves out the **kind** of a recent winning gift (if nothing else is left, it may come back).
  - **Soft** also holds beds and leather.
  - `/fairy wishes` adds how many kinds of each group you've had; **`/fairy wishes sample`** shows 10 lists she'd make for you now (green: you've had it; grey: filled in).
  - Rejected: curated short lists (the "why is this not soft?" problem), whole-group wishes (too easy to fail at), bigger time limits alone (the luck stays).
- **Circle swarm fixed:** after a second catch the angry circle's fairies hovered 12 to 16 blocks away instead of swarming, because the catch's keep-away won over the swarm. A swarm now ignores the keep-away. Catching one also says why the others keep away.
- **Iron, refused outright:** a Big job on iron (the `cubicdreams_fairy_companion:iron` block tag, or a block whose item is iron) is refused; she won't fetch any item with "iron" as a whole word in its id or in the iron tags. Iron by name now matches whole words only, so "environment" or "ironwood" items no longer count as iron.
- **Fetch:** a monster more than 8 blocks from you no longer pulls her off an item she's fetching (she flew back and forth). Reach up to 24 at Companion 5 (`companion.fetchReach`, was `fetchRadius` up to 16).
- **Big job:** spreads up to 32 blocks from where you point (`companion.bigJobSpread`, was `bigJobRange` 16).
- **Sparkle reserve:** combat keeps 25 sparkle (`combat.sparkleReserve`) when she knows Healing or Hazards, so her saving spells (heals, Featherfall, Air, Safe haven, the Ward) still have something; Rekindle needs none. `/fairy info` says why Rekindle won't save you right now, and the debug log names what killed you and why Rekindle didn't step in.
- **Vengeance Spirits** (EvilCraft) are no longer a dread: they appear after every kill.
- **Texts:** the enemy tooltip showed `%1$s` (a bare % broke it); outdated texts about the bottle and the roster fixed; new lines for calling it off.
- 260 game tests (13 new in `ReviewTests`).

### 0.39.0 (2026-12-10): the full review, topics 14 to 21, and the last sounds

**Change**.
- **Fairy hop (14):** no longer resets your fall. Why: it was a free fall save that never failed. A hopping fairy with Hazards 2 halves the fall so far instead.
- **Phantoms (14):** each fairy out pushes one phantom, then waits 5 s (was up to two a second for all). All phantoms within 24 blocks still glow.
- **Grave watch (15):** the reunion's halved cooldowns no longer apply to Rekindle and its lock, the Swarm, Safe haven or the Fairy ring.
- **Chatter (19):** one idle-chatter clock per player, shared by the fairies out, running faster with more out: 1 out every 5 to 10 minutes, 2 out about 3.8 to 7.5, 3 out 3 to 6, 4 out 2.5 to 5. Why: a crowd should feel chatty but not obnoxious. Moments, warnings and conversations are unchanged.
- **Sounds (20):** her own voice pitch, 4 to 20% higher by her id (the samples' lowest step, today's pitch, was dropped); tunes for befriending, a new step, the full-moon gift and the Swarm (all option A); the hummed flute melody A with a second fairy a third higher; a soft amethyst tap when she lands. Not built: the trait nudge on top of her pitch (the samples had no trait version to listen to). New sound events `fairy.tune.befriend`, `fairy.tune.tier`, `fairy.tune.moon`, `fairy.tune.swarm`, `fairy.hum`, `fairy.hum.harmony`, `fairy.land`, with subtitles.
- **Kept as they are (16, 17, 18):** personality, pranks (waking you in bed stays, also on servers), bond.
- **Docs (21):** guide book updated (100 pages, every page checked to fit). Feature freeze from here: only fixes and the ability sweep until 1.0.
- 247 game tests (6 new in `ReviewTests`: one phantom per fairy then a wait, the hop keeps the fall unless Hazards 2, the reunion doesn't halve the ring or Safe haven, the chatter clock, every fairy's own voice, every sound defined with a subtitle).

### 0.38.0 (2026-12-09): the full review, topics 1 to 13: befriending by hand, wild circles that bite back, learning by doing, and healing cut down to size

**Change**. Topics 14 to 21 are not in this build.
- **Pouch (1):** a pouch snack only refills sparkle, never happiness, and every description says so. Why: happiness should come from you, not from a bag.
- **Fairies out (1):** 4 at once by default (was 5). Rejected: 3.
- **Befriending (2):** walk up with an empty hand and no iron and right-click a wild fairy; she stays where she is while you play. Past 12 blocks she calls after you, past 24 she gives up. Lines in all five trait voices. Why: the jar's one-minute window felt like a chore. Rejected: 16 blocks with no warning.
- **Jar (2):** never befriends; heals half your max health, cures harmful effects and puts out fire; still 15 minutes before she escapes. Catching one scatters every free wild fairy within 16 blocks, and all wild fairies keep 12 blocks from you for 2 minutes. Why: no filling several jars from one group; a full heal on demand was too strong.
- **Wild spawns (3):** groups of 1 to 2, night spawn chance doubled (0.25), no limit on strays. Why: many small groups feel livelier than a few crowds.
- **Wild tricks (3):** they prefer monsters (3 in 4) but still nudge you; a push never sends you into lava, fire, the void or a drop that would kill you; each wild fairy waits 15 s between tricks. Angry circles and shunned players get no safety. Rejected: a per-player trick total.
- **Circles (4):** a natural circle holds up to 24 fairies, and its sanctuary is as wide as its residents (1 block each, built stones at most 6); standing no longer widens it. Breaking a block near the stone, holding out a bottle, or trying to catch a circle fairy gets a warning and a smack (which respects the push safety); the second time, or breaking a ring piece, the circle goes hostile: a 1-minute swarm with real damage (no health floor) that chases you up to 32 blocks from the stone, then 5 cold minutes, and your own fairies lose 10 happiness. The first catch attempt is dodged.
- **Shun (4):** breaking a natural heart stone shuns you for 30 minutes (was 15): a swarm follows you anywhere for a minute (no floor), wild fairies trick you far more, your own fairies scold you now and then, no befriending, jars pop, circles push you out. Breaking into a circle makes it hostile and resets the timer; every new crime adds 30 minutes, at most 2 hours; your own fairies lose 40 happiness per crime (was 25).
- **Home (5):** a fairy parked at the fairy house drifts to 50 happiness from both sides (up as before, down 1 point every 5 minutes). Chores reach max(4, fairies at home) blocks and do one chore per 30 s per 4 fairies.
- **Learning (6):** only fairy XP earns points; new fairies start with none (`tree.newFairyPoints` 0). Sources: a little per active minute out; things done together (her jobs, a monster dying with her near, your first visit to a biome or structure with a fairy out, and your own work: placing lights, building, mining, picking up, hitting monsters), shared cap 30 raw XP per 10 minutes per fairy; a boss lump of 100 outside the cap. Multipliers: happiness (x0.5 at 0 to x1.5 at 100), double at night in the Overworld, +25% where her trait leans (Diligent jobs, Bold fights, Cheeky discoveries, Shy time close to you, Dreamy nights). Curve 100 + 7 per point (4,600 for all 25): a busy player gets about 5 points in 2 hours, 10 in 4.5, 15 in 7.5, 20 in 11 and 25 in about 16. Full moons stay gifts, not levels. Rejected: a point cap, levels by full moons, a flat Create-style XP.
- **Companion (7):** Helping hand shows itself (a sparkle and a giggle). Big job: point at a block up to 32 blocks away (`companion.bigJobReach`), the group counts within 16 blocks of that block (was of you); the rest is (1 minute per started 4 blocks) divided by the fairies who helped, 1 to 15 minutes.
- **Healing (8):** Dewdrop 5/7/9/10/12% every 60/50/45/35/30 s (was up to 18% every 20 s). Petal ward is Resistance I for 15 s, every 90 s, at every tier (was up to Resistance II plus Steady and absorption every 40 s). Split out: **Rooted** (Healing 3: Steady when a fight starts near a drop, lava or deep water, every 90 s), **Petal hearts** (Healing 4: two golden hearts below half health in a fight, every 2 minutes), **Blast guard** (Healing 4: half explosion damage when a creeper hisses within 6 or TNT is lit within 8, every 60 s). Heartsong every 60 s (was 45). Rekindle: one per 10 minutes for all your fairies together. Why: a step-5 healer kept a player alive against a zombie and a skeleton for about 5 minutes; the target is 1 to 1.5 minutes.
- **Hazards (9):** staged: Hazards 1 warns about drops (and shows dark spots with a torch, moved from Explorer 1), Hazards 2 adds lava, Hazards 3 explosives; Morsels are their own ability at Hazards 3 (can be switched off). Forethought no longer gives night vision. Safe haven every 10 minutes (was 2).
- **Swarm (10):** one per player per 10 minutes, shared by all your fairies; fires below 35% health (was 60%) or for a crowd.
- **Explorer (11):** biome searches reach 3,000/4,000/6,000/8,000/10,000 blocks and run a little every tick (1,000 samples), with a sparkle, a chime and "searching... N blocks out", so a long search never freezes the server; building searches 64/64/64/80/100 chunks. The Fairy ring is unchanged.
- **Knacks (new):** before she has learned the real ability, each trait does one small thing at 50%: Diligent tidies an item near you to your feet (until Fetch), Shy whispers about a monster sneaking behind you and Bold pokes a monster after you (until Combat 1), Dreamy a 3% heal at night every 90 s (until Healing 1), Cheeky squeals at a dangerous drop (until Hazards 1). Shown in her trait text, in Jade and in the guide.
- **Nemesis (12):** picked from the live monster spawns of the biome where you befriended her (every mod's additions included, weighted like the spawns, never a boss or never_target); if that biome has none, any biome of the dimension; then any monster. Old fairies keep theirs. Dread ids checked against the ATM10 8.6 server pack's jars: `deeperdarker:stalker`, `deeperdarker:shattered`, `evilcraft:vengeance_spirit` and `twilightforest:wraith` exist. Alex's Caves and Born in Chaos are **not** in ATM10 8.6, so their entries stay as optional (harmless) ones.
- **Settings:** renamed keys so existing worlds pick up the new defaults (see "Fix this in existing worlds"). New: `wild.jarHealShare`, `wild.shunMostMinutes`, `wild.swarmSting`, `tree.togetherXpPer10Minutes`, `companion.bigJobReach`, `healing.rootedCooldownSeconds`, `healing.petalHeartsCooldownSeconds`, `healing.blastGuardCooldownSeconds`, `healing.rekindleLockMinutes`. Removed: `wild.jarBefriendSeconds`, `wild.strayMax`, `tree.jobXpPer10Minutes`. Block tag `cubicdreams_fairy_companion:circle_ring` (the blocks that count as ring pieces).
- **Docs:** guide book updated (98 pages, every page checked to fit).
- 241 game tests (new in `ReviewTests`: defaults, befriending by hand and walking away, scatter on catch, circle warning then hostile, the XP curve, multipliers and cap, discoveries once, Big job rest, lava from Hazards 2, one Swarm for all, biome search, knacks, nemesis from home; updated: jar, healing split, Rekindle lock, four out, sanctuary radius, shun happiness).

### 0.37.0 (2026-12-09): courage against dreads, a nemesis she hates, quieter warnings, and simpler pranks

**Change**.
- **Courage against the dark** replaces 0.36.0's fear of her nemesis. Every fairy has one courage meter against all dreads, counted in dread kills with her nearby: **Scared** (warns, trembles, keeps her distance, but sneaks in a small poke every 5 s while it's after you), **Wary** after 1 (pokes normally, makes it glow and slows it), **Brave** after 3 (fights fully, goes for dreads first), **Seasoned** after 6 (25% stronger against dreads). No daily limit. When a dread kills you she still loses courage by trait (two stages; Bold one; Shy back to Scared). Why: two systems that both meant "scared" overlapped. Rejected: a nemesis picked only from dreads (most fairies would rarely meet theirs), dreads plus all 100+ health monsters, and the killer becoming her nemesis.
- **Nemesis = hate, not fear:** one random monster from **all** non-boss monsters, modded too (was a 14-monster list). She huffs at it, goes for it first, hits it 25% harder with pokes and sparks at any tier (was 50% from Combat 4), and is happy when it dies. Existing fairies keep theirs. If her nemesis is a dread, fear comes first and the hate shows once she's Brave. Why: a bare damage bonus is invisible; her reactions make it feel like her, and kills are a real happiness source.
- **Big threats removed:** monsters with 100+ health are ordinary monsters again, so she fights them. Why: it filled the gap before dreads existed, and it would have made her sit out late-game fights in ATM10.
- **Warnings once per monster:** a monster is announced once while it stays around (gone 30 s, forgotten); one you've seen in front of you isn't announced when it gets behind you; dreads and her nemesis once, plus once more when they come close; a hissing creeper next to you every 3 s as before. Why: "left, no, right" warnings kept flipping about monsters already seen.
- **Pranks, simpler:** happiness alone picks the kind (her happiness in percent is the chance of a happy one; a grumpy fairy pokes you when no mean prank fits). Every step learned in **any** tree cuts pranks by 5% (at most 85%); with nothing learned she pranks a quarter more often. The Tidy "no mean pranks" rule and the untrained two-in-three rule are gone. Why: it should be easy to predict, and a fairy trained in other trees should settle down too.
- **Settings:** renamed keys so existing worlds pick up the new defaults: `combat.nemesisDamage` (1.25), `combat.dreadWary` (1), `combat.dreadBrave` (3), `combat.dreadSeasoned` (6), `companion.prankCutPerStep` (5), `companion.prankCutMax` (85). Removed: `combat.bigThreatHealth`, `combat.archDamage`, `combat.courageWary`, `combat.courageBrave`, `combat.archSeasonedWins`, `companion.prankReduction`. Tags `nemesis` and `nemesis_common` removed.
- **Docs:** a "Fix this in existing worlds" section in the README. Guide book: new Nemesis and Dreads pages and the prank rule (83 pages).
- **Not in this build** (to discuss after play): happiness sources (a daily limit on treats, joy from time together), a basic ability every fairy has, the full ability sweep.
- 228 game tests (new: dread kills build courage and nemesis kills give joy, stages and nemesis rules, a Scared fairy's poke and single warning, no warning for a monster you saw, dread setbacks by trait, the prank rules).

### 0.36.0 (2026-12-09): her nemesis, dreads, troublemaker fairies, and fewer, more colourful strays

**Change**.
- **Nemesis** (was the arch enemy): every fairy now *fears* one random monster at first and grows braver through four stages: **Scared** (warns, trembles, darts away and says sorry, never attacks), **Wary** at 3 courage points (stops fleeing; it glows and is slowed while close), **Brave** at 8 (fumes, goes for it first, harder sparks from Combat 4, the big +20 happiness on a kill), **Seasoned** at 25 (pokes x1.25). A win is worth 1 point for a common monster (zombie, husk, drowned, skeleton, stray, spider, creeper, slime, zombie villager) and 2 for others, at most one a day, and only with her within 32 blocks. Why: a growth arc works better than a flat hatred, and 25 zombies could happen in three nights. The enemy can no longer be changed. Rejected: five stages (three plus Seasoned reads more clearly), picking the nemesis yourself, a fixed Nightmare Stalker fear tied to Born in Chaos (the earlier draft).
- **Setback:** when her nemesis kills you she loses heart: two stages for most fairies, back to Scared for a Shy one, one stage for a Bold one. Setting `combat.courageSetbacks`. Rejected: a random loss.
- **Fairies from before 0.36.0** keep their progress: recorded wins become courage points (times the monster's weight), and a seasoned hunter stays Seasoned. Their saved happiness is unchanged.
- **Rally** (Combat 4, replaces "change enemy"): when you're below a third of your health and were hurt in the last 10 s, she acts one stage braver for 10 s (2-minute cooldown), Wary near dreads, and her pokes and sparks are 25% stronger.
- **Dreads** (new tag `cubicdreams_fairy_companion:dreads`): the Warden, Nightmare Stalker, Lifestealer, Deeper and Darker's Stalker and Shattered, Vengeance Spirit, Alex's Caves' Watcher and Forsaken, and Twilight Forest's Wraith (all optional entries; the Alex's Caves and Twilight Forest ids are unverified). Every fairy senses them within 48 blocks, warns with the urgent alert, trembles, and never attacks them; the Swarm goes for them first. Dread Hound and Nargoyle were checked and left out, because they spawn commonly. Settings `combat.dreads`, `combat.dreadSense`.
- **Big threats:** any non-boss monster with 100 health or more that isn't a dread gets a calm early warning, and she keeps her distance (never targets it). Setting `combat.bigThreatHealth`; tag `cubicdreams_fairy_companion:never_dread` excludes monsters from both. Why: curated lists go stale; a health rule covers new mods. It doesn't replace the list, because the Stalker has only 70 health.
- **Troublemakers:** new fairies start at **50% happiness** (was 70). Untrained (Companion 0 or 1) at 41 to 59% happiness, two in three pranks are mean, and when no mean prank fits she picks a poke instead of a happy prank. At Companion 0 she pranks a quarter more often (about every 3 minutes). Why: mean pranks were almost never seen in 0.35.0.
- **Ability moves** (start of the ability sweep; the full sweep comes after play): Tidy and Close doors to Companion 3, Helping hand to Companion 4; Lure to Combat 2; Fizzle to Combat 4. Hazards stays as it was.
- **Strays:** wild fairies spawn 1 to 3 at a time (was 2 to 5), and no new ones spawn while 3 are within 64 blocks (x3 on a full moon). The spawn chance is unchanged. Settings `wild.groupMin` 1, `wild.groupMax` 3, new `wild.strayMax` 3.
- **Colours:** wild fairies take their colour from the fairy menu's 30 colours in mixed shades (light, medium, deep at 35/45/20%), and one in eight is an odd one out from any hue. Her glow's white centre is softer (30%).
- **Guide:** Nemesis and Dreads pages, the moved abilities, Rally, troublemakers (84 pages).
- **Under the hood:** `FairyArch` rewritten; tag `arch_enemies` renamed to `nemesis`; new tags `nemesis_common`, `dreads`, `never_dread`; the Fairy tab shows "Nemesis: ..." with stage and points; network protocol "14". The old Combat-4 "pile on big threats" rule is now called the worst danger, so the two meanings don't clash. 227 game tests (new: stages and points, avoiding dreads and big threats, setbacks by trait, moved abilities).
- **Existing worlds:** set `groupMin = 1` and `groupMax = 3` under `[wild]` in `cubicdreams_fairy_companion-server.toml`, because a saved file keeps its old values.

### 0.35.0 (2026-12-09): rarer circles with bigger crowds, and new sound effects

**Change**.
- **Fairy circles are much rarer:** all eleven kinds now share one grid, the way vanilla spreads villages: one possible spot per **24 × 24 chunks**, at least 13 chunks apart, and a spot stays empty when the biome or ground doesn't suit (setting `wild.circleSpacing`, 24, range 8 to 128). Before, surface circles used a 12 × 12 grid and cave circles (dripstone, lush, amethyst) had their own 1-in-32 or 1-in-64 chance in every chunk, with no gap, which is how three turned up within 5 × 5 chunks. A chunk now gets one circle at most. Only new chunks are affected. For comparison: vanilla villages use 34 × 34; Sparse Structures (spreadFactor 2) makes that about 68 × 68, and it doesn't touch circles at all, because they're features, not structures.
- **Bigger crowds:** a natural circle holds up to **16** wild fairies (was 10), and 8 to 10 are already there the first time you come near (was 4 to 6). Setting `wild.circleFairies` (16, range 4 to 24).
- **Sound effects, layered on top:** her allay voice stays for everything. Three groups: voice = allay, magic = amethyst (with a little chime sparkle), attention = chime and bell. Added: an amethyst tap on her poke; three quick chimes on a warning, and a chime-and-bell clash on an urgent one; an amethyst run with soft chimes on a find; a warm amethyst hum on a heal and on her ward; an amethyst ping with the spark shot; an amethyst "whoops" when a spell fizzles; a bell twinkle when she wants you to look (a gift, the full-moon gift, back from a trip, a circle fairy asking for help, the guide). **Rekindle** now plays a rising "sunrise swell" and no longer the totem sound; her **arch-enemy hiss** is now two cross allay huffs instead of a cat hiss. Real cats she teases still hiss.
- **Guide:** the circle page says circles are rare and crowded (77 pages).

- **How the sounds work:** `client/ClientSfx` listens for the mod's own sounds starting on the client and plays the picked notes at the same spot, timed per frame, exactly as in the listening samples. Notes are vanilla sound files named in `sounds.json` (`fx.chime`, `fx.bell`, `fx.shimmer`, `fx.resonate`, `fx.hit`, `fx.allay_hurt`); nothing is sent over the network and no sound files ship. Repeated warnings get at most one layer every 3 s. The sounds before this change are listed in `sound-samples/listen-1.0.0/PICKS.md` for rolling back.
- **Checked in a real game client** (new dev tool `devclient/GuideSoundCheck`, under Xvfb, with OpenAL Soft recording to a file): every guide page renders and fits, and each layered sound was recorded as it plays in the game (`sound-samples/in-game-0.35.0/`).
- **Minor deviations:** the attention twinkle's moments (gift, trip, request, guide) follow one rule: a general attention sound. Picks made before the sound groups were settled (fizzle, spark shot) were redone under the groups. New sound events `fairy.attention`, `fairy.huff`; `fairy.revive` now starts the swell. Protocol stays "13".
- **New code:** `client/ClientSfx`, `devclient/GuideSoundCheck` (dev only); changes in `FairyCircleFeature` (`spacing()`, `circleChunk(seed, x, z, spacing)`, one circle per chunk), cave circle worldgen files (`spaced`, 8 tries in a spot chunk instead of a rarity filter), `HeartStoneBlockEntity` (`maxNatural()`), `FairyArch.fume`, `FairyLife`, `FairyMoonGift`, `FairyTrips.returned`, `FairyRequests`, `FairyGuideItem`, `Config`.

### 0.34.0 (2026-12-09): the fairy guidebook, and another try after you move

**Change**.
- **A Fairy's Guide to Fairies:** a new book, written as if by a fairy (Pipwhistle) who adores fairies. It covers befriending, the jar, treats and the pouch, moods, happiness and sparkle, traits, the menu and keys, all five trees, fighting style and arch enemy, trips, helpers, pranks, the bond, wild fairies, circles, the house, grave watch and the fairy words (76 pages). The first time you step into a fairy circle's safe area, a circle fairy gives it to you (once per player, kept through death). Lost it? A book and a Fairy Treat craft another. Use it to read it in the normal book screen. The pages are language keys read when you open it, so every copy always shows the guide for the version you run, and the title page names that version. Setting `wild.guideFromCircle` (true).
- **Fetch retry:** an item she couldn't reach (left alone for a minute since 0.33.0) is tried again as soon as you've moved 8 blocks from where you stood when she gave up, since a new spot may open a way. Standing still keeps the minute, so the fly-back-and-forth loop can't come back. The debug log says "gives up on … for a minute or until you move 8 blocks".

- **How the guide is kept up to date:** its text lives in `tools/guide/guide_en.txt`; `tools/build_guide_lang.py` lays it out on book pages exactly the way the book wraps text (the real font widths, 114 px, 14 lines) and writes the page keys; `tools/check_guide_pages.py` checks every page fits. It's updated with every feature change from now on.
- **Minor deviations:** the craft recipe for a replacement copy wasn't asked for, but without it a lost book would be gone for good; the book uses the vanilla book screen rather than a custom one (no extra code to break on updates); the pages are written in plain ASCII so every letter's width is known.
- **New code:** `item/FairyGuideItem` (with `giveOnce`), `client/ClientGuide`; attachment `got_guide`; changes in `FairyEntity` (the give-up record keeps where you stood), `HeartStoneBlockEntity.notice`, `ClientTooltips`, `Config`. New item texture from `tools/make_item_textures.py`. Two new tests, and the unreachable-item test checks the retry. Protocol stays "13".

### 0.33.1 (2026-12-09): all fairy keys on Y

**Change**.
- **Keys:** **Shift+Y** opens the fairy menu (it had no key before) and **Ctrl+Y** starts a Big job (was Shift+Y). Y still stops everything. The Big job texts in the menu now say Ctrl+Y. A game that has already saved its keys keeps the old ones: press **Reset** on the three Fairy Companion keys under Controls.
- **Tools:** `tools/render_fairy_sounds.py` renders the fairy-only listening samples (chime, bell and amethyst only, pitch only upward).
- **Minor deviation:** none. Protocol stays "13"; nothing saved changes.

### 0.33.0 (2026-12-09): the items put on hold, and fixes from the 0.32.1 play-test

**Change**.
- **Seasoned hunter (T4):** after 25 wins over her arch enemy (at most one counted every 30 s), she becomes a seasoned hunter of it: a chat message, a chime, her pokes hit it 25% harder, and she may pick a new arch enemy once, at any Combat tier and without the day's wait. Picking a new one starts the count again. Setting `combat.archSeasonedWins` (25; 0 = off).
- **Planting from Companion 2:** saplings, small flowers and seeds lying still near you (8 blocks, more from Companion 3) are planted where they can grow; seeds only grow on farmland. Half of them are left for her and the other half brought to you, as with saplings before. Before, only saplings, from Companion 3. New ability "Planting" (switch it off in Toggles); farm help no longer lists saplings.
- **Don't fetch, in the Find tab:** the search now also lists items, for everyone (no Explorer needed). An item row has **Don't fetch** (or **Fetch again** if it's on the list already); it's the same list as the Fetch tab. Items come after biomes, buildings and blocks so they don't crowd them out.
- **Thistledown throw from Combat 4:** she lifts the monster until it's a block above anything around it (tree tops; at most 4 s), then throws it 3 to 5 blocks away from you, over a drop of 4 or more blocks if there is one that way. Never back toward you, never a boss.
- **Swarm with real wild fairies:** 12 wild fairies come (`combat.swarmSpirits`, now 1 to 16, default 12; it was 16 spirit lights). While they swarm they can't be hurt, caught or befriended and are never saved. Afterwards 1 or 2 stay as ordinary wild fairies you can befriend (only where wild fairies are on); the others flutter up and vanish.
- **Snack pouch:** sneak + right-click her with a treat (flower, berry, sweets, fruit, seeds) to put it in her pouch: 3 kinds, up to 16 each. When her sparkle drops under 40% or her happiness under 40 she nibbles one (at most every 30 s). The **Snack pouch** button on her Fairy tab shows what's in it and gives it all back.
- **Shun status effects:** breaking a natural heart stone now shows two effects with a countdown: **Fairy Wrath** (the minute wild fairies attack you) and **Shunned by Fairies** (the whole shun, 15 minutes by default). Hover them in your inventory for what they mean. Milk doesn't remove them, and they come back after death or logging in while the shun lasts.

**Fix**.
- **Mystical Agriculture seeds:** they're in the common seeds tag, so fairies wished for them, took them as treats, and 0.33.0 would have planted them. New setting `general.handsOff`: items fairies never plant, eat, wish for or take as treats (a mod id, an item id or `#tag`). Default: Mystical Agriculture, Mystical Agradditions, Mystical Customization and the new item tag `cubicdreams_fairy_companion:hands_off`. A favourite item that is now hands-off is picked again.
- **Fly-away-and-back loop:** the debug log showed her flying to an egg she couldn't reach, giving up after 6 s, coming back and trying again every few seconds. An item she can't reach is now left alone for a minute (the debug log says "gives up on … couldn't reach it").
- **Magelight:** when the spot at a monster's eyes is taken (often by a fairy's own light right beside you), its light goes just above or at its feet instead of not at all.
- **Tests:** two older tests that failed now and then are steadier (one re-scheduled itself in a way the test framework drops).

- **Minor deviations:** planting reaches 8 blocks at Companion 2 because the farm radius setting starts at tier 3; the pouch holds treats only (no honey bottles, which would leave a bottle); the swarm sound is unchanged until you've listened to the fairy-only samples; the shun icons were drawn by `tools/make_effect_icons.py`. The network protocol is now **"13"** (the menu carries her pouch), so 0.33.0 clients and servers only talk to 0.33.0.
- **New code:** `entity/FairyPouch`, `NewTests` (9 tests); changes in `FairyArch`, `FairyCombat`, `FairySwarm`, `WildFairyEntity`, `FairyTraining`, `FairyEntity`, `FairyExplorer`, `FairyWishes`, `FairyFavourite`, `FairyShun`, `effect/FairyEffects`, `client/FairyScreen`, `client/ClientTooltips`, `net/FairyActionPayload` (IGNORE, POUCH), `net/FairyMenuPayload`, `net/FairyNetwork`, `Config`, `FairyTree` (PLANTING). New settings: `combat.archSeasonedWins` (25), `general.handsOff` (list above); `combat.swarmSpirits` default 12, range 1 to 16.

### 0.32.1 (2026-12-09): fixes from the 0.30.0 play-test

**Fix**.
- **F1, raw text:** the four Forethought lines (heat, bubble gills, thistledown ready, fairy eyes) showed as `message.cubicdreams_fairy_companion.forethought_…`. They got three wordings in 0.29.0 but were still sent the old way; now `FairyVoice` picks one. A new test reads the mod's source and checks that every message key in it has text (or is a family that `FairyVoice` picks from), so this can't slip through again.
- **F2, giant mushroom piles:** growth dust (Companion 3) used bone meal on any plant it works on, mushrooms included, which turned the mushroom rings of circles into piles of giant mushrooms. It now only helps crops (modded ones too), melon and pumpkin stems, sweet berries and cocoa; never mushrooms, saplings, moss or grass, and nothing within a fairy circle.
- **F3, edge highlight:** the outline of a dangerous drop now follows the rim up and down a block and across short shallow stretches, up to 16 spots, so a long ravine edge is marked as a whole. Before, it stopped at the first step and often marked one block. A drop that ends in water still doesn't count (landing in water doesn't hurt).
- **F4, Big job rest:** one minute per started 4 blocks (1 to 4 blocks: 1 minute; 5 to 8: 2; and so on), at most 15 minutes. Before, always 15. New setting `companion.bigJobBlocksPerMinute` (4); `companion.bigJobCooldownMinutes` (15) is now the longest rest.
- **F5, "Ring" button:** now **Fairy ring**, with the tooltip "Fairy ring: she teleports you there". It stays second, after Guide or Find; the button is a little wider.
- **F6, circles close together:** surface circles now keep apart. The world is cut into regions of 12 by 12 chunks, each with one chunk (picked from the world seed) where a circle may appear, so two are always at least 7 chunks (about 110 blocks) apart. That replaced the 1-in-128 chance per chunk, so they're about as common as before (1 in 144 chunks). Cave circles (dripstone, lush, amethyst) keep their old chance. Only new chunks are affected; circles already in a world stay.
- **Minor deviation:** none beyond the above. No network change (protocol stays "12"); 0.32.0 and 0.32.1 can connect, but use the same jar.
- **Code:** `FairyGuard` (Forethought), `FairyTraining.growable`/`restMinutes`, `FairyManager.dropEdge` (rewritten), `FairyCircleFeature` (`spaced`, `circleChunk`, test hook `spacingOff`), `client/FairyScreen` (button width), 8 placed-feature files (chance 1) and 3 cave configured features (`"spaced": false`), language file (6 lines changed). New tests in `FixTests` (6).

### 0.32.0 (2026-12-09): performance, claims and settings (creative sweep, build 4 of 4)

**Change**.
- **X1, cheaper block searches:** every search for blocks around you (explosives, lava, ripe crops, house decorations, the house's harvest) now skips 16×16×16 chunk sections whose block palette holds nothing it looks for, instead of checking every block. Same results, much less work in big bases and open air.
- **X1, land claims:** before a prank changes a block (door, rummage, candle, bell, note block, button, chest, flower pot) or dyes a sheep, the mod asks the game whether *you* could break that block, by posting the normal block-break event for you without breaking anything. Claim mods answer it: FTB Chunks (in ATM10) refuses it in someone else's claim, so she picks another block or plays no block prank. Your own and your team's claims allow it. `general.respectClaims` (on) switches it off.
- **X2, steadier tests:** the old tests that failed now and then (arch enemy, idle sniff, rummage and door pranks) no longer depend on chance. 7 full runs in a row passed.
- **X4, preset:** `general.preset` CALM, NORMAL (default) or CHAOTIC sets how lively fairies are: CALM pranks a third as often, chatters half as often and is half as curious; CHAOTIC pranks twice as often, chatters more (every 3 instead of 5 minutes) and is half again as curious. Only settings still at their default follow it, so a value you changed yourself always wins.
- **X5, alert colours:** a new client settings file, `config/cubicdreams_fairy_companion-client.toml`. `alerts.palette` DEFAULT (red monsters, yellow hazards, teal finds), COLORBLIND (the Okabe-Ito colours vermillion, yellow and sky blue, which stay apart with red-green colour blindness) or CUSTOM (`alerts.monster`, `alerts.hazard`, `alerts.find` as hex). It changes her alert flash, outlines, glowing monsters, floor marks, trail dots and the alert sparkles, for you only.
- **X6, fewer particles:** `effects.fewerParticles` in the same file gives you about a quarter of the mod's particles (sparkles, hearts, spell bursts, the fairies' own glitter, the heart stone's sparkles). Trail dots stay, twice as far apart; outlines, warnings and the wish bubble are unchanged. Other players keep their own amount.
- **Minor deviations:** X1 skips sections by their palette instead of spreading searches over several ticks, because that removes the work rather than delaying it; the claim check asks for *break* rights, which is stricter than a claim's separate "use blocks" setting (a door you may open in a friend's claim is still left alone); the default colours stay as they were and colour-blind colours are an option; the network protocol is now **"12"** (the client sends its display settings), so 0.32.0 clients and servers only talk to 0.32.0.
- **New code:** `entity/FairyScan`, `entity/FairyClaims`, `entity/FairyFx`, `data/AlertColors`, `ClientConfig`, `client/ClientPrefs`, `net/PrefsPayload`; 142 particle calls go through `FairyFx.particles`; changes in `Config`, `FairyManager`, `FairyGuard`, `FairyTraining`, `FairyPranks`, `FairyTrails`, `FairyEntity`, `WildFairyEntity`, `FairyHouseBlockEntity`, `HeartStoneBlockEntity`, `HeartStoneBlock`, `FairyBlessing`, `client/ClientHighlights`, `net/FairyNetwork`. No new language keys (2,679). New settings (defaults, nothing to edit by hand): server `general.preset` (NORMAL), `general.respectClaims` (true); client `alerts.palette` (DEFAULT), `alerts.monster` (E0574F), `alerts.hazard` (F2D64B), `alerts.find` (3FD0C0), `effects.fewerParticles` (false).

### 0.31.0 (2026-12-09): wild fairies, circles, house, combat (creative sweep, build 3 of 4)

**Change**. **T4 is not in this build:** its "no longer afraid" wording is still open, because the feared enemy is parked.
- **W1, wild traits:** every wild fairy has one of the five traits, shown in Jade and on her jar's tooltip, with one line on what it means. It changes befriending: **Shy** darts away from anyone sprinting within 6 blocks and won't take a gift for 5 s (she tells you why, at most every 30 s); **Bold** gives you 6 minutes a round instead of 5; **Cheeky** has one trick wish on one list (never her love): give it and she giggles, drops it at your feet and takes it off the list, no wrong gift counted, once per fairy; **Dreamy** once, halfway through a round, forgets her wish and asks for a new group with a fresh clock (her love moves along if it was on the forgotten list, and the forgotten round doesn't count as a round); **Diligent** shows her wishes in the bubble one at a time, one more every 30 s (wishes she hasn't shown yet still count). She keeps her trait when she becomes yours. Jars from before 0.31.0 have no trait; she gets one when let out.
- **W2, full-moon dance:** on a full-moon night, the fairies of a **natural** circle with 3 or more residents dance in a ring 2.5 blocks round the stone. Stand 1 to 10 blocks outside the ring for 30 s, without stepping in, and you get a **night blessing**: Fairy Night Vision and Fairy Featherfall for 5 minutes, and +5 standing. Stepping into the ring spoils it for that night. Once a night per player. When 4 or more dance, one in four times (`wild.moonDanceBefriendChance`) one of the dancers befriends you too.
- **W3, circle standing:** each circle remembers each player (0 to 100): stranger, welcome from 20, friend from 50, beloved from 80. Gains: +2 per monster you kill within the sanctuary plus 8 blocks, +1 per flower you plant within it plus 6, +5 per Fairy Treat used on the stone; together at most 15 a day. Helping a fairy (+10) and the dance (+5) don't count toward the cap. Breaking a block next to the stone costs 15; breaking a natural stone wipes it. What it gives: 1 block more sanctuary per level (for you, and no monster spawns in the largest), refilling 50% faster per level, happiness twice as often from friend, a greeting (the residents fly over) and once a day a small gift at the stone from friend (glowstone, amethyst, berries, honeycomb, petals or a feather; beloved: sometimes a Fairy Treat or a bottle o' enchanting). Use the stone with an empty hand to hear where you stand.
- **W4, fairy in trouble:** about once every 20 minutes near a circle (5% a minute per circle with a player within 48 blocks; each player asked at most every 20 minutes; one at a time per circle), a fairy asks for help: find her glowing **keepsake** 8 to 16 blocks from the stone and give it back; cut her friend out of a **cobweb** 6 to 12 blocks from the stone; or **walk a lost fairy home** (she follows you; within 5 blocks of the stone she moves in). Each pays a Fairy Treat, 2 to 4 glowstone dust or amethyst shards, 5 to 10 experience and +10 standing. 5 minutes to do it; if time runs out, the keepsake on the ground and the cobweb are removed and a lost fairy flies off.
- **W5, house chores:** with a chest (or barrel or similar, not a furnace) right beside or under the house, the parked fairies shown at the house do one chore every 30 s within 8 blocks: harvest a ripe crop and replant it, pick up something that has lain on the ground for over 10 s, or feed a pair of animals of one kind with food from the chest so they breed (only while fewer than 12 of that kind are around). What they gather goes in the chest with one paper "Note from Your Fairies" that lists today's chores.
- **W6, decorations:** five kinds of decoration within 6 blocks of the house make it cosier: flowers, potted plants or saplings; lanterns, candles, glowstone, sea lanterns or shroomlights; bookshelves or lecterns; carpet or wool; banners. Each kind adds 20% to parked fairies' refill (2× becomes up to 3×) and half a point of happiness a minute. A line when it gets cosier. No new art.
- **T1, follow-up spark:** your critical hit on a monster is followed half a second later by a spark from the fairy out who knows Sting (Combat 3): 60% of a spark's damage for half its sparkle, at most every 2 s. The half second lets your own hit land first.
- **T2, Swarm gathers:** the spirits spin in a ring 3 blocks above you for 1.5 s, then dive in fast together; the Swarm lasts 1.5 s longer. The daze still happens at once.
- **T3, elytra:** while you fly with an elytra, your fairies fly in a V behind you (rows of two). With Hazards 2, once a minute a fairy gives you a push along your view when you're gliding slowly (below 0.9 blocks a tick), with sparkles and her "wee".
- **T5, Focus visible:** a fairy in Focus glows with a slow, deep pulse (about 4 s a beat) and has no idle chatter, likes or weather lines; warnings and reactions still come.
- **Test fix (X2, started early):** in tests a circle only draws in wild fairies within 8 blocks (`HeartStoneBlockEntity.DRAW_RANGE`, 32 in play), and circle tests only clear their own fairies. Before, a circle in one test could take or remove another test's wild fairy.
- **Minor deviations:** a config switch for each feature; the dance also gives +5 standing; the cobweb hangs at head height so it's easy to see; Bold's round is 20% longer than `wild.roundMinutes` (6 of 5 by default).
- **New code:** `entity/FairyRequests`, `entity/FairyFlight`; changes in `WildFairyEntity`, `HeartStoneBlockEntity`, `HeartStoneBlock`, `FairyHouseBlockEntity`, `FairyHouse`, `FairyCombat`, `FairySwarm`, `FairyEntity`, `FairyChatter`, `FairyBond`, `FairyManager`, `FairyJarItem`, `compat/JadeLink`, `client/FairyRenderer`, `Config`. Language file 2,611 → 2,679 keys. New config settings (all with defaults; nothing to edit by hand): `wild.traits`, `wild.moonDance`, `wild.circleStanding`, `wild.circleRequests`, `house.chores`, `house.decorations`, `combat.critSpark`, `combat.swarmGather`, `companion.elytraFormation`, `hazards.elytraBoost`, `companion.focusVisible` (all true), `wild.moonDanceBefriendChance` (0.25), `wild.circleRequestChance` (0.05). No network change (protocol stays "11").

### 0.30.0 (2026-12-08): pranks and bond (creative sweep, build 2 of 4)

**Change**.
- **P1, hotbar shuffle** (grumpy): swaps two hotbar items, never the one in your hand and never in a fight (a monster after you, low health). Caught: both go back.
- **P2, flower pot** (happy, home): plants a small flower (any potted flower in `#minecraft:small_flowers`) in an empty pot within 8 blocks. Not with `general.noGrief` and mob griefing off.
- **P3, hide-and-seek** (happy): she vanishes and pops up 8 to 14 blocks away, just above the ground near your height; she giggles every 3.5 s, more often as you get close (every 2.2 s within 10 blocks, 1.2 s within 6). Look at her from 4 blocks or closer to find her: +10 happiness and a diary entry. Y makes her give up (not a "catch"). Ends after 2 minutes, or when you go more than 24 blocks away. Never under a roof (caves) or near danger: not with a monster within 10 blocks or one after you, under 60% health, or in a fight; she pops out at once if danger comes. Her light goes out while she hides.
- **P4, copycat** (happy): for 20 s she hovers in front of you at eye height, dips when you sneak and hops when you jump.
- **P5, sheep dye** (happy, home): dyes the nearest white sheep within 10 blocks a random colour. Caught: white again. Not with `general.noGrief` and mob griefing off.
- **P6, chest shuffle** (grumpy, home): swaps 2 or 3 slots in a chest or barrel within 6 blocks (never trapped or Lootr chests or `never_touch`). Caught, or a Tidy fairy later, puts them back, as long as nobody changed those slots since.
- **P7, hints:** after a random grumpy prank, while she's below 50 happiness, she says why 3 s later, at most every 5 minutes: a broken heart stone (or the shun), iron (2 pieces or more), no petting for 30 minutes, otherwise treats. 4 lines each.
- **E1:** `training.disabledPranks` switches single pranks off by name.
- **B1, milestones** at 7, 30, 100 and 365 Minecraft days together (the same count as her "days together" memory): a chat message, a line, hearts, **+1 skill point each** and a diary entry. A fairy already past one gets it (and its point) the first minute 0.30.0 runs. "Friends for N days" on the Fairy tab. The tune waits for the sound build.
- **B2, likes:** each fairy has a favourite kind of place (12: forests, flower forests, plains, jungles, swamps, taiga, savanna, beaches, mountains, snowy places, lush caves, mushroom fields, by the common biome tags), a favourite time of day (morning, day, dusk, night) and one gross mob (zombie, spider, slime, silverfish, drowned, cave spider, magma cube, phantom, endermite or husk), fixed by her id. +1 happiness a minute in each favourite, a line now and then (at most every 20 minutes), "ew" within 8 blocks of the gross mob (at most every 5 minutes). Hover "Friends for N days" on the Fairy tab to see them.
- **B3, diary:** she writes down how you met (or when she started), milestones, bosses beaten, your deaths, dreams, special dates, best friends and rivals, and hide-and-seek wins (last 60 entries, the first one kept). **Copy diary** on the Fairy tab turns a book and quill from your inventory into a written book. The text is written out in full, so the book stays readable without the mod.
- **B4, best friends and rivals:** two fairies out together for 60 minutes become best friends or friendly rivals by their traits (rivals: two Bold, two Cheeky, Cheeky with Diligent, Bold with Dreamy; everyone else gets along). At most one of each per fairy. Best friends fly an 8 s loop together and talk to each other first; rivals race to an item lying near you (they leave it for you), the winner gloats, and they tease each other. Every 4 to 8 minutes one of these moments.
- **B5, dreams:** after you sleep through the night, a fairy out tells you her dream 5 s later: 12 dreams, and one time in three one about where you met or a boss you beat together. It goes in her diary.
- **B6, weather moods:** each trait reacts to rain, thunder and snow once per spell, with its own 3 lines, and happiness moves by 1 at most (rain: Dreamy +1, Diligent −1; thunder: Bold +1, Shy −1; snow: Cheeky and Dreamy +1, Diligent −1). A Dreamy fairy loves rain, so rain no longer costs her happiness; a Shy fairy stays twice as close in a thunderstorm.
- **B7, special dates** by the server's calendar: New Year (1 January), Halloween (31 October), midwinter (21 December) and the anniversary of the day you befriended her (from the second year on). Once per real day per fairy. Fairies from before 0.30.0 count from the day they first see 0.30.0.
- **Minor deviations:** a config switch for each bond feature (`bond.*`, all on); her light goes out while she's invisible (hide-and-seek and house naps), so it can't give her away; the network protocol is now "11" (the menu sends the bond line).
- **New code:** `entity/FairyPranks`, `entity/FairyBond`, `entity/FairyDiary`, `entity/FairyPals`; changes in `FairyTraining`, `FairyChatter`, `FairyManager`, `FairyMemories`, `FairyEntity`, `Config`, `net/FairyMenuPayload`, `net/FairyActionPayload` (DIARY 31), `net/FairyNetwork`, `client/FairyScreen`. Language file 2,371 → 2,611 keys. New config settings (all with defaults; nothing to edit by hand): `training.disabledPranks` ([]), `bond.milestones`, `bond.likes`, `bond.diary`, `bond.pals`, `bond.dreams`, `bond.weatherMoods`, `bond.specialDates` (all true).

### 0.29.0 (2026-12-08): her voice (creative sweep, build 1 of 4)

**Change**.
- **V1, three wordings:** every narrated or spoken message has 3 wordings (the first is the old one). Warnings have a calm set and an urgent set, urgent when the danger is close (see How it works). Why: speech should be natural and not repeat. Deviation, kept small: plain menu and command feedback ("Point at a block first", cooldown notes) keeps one wording, because varying instructions makes them harder to read.
- **V3, trait voices:** Cheeky sassy, Shy kind, Bold blunt, Dreamy wistful and moody, Diligent earnest and bossy. Every warning, every greeting and her own messages have 3 wordings per trait; 15 chatter pools have 4 lines per trait. Rejected: a separate "attitude" on top of the trait (about 8,000 lines, thin and repetitive) and voicing all 50 jokes and idle lines per trait.
- **V2, places and moons:** 4 lines or more for every place, 9 new places (dark forest, deep dark, lush caves, badlands, savanna, beach, river, meadow, End islands), modded biomes by the common hot, cold, spooky, lush and magical tags, lines for all 8 moon phases, and the sunset now 12 000 to 13 500 ticks. Badlands and beaches have their own lines instead of the desert's and the sea's.
- **V4, conversations:** 20 scripted talks of 2 to 4 lines between two fairies, at most one per 10 minutes.
- **V5, memories:** where you met, days together, the last boss beaten together, how you last died (monster, fall, fire, drowning, other).
- **V6, advancements:** a line for each of the 117 vanilla advancements (tab roots left out), a naming cheer for the rest, at most one per 30 s.
- **V7, moments:** first sight of each kind of boss, the Swarm, after Rekindle, morning, home after a long trip, standing still 5 minutes. The 3 old morning comments joined the new morning pool.
- **V8, fairy words:** 16 words with fixed meanings (dictionary in the guide). The gibberish line "Fwee-lim tinka!" is now "Fweelim, tinka!" ("Hello, friend!").
- **Fix:** "Focus off" lines no longer end with a bracketed "(Focus off)"; the arch-enemy warning says "N blocks away" instead of "(N blocks)". Both broke the "no bracketed hints" rule.
- **Moved:** S1 to S5 (sounds) go to the end of the sweep, after 0.32.0; listening samples are ready in `sound-samples/0.29.0-listening/`.
- **Housekeeping (X7):** this README keeps the last 3 changelog entries; the full history is in `CHANGELOG.md` next to it.
- **New code:** `entity/FairyVoice` (message wordings), `entity/FairyMemories`, `entity/FairyMoments`. No new config settings; nothing to edit by hand.

### 0.28.0 (2026-12-08): befriending lists, jar timers, the Swarm, shunning, full-moon gift

**Change**.
- **Swarm:** fires on low health (below 60% with a monster after you), a crowd (6 or more within 8 blocks) or a boss after a random 5 to 20 s; the first two never wait. Also checked the moment you're hurt. Monsters within 24 blocks are dazed for 1 s (bosses too). Why: it should be a "Wow!" moment that comes when you need it, for example a Nightmare Stalker that crept up on you, without firing on every boss at once. The old "3 monsters" rule and the instant boss rule are gone. Rejected: a manual trigger.
- **Befriending:** 3 rounds, each showing exactly 5 named items from the group (one of each kind where it can); only those count. One love hidden in her lists. Gossip remembers only gifts that won a round and leaves them out of new lists. Per-round dislikes removed; anything off the list is handed back as a strike; iron still sends her off. 5 minutes a round, restarting each round (`wild.roundMinutes`, replaces `wild.tamingMinutes`). Why: with open groups you could almost always befriend a fairy with whatever you had; it should take a little hunting. Rejected: a rarity filter.
- **Fairy Jar timers:** 1 minute to release her for befriending, then 15 minutes when using the jar heals you fully (health, harmful effects, fire; not hunger), then she escapes with a poke and a complaint. Live tooltip clock and action-bar warnings. World time, so it also runs in chests. Why: befriending should happen where you found her ("fairies are impatient"), and the jar to stay useful. Rejected: limits on carrying a jar.
- **Shunned for breaking a natural heart stone:** 1 minute of hostile fairies (magic damage, at most 2 a second, never below 1 heart), 15 minutes with no befriending anywhere, every jar emptied, every circle pushing you out, your fairies upset and saying so. The stone crumbles into shards and dust. Crafted stones can be moved freely. Breaking a block next to a stone: 5 minutes of anger as before.
- **Fairy house:** keeps drawing wild fairies within 32 blocks but no longer boosts spawns (`wild.houseSpawnBoost` removed); heart stones keep both. Recipe takes any `c:mushrooms`.
- **Full-moon gift** (`personality.moonGifts`): once per full-moon night, one fairy brings a gift (her favourite 1 in 4, otherwise an uncommon 70% / rare 25% / epic 5% find from the area, iron left out, new-to-you items first). Why: an "anniversary gift" after 50 in-game days would take too long.
- **Treats:** sweets, fruit and berries, and seeds from the befriending groups work as treats for your own fairies.
- **Wording and tooltips:** "tame" became "befriend" in everything a player reads (language file, config comments, this README, the guide); internal code names and save keys stay as they were. New tooltips for the Fairy Treat, Heart Stone and Fairy House. Sorry line 5 is now "Sorry, sorry, sorry! Let me shake that off."
- **Fix:** a line when the last round is won (she had none). **Fix:** the fruit group now also takes `c:fruits` and `c:berries`; in ATM10 8.6 Pam's fruits are only in those tags, so cranberries and similar didn't count. **Fix:** this README's header and Purpose still named 0.24.0.
- **Small decisions:** the jar heal works for the whole 15 minutes, including the first minute; the word "catch" stays for bottling; jars from before 0.28.0 get a fresh clock when first ticked (their old taming data is ignored).
- **Test fix:** see How it was tested for the intermittent Tidy test.

### 0.27.0 (2026-12-08): her favourite thing, more crops

**Change**. Each has its own config switch, so it can be turned off without going back a version.
- **Her favourite thing** (`personality.favourites`): the item she loved while you tamed her stays her favourite. Older fairies get one, picked once from the taming groups by her id and saved. Giving it: +15 happiness, +25 sparkle, hearts and a line (3 wordings), at most every 10 minutes; in between she beams and you keep it. Shown on her Fairy tab and in Jade; 5 new chatter lines when you hold it near her. Why: it carries the taming into the friendship, gives you a reason to remember what she loved, and is a small way to cheer her up that isn't a dominant strategy (10-minute wait, the same +15 as a little more than three pets).
- **More crops** (`companion.moreCrops`): farm help also harvests nether wart, cocoa and sweet berry bushes. Why: the plan says "harvests and replants", and these three are the common vanilla crops that aren't `CropBlock`s, so she ignored them.
- **Fix found by the new tests:** a wild fairy you were taming could be pulled into another fairy's playdate (her taming paused and she left her spot). Fairies being tamed now skip playdates.
- **Test fixes:** two older tests cleared every wild fairy within 40 blocks, which could remove one a neighbouring test was taming; they now leave fairies being tamed alone. The personality soak test used a random trait (Diligent is half as curious, Shy perches more) and failed now and then; it now uses Bold.
- **Considered, not built:** loosening the Swarm (open item), a fairy "anniversary" gift, broader treat lists for your own fairies (could eat valuable items by accident).

### 0.26.2 (2026-12-08): sweep fixes

**Fixes** from a full sweep of the code, the plan, the README and the language file.
- **Crash:** with `house.perPlayer = 0`, placing a fairy house threw an error. Now it says houses are switched off.
- **Taming near iron:** while a fairy you're taming kept away from your iron, her taming clock, her pondering and her reactions ran on only 4 ticks in 5. Now only her movement changes.
- **Missing from the plan:** Combat 2 "warns earlier" (now 4 blocks more), Explorer 2 "guides faster, trail easier to see" (faster, bigger and denser sparkles).
- **Language:** older lines called the fairy "it"; all now say "she". Two lines still said "grant its wishes" (taming is gifts now). The Fairies tab letter A now reads "Away" (since 0.24.0 Rekindle no longer sends her to rest, so A only means a trip). Combat 1's description now mentions pokes.
- **README:** the trees table no longer says "in 0.14.0"; "Getting a fairy" no longer says "unchanged from 0.12.3".
- **Correction to 0.26.1:** the poke test's failures were not about difficulty (the zombie helper already sets Normal). The real cause: a fairy appears at a random spot up to about 2 blocks from your eyes, so now and then she started just beyond poking reach (4 blocks). The test now starts her beside the zombie and prints why if it fails. The mod itself was never wrong here: in play she flies over to the monster first.
- **Checked and fine:** every node description against the config numbers, the death order, the Rekindle cost, fetch and tidy, hazards, monster warnings, the wild fairy taming flow and its saving.

### 0.26.1 (2026-12-08): more sweets

**Fix**: sweets was the thinnest group in ATM10 (about 13 items), so a sweet wish was hard to fill.
- `likes/sweets` now also takes NeoForge's common food tags `c:foods/desserts`, `cake`, `cake_slice`, `cupcake`, `cheesecakes`, `pastries`, `chocolate` and `jams` (all optional). These are filled by the mods themselves, not a list kept here. In ATM10 8.6 they add the Herbs and Harvest cakes, pies, muffins, cookies and rolls and Create's chocolate bar: about 65 sweets in all.
- **Test fix:** the poke test now sets Normal difficulty itself; it failed twice when it happened to run before the tests that do (fairies don't fight in Peaceful).
- **Rejected:** `c:foods/pie` (also holds Herbs and Harvest's beef, chicken, lamb and pork pies) and `c:honeycombs` (Productive Bees adds ghostly and powdery combs to it); vanilla honeycomb was already in.

### 0.26.0 (2026-12-08): fairies mind iron

**Change.**
- Wild fairies (also circle fairies) keep 2 blocks plus 2 per iron piece you wear or hold away. A fairy you're taming does too and says so ("Take it off if you want me closer!", 3 wordings, at most every 30 s).
- Your own fairies: with 2+ iron pieces, happiness drops by 1 per 2 pieces a minute, never below 50 from iron alone; an iron grumble (8 new chatter lines) at most once every 10 minutes.
- Setting `wild.ironBothers` (true).

**Declined:** draining sparkle for iron. Sparkle is what she heals and fights with, and in ATM10 almost everyone wears iron early on, so it would weaken her exactly when needed.

### 0.25.2 (2026-12-08): hated things send her off

**Change:** she shows clearly what she dislikes before you give it, so giving it anyway (or iron) ends the taming at once. She pokes you for 1 damage, pushes you back and flies away from you, fast. Things of no interest and hand-me-downs share the three strikes instead (in 0.25.1, things of no interest were free and disliked items and iron were strikes). Her dislike and iron lines now say she pokes you and leaves.

### 0.25.1 (2026-12-08): taming follow-ups

- **Three strikes** shared by everything wrong: something she dislikes, iron, or a hand-me-down. She warns you before the last one. Replaces 0.25.0's one shared warning plus three separate offences. Setting `wild.wrongGifts` (3) replaces `wild.offences`.
- **She throws things:** something she dislikes she flings about 5 blocks away; a hand-me-down she tosses back at your feet; something of no interest she drops a block or two away (no strike); iron she won't touch (it stays in your hand).
- **Every taming line has 3 wordings**, and she asks dramatically: "I want something... SWEET!"
- Confirmed as built in 0.25.0: her love looks like any like while held; 3 rounds and 15 minutes; she names the group; a caught fairy can be carried in the bottle, a released one can't go back; gossip remembers 10 gifts and she looks bored at them; her love is any item of the liked group (lucky by design).

### 0.25.0 (2026-12-08): taming redesign ("path 1")

**What changed**
- **No dice.** Each round she likes one group and dislikes another; anything from the liked group wins the round. Her **love** (one item of the liked group) tames her at once.
- **She reacts to what you hold** (only you see it): cheer, sad puff, sneeze and backing away for iron, bored cloud for a hand-me-down, a poof for anything else.
- **Warnings:** something she dislikes, or iron, warns once, then she flies off. Iron no longer sends her off on the first try.
- **Fairies gossip:** your last 10 gifts are remembered; offering one offends her, three offences and she flies off. Something of no interest is simply handed back.
- **No re-bottling** once released. Jars from before 0.25.0 still resume.
- **Groups:** 8 instead of 5, adding colourful (dyes), soft (wool, carpets, feathers, string) and golden (vanilla's piglin-loved list); flowers now use vanilla's whole flower tag, sweets also NeoForge's cookie tag.
- **Lines** rewritten without bracketed numbers; she speaks in her own voice, including the last-chance warning.
- **Fairy Treat** wins a round once per taming.
- Settings: `wild.offences`, `wild.giftMemory` added; `wild.wrongGuesses`, `likeChance`, `surpriseChance` removed.

**What was tried or rejected:** dice odds (85/50/15, then 50/75/90): luck either decided the taming or never mattered, and a kit still worked. Wishes from what grows nearby: a probe on the ATM10 server found usually 4 to 9 kinds within 32 blocks (oceans 1), and releasing her in your garden would game it. Riddles and quizzes: set aside for now. Hand-written hint lists and name matching: too fragile as mods change. A secret favourite group and a "guess what she likes" version were built in between and replaced before release.

**Why:** taming should be a fun collecting game that isn't hard to win but has no dominant strategy (no "carry nine items and tame everything"), no unfair luck, and a fairy who talks naturally.

### 0.24.0 (2026-12-07): play-test round 3, warnings, combat, effects and taming as a game

**What changed**
- **Ledges and lava (Fix):** the warning outlines the whole edge (up to 8 blocks along it) or the whole lava pool (up to 16), not one block.
- **Warning colour (Fix):** she holds red while she's on a monster, yellow over a hazard and teal while pointing at a find, then fades back. Before, each was a short flash that faded even while she was still warning.
- **Where is it? (Change):** warnings say the direction from where you face ("Careful, lava to your right!", "Zombie to your left!", "Long drop ahead!"), and a trail of fairy dust in the alert colour runs from you to the danger or find (only you see it). A monster warning holds until you turn to look at it, at most 8 s (was 2.5 s).
- **Highlights (Fix):** `abilities.highlightSeconds` defaults to 30 (was 10), and finds get the dust trail too.
- **Pokes (Fix):** "pokes for tiny damage" was planned but never built. Now from Combat 1, free, every 2 s, 1 damage (+25% per tier), never below a quarter of the monster's health, no knockback. Meddle's push is stronger (1.6, was about 1.0) with a puff and a boop.
- **One effect per ability:** the single Fairy's Blessing icon is replaced by a visible fairy mark per effect, drawn as the vanilla icon inside a fairy frame. The Blessing effect stays registered (unused) so old worlds load.
- **Cave lights (Fix, a bug):** "Lights in the dark" checked the light where you stand, and her own glow (level 14) always lit that spot, so she never made a light. Now it checks the spots where a light would go, 6 to 10 blocks out and beyond her glow, on a wall, floor or ceiling you can see, at least 6 blocks apart. Still temporary (1 minute).
- **Rekindle (Change):** it never fails, and it always costs her: she's exhausted, sparkle 0 and not refilling for 30 minutes (15 with a house), so no spells and no second Rekindle. She stays out with you, so she can still guard a grave. Replaces "free revive with a 30-minute cooldown, then a sacrifice and an hour in the bottle".
- **Taming as a guessing game (Change):** replaces 0.23.0's wishes from nearby plants (no area scan any more). See How it works. New item **Fairy Treat**.
- **Fairy houses draw wild fairies (Change).**
- **Colours (Change):** the menu offers 10 hues in light, medium and deep, plus white and a violet-black (with a faint pale halo so she shows at night), instead of the 16 dye colours.

**Why:** the third play-test (on 0.21.0): some ledges caught and others not, one small outline, colour flicking back, "LAVA! ... where?", highlights gone too soon, no pokes, no cave lights, the Blessing bundle, a revive that was too easy to get twice, grey swatches that looked like a dim white fairy, and ideas for taming and the house.

**Decided:** hint groups rather than a blind pick of three items (with 3 wrong guesses allowed, a 1-in-3 guess per wish would make most fairies leave); 3 groups per fairy; iron makes her leave; the Fairy Treat recipe (sweet, flower, fruit) and its use on your own fairies; exhaustion instead of the bottle; the house as a lightweight lure; the 32-colour grid. **Decided while building:** pokes at Combat 1; pokes don't shove; one treat per craft; an exhausted fairy enjoys a Fairy Treat but stays exhausted, so the treat can't buy back Rekindle's cost; refused items are kept by you, pondered-and-rejected ones land on the ground; "iron" is matched by name as well as by tag. **Swarm: no bug found.** Its test passes. It needs Combat 5 and a big fight: a boss, 3 or more monsters targeting you, or you under half health with one targeting you, once per 10 minutes. With a fully trained fairy healing you and killing fast, that rarely happens. Not changed; loosening it would be a Change to agree first.

### 0.23.0 (2026-12-07): play-test round 2, fairy behaviour and taming

**What changed**
- **Taming redesign:** a released fairy makes 1 to 5 wishes (random per fairy). All but the last are things growing nearby that you can pick by hand, never repeated; the last is a treat (sugar, apple, bread, gold nugget; tag `wish_treats`), and so is any wish when nothing new grows nearby. Bottling her mid-taming keeps her progress, wish and time in the jar. Out of the jar she waits 15 minutes in total (jar time excluded), warns a minute before, then flies off wild. New settings `wild.wishesMin`, `wishesMax`, `tamingMinutes`; block tag `wish_plants`; four new messages. Fairies being tamed from older versions keep their progress and make 5 wishes.
- **Fetch to a chest first:** a Tidy fairy (Companion 4) takes what she fetches to a chest within 8 blocks of the item that already holds it, and brings you only what doesn't fit. On a server only near your home.
- **Saplings 50/50:** with a Farm help fairy out, half the dropped saplings (decided per item) are left 15 s for planting; the other half are fetched to you.
- **Longer idle activities:** each lasts 6 to 30 s (was 4 to 6), with repeating sounds (sniff boops, bee giggles, "wee" on rides, more splash and cat rounds). The pause between activities is unchanged.
- **Full moon:** wild fairies spawn 3 times as often on full-moon nights in the Overworld, and heart stones fill up that much faster (`wild.fullMoonBoost`).

**Why:** the second play-test. Taming always asked for the default flowers, which may not grow anywhere nearby in a modded world; wishes should fit the place, with some fairies easy and some harder, and a fairy you can take along. Fetch should use your chests; not every sapling should be planted; fairies hopped between activities too quickly. The full moon came from round 1.

**Decided:** nearby things over a fixed list, with the treat last; 1 to 5 wishes (7 felt tedious); an easy treat list (glowstone and honey are too hard early); 15 minutes total rather than per wish; the full-moon boost built in instead of a link to Enhanced Celestials, so that mod can be removed later; 6 to 30 s for activities, no "watching you" timer. **Decided while building:** an unripe berry bush or vine still counts (with its fruit), since you can pick it once it ripens; other plants that drop nothing by hand are skipped. **Rejected:** a 15 s wait for every sapling.

### 0.22.0 (2026-12-07): play-test round 1, wild fairies and fairy circles

**What changed**
- **Rings stay:** each mushroom of a mushroom ring gets a patch of podzol under it. Mushrooms can't live on grass in daylight, so most rings disappeared during world generation and players found only the stone. No ring piece is placed any more where it couldn't live.
- **Circles are rare:** surface circles 1 in 128 chunks per kind (was 48). Cave circles try once (they tried four times, which made clumps of three or four, and amethyst ones appeared under every biome): amethyst 1 in 64, dripstone and lush caves 1 in 32 (were 4 tries in 24).
- **Found busy:** a natural circle has 4 to 6 wild fairies the first time a player comes within 64 blocks, and holds up to 10 (built circles stay at 6). The sanctuary radius is capped at 10.
- **You see the sanctuary:** an action-bar line stepping in and out, faint edge sparkles for players inside, a puff (and now and then a chime) when a monster is pushed out.
- **Wild fairies are communal and rarer:** they spawn in groups of 2 to 5 (15% alone), about five times rarer. The group comes from the first fairy's spawn, so the spawn chance is rolled once per group (before, each fairy rolled 1 in 3, so groups mostly broke up into single fairies). New settings `wild.spawnChance`, `groupMin`, `groupMax`, `aloneChance`.

**Why:** the first play-test: circles too frequent and without rings, empty when found, and no sign of the sanctuary. Wild fairies should be rare and communal, and circles rarer still: a "wow" moment with a hoard of fairies.

**Decided while building:** podzol under mushrooms instead of dropping rings or reading the soil around the stone: it's two lines and keeps the look; a soil-reading ring would need its own rules for every modded soil. Up to 10 fairies at natural circles for the "hoard"; the rarity numbers are a second guess and live in the data pack. **Not done yet:** the full-moon boost and an optional link to a moon mod.

### 0.21.0 (2026-12-07): 1.0 stage 7, the final pass

**What changed**
- **Config:** removed 27 settings left over from 0.12 that the 1.0 trees no longer read (list under Config). One of them, the old `hazards.safeHavenCooldown`, was defined twice under the same name. Comments fixed where they described 0.12: spark shots instead of zaps, Thistledown at Combat 3, Meddle and Magelight at Combat 2, Air bubble at Hazards 2, morsels instead of snacks, `combat.enabled` no longer points at the removed `spells.zap`.
- **Fix:** coming back from a death with no grave watch, an Explorer fairy again says she can lead you back to where you fell (lost by mistake in 0.15.0).
- **Tags:** all documented in the README (`gifts_food`, `never_found` and the circle biome tags were missing). All tags the code names have files; none require another mod.
- **Language:** new test for keys built from names; 772 keys, none missing, none unused.

**Why:** stage 7 of the 1.0 plan.

**Decided while building:** removed the dead settings instead of wiring them back in, because the 1.0 trees replaced them with tiered settings and per-fairy switches (wiring them in would make two settings for one thing). Kept key names of settings that still work, even where the name is old (`spells.zapDamage` is the spark-shot damage), so nobody's changed values are reset. Version 0.21.0 rather than 1.0.0: 1.0.0 should be the build that has passed its play-test.

### 0.20.0 (2026-12-07): 1.0 stage 6, mod links

**What changed**
- **Jade** plugin (`compat/JadeLink`): trait, happiness and sparkle on a fairy's tooltip; the server adds the numbers so other players' fairies show them too.
- **JourneyMap** plugin (`src/compat/journeymap/.../JourneyMapLink`, client only): a waypoint group with your grave-watch spot, marked places and the last find. New packet `WaypointsPayload` (protocol "9" → "10"), server side `entity/FairyWaypoints`, client `client/ClientWaypoints`.
- **Tombstone:** grave watch moves to a Tombstone grave within 6 blocks of where you died.

**Why:** stage 6 of the 1.0 plan.

**Decided while building:** links only through public APIs and block ids, nothing from other mods is shipped. The JourneyMap API jar can't be shared (all rights reserved), so it's copied from the JourneyMap jar in your own pack and the link is left out when it's missing, instead of downloading it from a third-party maven. Jade comes from the Modrinth maven at the exact ATM10 version (its jar matches the pack's byte for byte). Waypoints are temporary and rebuilt from the server's list, so nothing is written into JourneyMap's own files. Chose the non-deprecated `journeymap.api.v2.common.JourneyMapPlugin` annotation. Waypoints for wild fairy circles were left out: the fairies don't know where circles are until you find one.

### 0.19.0 (2026-12-07): 1.0 stage 5 part 3, personality

**What changed**
- New `entity/FairyPersonality`: idle behaviours (sniff, bee, ride, splash, snowflakes, nap, cat, hum), playdates, house visits and bedtime. New fairy state PLAY with small scripted routines (`FairyEntity.Routine`, `play`); a routine can let her go further from you (house visits 40 blocks, bedtime 64) and she pops over if she's stuck for 3 s.
- Pranks split into happy and mean; new: hide behind you, tickle, bell, note block, steal a cookie, button (Tidy fairies resist), blow out candles and campfires, poke you awake at bedtime. Doors are now a mean prank.
- Wild fairies join playdates and may follow your fairy for a minute after.
- Fairies hidden inside the house aren't drawn.

**Why:** stage 5 of the 1.0 plan.

**Decided while building:** happy/mean split by happiness (60 and 40 as the edges, 80/20 odds); a blown-out candle relights itself after 40 to 60 s, like a door shuts itself; the cookie chase gives the cookie back after 30 s; waking you only one time in three and at most every 10 minutes; sleeping fairies glow instead of "z" particles; idle behaviours every 20 to 60 s, scaled by `personality.curiosity`; playdates rare (about one try a minute per fairy, then 4 to 6 minutes' wait).

### 0.18.0 (2026-12-07): 1.0 stage 5 part 2, chatter

**What changed**
- Chatter: 251 lines in the language file, shown floating above the fairy (new packet `ChatterPayload`, client `ClientChatter`, drawn in `FairyRenderer`). New `entity/FairyChatter`.
- Comments on the world, apologies, cheering you up and food gifts when hungry.
- 14 new lines for apologies (5), being caught (4) and cheering up (5).
- Switch **Chatter and comments** per fairy (Toggles → Always); settings `personality.chattiness`, `personality.chatterMinutes`; item tag `gifts_food`. Protocol "8" → "9".

**Why:** stage 5 of the 1.0 plan.

**Decided while building:** world comments float above her head like chatter instead of going in the action bar (one place for her words is clearer and keeps the action bar for warnings); the plan's chattiness levels: OFF = warnings only, IMPORTANT = also apologies and cheering up, CHATTY = everything; chatter every 5 to 10 minutes per fairy; mood lines 15% of the time when one fits; banter one time in ten with two fairies out; "Bored" means you haven't pressed anything for a minute.

### 0.17.0 (2026-12-07): 1.0 stage 5 part 1, small helpers and the fairy hop

**What changed**
- Fish-bite signal, shooing phantoms and arrow swatting for Guard fairies; the fairy hop; caught red-handed; sneezes at most about once a minute, with a switch. New `entity/FairyHelpers`, mixin accessor `FishingHookAccessor`, action HOP, settings `helpers.hopSparkle` and `companion.caughtMinutes`. Protocol "7" → "8".
- Toggles tab: a sixth page, **Always**, with the switches for fairy hop, fish bite, phantoms, grave watch, warnings and sneezes (they had none before). The grave watch and warnings switches are wired in: grave watch only happens if at least one fairy out has it on, warnings come from a fairy who has them on.
- A reliability of 1.0 now means every roll succeeds (it was capped at 99%).
- Tests: the heart-stone test removes its stone at the end. Both fixes stop the random test failures (see How it was tested).
- README fix for 0.16.0: Treasure hunter brings about 4 finds a trip at Explorer 2 and about 6 at tier 5, not "a chain of about 10" as the 0.16.0 README said.

**Why:** stage 5 of the 1.0 plan, split in parts so each can be checked.

**Decided while building:** the sneeze switch is per fairy like every other switch (the plan said per player; switching it off on each fairy does the same); a hop resets fall distance (otherwise a hop before landing would still hurt, which feels broken); swat chance 25% / 35% and cooldown 4 s / 3 s per fairy plus half a second between any two swats; caught counts from the moment a prank starts until 8 s later; phantoms: glow within 24 blocks, push within 12, two a second.

### 0.16.0 (2026-12-07): 1.0 stage 4a, Treasure hunter and Fetch

**What changed**
- Treasure hunter (Explorer 2) and Fetch (Explorer 5) as trips from the Find tab. New `entity/FairyTrips`, action TRIP, three `trips.*` settings, item tag `never_found`, 28 language lines. Protocol "6" → "7".
- Right-clicking a fairy with an empty hand takes her finds before petting her.
- Tree node descriptions for Explorer 2 and 5 no longer say "comes in a later update".

**Why:** stage 4a of the 1.0 plan.

**Decided while building:** finds are rolled when she leaves (so a trip can't be farmed by moving before she's back) and stored on her; rarity uses Minecraft's own item rarity, falling back to the next lower one when the area has none; ATM metals (`allthemodium` namespace) are left to Fetch because Treasure hunter would hand them out too easily; Fetch's three outcomes (more, the same one, lost) are an even one-in-five roll each for 2, 3, 4, 1 or 0 items; Nether star and dragon egg are always refused.

### 0.15.0 (2026-12-07): 1.0 stage 4, wild fairies, circles, the house and grave watch

**What changed**
- Wild fairies: menace to monsters (glow, nudge, poke never below 25%, short lure; bosses left alone), harmless mischief with players, rare door and container peeking that is always put back.
- Fairy Heart Stone block, natural fairy circles in 11 kinds by biome, built circles, residents, sanctuary, anger.
- Fairy House block: one per player, parked fairies shown as stand-ins, home recovery, home guard with lure and warnings.
- Grave watch with sparkle trail, reunion and the 5-minute welcome back. The death-recovery hooks already existed and now work.
- New textures from `tools/make_block_textures.py`; recipes for both blocks; world data file `cubicdreams_fairy_companion_world.dat`. Protocol "5" → "6".

**Why:** stage 4 of the 1.0 plan.

**Decided while building:** stand-ins (house, grave) reuse the wild fairy with a role instead of a new creature; houses and grave spots are saved as world data, not on the player; the desert ring is dead bushes only (cacti next to each other break); the swamp ring is blue orchids on land and lily pads on water; breaking anything within 4 blocks of a heart stone counts as breaking the ring (no ring shapes to recognise); circles spawn fairies only while a player is within 64 blocks; recipes: heart stone = Fairy Jar + 4 amethyst shards + 4 glowstone dust, house = red mushroom + 4 planks + heart stone + wooden door.

### 0.14.0 (2026-12-07): 1.0 stage 3, the combat rework

**What changed**
- **Per-monster routine**: warn, light up, mark, one debuff, then attack or hop, as far as her tier allows. One step every half second. The outline builds up monster by monster; spectral vision (every monster outlined at once) is gone.
- **Hex** puts one debuff per cast on one monster (slowness, weakness, new **Brittle**), instead of slowness and weakness on every marked monster at once.
- **Fighting styles** now do something (Guard, Hunter, Trickster; see How it works).
- **Teamwork** by Combat tier: untrained fairies may chase the same monster; from 3 they split; from 4 they pile on big threats and a spark hits harder on a monster another fairy marked.
- **Arch enemy**: random at befriending, sensing 24 to 64 blocks with a direction, glow and first target from 3, harder and faster sparks and changing it from 4, Swarm's first target at 5, +20 happiness on a kill (once per 5 min, +3 between).
- **Swarm** is now the Combat ultimate: about 16 spirit fairies for 6 s, 10 min cooldown, no sparkle. Wild Magic keeps Glamour and Whisked away; the old "fairy ring" spell is now the **Bramble ring** (it pushes and slows, as before).
- Fairy tab: "Hates: …" button; Big job status moved up. Network protocol "4" → "5". Brittle icon generated by `tools/make_effect_icons.py`.

**Why:** stage 3 of the 1.0 plan.

**Decided while building:** Guard is the default style and keeps the 0.13 behaviour for calm monsters (an earlier try that made a Guard ignore calm monsters more than 5 blocks away also stopped the default fairy marking them, so it was dropped); arch enemy is changed by looking at a monster rather than typing a name; Swarm spirits are particles, not entities; Swarm casts itself when a fight is big (the plan didn't say how it starts); the sparkle reserve for Wild Magic had already gone in 0.13.0, now its leftover code is removed too.

### 0.13.0 (2026-12-06): 1.0 stages 1 and 2, individual fairies and the five new trees

**What changed**
- Every fairy out (up to 5) is her own companion with her own trees, sparkle, happiness and cooldowns; leaders and helpers are gone. Roster status letters F/O/R/A/H.
- New trees: Companion (was Training), Healing and protection, Hazards, Combat (new tier mapping and ranges 4/8/12/16/24), Explorer. Reliability 50 to 90%. Reset button, once an hour per fairy.
- Companion: Focus, Farm help (harvest, shear, milk, saplings, growth dust), Helping hand (extra drops, crafting enchantments), door closing, Big job on Shift+Y, prank rates from tier and happiness, no mean pranks when trained and happy, hiding at 0% happiness and coaxing with the bottle.
- Healing: Dewdrop, Balm, Ward (Steady), Heartsong group heal, Bloom, Rekindle with Ethereal and the sacrifice.
- Hazards: lights in the dark, Featherfall and Air, Watchful morsels and TNT, Forethought, Safe haven.
- Explorer: biome, structure and Sight searches with reach by tier; the Fairy ring to places, biomes and structures.
- Fairy's Blessing: one icon for everything a fairy gives you, with three new generated icons (Blessing, Steady, Ethereal) and a client mixin that hides the effects inside it.
- Menu: Focus, Style, Big job status, Reset, Ring and Show buttons. Language file reworked (411 keys; fairies are "she", the Fairy Bottle is a bottle).
- Network protocol "3" → "4".

**Why:** this is the 1.0 plan, built in the suggested order; stages 1 and 2 first so the trees can be play-tested early.

**Decided while building**: XP-orb gathering dropped (not in the new Companion tree); Helping hand never adds the block's own item; Big job skips block entities; a fizzled Fairy ring costs no cooldown; chores refused below 25% happiness; the 0.7.0 save conversion kept while 0.12.x trees reset.

**Removed:** the Errand (comes back as Treasure hunter and Fetch in stage 4a), duty, Luck, night vision as its own switch (now part of Forethought), and their config settings.

### 0.12.3 (2026-12-06): roaming wild fairies, TNT warning, work everywhere

- **Wild fairies really roam now.** They sat still because the move control only pushes for one tick each time it's given a target, and vanilla air movement for a mob without wings is tiny. The roaming code from 0.11.0 picked a target every few seconds and was never repeated. Now the target is asked for every tick until reached, and wild fairies fly like the companion (their own `travel`), at a gentle drift (flying speed 0.15). The 0.11.0 tests didn't catch it because none measured movement; a new one does.
- **A hurt player within 6 blocks draws a wild fairy in**, so roaming doesn't carry it away before it can heal them (the healing test caught that).
- **TNT is a hazard.** Within 8 blocks it stays outlined in the hazard yellow while you're near, and the first time the fairy sees new TNT it says "Careful, TNT here!" and flies over. Spots are forgotten 24 blocks away. Packs can add other explosive blocks to the `cubicdreams_fairy_companion:explosives` block tag.
- **Fairies work everywhere by default.** Harvesting and growth dust used to stop where the `mobGriefing` rule (or a protection mod using it) said no. Now that check only applies with the new `general.noGrief` setting on (off by default), as asked.

### 0.12.2 (2026-12-06): debug log

- **New `debug.log` setting** (off by default): writes what the fairy decides and why to `logs/latest.log`, in lines starting with `[FairyDebug]`. Asked for so play-test logs can show why the fairy did or skipped something; before, the mod logged almost nothing. Details under Usage. Players appear only as a short tag, never by name; each identical line is written at most once every 5 seconds.
- Spells are named by their source line (for example `FairySpells.java:97`), because most spells are cast from one shared method. Naming each spell would mean touching all 19 call sites; rejected as not worth it for a debugging aid.
- **Test fix:** the 0.12.1 fix for `sparkleRefillsEverySecond` didn't take: it set the trait before the fairy existed. It's now set after summoning.

### 0.12.1 (2026-12-06): fetching from water

- **Fetch picks items out of still water** (ponds, swamps). Before, it skipped every item in water, so in a swamp it seemed to fetch only now and then. Items in running water are still left alone, so item farms and water sorting lines aren't touched. Rule: the item's water block (or the one just below it) must be a source block with no current.
- **Test fix:** `sparkleRefillsEverySecond` now uses a Diligent fairy. With a random Dreamy fairy it failed by day (Dreamy refills at 0.85 by day). The mod itself was fine.
- Play-test log check: the run with the red-then-purple outlines was on 0.11.0; 0.12.0 already makes every monster outline red.

### 0.12.0 (2026-12-06): third round of play-test notes

- **Branch icons** now say what the branch is: Training a book, Healing a golden apple, Hazards a lava bucket, Combat an iron sword, Explorer a compass. Combat was sweet berries, which didn't fit.
- **One outline colour for monsters: red.** Spectral vision outlined monsters purple while Mark and the warnings outlined them red, so a monster flipped red then purple every time the fairy picked it. Every monster outline now uses the alert red. Considered and rejected: red for monsters after you and purple for the rest, because the flipping would come back whenever a monster changes its mind about you.
- **Targeting:** the nearest monster that is after you now comes first. Before, the fairy stuck to its current monster until a Mark hop moved it, even with closer monsters after you. It keeps its current one only while that one is also after you and at most 3 blocks further than the nearest (so it doesn't flicker between two). Mark hops (touring monsters to outline them) now only happen while nothing is after you. Still first: a hissing creeper close by, then whatever hurt you in the last 5 seconds.
- **Not changed:** the "behind you" warning. It compares your look direction with the direction to the monster and warns only when it's behind you, beside you or out of sight, as intended.

### 0.11.0 (2026-12-06): second round of play-test notes
- **Why:** notes from the second run (still on 0.9.0) and on wild fairy spawns.
- **Cancel an errand:** the Find tab shows "Call back early" while it's away, and the Fairy Bottle does the same. It brings back the share of the bundle it found so far (half the time, half the bundle), and the rest time starts then.
- **Choose what an errand looks for:** a button next to "Send on errand" cycles through "anything" and each bundle in the errand list (`explorer.errandItems` in the config). It stays with that list rather than any item, so an errand can't fetch diamonds or netherite.
- **No Wild Magic seen:** it costs 25 sparkle, and in a fight the smaller combat spells (Thistledown, Meddle, Sting, Magelight) used the sparkle up first. While a monster is after you and Wild Magic is ready, they now leave enough for it.
- **No warning at a sunken lava pit:** lava was only looked for at your own level. It now also looks up to 4 blocks below you, but only where nothing solid is between you and the lava (lava under a floor isn't a danger). New test.
- **Wild fairies just sat there:** they only drifted about 4 blocks around their spawn spot. Now they roam: up to 10 blocks at a time, within 24 blocks of where they appeared. Fairies that spawn together stay together, swirling around the oldest of the group. A fairy that's wishing for your flowers still stays close to where you released it.
- **Spawn groups:** 1 to 3 everywhere, 2 to 4 in flower forests, meadows, cherry groves, sunflower plains and lush caves (was 1–2 and 1–3).

### 0.10.0 (2026-12-06): first play-test fixes
- **Why:** notes from the first 0.9.0 play-test.
- **Featherfall never triggered:** it waited for a falling speed the server never sees for players (the client moves the player). It now goes by fall distance only. The old test passed because it set that speed by hand; it no longer does.
- **Deep holes weren't pointed out**, only big chasm edges: the drop check looked at one line straight ahead and stopped at the first shallow spot. It now scans a fan up to 2.5 blocks ahead and a step to each side, and picks the closest drop of 8+ blocks, including one-block holes.
- **It stayed green while pointing at a monster:** it flashed red once, then faded. Now it stays red for as long as it's busy with a monster.
- **Boxes around monsters** replaced by the vanilla glowing outline (like Spectral arrows) in the fairy's alert colour, seen only by you. This needs two small mixins (see Dependencies). Block highlights keep their soft boxes.
- **Night vision switching on and off:** it decided "dark" by block light, which counts the fairy's own light, so it kept switching. It now decides "underground" by sky light only, renews before vanilla's 10-second flicker, and switches off cleanly 3 s after you leave the cave. It's still a separate switch in Toggles if you'd rather not have it.
- **Treasure sense never spoke up:** it was checked last, every 5 s, after fetching and dark spots, so in a busy cave it rarely got a turn. It now goes first and checks every 2 s. It also counts loot pots and any container with an unrolled vanilla loot table, and blocks in the new `cubicdreams_fairy_companion:treasure` tag (Supplementaries urns are in it).
- **Each fairy has its own menu page:** sneak + right-click a helper, or click a fairy in the Fairies tab. Name, colour, switches and learning go to that fairy.
- **Helpers join in visually:** they circle what the leader is busy with, sparkle at it, echo its spells and glow the same colour. They still don't cast.
- **Parked for later:** spoken lines ("Watch out, creeper!") with a voice synthesizer.

### 0.9.0 (2026-12-06): phases 2 to 5, the whole design
- **Why:** the 0.8.0 play-test notes. 0.9.0 builds every remaining phase of design 1.0.0 in one version, so the whole thing can be play-tested and tuned together instead of phase by phase.
- **Play-test fixes (from 0.8.0):**
  - Everything players need is in the menu now; commands are for testing. New **Places**, **Find**, **Fetch** and **Fairies** tabs; the old Behaviour tab is **Toggles**, grouped by branch. Each tab has a help line, and nodes that weren't built yet had a gold "coming soon" corner (none are left).
  - Rekindle has no cooldown: it just needs 50 sparkle (casting drains it all, so a second death soon after makes it sacrifice itself instead).
  - The hazard warning glows for as long as you're near the danger, not 3 seconds.
  - Slower when idle; a chat hint on the first summon; the bottle tooltip points at the menu.
- **Phase 2, Combat and Healing:** reach by tier (4 to 32 blocks), a priority for which monster matters (hissing creeper, what hurt you, the current one, a Mark hop, a chaser, the nearest; reordered in 0.12.0), Mark hops, Thistledown, Meddle (push, creeper fizzle, lure), Magelight (temporary light blocks on marked monsters, at most 4, always removed), Sting chains, spectral outlines, Wild Magic (Glamour, Fairy ring, Whisked away, Swarm); Petal ward pre-cast, Petal hearts, Heartsong, Kindred Glow for other players, Resistance II ward at Rekindle.
- **Phase 3, Training:** pranks (doors, rummaging, nibbling, poking) that are always undone or tidied; at home only on servers. On duty with sparkle drain and automatic rest; shearing, growth dust, XP orbs, Tidy, Devoted Luck.
- **Phase 4, Hazards and Explorer:** Featherfall, biome snacks, Ember veil, Air bubble, Antidote, Safe haven; the Find tab (biomes, ores, buildings, any block, spawners) with a sparkle trail or pointing, night vision in caves, the Errand, lost pets in Places.
- **Phase 5, fairies:** befriending by five flower wishes (a thought bubble shows the wish), wild fairies in every Overworld biome with biome colours, an empty bottle that explains, several fairies with the most trained leading and helpers boosting it, the Fairies tab, traits that matter, moonlight refill, gifts by happiness, the iron sneeze, joy after a death.
- **Found by testing and fixed:** a test FakePlayer ignores teleports (the Safe haven code now also moves the player directly, which is correct for real players too); Glamour took effect one check late; the "Healing and protection" branch button was cut off (short label, full name on hover); the "next point in" line showed after all points were earned; the wish icon rendered from behind (dark); wild fairies could wish for a **Wither Rose** (from `#minecraft:small_flowers`), so the wish list is now 12 common vanilla flowers.
- **Decided while building (open to change at the review):** the Fairy Bottle recipe stays (for lost bottles; an empty one only explains); pranks on servers only near your bed or a mark; helpers don't cast or prank; no PotionsMaster link; the node list stays in code, with tags for the lists.
- **Rejected:** checking FTB Chunks claims for pranks (an optional dependency for one feature; the home-area rule covers it); a separate thread or async search for buildings (the vanilla structure search isn't safe off the server thread).
- **Network:** protocol "3" (new Find results message, more menu actions). Client and server must match.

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



