package com.gielinor_sessions.catalogue;

import java.util.Arrays;
import java.util.Optional;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import net.runelite.api.Skill;
import net.runelite.api.gameval.ItemID;

@Getter
@RequiredArgsConstructor
public enum SkillingRecipe
{
	GREEN_DHIDE_BODY("recipe.green-dhide-body", Skill.CRAFTING, ItemID.DRAGONHIDE_BODY, 63, 186, true),
	LOBSTER("recipe.lobster", Skill.COOKING, ItemID.LOBSTER, 40, 120, false);

	private final String id;
	private final Skill skill;
	private final int itemId;
	private final int requiredLevel;
	private final int exactXp;
	private final boolean membersOnly;

	public static Optional<SkillingRecipe> find(String targetId)
	{
		return Arrays.stream(values()).filter(recipe -> recipe.id.equals(targetId)).findFirst();
	}
}
