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
import com.gielinor_sessions.task.TaskRoller.EmptyReason;
import com.gielinor_sessions.task.TaskType;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import net.runelite.api.Quest;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class BossActivityTest
{
	@Test
	public void rollsScurriusForAMemberWithoutACombatLevelRequirement()
	{
		PlayerState player = new PlayerState();
		player.setCombatLevel(3);
		RolledTask task = roll(BossActivity.SCURRIUS, player, true, AssignmentTier.EASY)
		    .getTask().orElseThrow();

		assertEquals("boss.scurrius", task.getActivityId());
		assertEquals(ObjectiveType.KILL_COUNT, task.getObjectiveType());
		assertEquals(new CompletionSignal(CompletionSignal.Type.BOSS_KILL_COUNT, "boss.scurrius"),
		    task.getCompletionSignal());
		assertTrue(task.getAmount() >= 1 && task.getAmount() <= 15);
	}

	@Test
	public void excludesBossesInFreeWorlds()
	{
		assertEquals(EmptyReason.NO_ELIGIBLE_TASKS,
		    roll(BossActivity.SCURRIUS, new PlayerState(), false, AssignmentTier.EASY)
		        .getEmptyReason().orElseThrow());
	}

	@Test
	public void requiresDragonSlayerTwoToBeFinishedBeforeOfferingVorkath()
	{
		PlayerState player = new PlayerState();
		assertEquals(EmptyReason.UNVERIFIED_DATA,
		    roll(BossActivity.VORKATH, player, true, AssignmentTier.HARD).getEmptyReason().orElseThrow());

		player.getInProgressQuestSet().add(Quest.DRAGON_SLAYER_II);
		assertEquals(EmptyReason.NO_ELIGIBLE_TASKS,
		    roll(BossActivity.VORKATH, player, true, AssignmentTier.HARD).getEmptyReason().orElseThrow());

		player.getInProgressQuestSet().clear();
		player.getCompletedQuestSet().add(Quest.DRAGON_SLAYER_II);
		RolledTask task = roll(BossActivity.VORKATH, player, true, AssignmentTier.ELITE)
		    .getTask().orElseThrow();
		assertEquals(AssignmentTier.ELITE, task.getAssignmentTier());
		assertTrue(task.getAmount() >= 73 && task.getAmount() <= 120);
	}

	@Test
	public void sharesTheSameKillBandsAcrossBosses()
	{
		for (ActivityDefinition entry : BossActivity.entries())
		{
			Map<AssignmentTier, AmountRange> bands = entry.getObjectives().get(0).getTierRanges();
			assertEquals(0, bands.get(AssignmentTier.EASY).getLowerExclusive());
			assertEquals(15, bands.get(AssignmentTier.EASY).getUpperInclusive());
			assertEquals(15, bands.get(AssignmentTier.MEDIUM).getLowerExclusive());
			assertEquals(36, bands.get(AssignmentTier.MEDIUM).getUpperInclusive());
			assertEquals(36, bands.get(AssignmentTier.HARD).getLowerExclusive());
			assertEquals(72, bands.get(AssignmentTier.HARD).getUpperInclusive());
			assertEquals(72, bands.get(AssignmentTier.ELITE).getLowerExclusive());
			assertEquals(120, bands.get(AssignmentTier.ELITE).getUpperInclusive());
		}
	}

	@Test
	public void neverOffersVorkathBelowItsBaseTier()
	{
		PlayerState player = new PlayerState();
		player.getCompletedQuestSet().add(Quest.DRAGON_SLAYER_II);

		assertEquals(EmptyReason.NO_MATCHING_FILTERS,
		    roll(BossActivity.VORKATH, player, true, AssignmentTier.MEDIUM).getEmptyReason().orElseThrow());
	}

	@Test
	public void verifiesAllExposedActivityIdsAndPersonalKillSignals()
	{
		assertEquals(4, BossActivity.entries().size());
		assertEquals(4, BossActivity.entries().stream().map(ActivityDefinition::getId).distinct().count());
		for (ActivityDefinition entry : BossActivity.entries())
		{
			assertEquals(TaskType.BOSS_KILL, entry.getType());
			assertEquals(1, entry.getObjectives().size());
			assertEquals(new CompletionSignal(CompletionSignal.Type.BOSS_KILL_COUNT, entry.getId()),
			    entry.getObjectives().get(0).getCompletionSignal());
			assertTrue(entry.getObjectives().get(0).getTierRanges().containsKey(entry.getBaseTier()));
		}
	}

	private static TaskRoller.Result roll(BossActivity boss, PlayerState player, boolean membersWorld,
	    AssignmentTier tier)
	{
		TaskFilters filters = new TaskFilters(Set.of(TaskType.BOSS_KILL), Set.of(tier), Set.of(), Map.of());
		return new TaskRoller(new Random(4)).roll(List.of(boss.getDefinition()), player, filters,
		    activity -> BossActivity.availability(membersWorld));
	}
}
