package io.github.goosewaremc.guifortowny.ui;

import io.github.goosewaremc.guifortowny.GUIForTowny;
import io.papermc.paper.dialog.DialogResponseView;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.time.Duration;
import java.util.logging.Level;

/** Low-level helpers for dialog buttons whose clicks run code on the server. */
@SuppressWarnings("UnstableApiUsage")
public final class Ui {

	/** Something that happens when a player clicks a button. The view holds the dialog's input values. */
	@FunctionalInterface
	public interface Click {
		void click(Player player, DialogResponseView view);
	}

	public static final int WIDTH = 150;
	public static final int WIDE = 310;

	private static final ClickCallback.Options OPTIONS = ClickCallback.Options.builder()
		.uses(ClickCallback.UNLIMITED_USES)
		.lifetime(Duration.ofMinutes(30))
		.build();

	private Ui() {}

	public static DialogAction action(Click click) {
		return DialogAction.customClick((view, audience) -> {
			if (!(audience instanceof Player player))
				return;
			GUIForTowny.sync(player, () -> {
				try {
					click.click(player, view);
				} catch (Exception e) {
					GUIForTowny.get().getLogger().log(Level.WARNING, "Error handling a GUI click for " + player.getName(), e);
					Page.close(player);
					player.sendMessage(L.t("error.generic", "<red>Something went wrong in the Towny GUI. Please tell an admin."));
				}
			});
		}, OPTIONS);
	}

	public static ActionButton button(Component label, @Nullable Component tooltip, int width, @Nullable Click click) {
		ActionButton.Builder builder = ActionButton.builder(label).width(width);
		if (tooltip != null)
			builder.tooltip(tooltip);
		if (click != null)
			builder.action(action(click));
		return builder.build();
	}

	/**
	 * Closes the dialog. Pages stay open after a click, so closing has to be done explicitly. This is also the
	 * page's exit action, which the client runs when the player presses Esc.
	 */
	public static ActionButton closeButton() {
		return button(L.t("ui.close", "Close"), null, WIDTH, (p, v) -> Page.close(p));
	}

	/**
	 * Clickable text that works like a button, for a line of a page's text. Dialog buttons always sit in the
	 * grid, so this is how a lone button can go at the top of a page, centred like the rest of the text.
	 */
	public static Component link(Component label, Click click) {
		return Component.text("[ ", NamedTextColor.GREEN).append(label.colorIfAbsent(NamedTextColor.GREEN)).append(Component.text(" ]", NamedTextColor.GREEN))
			.decoration(net.kyori.adventure.text.format.TextDecoration.BOLD, true)
			.hoverEvent(net.kyori.adventure.text.event.HoverEvent.showText(L.t("ui.link.open", "Click to open")))
			.clickEvent(net.kyori.adventure.text.event.ClickEvent.callback(audience -> {
				if (audience instanceof Player player)
					GUIForTowny.sync(player, () -> click.click(player, null));
			}, OPTIONS));
	}

	public static Component tick(boolean on) {
		return on ? Component.text("✔", NamedTextColor.GREEN) : Component.text("✘", NamedTextColor.RED);
	}
}
