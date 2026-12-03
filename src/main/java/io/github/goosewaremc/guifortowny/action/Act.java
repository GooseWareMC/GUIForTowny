package io.github.goosewaremc.guifortowny.action;

import io.github.goosewaremc.guifortowny.GUIForTowny;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * One thing the player asked the GUI to do: the Towny command(s) to run as them, how to tell whether
 * it worked, and where to go afterwards.
 *
 * <p>Commands are written without a slash and without the "towny:" prefix, e.g. {@code "town set taxes 5"}.
 * They are run as {@code towny:town set taxes 5} so another plugin's /town can't intercept them.</p>
 */
public final class Act {

	final List<String> commands = new ArrayList<>();
	@Nullable BooleanSupplier check;
	@Nullable Component ok;
	@Nullable Component fail;
	@Nullable Runnable back;
	@Nullable Runnable then;
	boolean closeGui;
	boolean replyIsEcho;
	boolean spawn;
	@Nullable Component confirmTitle;
	@Nullable Component confirmText;

	private Act() {}

	public static Act of(String... commands) {
		Act act = new Act();
		for (String command : commands)
			act.commands.add(command);
		return act;
	}

	/** How to tell the action worked, read from Towny's data. Without a check the GUI just reports "sent". */
	public Act check(BooleanSupplier check) {
		this.check = check;
		return this;
	}

	/** The message shown when the check passes. */
	public Act ok(Component message) {
		this.ok = message;
		return this;
	}

	/** The message shown when the check never passes. */
	public Act fail(Component message) {
		this.fail = message;
		return this;
	}

	/** The screen to go back to afterwards; the result is shown at the bottom of it. */
	public Act back(Runnable back) {
		this.back = back;
		return this;
	}

	/** The screen to go to instead after success (defaults to back); the result is shown at the bottom of it. */
	public Act then(Runnable then) {
		this.then = then;
		return this;
	}

	/**
	 * Close the GUI as soon as the command runs, with no result screen. For teleports (so the player can
	 * stand still for the warm-up) and for commands whose output is a chat listing or book.
	 */
	public Act closeGui() {
		this.closeGui = true;
		return this;
	}

	/**
	 * Towny's reply to this command just repeats what the player did (e.g. their own town chat message), so
	 * show the ok message instead of the reply.
	 */
	public Act replyIsEcho() {
		this.replyIsEcho = true;
		return this;
	}

	/**
	 * A Towny spawn command. It worked once Towny fires its spawn event (all of Towny's checks passed): then the GUI
	 * closes so the player can stand still for any warm-up, and Towny's reply goes to chat. If Towny replies
	 * without firing it, the reply is the error, shown in the GUI.
	 */
	public Act spawn() {
		this.spawn = true;
		return this;
	}

	/**
	 * Ask first, with the GUI's own Confirm/Cancel; nothing is sent to Towny unless the player confirms. Then the
	 * command is sent and, if Towny asks for confirmation, that's accepted for the player. Cancel just goes back.
	 * For every action Towny asks to confirm (when it asks only sometimes, ask in the same cases: null = don't ask).
	 */
	public Act confirm(@Nullable Component question) {
		this.confirmText = question;
		return this;
	}

	public Act confirm(Component title, Component question) {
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
