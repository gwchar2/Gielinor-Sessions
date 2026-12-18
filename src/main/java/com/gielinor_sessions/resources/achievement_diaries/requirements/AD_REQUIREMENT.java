package com.gielinor_sessions.resources.achievement_diaries.requirements;

import com.gielinor_sessions.player_state_domain.PlayerState;
import com.gielinor_sessions.task.requirement.Requirement;

public interface AD_REQUIREMENT extends Requirement
{
	default boolean isSatisfied(PlayerState playerState)
	{
		return evaluate(playerState) == Status.MET;
	}
}
