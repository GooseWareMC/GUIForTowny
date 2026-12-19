package com.goosewaremc.guifortowny.utils;

import com.palmergames.bukkit.towny.TownySettings;
import com.palmergames.bukkit.towny.TownyUniverse;
import com.palmergames.bukkit.towny.exceptions.TownyException;
import com.palmergames.bukkit.towny.object.Government;
import com.palmergames.bukkit.towny.object.Nation;
import com.palmergames.bukkit.towny.object.Position;
import com.palmergames.bukkit.towny.object.Resident;
import com.palmergames.bukkit.towny.object.Town;
import com.palmergames.bukkit.towny.object.Translatable;
import com.palmergames.bukkit.towny.object.spawnlevel.NationSpawnLevel;
import com.palmergames.bukkit.towny.object.spawnlevel.TownSpawnLevel;
import com.palmergames.bukkit.towny.permissions.PermissionNodes;
import com.palmergames.bukkit.towny.permissions.TownyPermissionSource;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

/**
 * Why Towny would refuse to let a player spawn somewhere, in Towny's own words, so the GUI can grey out the spawn and
 * say so. Towny doesn't offer this itself, so it follows the rules in Towny's own SpawnUtil. It only decides what's
 * shown: Towny still checks every spawn. Things that soon change (cooldowns, jail, money, where the player is) aren't
 * counted.
 */
public final class SpawnUtil {

	private SpawnUtil() {}

	private interface Check {
		void run(Resident resident) throws TownyException;
	}

	/** Why the player can't spawn at this town or nation, or null if they can. */
	public static @Nullable Component reasonNotToSpawn(Player player, Government place) {
		return reason(player, resident -> {
			if (place instanceof Nation nation)
				checkNation(player, resident, nation);
			else
				checkTown(player, resident, (Town) place, false);
		});
	}

	/** Why the player can't spawn at any of their town's outposts, or null if they can. */
	public static @Nullable Component reasonNotToSpawnAtOutposts(Player player, Town town) {
		return reason(player, resident -> checkTown(player, resident, town, true));
	}

	/** Why the player can't spawn at their town's outpost with this number, or null if they can. */
	public static @Nullable Component reasonNotToSpawnAtOutpost(Player player, Town town, int number) {
		return reason(player, resident -> checkOutpost(player, resident, town, number));
	}

	/** Why the player can't use their nation's outpost command to spawn at a town's outpost, or null if they can. */
	public static @Nullable Component reasonNotToSpawnAtNationOutpost(Player player, Town town, int number) {
		return reason(player, resident -> {
			if (isDeniedAsConquered(resident.getTownOrNull()))
				throw new TownyException(Translatable.of("nation_outpost_not_allowed_for_conquered_towns"));
			checkOutpost(player, resident, town, number);
		});
	}

	private static @Nullable Component reason(Player player, Check check) {
		Resident resident = ResidentUtil.resident(player);
		if (resident == null)
			return null; // Towny will say so
		try {
			check.run(resident);
			return null;
		} catch (TownyException e) {
			return e.errorMessage(player);
		}
	}

	private static void checkOutpost(Player player, Resident resident, Town town, int number) throws TownyException {
		if (!isTownyAdmin(player) && TownySettings.isOutpostLimitStoppingTeleports() && TownySettings.isOutpostsLimitedByLevels()
			&& town.isOverOutpostLimit() && number > town.getOutpostLimit())
			throw new TownyException(Translatable.of("msg_err_over_outposts_limit", town.getMaxOutpostSpawn(), town.getOutpostLimit()));
		checkTown(player, resident, town, true);
	}

	private static void checkTown(Player player, Resident resident, Town town, boolean outpost) throws TownyException {
		if (!outpost)
			town.getSpawn(); // throws if none is set
		if (!isSpawnAdmin(player, resident)) {
			TownSpawnLevel level = townLevel(resident, town, outpost);
			if (level == TownSpawnLevel.UNAFFILIATED && !town.isPublic())
				throw new TownyException(Translatable.of(TownySettings.isConfigAllowingPublicTownSpawnTravel() ? "msg_err_not_public" : "msg_err_town_unaffiliated"));
			level.checkIfAllowed(player, town); // the config and the player's permissions
		}
		checkOutlaw(player, resident, town);
	}

