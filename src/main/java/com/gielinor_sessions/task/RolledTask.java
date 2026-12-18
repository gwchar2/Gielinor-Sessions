package com.gielinor_sessions.task;

import lombok.Value;

@Value
public class RolledTask
{
	TaskType type;
	String activityId;
	String activityName;
	AssignmentTier assignmentTier;
	String objectiveId;
	ObjectiveType objectiveType;
	String description;
	int amount;
	CompletionSignal completionSignal;
}
