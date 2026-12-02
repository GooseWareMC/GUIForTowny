package io.github.goosewaremc.guifortowny.menu;

import io.github.goosewaremc.guifortowny.action.Act;
import io.github.goosewaremc.guifortowny.ui.Args;
import io.github.goosewaremc.guifortowny.ui.Forms;
import io.github.goosewaremc.guifortowny.ui.L;
import io.github.goosewaremc.guifortowny.ui.Page;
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
	public static void number(Page page, Player player, String node, Component label, DoubleSupplier current,
							  boolean whole, String command, Runnable back) {
		page.button(L.t("setting.value", "<label>: <white><value>", "label", label, "value", Args.num(current.getAsDouble())),
			Tw.can(player, node), (p, v) -> Forms.amount(p, label, null, label, current.getAsDouble(), whole, back, (pl, value) ->
				Act.of(command + " " + Args.num(value))
					.check(() -> Math.abs(current.getAsDouble() - value) < 0.005)
					.ok(L.t("setting.saved", "<label> set to <value>.", "label", label, "value", Args.num(value)))
					.back(back)
					.run(pl)));
	}

	/**
	 * A free-text setting. An empty entry sends {@code clearWord} (e.g. "none" or "clear") if given.
	 * Towny may reformat text (colours, length), so success is "the value changed".
	 */
	public static void text(Page page, Player player, String node, Component label, Supplier<String> current,
							int maxLength, boolean multiline, String command, @Nullable String clearWord, Runnable back) {
		page.button(label, Tw.can(player, node), (p, v) -> {
			String before = Objects.toString(current.get(), "");
			Forms.text(p, label, clearWord == null ? null : L.t("setting.clearhint", "<gray>Leave empty to clear it."),
				label, before, maxLength, multiline, back, (pl, raw) -> {
					String value = Args.text(raw);
					if (value.isEmpty() && clearWord == null) {
						back.run();
						return;
					}
					if (value.equals(before)) {
						back.run();
						return;
					}
					Act.of(command + " " + (value.isEmpty() ? clearWord : value))
						.check(() -> !Objects.toString(current.get(), "").equals(before))
						.ok(L.t("setting.updated", "<label> updated.", "label", label))
						.back(back)
						.run(pl);
				});
		});
	}

	/** Opens the "Change board" text entry for a town or nation board. An empty entry clears the board. */
	public static void board(Player player, Supplier<String> current, String command, Runnable back) {
		String before = Objects.toString(current.get(), "");
		Forms.text(player, L.t("board.title", "Change board"), L.t("setting.clearhint", "<gray>Leave empty to clear it."),
			L.t("board.label", "Board"), before, 512, true, L.t("board.save", "<green>Save"), back, (pl, raw) -> {
				String value = Args.text(raw);
				if (value.equals(before)) {
					back.run();
					return;
				}
				Act.of(command + " " + (value.isEmpty() ? "none" : value))
					.check(() -> !Objects.toString(current.get(), "").equals(before))
					.ok(L.t("board.updated", "Board Updated"))
					.back(back)
					.run(pl);
			});
	}

	/** A one-word name setting (town name, nation name, plot group name...). */
	public static void name(Page page, Player player, String node, Component label, Supplier<String> current,
							String command, Runnable back) {
		page.button(label, Tw.can(player, node), (p, v) -> Forms.name(p, label, L.t("setting.name.now", "<gray>Currently: <white><name>", "name", current.get()),
			label, back, (pl, name) -> Act.of(command + " " + name)
				.check(() -> name.equalsIgnoreCase(current.get()))
				.ok(L.t("setting.renamed", "Renamed to <name>.", "name", name))
				.back(back)
				.run(pl)));
	}
}
