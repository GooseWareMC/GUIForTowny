package io.github.goosewaremc.guifortowny.menu;

import com.palmergames.bukkit.towny.TownyUniverse;
import com.palmergames.bukkit.towny.object.Resident;
import com.palmergames.bukkit.towny.object.Town;
import com.palmergames.bukkit.towny.object.Translator;
import com.palmergames.bukkit.util.ChatTools;
import io.github.goosewaremc.guifortowny.GUIForTowny;
import io.github.goosewaremc.guifortowny.action.Act;
import io.github.goosewaremc.guifortowny.ui.Forms;
import io.github.goosewaremc.guifortowny.ui.L;
import io.github.goosewaremc.guifortowny.ui.Page;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Player;

import java.time.Duration;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

/**
 * The All Residents list, laid out like All Towns / All Nations: a page of residents as text, then buttons to page,
 * sort and filter. Towny keeps no cached resident list, so it is built from Towny's resident data each time.
 */
public final class ResList {

	private static final int PER_PAGE = 10;
	private static final List<String> VIEWS = List.of("online", "name", "lastonline", "newest", "townless", "mayors", "kings");

	private static final ClickCallback.Options OPTIONS = ClickCallback.Options.builder()
		.uses(ClickCallback.UNLIMITED_USES)
		.lifetime(Duration.ofMinutes(30))
		.build();

	private static final class State {
		String view = "online";
		int page = 1;
	}

	private static final Map<UUID, State> STATES = new ConcurrentHashMap<>();

	private ResList() {}

	public static void show(Page page, Player player, Runnable self) {
		State state = STATES.computeIfAbsent(player.getUniqueId(), id -> new State());
		boolean permitted = Tw.can(player, "resident.list");
		List<Resident> rows = permitted ? rows(player, state.view) : List.of();
		int totalPages = Math.max(1, (rows.size() + PER_PAGE - 1) / PER_PAGE);
		state.page = Math.max(1, Math.min(state.page, totalPages));
		int pageNumber = state.page;

		// The text.
		page.line(Tw.text(ChatTools.formatTitle(Translator.locale(player).of("res_list"))));
		if (!permitted)
			page.line(L.t("list.noperm", "<red>You don't have permission to list these."));
		else if (rows.isEmpty())
			page.line(L.t("list.empty", "<gray>(none)"));
		int from = (pageNumber - 1) * PER_PAGE;
		for (Resident res : rows.subList(Math.min(from, rows.size()), Math.min(from + PER_PAGE, rows.size())))
			page.line(row(player, res, self));
		page.line(L.t("list.page", "<gray>Page <white><page></white> of <white><pages></white>", "page", pageNumber, "pages", totalPages));

		// The buttons.
		page.button(L.t("list.prev", "< Previous Page"), pageNumber > 1, (p, v) -> goTo(p, pageNumber - 1, self));
		page.button(L.t("list.next", "Next Page >"), pageNumber < totalPages, (p, v) -> goTo(p, pageNumber + 1, self));
		page.button(L.t("list.first", "<< First Page"), pageNumber > 1, (p, v) -> goTo(p, 1, self));
		page.button(L.t("list.last", "Last Page >>"), pageNumber < totalPages, (p, v) -> goTo(p, totalPages, self));
		for (String view : VIEWS) {
			Component label = L.t("allres.view." + view, switch (view) {
				case "online" -> "Filter By Online";
				case "name" -> "Sort A-Z";
				case "lastonline" -> "Sort By Last Online";
				case "newest" -> "Sort By Newest";
				case "townless" -> "Filter By Townless";
				case "mayors" -> "Filter By Mayors";
				case "kings" -> "Filter By Kings";
				default -> view;
			});
			if (view.equals(state.view))
				label = Component.text("▶ ", NamedTextColor.GOLD).append(label);
			page.button(label, permitted, (p, v) -> {
				State st = STATES.computeIfAbsent(p.getUniqueId(), id -> new State());
				st.view = view;
				st.page = 1;
				self.run();
			});
		}
		page.button(L.t("allres.find", "Find by name"), (p, v) -> find(p, self));
		// Towny's own ranking (/towny top land resident); its reply is shown at the bottom of this screen.
		page.button(L.t("allres.topland", "Top Land Owners"), Tw.can(player, "towny.top.land"),
			(p, v) -> Act.of("towny top land resident").back(self).run(p));
		page.open(player);
	}

	private static List<Resident> rows(Player viewer, String view) {
		Predicate<Resident> filter = switch (view) {
			case "online" -> res -> visibleOnline(viewer, res);
			case "townless" -> res -> !res.hasTown();
			case "mayors" -> Resident::isMayor;
			case "kings" -> Resident::isKing;
			default -> res -> true;
		};
		Comparator<Resident> byName = Comparator.comparing(Resident::getName, String.CASE_INSENSITIVE_ORDER);
		Comparator<Resident> order = switch (view) {
			case "lastonline" -> Comparator.comparingLong(Resident::getLastOnline).reversed().thenComparing(byName);
			case "newest" -> Comparator.comparingLong(Resident::getRegistered).reversed().thenComparing(byName);
			default -> byName;
		};
		return TownyUniverse.getInstance().getResidents().stream().filter(filter).sorted(order).toList();
	}

	/** Online and not hidden from the viewer (vanished staff stay hidden, as in /res list). */
	private static boolean visibleOnline(Player viewer, Resident res) {
		Player player = res.getPlayer();
		return player != null && player.isOnline() && viewer.canSee(player);
	}

	/** Name in Towny's rank colour (king gold, mayor aqua, others white), their town, and when they were last on. */
	private static Component row(Player viewer, Resident res, Runnable self) {
		NamedTextColor colour = res.isKing() ? NamedTextColor.GOLD : res.isMayor() ? NamedTextColor.AQUA : NamedTextColor.WHITE;
		Town town = res.getTownOrNull();
		Component line = Component.text(res.getName(), colour)
			.append(Component.text(" - ", NamedTextColor.DARK_GRAY))
			.append(town == null ? L.t("allres.notown", "<gray>no town") : Component.text(town.getName(), NamedTextColor.DARK_AQUA))
			.append(Component.text(" - ", NamedTextColor.DARK_GRAY))
			.append(visibleOnline(viewer, res)
				? L.t("allres.online.now", "<green>online")
				: L.t("allres.lastonline", "<gray>last on <date>", "date", Tw.date(res.getLastOnline())));
		return line.hoverEvent(HoverEvent.showText(L.t("allres.hover", "Click to open <name>", "name", res.getName())))
			.clickEvent(ClickEvent.callback(audience -> GUIForTowny.sync(viewer, () -> ResidentMenu.open(viewer, res, self)), OPTIONS));
	}

	private static void goTo(Player player, int pageNumber, Runnable self) {
		STATES.computeIfAbsent(player.getUniqueId(), id -> new State()).page = pageNumber;
		self.run();
	}

	private static void find(Player player, Runnable back) {
		Forms.name(player, L.t("allres.find", "Find by name"), null, L.t("allres.find.label", "Player name"), back, (pl, name) -> {
			Resident target = Tw.resident(name);
			if (target != null)
				ResidentMenu.open(pl, target, back);
			else
				new Page(L.t("allres.find", "Find by name"))
					.line(L.t("allres.notfound", "<red>Towny doesn't know a player called <name>.", "name", name))
					.back(back).open(pl);
		});
	}
}
