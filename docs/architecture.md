# Gielinor Sessions architecture

This draft records the code in the repository and proposes a first version of the activity picker.

## Existing code

- `GielinorSessionsPlugin` handles client events and account lifecycle. After login it initializes player state, then loads the account's saved diary completion. The diary widget supplies completion updates.
- `PlayerStateService` captures skill levels, XP, combat level, quest status, and quest points. The recovered Windows changes subscribe to live skill updates and add a quest refresh method awaiting an event hook.
- `DiaryService` holds diary eligibility logic and reads combat achievement completion. Achievement diary definitions already describe requirements such as skill levels, quests, quest points, and combat level.
- `PersistenceCoordinator` and `JsonFileRepository` store per-account achievement diary snapshots.

## Proposed recommendation flow

1. Read the active character's progress through the existing player-state code.
2. Take candidate activities from the catalogues for the available categories. Each candidate needs a stable ID, category, objective, difficulty, and the requirements and completion rules that apply to it.
3. Filter the candidates by the player's selected difficulty and categories and by the character's progress. Track completion for one-time objectives, and allow repeatable activities to appear again. If a required unlock cannot be verified, leave that activity out and explain when the pool is empty.
4. Sample distinct options from the eligible pool and show them in RuneLite. The player can choose an option or ask for another roll.

Keep recommendation logic independent of RuneLite widgets and events. With a fixed player snapshot and a seeded random source, tests can verify eligibility, difficulty filtering, and duplicate handling without launching the client. Keep reading live game state at the plugin boundary and reuse the existing account persistence for diary completion.

## Proposed first milestone

Use achievement diary tasks to exercise the whole flow. Wire the existing eligibility checks into a small pool of unfinished tasks with verified completion state. Let a player select a difficulty and roll a set of eligible tasks. Test that completed and locked tasks stay out of the pool, that a small pool returns only the available options, and that logging into another character uses that character's progress.

Expand the same flow to skilling, quests, combat achievements, minigames, clue scrolls, and bossing as the relevant requirements and progress signals become available.

## Open decisions

- Decide whether difficulty describes the activity itself or the challenge it presents to the current character. Achievement diary tiers can provide a starting point for the first milestone.
- Define what a roll returns. It could offer several independent activities or a session made of multiple objectives.
- Decide how to handle repetition between rolls for activities the player can do more than once.
