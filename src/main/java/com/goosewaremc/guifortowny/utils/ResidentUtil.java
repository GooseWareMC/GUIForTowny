package com.goosewaremc.guifortowny.utils;

import com.palmergames.bukkit.towny.TownyAPI;
import com.palmergames.bukkit.towny.TownyUniverse;
import com.palmergames.bukkit.towny.object.Resident;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.util.concurrent.TimeUnit;

/** Small helpers for finding Towny residents and reading their data. */
public final class ResidentUtil {

	private ResidentUtil() {}

	public static @Nullable Resident resident(Player player) {
		return TownyAPI.getInstance().getResident(player);
	}

	public static @Nullable Resident resident(String name) {
		return TownyUniverse.getInstance().getResident(name);
	}

	public static boolean online(Resident resident) {
		Player player = resident.getPlayer();
		return player != null && player.isOnline();
	}

	/** Whole hours until a jailed resident is released (0 if not jailed or the time is up). */
	public static long jailHoursLeft(Resident resident) {
		Long unjail = resident.getUnjailTime();
		return unjail == null ? 0 : Math.max(0, TimeUnit.MILLISECONDS.toHours(unjail - System.currentTimeMillis()));
	}
}
