# Gielinor Sessions architecture

This draft records the code in the repository and proposes a first version of the activity picker.

## Existing code

- `GielinorSessionsPlugin` handles client events and account lifecycle. After login it initializes player state, then loads the account's saved diary completion. The diary widget supplies completion updates.
- `PlayerStateService` captures skill levels, XP, combat level, quest status, and quest points. The recovered Windows changes subscribe to live skill updates and add a quest refresh method awaiting an event hook.
- `DiaryService` holds diary eligibility logic and reads combat achievement completion. Achievement diary definitions already describe requirements such as skill levels, quests, quest points, and combat level.
- `PersistenceCoordinator` and `JsonFileRepository` store per-account achievement diary snapshots.

## Proposed package layout

Add these packages under `src/main/java/com/gielinor_sessions`. The diagram shows the target layout. The existing player-state, diary, and combat code can stay in place as it is integrated.

```text
com/gielinor_sessions/
├── GielinorSessionsPlugin.java        existing RuneLite lifecycle and events
├── GielinorSessionsConfig.java        existing plugin settings
├── player_state_domain/               existing player snapshot and client reads
├── resources/                         existing diary/combat catalogues and readers
├── task/
│   ├── TaskType.java                  quest, boss kill, skilling, etc.
│   ├── AssignmentTier.java            Easy, Medium, Hard, Elite
│   ├── ObjectiveType.java             elapsed time, XP, kill count, etc.
│   ├── ActivityDefinition.java        stable ID, type, base tier, requirements, objectives
│   ├── ObjectiveDefinition.java       method, tier floor, requirements, limits, signal
│   ├── CompletionSignal.java          signal type and parameters to save with the task
│   ├── RolledTask.java                 description, chosen objective and target
│   ├── TaskFilters.java               enabled types, tiers, activities and objective formats
│   ├── TaskRoller.java                 filters candidates and rolls the assignment
│   └── requirement/
│       └── Requirement.java            evaluates a requirement against PlayerState
├── catalogue/
│   ├── BossActivity.java              enum of boss encounters
│   ├── MinigameActivity.java          enum of minigame modes
│   ├── SkillingActivity.java          enum of skills with method and recipe objectives
│   ├── QuestActivity.java             enum of supported quests and their prerequisites
│   ├── DiaryActivityCatalogue.java    adapts existing AD_TASK entries
│   └── CombatActivityCatalogue.java   adapts existing CB_TASK entries
├── session/
│   ├── TaskSession.java               accepted task, progress, timer and baseline
│   ├── TaskSessionService.java        accept, update, restore and finish a task
│   └── TaskSessionStore.java          per-account load/save interface
├── persistence/
│   ├── PersistenceCoordinator.java    existing async diary persistence
│   ├── JsonFileRepository.java         existing diary JSON repository
│   └── JsonTaskSessionStore.java      session JSON persistence and client-thread callbacks
└── ui/
    └── GielinorSessionsPanel.java      roll, accept and show progress
```

Add a clue catalogue when its progress signals are ready. Place roller and session tests under the matching packages in `src/test/java`.

### Quest integration

`QuestActivity` supplies the same `ActivityDefinition` as the other catalogues. Each entry identifies a RuneLite quest and declares its plugin tier, skill and quest prerequisites, and any other required unlocks. Its fixed objective is to finish that specific quest, including one already in progress. The roller checks the prerequisites against `PlayerState` and excludes completed quests.

`PlayerStateService` snapshots quest status and points at login. With Quests enabled, roll and acceptance read the starter quests and prerequisites on the client thread using RuneLite's `Quest.getState`. A quest points (`VarPlayerID.QP`) change queues a read of the accepted quest at the next game tick. Each starter quest awards quest points on completion. If the update is missed or the quest state is delayed, the plugin checks only the accepted quest every ten eligible game ticks. The plugin also checks the accepted quest after recovery, so a quest finished outside the plugin can complete its restored assignment. The session completes only when its matching quest reaches `FINISHED` and stores its quest key and progress in the existing accepted-session format.

