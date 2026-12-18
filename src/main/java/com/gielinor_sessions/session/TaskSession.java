package com.gielinor_sessions.session;

import com.gielinor_sessions.task.CompletionSignal;
import com.gielinor_sessions.task.RolledTask;
import java.util.Objects;
import lombok.Value;

@Value
public class TaskSession
{
	public enum Status
	{
		ACTIVE,
		COMPLETE,
		CANCELLED
	}

	RolledTask task;
	Status status;
	int progress;
	long acceptedAtMillis;
	long elapsedMillis;
	Integer lastCounter;

	public TaskSession(RolledTask task, Status status, int progress, long acceptedAtMillis, long elapsedMillis,
	    Integer lastCounter)
	{
		Objects.requireNonNull(status);
		Objects.requireNonNull(task.getType());
		Objects.requireNonNull(task.getAssignmentTier());
		Objects.requireNonNull(task.getObjectiveType());
		validateText(task.getActivityId());
		validateText(task.getActivityName());
		validateText(task.getObjectiveId());
		validateText(task.getDescription());
		CompletionSignal signal = task.getCompletionSignal();
		Objects.requireNonNull(signal.getType());
		validateText(signal.getTargetId());
		if (signal.getType() == CompletionSignal.Type.EXACT_SKILL_XP_GAIN)
		{
			validateText(signal.getSkillId());
			if (signal.getExactXp() == null || signal.getExactXp() <= 0)
			{
				throw new IllegalArgumentException("Invalid exact skill XP target");
			}
		}
		else if (signal.getSkillId() != null || signal.getExactXp() != null)
		{
			throw new IllegalArgumentException("Unexpected exact XP parameters");
		}
		if (task.getAmount() <= 0 || progress < 0 || progress > task.getAmount()
		    || (status == Status.COMPLETE) != (progress == task.getAmount())
		    || acceptedAtMillis < 0 || elapsedMillis < 0 || (lastCounter != null && lastCounter < 0))
		{
			throw new IllegalArgumentException("Invalid session progress");
		}
		this.task = task;
		this.status = status;
		this.progress = progress;
		this.acceptedAtMillis = acceptedAtMillis;
		this.elapsedMillis = elapsedMillis;
		this.lastCounter = lastCounter;
	}

	private static void validateText(String text)
	{
		if (text == null || text.isBlank())
		{
			throw new IllegalArgumentException("Missing session task metadata");
		}
	}
}
