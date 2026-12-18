package com.gielinor_sessions.catalogue;

import com.gielinor_sessions.resources.achievement_diaries.requirements.AD_QUEST_REQUIREMENT;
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
import java.util.stream.Collectors;
import net.runelite.api.Quest;

public enum BossActivity
{
	SCURRIUS("boss.scurrius", "Scurrius", AssignmentTier.EASY, List.of(), Map.of(
	    AssignmentTier.EASY, new AmountRange(0, 5),
	    AssignmentTier.MEDIUM, new AmountRange(5, 12),
	    AssignmentTier.HARD, new AmountRange(12, 24),
	    AssignmentTier.ELITE, new AmountRange(24, 40))),
	GIANT_MOLE("boss.giant-mole", "Giant Mole", AssignmentTier.EASY, List.of(), Map.of(
	    AssignmentTier.EASY, new AmountRange(0, 4),
	    AssignmentTier.MEDIUM, new AmountRange(4, 10),
	    AssignmentTier.HARD, new AmountRange(10, 20),
	    AssignmentTier.ELITE, new AmountRange(20, 32))),
	SARACHNIS("boss.sarachnis", "Sarachnis", AssignmentTier.MEDIUM, List.of(), Map.of(
	    AssignmentTier.MEDIUM, new AmountRange(0, 5),
	    AssignmentTier.HARD, new AmountRange(5, 12),
	    AssignmentTier.ELITE, new AmountRange(12, 20))),
	VORKATH("boss.vorkath", "Vorkath", AssignmentTier.HARD,
	    List.of(new AD_QUEST_REQUIREMENT(Quest.DRAGON_SLAYER_II)), Map.of(
	        AssignmentTier.HARD, new AmountRange(0, 6),
	        AssignmentTier.ELITE, new AmountRange(6, 12)));

	private static final List<ActivityDefinition> ENTRIES = Arrays.stream(values())
	    .map(BossActivity::getDefinition)
	    .collect(Collectors.toUnmodifiableList());

	private final ActivityDefinition definition;

	BossActivity(String id, String name, AssignmentTier tier, List<Requirement> requirements,
	    Map<AssignmentTier, AmountRange> killBands)
	{
		ObjectiveDefinition killCount = new ObjectiveDefinition("kill-count", ObjectiveType.KILL_COUNT,
		    new CompletionSignal(CompletionSignal.Type.BOSS_KILL_COUNT, id), List.of(), killBands,
		    amount -> "Kill " + name + " " + amount + (amount == 1 ? " time." : " times."));
		definition = new ActivityDefinition(id, name, TaskType.BOSS_KILL, tier, requirements, List.of(killCount));
	}

	public ActivityDefinition getDefinition()
	{
		return definition;
	}

	public static List<ActivityDefinition> entries()
	{
		return ENTRIES;
	}

	/** Evaluate using the logged-in world's membership flag. */
	public static Status availability(boolean membersWorld)
	{
		return membersWorld ? Status.MET : Status.UNMET;
	}
}
