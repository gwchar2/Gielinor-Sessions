package com.gielinor_sessions.task;

import com.gielinor_sessions.player_state_domain.PlayerState;
import com.gielinor_sessions.resources.achievement_diaries.requirements.AD_OR_REQUIREMENT;
import com.gielinor_sessions.resources.achievement_diaries.requirements.AD_SKILL_REQUIREMENT;
import com.gielinor_sessions.task.TaskRoller.EmptyReason;
import com.gielinor_sessions.task.requirement.Requirement;
import com.gielinor_sessions.task.requirement.Requirement.Status;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import net.runelite.api.Skill;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class TaskRollerTest
{
	private final PlayerState player = new PlayerState();
	private static final TaskFilters ALL = new TaskFilters(EnumSet.allOf(TaskType.class),
	    EnumSet.allOf(AssignmentTier.class), Set.of(), Map.of());

	@Test
	public void rollsTypeThenActivityThenTierThenObjectiveThenAmount()
	{
		ObjectiveDefinition xp = objective("xp", ObjectiveType.EXPERIENCE_GAIN, List.of(),
		    1, Map.of(AssignmentTier.EASY, 1, AssignmentTier.HARD, 20));
		ObjectiveDefinition time = objective("time", ObjectiveType.ELAPSED_TIME, List.of(),
		    1, Map.of(AssignmentTier.HARD, 60));
		List<ActivityDefinition> entries = List.of(
		    activity("diary", TaskType.ACHIEVEMENT_DIARY, List.of(), xp),
		    activity("mining", TaskType.SKILLING, List.of(), xp),
		    activity("smithing", TaskType.SKILLING, List.of(), xp, time));

		List<Integer> bounds = new ArrayList<>();
		Random random = new Random(17)
		{
			@Override
			public int nextInt(int bound)
			{
				bounds.add(bound);
				// Select the first type (Skilling), second activity, second tier and second objective.
				return bounds.size() == 1 ? 0 : bound - 1;
			}
		};

		RolledTask result = new TaskRoller(random).roll(entries, player, ALL,
		    activity -> Status.MET).getTask().orElseThrow();

		assertEquals(List.of(2, 2, 2, 2, 60), bounds);
		assertEquals("smithing", result.getActivityId());
		assertEquals(AssignmentTier.HARD, result.getAssignmentTier());
		assertEquals("time", result.getObjectiveId());
		assertEquals(60, result.getAmount());
	}

	@Test
	public void sameSeedAndInputsProduceTheSameTask()
	{
		ObjectiveDefinition time = objective("time", ObjectiveType.ELAPSED_TIME, List.of(),
		    1, Map.of(AssignmentTier.MEDIUM, 45));
		List<ActivityDefinition> entries = List.of(
		    activity("mining", TaskType.SKILLING, List.of(), time),
		    activity("smithing", TaskType.SKILLING, List.of(), time));

		RolledTask first = new TaskRoller(new Random(42)).roll(entries, player, ALL,
		    activity -> Status.MET).getTask().orElseThrow();
		RolledTask second = new TaskRoller(new Random(42)).roll(entries, player, ALL,
		    activity -> Status.MET).getTask().orElseThrow();

		assertEquals(first, second);
		assertTrue(first.getAmount() >= 1 && first.getAmount() <= 45);
	}

	@Test
	public void mediumOnlyRollIncludesAmountsAtOrBelowTheEasyCap()
	{
		ObjectiveDefinition timed = objective("time", ObjectiveType.ELAPSED_TIME, List.of(),
		    1, Map.of(AssignmentTier.EASY, 20, AssignmentTier.MEDIUM, 40));
		ActivityDefinition mining = activity("mining", TaskType.SKILLING, List.of(), timed);
		TaskFilters mediumOnly = new TaskFilters(Set.of(TaskType.SKILLING),
		    Set.of(AssignmentTier.MEDIUM), Set.of(), Map.of());
		Random firstChoice = new Random()
		{
			@Override
			public int nextInt(int bound)
			{
				return 0;
			}
		};
		Random lastChoice = new Random()
		{
			@Override
			public int nextInt(int bound)
			{
				return bound - 1;
			}
		};

		RolledTask minimum = new TaskRoller(firstChoice).roll(List.of(mining), player, mediumOnly,
		    item -> Status.MET).getTask().orElseThrow();
		RolledTask maximum = new TaskRoller(lastChoice).roll(List.of(mining), player, mediumOnly,
		    item -> Status.MET).getTask().orElseThrow();

		assertEquals(AssignmentTier.MEDIUM, minimum.getAssignmentTier());
		assertEquals(1, minimum.getAmount());
		assertEquals(AssignmentTier.MEDIUM, maximum.getAssignmentTier());
		assertEquals(40, maximum.getAmount());
	}

	@Test(expected = IllegalArgumentException.class)
	public void rejectsDecreasingCapsAcrossSupportedTiers()
	{
		objective("time", ObjectiveType.ELAPSED_TIME, List.of(),
		    1, Map.of(AssignmentTier.EASY, 20, AssignmentTier.HARD, 19));
	}

	@Test
	public void filtersFormatsIndependentlyPerTypeAndHonorsActivityExclusions()
	{
		ObjectiveDefinition timed = objective("time", ObjectiveType.ELAPSED_TIME, List.of(),
		    10, Map.of(AssignmentTier.EASY, 10));
		TaskFilters filters = new TaskFilters(Set.of(TaskType.SKILLING, TaskType.BOSS_KILL),
		    Set.of(AssignmentTier.EASY), Set.of("banned-boss"),
		    Map.of(TaskType.SKILLING, Set.of(ObjectiveType.EXPERIENCE_GAIN),
		        TaskType.BOSS_KILL, Set.of(ObjectiveType.ELAPSED_TIME)));
		List<ActivityDefinition> entries = List.of(
		    activity("smithing", TaskType.SKILLING, List.of(), timed),
		    activity("banned-boss", TaskType.BOSS_KILL, List.of(), timed),
		    activity("allowed-boss", TaskType.BOSS_KILL, List.of(), timed));

		for (int seed = 0; seed < 20; seed++)
		{
			RolledTask rolled = new TaskRoller(new Random(seed)).roll(entries, player, filters,
			    activity -> Status.MET).getTask().orElseThrow();
			assertEquals("allowed-boss", rolled.getActivityId());
		}
	}

	@Test
	public void distinguishesUnknownRequirementsFromUnmetAndFilteredOut()
	{
		Requirement levelCheck = new AD_SKILL_REQUIREMENT(Skill.SMITHING, 20);
		ObjectiveDefinition xp = objective("xp", ObjectiveType.EXPERIENCE_GAIN, List.of(levelCheck),
		    100, Map.of(AssignmentTier.EASY, 100));
		ActivityDefinition activity = activity("smithing", TaskType.SKILLING, List.of(), xp);
		TaskRoller roller = new TaskRoller(new Random(1));

		assertEquals(EmptyReason.UNVERIFIED_DATA, roller.roll(List.of(activity), player, ALL,
		    item -> Status.MET).getEmptyReason().orElseThrow());
		player.getLevels().put(Skill.SMITHING, 19);
		assertEquals(EmptyReason.NO_ELIGIBLE_TASKS, roller.roll(List.of(activity), player, ALL,
		    item -> Status.MET).getEmptyReason().orElseThrow());
		player.getLevels().put(Skill.SMITHING, 20);
		assertEquals(100, roller.roll(List.of(activity), player, ALL,
		    item -> Status.MET).getTask().orElseThrow().getAmount());
		TaskFilters hardOnly = new TaskFilters(Set.of(TaskType.SKILLING), Set.of(AssignmentTier.HARD),
		    Set.of(), Map.of());
		assertEquals(EmptyReason.NO_MATCHING_FILTERS, roller.roll(List.of(activity), player, hardOnly,
		    item -> Status.MET).getEmptyReason().orElseThrow());
	}

	@Test
	public void orRequirementSucceedsWithAKnownMatchAndPreservesUnknownOtherwise()
	{
		AD_OR_REQUIREMENT requirements = new AD_OR_REQUIREMENT(
		    new AD_SKILL_REQUIREMENT(Skill.SMITHING, 20),
		    new AD_SKILL_REQUIREMENT(Skill.CRAFTING, 30));
		player.getLevels().put(Skill.SMITHING, 19);
		assertEquals(Status.UNKNOWN, requirements.evaluate(player));
		player.getLevels().put(Skill.CRAFTING, 30);
		assertEquals(Status.MET, requirements.evaluate(player));
		player.getLevels().put(Skill.CRAFTING, 29);
		assertEquals(Status.UNMET, requirements.evaluate(player));
	}

	private static ActivityDefinition activity(String id, TaskType type, List<Requirement> requirements,
	    ObjectiveDefinition... objectives)
	{
		return new ActivityDefinition(id, id, type, AssignmentTier.EASY, requirements, List.of(objectives));
	}

	private static ObjectiveDefinition objective(String id, ObjectiveType type,
	    List<Requirement> requirements, int minimumAmount, Map<AssignmentTier, Integer> tierCaps)
	{
		CompletionSignal.Type signalType = type == ObjectiveType.ELAPSED_TIME
		    ? CompletionSignal.Type.ELAPSED_TIME : CompletionSignal.Type.SKILL_XP_GAIN;
		return new ObjectiveDefinition(id, type, new CompletionSignal(signalType, id), requirements,
		    minimumAmount, tierCaps,
		    amount -> "Target " + amount);
	}
}
