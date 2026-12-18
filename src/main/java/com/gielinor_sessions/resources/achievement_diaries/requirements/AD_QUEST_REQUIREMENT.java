package com.gielinor_sessions.resources.achievement_diaries.requirements;

import com.gielinor_sessions.player_state_domain.PlayerState;
import lombok.Getter;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;

@Getter
public final class AD_QUEST_REQUIREMENT implements AD_REQUIREMENT
{
	private final Quest quest;
	private final QuestState requiredState;

	public AD_QUEST_REQUIREMENT(Quest quest)
	{
		this(quest, QuestState.FINISHED);
	}

	public AD_QUEST_REQUIREMENT(
	    Quest quest,
	    QuestState requiredState)
	{
		this.quest = quest;
		this.requiredState = requiredState;
	}

	@Override
	public Status evaluate(PlayerState playerState)
	{
		if (requiredState != QuestState.IN_PROGRESS && requiredState != QuestState.FINISHED)
		{
			return Status.UNMET;
		}
		if (playerState.getCompletedQuestSet().contains(quest))
		{
			return Status.MET;
		}
		if (playerState.getInProgressQuestSet().contains(quest))
		{
			return requiredState == QuestState.IN_PROGRESS ? Status.MET : Status.UNMET;
		}
		return playerState.getNotStartedQuestSet().contains(quest) ? Status.UNMET : Status.UNKNOWN;
	}
}
