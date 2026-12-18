# Gielinor Sessions

Gielinor Sessions is a RuneLite plugin in development for players who want help deciding what to do next in Old School RuneScape. It will offer randomized activity options at difficulties from easy to elite, using the current character's progress to find activities they can do.

The intended activity pool includes skilling, quests, achievement diaries, combat achievements, minigames, clue scrolls, and bossing. Each option should name a concrete objective and show why it fits the selected difficulty and the character's progress. The player chooses an option and plays it in game.

## Current status

The plugin captures character progress, tracks achievement diary completion, and reads combat achievement completion. Randomized recommendations and a player-facing selection interface are still to be built. See the [architecture draft](docs/architecture.md) for the existing components and a proposed first milestone.

## Development

The Gradle build targets Java 11. With a compatible JDK available, use the Gradle wrapper from the repository root.

- `./gradlew test` runs the test task.
- `./gradlew run` opens the RuneLite development client.
