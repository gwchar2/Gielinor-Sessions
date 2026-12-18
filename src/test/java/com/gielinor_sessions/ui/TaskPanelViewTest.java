package com.gielinor_sessions.ui;

import com.gielinor_sessions.session.TaskSession;
import com.gielinor_sessions.task.AssignmentTier;
import com.gielinor_sessions.task.CompletionSignal;
import com.gielinor_sessions.task.ObjectiveType;
import com.gielinor_sessions.task.RolledTask;
import com.gielinor_sessions.task.TaskFilters;
import com.gielinor_sessions.task.TaskType;
import java.util.Map;
import java.util.Set;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class TaskPanelViewTest
{
	@Test
	public void verifiesOfferIdProfileWorldAndGeneration()
	{
		TaskOffer.Context context = new TaskOffer.Context("account-a", 301, 2);
		TaskOffer offer = new TaskOffer(5, context, xpTask(),
		    new TaskFilters(Set.of(TaskType.SKILLING), Set.of(AssignmentTier.EASY), Set.of(), Map.of()));
		assertTrue(offer.matches(5, new TaskOffer.Context("account-a", 301, 2)));
		assertFalse(offer.matches(6, context));
		assertFalse(offer.matches(5, new TaskOffer.Context("account-b", 301, 2)));
		assertFalse(offer.matches(5, new TaskOffer.Context("account-a", 302, 2)));
		assertFalse(offer.matches(5, new TaskOffer.Context("account-a", 301, 3)));
		assertFalse(offer.matches(5, null));
	}

	@Test
	public void showsRestoredProgressAndComparesOnlyDisplayedElapsedSeconds()
	{
		TaskPanelView first = TaskPanelView.of(new TaskSession(xpTask(), TaskSession.Status.ACTIVE,
		    1_200, 10, 42_701, 1_230), null, false, "Task in progress.");
		TaskPanelView sameSecond = TaskPanelView.of(new TaskSession(xpTask(), TaskSession.Status.ACTIVE,
		    1_200, 10, 42_900, 1_230), null, false, "Task in progress.");

		assertEquals("Gain 5,000 Crafting XP", first.getDescription());
		assertEquals("Easy", first.getTier());
		assertEquals("Progress: 1,200 / 5,000 XP", first.getProgress());
		assertEquals("Elapsed Time: 00:42", first.getElapsed());
		assertEquals(first, sameSecond);
		assertFalse(first.isCanRoll());
		assertEquals(0, first.getOfferId());
	}

	@Test
	public void capsTimedProgressAtTheTargetAndOmitsRedundantElapsedRow()
	{
		RolledTask task = new RolledTask(TaskType.SKILLING, "skilling.crafting", "Crafting",
		    AssignmentTier.EASY, "train", ObjectiveType.ELAPSED_TIME, "Train for 2 minutes", 2,
		    new CompletionSignal(CompletionSignal.Type.ELAPSED_TIME, "CRAFTING"));
		TaskPanelView view = TaskPanelView.of(new TaskSession(task, TaskSession.Status.COMPLETE, 2,
		    10, 121_300, null), null, true, "Task complete.");

		assertEquals("Progress: 02:00 / 02:00", view.getProgress());
		assertEquals("", view.getElapsed());
		assertTrue(view.isCanRoll());
	}

	@Test
	public void exposesCancelOnlyWithTheMatchingPanelContext()
	{
		TaskOffer.Context context = new TaskOffer.Context("account-a", 301, 2);
		TaskPanelView.CancelIntent intent = new TaskPanelView.CancelIntent(context, 5);
		TaskPanelView view = TaskPanelView.of(new TaskSession(xpTask(), TaskSession.Status.ACTIVE,
		    24, 10, 800, 70), null, false, "Task in progress.", intent);

		assertEquals(5, view.getCancelIntent().getSessionInstance());
		assertTrue(intent.matches(context));
		assertFalse(intent.matches(new TaskOffer.Context("account-b", 301, 2)));
		assertFalse(intent.matches(new TaskOffer.Context("account-a", 302, 2)));
		assertFalse(intent.matches(new TaskOffer.Context("account-a", 301, 3)));
		assertFalse(intent.matches(null));
	}

	private static RolledTask xpTask()
	{
		return new RolledTask(TaskType.SKILLING, "skilling.crafting", "Crafting", AssignmentTier.EASY,
		    "gain-xp", ObjectiveType.EXPERIENCE_GAIN, "Gain 5,000 Crafting XP", 5_000,
		    new CompletionSignal(CompletionSignal.Type.SKILL_XP_GAIN, "CRAFTING"));
	}
}
