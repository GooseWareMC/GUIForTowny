package com.goosewaremc.guifortowny.utils;

import org.bukkit.entity.Player;

/** Checks Towny permission nodes. */
public final class PermissionUtil {

	private PermissionUtil() {}

	/** True if the player has the Towny command node "towny.command.&lt;node&gt;". */
	public static boolean can(Player player, String node) {
		return player.hasPermission("towny.command." + node);
	}

	/** True if the player has any of the given command nodes. */
	public static boolean canAny(Player player, String... nodes) {
		for (String node : nodes)
			if (can(player, node))
				return true;
		return false;
	}
}
