# Starter task catalogue

These are proposed plugin pools for bosses, minigames, and skilling. Before enabling an entry, confirm its unlocks, completion signal, and any limits on generated amounts. The activity or mode appears once at its base tier. A repeatable objective can support higher assignment tiers with larger targets. Each tier defines an exclusive lower bound and an inclusive upper bound. A method with a minimum target of five uses a lower bound of at least four.

## Catalogue structure

For the proof of concept, define boss encounters, minigame modes, and skills in Java enums, following the existing diary catalogue. Each entry supplies a stable ID, display name, task type, base tier, explicit requirement list, and supported objective definitions. Store the IDs as explicit values so enum names and display names can evolve. The roller reads the same entry and objective fields for every catalogue.

Each objective defines its completion format, signal, and any amount limits. It can also add requirements for a particular mode, recipe, or method. A combination can enter the pool only when the character meets all requirements from both the activity and the objective. An empty list means the entry has no applicable gate. An entry whose gates have not been verified remains outside the runnable pool.

Use the current diary requirement interface and its player-state checks as the starting point for a shared contract. Keep the existing diary catalogue compatible while adding requirement kinds as entries need them. Persist accepted assignments and progress as JSON using the stable catalogue IDs. The catalogue itself lives in Java for the proof of concept.

## Boss kills

| Proposed base tier | Encounters |
| --- | --- |
| Easy | Scurrius, Giant Mole |
| Medium | Sarachnis, Barrows |
| Hard | Vorkath, Zulrah, Cerberus |
| Elite | Nex, Corrupted Gauntlet |

Start with qualifying kills or clears. Barrows and Corrupted Gauntlet would count an encounter clear. Add timed objectives where we can tell when the player is doing the encounter. For each encounter, record the actual quest and area unlocks, skill gates such as Slayer or Sailing, and any required Slayer assignment. Suggested combat levels and stats are excluded from boss eligibility. Use the [shared kill-count bands](boss-catalogue.md) for all bosses. An encounter's base tier determines the lowest band it can roll.

[OSRS boss reference](https://oldschool.runescape.wiki/w/Bosses)

## Minigames

| Proposed base tier | Activity | Initial objective |
| --- | --- | --- |
| Easy | Pest Control, Novice | Win rounds |
| Easy | Wintertodt | Complete rounds |
| Easy | Tempoross | Complete rounds |
| Medium | Guardians of the Rift | Complete rounds |
| Medium | Tithe Farm | Earn points |
| Hard | Barbarian Assault | Complete wave 10 |
| Hard | Hallowed Sepulchre, floor 5 | Clear the named floor |

Set the base tier by the mode and what one completion takes. A longer assignment can fill the Elite pool if its estimated duration and quantity fit. List the enforced requirements for each minigame mode. These can include skill levels, quest unlocks, and a combat level where the game enforces one for entry. Keep modes under the same named minigame preference.

[OSRS minigame reference](https://oldschool.runescape.wiki/w/Minigames)

## Skilling

Roll the skill first. Within that skill, roll an eligible objective and any method it requires. The rolled amount determines the assignment tier within that objective's enabled bands. A method or recipe can have its own base tier and unlock requirements. The skill is the named activity for player preferences.

| Skill | Timed or XP objective | Specific output objective |
| --- | --- | --- |
| Crafting | Train Crafting or gain Crafting XP | Craft green d'hide bodies |
| Smithing | Train Smithing or gain Smithing XP | Smith steel platebodies |
| Cooking | Train Cooking or gain Cooking XP | Cook lobsters |
| Fletching | Train Fletching or gain Fletching XP | Fletch unstrung willow longbows |
| Woodcutting | Train Woodcutting or gain Woodcutting XP | Add a log count when the signal is reliable |
| Agility | Train Agility or gain Agility XP | Complete laps at a named course when lap tracking is available |

Use the shared [skilling tier bands](skilling-catalogue.md) for time, XP, and item targets. Validate the level and unlock requirements for a specific recipe or activity, such as a named Agility course. Material, component, and inventory checks are outside eligibility. A production objective also needs its exact XP signal verified before it can enter the roll.

## Quests

Quest tasks target one verified unfinished quest in its listed tier. Standard free worlds can offer free quests. Members-only quests require a members world. Skill gates use base levels even when the game allows temporary boosts. Supplies and suggested combat levels are outside eligibility.

| Tier | Quest | Enforced gates |
| --- | --- | --- |
| Easy | [Cook's Assistant](https://oldschool.runescape.wiki/w/Cook%27s_Assistant) | None |
| Easy | [Rune Mysteries](https://oldschool.runescape.wiki/w/Rune_Mysteries) | None |
| Medium | [Lost City](https://oldschool.runescape.wiki/w/Lost_City) | Members world, 31 Crafting, 36 Woodcutting |
| Medium | [The Lost Tribe](https://oldschool.runescape.wiki/w/The_Lost_Tribe) | Members world, Rune Mysteries and Goblin Diplomacy complete, 13 Agility, 13 Thieving, 17 Mining |
| Hard | [Underground Pass](https://oldschool.runescape.wiki/w/Underground_Pass) | Members world, Plague City and Biohazard complete, 25 Ranged |