## Interfaces and composition

| Contract | Implementations and callers |
| --- | --- |
| `Requirement` | Existing skill, quest, quest-point, combat-level, and OR checks can satisfy this contract through `AD_REQUIREMENT` extending `Requirement`. New gates use the shared interface. `TaskRoller` checks the requirements on the activity and its objective. |
| `TaskSessionStore` | `JsonTaskSessionStore` implements the per-account load/save contract. `TaskSessionService` calls it. Tests can supply an in-memory store. |
| RuneLite `Plugin` and `PluginPanel` | The existing `GielinorSessionsPlugin` extends `Plugin`. `GielinorSessionsPanel` extends `PluginPanel` and displays the task and session state. |

Each catalogue enum entry supplies an `ActivityDefinition`. Each `ActivityDefinition` contains `ObjectiveDefinition` values, and each objective contains a `CompletionSignal` and any requirements specific to it. Diary and combat adapters produce the same definitions from the code already in the repository. The roller takes a collection of definitions and returns `RolledTask` values. A boss kill, crafting job, and minigame round target all use the same task class. For example, a Crafting entry can supply both an XP objective and a green d'hide body objective, with the level requirement and exact-XP signal on the latter.

```mermaid
flowchart LR
    Game["RuneLite events"] --> Plugin["GielinorSessionsPlugin"]
    Plugin --> State["PlayerStateService"]
    State --> Roll["TaskRoller"]
    Catalogue["Catalogue definitions"] --> Roll
    Filters["TaskFilters"] --> Roll
    Roll --> Offer["RolledTask"]
    Offer --> Panel["GielinorSessionsPanel"]
    Panel -->|"Accept"| Session["TaskSessionService"]
    Plugin -->|"Progress events"| Session
    Session -->|"Progress and elapsed time"| Panel
    Session --> Store["TaskSessionStore"]
    Store --> Json["Per-account session JSON"]
```

Keep game reads and RuneLite events at the plugin boundary. The roller uses captured state and catalogue definitions. The session service uses observed progress and elapsed time, and the panel formats them for display. Session JSON stores the accepted assignment and its completion signal as data so loading can restore the exact target. Perform file I/O off the client thread, reuse the existing file access and persistence patterns, and reject stale account callbacks after a character switch. Store session data separately from existing diary snapshots.

## Implementation and PR checks

- Read the repository's [RuneLite development rules](../AGENTS.md) before implementing or reviewing a change. Apply its API, client-thread, file I/O, and Plugin Hub restrictions. Use RuneLite `gameval` constants for varbits, varps, widgets, items, and other IDs wherever the API provides them. Verify the ID type, what its value means, and when the client exposes it before relying on it.
- For each requirement and progress signal, identify its source, the first reliable read, the events that refresh it, and how it behaves on login, logout, world hops, and character switches. Define when to capture and restore the baseline, how to handle missing or stale data, and how to avoid counting duplicate or replayed updates. Note the tested cases and any signals that still require in-game confirmation in the PR.
- Use the existing logger at meaningful transitions. Useful diagnostics include why a roll produced no eligible tasks, which signal advanced an accepted objective, and whether saving or restoring a session succeeded. Use `log.debug()` for routine diagnostics and reserve INFO for infrequent lifecycle events. Include stable task or signal IDs where useful, bound high-frequency output, and avoid including account names or raw save contents in new diagnostic messages.

## Implementation order

1. Add the task model, shared requirement contract, and roller. Adapt a small set of existing diary entries first and verify that locked, unverified, and completed tasks cannot roll.
2. Add one boss, one minigame mode, and one skill with multiple objectives. Verify that method-level requirements and tier limits remove invalid combinations before selection.
3. Add accepted-session tracking and JSON recovery. Verify progress after logout and relogin with the same account and isolation when switching accounts.
4. Add the RuneLite panel, then expand the approved pools as their requirements and progress signals are verified.

