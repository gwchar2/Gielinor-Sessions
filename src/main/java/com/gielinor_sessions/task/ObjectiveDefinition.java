package com.gielinor_sessions.task;

import com.gielinor_sessions.task.requirement.Requirement;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntFunction;
import lombok.Getter;

@Getter
public final class ObjectiveDefinition
{
	private final String id;
	private final ObjectiveType type;
	private final CompletionSignal completionSignal;
	private final List<Requirement> requirements;
	private final Map<AssignmentTier, AmountRange> tierRanges;
	private final IntFunction<String> describe;

	public ObjectiveDefinition(String id, ObjectiveType type, CompletionSignal completionSignal,
	    List<Requirement> requirements, Map<AssignmentTier, AmountRange> tierRanges,
	    IntFunction<String> describe)
	{
		this.id = id;
		this.type = type;
		this.completionSignal = completionSignal;
		this.requirements = List.copyOf(requirements);
		this.tierRanges = Map.copyOf(tierRanges);
		this.describe = describe;
	}

	public String describe(int amount)
	{
		return describe.apply(amount);
	}

	public ObjectiveDefinition cappedAt(int cap)
	{
		Map<AssignmentTier, AmountRange> capped = new EnumMap<>(AssignmentTier.class);
		tierRanges.forEach((tier, range) -> {
			int upper = Math.min(range.getUpperInclusive(), cap);
			if (upper > range.getLowerExclusive())
			{
				capped.put(tier, new AmountRange(range.getLowerExclusive(), upper));
			}
		});
		return new ObjectiveDefinition(id, type, completionSignal, requirements, capped, describe);
	}

	@Getter
	public static final class AmountRange
	{
		private final int lowerExclusive;
		private final int upperInclusive;

		public AmountRange(int lowerExclusive, int upperInclusive)
		{
			this.lowerExclusive = lowerExclusive;
			this.upperInclusive = upperInclusive;
		}

		boolean isUsable()
		{
			return lowerExclusive >= 0 && upperInclusive > lowerExclusive;
		}

		int size()
		{
			return upperInclusive - lowerExclusive;
		}

		int amountAt(int offset)
		{
			return lowerExclusive + 1 + offset;
		}
	}
}
