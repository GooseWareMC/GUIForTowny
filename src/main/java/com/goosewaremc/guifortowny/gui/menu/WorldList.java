package com.goosewaremc.guifortowny.gui.menu;

import com.goosewaremc.guifortowny.events.AllWorldsScreenEvent;
import com.palmergames.bukkit.towny.TownyUniverse;
import com.palmergames.bukkit.towny.object.Translator;
import com.palmergames.bukkit.towny.object.TownyWorld;
import com.palmergames.bukkit.util.ChatTools;
import com.goosewaremc.guifortowny.GUIForTowny;
import com.goosewaremc.guifortowny.utils.LanguageUtil;
import com.goosewaremc.guifortowny.gui.components.Screen;
import com.goosewaremc.guifortowny.utils.PermissionUtil;
import com.goosewaremc.guifortowny.utils.TextUtil;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.World;
import org.bukkit.entity.Player;

import java.time.Duration;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

/**
 * The All Worlds list, laid out like All Residents: a page of worlds as text (styled like /townyworld list), then
 * buttons to page, sort and filter. Towny keeps no cached world list, so it is built from Towny's world data.
 */
public final class WorldList {

	private static final int PER_PAGE = 10;
	private static final List<String> VIEWS = List.of("players", "name", "towns", "online", "active", "claimable", "pvp");
	/** The views that use player counts, which only players allowed /townyworld list may see. */
	private static final List<String> PLAYER_VIEWS = List.of("players", "online");

	private static final ClickCallback.Options OPTIONS = ClickCallback.Options.builder()
		.uses(ClickCallback.UNLIMITED_USES)
		.lifetime(Duration.ofMinutes(30))
		.build();

	private static final class State {
		String view = "players";
		int page = 1;
	}

	private static final Map<UUID, State> STATES = new ConcurrentHashMap<>();

	private WorldList() {}

	public static void show(Screen page, Player player, Runnable self) {
		State state = STATES.computeIfAbsent(player.getUniqueId(), id -> new State());
		// Anyone may open a world's screen (/townyworld <world> needs no permission), so every player gets the list.
		// What /townyworld list adds on top, the player counts, needs its permission, as in Towny.
		boolean permitted = PermissionUtil.can(player, "townyworld.list");
		if (!permitted && PLAYER_VIEWS.contains(state.view))
			state.view = "name";
		List<TownyWorld> rows = rows(state.view);
		int totalPages = Math.max(1, (rows.size() + PER_PAGE - 1) / PER_PAGE);
		state.page = Math.max(1, Math.min(state.page, totalPages));
		int pageNumber = state.page;

		// The text.
		page.line(TextUtil.text(ChatTools.formatTitle(Translator.locale(player).of("world_plu"))));
		if (rows.isEmpty())
			page.line(LanguageUtil.t("list.empty", "<gray>(none)"));
		int from = (pageNumber - 1) * PER_PAGE;
		for (TownyWorld world : rows.subList(Math.min(from, rows.size()), Math.min(from + PER_PAGE, rows.size())))
			page.line(row(player, world, permitted, self));
		page.line(LanguageUtil.t("list.page", "<gray>Page <white><page></white> of <white><pages></white>", "page", pageNumber, "pages", totalPages));

		// The buttons.
		page.button(LanguageUtil.t("list.prev", "< Previous Page"), pageNumber > 1, (p, v) -> goTo(p, pageNumber - 1, self));
		page.button(LanguageUtil.t("list.next", "Next Page >"), pageNumber < totalPages, (p, v) -> goTo(p, pageNumber + 1, self));
		page.button(LanguageUtil.t("list.first", "<< First Page"), pageNumber > 1, (p, v) -> goTo(p, 1, self));
		page.button(LanguageUtil.t("list.last", "Last Page >>"), pageNumber < totalPages, (p, v) -> goTo(p, totalPages, self));
		for (String view : VIEWS) {
			Component label = LanguageUtil.t("allworlds.view." + view, switch (view) {
				case "players" -> "Sort By Players";
				case "name" -> "Sort A-Z";
				case "towns" -> "Sort By Towns";
				case "online" -> "Filter By Players Online";
				case "active" -> "Filter By Towny Active";
				case "claimable" -> "Filter By Claimable";
				case "pvp" -> "Filter By PvP";
				default -> view;
			});
			if (view.equals(state.view))
				label = Component.text("▶ ", NamedTextColor.GOLD).append(label);
			page.button(label, permitted || !PLAYER_VIEWS.contains(view), (p, v) -> {
				State st = STATES.computeIfAbsent(p.getUniqueId(), id -> new State());
				st.view = view;
				st.page = 1;
				self.run();
			});
		}
		page.pluginButtons(new AllWorldsScreenEvent(player));
		page.open(player);
	}

	private static List<TownyWorld> rows(String view) {
		Predicate<TownyWorld> filter = switch (view) {
			case "online" -> w -> players(w) > 0;
			case "active" -> TownyWorld::isUsingTowny;
			case "claimable" -> w -> w.isUsingTowny() && w.isClaimable();
			case "pvp" -> TownyWorld::isPVP;
			default -> w -> true;
		};
		Comparator<TownyWorld> byName = Comparator.comparing(TownyWorld::getName, String.CASE_INSENSITIVE_ORDER);
		Comparator<TownyWorld> order = switch (view) {
			case "name" -> byName;
			case "towns" -> Comparator.comparingInt((TownyWorld w) -> w.getTownsInWorld().size()).reversed().thenComparing(byName);
			default -> Comparator.comparingInt(WorldList::players).reversed().thenComparing(byName);
		};
		return TownyUniverse.getInstance().getTownyWorlds().stream().filter(filter).sorted(order).toList();
	}

	/** Players in the world, counted as /townyworld list counts them. */
	private static int players(TownyWorld world) {
		World bukkit = world.getBukkitWorld();
		return bukkit == null ? 0 : bukkit.getPlayers().size();
	}

	/** As /townyworld list: the name in aqua and (with its permission) the player count in brackets; then its towns and whether it's claimable. */
	private static Component row(Player viewer, TownyWorld world, boolean counts, Runnable self) {
		Component line = Component.text(world.getName(), NamedTextColor.AQUA);
		if (counts)
			line = line.append(Component.text(" [" + players(world) + "]", NamedTextColor.DARK_AQUA));
		line = line.append(Component.text(" - ", NamedTextColor.DARK_GRAY))
			.append(LanguageUtil.t("allworlds.towns", "<white><n></white> <gray>town(s)", "n", world.getTownsInWorld().size()))
			.append(Component.text(" - ", NamedTextColor.DARK_GRAY))
			.append(!world.isUsingTowny() ? LanguageUtil.t("allworlds.off", "<red>Towny off")
				: world.isClaimable() ? LanguageUtil.t("allworlds.claimable", "<green>claimable") : LanguageUtil.t("allworlds.notclaimable", "<gray>not claimable"));
		return line.hoverEvent(HoverEvent.showText(LanguageUtil.t("allworlds.hover", "Click to open <name>", "name", world.getName())))
			.clickEvent(ClickEvent.callback(audience -> GUIForTowny.sync(viewer, () -> WorldMenu.open(viewer, world, self)), OPTIONS));
	}

	private static void goTo(Player player, int pageNumber, Runnable self) {
		STATES.computeIfAbsent(player.getUniqueId(), id -> new State()).page = pageNumber;
		self.run();
	}
}
