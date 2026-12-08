package io.github.goosewaremc.guifortowny.menu;

import io.github.goosewaremc.guifortowny.action.Act;
import io.github.goosewaremc.guifortowny.ui.L;
import io.github.goosewaremc.guifortowny.ui.Page;
import io.github.goosewaremc.guifortowny.ui.Pickers;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * A screen for a list Towny lets you add to and remove from (friends, outlaws, trusted players, allies...).
 * Shows the current entries, with Add and Remove buttons that run the matching Towny commands.
 */
public final class ManagedList {

	private ManagedList() {}

	public record Spec(
		Component title,
		@Nullable Component description,
		Supplier<Collection<String>> current,
		@Nullable Supplier<List<Pickers.Option>> addOptions,
		boolean allowTyping,
		@Nullable Function<String, String> addCommand,
		@Nullable Function<String, String> removeCommand,
		Predicate<String> isPresent,
		@Nullable Runnable clearAll
	) {}

	/**
	 * A button for one town or nation rank, showing how many hold it. It opens the rank's members, with Add and
	 * Remove when the player may give out that rank. {@code root} is "town" or "nation".
	 */
	public static void rankButton(Page page, Player player, String root, String rank,
								  Supplier<Collection<com.palmergames.bukkit.towny.object.Resident>> pool,
								  java.util.function.BiPredicate<com.palmergames.bukkit.towny.object.Resident, String> hasRank, Runnable back) {
		Supplier<List<com.palmergames.bukkit.towny.object.Resident>> holders = () -> pool.get().stream().filter(r -> hasRank.test(r, rank)).toList();
		boolean canGive = Tw.can(player, root + ".rank." + rank);
		page.button(L.t("ranks.button", "★ <rank> (<n>)", "rank", rank, "n", holders.get().size()), canGive || Tw.can(player, root + ".ranklist"), (p, v) -> open(p, new Spec(
			L.t("ranks.title", "<gold>Rank: <rank>", "rank", rank),
			canGive ? null : L.t("ranks.viewonly", "<gray>You can't give out this rank."),
			() -> holders.get().stream().map(com.palmergames.bukkit.towny.object.Resident::getName).toList(),
			() -> Tw.residentOptions(pool.get().stream().filter(r -> !hasRank.test(r, rank)).toList()), false,
			canGive ? n -> root + " rank add " + n + " " + rank : null,
			canGive ? n -> root + " rank remove " + n + " " + rank : null,
			n -> {
				com.palmergames.bukkit.towny.object.Resident r = Tw.resident(n);
				return r != null && hasRank.test(r, rank);
			}, null), back));
	}

	public static void open(Player player, Spec spec, Runnable back) {
		Runnable self = () -> open(player, spec, back);
		List<String> entries = new ArrayList<>(spec.current().get());
		entries.sort(String.CASE_INSENSITIVE_ORDER);

		Page page = new Page(spec.title()).back(back);
		if (spec.description() != null)
			page.line(spec.description());
		page.line(entries.isEmpty()
			? L.t("list.nobody", "<gray>(nobody yet)")
			: L.t("list.entries", "<white><entries>", "entries", String.join(", ", entries)));

		page.button(L.t("list.add", "<green>+ Add"), spec.addCommand() != null, (p, v) -> {
				List<Pickers.Option> options = spec.addOptions() == null ? List.of() : spec.addOptions().get();
				Pickers.pick(p, spec.title(), L.t("list.add.pick", "Choose who to add."), options, 0,
					spec.allowTyping() ? L.t("list.add.type", "Name") : null, self,
					(pl, name) -> Act.of(spec.addCommand().apply(name))
						.check(() -> spec.isPresent().test(name))
						.ok(L.t("list.added", "Added <name>.", "name", name))
						.back(self)
						.run(pl));
			});
		page.button(L.t("list.remove", "<red>− Remove"), spec.removeCommand() != null && !entries.isEmpty(), (p, v) ->
				Pickers.pick(p, spec.title(), L.t("list.remove.pick", "Choose who to remove."), Tw.stringOptions(entries), 0, null, self,
					(pl, name) -> Act.of(spec.removeCommand().apply(name))
						.check(() -> !spec.isPresent().test(name))
						.ok(L.t("list.removed", "Removed <name>.", "name", name))
						.back(self)
						.run(pl)));
		if (spec.clearAll() != null)
			page.button(L.t("list.clear", "<red>Remove everyone"), !entries.isEmpty(), (p, v) -> spec.clearAll().run());
		page.open(player);
	}
}
