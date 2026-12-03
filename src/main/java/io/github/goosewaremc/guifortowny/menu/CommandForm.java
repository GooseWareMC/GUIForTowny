package io.github.goosewaremc.guifortowny.menu;

import io.github.goosewaremc.guifortowny.action.Act;
import io.github.goosewaremc.guifortowny.ui.Args;
import io.github.goosewaremc.guifortowny.ui.Forms;
import io.github.goosewaremc.guifortowny.ui.L;
import io.github.goosewaremc.guifortowny.ui.Page;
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

	/** A text box. Word fields must be a single name or number; text fields may contain spaces. */
	public record Field(String key, Component label, boolean text, boolean optional, String initial) {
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
		Page page = new Page(title).back(back);
		if (description != null)
			page.line(description);
		for (Field field : fields)
			page.input(DialogInput.text(field.key(), field.label()).width(300).maxLength(256).initial(field.initial()).build());
		page.button(dangerous ? L.t("form.run.danger", "<red>Run") : L.t("form.run", "<green>Run"), (p, view) -> {
			Map<String, String> values = new LinkedHashMap<>();
			for (Field field : fields) {
				String raw = view.getText(field.key());
				String value = field.text() ? Args.text(raw) : Args.name(raw);
				if (value == null || value.isEmpty()) {
					if (field.optional() && Args.text(raw).isEmpty()) {
						values.put(field.key(), "");
						continue;
					}
					Forms.error(p, L.t("form.bad", "Please fill in “<field>” correctly.", "field", field.label()),
						() -> open(p, title, description, fields, command, dangerous, question, back));
					return;
				}
				values.put(field.key(), value);
			}
			String cmd = command.apply(values).trim().replaceAll(" +", " ");
			if (dangerous)
				Act.of(cmd).back(back).confirm(title, question != null ? question.apply(values) : L.t("form.sure", "Are you sure? This runs: <white>/<cmd>", "cmd", cmd)).run(p);
			else
				Act.of(cmd).back(back).run(p);
		});
		page.open(player);
	}

	/** A button that runs a fixed command after asking {@code question} on a Confirm/Cancel screen. */
	public static void button(Page page, Component label, boolean enabled, String command, Component question, Runnable back) {
		page.button(label, enabled, (p, v) -> Act.of(command).back(back).confirm(label, question).run(p));
	}

	/** A button that runs a fixed command (optionally after "are you sure?"). */
	public static void button(Page page, Component label, String command, boolean dangerous, boolean chatOutput, Runnable back) {
		button(page, label, true, command, dangerous, chatOutput, back);
	}

	/** As above, greyed out in place when {@code enabled} is false. */
	public static void button(Page page, Component label, boolean enabled, String command, boolean dangerous, boolean chatOutput, Runnable back) {
		page.button(label, enabled, (p, v) -> {
			Act act = Act.of(command).back(back);
			if (chatOutput)
				act.closeGui();
			if (dangerous)
				act.confirm(label, L.t("form.sure", "Are you sure? This runs: <white>/<cmd>", "cmd", command));
			act.run(p);
		});
	}
}
