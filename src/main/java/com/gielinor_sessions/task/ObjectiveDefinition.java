package com.gielinor_sessions.task;

import com.gielinor_sessions.task.requirement.Requirement;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.IntFunction;
import lombok.Getter;

@Getter
public final class ObjectiveDefinition
{
	private final String id;
	private final ObjectiveType type;
	private final CompletionSignal completionSignal;
	private final List<Requirement> requirements;
	private final int minimumAmount;
	private final Map<AssignmentTier, Integer> tierCaps;
	private final IntFunction<String> describe;

	public ObjectiveDefinition(String id, ObjectiveType type, CompletionSignal completionSignal,
	    List<Requirement> requirements, int minimumAmount, Map<AssignmentTier, Integer> tierCaps,
	    IntFunction<String> describe)
	{
		this.id = id;
		this.type = type;
		this.completionSignal = completionSignal;
		this.requirements = List.copyOf(requirements);
		if (minimumAmount < 1)
		{
			throw new IllegalArgumentException("Expected a positive minimum objective amount");
		}
		this.minimumAmount = minimumAmount;
		this.tierCaps = Map.copyOf(tierCaps);
		int previousCap = minimumAmount;
		for (AssignmentTier tier : AssignmentTier.values())
		{
			Integer cap = this.tierCaps.get(tier);
			if (cap != null)
			{
				if (cap < previousCap)
				{
					throw new IllegalArgumentException("An objective tier cap must meet the minimum and not decrease");
				}
				previousCap = cap;
			}
		}
		this.describe = describe;
	}

	public String describe(int amount)
	{
		return describe.apply(amount);
	}

	boolean supports(AssignmentTier tier)
	{
		return tierCaps.containsKey(tier);
	}

	int rollAmount(AssignmentTier tier, Random random)
	{
		int cap = tierCaps.get(tier);
		return cap == minimumAmount ? minimumAmount : minimumAmount + random.nextInt(cap - minimumAmount + 1);
	}
}
