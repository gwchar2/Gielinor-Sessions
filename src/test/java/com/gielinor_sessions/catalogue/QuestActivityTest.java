package com.gielinor_sessions.catalogue;

import com.gielinor_sessions.player_state_domain.PlayerState;
import com.gielinor_sessions.task.ActivityDefinition;
import com.gielinor_sessions.task.AssignmentTier;
import com.gielinor_sessions.task.CompletionSignal;
import com.gielinor_sessions.task.ObjectiveType;
import com.gielinor_sessions.task.RolledTask;
import com.gielinor_sessions.task.TaskFilters;
import com.gielinor_sessions.task.TaskRoller;
import com.gielinor_sessions.task.TaskType;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.Skill;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class QuestActivityTest
{
	@Test
	public void includesVerifiedNotStartedAndInProgressQuestsAtTheirFixedTier()
	{
		PlayerState state = new PlayerState();
		String id = "quest.cooks-assistant";
		for (QuestState observed : List.of(QuestState.NOT_STARTED, QuestState.IN_PROGRESS))
		{
			RolledTask task = roll(id, AssignmentTier.EASY, state, false,
			    Map.of(Quest.COOKS_ASSISTANT, observed)).getTask().orElseThrow();
			assertEquals(ObjectiveType.QUEST_COMPLETION, task.getObjectiveType());
			assertEquals(CompletionSignal.Type.QUEST_STATUS, task.getCompletionSignal().getType());
			assertEquals(Quest.COOKS_ASSISTANT, QuestActivity.questForSignal(task.getCompletionSignal()).orElseThrow());
			assertEquals(AssignmentTier.EASY, task.getAssignmentTier());
			assertEquals(1, task.getAmount());
		}
		assertEquals(TaskRoller.EmptyReason.NO_MATCHING_FILTERS, roll(id, AssignmentTier.MEDIUM, state, false,
		    Map.of(Quest.COOKS_ASSISTANT, QuestState.NOT_STARTED)).getEmptyReason().orElseThrow());
	}

	@Test
	public void distinguishesCompletedUnknownAndMembersOnlyQuests()
	{
		PlayerState state = new PlayerState();
		assertEmpty(TaskRoller.EmptyReason.NO_ELIGIBLE_TASKS, roll("quest.rune-mysteries", AssignmentTier.EASY,
		    state, false, Map.of(Quest.RUNE_MYSTERIES, QuestState.FINISHED)));
		assertEmpty(TaskRoller.EmptyReason.UNVERIFIED_DATA, roll("quest.rune-mysteries", AssignmentTier.EASY,
		    state, false, Map.of()));

		Map<Quest, QuestState> observed = Map.of(Quest.LOST_CITY, QuestState.IN_PROGRESS);
		state.getLevels().put(Skill.CRAFTING, 31);
		state.getLevels().put(Skill.WOODCUTTING, 36);
		assertEmpty(TaskRoller.EmptyReason.NO_ELIGIBLE_TASKS, roll("quest.lost-city", AssignmentTier.MEDIUM,
		    state, false, observed));
		assertTrue(roll("quest.lost-city", AssignmentTier.MEDIUM, state, true, observed).getTask().isPresent());
		state.getLevels().put(Skill.CRAFTING, 30);
		assertEmpty(TaskRoller.EmptyReason.NO_ELIGIBLE_TASKS, roll("quest.lost-city", AssignmentTier.MEDIUM,
		    state, true, observed));
	}

	@Test
	public void requiresFreshCompletedPrerequisitesAndAllSkillGates()
	{
		PlayerState state = new PlayerState();
		state.getLevels().put(Skill.AGILITY, 13);
		state.getLevels().put(Skill.THIEVING, 13);
		state.getLevels().put(Skill.MINING, 17);
		Map<Quest, QuestState> observed = Map.of(Quest.THE_LOST_TRIBE, QuestState.NOT_STARTED);
		state.getCompletedQuestSet().add(Quest.RUNE_MYSTERIES);

		assertEmpty(TaskRoller.EmptyReason.UNVERIFIED_DATA, roll("quest.the-lost-tribe", AssignmentTier.MEDIUM,
		    state, true, observed));
		state.getInProgressQuestSet().add(Quest.GOBLIN_DIPLOMACY);
		assertEmpty(TaskRoller.EmptyReason.NO_ELIGIBLE_TASKS, roll("quest.the-lost-tribe", AssignmentTier.MEDIUM,
		    state, true, observed));
		state.getInProgressQuestSet().remove(Quest.GOBLIN_DIPLOMACY);
		state.getCompletedQuestSet().add(Quest.GOBLIN_DIPLOMACY);
		assertTrue(roll("quest.the-lost-tribe", AssignmentTier.MEDIUM, state, true, observed).getTask().isPresent());

		state.getLevels().put(Skill.THIEVING, 12);
		assertEmpty(TaskRoller.EmptyReason.NO_ELIGIBLE_TASKS, roll("quest.the-lost-tribe", AssignmentTier.MEDIUM,
		    state, true, observed));
	}

	@Test
	public void matchesOnlyCatalogueQuestSignalsAndTracksPrerequisitesWithoutOfferingThem()
	{
		assertTrue(QuestActivity.questsToRead().contains(Quest.BIOHAZARD));
		assertTrue(QuestActivity.questsToRead().contains(Quest.PLAGUE_CITY));
		assertTrue(QuestActivity.questsToRead().contains(Quest.GOBLIN_DIPLOMACY));
		assertFalse(QuestActivity.questForSignal(
		    new CompletionSignal(CompletionSignal.Type.QUEST_STATUS, Quest.BIOHAZARD.name())).isPresent());
		assertFalse(QuestActivity.questForSignal(
		    new CompletionSignal(CompletionSignal.Type.DIARY_TASK_STATUS, Quest.COOKS_ASSISTANT.name())).isPresent());
	}

	private static TaskRoller.Result roll(String id, AssignmentTier tier, PlayerState state, boolean members,
	    Map<Quest, QuestState> observed)
	{
		List<ActivityDefinition> activity = QuestActivity.entries().stream().filter(entry -> entry.getId().equals(id))
		    .collect(Collectors.toList());
		TaskFilters filters = new TaskFilters(Set.of(TaskType.QUEST), Set.of(tier), Set.of(), Map.of());
		return new TaskRoller(new Random(1)).roll(activity, state, filters,
		    entry -> QuestActivity.availability(entry, members, observed));
	}

	private static void assertEmpty(TaskRoller.EmptyReason expected, TaskRoller.Result result)
	{
		assertEquals(expected, result.getEmptyReason().orElseThrow());
	}
}
