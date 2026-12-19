package com.gielinor_sessions.catalogue;

import com.gielinor_sessions.resources.achievement_diaries.requirements.AD_QUEST_REQUIREMENT;
import com.gielinor_sessions.resources.achievement_diaries.requirements.AD_SKILL_REQUIREMENT;
import com.gielinor_sessions.task.ActivityDefinition;
import com.gielinor_sessions.task.AssignmentTier;
import com.gielinor_sessions.task.CompletionSignal;
import com.gielinor_sessions.task.ObjectiveDefinition;
import com.gielinor_sessions.task.ObjectiveType;
import com.gielinor_sessions.task.TaskType;
import com.gielinor_sessions.task.requirement.Requirement;
import com.gielinor_sessions.task.requirement.Requirement.Status;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.Skill;

public enum QuestActivity
{
	COOKS_ASSISTANT("quest.cooks-assistant", Quest.COOKS_ASSISTANT, AssignmentTier.EASY, false, List.of()),
	RUNE_MYSTERIES("quest.rune-mysteries", Quest.RUNE_MYSTERIES, AssignmentTier.EASY, false, List.of()),
	LOST_CITY("quest.lost-city", Quest.LOST_CITY, AssignmentTier.MEDIUM, true, List.of(),
	    new AD_SKILL_REQUIREMENT(Skill.CRAFTING, 31), new AD_SKILL_REQUIREMENT(Skill.WOODCUTTING, 36)),
	THE_LOST_TRIBE("quest.the-lost-tribe", Quest.THE_LOST_TRIBE, AssignmentTier.MEDIUM, true,
	    List.of(Quest.GOBLIN_DIPLOMACY, Quest.RUNE_MYSTERIES), new AD_SKILL_REQUIREMENT(Skill.AGILITY, 13),
	    new AD_SKILL_REQUIREMENT(Skill.THIEVING, 13), new AD_SKILL_REQUIREMENT(Skill.MINING, 17)),
	UNDERGROUND_PASS("quest.underground-pass", Quest.UNDERGROUND_PASS, AssignmentTier.HARD, true,
	    List.of(Quest.BIOHAZARD, Quest.PLAGUE_CITY), new AD_SKILL_REQUIREMENT(Skill.RANGED, 25));

	private final Quest quest;
	private final boolean membersOnly;
	private final List<Quest> prerequisites;
	private final ActivityDefinition definition;

	QuestActivity(String id, Quest quest, AssignmentTier tier, boolean membersOnly, List<Quest> prerequisites,
	    Requirement... otherRequirements)
	{
		this.quest = quest;
		this.membersOnly = membersOnly;
		this.prerequisites = prerequisites;
		List<Requirement> requirements = new ArrayList<>(List.of(otherRequirements));
		prerequisites.forEach(prerequisite -> requirements.add(new AD_QUEST_REQUIREMENT(prerequisite)));
		ObjectiveDefinition objective = new ObjectiveDefinition("complete", ObjectiveType.QUEST_COMPLETION,
		    new CompletionSignal(CompletionSignal.Type.QUEST_STATUS, quest.name()), List.of(),
		    Map.of(tier, new ObjectiveDefinition.AmountRange(0, 1)), amount -> "Complete " + quest.getName());
		definition = new ActivityDefinition(id, quest.getName(), TaskType.QUEST, tier,
		    requirements, List.of(objective));
	}

	private static final List<ActivityDefinition> ENTRIES = Arrays.stream(values())
	    .map(entry -> entry.definition).collect(Collectors.toUnmodifiableList());
	private static final Set<Quest> TRACKED_QUESTS = trackedQuests();

	public static List<ActivityDefinition> entries()
	{
		return ENTRIES;
	}

	public static Set<Quest> questsToRead()
	{
		return TRACKED_QUESTS;
	}

	private static Set<Quest> trackedQuests()
	{
		Set<Quest> quests = EnumSet.noneOf(Quest.class);
		for (QuestActivity entry : values())
		{
			quests.add(entry.quest);
			quests.addAll(entry.prerequisites);
		}
		return Collections.unmodifiableSet(quests);
	}

	public static Status availability(ActivityDefinition activity, boolean membersWorld, Map<Quest, QuestState> observed)
	{
		for (QuestActivity entry : values())
		{
			if (entry.definition.getId().equals(activity.getId()))
			{
				if (entry.membersOnly && !membersWorld)
				{
					return Status.UNMET;
				}
				QuestState state = observed.get(entry.quest);
				if (state == null)
				{
					return Status.UNKNOWN;
				}
				return state == QuestState.FINISHED ? Status.UNMET : Status.MET;
			}
		}
		return Status.UNKNOWN;
	}

	public static Optional<Quest> questForSignal(CompletionSignal signal)
	{
		if (signal.getType() != CompletionSignal.Type.QUEST_STATUS)
		{
			return Optional.empty();
		}
		return Arrays.stream(values()).map(entry -> entry.quest)
		    .filter(quest -> quest.name().equals(signal.getTargetId())).findFirst();
	}
}
