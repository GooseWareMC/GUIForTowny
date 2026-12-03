package io.github.goosewaremc.guifortowny.ui;

import io.github.goosewaremc.guifortowny.GUIForTowny;

import io.github.goosewaremc.guifortowny.action.Act;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.input.TextDialogInput;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Function;

/** Ready-made screens: text and number prompts, yes/no questions, error notices and toggle forms. */
@SuppressWarnings("UnstableApiUsage")
public final class Forms {

	private Forms() {}

	/** Asks for one line (or several, if multiline) of text. */
	public static void text(Player player, Component title, @Nullable Component description, Component label,
							String initial, int maxLength, boolean multiline, Runnable back, BiConsumer<Player, String> submit) {
		text(player, title, description, label, initial, maxLength, multiline, L.t("ui.submit", "<green>Confirm"), back, submit);
	}

	/** As above, with the submit button's label given. */
	public static void text(Player player, Component title, @Nullable Component description, Component label,
							String initial, int maxLength, boolean multiline, Component submitLabel, Runnable back, BiConsumer<Player, String> submit) {
		TextDialogInput.Builder input = DialogInput.text("value", label)
			.width(Ui.WIDE)
			.maxLength(maxLength)
			.initial(initial == null ? "" : initial);
		if (multiline)
			input.multiline(TextDialogInput.MultilineOptions.create(6, 100));
		Page page = new Page(title).input(input.build()).back(back);
		if (description != null)
			page.line(description);
		page.button(submitLabel, (p, view) -> submit.accept(p, view.getText("value")));
		page.open(player);
	}

	/** Asks for a single name (player, town, nation...). Re-asks if the entry isn't a valid name. */
	public static void name(Player player, Component title, @Nullable Component description, Component label,
							Runnable back, BiConsumer<Player, String> submit) {
		text(player, title, description, label, "", 64, false, back, (p, raw) -> {
			String name = Args.name(raw);
			if (name == null)
				error(p, L.t("error.name", "That isn't a valid name. Use letters, numbers, - and _ only."),
					() -> name(p, title, description, label, back, submit));
			else
				submit.accept(p, name);
		});
	}

	/** Asks for a non-negative number. Re-asks if the entry isn't a number. */
	public static void amount(Player player, Component title, @Nullable Component description, Component label,
							  @Nullable Double current, boolean whole, Runnable back, BiConsumer<Player, Double> submit) {
		String initial = current == null ? "" : Args.num(current);
		text(player, title, description, label, initial, 20, false, back, (p, raw) -> {
			Double value = whole ? toDouble(Args.whole(raw)) : Args.amount(raw);
			if (value == null)
				error(p, whole
						? L.t("error.whole", "Please enter a whole number, like 5.")
						: L.t("error.number", "Please enter a number, like 10 or 2.5."),
					() -> amount(p, title, description, label, current, whole, back, submit));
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
	public static void confirm(Player player, Component title, Component question, Runnable back, Runnable yes) {
		confirm(player, title, List.of(question), back, yes);
	}

	public static void confirm(Player player, Component title, List<Component> lines, Runnable back, Runnable yes) {
		new Page(title)
			.lines(lines)
			.button(L.t("confirm.yes", "<green>Confirm"), (p, v) -> GUIForTowny.get().runner().confirmed(p, yes))
			.button(L.t("confirm.no", "<red>Cancel"), (p, v) -> back.run())
			.open(player);
	}

	/** Shows the problem at the bottom of the screen the player goes back to (usually the form, to try again). */
	public static void error(Player player, Component message, Runnable back) {
		Page.notice(player, List.of(Component.text("✘ ", NamedTextColor.RED).append(message.colorIfAbsent(NamedTextColor.RED))));
		back.run();
	}

	/** One on/off setting: its label, how to read it from Towny, and the command that sets it. */
	public record Toggle(Component label, BooleanSupplier state, Function<Boolean, String> command) {}

	/**
	 * Shows checkboxes for a group of settings. On submit, only the settings the player changed are sent to
	 * Towny, and the result check confirms each changed setting ended up the way the player chose.
	 */
	public static void toggles(Player player, Component title, @Nullable Component description, List<Toggle> toggles,
							   Runnable back, @Nullable Component success) {
		Page page = new Page(title).back(back);
		if (description != null)
			page.line(description);
		boolean[] initial = new boolean[toggles.size()];
		for (int i = 0; i < toggles.size(); i++) {
			initial[i] = toggles.get(i).state().getAsBoolean();
			page.input(DialogInput.bool("t" + i, toggles.get(i).label()).initial(initial[i]).build());
		}
		page.button(L.t("ui.save", "<green>Save changes"), (p, view) -> {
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
			Act.of(commands.toArray(String[]::new))
				.check(() -> checks.stream().allMatch(BooleanSupplier::getAsBoolean))
				.ok(success != null ? success : L.t("result.saved", "Settings saved."))
				.back(back)
				.run(p);
		});
		page.open(player);
	}
}
