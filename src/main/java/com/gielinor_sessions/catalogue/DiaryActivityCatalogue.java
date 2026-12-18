package com.gielinor_sessions.catalogue;

import com.gielinor_sessions.resources.achievement_diaries.AD_GROUP;
import com.gielinor_sessions.resources.achievement_diaries.AD_LUMBRIDGE_TASK;
import com.gielinor_sessions.resources.achievement_diaries.AD_TASK;
import com.gielinor_sessions.task.ActivityDefinition;
import com.gielinor_sessions.task.AssignmentTier;
import com.gielinor_sessions.task.CompletionSignal;
import com.gielinor_sessions.task.ObjectiveDefinition;
import com.gielinor_sessions.task.ObjectiveType;
import com.gielinor_sessions.task.TaskType;
import com.gielinor_sessions.task.requirement.Requirement.Status;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

public final class DiaryActivityCatalogue
{
	private static final List<ActivityDefinition> ENTRIES = List.of(
	    entry("diary.lumbridge.draynor-agility", AD_LUMBRIDGE_TASK.COMPLETE_DRAYNOR_AGILITY),
	    entry("diary.lumbridge.al-kharid-agility", AD_LUMBRIDGE_TASK.COMPLETE_AL_KHARID_AGILITY),
	    entry("diary.lumbridge.waka-canoe", AD_LUMBRIDGE_TASK.TRAVEL_WAKA_CANOE),
	    entry("diary.lumbridge.magic-logs", AD_LUMBRIDGE_TASK.CHOP_MAGE_TRAINING_MAGIC_LOGS));

	private DiaryActivityCatalogue()
	{
	}

	public static List<ActivityDefinition> entries()
	{
		return ENTRIES;
	}

	public static Status availability(ActivityDefinition activity, boolean membersWorld,
	    Map<AD_TASK, Boolean> observed, Predicate<AD_GROUP> completedGroup)
	{
		if (!membersWorld)
		{
			return Status.UNMET;
		}

		AD_TASK task = AD_LUMBRIDGE_TASK.valueOf(activity.getObjectives().get(0).getCompletionSignal().getTargetId());
		Boolean completed = observed.get(task);
		if (completedGroup.test(task.getGroup()) || Boolean.TRUE.equals(completed))
		{
			return Status.UNMET;
		}
		return Boolean.FALSE.equals(completed) ? Status.MET : Status.UNKNOWN;
	}

	private static ActivityDefinition entry(String id, AD_LUMBRIDGE_TASK task)
	{
		AssignmentTier tier = AssignmentTier.valueOf(task.getGroup().getTier().name());
		ObjectiveDefinition objective = new ObjectiveDefinition("complete", ObjectiveType.DIARY_COMPLETION,
		    new CompletionSignal(CompletionSignal.Type.DIARY_TASK_STATUS, task.name()),
		    List.of(), Map.of(tier, new ObjectiveDefinition.AmountRange(1, 1)),
		    amount -> task.getDescription());
		return new ActivityDefinition(id, task.getDescription(), TaskType.ACHIEVEMENT_DIARY, tier,
		    task.getRequirements(), List.of(objective));
	}
}
