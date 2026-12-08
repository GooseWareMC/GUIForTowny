package com.goosewaremc.guifortowny.gui.menu;

import com.goosewaremc.guifortowny.gui.actions.Action;
import com.goosewaremc.guifortowny.gui.components.PickerOptions;
import com.goosewaremc.guifortowny.gui.components.ScreenFactory;
import com.goosewaremc.guifortowny.utils.LanguageUtil;
import com.goosewaremc.guifortowny.gui.components.Screen;
import com.goosewaremc.guifortowny.utils.ResidentUtil;
import com.goosewaremc.guifortowny.utils.PermissionUtil;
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
		@Nullable Supplier<List<PickerOptions.Option>> addOptions,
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
	public static void rankButton(Screen page, Player player, String root, String rank,
								  Supplier<Collection<com.palmergames.bukkit.towny.object.Resident>> pool,
								  java.util.function.BiPredicate<com.palmergames.bukkit.towny.object.Resident, String> hasRank, Runnable back) {
		Supplier<List<com.palmergames.bukkit.towny.object.Resident>> holders = () -> pool.get().stream().filter(r -> hasRank.test(r, rank)).toList();
		boolean canGive = PermissionUtil.can(player, root + ".rank." + rank);
		page.button(LanguageUtil.t("ranks.button", "★ <rank> (<n>)", "rank", rank, "n", holders.get().size()), canGive || PermissionUtil.can(player, root + ".ranklist"), (p, v) -> open(p, new Spec(
			LanguageUtil.t("ranks.title", "<gold>Rank: <rank>", "rank", rank),
			canGive ? null : LanguageUtil.t("ranks.viewonly", "<gray>You can't give out this rank."),
			() -> holders.get().stream().map(com.palmergames.bukkit.towny.object.Resident::getName).toList(),
			() -> PickerOptions.residentOptions(pool.get().stream().filter(r -> !hasRank.test(r, rank)).toList()), false,
			canGive ? n -> root + " rank add " + n + " " + rank : null,
			canGive ? n -> root + " rank remove " + n + " " + rank : null,
			n -> {
				com.palmergames.bukkit.towny.object.Resident r = ResidentUtil.resident(n);
				return r != null && hasRank.test(r, rank);
			}, null), back));
	}

	public static void open(Player player, Spec spec, Runnable back) {
		Runnable self = () -> open(player, spec, back);
		List<String> entries = new ArrayList<>(spec.current().get());
		entries.sort(String.CASE_INSENSITIVE_ORDER);

		Screen page = new Screen(spec.title()).back(back);
		if (spec.description() != null)
			page.line(spec.description());
		page.line(entries.isEmpty()
			? LanguageUtil.t("list.nobody", "<gray>(nobody yet)")
			: LanguageUtil.t("list.entries", "<white><entries>", "entries", String.join(", ", entries)));

		page.button(LanguageUtil.t("list.add", "<green>+ Add"), spec.addCommand() != null, (p, v) -> {
				List<PickerOptions.Option> options = spec.addOptions() == null ? List.of() : spec.addOptions().get();
				ScreenFactory.pick(spec.title(), LanguageUtil.t("list.add.pick", "Choose who to add."), options, 0,
					spec.allowTyping() ? LanguageUtil.t("list.add.type", "Name") : null, self,
					(pl, name) -> Action.of(spec.addCommand().apply(name))
						.check(() -> spec.isPresent().test(name))
						.ok(LanguageUtil.t("list.added", "Added <name>.", "name", name))
						.back(self)
						.run(pl)).open(p);
			});
		page.button(LanguageUtil.t("list.remove", "<red>− Remove"), spec.removeCommand() != null && !entries.isEmpty(), (p, v) ->
				ScreenFactory.pick(spec.title(), LanguageUtil.t("list.remove.pick", "Choose who to remove."), PickerOptions.stringOptions(entries), 0, null, self,
					(pl, name) -> Action.of(spec.removeCommand().apply(name))
						.check(() -> !spec.isPresent().test(name))
						.ok(LanguageUtil.t("list.removed", "Removed <name>.", "name", name))
						.back(self)
						.run(pl)).open(p));
		if (spec.clearAll() != null)
			page.button(LanguageUtil.t("list.clear", "<red>Remove everyone"), !entries.isEmpty(), (p, v) -> spec.clearAll().run());
		page.open(player);
	}
}