## Task types and objectives

A task type identifies what the player will do. An objective defines what the player must finish or how much progress they must make. Each activity has a stable ID, one task type, one base tier, requirements, and a set of supported objectives. Requirements and limits can also vary by objective or method.

| Task type | Supported objective candidates |
|---|---|
| Quest | Finish the named quest, including one already in progress. |
| Minigame | Play for a measured duration, finish rounds, win rounds, or earn points. Each activity defines which results count. |
| Boss kill | Gain a number of kills for the named boss and mode, or spend a measured duration on the encounter where a timed objective is supported. |
| Skilling | Train for a measured duration, gain XP in a named skill, or produce a quantity of a named item. A job can name a method. |
| Achievement diary | Finish the named diary task. |
| Combat task | Finish the named combat achievement. |
| Clue scroll | Complete a number of clues of the specified tier. |

Regular monster kills and Slayer assignments are candidates for additional types. Raids can use the same completion-count objective as bossing. Whether they need a separate toggle is open.

## Base tiers and assignment tiers

Store each activity once, at its lowest applicable plugin tier. The assignment tier is the difficulty of the job the player receives. Effort, encounter difficulty, and a named challenge's completion conditions can all raise the assignment tier. A repeatable activity can support a higher assignment tier when it has an objective that fits that tier's limits.

For example, Scurrius starts in the Easy boss catalogue. A large kill target can qualify as Elite if it fits the estimated duration and quantity cap. A quest with a fixed completion condition uses the tier assigned to that quest.

Achievement diary tasks and combat achievements use their in-game tier to determine their plugin tier. The objective is to complete the named task once, and the roll checks prerequisites and completion status. Diary tiers map directly to the four plugin tiers. Easy, Medium, and Hard combat achievements also map directly. Elite, Master, and Grandmaster combat achievements all enter the Elite assignment pool.

Use shared tier bands for scalable objectives by task type and unit, such as boss kills, skilling time, XP and items, or minigame rounds and points. Each band has an exclusive lower bound and an inclusive upper bound. For example, a shared scale can define Easy as `(0, 20]`, Medium as `(20, 40]`, and Hard as `(40, 60]`. A zero lower bound permits a target of one. Adjacent enabled bands combine, so Easy and Medium allow targets from 1 through 40, and Medium and Hard allow targets from 21 through 60. With only Easy and Hard enabled, targets range from 1 through 20 or 41 through 60. The band containing the rolled target determines the assignment tier. Fixed diary objectives remain a target of one in their native tier, and fixed quest objectives use the quest's assigned tier.

## Rolling an assignment

1. Check which activity, tier, and objective combinations are feasible for the current character. Apply the enabled types and assignment tiers, requirements, and objective limits. A type or activity enters the roll when at least one valid combination remains.
2. Roll a task type, then an activity within that type.
3. Roll an objective that has at least one eligible enabled tier for the selected activity.
4. For a scalable objective, roll uniformly across the integer amounts in its shared scale's valid enabled bands and label the assignment with the matching tier. Apply the activity's base tier and any mandatory objective feasibility constraints when building the eligible pool. Bands must increase in tier order without overlap. Ignore invalid bands and log their bounds. Fixed objectives supply their own completion target and tier.

For example, a Smithing roll could yield a time target, an XP target, or a count of a specific product. The objective's unit selects the shared scale, and feasibility can restrict which amounts are available. A quantity-based objective with no valid amount at the selected tier is excluded before rolling. Enabled tiers govern the offered assignment. Lower base tiers widen the eligible activity pool when they can meet those assignments.

The roll produces a task type, activity, assignment tier, objective, and amount. Each rolled task also has a player-facing description, unlock requirements, and a completion signal. Objective formats control filtering. Completion signals identify how tracking observes progress, such as exact skill XP gains for item production or encounter clears for a boss objective.