	/** How the player is related to the town. Throws if that alone rules out spawning there. */
	private static TownSpawnLevel townLevel(Resident resident, Town town, boolean outpost) throws TownyException {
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
		if (myNation.equals(theirNation)) {
			checkPublicEnough(resident, town, PermissionNodes.TOWNY_SPAWN_NATION_BYPASS_PUBLIC);
			return TownSpawnLevel.PART_OF_NATION;
		}
		if (theirNation.hasEnemy(myNation)) {
			if (town.isNeutral() && TownySettings.areEnemiesAllowedToSpawnToPeacefulTowns())
				return TownSpawnLevel.TOWN_RESIDENT;
			throw new TownyException(Translatable.of("msg_err_public_spawn_enemy"));
		}
		if (theirNation.hasAlly(myNation)) {
			checkPublicEnough(resident, town, PermissionNodes.TOWNY_SPAWN_ALLY_BYPASS_PUBLIC);
			return TownSpawnLevel.NATION_ALLY;
		}
		return TownSpawnLevel.UNAFFILIATED;
	}

	/** The config can require towns to be public even for their nation and its allies. */
	private static void checkPublicEnough(Resident resident, Town town, PermissionNodes bypass) throws TownyException {
		if (!town.isPublic() && TownySettings.isAllySpawningRequiringPublicStatus() && !resident.hasPermissionNode(bypass.getNode()))
			throw new TownyException(Translatable.of("msg_err_ally_isnt_public", town));
	}

	private static void checkNation(Player player, Resident resident, Nation nation) throws TownyException {
		Town myTown = resident.getTownOrNull();
		if (myTown != null && nation.hasTown(myTown) && isDeniedAsConquered(myTown))
			throw new TownyException(Translatable.of("nation_spawn_not_allowed_for_conquered_towns")); // admins too
		nation.getSpawn(); // throws if none is set
		if (!isSpawnAdmin(player, resident)) {
			NationSpawnLevel level = nationLevel(resident, nation);
			if (level == NationSpawnLevel.UNAFFILIATED && !nation.isPublic())
				throw new TownyException(Translatable.of(TownySettings.isConfigAllowingPublicNationSpawnTravel() ? "msg_err_nation_not_public" : "msg_err_nation_unaffiliated"));
			level.checkIfAllowed(player, nation); // the config and the player's permissions
		}
		Position spawn = nation.spawnPosition();
		checkOutlaw(player, resident, spawn == null ? null : spawn.worldCoord().getTownOrNull());
	}

	private static NationSpawnLevel nationLevel(Resident resident, Nation nation) throws TownyException {
		Nation myNation = resident.getNationOrNull();
		if (nation.equals(myNation))
			return NationSpawnLevel.PART_OF_NATION;
		if (myNation != null && nation.hasEnemy(myNation))
			throw new TownyException(Translatable.of("msg_err_public_spawn_enemy"));
		if (myNation != null && nation.hasAlly(myNation))
			return NationSpawnLevel.NATION_ALLY;
		return NationSpawnLevel.UNAFFILIATED;
	}

	/** Outlaws can't spawn into the town, whichever town or nation spawn is used. */
	private static void checkOutlaw(Player player, Resident resident, @Nullable Town town) throws TownyException {
		if (town != null && town.hasOutlaw(resident) && !isTownyAdmin(player))
			throw new TownyException(Translatable.of("msg_error_cannot_town_spawn_youre_an_outlaw_in_town", town.getName()));
	}

	private static boolean isDeniedAsConquered(@Nullable Town town) {
		return town != null && town.isConquered() && TownySettings.isConqueredTownsDeniedNationSpawn();
	}

	private static boolean isTownyAdmin(Player player) {
		return TownyUniverse.getInstance().getPermissionSource().isTownyAdmin(player);
	}

	private static boolean isSpawnAdmin(Player player, Resident resident) {
		TownyPermissionSource permissions = TownyUniverse.getInstance().getPermissionSource();
		return permissions.isTownyAdmin(player)
			|| !resident.hasMode("adminbypass") && permissions.testPermission(player, PermissionNodes.TOWNY_SPAWN_ADMIN.getNode());
	}
}
