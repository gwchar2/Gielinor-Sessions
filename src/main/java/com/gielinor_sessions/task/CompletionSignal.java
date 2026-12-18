package com.gielinor_sessions.task;

import lombok.Value;

@Value
public class CompletionSignal
{
	public enum Type
	{
		DIARY_TASK_STATUS,
		ELAPSED_TIME,
		SKILL_XP_GAIN
	}

	Type type;
	String targetId;
}
