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

The panel's Bosses checkbox starts unchecked. Boss offers require a standard profile in a members world. Both rolling and accepting refresh Dragon Slayer II through the RuneLite quest API, so Vorkath can become eligible during the same session. An unknown quest state leaves Vorkath out of the roll. The Mole's spade and a way through Sarachnis's webs are supplies the player can bring. Combat levels and equipment recommendations are outside eligibility.

## Progress hookup

Each definition identifies a personal `BOSS_KILL_COUNT` signal by the stable encounter ID. `BossKillCounters` maps the target to one of the following [RuneLite gameval VarPlayers](https://github.com/runelite/runelite/blob/master/runelite-api/src/main/java/net/runelite/api/gameval/VarPlayerID.java). Read it on the client thread using [`Client.getServerVarpValue`](https://static.runelite.net/runelite-api/apidocs/net/runelite/api/Client.html#getServerVarpValue(int)).

| Encounter | Personal count |
| --- | --- |
| Scurrius | `TOTAL_RAT_BOSS_KILLS` |
| Giant Mole | `TOTAL_MOLE_KILLS` |
| Sarachnis | `TOTAL_SARACHNIS_KILLS` |
| Vorkath | `TOTAL_VORKATH_KILLS` |

The server's last value is distinct from the client's locally writable copy. A boss offer needs a verified count, and acceptance re-reads it for the active profile. A zero could be the default for a value the client has never received, so a boss may require one independent kill before the first task can roll. While a boss task is active, the plugin reads only its own counter once per game tick. A restored task establishes a fresh baseline before applying later increases, which excludes kills earned while logged out. Repeated or lower values cannot advance the task. A nearby NPC death, other players' kills, and chat display messages supply no progress evidence.

Independent packet evidence shows Scurrius's [personal varp rising at kill completion](https://clockworkrs.com/docs/content/bosses/scurrius/capture). Verify that each counter is populated across login/world hops and changes with the character's own kills in the RuneLite development client. A named VarPlayer alone does not establish that it is synchronized at all times. [RuneLite VarPlayer guide](https://github.com/runelite/wiki/blob/master/VarPlayers%2C-VarBits%2C-and-VarClients.md)

## Encounters awaiting access checks

| Encounter | What the runtime needs to verify |
| --- | --- |
| [Barrows](https://oldschool.runescape.wiki/w/Priest_in_Peril) | Priest in Peril and the Morytania access granted by Drezel after the quest. Verify the meaning of the available Priest in Peril dialogue state before using it as an access signal. Count successful chest clears. |
| [Zulrah](https://oldschool.runescape.wiki/w/Zulrah) | The required Regicide stage and the High Priestess's permission to board. A general quest status is insufficient for the partial quest unlock. |
| [Cerberus](https://oldschool.runescape.wiki/w/Cerberus) | Current Slayer level of at least 91 and valid access, normally a Hellhounds or Cerberus assignment. A future adapter should verify the active assignment's target and remaining count and handle the elite clue exception separately. |
| [Nex](https://oldschool.runescape.wiki/w/Nex) | The Frozen Door and Ancient Prison access. Verify the current entry conditions, including essence or its alternative, without treating a follower or group count as personal progress. |
| [Corrupted Gauntlet](https://oldschool.runescape.wiki/w/The_Gauntlet) | Song of the Elves and a regular Gauntlet clear. Verify the personal normal-mode counter for access and corrupted-mode clears for progress. |

Timed boss assignments also wait for a verified observation of the player's encounter participation.
