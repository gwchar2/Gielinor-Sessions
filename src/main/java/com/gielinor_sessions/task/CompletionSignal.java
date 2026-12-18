package com.gielinor_sessions.task;

import lombok.Value;

@Value
public class CompletionSignal
{
	public enum Type
	{
		DIARY_TASK_STATUS,
		COMBAT_ACHIEVEMENT_STATUS,
		QUEST_STATUS,
		BOSS_KILL_COUNT,
		ENCOUNTER_CLEAR_COUNT,
		CLUE_COMPLETION_COUNT,
		MINIGAME_ROUND_COUNT,
		MINIGAME_WIN_COUNT,
		MINIGAME_POINTS_GAIN,
		ELAPSED_TIME,
		SKILL_XP_GAIN,
		EXACT_SKILL_XP_GAIN
	}

	Type type;
	String targetId;
}