## Player opt-outs

A later release will let players disable entire task types, named activities within a type, and objective formats within a type. Use stable catalogue IDs for activity preferences. Disabling Quests excludes all quests. Disabling Nex under Boss Kills excludes every Nex assignment. Disabling Crafting under Skilling excludes its timed, XP, and production objectives, including green d'hide bodies.

Objective formats describe what the player sees as the completion target. A player can disable kill-count objectives under Boss Kills and keep timed encounters eligible. Under Skilling, time, XP, and item quantity can be toggled independently. Quests currently have a single fixed completion format. If more formats are defined later, the same setting can apply there. Each format applies across the activities in its type. Specific recipes and rolled quantities follow the activity and objective-format settings.

Apply these preferences when building the eligible pool, before rolling. A job must pass the task type, activity, and objective-format filters. A disabled parent excludes all of its entries. Players can disable every type or every entry. If their preferences leave no options, show that no tasks match the enabled settings. Opt-outs apply to future rolls. An accepted task remains available to resume.

## Activity requirements and completion signals

- Check both activity access and objective requirements. An encounter can require Slayer or Sailing levels, a quest or area unlock, membership, or a compatible Slayer assignment when applicable. A production objective checks the named recipe's skill and unlock requirements even when the character can train that skill through other methods.
- Reuse the existing diary requirement model as the starting point for shared requirements. `AD_REQUIREMENT` currently evaluates a `PlayerState`, with checks for skill levels, quests, quest points, combat level, and alternatives. Add new requirement kinds and player-state fields as specific catalogue entries need them. Keep requirements for unlocking a specific activity separate from the progress signal that finishes it.
- Omit completed one-time objectives. Evaluate repeatable objectives against progress earned after the player accepts the job.
- Treat a known missing requirement and an unreadable requirement as separate cases. While a mandatory requirement is unverified, leave the job out of the automatic roll. If the pool is empty, explain whether the filters or missing progress data prevented a result.
- Timed objectives use elapsed time while logged in. The timer pauses on logout and resumes from the saved elapsed time after login.
- A quest objective finishes when the assigned quest reaches its completed state. A boss kill objective advances by the change in the assigned boss's qualifying kill count. A skill XP objective counts XP gained in the assigned skill.
- Item production uses exact XP gains as a proxy. A single gain in the assigned skill exactly equal to the recipe's XP per item counts as one item. Ignore multiples and other amounts. Another action in the same skill that awards exactly the same XP can advance the job.
- Before expanding the catalogue, describe a few representative jobs. For each, record what unlocks the activity and which event or state counts as progress.

## Task card

Store the static description with the rolled task, such as `Craft 550 green d'hide bodies`. Render progress and elapsed time from the session as separate lines.

```text
Craft 550 green d'hide bodies
Progress: 0/550 bodies
Elapsed Time: 00:00
```

The objective supplies the progress unit, such as kills, XP, training time, items, minigame rounds, or points. A fixed completion objective can display `0/1` until its completion signal is observed. The elapsed timer starts at `00:00` when the player accepts the task. A time-based training objective displays elapsed time in its Progress row. Other objectives have a separate elapsed-time row.

## Session recovery

Save one accepted assignment per RuneLite account and game-mode pair in a versioned JSON file at `sessions/<profile>.json` under the RuneLite plugin data directory, normally `.runelite/plugin-data/gielinor-sessions/`. The record includes the description, exact target and completion parameters, acceptance time, status, progress, elapsed time, and last observed counter when available. Existing `<safe display name>_data.json` files in the plugin data directory contain achievement diary completion. Quest and combat achievement snapshots come from live client state. Production stores read and write through RuneLite's `Filepath` utility and use injected Gson to parse and write JSON trees with explicit field validation. The JUnit `TemporaryFolder` fixture isolates test files from player data.

