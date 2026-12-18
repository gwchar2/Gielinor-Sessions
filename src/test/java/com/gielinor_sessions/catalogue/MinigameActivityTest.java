package com.gielinor_sessions.catalogue;

import com.gielinor_sessions.player_state_domain.PlayerState;
import com.gielinor_sessions.task.ActivityDefinition;
import com.gielinor_sessions.task.AssignmentTier;
import com.gielinor_sessions.task.CompletionSignal;
import com.gielinor_sessions.task.ObjectiveDefinition.AmountRange;
import com.gielinor_sessions.task.ObjectiveType;
import com.gielinor_sessions.task.RolledTask;
import com.gielinor_sessions.task.TaskFilters;
import com.gielinor_sessions.task.TaskRoller;
import com.gielinor_sessions.task.TaskType;
import com.gielinor_sessions.task.requirement.Requirement.Status;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import net.runelite.api.Quest;
import net.runelite.api.Skill;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class MinigameActivityTest
{
	private final PlayerState state = new PlayerState();

	@Test
	public void wintertodtRequiresMembershipAndKnownFiremakingLevel()
	{
		MinigameActivity game = MinigameActivity.WINTERTODT;
		assertEquals(TaskRoller.EmptyReason.UNVERIFIED_DATA,
		    roll(game, AssignmentTier.EASY, true).getEmptyReason().orElseThrow());
		state.getLevels().put(Skill.FIREMAKING, 49);
		assertTrue(roll(game, AssignmentTier.EASY, true).getTask().isEmpty());
		state.getLevels().put(Skill.FIREMAKING, 50);
		assertTrue(roll(game, AssignmentTier.EASY, false).getTask().isEmpty());
		RolledTask task = roll(game, AssignmentTier.EASY, true).getTask().orElseThrow();
		assertEquals(ObjectiveType.ROUND_COUNT, task.getObjectiveType());
		assertEquals(CompletionSignal.Type.MINIGAME_ROUND_COUNT, task.getCompletionSignal().getType());
		assertEquals("minigame.wintertodt", task.getCompletionSignal().getTargetId());
	}

	@Test
	public void temporossUsesFishingAndNoSuggestedCombatGate()
	{
		state.getLevels().put(Skill.FISHING, 34);
		assertTrue(roll(MinigameActivity.TEMPOROSS, AssignmentTier.EASY, true).getTask().isEmpty());
		state.getLevels().put(Skill.FISHING, 35);
		RolledTask task = roll(MinigameActivity.TEMPOROSS, AssignmentTier.EASY, true).getTask().orElseThrow();
		assertEquals("minigame.tempoross", task.getCompletionSignal().getTargetId());
	}

	@Test
	public void riftChecksQuestAndRunecraftAndCannotRollBelowItsBaseTier()
	{
		MinigameActivity game = MinigameActivity.GUARDIANS_OF_THE_RIFT;
		state.getLevels().put(Skill.RUNECRAFT, 27);
		assertEquals(TaskRoller.EmptyReason.UNVERIFIED_DATA,
		    roll(game, AssignmentTier.MEDIUM, true).getEmptyReason().orElseThrow());
		state.getCompletedQuestSet().add(Quest.TEMPLE_OF_THE_EYE);
		state.getLevels().put(Skill.RUNECRAFT, 26);
		assertTrue(roll(game, AssignmentTier.MEDIUM, true).getTask().isEmpty());
		state.getLevels().put(Skill.RUNECRAFT, 27);
		assertTrue(roll(game, AssignmentTier.EASY, true).getTask().isEmpty());
		assertEquals(AssignmentTier.MEDIUM,
		    roll(game, AssignmentTier.MEDIUM, true).getTask().orElseThrow().getAssignmentTier());
	}

	@Test
	public void titheFarmUsesEarnedPointsAndItsTierBand()
	{
		MinigameActivity game = MinigameActivity.TITHE_FARM;
		state.getLevels().put(Skill.FARMING, 33);
		assertTrue(roll(game, AssignmentTier.HARD, true).getTask().isEmpty());
		state.getLevels().put(Skill.FARMING, 34);
		assertTrue(roll(game, AssignmentTier.EASY, true).getTask().isEmpty());
		RolledTask task = roll(game, AssignmentTier.HARD, true).getTask().orElseThrow();
		assertEquals(ObjectiveType.POINTS_EARNED, task.getObjectiveType());
		assertEquals(CompletionSignal.Type.MINIGAME_POINTS_GAIN, task.getCompletionSignal().getType());
		assertEquals("minigame.tithe-farm", task.getCompletionSignal().getTargetId());
		assertTrue(task.getAmount() > 60 && task.getAmount() <= 120);
	}

	@Test
	public void roundObjectivesShareTheSameTierBandsAcrossMinigames()
	{
		for (MinigameActivity game : List.of(MinigameActivity.WINTERTODT, MinigameActivity.TEMPOROSS,
		    MinigameActivity.GUARDIANS_OF_THE_RIFT))
		{
			Map<AssignmentTier, AmountRange> bands = game.getDefinition().getObjectives().get(0).getTierRanges();
			assertBand(bands.get(AssignmentTier.EASY), 0, 6);
			assertBand(bands.get(AssignmentTier.MEDIUM), 6, 12);
			assertBand(bands.get(AssignmentTier.HARD), 12, 24);
			assertBand(bands.get(AssignmentTier.ELITE), 24, 40);
		}
	}

	private static void assertBand(AmountRange band, int lower, int upper)
	{
		assertEquals(lower, band.getLowerExclusive());
		assertEquals(upper, band.getUpperInclusive());
	}

	private TaskRoller.Result roll(MinigameActivity game, AssignmentTier tier, boolean membersWorld)
	{
		ActivityDefinition definition = game.getDefinition();
		TaskFilters filters = new TaskFilters(Set.of(TaskType.MINIGAME), Set.of(tier), Set.of(), Map.of());
		return new TaskRoller(new Random(1)).roll(MinigameActivity.entries(), state, filters,
		    candidate -> candidate == definition ? MinigameActivity.availability(membersWorld) : Status.UNMET);
	}
}
