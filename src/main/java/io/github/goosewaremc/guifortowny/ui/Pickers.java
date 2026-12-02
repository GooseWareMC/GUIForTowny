package io.github.goosewaremc.guifortowny.ui;

import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.BiConsumer;

/**
 * A paged list of buttons to choose from (players, towns, ranks...). Dialog dropdowns cycle through
 * options one click at a time, which is unusable for long lists, so choices are buttons instead.
 */
public final class Pickers {

	public static final int PER_PAGE = 24;

	public record Option(String id, Component label, @Nullable Component tooltip) {
		public static Option of(String id) {
			return new Option(id, Component.text(id), null);
		}
	}

	private Pickers() {}

	/**
	 * @param typeLabel if not null, adds a "type a name" button so players can enter something not listed
	 */
	public static void pick(Player player, Component title, @Nullable Component description, List<Option> options,
							int pageIndex, @Nullable Component typeLabel, Runnable back, BiConsumer<Player, String> onPick) {
		int pages = Math.max(1, (options.size() + PER_PAGE - 1) / PER_PAGE);
		int pageNo = Math.max(0, Math.min(pageIndex, pages - 1));
		Page page = new Page(title).columns(3).back(back);
		if (description != null)
			page.line(description);
		if (options.isEmpty())
			page.line(L.t("picker.empty", "<gray>Nothing to choose from here."));
		else if (pages > 1)
			page.line(L.t("picker.page", "<gray>Page <page> of <pages>", "page", pageNo + 1, "pages", pages));

		int from = pageNo * PER_PAGE;
		for (Option option : options.subList(from, Math.min(options.size(), from + PER_PAGE)))
			page.button(option.label(), option.tooltip(), (p, v) -> onPick.accept(p, option.id()));

		if (pageNo > 0)
			page.button(L.t("ui.prev", "◀ Previous"), (p, v) -> pick(p, title, description, options, pageNo - 1, typeLabel, back, onPick));
		if (pageNo < pages - 1)
			page.button(L.t("ui.next", "Next ▶"), (p, v) -> pick(p, title, description, options, pageNo + 1, typeLabel, back, onPick));
		if (typeLabel != null)
			page.button(L.t("picker.type", "<yellow>✎ Type a name"), (p, v) -> Forms.name(p, title, description, typeLabel,
				() -> pick(p, title, description, options, pageNo, typeLabel, back, onPick), onPick));
		page.open(player);
	}
}
