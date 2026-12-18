package com.gielinor_sessions.session;

import com.gielinor_sessions.task.CompletionSignal;
import com.gielinor_sessions.task.RolledTask;
import java.time.Clock;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;
import lombok.extern.slf4j.Slf4j;

/** Client-thread observations and load callbacks, with a synchronized plugin shutdown checkpoint. */
@Slf4j
public final class TaskSessionService
{
	public enum Availability
	{
		UNAVAILABLE,
		LOADING,
		LOAD_FAILED,
		READY
	}
	private static final long CHECKPOINT_MILLIS = 15_000;
	private static final long MILLIS_PER_MINUTE = TimeUnit.MINUTES.toMillis(1);
	private final TaskSessionStore store;
	private final LongSupplier nanoTime;
	private final Clock clock;
	private boolean enabled;
	private String profile;
	private long generation;
	private long taskInstance;
	private Availability availability = Availability.UNAVAILABLE;
	private TaskSession session;
	private long startedNanos;
	private long resumedMillis;
	private long lastCheckpointMillis;

	public TaskSessionService(TaskSessionStore store, LongSupplier nanoTime, Clock clock)
	{
		this.store = store;
		this.nanoTime = nanoTime;
		this.clock = clock;
	}

	public synchronized void start()
	{
		enabled = true;
	}

	public synchronized void stop()
	{
		enabled = false;
		suspend();
	}

	public synchronized void activate(String activeProfile)
	{
		if (!enabled || activeProfile.equals(profile))
		{
			return;
		}
		suspend();
		profile = activeProfile;
		availability = Availability.LOADING;
		long request = ++generation;
		store.load(activeProfile, result -> restore(request, result));
	}

	private synchronized void restore(long request, TaskSessionStore.LoadResult result)
	{
		if (generation != request)
		{
			log.debug("Ignoring stale task session load");
			return;
		}
		if (!result.isSuccess())
		{
			availability = Availability.LOAD_FAILED;
			log.debug("Task session load failed. Acceptance and writes remain disabled for this activation");
			return;
		}
		availability = Availability.READY;
		TaskSession restored = result.getSession();
		if (restored != null)
		{
			session = new TaskSession(restored.getTask(), restored.getStatus(),
			    restored.getProgress(), restored.getAcceptedAtMillis(), restored.getElapsedMillis(), null);
			taskInstance++;
			startTimer(session.getElapsedMillis());
			log.debug("Restored task {} at {}/{}", session.getTask().getActivityId(),
			    session.getProgress(), session.getTask().getAmount());
		}
	}

	public synchronized void suspend()
	{
		if (isActive())
		{
			tick();
			if (isActive())
			{
				checkpoint(snapshot());
			}
		}
		generation++;
		profile = null;
		availability = Availability.UNAVAILABLE;
		session = null;
	}

	public synchronized boolean accept(RolledTask task, Integer initialCounter)
	{
		if (availability != Availability.READY || isActive())
		{
			return false;
		}
		TaskSession accepted = new TaskSession(task, TaskSession.Status.ACTIVE, 0, clock.millis(), 0, initialCounter);
		taskInstance++;
		startTimer(0);
		checkpoint(accepted);
		log.debug("Accepted task {} objective {}", task.getActivityId(), task.getObjectiveId());
		return true;
	}

	/** A transient identity for the current activation of an accepted task. */
	public synchronized long activeInstance()
	{
		return isActive() ? taskInstance : 0;
	}

	public synchronized boolean cancel(long expectedInstance)
	{
		if (!isActive() || taskInstance != expectedInstance)
		{
			return false;
		}
		TaskSession current = snapshot();
		if (current.getStatus() == TaskSession.Status.COMPLETE)
		{
			checkpoint(current);
			return false;
		}
		checkpoint(new TaskSession(current.getTask(), TaskSession.Status.CANCELLED,
		    current.getProgress(), current.getAcceptedAtMillis(), current.getElapsedMillis(), current.getLastCounter()));
		log.debug("Cancelled task {} at {}/{}", current.getTask().getActivityId(),
		    current.getProgress(), current.getTask().getAmount());
		return true;
	}

	public synchronized Availability availability()
	{
		return availability;
	}

	public synchronized Optional<TaskSession> current()
	{
		return Optional.ofNullable(isActive() ? snapshot() : session);
	}

