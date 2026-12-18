package com.gielinor_sessions.task;

import com.gielinor_sessions.player_state_domain.PlayerState;
import com.gielinor_sessions.task.ObjectiveDefinition.AmountRange;
import com.gielinor_sessions.task.requirement.Requirement;
import com.gielinor_sessions.task.requirement.Requirement.Status;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.Iterator;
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

			List<EligibleObjective> objectives = new ArrayList<>();
			Status activityStatus = combine(check(activity.getRequirements(), playerState), availability.apply(activity));
			for (ObjectiveDefinition objective : activity.getObjectives())
			{
				Map<AssignmentTier, AmountRange> bands = eligibleBands(activity, objective, filters);
				if (bands.isEmpty())
				{
					continue;
				}
				matchedFilters = true;
				Status status = combine(activityStatus, check(objective.getRequirements(), playerState));
				if (status == Status.MET)
				{
					objectives.add(new EligibleObjective(objective, bands));
				}
				unverified |= status == Status.UNKNOWN;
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
		EligibleObjective selected = choose(choice.objectives);
		ObjectiveDefinition objective = selected.definition;
		int size = selected.bands.values().stream().mapToInt(AmountRange::size).sum();
		int offset = size == 1 ? 0 : random.nextInt(size);
		Iterator<Map.Entry<AssignmentTier, AmountRange>> bands = selected.bands.entrySet().iterator();
		Map.Entry<AssignmentTier, AmountRange> band = bands.next();
		while (offset >= band.getValue().size())
		{
			offset -= band.getValue().size();
			band = bands.next();
		}
		AssignmentTier tier = band.getKey();
		int amount = band.getValue().amountAt(offset);
		RolledTask task = new RolledTask(type, choice.activity.getId(), choice.activity.getName(), tier,
		    objective.getId(), objective.getType(), objective.describe(amount), amount, objective.getCompletionSignal());
		log.debug("Rolled activity {} at tier {} with objective {} and target {}",
		    task.getActivityId(), tier, task.getObjectiveId(), amount);
		return new Result(task, null);
	}

	public boolean remainsEligible(RolledTask task, List<ActivityDefinition> catalogue, PlayerState playerState,
	    TaskFilters filters, Function<ActivityDefinition, Status> availability)
	{
		for (ActivityDefinition activity : catalogue)
		{
			if (activity.getType() != task.getType() || !activity.getId().equals(task.getActivityId())
			    || !filters.allows(activity))
			{
				continue;
			}
			if (check(activity.getRequirements(), playerState) != Status.MET || availability.apply(activity) != Status.MET)
			{
				return false;
			}
			for (ObjectiveDefinition objective : activity.getObjectives())
			{
				if (!objective.getId().equals(task.getObjectiveId()) || objective.getType() != task.getObjectiveType()
				    || !objective.getCompletionSignal().equals(task.getCompletionSignal()))
				{
					continue;
				}
				AmountRange band = eligibleBands(activity, objective, filters).get(task.getAssignmentTier());
				return band != null && task.getAmount() > band.getLowerExclusive()
				    && task.getAmount() <= band.getUpperInclusive()
				    && check(objective.getRequirements(), playerState) == Status.MET;
			}
		}
		return false;
	}

	private static Map<AssignmentTier, AmountRange> eligibleBands(ActivityDefinition activity,
	    ObjectiveDefinition objective, TaskFilters filters)
	{
		Map<AssignmentTier, AmountRange> bands = new EnumMap<>(AssignmentTier.class);
		int previousUpper = 0;
		for (AssignmentTier tier : AssignmentTier.values())
		{
			AmountRange range = objective.getTierRanges().get(tier);
			if (tier.compareTo(activity.getBaseTier()) < 0 || range == null)
			{
				continue;
			}
			if (!range.isUsable() || range.getLowerExclusive() < previousUpper)
			{
				log.debug("Ignoring invalid or out-of-order amount band for {} objective {} tier {}: ({}, {}], previous upper {}",
				    activity.getId(), objective.getId(), tier, range.getLowerExclusive(), range.getUpperInclusive(),
				    previousUpper);
				continue;
			}
			previousUpper = range.getUpperInclusive();
			if (filters.allows(activity.getType(), tier, objective))
			{
				bands.put(tier, range);
			}
		}
		return bands;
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
		private final List<EligibleObjective> objectives;

		private EligibleActivity(ActivityDefinition activity, List<EligibleObjective> objectives)
		{
			this.activity = activity;
			this.objectives = objectives;
		}
	}

	private static final class EligibleObjective
	{
		private final ObjectiveDefinition definition;
		private final Map<AssignmentTier, AmountRange> bands;

		private EligibleObjective(ObjectiveDefinition definition, Map<AssignmentTier, AmountRange> bands)
		{
			this.definition = definition;
			this.bands = bands;
		}
	}
}
