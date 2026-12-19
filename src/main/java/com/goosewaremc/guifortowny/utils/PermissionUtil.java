package com.goosewaremc.guifortowny.utils;

import com.palmergames.bukkit.towny.TownyUniverse;
import org.bukkit.entity.Player;

/** Checks Towny permission nodes. */
public final class PermissionUtil {

	private PermissionUtil() {}

	/** True if Towny lets the player use the command node "towny.command.&lt;node&gt;", checked the way Towny checks it (wildcards count). */
	public static boolean can(Player player, String node) {
		return TownyUniverse.getInstance().getPermissionSource().testPermission(player, "towny.command." + node);
	}

	/** True if the player has any of the given command nodes. */
	public static boolean canAny(Player player, String... nodes) {
		for (String node : nodes)
			if (can(player, node))
				return true;
		return false;
	}
}
