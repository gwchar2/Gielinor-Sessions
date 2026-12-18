package com.gielinor_sessions.catalogue;

import com.gielinor_sessions.resources.achievement_diaries.requirements.AD_SKILL_REQUIREMENT;
import com.gielinor_sessions.task.ActivityDefinition;
import com.gielinor_sessions.task.AssignmentTier;
import com.gielinor_sessions.task.CompletionSignal;
import com.gielinor_sessions.task.ObjectiveDefinition;
import com.gielinor_sessions.task.ObjectiveDefinition.AmountRange;
import com.gielinor_sessions.task.ObjectiveType;
import com.gielinor_sessions.task.TaskType;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.IntFunction;
import java.util.stream.Collectors;
import net.runelite.api.Skill;

public enum SkillingActivity
{
	CRAFTING("skilling.crafting", Skill.CRAFTING, "Crafting", false, bands(8_000, 20_000, 40_000, 80_000),
	    recipe(SkillingRecipe.GREEN_DHIDE_BODY, count -> "Craft " + count
	        + (count == 1 ? " green d'hide body" : " green d'hide bodies"), bands(75, 200, 450, 750))),
	SMITHING("skilling.smithing", Skill.SMITHING, "Smithing", false, bands(5_000, 12_000, 25_000, 50_000)),
	COOKING("skilling.cooking", Skill.COOKING, "Cooking", false, bands(8_000, 20_000, 45_000, 90_000),
	    recipe(SkillingRecipe.LOBSTER, count -> "Cook " + count + (count == 1 ? " lobster" : " lobsters"),
	        bands(50, 125, 300, 600))),
	FLETCHING("skilling.fletching", Skill.FLETCHING, "Fletching", true, bands(8_000, 20_000, 45_000, 90_000)),
	WOODCUTTING("skilling.woodcutting", Skill.WOODCUTTING, "Woodcutting", false,
	    bands(4_000, 10_000, 20_000, 40_000)),
	AGILITY("skilling.agility", Skill.AGILITY, "Agility", true, bands(2_000, 5_000, 10_000, 20_000));

	private final boolean membersOnly;
	private final ActivityDefinition membersDefinition;
	private final ActivityDefinition freeDefinition;

	SkillingActivity(String id, Skill skill, String name, boolean membersOnly,
	    Map<AssignmentTier, AmountRange> xpBands, ObjectiveDefinition... recipes)
	{
		this.membersOnly = membersOnly;
		List<ObjectiveDefinition> objectives = List.of(
		    new ObjectiveDefinition("train-for-time", ObjectiveType.ELAPSED_TIME,
		        new CompletionSignal(CompletionSignal.Type.ELAPSED_TIME, skill.name()), List.of(),
		        bands(15, 30, 60, 120),
		        minutes -> "Train " + name + " for " + minutes + (minutes == 1 ? " minute" : " minutes")),
		    new ObjectiveDefinition("gain-xp", ObjectiveType.EXPERIENCE_GAIN,
		        new CompletionSignal(CompletionSignal.Type.SKILL_XP_GAIN, skill.name()), List.of(),
		        xpBands, xp -> "Gain " + xp + " " + name + " XP"));
		List<ObjectiveDefinition> membersObjectives = new ArrayList<>(objectives);
		membersObjectives.addAll(List.of(recipes));
		membersDefinition = definition(id, name, skill, membersObjectives);

		List<ObjectiveDefinition> freeObjectives = new ArrayList<>(objectives);
		for (ObjectiveDefinition recipe : recipes)
		{
			if (SkillingRecipe.find(recipe.getCompletionSignal().getTargetId())
			    .filter(value -> !value.isMembersOnly()).isPresent())
			{
				freeObjectives.add(recipe);
			}
		}
		freeDefinition = definition(id, name, skill, freeObjectives);
	}

	/**
	 * Use the active world's membership flag. With unknown world access, use the free pool.
	 */
	public static List<ActivityDefinition> entries(boolean membersWorld)
	{
		return Arrays.stream(values())
		    .filter(activity -> membersWorld || !activity.membersOnly)
		    .map(activity -> membersWorld ? activity.membersDefinition : activity.freeDefinition)
		    .collect(Collectors.toUnmodifiableList());
	}

	private static ActivityDefinition definition(String id, String name, Skill skill,
	    List<ObjectiveDefinition> objectives)
	{
		return new ActivityDefinition(id, name, TaskType.SKILLING, AssignmentTier.EASY,
		    List.of(new AD_SKILL_REQUIREMENT(skill, 1)), objectives);
	}

	private static ObjectiveDefinition recipe(SkillingRecipe recipe, IntFunction<String> describe,
	    Map<AssignmentTier, AmountRange> bands)
	{
		return new ObjectiveDefinition(recipe.getId(), ObjectiveType.ITEM_PRODUCTION,
		    new CompletionSignal(CompletionSignal.Type.EXACT_SKILL_XP_GAIN, recipe.getId()),
		    List.of(new AD_SKILL_REQUIREMENT(recipe.getSkill(), recipe.getRequiredLevel())),
		    bands, describe);
	}

	private static Map<AssignmentTier, AmountRange> bands(int easy, int medium, int hard, int elite)
	{
		return Map.of(
		    AssignmentTier.EASY, new AmountRange(0, easy),
		    AssignmentTier.MEDIUM, new AmountRange(easy, medium),
		    AssignmentTier.HARD, new AmountRange(medium, hard),
		    AssignmentTier.ELITE, new AmountRange(hard, elite));
	}
}
