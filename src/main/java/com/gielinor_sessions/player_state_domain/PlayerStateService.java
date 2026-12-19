package com.gielinor_sessions.player_state_domain;

import com.gielinor_sessions.resources.DiaryService;
import com.gielinor_sessions.resources.achievement_diaries.AD_TASK;

import net.runelite.api.Client;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.Skill;
import net.runelite.api.gameval.VarPlayerID;
import javax.inject.Inject;
import javax.inject.Singleton;
import java.util.Map;
import java.util.Set;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Singleton
@Getter
public class PlayerStateService
{
	private PlayerState playerState = new PlayerState();
	private final Client client;
	private final DiaryService diaryService;

	@Inject
	public PlayerStateService(Client client, DiaryService diaryService)
	{
		this.client = client;
		this.diaryService = diaryService;
	}

	public void init()
	{
		playerState = new PlayerState();
		refreshSkillSnapshot();
		snapshotQuests();
		diaryService.populateIncompleteTasks(playerState);
	}

	public void refreshCombatAchievements()
	{
		diaryService.populateIncompleteCombatAchievements(playerState);
	}

	public void updateCombatAchievements(int varpId)
	{
		diaryService.updateCombatAchievements(playerState, varpId);
	}

	public boolean isCombatCompletionVarp(int varpId)
	{
		return diaryService.isCombatCompletionVarp(varpId);
	}

	public void refreshSkillSnapshot()
	{
		playerState.getLevels().clear();
		playerState.getExperience().clear();
		for (Skill skill : Skill.values())
		{
			playerState.getLevels().put(skill, client.getRealSkillLevel(skill));
			playerState.getExperience().put(skill, client.getSkillExperience(skill));
		}
		playerState.setCombatLevel(client.getLocalPlayer().getCombatLevel());
	}

	private void snapshotQuests()
	{
		playerState.getCompletedQuestSet().clear();
		playerState.getNotStartedQuestSet().clear();
		playerState.getInProgressQuestSet().clear();
		for (Quest quest : Quest.values())
		{
			QuestState state = quest.getState(client);
			switch (state)
			{
				case FINISHED:
					playerState.getCompletedQuestSet().add(quest);
					break;
				case NOT_STARTED:
					playerState.getNotStartedQuestSet().add(quest);
					break;
				case IN_PROGRESS:
					playerState.getInProgressQuestSet().add(quest);
					break;
				default:
					break;
			}
		}
		refreshQuestPoints();
	}

	public Map<AD_TASK, Boolean> updateAchievementDiaries()
	{
		return diaryService.updateAchievementDiaries(playerState);
	}

	public void updateSkill(Skill _skill, int _level, int _exp)
	{
		playerState.getLevels().put(_skill, _level);
		playerState.getExperience().put(_skill, _exp);
		log.debug("Skill: {} Level: {} exp: {}", _skill.getName(), _level, _exp);
	}

	public QuestState refreshQuest(Quest quest)
	{
		QuestState state = readQuestState(quest);
		Set<Quest> completed = playerState.getCompletedQuestSet();
		Set<Quest> notStarted = playerState.getNotStartedQuestSet();
		Set<Quest> inProgress = playerState.getInProgressQuestSet();
		QuestState previous = completed.contains(quest) ? QuestState.FINISHED
		    : notStarted.contains(quest) ? QuestState.NOT_STARTED
		    : inProgress.contains(quest) ? QuestState.IN_PROGRESS : null;
		if (state != previous)
		{
			completed.remove(quest);
			notStarted.remove(quest);
			inProgress.remove(quest);
			if (state == QuestState.FINISHED)
			{
				completed.add(quest);
			}
			else if (state == QuestState.NOT_STARTED)
			{
				notStarted.add(quest);
			}
			else if (state == QuestState.IN_PROGRESS)
			{
				inProgress.add(quest);
			}
			log.debug("Quest {} state {} -> {}", quest.name(), previous, state);
		}
		return state;
	}

	public void refreshQuestPoints()
	{
		int points = client.getVarpValue(VarPlayerID.QP);
		playerState.setQuestPoints(points >= 0 ? points : null);
	}

	private QuestState readQuestState(Quest quest)
	{
		try
		{
			return quest.getState(client);
		}
		catch (RuntimeException e)
		{
			log.debug("Could not verify quest {} ({})", quest.name(), e.getClass().getSimpleName());
			return null;
		}
	}
}
