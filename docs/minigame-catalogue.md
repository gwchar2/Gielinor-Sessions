# Minigame catalogue

The first catalogue contains four members activities. The rolling and tracking layers use the stable activity ID in each completion signal. Game-event subscriptions and progress persistence belong to the session integration.

| Activity | Entry gates | Qualifying result | Candidate client source |
| --- | --- | --- | --- |
| Wintertodt | 50 Firemaking | Successful subdual credited by the game | Increase in `VarPlayerID.TOTAL_WINTERTODT_KILLS` |
| Tempoross | 35 Fishing | Successful subdual credited by the game | Increase in `VarPlayerID.TOTAL_TEMPOROSS_KILLS` |
| Guardians of the Rift | 27 Runecraft and Temple of the Eye complete | Successful rift closure credited by the game | Increase in `VarPlayerID.TOTAL_GOTR_KILLS` |
| Tithe Farm | 34 Farming | Reward points actually earned through fruit deposits | Positive change in `VarbitID.HOSIDIUS_TITHE_REWARDPOINTS` attributable to a fruit deposit |

The gameval names are available in the project's RuneLite API. Confirm their event timing and behavior during play before enabling live tracking. The logical sources for access gates are [Wintertodt](https://oldschool.runescape.wiki/w/Wintertodt), [Tempoross](https://oldschool.runescape.wiki/w/Tempoross), [Guardians of the Rift](https://oldschool.runescape.wiki/w/Guardians_of_the_Rift), and [Tithe Farm](https://oldschool.runescape.wiki/w/Tithe_Farm).

## Shared amount bands

All minigames use the same tier bands for a given measurement. These are starting values for playtesting.

| Measurement | Easy | Medium | Hard | Elite |
| --- | --- | --- | --- | --- |
| Rounds | 1–6 | 7–12 | 13–24 | 25–40 |
| Points | 1–20 | 21–60 | 61–120 | 121–200 |

Guardians of the Rift and Tithe Farm have a Medium base tier, so the roller excludes Easy for those activities. Disabled tiers leave gaps in the sampled targets, including when the player enables Easy and Hard together.

## Refresh and progress

- Evaluate membership from the active world and levels from the current character snapshot. Refresh Temple of the Eye status from the client before making a roll if the quest cache can have changed since login. Unknown character information leaves the activity ineligible.
- Establish the counter baseline only after accepting the assignment and confirming that the client has loaded the same account's data. Observe the named varp or varbit through the corresponding client event. Advance by successful increases for the assigned activity and ignore duplicates. On a world hop or account change, wait for fresh state and resume the saved progress with a new observation baseline. A loaded counter value alone cannot credit an increase.
- A Tithe Farm balance can decrease when spending rewards and can change during initialization. Count only increases tied to deposits while the player is in Tithe Farm. Observe the new balance after spends without reducing saved task progress. At the balance cap a deposit can award XP without awarding points, so it contributes zero points.
- Failed rounds, aborted rounds, and claiming saved rewards leave progress unchanged.

## Withheld modes

- **Pest Control, Novice** has an enforced base combat level of 40. Verify a novice-specific round identifier and rewarded win signal before enabling it. Commendations alone would leave mode and result attribution unresolved. [Pest Control](https://oldschool.runescape.wiki/w/Pest_Control)
- **Barbarian Assault, wave 10** requires tutorial completion and a team. Verify the applicable access state and a successful wave 10 outcome. RuneLite's Barbarian Assault plugin uses the reward widget as part of its wave completion detection. [Barbarian Assault](https://oldschool.runescape.wiki/w/Barbarian_Assault) · [RuneLite source](https://github.com/runelite/runelite/blob/master/runelite-client/src/main/java/net/runelite/client/plugins/barbarianassault/BarbarianAssaultPlugin.java)
- **Hallowed Sepulchre, floor 5** requires Sins of the Father and a boostable 87 Agility. Verify a floor-specific clear signal and decide how the roller represents temporary boosts. Entry and chest looting alone cannot establish that a player cleared the floor. [Hallowed Sepulchre](https://oldschool.runescape.wiki/w/Hallowed_Sepulchre)
