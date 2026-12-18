package com.gielinor_sessions.task;

import com.gielinor_sessions.task.requirement.Requirement;
import java.util.List;
import lombok.Getter;

@Getter
public final class ActivityDefinition
{
	private final String id;
	private final String name;
	private final TaskType type;
	private final AssignmentTier baseTier;
	private final List<Requirement> requirements;
	private final List<ObjectiveDefinition> objectives;

	public ActivityDefinition(String id, String name, TaskType type, AssignmentTier baseTier,
	    List<? extends Requirement> requirements, List<ObjectiveDefinition> objectives)
	{
		this.id = id;
		this.name = name;
		this.type = type;
		this.baseTier = baseTier;
		this.requirements = List.copyOf(requirements);
		this.objectives = List.copyOf(objectives);
	}
}
