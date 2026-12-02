package io.github.goosewaremc.guifortowny.menu;

import com.palmergames.bukkit.towny.object.Resident;
import io.github.goosewaremc.guifortowny.GUIForTowny;
import io.github.goosewaremc.guifortowny.ui.L;
import io.github.goosewaremc.guifortowny.ui.Page;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.time.Duration;
import java.util.List;

/**
 * The main view. Two rows of clickable tabs sit at the top (sections, then views within the section) and the
 * selected view's content and buttons fill the rest. Tabs that can't be used stay in place, greyed out.
 */
public final class Hub {

	/** One choice in the second row of tabs. */
	private record View(String id, String key, String label) {}

	/** One choice in the top row of tabs, with its second-row views. */
	private record Section(String id, String key, String label, List<View> views) {}

	private static final List<Section> SECTIONS = List.of(
		new Section("towns", "hub.towns", "Towns", List.of(
			new View("mytown", "hub.mytown", "My Town"),
			new View("alltowns", "hub.alltowns", "All Towns"))),
		new Section("nations", "hub.nations", "Nations", List.of(
			new View("mynation", "hub.mynation", "My Nation"),
			new View("allnations", "hub.allnations", "All Nations"))),
		new Section("residents", "hub.residents", "Residents", List.of(
			new View("profile", "hub.profile", "My Profile"),
			new View("allresidents", "hub.allresidents", "All Residents"))),
		new Section("plots", "hub.plots", "Plots", List.of(
			new View("thisplot", "hub.thisplot", "This Plot"),
			new View("map", "hub.map", "Map"))),
		new Section("world", "hub.world", "World", List.of(
			new View("thisworld", "hub.thisworld", "This World"),
			new View("allworlds", "hub.allworlds", "All Worlds"))),
		new Section("admin", "hub.admin", "Admin", List.of(
			new View("admin", "hub.adminview", "Admin Tools"))));

	private static final ClickCallback.Options OPTIONS = ClickCallback.Options.builder()
		.uses(ClickCallback.UNLIMITED_USES)
		.lifetime(Duration.ofMinutes(30))
		.build();

	private Hub() {}

	/** Opens the main view on its default tab: My Town, or All Towns for a player without a town. */
	public static void open(Player player) {
		open(player, "towns", null);
	}

	/**
	 * Opens the main view on a section and view. If the view is null or can't be used, the section's first
	 * usable view is shown instead.
	 */
	public static void open(Player player, String sectionId, @Nullable String viewId) {
		Resident res = Tw.resident(player);
		if (res == null) {
			player.closeDialog();
			return;
		}
		Section section = SECTIONS.stream().filter(s -> s.id().equals(sectionId)).findFirst().orElse(SECTIONS.get(0));
		View view = section.views().stream().filter(v -> v.id().equals(viewId) && available(player, res, v.id())).findFirst()
			.orElseGet(() -> section.views().stream().filter(v -> available(player, res, v.id())).findFirst().orElse(section.views().get(0)));
		Runnable self = () -> open(player, section.id(), view.id());

		Component topRow = Component.empty();
		for (Section s : SECTIONS) {
			boolean usable = s.views().stream().anyMatch(v -> available(player, res, v.id()));
			topRow = topRow.append(tab(player, L.t(s.key(), s.label()), s == section, usable, () -> open(player, s.id(), null)))
				.append(Component.space());
		}
		Component secondRow = Component.empty();
		for (View v : section.views())
			secondRow = secondRow.append(tab(player, L.t(v.key(), v.label()), v == view, available(player, res, v.id()),
				() -> open(player, section.id(), v.id()))).append(Component.space());

		Page page = new Page(L.t("hub.title", "<gold><bold>Towny")).hub(self).bodyWidth(420)
			.line(topRow)
			.line(Component.empty())
			.line(secondRow)
			.line(L.t("hub.divider", "<dark_gray>──────────────────────────────"));
		show(page, player, res, view.id(), self);
	}

	private static boolean available(Player player, Resident res, String viewId) {
		return switch (viewId) {
			case "mytown" -> res.hasTown();
			case "mynation" -> res.hasNation();
			case "map" -> Tw.can(player, "towny.map");
			case "allworlds" -> Tw.can(player, "townyworld.list");
			case "admin" -> true; // always clickable; non-admins get a page saying they aren't an admin
			default -> true;
		};
	}

	private static void show(Page page, Player player, Resident res, String viewId, Runnable self) {
		switch (viewId) {
			case "mytown" -> TownMenu.show(page, player, res.getTownOrNull(), self, () -> open(player));
			case "alltowns" -> TownMenu.allTowns(page, player, res, self);
			case "mynation" -> NationMenu.show(page, player, res.getNationOrNull(), self, () -> open(player));
			case "allnations" -> NationMenu.allNations(page, player, res, self);
			case "profile" -> ResidentMenu.profile(page, player, res, self);
			case "allresidents" -> ResidentMenu.allResidents(page, player, self);
			case "thisplot" -> PlotMenu.show(page, player, self);
			case "map" -> MapView.show(page, player, self);
			case "thisworld" -> WorldMenu.show(page, player, self);
			case "allworlds" -> WorldMenu.allWorlds(page, player, self);
			case "admin" -> AdminMenu.show(page, player, self);
			default -> page.open(player);
		}
	}

	private static Component tab(Player player, Component label, boolean selected, boolean enabled, Runnable onClick) {
		String text = net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(label);
		if (!enabled)
			return Component.text("  " + text + "  ", NamedTextColor.DARK_GRAY)
				.hoverEvent(HoverEvent.showText(L.t("ui.unavailable", "<gray>Not available")));
		if (selected)
			return Component.text("[ " + text + " ]", NamedTextColor.GOLD, TextDecoration.BOLD);
		return Component.text("  " + text + "  ", NamedTextColor.AQUA)
			.hoverEvent(HoverEvent.showText(L.t("hub.open", "Open <name>", "name", text)))
			.clickEvent(ClickEvent.callback(audience -> GUIForTowny.sync(player, onClick), OPTIONS));
	}
}
