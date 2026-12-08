package com.goosewaremc.guifortowny.gui.actions;

import com.goosewaremc.guifortowny.GUIForTowny;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * One thing the player asked the GUI to do: the Towny command(s) to run as them, and which screen Towny's
 * replies are shown on.
 *
 * <p>Commands are written without a slash and without the "towny:" prefix, e.g. {@code "town set taxes 5"}.
 * They are run as {@code towny:town set taxes 5} so another plugin's /town can't intercept them.</p>
 */
public final class Action {

	final List<String> commands = new ArrayList<>();
	@Nullable BooleanSupplier check;
	@Nullable Component ok;
	@Nullable Runnable back;
	@Nullable Runnable then;
	boolean closeGui;
	boolean replyIsEcho;
	boolean spawn;
	@Nullable Component confirmTitle;
	@Nullable Component confirmText;

	private Action() {}

	public static Action of(String... commands) {
		Action action = new Action();
		for (String command : commands)
			action.commands.add(command);
		return action;
	}

	/** How to tell the action worked, read from Towny's data. Only used with {@link #then}: it decides which screen to show. */
	public Action check(BooleanSupplier check) {
		this.check = check;
		return this;
	}

	/** The message shown in the GUI for an action whose reply is an echo (see {@link #replyIsEcho}). */
	public Action ok(Component message) {
		this.ok = message;
		return this;
	}

	/** The screen to show Towny's replies on, at the bottom. It's opened before the command is sent. */
	public Action back(Runnable back) {
		this.back = back;
		return this;
	}

	/** The screen to show Towny's replies on instead, once the check passes (e.g. My Town after joining one). */
	public Action then(Runnable then) {
		this.then = then;
		return this;
	}

	/**
	 * Close the GUI as soon as the command runs; Towny's replies go to chat. For commands whose output is a
	 * chat listing or book.
	 */
	public Action closeGui() {
		this.closeGui = true;
		return this;
	}

	/**
	 * Towny's reply to this command just repeats what the player did (e.g. their own town chat message), so
	 * the reply goes to chat as normal and the ok message is shown in the GUI.
	 */
	public Action replyIsEcho() {
		this.replyIsEcho = true;
		return this;
	}

	/**
	 * A Towny spawn command. Once Towny fires its spawn event (all of Towny's checks passed) the GUI closes so the
	 * player can stand still for any warm-up, and Towny's replies go to chat. Until then, replies (errors) are
	 * shown in the GUI.
	 */
	public Action spawn() {
		this.spawn = true;
		return this;
	}

	/**
	 * Ask first, with the GUI's own Confirm/Cancel; nothing is sent to Towny unless the player confirms. Then the
	 * command is sent and, if Towny asks for confirmation, that's accepted for the player. Cancel just goes back.
	 * For every action Towny asks to confirm (when it asks only sometimes, ask in the same cases: null = don't ask).
	 */
	public Action confirm(@Nullable Component question) {
		this.confirmText = question;
		return this;
	}

	public Action confirm(Component title, Component question) {
		this.confirmTitle = title;
		this.confirmText = question;
		return this;
	}

	public void run(Player player) {
		GUIForTowny.get().runner().run(player, this);
	}

	List<String> commands() {
		return commands;
	}
}
