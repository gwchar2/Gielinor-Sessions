package com.gielinor_sessions.catalogue;

import java.util.Map;
import java.util.OptionalInt;
import net.runelite.api.gameval.VarPlayerID;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

public class BossKillCountersTest
{
	@Test
	public void readsOnlyTheNamedPersonalCounterForEachSupportedBoss()
	{
		Map<Integer, Integer> serverValues = Map.of(
		    VarPlayerID.TOTAL_RAT_BOSS_KILLS, 122,
		    VarPlayerID.TOTAL_MOLE_KILLS, 31,
		    VarPlayerID.TOTAL_SARACHNIS_KILLS, 52,
		    VarPlayerID.TOTAL_VORKATH_KILLS, 64);

		assertEquals(OptionalInt.of(122), BossKillCounters.read("boss.scurrius", serverValues::get));
		assertEquals(OptionalInt.of(31), BossKillCounters.read("boss.giant-mole", serverValues::get));
		assertEquals(OptionalInt.of(52), BossKillCounters.read("boss.sarachnis", serverValues::get));
		assertEquals(OptionalInt.of(64), BossKillCounters.read("boss.vorkath", serverValues::get));
	}

	@Test
	public void ignoresUnknownTargetsAndUninitializedValues()
	{
		assertEquals(OptionalInt.empty(), BossKillCounters.read("clue.elite", varp ->
		{
			fail("An unsupported target must not read an unrelated varp");
			return 42;
		}));
		assertEquals(OptionalInt.empty(), BossKillCounters.read("boss.scurrius", varp -> 0));
		assertEquals(OptionalInt.empty(), BossKillCounters.read("boss.scurrius", varp -> -1));
	}
}
