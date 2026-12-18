# Skilling catalogue proof of concept

`SkillingActivity.entries(membersWorld)` supplies six skill activities and their generic timed and XP objectives. Pass the active RuneLite world's membership flag, and use the free pool when world access is unknown. The free pool excludes Agility and Fletching, and omits the members-only Crafting recipe. Generic objectives require a known base skill level from the active account's snapshot. Each recipe adds its own level gate. [Skill membership](https://oldschool.runescape.wiki/w/Skill)

Each objective unit has one provisional tier table shared by every skill and recipe. The roller skips disabled bands and labels the task with the tier containing the selected target.

| Unit | Easy | Medium | Hard | Elite |
|---|---:|---:|---:|---:|
| Minutes | 1–15 | 16–30 | 31–60 | 61–120 |
| XP | 1–16,000 | 16,001–40,000 | 40,001–90,000 | 90,001–180,000 |
| Items | 1–100 | 101–250 | 251–600 | 601–1,200 |

| Recipe objective | Minimum level | Single award |
|---|---:|---:|
| Craft green d'hide bodies | 63 Crafting, members world | 186 Crafting XP |
| Cook lobsters | 40 Cooking | 120 Cooking XP |

[Crafting recipe and membership](https://oldschool.runescape.wiki/w/Crafting/Experience_table) · [Green d'hide body recipe](https://oldschool.runescape.wiki/w/Green_d%27hide_body) · [Lobster recipe](https://oldschool.runescape.wiki/w/Lobster)

Keep steel platebody and unstrung willow longbow production outside the starter pool. Their per-item awards are 187.5 and 41.5 XP respectively, while RuneLite's `StatChanged.getXp()` returns an integer total. Generic Smithing and Fletching remain eligible. Woodcutting output and Agility lap objectives await reliable action-specific signals.

[Steel platebody recipe](https://oldschool.runescape.wiki/w/Steel_platebody) · [Willow longbow recipe](https://oldschool.runescape.wiki/w/Willow_longbow) · [RuneLite StatChanged API](https://github.com/runelite/runelite/blob/master/runelite-api/src/main/java/net/runelite/api/events/StatChanged.java)

## Runtime integration

- Use the skill's actual level from `Client.getRealSkillLevel` on the client thread. Capture it once the account is initialized, refresh it with active-account skill updates, and refresh before rolling. Switching worlds can change which catalogue entries are available.
- For XP objectives, the signal target is the RuneLite skill name. Seed a cumulative XP baseline from `Client.getSkillExperience` on acceptance, then compare successive `StatChanged.getXp()` totals for the assigned skill.
- For recipe objectives, resolve the signal target with `SkillingRecipe.find`. Snapshot the recipe's skill and XP threshold with the accepted session. Count one item only if one observed positive delta exactly matches the recipe award. Ignore duplicate or boost-only events and larger deltas even if they are exact multiples. Another action with the same skill and award can count under this agreed proxy.
- Before offering XP-tracked objectives live, bound the target by the XP remaining until the skill's 200 million cap. For exact-XP recipes, divide remaining XP by the full award per item and discard incomplete awards. Exclude bands with no reachable target. Timed objectives remain available at the XP cap. [Skill XP cap](https://oldschool.runescape.wiki/w/Skill)
- Clear the observation baseline on logout, world hop, or account change. On resume, seed it again from the active character's current total and continue from saved task progress. This avoids counting XP accrued while the session could not observe events.
- Time objective amounts are minutes. Keep the current elapsed-time design and resolve timer behavior offline when implementing sessions.

This PR supplies catalogue data and signal parameters for the existing roller. Live collection, session storage, and the player-facing roll control are subsequent integration steps.
