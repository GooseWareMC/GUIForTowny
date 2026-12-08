package com.goosewaremc.guifortowny.gui.components;

import com.goosewaremc.guifortowny.GUIForTowny;
import com.goosewaremc.guifortowny.utils.LanguageUtil;
import com.goosewaremc.guifortowny.gui.screentracker.ScreenTracker;
import com.goosewaremc.guifortowny.utils.TextInputUtil;

import com.goosewaremc.guifortowny.gui.actions.Action;
import com.goosewaremc.guifortowny.utils.TextUtil;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.input.TextDialogInput;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Function;

/**
 * Makes ready-made screens: text and number prompts, yes/no questions, lists to choose from and toggle forms. They're
 * only handed back, not shown: call {@link Screen#open} on them.
 */
@SuppressWarnings("UnstableApiUsage")
@CheckReturnValue
public final class ScreenFactory {

	/** How many choices {@link #pick} shows at a time. */
	private static final int PER_PAGE = 24;

	private ScreenFactory() {}

	/** Asks for one line (or several, if multiline) of text. */
	public static Screen text(Component title, @Nullable Component description, Component label,
							String initial, int maxLength, boolean multiline, Runnable back, BiConsumer<Player, String> submit) {
		return text(title, description, label, initial, maxLength, multiline, LanguageUtil.t("ui.submit", "<green>Confirm"), back, submit);
	}

	/** As above, with the submit button's label given. */
	public static Screen text(Component title, @Nullable Component description, Component label,
							String initial, int maxLength, boolean multiline, Component submitLabel, Runnable back, BiConsumer<Player, String> submit) {
		TextDialogInput.Builder input = DialogInput.text("value", label)
			.width(Screen.WIDE)
			.maxLength(maxLength)
			.initial(initial == null ? "" : initial);
		if (multiline)
			input.multiline(TextDialogInput.MultilineOptions.create(6, 100));
		Screen page = new Screen(title).input(input.build()).back(back);
		if (description != null)
			page.line(description);
		page.button(submitLabel, (p, view) -> submit.accept(p, view.getText("value")));
		return page;
	}

	/** Asks for a single name (player, town, nation...). Re-asks if the entry isn't a valid name. */
	public static Screen name(Component title, @Nullable Component description, Component label,
							Runnable back, BiConsumer<Player, String> submit) {
		return text(title, description, label, "", 64, false, back, (p, raw) -> {
			String name = TextInputUtil.name(raw);
			if (name == null)
				ScreenTracker.error(p, LanguageUtil.t("error.name", "That isn't a valid name. Use letters, numbers, - and _ only."),
					() -> name(title, description, label, back, submit).open(p));
			else
				submit.accept(p, name);
		});
	}

	/** Asks for a non-negative number. Re-asks if the entry isn't a number. */
	public static Screen amount(Component title, @Nullable Component description, Component label,
							  @Nullable Double current, boolean whole, Runnable back, BiConsumer<Player, Double> submit) {
		String initial = current == null ? "" : TextInputUtil.num(current);
		return text(title, description, label, initial, 20, false, back, (p, raw) -> {
			Double value = whole ? toDouble(TextInputUtil.whole(raw)) : TextInputUtil.amount(raw);
			if (value == null)
				ScreenTracker.error(p, whole
						? LanguageUtil.t("error.whole", "Please enter a whole number, like 5.")
						: LanguageUtil.t("error.number", "Please enter a number, like 10 or 2.5."),
					() -> amount(title, description, label, current, whole, back, submit).open(p));
			else
				submit.accept(p, value);
		});
	}

	private static @Nullable Double toDouble(@Nullable Integer value) {
		return value == null ? null : value.doubleValue();
	}

	/**
	 * Confirm / Cancel, before anything is sent to Towny. Confirm runs {@code yes}; if Towny then asks for
	 * confirmation of what it sent, the GUI accepts it for the player. Cancel just goes back.
	 */
	public static Screen confirm(Component title, Component question, Runnable back, Runnable yes) {
		return confirm(title, List.of(question), back, yes);
	}

	public static Screen confirm(Component title, List<Component> lines, Runnable back, Runnable yes) {
		return new Screen(title)
			.lines(lines)
			.button(LanguageUtil.t("confirm.yes", "<green>Confirm"), (p, v) -> GUIForTowny.get().runner().confirmed(p, yes))
			.button(LanguageUtil.t("confirm.no", "<red>Cancel"), (p, v) -> back.run());
	}

