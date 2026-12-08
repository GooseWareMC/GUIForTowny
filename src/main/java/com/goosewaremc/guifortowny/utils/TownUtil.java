package com.goosewaremc.guifortowny.utils;

import com.palmergames.bukkit.towny.TownyUniverse;
import com.palmergames.bukkit.towny.object.Town;
import org.jetbrains.annotations.Nullable;

/** Small helpers for finding Towny towns. */
public final class TownUtil {

	private TownUtil() {}

	public static @Nullable Town town(String name) {
		return TownyUniverse.getInstance().getTown(name);
	}
}
