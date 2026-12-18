package com.gielinor_sessions.catalogue;

import com.gielinor_sessions.player_state_domain.PlayerState;
import com.gielinor_sessions.resources.achievement_diaries.AD_LUMBRIDGE_TASK;
import com.gielinor_sessions.resources.achievement_diaries.AD_TASK;
import com.gielinor_sessions.task.ActivityDefinition;
import com.gielinor_sessions.task.AssignmentTier;
import com.gielinor_sessions.task.CompletionSignal;
import com.gielinor_sessions.task.ObjectiveType;
import com.gielinor_sessions.task.RolledTask;
import com.gielinor_sessions.task.TaskFilters;
import com.gielinor_sessions.task.TaskRoller;
import com.gielinor_sessions.task.TaskRoller.EmptyReason;
import com.gielinor_sessions.task.TaskType;
import com.gielinor_sessions.task.requirement.Requirement.Status;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import net.runelite.api.Skill;
import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class DiaryActivityCatalogueTest
{
	private static final AD_TASK DRAYNOR = AD_LUMBRIDGE_TASK.COMPLETE_DRAYNOR_AGILITY;

	@Test
	public void requiresLiveIncompleteObservationAndChecksDiaryGroupAndWorld()
	{
		ActivityDefinition activity = DiaryActivityCatalogue.entries().get(0);
		assertEquals(Status.UNKNOWN,
		    DiaryActivityCatalogue.availability(activity, true, Map.of(), group -> false));
		assertEquals(Status.MET,
		    DiaryActivityCatalogue.availability(activity, true, Map.of(DRAYNOR, false), group -> false));
		assertEquals(Status.UNMET,
		    DiaryActivityCatalogue.availability(activity, true, Map.of(DRAYNOR, true), group -> false));
		assertEquals(Status.UNMET,
		    DiaryActivityCatalogue.availability(activity, true, Map.of(DRAYNOR, false), group -> true));
		assertEquals(Status.UNMET,
		    DiaryActivityCatalogue.availability(activity, false, Map.of(DRAYNOR, false), group -> false));
	}

	@Test
	public void rollsExactlyOneNativeTierCompletionForEligibleDiary()
	{
		PlayerState player = new PlayerState();
		player.getLevels().put(Skill.AGILITY, 10);
		TaskFilters easyAndMedium = new TaskFilters(Set.of(TaskType.ACHIEVEMENT_DIARY),
		    Set.of(AssignmentTier.EASY, AssignmentTier.MEDIUM), Set.of(), Map.of());
		TaskRoller roller = new TaskRoller(new Random(12));
		RolledTask task = roller.roll(DiaryActivityCatalogue.entries(), player, easyAndMedium,
		    item -> DiaryActivityCatalogue.availability(item, true, Map.of(DRAYNOR, false),
		        group -> false)).getTask().orElseThrow();

		assertEquals(AssignmentTier.EASY, task.getAssignmentTier());
		assertEquals(1, task.getAmount());
		assertEquals(ObjectiveType.DIARY_COMPLETION, task.getObjectiveType());
		assertEquals(CompletionSignal.Type.DIARY_TASK_STATUS, task.getCompletionSignal().getType());
		assertEquals(AD_LUMBRIDGE_TASK.COMPLETE_DRAYNOR_AGILITY.name(),
		    task.getCompletionSignal().getTargetId());
		assertEquals(DRAYNOR.getDescription(), task.getDescription());

		TaskFilters mediumOnly = new TaskFilters(Set.of(TaskType.ACHIEVEMENT_DIARY),
		    Set.of(AssignmentTier.MEDIUM), Set.of(), Map.of());
		List<ActivityDefinition> draynorOnly = List.of(DiaryActivityCatalogue.entries().get(0));
		assertEquals(EmptyReason.NO_MATCHING_FILTERS, roller.roll(draynorOnly, player, mediumOnly,
		    item -> DiaryActivityCatalogue.availability(item, true,
		        Map.of(DRAYNOR, false), group -> false)).getEmptyReason().orElseThrow());

		player.getLevels().put(Skill.AGILITY, 9);
		assertEquals(EmptyReason.NO_ELIGIBLE_TASKS,
		    roller.roll(draynorOnly, player, easyAndMedium,
		        item -> DiaryActivityCatalogue.availability(item, true,
		            Map.of(DRAYNOR, false), group -> false)).getEmptyReason().orElseThrow());
	}
}
