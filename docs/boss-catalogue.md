# Boss catalogue proof of concept

`BossActivity` supplies four kill-count definitions to the shared roller. Each definition requires a members world. Vorkath also requires verified completion of Dragon Slayer II.

| Encounter | Stable ID | Base tier |
| --- | --- | --- |
| [Scurrius](https://oldschool.runescape.wiki/w/Scurrius) | `boss.scurrius` | Easy |
| [Giant Mole](https://oldschool.runescape.wiki/w/Giant_Mole) | `boss.giant-mole` | Easy |
| [Sarachnis](https://oldschool.runescape.wiki/w/Sarachnis) | `boss.sarachnis` | Medium |
| [Vorkath](https://oldschool.runescape.wiki/w/Vorkath/Strategies) | `boss.vorkath` | Hard |

All bosses share these provisional kill-count bands. The roller skips disabled tiers and tiers below the selected boss's base tier. Scurrius and Vorkath both use 37–72 for a Hard task.

| Assignment tier | Kills |
| --- | --- |
| Easy | 1–15 |
| Medium | 16–36 |
| Hard | 37–72 |
| Elite | 73–120 |

Use the active character's login state and the current world's membership flag at roll time. Refresh these on login, world hop, and account change. To offer Vorkath after a quest is completed in the same session, refresh the state from the RuneLite quest API at the client boundary. An unknown quest state leaves Vorkath out of the roll. The Mole's spade and a way through Sarachnis's webs are supplies the player can bring. Combat levels and equipment recommendations are outside eligibility.

## Progress hookup

Each definition identifies a personal `BOSS_KILL_COUNT` signal by the stable encounter ID. The future session tracker should use a verified local player's count or a confirmed personal completion event. RuneLite's [Chat Commands implementation](https://github.com/runelite/runelite/blob/master/runelite-client/src/main/java/net/runelite/client/plugins/chatcommands/ChatCommandsPlugin.java) shows the client-visible kill-count message format. Map the verified name in each message to its stable ID. A boss dying nearby, a group total, or another player's message supplies no progress evidence.

Record the verified count at acceptance and advance progress from positive changes for that account and target. After a world hop or login, reestablish trustworthy observations before reconciling progress. Deduplicate repeated reports and handle missing or lower counters without inventing progress. This PR supplies definitions only. It does not register the catalogue in the live plugin or subscribe to progress events.

## Encounters awaiting access checks

| Encounter | What the runtime needs to verify |
| --- | --- |
| [Barrows](https://oldschool.runescape.wiki/w/Priest_in_Peril) | Priest in Peril and the Morytania access granted by Drezel after the quest. Verify the meaning of the available Priest in Peril dialogue state before using it as an access signal. Count successful chest clears. |
| [Zulrah](https://oldschool.runescape.wiki/w/Zulrah) | The required Regicide stage and the High Priestess's permission to board. A general quest status is insufficient for the partial quest unlock. |
| [Cerberus](https://oldschool.runescape.wiki/w/Cerberus) | Current Slayer level of at least 91 and valid access, normally a Hellhounds or Cerberus assignment. A future adapter should verify the active assignment's target and remaining count and handle the elite clue exception separately. |
| [Nex](https://oldschool.runescape.wiki/w/Nex) | The Frozen Door and Ancient Prison access. Verify the current entry conditions, including essence or its alternative, without treating a follower or group count as personal progress. |
| [Corrupted Gauntlet](https://oldschool.runescape.wiki/w/The_Gauntlet) | Song of the Elves and a regular Gauntlet clear. Verify the personal normal-mode counter for access and corrupted-mode clears for progress. |

Timed boss assignments also wait for a verified observation of the player's encounter participation.
