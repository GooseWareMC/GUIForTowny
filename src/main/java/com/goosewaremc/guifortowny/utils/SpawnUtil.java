package com.goosewaremc.guifortowny.utils;

import com.palmergames.bukkit.towny.TownySettings;
import com.palmergames.bukkit.towny.TownyUniverse;
import com.palmergames.bukkit.towny.exceptions.TownyException;
import com.palmergames.bukkit.towny.object.Government;
import com.palmergames.bukkit.towny.object.Nation;
import com.palmergames.bukkit.towny.object.Resident;
import com.palmergames.bukkit.towny.object.Town;
import com.palmergames.bukkit.towny.object.spawnlevel.NationSpawnLevel;
import com.palmergames.bukkit.towny.object.spawnlevel.TownSpawnLevel;
import com.palmergames.bukkit.towny.permissions.PermissionNodes;
import com.palmergames.bukkit.towny.permissions.TownyPermissionSource;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

/**
 * Whether Towny would let a player spawn somewhere, so the GUI can leave out or grey out spawns that would be refused.
 * Towny doesn't offer this itself, so it follows the rules in Towny's own SpawnUtil. It only decides what's shown: Towny
 * still checks every spawn. Things that soon change (cooldowns, jail, money, where the player is) aren't counted.
 */
public final class SpawnUtil {

	private SpawnUtil() {}

	/** Whether the player may spawn at this town or nation. */
	public static boolean canSpawn(Player player, Government place) {
		if (!place.hasSpawn())
			return false;
		return place instanceof Town town ? canSpawnAtTown(player, town, false) : canSpawnAtNation(player, (Nation) place);
	}

	/** Whether the player may spawn at this town's outposts. */
	public static boolean canSpawnAtOutposts(Player player, Town town) {
		return town.hasOutpostSpawn() && canSpawnAtTown(player, town, true);
	}

	/** Whether the player may use their nation's outpost command to spawn at this town's outposts. */
	public static boolean canSpawnAtNationOutposts(Player player, Town town) {
		Resident resident = ResidentUtil.resident(player);
		if (resident != null && deniedAsConquered(resident.getTownOrNull()))
			return false;
		return !town.isRuined() && canSpawnAtOutposts(player, town);
	}

	private static boolean canSpawnAtTown(Player player, Town town, boolean outpost) {
		Resident resident = ResidentUtil.resident(player);
		if (resident == null)
			return false;
		if (isSpawnAdmin(player, resident))
			return true;
		TownSpawnLevel level = townLevel(resident, town, outpost);
		if (level == null || level == TownSpawnLevel.UNAFFILIATED && !town.isPublic())
			return false;
		try {
			level.checkIfAllowed(player, town); // the config and the player's permissions
			return true;
		} catch (TownyException e) {
			return false;
		}
	}

	/** How the player is related to the town, or null if that alone rules out spawning there. */
	private static @Nullable TownSpawnLevel townLevel(Resident resident, Town town, boolean outpost) {
		Town myTown = resident.getTownOrNull();
		if (TownySettings.trustedResidentsGetToSpawnToTown()
			&& (town.hasTrustedResident(resident) || myTown != null && town.hasTrustedTown(myTown)))
			return TownSpawnLevel.TOWN_RESIDENT;
		if (town.equals(myTown))
			return outpost ? TownSpawnLevel.TOWN_RESIDENT_OUTPOST : TownSpawnLevel.TOWN_RESIDENT;
		Nation myNation = resident.getNationOrNull();
		Nation theirNation = town.getNationOrNull();
		if (myNation == null || theirNation == null)
			return TownSpawnLevel.UNAFFILIATED;
		if (myNation.equals(theirNation))
			return publicEnough(resident, town, PermissionNodes.TOWNY_SPAWN_NATION_BYPASS_PUBLIC) ? TownSpawnLevel.PART_OF_NATION : null;
		if (theirNation.hasEnemy(myNation)) // enemies may only go to peaceful towns, if the config lets them
			return town.isNeutral() && TownySettings.areEnemiesAllowedToSpawnToPeacefulTowns() ? TownSpawnLevel.TOWN_RESIDENT : null;
		if (theirNation.hasAlly(myNation))
			return publicEnough(resident, town, PermissionNodes.TOWNY_SPAWN_ALLY_BYPASS_PUBLIC) ? TownSpawnLevel.NATION_ALLY : null;
		return TownSpawnLevel.UNAFFILIATED;
	}

	/** The config can require towns to be public even for their nation and its allies. */
	private static boolean publicEnough(Resident resident, Town town, PermissionNodes bypass) {
		return town.isPublic() || !TownySettings.isAllySpawningRequiringPublicStatus() || resident.hasPermissionNode(bypass.getNode());
	}

	private static boolean canSpawnAtNation(Player player, Nation nation) {
		Resident resident = ResidentUtil.resident(player);
		if (resident == null)
			return false;
		Town myTown = resident.getTownOrNull();
		if (myTown != null && nation.hasTown(myTown) && deniedAsConquered(myTown))
			return false; // admins too
		if (isSpawnAdmin(player, resident))
			return true;
		Nation myNation = resident.getNationOrNull();
		NationSpawnLevel level;
		if (nation.equals(myNation))
			level = NationSpawnLevel.PART_OF_NATION;
		else if (myNation != null && nation.hasEnemy(myNation))
			return false;
		else if (myNation != null && nation.hasAlly(myNation))
			level = NationSpawnLevel.NATION_ALLY;
		else if (nation.isPublic())
			level = NationSpawnLevel.UNAFFILIATED;
		else
			return false;
		try {
			level.checkIfAllowed(player, nation); // the config and the player's permissions
			return true;
		} catch (TownyException e) {
			return false;
		}
	}

	private static boolean deniedAsConquered(@Nullable Town town) {
		return town != null && town.isConquered() && TownySettings.isConqueredTownsDeniedNationSpawn();
	}

	private static boolean isSpawnAdmin(Player player, Resident resident) {
		TownyPermissionSource permissions = TownyUniverse.getInstance().getPermissionSource();
		return permissions.isTownyAdmin(player)
			|| !resident.hasMode("adminbypass") && permissions.testPermission(player, PermissionNodes.TOWNY_SPAWN_ADMIN.getNode());
	}
}
