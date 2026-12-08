package com.goosewaremc.guifortowny.gui.menu;

import com.palmergames.bukkit.towny.TownyUniverse;
import com.palmergames.bukkit.towny.object.Nation;
import com.palmergames.bukkit.towny.object.Resident;
import com.palmergames.bukkit.towny.object.Town;
import com.palmergames.bukkit.towny.object.TownBlock;
import com.palmergames.bukkit.towny.object.WorldCoord;
import com.goosewaremc.guifortowny.events.MapScreenEvent;
import com.goosewaremc.guifortowny.utils.LanguageUtil;
import com.goosewaremc.guifortowny.gui.components.Screen;
import com.goosewaremc.guifortowny.utils.ResidentUtil;
import com.goosewaremc.guifortowny.utils.PermissionUtil;
import com.goosewaremc.guifortowny.utils.TextUtil;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.entity.Player;

/**
 * A map of the chunks around the player, drawn in the dialog from Towny's claim data.
 * North is up. Each square is one chunk, coloured by who owns it.
 */
public final class MapView {

	private static final int HALF_WIDTH = 15;
	private static final int HALF_HEIGHT = 8;
	private static final String CELL = "■";

	private static final TextColor YOU = NamedTextColor.YELLOW;
	private static final TextColor WILD = TextColor.color(0x4a4a4a);
	private static final TextColor MY_TOWN = NamedTextColor.GREEN;
	private static final TextColor MY_PLOT = TextColor.color(0x9dff9d);
	private static final TextColor MY_NATION = NamedTextColor.DARK_GREEN;
	private static final TextColor ALLY = NamedTextColor.AQUA;
	private static final TextColor ENEMY = NamedTextColor.RED;
	private static final TextColor OTHER = NamedTextColor.GOLD;
	private static final TextColor FOR_SALE = NamedTextColor.LIGHT_PURPLE;

	private MapView() {}

	public static void open(Player player, Runnable back) {
		show(new Screen(LanguageUtil.t("map.title", "<gold>Map around you")).back(back), player, () -> open(player, back));
	}

	/** Fills in and opens the map on the given page (a normal screen, or the main view). */
	public static void show(Screen page, Player player, Runnable self) {
		if (!PermissionUtil.can(player, "towny.map")) {
			page.line(TextUtil.noPermission());
			page.open(player);
			return;
		}
		Resident res = ResidentUtil.resident(player);
		if (res == null)
			return;
		WorldCoord centre = WorldCoord.parseWorldCoord(player);
		Town myTown = res.getTownOrNull();
		Nation myNation = res.getNationOrNull();
		TownyUniverse universe = TownyUniverse.getInstance();

		page.heading(LanguageUtil.t("map.title", "<gold>Map around you"));
		if (!page.inHub())
			page.bodyWidth(320);
		for (int dz = -HALF_HEIGHT; dz <= HALF_HEIGHT; dz++) {
			TextComponent.Builder row = Component.text();
			for (int dx = -HALF_WIDTH; dx <= HALF_WIDTH; dx++) {
				TextColor colour;
				if (dx == 0 && dz == 0) {
					colour = YOU;
				} else {
					TownBlock tb = universe.getTownBlockOrNull(centre.add(dx, dz));
					colour = colourFor(tb, res, myTown, myNation);
				}
				row.append(Component.text(CELL, colour));
			}
			page.line(row.build());
		}
		page.line(Component.empty());
		page.line(LanguageUtil.t("map.legend1", "<yellow>■</yellow> You  <green>■</green> Your town  <#9dff9d>■</#9dff9d> Your plots  <dark_green>■</dark_green> Your nation"));
		page.line(LanguageUtil.t("map.legend2", "<aqua>■</aqua> Allies  <red>■</red> Enemies  <gold>■</gold> Other towns  <light_purple>■</light_purple> For sale  <#4a4a4a>■</#4a4a4a> Wilderness"));
		TownBlock here = centre.getTownBlockOrNull();
		page.line(here == null
			? LanguageUtil.t("map.here.wild", "<gray>You're in the wilderness at <x>, <z>.", "x", player.getLocation().getBlockX(), "z", player.getLocation().getBlockZ())
			: LanguageUtil.t("map.here.town", "<gray>You're in <white><town></white> at <x>, <z>.", "town", TextUtil.nameOr(here.getTownOrNull(), "?"),
				"x", player.getLocation().getBlockX(), "z", player.getLocation().getBlockZ()));

		page.button(LanguageUtil.t("map.refresh", "↻ Refresh"), (p, v) -> self.run());
		// Buttons other plugins add always go last.
		page.pluginButtons(new MapScreenEvent(player));
		page.open(player);
	}

	private static TextColor colourFor(TownBlock tb, Resident res, Town myTown, Nation myNation) {
		if (tb == null)
			return WILD;
		Town town = tb.getTownOrNull();
		if (town == null)
			return WILD;
		if (tb.isForSale() && town.equals(myTown))
			return FOR_SALE;
		if (town.equals(myTown))
			return res.equals(tb.getResidentOrNull()) ? MY_PLOT : MY_TOWN;
		Nation nation = town.getNationOrNull();
		if (myNation != null && nation != null) {
			if (nation.equals(myNation))
				return MY_NATION;
			if (myNation.hasAlly(nation))
				return ALLY;
			if (myNation.hasEnemy(nation))
				return ENEMY;
		}
		return tb.isForSale() ? FOR_SALE : OTHER;
	}
}
