package com.gielinor_sessions.task;

import java.util.EnumMap;
import java.util.Map;
import java.util.Set;

public final class TaskFilters
{
	private final Set<TaskType> enabledTypes;
	private final Set<AssignmentTier> enabledTiers;
	private final Set<String> excludedActivities;
	private final Map<TaskType, Set<ObjectiveType>> enabledObjectives;

	/**
	 * An omitted task type has no objective-format filter. An explicit empty set enables
	 * no objective formats for that task type.
	 */
	public TaskFilters(Set<TaskType> enabledTypes, Set<AssignmentTier> enabledTiers,
	    Set<String> excludedActivities, Map<TaskType, Set<ObjectiveType>> enabledObjectives)
	{
		this.enabledTypes = Set.copyOf(enabledTypes);
		this.enabledTiers = Set.copyOf(enabledTiers);
		this.excludedActivities = Set.copyOf(excludedActivities);
		this.enabledObjectives = new EnumMap<>(TaskType.class);
		enabledObjectives.forEach((type, formats) -> this.enabledObjectives.put(type, Set.copyOf(formats)));
	}

	public boolean enables(TaskType type)
	{
		return enabledTypes.contains(type);
	}

	boolean allows(ActivityDefinition activity)
	{
		return enables(activity.getType()) && !excludedActivities.contains(activity.getId());
	}

	boolean allows(TaskType type, AssignmentTier tier, ObjectiveDefinition objective)
	{
		Set<ObjectiveType> formats = enabledObjectives.get(type);
		return enabledTiers.contains(tier)
		    && (formats == null || formats.contains(objective.getType()));
	}
}
