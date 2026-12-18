package com.gielinor_sessions.resources.achievement_diaries.requirements;

import com.gielinor_sessions.player_state_domain.PlayerState;
import lombok.Getter;
import net.runelite.api.Skill;

@Getter
public final class AD_SKILL_REQUIREMENT implements AD_REQUIREMENT
{
	private final Skill skill;
	private final int level;

	public AD_SKILL_REQUIREMENT(Skill skill, int level)
	{
		this.skill = skill;
		this.level = level;
	}

	@Override
	public Status evaluate(PlayerState playerState)
	{
		Integer skillLevel = playerState.getLevels().get(skill);
		if (skillLevel == null || skillLevel < 1)
		{
			return Status.UNKNOWN;
		}
		return skillLevel >= level ? Status.MET : Status.UNMET;
	}
}
