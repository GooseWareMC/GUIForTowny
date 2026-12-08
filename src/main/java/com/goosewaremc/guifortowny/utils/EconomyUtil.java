package com.goosewaremc.guifortowny.utils;

import com.palmergames.bukkit.towny.TownyEconomyHandler;
import com.palmergames.bukkit.towny.TownySettings;
import com.palmergames.bukkit.towny.TownyUniverse;
import com.palmergames.bukkit.towny.object.Government;
import com.palmergames.bukkit.towny.object.Nation;
import com.palmergames.bukkit.towny.object.Resident;
import com.palmergames.bukkit.towny.object.Town;
import com.palmergames.bukkit.towny.object.spawnlevel.TownSpawnLevel;
import com.palmergames.bukkit.towny.permissions.PermissionNodes;
import com.palmergames.bukkit.towny.permissions.TownyPermissionSource;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

/** Small helpers for Towny's economy: formatting money and reading town and nation banks. */
public final class EconomyUtil {

	private EconomyUtil() {}

	public static boolean eco() {
		return TownyEconomyHandler.isActive();
	}

	public static String money(double amount) {
		return eco() ? TownyEconomyHandler.getFormattedBalance(amount) : String.valueOf(amount);
	}

	/**
	 * The question to ask before spawning at a town (or one of its outposts) or nation, or null if it's free. The spawn
	 * command is sent with "-ignore", so Towny doesn't ask too.
	 */
	public static @Nullable Component spawnQuestion(Player player, Government place) {
		double cost = spawnCost(player, place);
		return cost > 0 ? LanguageUtil.t("spawn.cost.confirm", "Spawning there costs <price>. Continue?", "price", money(cost)) : null;
	}

	/** What Towny will charge the player to spawn there. Towny doesn't offer this itself, so it follows the rules in its SpawnUtil. */
	private static double spawnCost(Player player, Government place) {
		Resident resident = ResidentUtil.resident(player);
		if (!eco() || resident == null || spawnsFree(player, resident))
			return 0;
		TownSpawnLevel level = spawnLevel(resident, place);
		if (level == TownSpawnLevel.UNAFFILIATED && !TownySettings.isPublicSpawnCostAffectedByTownSpawncost())
			return TownySettings.getSpawnTravelCost();
		return Math.min(place.getSpawnCost(), level.getCost());
	}

	private static boolean spawnsFree(Player player, Resident resident) {
		TownyPermissionSource permissions = TownyUniverse.getInstance().getPermissionSource();
		return permissions.isTownyAdmin(player)
			|| !resident.hasMode("adminbypass") && permissions.testPermission(player, PermissionNodes.TOWNY_SPAWN_ADMIN.getNode())
			|| permissions.testPermission(player, PermissionNodes.TOWNY_SPAWN_ADMIN_NOCHARGE.getNode())
			|| permissions.testPermission(player, PermissionNodes.TOWNY_COMMAND_TOWNYADMIN_TOWN_SPAWN_FREECHARGE.getNode());
	}

	/** Which of the config's spawn prices applies. They're the same for towns and nations. */
	private static TownSpawnLevel spawnLevel(Resident resident, Government place) {
		Town myTown = resident.getTownOrNull();
		Nation myNation = resident.getNationOrNull();
		Nation theirNation = place instanceof Town town ? town.getNationOrNull() : (Nation) place;
		if (place.equals(myTown) || place.equals(myNation))
			return TownSpawnLevel.TOWN_RESIDENT;
		if (place instanceof Town town && TownySettings.trustedResidentsGetToSpawnToTown()
			&& (town.hasTrustedResident(resident) || myTown != null && town.hasTrustedTown(myTown)))
			return TownSpawnLevel.TOWN_RESIDENT;
		if (myNation == null || theirNation == null)
			return TownSpawnLevel.UNAFFILIATED;
		if (myNation.equals(theirNation))
			return TownSpawnLevel.PART_OF_NATION;
		if (theirNation.hasEnemy(myNation))
			return TownSpawnLevel.TOWN_RESIDENT; // only allowed to peaceful towns, at this price
		return theirNation.hasAlly(myNation) ? TownSpawnLevel.NATION_ALLY : TownSpawnLevel.UNAFFILIATED;
	}

	public static String balance(Government government) {
		try {
			return money(government.getAccount().getHoldingBalance());
		} catch (Exception e) {
			return "?";
		}
	}

	public static double holding(Government government) {
		try {
			return government.getAccount().getHoldingBalance();
		} catch (Exception e) {
			return Double.NaN;
		}
	}
}
