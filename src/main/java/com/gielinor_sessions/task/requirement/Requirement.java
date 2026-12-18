package com.gielinor_sessions.task.requirement;

import com.gielinor_sessions.player_state_domain.PlayerState;

@FunctionalInterface
public interface Requirement
{
	enum Status
	{
		MET,
		UNMET,
		UNKNOWN
	}

	Status evaluate(PlayerState playerState);
}