Checkpoint acceptance, cancellation, completion, logout, world hops, and plugin shutdown. While a task is active, checkpoint every 15 seconds on a game tick. The session store queues immutable snapshots and loads in order on RuneLite's shared single-thread background executor. Load callbacks return to the client thread. An unreadable or invalid session prevents accepting a replacement for that login. Ignore a load callback if its activation has already ended.

Accrue elapsed time with a monotonic clock in the active session. Suspend on logout, disconnect, and world hops. Ordinary region loading preserves the session. On resume, use the saved elapsed time and reseed observations from the current character before crediting counter gains. An XP gain while offline does not advance the resumed task. Exact-XP production uses the recipe award stored with the accepted task.

Live wiring covers elapsed time, skill XP and exact-XP production, quest completion, and diary completion observed when the diary page opens. Boss and minigame counters still need their verified client events. Spendable reward balances require a way to attribute gains and rebase after spending.

## First playable panel

The native RuneLite sidebar offers achievement diaries, skilling, and a Quests toggle. Quests start disabled and are available in standard game profiles. Use the task type and tier controls to narrow the pool. For diary tasks, open the Lumbridge & Draynor diary before rolling or accepting so the plugin can verify current evidence. Skilling goals fit the remaining skill XP. XP gain targets are capped at the available XP, and exact-XP production targets are capped at the number of full gains remaining. Timed objectives continue to roll at the XP cap.

Accepting an offer rechecks its exact target and eligibility against current game state. Offers expire on account or world changes and filter edits. An active task keeps Roll and Accept unavailable. Use Cancel task to stop tracking and save the canceled state. The canceled task stays stopped after login, and Roll becomes available immediately. A pending offer can be skipped by rolling again. Roll and Accept run on the client thread. The panel updates on the Swing event-dispatch thread when its displayed progress or status changes, and stale callbacks cannot update a replacement panel.

To verify in game, launch the RuneLite development client with `./gradlew run`, enable Gielinor Sessions, and open its sidebar icon. In a members world, enable only Achievement diaries and Easy, open the Lumbridge & Draynor diary, roll and accept a verified incomplete task, then open the diary after completing it to refresh progress. Enable only Skilling and Easy to try a repeatable task. Accept it and advance its counter, log out, then log back into the same character and verify that the assignment and progress resume without including offline time. Switching characters should restore only that character's session. To verify quests, enable only Quests and Easy on a standard character with an unfinished Cook's Assistant or Rune Mysteries, roll, accept and finish the named quest. Verify it completes without opening an interface, then roll again and check that the completed quest stays out. To verify recovery, finish an accepted quest with the plugin disabled and re-enable it on the same character. Cancel an active task, verify the counter freezes and Roll becomes available, then log back in to check that the canceled task stays stopped. A timed task should show only the progress timer, while an XP or diary task shows a separate elapsed-time line.

Keep recommendation logic independent of RuneLite widgets and events. With a fixed player snapshot and a seeded random source, tests can verify eligibility, difficulty filtering, and duplicate handling without launching the client. Keep reading live game state at the plugin boundary and reuse the existing account persistence for diary completion.

## Proposed first milestone

Use a small set of achievement diary tasks to exercise fixed objectives, then add a repeatable activity with at least two objective types to exercise the objective and amount rolls. Check that completed and locked tasks stay out of the pool, that invalid ranges produce no option, and that switching characters changes the eligible pool.

Expand the same flow to skilling, quests, combat achievements, minigames, clue scrolls, and bossing as the relevant requirements and progress signals become available.

See the [starter task catalogue](task-catalogue.md) for proposed boss, minigame, and skilling pools.

## Open decisions

- Decide which objectives can accept an estimated signal and which need direct evidence or manual confirmation.
- Defer weighting, repeats, and reroll rules until the task definitions and progress rules are in place.
