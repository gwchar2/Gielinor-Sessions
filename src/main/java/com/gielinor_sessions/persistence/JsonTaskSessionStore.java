package com.gielinor_sessions.persistence;

import com.gielinor_sessions.session.TaskSession;
import com.gielinor_sessions.session.TaskSessionStore;
import com.gielinor_sessions.task.AssignmentTier;
import com.gielinor_sessions.task.CompletionSignal;
import com.gielinor_sessions.task.ObjectiveType;
import com.gielinor_sessions.task.RolledTask;
import com.gielinor_sessions.task.TaskType;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.NoSuchFileException;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.function.Consumer;
import javax.inject.Inject;
import javax.inject.Singleton;
import lombok.extern.slf4j.Slf4j;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.util.Filepath;

@Slf4j
@Singleton
public final class JsonTaskSessionStore implements TaskSessionStore
{
	private static final int SCHEMA_VERSION = 1;
	private final Gson gson;
	// RuneLite 1.13.10 binds one scheduled worker. Its submission order includes final checkpoints.
	private final ScheduledExecutorService executor;
	private final ClientThread clientThread;
	private Filepath directory;

	@Inject
	public JsonTaskSessionStore(Gson gson, ScheduledExecutorService executor, ClientThread clientThread)
	{
		this.gson = gson;
		this.executor = executor;
		this.clientThread = clientThread;
	}

	public void start(Filepath pluginDirectory)
	{
		directory = pluginDirectory.joinSegment("sessions");
	}

	@Override
	public void load(String profile, Consumer<LoadResult> callback)
	{
		Filepath file = sessionFile(profile);
		try
		{
			executor.execute(() -> {
				LoadResult result;
				try
				{
					result = new LoadResult(true, read(file, profile));
				}
				catch (IOException | RuntimeException e)
				{
					log.debug("Could not read task session ({})", e.getClass().getSimpleName());
					result = new LoadResult(false, null);
				}
				LoadResult loaded = result;
				clientThread.invokeLater(() -> callback.accept(loaded));
			});
		}
		catch (RejectedExecutionException e)
		{
			log.debug("Could not queue task session load. Persistence executor is unavailable");
			callback.accept(new LoadResult(false, null));
		}
	}

	@Override
	public void save(String profile, TaskSession session)
	{
		Filepath file = sessionFile(profile);
		try
		{
			executor.execute(() -> {
				try
				{
					write(file, profile, session);
					log.debug("Saved task {} at {}/{} via {}", session.getTask().getActivityId(),
					    session.getProgress(), session.getTask().getAmount(), session.getTask().getCompletionSignal().getType());
				}
				catch (IOException | RuntimeException e)
				{
					log.warn("Could not save task session ({})", e.getClass().getSimpleName());
				}
			});
		}
		catch (RejectedExecutionException e)
		{
			log.warn("Could not queue task session save. Persistence executor is unavailable");
		}
	}

	private Filepath sessionFile(String profile)
	{
		return directory.joinSegment(profile + ".json");
	}

	TaskSession read(Filepath file, String profile) throws IOException
	{
		try
		{
			return decode(FilepathAccess.readContents(file), profile);
		}
		catch (NoSuchFileException e)
		{
			return null;
		}
	}

	void write(Filepath file, String profile, TaskSession session) throws IOException
	{
		Filepath parent = file.getParent();
		parent.createDirectories();
		// A file may have become unreadable since the initial session load.
		read(file, profile);
		Filepath temp = parent.createTempFile("session-", ".tmp");
		try
		{
			FilepathAccess.writeContents(temp, encode(profile, session));
			try
			{
				temp.moveTo(file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
			}
			catch (AtomicMoveNotSupportedException e)
			{
				temp.moveTo(file, StandardCopyOption.REPLACE_EXISTING);
			}
		}
		finally
		{
			temp.deleteIfExists();
		}
	}

	String encode(String profile, TaskSession session)
	{
		RolledTask task = session.getTask();
		JsonObject assignment = new JsonObject();
		assignment.addProperty("type", task.getType().name());
		assignment.addProperty("activityId", task.getActivityId());
		assignment.addProperty("activityName", task.getActivityName());
		assignment.addProperty("assignmentTier", task.getAssignmentTier().name());
		assignment.addProperty("objectiveId", task.getObjectiveId());
		assignment.addProperty("objectiveType", task.getObjectiveType().name());
		assignment.addProperty("description", task.getDescription());
		assignment.addProperty("amount", task.getAmount());
		CompletionSignal signal = task.getCompletionSignal();
		JsonObject signalData = new JsonObject();
		signalData.addProperty("type", signal.getType().name());
		signalData.addProperty("targetId", signal.getTargetId());
		if (signal.getExactXp() != null)
		{
			signalData.addProperty("skillId", signal.getSkillId());
			signalData.addProperty("exactXp", signal.getExactXp());
		}
		assignment.add("completionSignal", signalData);

		JsonObject root = new JsonObject();
		root.addProperty("schemaVersion", SCHEMA_VERSION);
		root.addProperty("profile", profile);
		root.add("task", assignment);
		root.addProperty("status", session.getStatus().name());
		root.addProperty("progress", session.getProgress());
		root.addProperty("acceptedAtMillis", session.getAcceptedAtMillis());
		root.addProperty("elapsedMillis", session.getElapsedMillis());
		if (session.getLastCounter() != null)
		{
			root.addProperty("lastCounter", session.getLastCounter());
		}
		return gson.toJson(root);
	}

	static TaskSession decode(String data, String profile) throws IOException
	{
		try
		{
			JsonObject root = new JsonParser().parse(data).getAsJsonObject();
			if (integer(root, "schemaVersion") != SCHEMA_VERSION)
			{
				throw new IOException("Unsupported task session schema version");
			}
			if (!profile.equals(text(root, "profile")))
			{
				throw new IOException("Incorrect task session profile");
			}
			JsonObject assignment = root.getAsJsonObject("task");
			JsonObject signal = assignment.getAsJsonObject("completionSignal");
			CompletionSignal completionSignal = new CompletionSignal(
			    CompletionSignal.Type.valueOf(text(signal, "type")),
			    text(signal, "targetId"),
			    signal.has("skillId") ? text(signal, "skillId") : null,
			    signal.has("exactXp") ? integer(signal, "exactXp") : null);
			RolledTask task = new RolledTask(TaskType.valueOf(text(assignment, "type")),
			    text(assignment, "activityId"), text(assignment, "activityName"),
			    AssignmentTier.valueOf(text(assignment, "assignmentTier")),
			    text(assignment, "objectiveId"), ObjectiveType.valueOf(text(assignment, "objectiveType")),
			    text(assignment, "description"), integer(assignment, "amount"), completionSignal);
			return new TaskSession(task, TaskSession.Status.valueOf(text(root, "status")),
			    integer(root, "progress"), number(root, "acceptedAtMillis"), number(root, "elapsedMillis"),
			    root.has("lastCounter") ? integer(root, "lastCounter") : null);
		}
		catch (RuntimeException e)
		{
			throw new IOException("Invalid task session data", e);
		}
	}

	private static String text(JsonObject object, String field)
	{
		JsonElement value = object.get(field);
		if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString())
		{
			throw new IllegalArgumentException("Invalid task session string");
		}
		return value.getAsString();
	}

	private static int integer(JsonObject object, String field)
	{
		return Math.toIntExact(number(object, field));
	}

	private static long number(JsonObject object, String field)
	{
		JsonElement value = object.get(field);
		if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber())
		{
			throw new IllegalArgumentException("Invalid task session number");
		}
		return value.getAsBigDecimal().longValueExact();
	}
}
