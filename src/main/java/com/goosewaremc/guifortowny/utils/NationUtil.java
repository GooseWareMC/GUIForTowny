package com.goosewaremc.guifortowny.utils;

import com.palmergames.bukkit.towny.TownyUniverse;
import com.palmergames.bukkit.towny.object.Nation;
import org.jetbrains.annotations.Nullable;

/** Small helpers for finding Towny nations. */
public final class NationUtil {

	private NationUtil() {}

	public static @Nullable Nation nation(String name) {
		return TownyUniverse.getInstance().getNation(name);
	}
}
