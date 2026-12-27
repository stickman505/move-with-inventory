package com.movewithinventory;

import net.runelite.client.RuneLite;
import net.runelite.client.externalplugins.ExternalPluginManager;

public class MoveWithInventoryPluginTest
{
	public static void main(String[] args) throws Exception
	{
		ExternalPluginManager.loadBuiltin(MoveWithInventoryPlugin.class);
		RuneLite.main(args);
	}
}
