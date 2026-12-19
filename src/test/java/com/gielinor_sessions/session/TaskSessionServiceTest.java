package com.gielinor_sessions.session;

import com.gielinor_sessions.task.AssignmentTier;
import com.gielinor_sessions.task.CompletionSignal;
import com.gielinor_sessions.task.ObjectiveType;
import com.gielinor_sessions.task.RolledTask;
import com.gielinor_sessions.task.TaskType;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class TaskSessionServiceTest
{
	private static final String STANDARD = "standard-a";
	private static final String BETA = "beta-a";
	private final AtomicLong nanos = new AtomicLong();
	private final MemoryStore store = new MemoryStore();
	private final TaskSessionService service = new TaskSessionService(store, nanos::get,
	    Clock.fixed(Instant.ofEpochMilli(50_000), ZoneOffset.UTC));

	@Test
	public void pausesOfflineRestoresExactTargetAndCompletesAtOnlineDuration()
	{
		RolledTask task = task(2, ObjectiveType.ELAPSED_TIME,
		    new CompletionSignal(CompletionSignal.Type.ELAPSED_TIME, "CRAFTING"));
		activate(STANDARD);
		assertTrue(service.accept(task, null));
		assertFalse(service.accept(task, null));

		advance(60);
		service.tick();
		assertEquals(1, store.sessions.get(STANDARD).getProgress());
		service.suspend();
		advance(120);
		activate(STANDARD);

		TaskSession resumed = service.current().orElseThrow();
		assertEquals(task, resumed.getTask());
		assertEquals(50_000, resumed.getAcceptedAtMillis());
		assertEquals(60_000, resumed.getElapsedMillis());
		assertEquals(1, resumed.getProgress());

		advance(60);
		service.tick();
		advance(120);
		assertEquals(TaskSession.Status.COMPLETE, store.sessions.get(STANDARD).getStatus());
		assertEquals(120_000, service.current().orElseThrow().getElapsedMillis());
	}

	@Test
	public void ignoresStaleLoadsAndBlocksWritesAfterFailure()
	{
		service.start();
		service.activate(STANDARD);
		assertEquals(TaskSessionService.Availability.LOADING, service.availability());
		assertFalse(service.accept(skillXp(10), 100));
		service.activate(BETA);
		store.reply(STANDARD, new TaskSessionStore.LoadResult(true,
		    new TaskSession(skillXp(10), TaskSession.Status.ACTIVE, 2, 5, 10, 102)));
		assertTrue(service.current().isEmpty());
		assertFalse(service.accept(skillXp(10), 100));

		store.reply(BETA, new TaskSessionStore.LoadResult(false, null));
		assertEquals(TaskSessionService.Availability.LOAD_FAILED, service.availability());
		assertFalse(service.accept(skillXp(10), 100));
		service.suspend();
		assertEquals(0, store.writes);
	}

	@Test
	public void writesFinalCheckpointOnStopAndIgnoresCallbacksFromPreviousActivation()
	{
		activate(STANDARD);
		assertTrue(service.accept(skillXp(20), 100));
		advance(5);
		service.stop();
		assertEquals(5_000, store.sessions.get(STANDARD).getElapsedMillis());
		service.activate(BETA);
		assertFalse(store.requests.containsKey(BETA));

		service.start();
		service.activate(STANDARD);
		Consumer<TaskSessionStore.LoadResult> old = store.requests.remove(STANDARD);
		service.suspend();
		service.activate(STANDARD);
		old.accept(new TaskSessionStore.LoadResult(true, null));
		assertFalse(service.accept(skillXp(20), 100));
		store.reply(STANDARD, new TaskSessionStore.LoadResult(true, store.sessions.get(STANDARD)));
		assertTrue(service.current().isPresent());
	}

	@Test
	public void rebaselinesAfterLogoutAndIgnoresDuplicateOrLowerAbsoluteTotals()
	{
		activate(STANDARD);
		assertTrue(service.accept(skillXp(100), 100));
		service.observeSkillXp("CRAFTING", 100);
		service.observeSkillXp("COOKING", 200);
		service.observeSkillXp("CRAFTING", 120);
		service.observeSkillXp("CRAFTING", 119);
		service.observeSkillXp("CRAFTING", 120);
		assertEquals(20, service.current().orElseThrow().getProgress());

		service.suspend();
		activate(STANDARD);
		service.observeSkillXp("CRAFTING", 1000);
		assertEquals(20, service.current().orElseThrow().getProgress());
		service.observeSkillXp("CRAFTING", 1080);
		assertEquals(TaskSession.Status.COMPLETE, service.current().orElseThrow().getStatus());
	}

	@Test
	public void bossTaskResumesFromTheFirstOnlineTotalAndCountsOnlyPersonalTargetIncreases()
	{
		CompletionSignal scurrius = new CompletionSignal(CompletionSignal.Type.BOSS_KILL_COUNT, "boss.scurrius");
		RolledTask bossTask = new RolledTask(TaskType.BOSS_KILL, scurrius.getTargetId(), "Scurrius",
		    AssignmentTier.EASY, "kill-count", ObjectiveType.KILL_COUNT, "Kill Scurrius 4 times.", 4, scurrius);
		activate(STANDARD);
		assertTrue(service.accept(bossTask, 12));
		service.observeCounter(scurrius.getType(), "boss.giant-mole", 100);
		service.observeCounter(scurrius.getType(), scurrius.getTargetId(), 13);
		service.observeCounter(scurrius.getType(), scurrius.getTargetId(), 13);
		service.observeCounter(scurrius.getType(), scurrius.getTargetId(), 12);
		assertEquals(1, service.current().orElseThrow().getProgress());

		service.suspend();
		activate(BETA);
		service.observeCounter(scurrius.getType(), scurrius.getTargetId(), 100);
		assertTrue(service.current().isEmpty());
		service.suspend();
		activate(STANDARD);
		service.observeCounter(scurrius.getType(), scurrius.getTargetId(), 43);
		assertEquals(1, service.current().orElseThrow().getProgress());
		service.observeCounter(scurrius.getType(), scurrius.getTargetId(), 46);
		assertEquals(TaskSession.Status.COMPLETE, service.current().orElseThrow().getStatus());
		assertEquals(4, service.current().orElseThrow().getProgress());
	}

	@Test
	public void checkpointsFrequentProgressOnThePeriodicTick()
	{
		activate(STANDARD);
		assertTrue(service.accept(skillXp(100), 100));
		service.observeSkillXp("CRAFTING", 120);
		service.observeSkillXp("CRAFTING", 130);
		advance(14);
		service.tick();
		assertEquals(1, store.writes);
		assertEquals(30, service.current().orElseThrow().getProgress());

		advance(1);
		service.tick();
		assertEquals(2, store.writes);
		assertEquals(30, store.sessions.get(STANDARD).getProgress());
	}

	@Test
	public void exactXpMatchesOneItemAndAdvancesBaselineOnOtherGains()
	{
		activate(STANDARD);
		CompletionSignal recipe = new CompletionSignal(CompletionSignal.Type.EXACT_SKILL_XP_GAIN,
		    "recipe.example", "CRAFTING", 186);
		assertTrue(service.accept(task(3, ObjectiveType.ITEM_PRODUCTION, recipe), 1000));
		service.observeSkillXp("CRAFTING", 1372);
		service.observeSkillXp("CRAFTING", 1372);
		service.observeSkillXp("COOKING", 1558);
		assertEquals(0, service.current().orElseThrow().getProgress());
		service.observeSkillXp("CRAFTING", 1558);
		assertEquals(1, service.current().orElseThrow().getProgress());
	}

	@Test
	public void matchesOnlyAssignedDiaryAndDoesNotReplayCompletion()
	{
		activate(STANDARD);
		CompletionSignal signal = new CompletionSignal(CompletionSignal.Type.DIARY_TASK_STATUS, "draynor");
		assertTrue(service.accept(task(1, ObjectiveType.DIARY_COMPLETION, signal), null));
		service.observeComplete(signal.getType(), "wrong");
		assertEquals(0, service.current().orElseThrow().getProgress());
		service.observeComplete(signal.getType(), signal.getTargetId());
		service.observeComplete(signal.getType(), signal.getTargetId());
		assertEquals(1, service.current().orElseThrow().getProgress());
		assertEquals(2, store.writes);
	}

	@Test
	public void cancelPersistsProgressAndElapsedAndCanBeReplacedAfterReload()
	{
		activate(STANDARD);
		assertTrue(service.accept(skillXp(100), 100));
		long cancelledInstance = service.activeInstance();
		service.observeSkillXp("CRAFTING", 130);
		advance(12);

		assertTrue(service.cancel(cancelledInstance));
		TaskSession cancelled = store.sessions.get(STANDARD);
		assertEquals(TaskSession.Status.CANCELLED, cancelled.getStatus());
		assertEquals(30, cancelled.getProgress());
		assertEquals(12_000, cancelled.getElapsedMillis());
		assertEquals(0, service.activeInstance());
		assertFalse(service.cancel(cancelledInstance));

		service.observeSkillXp("CRAFTING", 500);
		advance(30);
		service.tick();
		service.suspend();
		activate(STANDARD);
		TaskSession restored = service.current().orElseThrow();
		assertEquals(TaskSession.Status.CANCELLED, restored.getStatus());
		assertEquals(cancelled.getProgress(), restored.getProgress());
		assertEquals(cancelled.getElapsedMillis(), restored.getElapsedMillis());
		assertTrue(service.accept(skillXp(30), 500));
		assertFalse(service.cancel(cancelledInstance));
		assertEquals(TaskSession.Status.ACTIVE, service.current().orElseThrow().getStatus());
	}

	@Test
	public void oldCancelIntentCannotCancelSameAssignmentAfterReactivation()
	{
		activate(STANDARD);
		assertTrue(service.accept(skillXp(100), 100));
		long oldInstance = service.activeInstance();
		service.suspend();
		activate(STANDARD);

		assertFalse(service.cancel(oldInstance));
		assertTrue(service.cancel(service.activeInstance()));
	}

	@Test
	public void cancellationCannotOverrideTimedCompletionAlreadyReached()
	{
		RolledTask timed = task(1, ObjectiveType.ELAPSED_TIME,
		    new CompletionSignal(CompletionSignal.Type.ELAPSED_TIME, "CRAFTING"));
		activate(STANDARD);
		assertTrue(service.accept(timed, null));
		long instance = service.activeInstance();
		advance(60);

		assertFalse(service.cancel(instance));
		assertEquals(TaskSession.Status.COMPLETE, store.sessions.get(STANDARD).getStatus());
		assertEquals(1, service.current().orElseThrow().getProgress());
	}

	@Test
	public void completesRecoveredQuestOnlyForTheMatchingQuestAndActiveProfile()
	{
		RolledTask quest = new RolledTask(TaskType.QUEST, "quest.cooks-assistant", "Cook's Assistant",
		    AssignmentTier.EASY, "complete", ObjectiveType.QUEST_COMPLETION, "Complete Cook's Assistant", 1,
		    new CompletionSignal(CompletionSignal.Type.QUEST_STATUS, "COOKS_ASSISTANT"));
		activate(STANDARD);
		assertTrue(service.accept(quest, null));

		activate(BETA);
		service.observeComplete(CompletionSignal.Type.QUEST_STATUS, "COOKS_ASSISTANT");
		assertTrue(service.current().isEmpty());
		assertEquals(TaskSession.Status.ACTIVE, store.sessions.get(STANDARD).getStatus());

		activate(STANDARD);
		assertEquals(quest, service.current().orElseThrow().getTask());
		service.observeComplete(CompletionSignal.Type.QUEST_STATUS, "RUNE_MYSTERIES");
		assertEquals(0, service.current().orElseThrow().getProgress());
		service.observeComplete(CompletionSignal.Type.QUEST_STATUS, "COOKS_ASSISTANT");
		assertEquals(TaskSession.Status.COMPLETE, store.sessions.get(STANDARD).getStatus());
		assertEquals(1, store.sessions.get(STANDARD).getProgress());
	}

	private void activate(String profile)
	{
		service.start();
		service.activate(profile);
		store.reply(profile, new TaskSessionStore.LoadResult(true, store.sessions.get(profile)));
	}

	private void advance(long seconds)
	{
		nanos.addAndGet(TimeUnit.SECONDS.toNanos(seconds));
	}

	private static RolledTask skillXp(int amount)
	{
		return task(amount, ObjectiveType.EXPERIENCE_GAIN,
		    new CompletionSignal(CompletionSignal.Type.SKILL_XP_GAIN, "CRAFTING"));
	}

	private static RolledTask task(int amount, ObjectiveType objective, CompletionSignal signal)
	{
		return new RolledTask(objective == ObjectiveType.DIARY_COMPLETION ? TaskType.ACHIEVEMENT_DIARY : TaskType.SKILLING,
		    "test.activity", "Activity", AssignmentTier.EASY, "test.objective", objective, "Finish the test", amount, signal);
	}

	private static final class MemoryStore implements TaskSessionStore
	{
		private final Map<String, Consumer<LoadResult>> requests = new HashMap<>();
		private final Map<String, TaskSession> sessions = new HashMap<>();
		private int writes;

		@Override
		public void load(String profile, Consumer<LoadResult> callback)
		{
			requests.put(profile, callback);
		}

		@Override
		public void save(String profile, TaskSession session)
		{
			writes++;
			sessions.put(profile, session);
		}

		private void reply(String profile, LoadResult result)
		{
			requests.remove(profile).accept(result);
		}
	}
}
