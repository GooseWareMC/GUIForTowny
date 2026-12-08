package com.goosewaremc.guifortowny.utils;

import com.palmergames.bukkit.towny.TownyUniverse;
import com.palmergames.bukkit.towny.object.Position;
import com.palmergames.bukkit.towny.object.Town;
import com.palmergames.bukkit.towny.object.TownBlock;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.Map;

/** Small helpers for finding Towny towns. */
public final class TownUtil {

	private TownUtil() {}

	public static @Nullable Town town(String name) {
		return TownyUniverse.getInstance().getTown(name);
	}

	/**
	 * The town's outposts by number (as /town outpost takes it), with the name to show for each: its plot's name, or
	 * where it is if it has none. Read from the plots because Town#getOutpostNames can change and save the town.
	 */
	public static Map<Integer, String> outposts(Town town) {
		Map<Integer, String> outposts = new LinkedHashMap<>();
		int number = 0;
		for (Position spawn : town.getOutpostSpawns()) {
			number++;
			TownBlock plot = spawn.worldCoord().getTownBlockOrNull();
			if (plot == null)
				continue;
			String name = plot.hasPlotObjectGroup() ? plot.getPlotObjectGroup().getName() : plot.getName();
			outposts.put(number, !name.isBlank() ? name
				: "#" + number + " " + spawn.world().getName() + " " + spawn.blockX() + ", " + spawn.blockZ());
		}
		return outposts;
	}
}
