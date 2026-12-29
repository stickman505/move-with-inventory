package com.movewithinventory;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;

@ConfigGroup(MoveWithInventoryConfig.GROUP)
public interface MoveWithInventoryConfig extends Config
{
	String GROUP = "movewithinventory";

	@ConfigItem(
		keyName = "showSidebar",
		name = "Show sidebar panel",
		description = "Show the list of overlays that move with the inventory in the sidebar"
	)
	default boolean showSidebar()
	{
		return false;
	}

	@ConfigItem(
		keyName = "movedOverlays",
		name = "",
		description = "",
		hidden = true
	)
	default String movedOverlays()
	{
		return "";
	}

	@ConfigItem(
		keyName = "movedOverlays",
		name = "",
		description = ""
	)
	void movedOverlays(String overlays);
}
