package io.github.goosewaremc.guifortowny.menu;

import com.palmergames.bukkit.towny.object.TownyPermission;
import io.github.goosewaremc.guifortowny.ui.Forms;
import io.github.goosewaremc.guifortowny.ui.L;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Edits a Towny permission set (who can build, destroy, switch and use items) as a grid of checkboxes.
 * Each change is sent as "&lt;base&gt; &lt;group&gt; &lt;action&gt; on|off".
 */
public final class PermGrid {

	/** Groups for town-owned land, in Towny's PermLevel order: RESIDENT, NATION, ALLY, OUTSIDER. */
	public static final String[] TOWN_WORDS = {"resident", "nation", "ally", "outsider"};
	/** Groups for resident-owned land, in the same order: friends, own town, allies, outsiders. */
	public static final String[] RESIDENT_WORDS = {"friend", "town", "ally", "outsider"};

	private static final String[] ACTION_WORDS = {"build", "destroy", "switch", "itemuse"};
	private static final TownyPermission.ActionType[] ACTIONS = {
		TownyPermission.ActionType.BUILD, TownyPermission.ActionType.DESTROY,
		TownyPermission.ActionType.SWITCH, TownyPermission.ActionType.ITEM_USE};
	private static final TownyPermission.PermLevel[] LEVELS = {
		TownyPermission.PermLevel.RESIDENT, TownyPermission.PermLevel.NATION,
		TownyPermission.PermLevel.ALLY, TownyPermission.PermLevel.OUTSIDER};

	private PermGrid() {}

	public static void open(Player player, Component title, Supplier<TownyPermission> perms, String[] groupWords,
							String baseCommand, Runnable back) {
		List<Forms.Toggle> toggles = new ArrayList<>();
		for (int g = 0; g < LEVELS.length; g++) {
			for (int a = 0; a < ACTIONS.length; a++) {
				TownyPermission.PermLevel level = LEVELS[g];
				TownyPermission.ActionType action = ACTIONS[a];
				String command = baseCommand + " " + groupWords[g] + " " + ACTION_WORDS[a];
				toggles.add(new Forms.Toggle(
					label(groupWords[g] + "." + ACTION_WORDS[a]),
					() -> perms.get().getPerm(level, action),
					on -> command + (on ? " on" : " off")));
			}
		}
		Forms.toggles(player, title,
			L.t("perm.hint", "<gray>Build = place blocks, Destroy = break blocks, Switch = doors/chests/buttons, Item use = buckets, flint & steel and similar."),
			toggles, back, L.t("perm.saved", "Permissions updated."));
	}

	/** Each checkbox has a whole text of its own, so every language can word it naturally. */
	private static Component label(String perm) {
		return switch (perm) {
			case "resident.build" -> L.t("perm.resident.build", "Residents can build");
			case "resident.destroy" -> L.t("perm.resident.destroy", "Residents can destroy");
			case "resident.switch" -> L.t("perm.resident.switch", "Residents can switch");
			case "resident.itemuse" -> L.t("perm.resident.itemuse", "Residents can use items");
			case "nation.build" -> L.t("perm.nation.build", "Nation members can build");
			case "nation.destroy" -> L.t("perm.nation.destroy", "Nation members can destroy");
			case "nation.switch" -> L.t("perm.nation.switch", "Nation members can switch");
			case "nation.itemuse" -> L.t("perm.nation.itemuse", "Nation members can use items");
			case "ally.build" -> L.t("perm.ally.build", "Allies can build");
			case "ally.destroy" -> L.t("perm.ally.destroy", "Allies can destroy");
			case "ally.switch" -> L.t("perm.ally.switch", "Allies can switch");
			case "ally.itemuse" -> L.t("perm.ally.itemuse", "Allies can use items");
			case "outsider.build" -> L.t("perm.outsider.build", "Outsiders can build");
			case "outsider.destroy" -> L.t("perm.outsider.destroy", "Outsiders can destroy");
			case "outsider.switch" -> L.t("perm.outsider.switch", "Outsiders can switch");
			case "outsider.itemuse" -> L.t("perm.outsider.itemuse", "Outsiders can use items");
			case "friend.build" -> L.t("perm.friend.build", "Friends can build");
			case "friend.destroy" -> L.t("perm.friend.destroy", "Friends can destroy");
			case "friend.switch" -> L.t("perm.friend.switch", "Friends can switch");
			case "friend.itemuse" -> L.t("perm.friend.itemuse", "Friends can use items");
			case "town.build" -> L.t("perm.town.build", "Town members can build");
			case "town.destroy" -> L.t("perm.town.destroy", "Town members can destroy");
			case "town.switch" -> L.t("perm.town.switch", "Town members can switch");
			case "town.itemuse" -> L.t("perm.town.itemuse", "Town members can use items");
			default -> Component.text(perm);
		};
	}
}
