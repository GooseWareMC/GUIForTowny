package com.goosewaremc.guifortowny.gui.menu;

import com.goosewaremc.guifortowny.gui.actions.Action;
import com.goosewaremc.guifortowny.gui.components.ScreenFactory;
import com.goosewaremc.guifortowny.gui.screentracker.ScreenTracker;
import com.goosewaremc.guifortowny.utils.LanguageUtil;
import com.goosewaremc.guifortowny.gui.components.Screen;
import com.goosewaremc.guifortowny.utils.PermissionUtil;
import com.goosewaremc.guifortowny.utils.TextInputUtil;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.function.DoubleSupplier;
import java.util.function.Supplier;

/** Buttons for single values (taxes, prices, names...) that open a prompt and send "&lt;command&gt; &lt;value&gt;". */
public final class Setting {

	private Setting() {}

	/** A number setting. Greyed out unless the player has the Towny node. */
	public static void number(Screen page, Player player, String node, Component label, DoubleSupplier current,
							  boolean whole, String command, Runnable back) {
		page.button(LanguageUtil.t("setting.value", "<label>: <white><value>", "label", label, "value", TextInputUtil.num(current.getAsDouble())),
			PermissionUtil.can(player, node), (p, v) -> ScreenFactory.amount(label, null, label, current.getAsDouble(), whole, back, (pl, value) ->
				Action.of(command + " " + TextInputUtil.num(value))
					.check(() -> Math.abs(current.getAsDouble() - value) < 0.005)
					.ok(LanguageUtil.t("setting.saved", "<label> set to <value>.", "label", label, "value", TextInputUtil.num(value)))
					.back(back)
					.run(pl)).open(p));
	}

	/**
	 * A free-text setting. An empty entry sends {@code clearWord} (e.g. "none" or "clear") if given.
	 * Towny may reformat text (colours, length), so success is "the value changed".
	 *
	 * @param asTyped send the text to Towny exactly as typed, instead of cleaning it first
	 */
	public static void text(Screen page, Player player, String node, Component label, Supplier<String> current,
							int maxLength, boolean asTyped, String command, @Nullable String clearWord, Runnable back) {
		page.button(label, PermissionUtil.can(player, node), (p, v) -> {
			String before = Objects.toString(current.get(), "");
			ScreenFactory.text(label, clearWord == null ? null : LanguageUtil.t("setting.clearhint", "<gray>Leave empty to clear it."),
				label, before, maxLength, back, (pl, raw) -> {
					String value = asTyped ? Objects.toString(raw, "") : TextInputUtil.text(raw);
					if (TextInputUtil.hasForbiddenCharacters(value)) {
						ScreenTracker.error(pl, LanguageUtil.t("form.bad", "Please fill in “<field>” correctly.", "field", label), back);
						return;
					}
					if (value.isEmpty() && clearWord == null) {
						back.run();
						return;
					}
					if (value.equals(before)) {
						back.run();
						return;
					}
					Action.of(command + " " + (value.isEmpty() ? clearWord : value))
						.check(() -> !Objects.toString(current.get(), "").equals(before))
						.ok(LanguageUtil.t("setting.updated", "<label> updated.", "label", label))
						.back(back)
						.run(pl);
				}).open(p);
		});
	}

	/** Opens the "Change board" text entry for a town or nation board. An empty entry clears the board. */
	public static void board(Player player, Supplier<String> current, String command, Runnable back) {
		String before = Objects.toString(current.get(), "");
		ScreenFactory.text(LanguageUtil.t("board.title", "Change board"), LanguageUtil.t("setting.clearhint", "<gray>Leave empty to clear it."),
			LanguageUtil.t("board.label", "Board"), before, 512, LanguageUtil.t("board.save", "<green>Save"), back, (pl, raw) -> {
				// Sent to Towny exactly as typed, like the command.
				String value = Objects.toString(raw, "");
				if (TextInputUtil.hasForbiddenCharacters(value)) {
					ScreenTracker.error(pl, LanguageUtil.t("form.bad", "Please fill in “<field>” correctly.", "field", LanguageUtil.t("board.label", "Board")),
						() -> board(pl, current, command, back));
					return;
				}
				if (value.equals(before)) {
					back.run();
					return;
				}
				Action.of(command + " " + (value.isEmpty() ? "none" : value))
					.check(() -> !Objects.toString(current.get(), "").equals(before))
					.ok(LanguageUtil.t("board.updated", "Board Updated"))
					.back(back)
					.run(pl);
			}).open(player);
	}

	/** A one-word name setting (town name, nation name, plot group name...). */
	public static void name(Screen page, Player player, String node, Component label, Supplier<String> current,
							String command, Runnable back) {
		page.button(label, PermissionUtil.can(player, node), (p, v) -> ScreenFactory.name(label, LanguageUtil.t("setting.name.now", "<gray>Currently: <white><name>", "name", current.get()),
			label, back, (pl, name) -> Action.of(command + " " + name)
				.check(() -> name.equalsIgnoreCase(current.get()))
				.ok(LanguageUtil.t("setting.renamed", "Renamed to <name>.", "name", name))
				.back(back)
				.run(pl)).open(p));
	}
}
