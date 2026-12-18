package com.gielinor_sessions.catalogue;

import com.gielinor_sessions.resources.achievement_diaries.requirements.AD_QUEST_REQUIREMENT;
import com.gielinor_sessions.resources.achievement_diaries.requirements.AD_SKILL_REQUIREMENT;
import com.gielinor_sessions.task.ActivityDefinition;
import com.gielinor_sessions.task.AssignmentTier;
import com.gielinor_sessions.task.CompletionSignal;
import com.gielinor_sessions.task.ObjectiveDefinition;
import com.gielinor_sessions.task.ObjectiveDefinition.AmountRange;
import com.gielinor_sessions.task.ObjectiveType;
import com.gielinor_sessions.task.TaskType;
import com.gielinor_sessions.task.requirement.Requirement;
import com.gielinor_sessions.task.requirement.Requirement.Status;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.IntFunction;
import java.util.stream.Collectors;
import lombok.Getter;
import net.runelite.api.Quest;
import net.runelite.api.Skill;

public enum MinigameActivity
{
	WINTERTODT("minigame.wintertodt", "Wintertodt", AssignmentTier.EASY,
	    List.of(new AD_SKILL_REQUIREMENT(Skill.FIREMAKING, 50)), "rounds", ObjectiveType.ROUND_COUNT,
	    CompletionSignal.Type.MINIGAME_ROUND_COUNT, roundDescription("Defeat the Wintertodt"), Map.of(
	        AssignmentTier.EASY, new AmountRange(0, 3),
	        AssignmentTier.MEDIUM, new AmountRange(3, 6),
	        AssignmentTier.HARD, new AmountRange(6, 12),
	        AssignmentTier.ELITE, new AmountRange(12, 20))),
	TEMPOROSS("minigame.tempoross", "Tempoross", AssignmentTier.EASY,
	    List.of(new AD_SKILL_REQUIREMENT(Skill.FISHING, 35)), "rounds", ObjectiveType.ROUND_COUNT,
	    CompletionSignal.Type.MINIGAME_ROUND_COUNT, roundDescription("Subdue Tempoross"), Map.of(
	        AssignmentTier.EASY, new AmountRange(0, 3),
	        AssignmentTier.MEDIUM, new AmountRange(3, 6),
	        AssignmentTier.HARD, new AmountRange(6, 12),
	        AssignmentTier.ELITE, new AmountRange(12, 20))),
	GUARDIANS_OF_THE_RIFT("minigame.guardians-of-the-rift", "Guardians of the Rift", AssignmentTier.MEDIUM,
	    List.of(new AD_QUEST_REQUIREMENT(Quest.TEMPLE_OF_THE_EYE), new AD_SKILL_REQUIREMENT(Skill.RUNECRAFT, 27)),
	    "rounds", ObjectiveType.ROUND_COUNT, CompletionSignal.Type.MINIGAME_ROUND_COUNT,
	    roundDescription("Complete Guardians of the Rift"), Map.of(
	        AssignmentTier.MEDIUM, new AmountRange(0, 3),
	        AssignmentTier.HARD, new AmountRange(3, 6),
	        AssignmentTier.ELITE, new AmountRange(6, 12))),
	TITHE_FARM("minigame.tithe-farm", "Tithe Farm", AssignmentTier.MEDIUM,
	    List.of(new AD_SKILL_REQUIREMENT(Skill.FARMING, 34)), "points", ObjectiveType.POINTS_EARNED,
	    CompletionSignal.Type.MINIGAME_POINTS_GAIN,
	    amount -> "Earn " + amount + " Tithe Farm " + (amount == 1 ? "point" : "points"), Map.of(
	        AssignmentTier.MEDIUM, new AmountRange(0, 60),
	        AssignmentTier.HARD, new AmountRange(60, 120),
	        AssignmentTier.ELITE, new AmountRange(120, 200)));

	private static final List<ActivityDefinition> ENTRIES = Arrays.stream(values())
	    .map(MinigameActivity::getDefinition)
	    .collect(Collectors.toUnmodifiableList());

	@Getter
	private final ActivityDefinition definition;

	MinigameActivity(String id, String name, AssignmentTier tier, List<? extends Requirement> requirements,
	    String objectiveId, ObjectiveType objectiveType, CompletionSignal.Type signalType,
	    IntFunction<String> description, Map<AssignmentTier, AmountRange> bands)
	{
		ObjectiveDefinition objective = new ObjectiveDefinition(objectiveId, objectiveType,
		    new CompletionSignal(signalType, id), List.of(), bands, description);
		definition = new ActivityDefinition(id, name, TaskType.MINIGAME, tier, requirements, List.of(objective));
	}

	private static IntFunction<String> roundDescription(String action)
	{
		return amount -> action + " " + amount + (amount == 1 ? " time" : " times");
	}

	public static List<ActivityDefinition> entries()
	{
		return ENTRIES;
	}

	/** World access is observed by the client-thread caller before the roller checks character requirements. */
	public static Status availability(boolean membersWorld)
	{
		return membersWorld ? Status.MET : Status.UNMET;
	}
}
