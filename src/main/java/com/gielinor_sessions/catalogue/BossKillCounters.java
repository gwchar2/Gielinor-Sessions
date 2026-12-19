package com.gielinor_sessions.catalogue;

import java.util.Map;
import java.util.OptionalInt;
import java.util.function.IntUnaryOperator;
import net.runelite.api.gameval.VarPlayerID;

/** Resolves game-server personal kill totals for the starter boss assignments. */
public final class BossKillCounters
{
	private static final Map<String, Integer> VARPS = Map.of(
	    BossActivity.SCURRIUS.getDefinition().getId(), VarPlayerID.TOTAL_RAT_BOSS_KILLS,
	    BossActivity.GIANT_MOLE.getDefinition().getId(), VarPlayerID.TOTAL_MOLE_KILLS,
	    BossActivity.SARACHNIS.getDefinition().getId(), VarPlayerID.TOTAL_SARACHNIS_KILLS,
	    BossActivity.VORKATH.getDefinition().getId(), VarPlayerID.TOTAL_VORKATH_KILLS);

	private BossKillCounters()
	{
	}

	/**
	 * Read on the client thread for the active character using Client::getServerVarpValue.
	 * A zero might be the unsynchronized client default, so it supplies no baseline.
	 */
	public static OptionalInt read(String activityId, IntUnaryOperator readServerVarp)
	{
		Integer varp = VARPS.get(activityId);
		if (varp == null)
		{
			return OptionalInt.empty();
		}

		int total = readServerVarp.applyAsInt(varp);
		return total > 0 ? OptionalInt.of(total) : OptionalInt.empty();
	}
}
