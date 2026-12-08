package com.goosewaremc.guifortowny.gui.menu;

import com.palmergames.bukkit.towny.TownyAPI;
import com.palmergames.bukkit.towny.TownySettings;
import com.palmergames.bukkit.towny.object.Translator;
import com.palmergames.bukkit.towny.object.comparators.ComparatorCaches;
import com.palmergames.bukkit.towny.object.comparators.ComparatorType;
import com.palmergames.bukkit.util.ChatTools;
import com.palmergames.util.Pair;
import com.goosewaremc.guifortowny.gui.actions.Action;
import com.goosewaremc.guifortowny.utils.LanguageUtil;
import com.goosewaremc.guifortowny.gui.components.Screen;
import com.goosewaremc.guifortowny.utils.EconomyUtil;
import com.goosewaremc.guifortowny.utils.PermissionUtil;
import com.goosewaremc.guifortowny.gui.screentracker.ScreenTracker;
import com.goosewaremc.guifortowny.utils.TextUtil;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * The All Towns / All Nations list: the same rows /t list and /n list print, read from Towny's list cache
 * (so other plugins' changes to the order and numbers show here too), 10 to a page, with buttons to page and re-sort.
 */
public final class GovList {

	private static final int PER_PAGE = 10;

	public enum Kind {
		TOWNS("town", "town_plu", "town_name",
			List.of("residents", "townblocks", "balance", "online", "founded", "name", "open", "public", "forsale", "ruined", "bankrupt"),
			ComparatorCaches::getTownListCache, id -> TownyAPI.getInstance().getTown(id) != null),
		NATIONS("nation", "nation_plu", "nation_name",
			List.of("residents", "towns", "townblocks", "balance", "online", "founded", "name", "open", "public"),
			ComparatorCaches::getNationListCache, id -> TownyAPI.getInstance().getNation(id) != null);

		private final String command, pluralKey, nameKey;
		private final List<String> sorts;
		private final Function<ComparatorType, List<Pair<UUID, Component>>> cache;
		private final Predicate<UUID> exists;

		Kind(String command, String pluralKey, String nameKey, List<String> sorts,
			 Function<ComparatorType, List<Pair<UUID, Component>>> cache, Predicate<UUID> exists) {
			this.command = command;
			this.pluralKey = pluralKey;
			this.nameKey = nameKey;
			this.sorts = sorts;
			this.cache = cache;
			this.exists = exists;
		}

		/** Towny's "random town list" setting: /t list then ignores sorting and shuffles. Nations have no such setting. */
		private boolean random() {
			return this == TOWNS && TownySettings.isTownListRandom();
		}
	}

	/** What a player is looking at in one of the lists. The shuffled copy is only used in random mode. */
	private static final class State {
		@Nullable String sort;
		int page = 1;
		@Nullable List<Pair<UUID, Component>> shuffledFrom;
		@Nullable List<Pair<UUID, Component>> shuffled;
	}

	private static final Map<Kind, Map<UUID, State>> STATES = Map.of(Kind.TOWNS, new ConcurrentHashMap<>(), Kind.NATIONS, new ConcurrentHashMap<>());

	private GovList() {}

	/**
	 * Adds the list to the page and opens it. The list is fetched off the main thread (Towny does the same,
	 * because building it asks the economy plugin and fires events). {@code extraButtons} go after the list's own buttons.
	 */
	public static void show(Screen page, Player player, Kind kind, Runnable self, Consumer<Screen> extraButtons) {
		State state = STATES.get(kind).computeIfAbsent(player.getUniqueId(), id -> new State());
		boolean random = kind.random();
		if (!random && (state.sort == null || !allowed(player, kind, state.sort)))
			state.sort = kind.sorts.stream().filter(s -> allowed(player, kind, s)).findFirst().orElse(null);
		boolean permitted = random ? allowed(player, kind, "residents") : state.sort != null;
		String sort = random ? "residents" : state.sort;

		ScreenTracker.load(player, () -> permitted ? rows(kind, state, sort, random) : List.<Pair<UUID, Component>>of(),
			rows -> render(page, player, kind, state, sort, random, permitted, rows, self, extraButtons));
	}

	private static List<Pair<UUID, Component>> rows(Kind kind, State state, String sort, boolean random) {
		List<Pair<UUID, Component>> cached = kind.cache.apply(ComparatorType.valueOf(sort.toUpperCase(Locale.ROOT)));
		if (random) {
			// Shuffle once and keep that order while paging; reshuffle when Towny rebuilds its cache.
			if (state.shuffled == null || state.shuffledFrom != cached) {
				List<Pair<UUID, Component>> copy = new ArrayList<>(cached);
				Collections.shuffle(copy);
				state.shuffled = copy;
				state.shuffledFrom = cached;
			}
			cached = state.shuffled;
		}
		// The cache can be up to 10 minutes old: leave out anything deleted since. Never change the cached list itself.
		return cached.stream().filter(row -> kind.exists.test(row.key())).toList();
	}

	private static void render(Screen page, Player player, Kind kind, State state, @Nullable String sort, boolean random, boolean permitted,
							   List<Pair<UUID, Component>> rows, Runnable self, Consumer<Screen> extraButtons) {
		Translator translator = Translator.locale(player);
		int totalPages = Math.max(1, (rows.size() + PER_PAGE - 1) / PER_PAGE);
		state.page = Math.max(1, Math.min(state.page, totalPages));
		int pageNumber = state.page;

		// The text, laid out as /t list and /n list print it.
		page.line(TextUtil.text(ChatTools.formatTitle(translator.of(kind.pluralKey))));
		Component header = TextUtil.text(translator.of(kind.nameKey)).colorIfAbsent(NamedTextColor.DARK_AQUA);
		if (!random && sort != null)
			header = header.append(Component.text(" - ", NamedTextColor.DARK_GRAY))
				.append(TextUtil.text(translator.of(ComparatorType.valueOf(sort.toUpperCase(Locale.ROOT)).getName())).colorIfAbsent(NamedTextColor.DARK_AQUA));
		page.line(header);
		if (!permitted)
			page.line(LanguageUtil.t("list.noperm", "<red>You don't have permission to list these."));
		else if (rows.isEmpty())
			page.line(LanguageUtil.t("list.empty", "<gray>(none)"));
		int from = (pageNumber - 1) * PER_PAGE;
		for (Pair<UUID, Component> row : rows.subList(Math.min(from, rows.size()), Math.min(from + PER_PAGE, rows.size())))
			page.line(StatusLinks.redirect(row.value(), player, self)); // town/nation names and [Join] open GUI screens
		page.line(LanguageUtil.t("list.page", "<gray>Page <white><page></white> of <white><pages></white>", "page", pageNumber, "pages", totalPages));

		// The buttons.
		page.button(LanguageUtil.t("list.prev", "< Previous Page"), pageNumber > 1, (p, v) -> goTo(kind, p, pageNumber - 1, self));
		page.button(LanguageUtil.t("list.next", "Next Page >"), pageNumber < totalPages, (p, v) -> goTo(kind, p, pageNumber + 1, self));
		page.button(LanguageUtil.t("list.first", "<< First Page"), pageNumber > 1, (p, v) -> goTo(kind, p, 1, self));
		page.button(LanguageUtil.t("list.last", "Last Page >>"), pageNumber < totalPages, (p, v) -> goTo(kind, p, totalPages, self));
		if (!random)
			for (String s : kind.sorts) {
				if (!available(s))
					continue; // e.g. no balances to sort by without an economy
				Component label = LanguageUtil.t("list.sort." + s, switch (s) {
					case "residents" -> "Sort By Residents";
					case "towns" -> "Sort By Towns";
					case "townblocks" -> "Sort By Land";
					case "balance" -> "Sort By Balance";
					case "online" -> "Sort By Players Online";
					case "founded" -> "Sort By Oldest";
					case "name" -> "Sort A-Z";
					case "open" -> "Filter By Open Only";
					case "public" -> "Filter By Public Only";
					case "forsale" -> "Filter By For Sale";
					case "ruined" -> "Filter By Ruined";
					case "bankrupt" -> "Filter By Bankrupt";
					default -> s;
				});
				if (s.equals(sort))
					label = Component.text("▶ ", NamedTextColor.GOLD).append(label);
				page.button(label, allowed(player, kind, s), (p, v) -> {
					State st = STATES.get(kind).computeIfAbsent(p.getUniqueId(), id -> new State());
					st.sort = s;
					st.page = 1;
					self.run();
				});
			}
		extraButtons.accept(page);
		page.open(player);
	}

	/** "Top Towns" / "Top Nations": Towny's /towny top lists, each shown as Towny prints it at the bottom of the screen. */
	public static void topButton(Screen page, Player player, Kind kind, Runnable back) {
		Component label = kind == Kind.TOWNS ? LanguageUtil.t("list.top.towns", "♕ Top Towns") : LanguageUtil.t("list.top.nations", "♕ Top Nations");
		page.button(label, PermissionUtil.canAny(player, "towny.top.residents", "towny.top.land", "towny.top.balance"), (p, v) -> top(p, kind, label, back));
	}

	private static void top(Player player, Kind kind, Component title, Runnable back) {
		Runnable self = () -> top(player, kind, title, back);
		String which = kind == Kind.TOWNS ? "town" : "nation";
		Screen page = new Screen(title).back(back);
		page.button(LanguageUtil.t("list.top.residents", "Most Residents"), PermissionUtil.can(player, "towny.top.residents"),
			(p, v) -> Action.of("towny top residents " + which).back(self).run(p));
		if (kind == Kind.TOWNS)
			page.button(LanguageUtil.t("list.top.land", "Most Land"), PermissionUtil.can(player, "towny.top.land"),
				(p, v) -> Action.of("towny top land town").back(self).run(p));
		if (EconomyUtil.eco())
			page.button(LanguageUtil.t("list.top.balance", "Top Bank Balances"), PermissionUtil.can(player, "towny.top.balance"),
				(p, v) -> Action.of("towny top balance " + which).back(self).run(p));
		page.open(player);
	}

	private static void goTo(Kind kind, Player player, int pageNumber, Runnable self) {
		STATES.get(kind).computeIfAbsent(player.getUniqueId(), id -> new State()).page = pageNumber;
		self.run();
	}

	/** The same per-sort permission /t list by &lt;sort&gt; and /n list by &lt;sort&gt; check. */
	private static boolean allowed(Player player, Kind kind, String sort) {
		return available(sort) && PermissionUtil.can(player, kind.command + ".list." + sort);
	}

	private static boolean available(String sort) {
		return !sort.equals("balance") || EconomyUtil.eco();
	}
}
