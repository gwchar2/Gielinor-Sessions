package com.gielinor_sessions.ui;

import com.gielinor_sessions.session.TaskSession;
import com.gielinor_sessions.task.AssignmentTier;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import lombok.Value;

@Value
public class TaskPanelView
{
	String description;
	String tier;
	String progress;
	String elapsed;
	String notice;
	long offerId;
	boolean canRoll;

	public static TaskPanelView of(TaskSession session, TaskOffer offer, boolean canRoll, String notice)
	{
		if (offer != null)
		{
			return new TaskPanelView(offer.getTask().getDescription(), tierLabel(offer.getTask().getAssignmentTier()),
			    "", "", notice, offer.getId(), canRoll);
		}
		if (session == null)
		{
			return new TaskPanelView("", "", "", "", notice, 0, canRoll);
		}
		return new TaskPanelView(session.getTask().getDescription(), tierLabel(session.getTask().getAssignmentTier()),
		    formatProgress(session), "Elapsed Time: " + duration(session.getElapsedMillis()), notice, 0, canRoll);
	}

	private static String tierLabel(AssignmentTier tier)
	{
		String name = tier.name();
		return name.substring(0, 1) + name.substring(1).toLowerCase(Locale.ROOT);
	}

	static String formatProgress(TaskSession session)
	{
		int target = session.getTask().getAmount();
		switch (session.getTask().getObjectiveType())
		{
			case ELAPSED_TIME:
				long targetMillis = TimeUnit.MINUTES.toMillis(target);
				return "Progress: " + duration(Math.min(targetMillis, session.getElapsedMillis()))
				    + " / " + duration(targetMillis);
			case EXPERIENCE_GAIN:
				return numbers(session.getProgress(), target, " XP");
			case ITEM_PRODUCTION:
				return numbers(session.getProgress(), target, " items");
			default:
				return numbers(session.getProgress(), target, "");
		}
	}

	private static String numbers(int progress, int target, String unit)
	{
		return String.format(Locale.ROOT, "Progress: %,d / %,d%s", progress, target, unit);
	}

	static String duration(long millis)
	{
		long seconds = TimeUnit.MILLISECONDS.toSeconds(millis);
		return String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60);
	}
}