	/**
	 * Advance a matching monotonic count. A lower value or duplicate cannot add progress.
	 * Spendable balances and event-only deltas require separate observation semantics.
	 */
	public synchronized void observeCounter(CompletionSignal.Type type, String targetId, int total)
	{
		if (!matches(type, targetId) || total < 0)
		{
			return;
		}
		switch (type)
		{
			case BOSS_KILL_COUNT:
			case ENCOUNTER_CLEAR_COUNT:
			case CLUE_COMPLETION_COUNT:
			case MINIGAME_ROUND_COUNT:
			case MINIGAME_WIN_COUNT:
				observeTotal(total, null);
				break;
			default:
				break;
		}
	}

	public synchronized void observeSkillXp(String skillId, int total)
	{
		if (!isActive() || total < 0)
		{
			return;
		}
		CompletionSignal signal = session.getTask().getCompletionSignal();
		if (matches(CompletionSignal.Type.SKILL_XP_GAIN, skillId))
		{
			observeTotal(total, null);
		}
		else if (signal.getType() == CompletionSignal.Type.EXACT_SKILL_XP_GAIN
		    && skillId.equals(signal.getSkillId()))
		{
			observeTotal(total, signal.getExactXp());
		}
	}

	private void observeTotal(int total, Integer exactXp)
	{
		Integer previous = session.getLastCounter();
		if (previous == null)
		{
			changeProgress(session.getProgress(), total, elapsedMillis());
		}
		else if (total > previous)
		{
			int difference = total - previous;
			int increment = exactXp == null ? difference : difference == exactXp ? 1 : 0;
			int progress = (int) Math.min(session.getTask().getAmount(), (long) session.getProgress() + increment);
			changeProgress(progress, total, elapsedMillis());
		}
	}

	public synchronized void observeComplete(CompletionSignal.Type type, String targetId)
	{
		if (matches(type, targetId) && (type == CompletionSignal.Type.DIARY_TASK_STATUS
		    || type == CompletionSignal.Type.QUEST_STATUS || type == CompletionSignal.Type.COMBAT_ACHIEVEMENT_STATUS))
		{
			changeProgress(session.getTask().getAmount(), null, elapsedMillis());
		}
	}

	public synchronized void tick()
	{
		if (!isActive())
		{
			return;
		}
		TaskSession updated = snapshot();
		if (updated.getStatus() == TaskSession.Status.COMPLETE
		    || updated.getElapsedMillis() - lastCheckpointMillis >= CHECKPOINT_MILLIS)
		{
			checkpoint(updated);
		}
	}

	private TaskSession snapshot()
	{
		long elapsed = elapsedMillis();
		if (session.getTask().getCompletionSignal().getType() == CompletionSignal.Type.ELAPSED_TIME)
		{
			int progress = (int) Math.min(session.getTask().getAmount(), elapsed / MILLIS_PER_MINUTE);
			return withProgress(progress, session.getLastCounter(), elapsed);
		}
		return withProgress(session.getProgress(), session.getLastCounter(), elapsed);
	}

	private void changeProgress(int progress, Integer counter, long elapsed)
	{
		TaskSession updated = withProgress(progress, counter, elapsed);
		if (updated.getStatus() == TaskSession.Status.COMPLETE)
		{
			checkpoint(updated);
		}
		else
		{
			session = updated;
		}
	}

	private TaskSession withProgress(int progress, Integer counter, long elapsed)
	{
		TaskSession.Status status = progress == session.getTask().getAmount()
		    ? TaskSession.Status.COMPLETE : TaskSession.Status.ACTIVE;
		return new TaskSession(session.getTask(), status, progress, session.getAcceptedAtMillis(), elapsed, counter);
	}

	private boolean matches(CompletionSignal.Type type, String targetId)
	{
		if (!isActive())
		{
			return false;
		}
		CompletionSignal signal = session.getTask().getCompletionSignal();
		return signal.getType() == type && signal.getTargetId().equals(targetId);
	}

	private boolean isActive()
	{
		return session != null && session.getStatus() == TaskSession.Status.ACTIVE;
	}

	private void checkpoint(TaskSession updated)
	{
		session = updated;
		lastCheckpointMillis = updated.getElapsedMillis();
		if (updated.getStatus() == TaskSession.Status.COMPLETE)
		{
			log.debug("Completed task {} via {}", updated.getTask().getActivityId(),
			    updated.getTask().getCompletionSignal().getType());
		}
		store.save(profile, updated);
	}

	private void startTimer(long accruedMillis)
	{
		startedNanos = nanoTime.getAsLong();
		resumedMillis = accruedMillis;
		lastCheckpointMillis = accruedMillis;
	}

	private long elapsedMillis()
	{
		long onlineMillis = TimeUnit.NANOSECONDS.toMillis(nanoTime.getAsLong() - startedNanos);
		return resumedMillis + Math.min(Long.MAX_VALUE - resumedMillis, Math.max(0, onlineMillis));
	}
}
