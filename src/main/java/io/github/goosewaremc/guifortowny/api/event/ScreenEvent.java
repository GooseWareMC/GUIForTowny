package io.github.goosewaremc.guifortowny.api.event;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Fired just before a GUI For Towny screen is shown, so other plugins can add their own buttons to it.
 * Added buttons always go at the bottom of the screen, after every built-in button, in the order they were added.
 */
public abstract class ScreenEvent extends Event {

	/** A button another plugin added: its label, and the code to run when a player clicks it. */
	public record Button(@NotNull Component label, @NotNull Consumer<Player> onClick) {
	}

	private final Player viewer;
	private final List<Button> buttons = new ArrayList<>();

	protected ScreenEvent(@NotNull Player viewer) {
		super(!Bukkit.isPrimaryThread());
		this.viewer = viewer;
	}

	/** The player the screen is being shown to. */
	public @NotNull Player getViewer() {
		return viewer;
	}

	/**
	 * Adds a button at the bottom of the screen.
	 *
	 * @param label   the button's text; its colour and decorations are shown as given
	 * @param onClick your code, run on the player's thread with the player who clicked. The screen stays open
	 *                unless your code opens something else or calls {@link Player#closeDialog()}.
	 */
	public void addButton(@NotNull Component label, @NotNull Consumer<Player> onClick) {
		buttons.add(new Button(Objects.requireNonNull(label, "label"), Objects.requireNonNull(onClick, "onClick")));
	}

	/** Adds a button at the bottom of the screen, with plain text in the given colour (null for the default). */
	public void addButton(@NotNull String text, TextColor colour, @NotNull Consumer<Player> onClick) {
		addButton(Component.text(Objects.requireNonNull(text, "text"), colour), onClick);
	}

	/** The buttons added so far, in order. */
	public @NotNull List<Button> getButtons() {
		return Collections.unmodifiableList(buttons);
	}
}
