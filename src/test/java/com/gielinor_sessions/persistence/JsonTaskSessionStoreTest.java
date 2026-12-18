package com.gielinor_sessions.persistence;

import com.gielinor_sessions.resources.achievement_diaries.AD_LUMBRIDGE_TASK;
import com.gielinor_sessions.session.TaskSession;
import com.gielinor_sessions.task.AssignmentTier;
import com.gielinor_sessions.task.CompletionSignal;
import com.gielinor_sessions.task.ObjectiveType;
import com.gielinor_sessions.task.RolledTask;
import com.gielinor_sessions.task.TaskType;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.util.Map;
import net.runelite.client.util.Filepath;
import net.runelite.http.api.RuneLiteAPI;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.fail;

public class JsonTaskSessionStoreTest
{
	private static final String PROFILE = "standard-123";
	private final JsonTaskSessionStore store = new JsonTaskSessionStore(RuneLiteAPI.GSON, null, null);
	private final RolledTask task = new RolledTask(TaskType.SKILLING, "skilling.crafting", "Crafting",
	    AssignmentTier.ELITE, "recipe.example", ObjectiveType.ITEM_PRODUCTION, "Craft 550 items", 550,
	    new CompletionSignal(CompletionSignal.Type.EXACT_SKILL_XP_GAIN, "recipe.example", "CRAFTING", 186));

	@Rule
	public final TemporaryFolder temporaryFolder = new TemporaryFolder();

	@Test
	public void roundTripsFullAssignmentAndCheckpointsWithoutTouchingDiaryOrOtherMode() throws IOException
	{
		Filepath root = Filepath.Unchecked.getRooted(temporaryFolder.getRoot().toPath());
		Filepath standard = root.joinSegment("sessions").joinSegment(PROFILE + ".json");
		Filepath beta = root.joinSegment("sessions").joinSegment("beta-123.json");
		Filepath diary = root.joinSegment("example_data.json");
		String legacyDiary = "{\"schemaVersion\":1,\"accountName\":\"example\",\"achievementDiaries\":"
		    + "{\"AD_LUMBRIDGE_TASK.COMPLETE_DRAYNOR_AGILITY\":true}}";
		FilepathAccess.writeContents(diary, legacyDiary);
		JsonFileRepository diaryRepository = new JsonFileRepository(RuneLiteAPI.GSON);
		diaryRepository.setDirectory(root);
		assertEquals(Map.of(AD_LUMBRIDGE_TASK.COMPLETE_DRAYNOR_AGILITY, true),
		    diaryRepository.load("example").getStatuses());

		assertNull(store.read(standard, PROFILE));
		TaskSession accepted = new TaskSession(task, TaskSession.Status.ACTIVE, 0, 1_000, 0, 7000);
		store.write(standard, PROFILE, accepted);
		TaskSession checkpoint = new TaskSession(task, TaskSession.Status.ACTIVE, 37, 1_000, 500, 8000);
		store.write(standard, PROFILE, checkpoint);
		assertEquals(checkpoint, store.read(standard, PROFILE));
		assertNull(store.read(beta, "beta-123"));
		assertEquals(legacyDiary, FilepathAccess.readContents(diary));
	}

	@Test
	public void refusesToReplaceCorruptFile() throws IOException
	{
		Filepath file = Filepath.Unchecked.getRooted(temporaryFolder.getRoot().toPath()).joinSegment("session.json");
		FilepathAccess.writeContents(file, "{broken");
		TaskSession session = new TaskSession(task, TaskSession.Status.ACTIVE, 0, 1_000, 0, null);
		try
		{
			store.write(file, PROFILE, session);
			fail("Expected a corrupt session to block the replacement");
		}
		catch (IOException expected)
		{
			assertEquals("{broken", FilepathAccess.readContents(file));
		}
	}

	@Test
	public void rejectsWrongProfilesVersionsAndInvalidProgress() throws IOException
	{
		TaskSession session = new TaskSession(task, TaskSession.Status.ACTIVE, 37, 1_000, 500, null);
		String encoded = store.encode(PROFILE, session);
		assertEquals(session, store.decode(encoded, PROFILE));
		assertBad(encoded, "beta-123");

		JsonObject root = RuneLiteAPI.GSON.fromJson(encoded, JsonObject.class);
		root.addProperty("schemaVersion", 2);
		assertBad(RuneLiteAPI.GSON.toJson(root), PROFILE);
		root.addProperty("schemaVersion", 1);

		root.addProperty("progress", "37");
		assertBad(RuneLiteAPI.GSON.toJson(root), PROFILE);
		root.addProperty("progress", 551);
		assertBad(RuneLiteAPI.GSON.toJson(root), PROFILE);
		root.addProperty("progress", 37);

		root.getAsJsonObject("task").getAsJsonObject("completionSignal").addProperty("exactXp", 0);
		assertBad(RuneLiteAPI.GSON.toJson(root), PROFILE);
	}

	@Test
	public void roundTripsCancelledStatusInTheSameVersionedFile() throws IOException
	{
		Filepath file = Filepath.Unchecked.getRooted(temporaryFolder.getRoot().toPath()).joinSegment("session.json");
		TaskSession active = new TaskSession(task, TaskSession.Status.ACTIVE, 37, 1_000, 500, 8000);
		store.write(file, PROFILE, active);
		TaskSession cancelled = new TaskSession(task, TaskSession.Status.CANCELLED, 37, 1_000, 600, 8000);
		store.write(file, PROFILE, cancelled);
		assertEquals(cancelled, store.read(file, PROFILE));
	}

	private void assertBad(String data, String profile)
	{
		try
		{
			store.decode(data, profile);
			fail("Expected invalid session data to be rejected");
		}
		catch (IOException expected)
		{
			// A failed load blocks acceptance and writes for that activation.
		}
	}
}
