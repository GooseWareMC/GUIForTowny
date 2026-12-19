package com.goosewaremc.guifortowny.gui.components;

import com.goosewaremc.guifortowny.GUIForTowny;
import com.goosewaremc.guifortowny.utils.LanguageUtil;
import com.goosewaremc.guifortowny.gui.screentracker.ScreenTracker;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.time.Duration;
import java.util.logging.Level;

/** Makes the buttons for {@link Screen}; menus add buttons with {@link Screen#button}. Clicking one runs code on the server. */
@SuppressWarnings("UnstableApiUsage")
final class ButtonFactory {

	private static final ClickCallback.Options OPTIONS = options(ClickCallback.UNLIMITED_USES);
	private static final ClickCallback.Options ONCE = options(1);

	private ButtonFactory() {}

	private static ClickCallback.Options options(int uses) {
		return ClickCallback.Options.builder().uses(uses).lifetime(Duration.ofMinutes(30)).build();
	}

	private static DialogAction action(Screen.Click click, ClickCallback.Options options) {
		return DialogAction.customClick((view, audience) -> {
			if (!(audience instanceof Player player))
				return;
			GUIForTowny.sync(player, () -> {
				try {
					click.click(player, view);
				} catch (Exception e) {
					GUIForTowny.get().getLogger().log(Level.WARNING, "Error handling a GUI click for " + player.getName(), e);
					ScreenTracker.close(player);
					player.sendMessage(LanguageUtil.t("error.generic", "<red>Something went wrong in the Towny GUI. Please tell an admin."));
				}
			});
		}, options);
	}

	static ActionButton button(Component label, @Nullable Component tooltip, int width, @Nullable Screen.Click click) {
		return button(label, tooltip, width, click, OPTIONS);
	}

	/** A button that works once, so a double click can't do the same thing twice. */
	static ActionButton buttonOnce(Component label, int width, Screen.Click click) {
		return button(label, null, width, click, ONCE);
	}

	private static ActionButton button(Component label, @Nullable Component tooltip, int width, @Nullable Screen.Click click, ClickCallback.Options options) {
		ActionButton.Builder builder = ActionButton.builder(label).width(width);
		if (tooltip != null)
			builder.tooltip(tooltip);
		if (click != null)
			builder.action(action(click, options));
		return builder.build();
	}

	/**
	 * Closes the dialog. Pages stay open after a click, so closing has to be done explicitly. This is also the
	 * page's exit action, which the client runs when the player presses Esc.
	 */
	static ActionButton closeButton() {
		return button(LanguageUtil.t("ui.close", "Close"), null, Screen.WIDTH, (p, v) -> ScreenTracker.close(p));
	}
}
