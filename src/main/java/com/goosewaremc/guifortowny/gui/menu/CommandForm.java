package com.goosewaremc.guifortowny.gui.menu;

import com.goosewaremc.guifortowny.gui.actions.Action;
import com.goosewaremc.guifortowny.utils.LanguageUtil;
import com.goosewaremc.guifortowny.gui.screentracker.ScreenTracker;
import com.goosewaremc.guifortowny.utils.TextInputUtil;
import com.goosewaremc.guifortowny.gui.components.Screen;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * A form of text boxes that fills in a Towny command, for the long tail of (mostly admin) commands
 * whose result isn't easy to read back from Towny. The result screen says "sent"; Towny's reply is in chat.
 */
@SuppressWarnings("UnstableApiUsage")
public final class CommandForm {

	/** A text box. Word fields must be a single name or number; text fields may contain spaces; node fields are permission nodes. */
	public record Field(String key, Component label, boolean text, boolean node, boolean optional, String initial) {
		public Field(String key, Component label, boolean text, boolean optional, String initial) {
			this(key, label, text, false, optional, initial);
		}

		public static Field node(String key, Component label) {
			return new Field(key, label, false, true, false, "");
		}

		public static Field word(String key, Component label) {
			return new Field(key, label, false, false, "");
		}

		public static Field word(String key, Component label, String initial) {
			return new Field(key, label, false, false, initial);
		}

		public static Field text(String key, Component label) {
			return new Field(key, label, true, false, "");
		}

		public static Field optional(String key, Component label) {
			return new Field(key, label, false, true, "");
		}
	}

	private CommandForm() {}

	public static void open(Player player, Component title, @Nullable Component description, List<Field> fields,
							Function<Map<String, String>, String> command, boolean dangerous, Runnable back) {
		open(player, title, description, fields, command, dangerous, null, back);
	}

	/** As above, asking first on a Confirm/Cancel screen with a question saying what will happen. */
	public static void open(Player player, Component title, @Nullable Component description, List<Field> fields,
							Function<Map<String, String>, String> command, Function<Map<String, String>, Component> question, Runnable back) {
		open(player, title, description, fields, command, true, question, back);
	}

	private static void open(Player player, Component title, @Nullable Component description, List<Field> fields,
							Function<Map<String, String>, String> command, boolean dangerous,
							@Nullable Function<Map<String, String>, Component> question, Runnable back) {
		Screen page = new Screen(title).back(back);
		if (description != null)
			page.line(description);
		for (Field field : fields)
			page.input(DialogInput.text(field.key(), field.label()).width(300).maxLength(256).initial(field.initial()).build());
		page.submitButton(dangerous ? LanguageUtil.t("form.run.danger", "<red>Run") : LanguageUtil.t("form.run", "<green>Run"), (p, view) -> {
			Map<String, String> values = new LinkedHashMap<>();
			for (Field field : fields) {
				String raw = view.getText(field.key());
				String value = field.text() ? TextInputUtil.text(raw) : field.node() ? TextInputUtil.node(raw) : TextInputUtil.name(raw);
				if (value == null || value.isEmpty()) {
					if (field.optional() && TextInputUtil.text(raw).isEmpty()) {
						values.put(field.key(), "");
						continue;
					}
					ScreenTracker.error(p, LanguageUtil.t("form.bad", "Please fill in “<field>” correctly.", "field", field.label()),
						() -> open(p, title, description, fields, command, dangerous, question, back));
					return;
				}
				values.put(field.key(), value);
			}
			String cmd = command.apply(values).trim().replaceAll(" +", " ");
			if (dangerous)
				Action.of(cmd).back(back).confirm(title, question != null ? question.apply(values) : LanguageUtil.t("form.sure", "Are you sure? This runs: <white>/<cmd>", "cmd", cmd)).run(p);
			else
				Action.of(cmd).back(back).run(p);
		});
		page.open(player);
	}

	/** A button that runs a fixed command after asking {@code question} on a Confirm/Cancel screen. */
	public static void button(Screen page, Component label, boolean enabled, String command, Component question, Runnable back) {
		page.button(label, enabled, (p, v) -> Action.of(command).back(back).confirm(label, question).run(p));
	}

	/** A button that runs a fixed command (optionally after "are you sure?"). */
	public static void button(Screen page, Component label, String command, boolean dangerous, boolean chatOutput, Runnable back) {
		button(page, label, true, command, dangerous, chatOutput, back);
	}

	/** As above, greyed out in place when {@code enabled} is false. */
	public static void button(Screen page, Component label, boolean enabled, String command, boolean dangerous, boolean chatOutput, Runnable back) {
		page.button(label, enabled, (p, v) -> {
			Action action = Action.of(command).back(back);
			if (chatOutput)
				action.closeGui();
			if (dangerous)
				action.confirm(label, LanguageUtil.t("form.sure", "Are you sure? This runs: <white>/<cmd>", "cmd", command));
			action.run(p);
		});
	}
}
