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
	private final Map<AssignmentTier, AmountRange> amounts;
	private final IntFunction<String> describe;

	public ObjectiveDefinition(String id, ObjectiveType type, CompletionSignal completionSignal,
	    List<Requirement> requirements, Map<AssignmentTier, AmountRange> amounts,
	    IntFunction<String> describe)
	{
		this.id = id;
		this.type = type;
		this.completionSignal = completionSignal;
		this.requirements = List.copyOf(requirements);
		this.amounts = Map.copyOf(amounts);
		this.describe = describe;
	}

	public String describe(int amount)
	{
		return describe.apply(amount);
	}

	public static final class AmountRange
	{
		private final int minimum;
		private final int maximum;

		public AmountRange(int minimum, int maximum)
		{
			if (minimum < 1 || maximum < minimum)
			{
				throw new IllegalArgumentException("Expected a positive, ordered objective amount range");
			}
			this.minimum = minimum;
			this.maximum = maximum;
		}

		int roll(Random random)
		{
			return minimum == maximum ? minimum : minimum + random.nextInt(maximum - minimum + 1);
		}
	}
}
