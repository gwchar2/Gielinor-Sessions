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
import java.util.function.ToIntFunction;
import java.util.stream.Collectors;
import net.runelite.api.Experience;
import net.runelite.api.Skill;

public enum SkillingActivity
{
	CRAFTING("skilling.crafting", Skill.CRAFTING, "Crafting", false,
	    recipe(SkillingRecipe.GREEN_DHIDE_BODY, count -> "Craft " + count
	        + (count == 1 ? " green d'hide body" : " green d'hide bodies"))),
	SMITHING("skilling.smithing", Skill.SMITHING, "Smithing", false),
	COOKING("skilling.cooking", Skill.COOKING, "Cooking", false,
	    recipe(SkillingRecipe.LOBSTER, count -> "Cook " + count + (count == 1 ? " lobster" : " lobsters"))),
	FLETCHING("skilling.fletching", Skill.FLETCHING, "Fletching", true),
	WOODCUTTING("skilling.woodcutting", Skill.WOODCUTTING, "Woodcutting", false),
	AGILITY("skilling.agility", Skill.AGILITY, "Agility", true);

	private final Skill skill;
	private final boolean membersOnly;
	private final ActivityDefinition membersDefinition;
	private final ActivityDefinition freeDefinition;

	SkillingActivity(String id, Skill skill, String name, boolean membersOnly, ObjectiveDefinition... recipes)
	{
		this.skill = skill;
		this.membersOnly = membersOnly;
		List<ObjectiveDefinition> objectives = List.of(
		    new ObjectiveDefinition("train-for-time", ObjectiveType.ELAPSED_TIME,
		        new CompletionSignal(CompletionSignal.Type.ELAPSED_TIME, skill.name()), List.of(),
		        Bands.MINUTES,
		        minutes -> "Train " + name + " for " + minutes + (minutes == 1 ? " minute" : " minutes")),
		    new ObjectiveDefinition("gain-xp", ObjectiveType.EXPERIENCE_GAIN,
		        new CompletionSignal(CompletionSignal.Type.SKILL_XP_GAIN, skill.name()), List.of(),
		        Bands.EXPERIENCE, xp -> "Gain " + xp + " " + name + " XP"));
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

	/** Restricts XP-derived objectives to the remaining experience for the active account. */
	public static List<ActivityDefinition> entries(boolean membersWorld, ToIntFunction<Skill> readXp)
	{
		return Arrays.stream(values())
		    .filter(activity -> membersWorld || !activity.membersOnly)
		    .map(activity -> activity.withXpHeadroom(membersWorld, readXp.applyAsInt(activity.skill)))
		    .collect(Collectors.toUnmodifiableList());
	}

	private ActivityDefinition withXpHeadroom(boolean membersWorld, int xp)
	{
		ActivityDefinition base = membersWorld ? membersDefinition : freeDefinition;
		int remaining = xp < 0 || xp >= Experience.MAX_SKILL_XP ? 0 : Experience.MAX_SKILL_XP - xp;
		List<ObjectiveDefinition> objectives = new ArrayList<>();
		for (ObjectiveDefinition objective : base.getObjectives())
		{
			CompletionSignal signal = objective.getCompletionSignal();
			switch (signal.getType())
			{
				case SKILL_XP_GAIN:
					objectives.add(objective.cappedAt(remaining));
					break;
				case EXACT_SKILL_XP_GAIN:
					objectives.add(objective.cappedAt(remaining / signal.getExactXp()));
					break;
				default:
					objectives.add(objective);
					break;
			}
		}
		return new ActivityDefinition(base.getId(), base.getName(), base.getType(), base.getBaseTier(),
		    base.getRequirements(), objectives);
	}

	private static ActivityDefinition definition(String id, String name, Skill skill,
	    List<ObjectiveDefinition> objectives)
	{
		return new ActivityDefinition(id, name, TaskType.SKILLING, AssignmentTier.EASY,
		    List.of(new AD_SKILL_REQUIREMENT(skill, 1)), objectives);
	}

	private static ObjectiveDefinition recipe(SkillingRecipe recipe, IntFunction<String> describe)
	{
		return new ObjectiveDefinition(recipe.getId(), ObjectiveType.ITEM_PRODUCTION,
		    new CompletionSignal(CompletionSignal.Type.EXACT_SKILL_XP_GAIN, recipe.getId(),
		        recipe.getSkill().name(), recipe.getExactXp()),
		    List.of(new AD_SKILL_REQUIREMENT(recipe.getSkill(), recipe.getRequiredLevel())),
		    Bands.ITEM_COUNT, describe);
	}

	private static Map<AssignmentTier, AmountRange> bands(int easy, int medium, int hard, int elite)
	{
		return Map.of(
		    AssignmentTier.EASY, new AmountRange(0, easy),
		    AssignmentTier.MEDIUM, new AmountRange(easy, medium),
		    AssignmentTier.HARD, new AmountRange(medium, hard),
		    AssignmentTier.ELITE, new AmountRange(hard, elite));
	}

	private static final class Bands
	{
		private static final Map<AssignmentTier, AmountRange> MINUTES = bands(15, 30, 60, 120);
		private static final Map<AssignmentTier, AmountRange> EXPERIENCE = bands(16_000, 40_000, 90_000, 180_000);
		private static final Map<AssignmentTier, AmountRange> ITEM_COUNT = bands(100, 250, 600, 1_200);
	}
}
