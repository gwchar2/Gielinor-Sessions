package com.gielinor_sessions.ui;

import com.gielinor_sessions.session.TaskSession;
import com.gielinor_sessions.task.AssignmentTier;
import com.gielinor_sessions.task.ObjectiveType;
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
	CancelIntent cancelIntent;

	public static TaskPanelView of(TaskSession session, TaskOffer offer, boolean canRoll, String notice)
	{
		return of(session, offer, canRoll, notice, null);
	}

	public static TaskPanelView of(TaskSession session, TaskOffer offer, boolean canRoll, String notice,
	    CancelIntent cancelIntent)
	{
		if (offer != null)
		{
			return new TaskPanelView(offer.getTask().getDescription(), tierLabel(offer.getTask().getAssignmentTier()),
			    "", "", notice, offer.getId(), canRoll, null);
		}
		if (session == null)
		{
			return new TaskPanelView("", "", "", "", notice, 0, canRoll, null);
		}
		String elapsed = session.getTask().getObjectiveType() == ObjectiveType.ELAPSED_TIME
		    ? "" : "Elapsed Time: " + duration(session.getElapsedMillis());
		return new TaskPanelView(session.getTask().getDescription(), tierLabel(session.getTask().getAssignmentTier()),
		    formatProgress(session), elapsed, notice, 0, canRoll, cancelIntent);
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
	@Value
	public static class CancelIntent
	{
		TaskOffer.Context context;
		long sessionInstance;

		public boolean matches(TaskOffer.Context current)
		{
			return context.equals(current);
		}
	}

}