	/** One on/off setting: its label, how to read it from Towny, and the command that sets it. */
	public record Toggle(Component label, BooleanSupplier state, Function<Boolean, String> command) {}

	/**
	 * Checkboxes for a group of settings. On submit, only the settings the player changed are sent to
	 * Towny, and the result check confirms each changed setting ended up the way the player chose.
	 */
	public static Screen toggles(Component title, @Nullable Component description, List<Toggle> toggles,
							   Runnable back, @Nullable Component success) {
		Screen page = new Screen(title).back(back);
		if (description != null)
			page.line(description);
		boolean[] initial = new boolean[toggles.size()];
		for (int i = 0; i < toggles.size(); i++) {
			initial[i] = toggles.get(i).state().getAsBoolean();
			page.input(DialogInput.bool("t" + i, toggles.get(i).label()).initial(initial[i]).build());
		}
		page.button(LanguageUtil.t("ui.save", "<green>Save changes"), (p, view) -> {
			List<String> commands = new ArrayList<>();
			List<BooleanSupplier> checks = new ArrayList<>();
			for (int i = 0; i < toggles.size(); i++) {
				Boolean chosen = view.getBoolean("t" + i);
				if (chosen == null || chosen == initial[i])
					continue;
				Toggle toggle = toggles.get(i);
				commands.add(toggle.command().apply(chosen));
				boolean want = chosen;
				checks.add(() -> toggle.state().getAsBoolean() == want);
			}
			if (commands.isEmpty()) {
				back.run();
				return;
			}
			Action.of(commands.toArray(String[]::new))
				.check(() -> checks.stream().allMatch(BooleanSupplier::getAsBoolean))
				.ok(success != null ? success : LanguageUtil.t("result.saved", "Settings saved."))
				.back(back)
				.run(p);
		});
		return page;
	}

	/**
	 * A paged list of buttons to choose from (players, towns, ranks...). Dialog dropdowns cycle through
	 * options one click at a time, which is unusable for long lists, so choices are buttons instead.
	 *
	 * @param typeLabel if not null, adds a "type a name" button so players can enter something not listed
	 */
	public static Screen pick(Component title, @Nullable Component description, List<PickerOptions.Option> options,
							int pageIndex, @Nullable Component typeLabel, Runnable back, BiConsumer<Player, String> onPick) {
		int pages = Math.max(1, (options.size() + PER_PAGE - 1) / PER_PAGE);
		int pageNo = Math.max(0, Math.min(pageIndex, pages - 1));
		Screen page = new Screen(title).columns(3).back(back);
		if (description != null)
			page.line(description);
		if (options.isEmpty())
			page.line(LanguageUtil.t("picker.empty", "<gray>Nothing to choose from here."));
		else if (pages > 1)
			page.line(LanguageUtil.t("picker.page", "<gray>Page <page> of <pages>", "page", pageNo + 1, "pages", pages));

		int from = pageNo * PER_PAGE;
		for (PickerOptions.Option option : options.subList(from, Math.min(options.size(), from + PER_PAGE)))
			page.button(option.label(), option.tooltip(), (p, v) -> onPick.accept(p, option.id()));

		if (pageNo > 0)
			page.button(LanguageUtil.t("ui.prev", "◀ Previous"), (p, v) -> pick(title, description, options, pageNo - 1, typeLabel, back, onPick).open(p));
		if (pageNo < pages - 1)
			page.button(LanguageUtil.t("ui.next", "Next ▶"), (p, v) -> pick(title, description, options, pageNo + 1, typeLabel, back, onPick).open(p));
		if (typeLabel != null)
			page.button(LanguageUtil.t("picker.type", "<yellow>✎ Type a name"), (p, v) -> name(title, description, typeLabel,
				() -> pick(title, description, options, pageNo, typeLabel, back, onPick).open(p), onPick).open(p));
		return page;
	}

	/** Says the player isn't allowed to see what they clicked. */
	public static Screen noPermission(Runnable back) {
		return new Screen(LanguageUtil.t("ui.noperm.title", "<gold>No permission")).line(TextUtil.noPermission()).back(back);
	}
}
