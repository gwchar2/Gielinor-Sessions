package com.gielinor_sessions.task;

import com.gielinor_sessions.player_state_domain.PlayerState;
import com.gielinor_sessions.task.requirement.Requirement;
import com.gielinor_sessions.task.requirement.Requirement.Status;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.function.Function;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public final class TaskRoller
{
	public enum EmptyReason
	{
		PLAYER_STATE_UNAVAILABLE,
		NO_MATCHING_FILTERS,
		UNVERIFIED_DATA,
		NO_ELIGIBLE_TASKS
	}

	public static final class Result
	{
		private final RolledTask task;
		private final EmptyReason emptyReason;

		private Result(RolledTask task, EmptyReason emptyReason)
		{
			this.task = task;
			this.emptyReason = emptyReason;
		}

		public static Result empty(EmptyReason reason)
		{
			log.debug("No task rolled: {}", reason);
			return new Result(null, reason);
		}

		public Optional<RolledTask> getTask()
		{
			return Optional.ofNullable(task);
		}

		public Optional<EmptyReason> getEmptyReason()
		{
			return Optional.ofNullable(emptyReason);
		}
	}

	private final Random random;

	public TaskRoller(Random random)
	{
		this.random = random;
	}

	/**
	 * Availability is supplied by the client-facing catalogue. A one-time objective must have
	 * verified incomplete status before it can return MET.
	 */
	public Result roll(List<ActivityDefinition> catalogue, PlayerState playerState, TaskFilters filters,
	    Function<ActivityDefinition, Status> availability)
	{
		Map<TaskType, List<EligibleActivity>> byType = new EnumMap<>(TaskType.class);
		boolean matchedFilters = false;
		boolean unverified = false;
		for (ActivityDefinition activity : catalogue)
		{
			if (!filters.allows(activity))
			{
				continue;
			}

			Map<AssignmentTier, List<ObjectiveDefinition>> objectives = new EnumMap<>(AssignmentTier.class);
			Status activityStatus = combine(check(activity.getRequirements(), playerState), availability.apply(activity));
			for (ObjectiveDefinition objective : activity.getObjectives())
			{
				for (AssignmentTier tier : AssignmentTier.values())
				{
					if (tier.compareTo(activity.getBaseTier()) < 0
					    || !filters.allows(activity.getType(), tier, objective) || !objective.getAmounts().containsKey(tier))
					{
						continue;
					}
					matchedFilters = true;
					Status status = combine(activityStatus, check(objective.getRequirements(), playerState));
					if (status == Status.MET)
					{
						objectives.computeIfAbsent(tier, key -> new ArrayList<>()).add(objective);
					}
					unverified |= status == Status.UNKNOWN;
				}
			}
			if (!objectives.isEmpty())
			{
				byType.computeIfAbsent(activity.getType(), key -> new ArrayList<>())
				    .add(new EligibleActivity(activity, objectives));
			}
		}

		if (byType.isEmpty())
		{
			if (!matchedFilters)
			{
				return Result.empty(EmptyReason.NO_MATCHING_FILTERS);
			}
			return Result.empty(unverified ? EmptyReason.UNVERIFIED_DATA : EmptyReason.NO_ELIGIBLE_TASKS);
		}

		TaskType type = choose(new ArrayList<>(byType.keySet()));
		EligibleActivity choice = choose(byType.get(type));
		AssignmentTier tier = choose(new ArrayList<>(choice.objectives.keySet()));
		ObjectiveDefinition objective = choose(choice.objectives.get(tier));
		int amount = objective.getAmounts().get(tier).roll(random);
		RolledTask task = new RolledTask(type, choice.activity.getId(), choice.activity.getName(), tier,
		    objective.getId(), objective.getType(), objective.describe(amount), amount, objective.getCompletionSignal());
		log.debug("Rolled activity {} at tier {} with objective {} and target {}",
		    task.getActivityId(), tier, task.getObjectiveId(), amount);
		return new Result(task, null);
	}

	private <T> T choose(List<T> options)
	{
		return options.get(random.nextInt(options.size()));
	}

	private static Status check(List<Requirement> requirements, PlayerState playerState)
	{
		Status result = Status.MET;
		for (Requirement requirement : requirements)
		{
			result = combine(result, requirement.evaluate(playerState));
			if (result == Status.UNMET)
			{
				return result;
			}
		}
		return result;
	}

	private static Status combine(Status first, Status second)
	{
		if (first == Status.UNMET || second == Status.UNMET)
		{
			return Status.UNMET;
		}
		return first == Status.UNKNOWN || second == Status.UNKNOWN ? Status.UNKNOWN : Status.MET;
	}

	private static final class EligibleActivity
	{
		private final ActivityDefinition activity;
		private final Map<AssignmentTier, List<ObjectiveDefinition>> objectives;

		private EligibleActivity(ActivityDefinition activity, Map<AssignmentTier, List<ObjectiveDefinition>> objectives)
		{
			this.activity = activity;
			this.objectives = objectives;
		}
	}
}
