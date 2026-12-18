package com.gielinor_sessions.catalogue;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.gielinor_sessions.player_state_domain.PlayerState;
import com.gielinor_sessions.task.ActivityDefinition;
import com.gielinor_sessions.task.AssignmentTier;
import com.gielinor_sessions.task.CompletionSignal;
import com.gielinor_sessions.task.ObjectiveType;
import com.gielinor_sessions.task.RolledTask;
import com.gielinor_sessions.task.TaskFilters;
import com.gielinor_sessions.task.TaskRoller;
import com.gielinor_sessions.task.TaskType;
import com.gielinor_sessions.task.requirement.Requirement.Status;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;
import net.runelite.api.Skill;
import net.runelite.api.gameval.ItemID;
import org.junit.Test;

public class SkillingActivityTest
{
	@Test
	public void freePoolKeepsFreeSkillsAndRecipes()
	{
		List<ActivityDefinition> free = SkillingActivity.entries(false);
		assertEquals(Set.of("skilling.crafting", "skilling.smithing", "skilling.cooking", "skilling.woodcutting"),
		    free.stream().map(ActivityDefinition::getId).collect(Collectors.toSet()));
		assertEquals(6, SkillingActivity.entries(true).size());
		assertEquals(Set.of(SkillingRecipe.LOBSTER.getId()),
		    free.stream().flatMap(activity -> activity.getObjectives().stream())
		        .filter(objective -> objective.getType() == ObjectiveType.ITEM_PRODUCTION)
		        .map(objective -> objective.getCompletionSignal().getTargetId())
		        .collect(Collectors.toSet()));
	}

	@Test
	public void exactCraftingRecipeRequiresKnownEligibleLevel()
	{
		PlayerState state = new PlayerState();
		TaskRoller.Result unknown = rollCrafting(state, true, ObjectiveType.ITEM_PRODUCTION);
		assertEquals(TaskRoller.EmptyReason.UNVERIFIED_DATA, unknown.getEmptyReason().orElseThrow());

		state.getLevels().put(Skill.CRAFTING, 62);
		assertEquals(TaskRoller.EmptyReason.NO_ELIGIBLE_TASKS,
		    rollCrafting(state, true, ObjectiveType.ITEM_PRODUCTION).getEmptyReason().orElseThrow());
		assertTrue(rollCrafting(state, true, ObjectiveType.EXPERIENCE_GAIN).getTask().isPresent());

		state.getLevels().put(Skill.CRAFTING, 63);
		RolledTask task = rollCrafting(state, true, ObjectiveType.ITEM_PRODUCTION).getTask().orElseThrow();
		assertEquals(CompletionSignal.Type.EXACT_SKILL_XP_GAIN, task.getCompletionSignal().getType());
		SkillingRecipe recipe = SkillingRecipe.find(task.getCompletionSignal().getTargetId()).orElseThrow();
		assertEquals(Skill.CRAFTING, recipe.getSkill());
		assertEquals(ItemID.DRAGONHIDE_BODY, recipe.getItemId());
		assertEquals(186, recipe.getExactXp());
		assertTrue(task.getAmount() > 0);
		assertEquals("Craft " + task.getAmount()
		    + (task.getAmount() == 1 ? " green d'hide body" : " green d'hide bodies"), task.getDescription());
		assertFalse(rollCrafting(state, false, ObjectiveType.ITEM_PRODUCTION).getTask().isPresent());
	}

	@Test
	public void cookingLobstersUsesTheFreeRecipeAndItsOwnLevelGate()
	{
		PlayerState state = new PlayerState();
		List<ActivityDefinition> cooking = SkillingActivity.entries(false).stream()
		    .filter(activity -> activity.getId().equals("skilling.cooking"))
		    .collect(Collectors.toList());
		TaskFilters filters = new TaskFilters(Set.of(TaskType.SKILLING), Set.of(AssignmentTier.EASY), Set.of(),
		    Map.of(TaskType.SKILLING, Set.of(ObjectiveType.ITEM_PRODUCTION)));
		TaskRoller roller = new TaskRoller(new Random(4));
		state.getLevels().put(Skill.COOKING, 39);
		assertEquals(TaskRoller.EmptyReason.NO_ELIGIBLE_TASKS,
		    roller.roll(cooking, state, filters, activity -> Status.MET).getEmptyReason().orElseThrow());

		state.getLevels().put(Skill.COOKING, 40);
		RolledTask task = roller.roll(cooking, state, filters, activity -> Status.MET).getTask().orElseThrow();
		assertEquals(CompletionSignal.Type.EXACT_SKILL_XP_GAIN, task.getCompletionSignal().getType());
		SkillingRecipe recipe = SkillingRecipe.find(task.getCompletionSignal().getTargetId()).orElseThrow();
		assertEquals(Skill.COOKING, recipe.getSkill());
		assertEquals(ItemID.LOBSTER, recipe.getItemId());
		assertEquals(120, recipe.getExactXp());
	}

	@Test
	public void enablingNonAdjacentTiersSkipsDisabledTimeBand()
	{
		PlayerState state = new PlayerState();
		state.getLevels().put(Skill.AGILITY, 1);
		TaskFilters filters = new TaskFilters(Set.of(TaskType.SKILLING),
		    Set.of(AssignmentTier.EASY, AssignmentTier.HARD), Set.of(),
		    Map.of(TaskType.SKILLING, Set.of(ObjectiveType.ELAPSED_TIME)));
		List<ActivityDefinition> agility = SkillingActivity.entries(true).stream()
		    .filter(activity -> activity.getId().equals("skilling.agility"))
		    .collect(Collectors.toList());
		TaskRoller roller = new TaskRoller(new Random(912));
		EnumSet<AssignmentTier> observedTiers = EnumSet.noneOf(AssignmentTier.class);
		for (int i = 0; i < 100; i++)
		{
			RolledTask task = roller.roll(agility, state, filters, activity -> Status.MET).getTask().orElseThrow();
			assertEquals(CompletionSignal.Type.ELAPSED_TIME, task.getCompletionSignal().getType());
			assertEquals(Skill.AGILITY.name(), task.getCompletionSignal().getTargetId());
			int amount = task.getAmount();
			assertTrue(amount >= 1 && amount <= 15 || amount >= 31 && amount <= 60);
			assertEquals(amount <= 15 ? AssignmentTier.EASY : AssignmentTier.HARD, task.getAssignmentTier());
			observedTiers.add(task.getAssignmentTier());
		}
		assertEquals(EnumSet.of(AssignmentTier.EASY, AssignmentTier.HARD), observedTiers);
	}

	private static TaskRoller.Result rollCrafting(PlayerState state, boolean members, ObjectiveType type)
	{
		List<ActivityDefinition> crafting = SkillingActivity.entries(members).stream()
		    .filter(activity -> activity.getId().equals("skilling.crafting"))
		    .collect(Collectors.toList());
		TaskFilters filters = new TaskFilters(Set.of(TaskType.SKILLING), Set.of(AssignmentTier.EASY), Set.of(),
		    Map.of(TaskType.SKILLING, Set.of(type)));
		return new TaskRoller(new Random(21)).roll(crafting, state, filters, activity -> Status.MET);
	}
}
