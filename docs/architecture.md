# Gielinor Sessions architecture

This draft records the code in the repository and proposes a first version of the activity picker.

## Existing code

- `GielinorSessionsPlugin` handles client events and account lifecycle. After login it initializes player state, then loads the account's saved diary completion. The diary widget supplies completion updates.
- `PlayerStateService` captures skill levels, XP, combat level, quest status, and quest points. The recovered Windows changes subscribe to live skill updates and add a quest refresh method awaiting an event hook.
- `DiaryService` holds diary eligibility logic and reads combat achievement completion. Achievement diary definitions already describe requirements such as skill levels, quests, quest points, and combat level.
- `PersistenceCoordinator` and `JsonFileRepository` store per-account achievement diary snapshots.

## Task types and objectives

A task type identifies what the player will do. An objective defines what the player must finish or how much progress they must make. Each activity has a stable ID, one task type, one base tier, requirements, and a set of supported objectives. Requirements and limits can also vary by objective or method.

| Task type | Supported objective candidates |
|---|---|
| Quest | Finish the named quest, including one already in progress. |
| Minigame | Play for a measured duration, finish rounds, win rounds, or earn points. Each activity defines which results count. |
| Boss kill | Gain a number of kills for the named boss and mode. |
| Skilling | Train for a measured duration, gain XP in a named skill, or produce a quantity of a named item. A job can name a method. |
| Achievement diary | Finish the named diary task. |
| Combat task | Finish the named combat achievement. |
| Clue scroll | Complete a number of clues of the specified tier. |

Regular monster kills and Slayer assignments are candidates for additional types. Raids can use the same completion-count objective as bossing. Whether they need a separate toggle is open.

## Base tiers and assignment tiers

Store each activity once, at its lowest applicable plugin tier. The assignment tier is the difficulty of the job the player receives. Effort, encounter difficulty, and a named challenge's completion conditions can all raise the assignment tier. A repeatable activity can support a higher assignment tier when it has an objective that fits that tier's limits.

For example, Scurrius starts in the Easy boss catalogue. A large kill target can qualify as Elite if it fits the estimated duration and quantity cap. A quest or named achievement with a fixed completion condition uses the tier assigned to that objective. Native game tiers inform the catalogue's plugin tiers.

The current draft targets for assignments scaled by duration are Easy up to 20 minutes, Medium over 20 through 45 minutes, Hard over 45 through 90 minutes, and Elite over 90 through 180 minutes. Challenge-based jobs can meet a higher tier in less time. These bands are starting points for catalogue calibration.

## Rolling an assignment

1. Check which activity, tier, and objective combinations are feasible for the current character. Apply the enabled types and assignment tiers, requirements, and objective limits. A type or activity enters the roll when at least one valid combination remains.
2. Roll a task type, then an activity within that type.
3. Roll an enabled assignment tier supported by that activity, then roll an objective supported at that tier.
4. For a scalable objective, calculate the valid amount range using the selected tier and objective. Use the objective's minimum, estimated rate or time per unit, and sensible cap. Round the bounds to supported increments and roll a target within the range. Fixed objectives supply their own completion target.

For example, a Smithing roll could yield a time target, an XP target, or a count of a specific product. Each objective has its own units and viable range. A quantity-based objective with no valid amount at the selected tier is excluded before rolling. Enabled tiers govern the offered assignment. Lower base tiers widen the eligible activity pool when they can meet those assignments.

## Eligibility and completion

- Check both activity access and objective requirements. An encounter can require Slayer or Sailing levels, a quest or area unlock, membership, or a compatible Slayer assignment when applicable. A production objective checks the named recipe's skill and unlock requirements even when the character can train that skill through other methods.
- Omit completed one-time objectives. Evaluate repeatable objectives against progress earned after the player accepts the job.
- Treat a known missing requirement and an unreadable requirement as separate cases. While a mandatory requirement is unverified, leave the job out of the automatic roll. If the pool is empty, explain whether the filters or missing progress data prevented a result.
- Define how to observe progress for each supported objective. A time-based training job needs a rule for what counts as active time. A recipe job needs evidence that the player produced the items. Expose automatic tracking only where the plugin can observe the relevant progress reliably.

Keep recommendation logic independent of RuneLite widgets and events. With a fixed player snapshot and a seeded random source, tests can verify eligibility, difficulty filtering, and duplicate handling without launching the client. Keep reading live game state at the plugin boundary and reuse the existing account persistence for diary completion.

## Proposed first milestone

Use a small set of achievement diary tasks to exercise fixed objectives, then add a repeatable activity with at least two objective types to exercise the objective and amount rolls. Check that completed and locked tasks stay out of the pool, that invalid ranges produce no option, and that switching characters changes the eligible pool.

Expand the same flow to skilling, quests, combat achievements, minigames, clue scrolls, and bossing as the relevant requirements and progress signals become available.

## Open decisions

- Decide how a job starts, pauses, and resumes. Set rules for logging out, changing worlds, switching characters, and counting active time.
- Decide when materials, current inventory, gear, and temporary access matter for eligibility. Permanent unlocks and the ability to start immediately are different questions.
- Decide which objectives support manual completion when automatic tracking is unavailable.
- Decide how many options a roll offers, how to weight eligible choices, and how to handle repeats and rerolls.
