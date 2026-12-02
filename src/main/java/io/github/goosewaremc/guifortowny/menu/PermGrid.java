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
					L.t("perm." + groupWords[g] + "." + ACTION_WORDS[a], "<group> can <action>",
						"group", groupLabel(groupWords[g]), "action", actionLabel(ACTION_WORDS[a])),
					() -> perms.get().getPerm(level, action),
					on -> command + (on ? " on" : " off")));
			}
		}
		Forms.toggles(player, title,
			L.t("perm.hint", "<gray>Build = place blocks, Destroy = break blocks, Switch = doors/chests/buttons, Item use = buckets, flint & steel and similar."),
			toggles, back, L.t("perm.saved", "Permissions updated."));
	}

	private static Component groupLabel(String word) {
		return switch (word) {
			case "resident" -> L.t("perm.group.resident", "Residents");
			case "nation" -> L.t("perm.group.nation", "Nation members");
			case "ally" -> L.t("perm.group.ally", "Allies");
			case "outsider" -> L.t("perm.group.outsider", "Outsiders");
			case "friend" -> L.t("perm.group.friend", "Friends");
			case "town" -> L.t("perm.group.town", "Town members");
			default -> Component.text(word);
		};
	}

	private static Component actionLabel(String word) {
		return switch (word) {
			case "build" -> L.t("perm.action.build", "build");
			case "destroy" -> L.t("perm.action.destroy", "destroy");
			case "switch" -> L.t("perm.action.switch", "switch");
			default -> L.t("perm.action.itemuse", "use items");
		};
	}
}
