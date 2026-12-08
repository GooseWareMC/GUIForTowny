package com.goosewaremc.guifortowny.gui.screentracker;

import com.goosewaremc.guifortowny.gui.components.Screen;
import com.goosewaremc.guifortowny.GUIForTowny;
import com.goosewaremc.guifortowny.utils.LanguageUtil;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Keeps track of which screen each player is looking at, so a screen that loads late doesn't replace a newer one, and
 * Towny's replies are only shown on the screen they belong to. {@link Screen} describes the screens themselves.
 */
public final class ScreenTracker {

	private ScreenTracker() {}

	/** A message waiting to be shown at the bottom of the next screen a player sees, and when it stops being relevant. */
	private record Notice(List<Component> lines, long until) {}

	private static final Map<UUID, Notice> NOTICES = new ConcurrentHashMap<>();
	private static final long NOTICE_MILLIS = 10_000;

	/**
	 * Shows these lines at the bottom of the next screen the player is shown, after a blank line: used to put an
	 * error on the screen the player came from, rather than on a screen of its own.
	 */
	public static void notice(Player player, List<Component> lines) {
		NOTICES.put(player.getUniqueId(), new Notice(List.copyOf(lines), System.currentTimeMillis() + NOTICE_MILLIS));
	}

	/** Shows the problem at the bottom of the screen the player goes back to (usually the form, to try again). */
	public static void error(Player player, Component message, Runnable back) {
		notice(player, List.of(Component.text("✘ ", NamedTextColor.RED).append(message.colorIfAbsent(NamedTextColor.RED))));
		back.run();
	}

	/**
	 * The screen each player is looking at: a number that is new every time a screen is opened. Closing the GUI
	 * takes a number too, stored as a negative, so a screen still loading from before then can be told apart.
	 */
	private static final Map<UUID, Long> SCREENS = new ConcurrentHashMap<>();
	private static final AtomicLong NEXT_SCREEN = new AtomicLong();

	/**
	 * The screen the player is looking at now, or 0 if the GUI is closed. Every opening of a screen gets a new
	 * number, so opening the same screen again counts as a different screen. Read it on the player's own thread.
	 */
	public static long screen(Player player) {
		return Math.max(0L, SCREENS.getOrDefault(player.getUniqueId(), 0L));
	}

	/** A screen being opened with a number reserved for it, the lines for the bottom of it, and what to run once it's shown. */
	private record Opening(long number, List<Component> notice, Runnable onOpen) {}

	/** The opening in progress on this thread; {@link #load} carries it over to when the screen has loaded. */
	private static final ThreadLocal<Opening> OPENING = new ThreadLocal<>();

	/** Reserves the number of a screen that's about to be opened with {@link #openAs}. */
	public static long reserveScreen() {
		return NEXT_SCREEN.incrementAndGet();
	}

	/**
	 * Opens a screen under a reserved number. Many screens load off the main thread and only show some ticks later, so
	 * {@link #screen} gives this number only once the screen is showing; {@code onOpen} is run then. If the player
	 * has been shown a newer screen or closed the GUI by then, the screen isn't opened.
	 */
	public static void openAs(long number, List<Component> notice, Runnable screen, Runnable onOpen) {
		within(new Opening(number, List.copyOf(notice), onOpen), screen);
	}

	/**
	 * Fetches what a screen shows off the main thread, then continues on the player's thread. Screens must load this
	 * way (not with the scheduler directly), so one opened with {@link #openAs} keeps its number.
	 */
	public static <T> void load(Player player, Supplier<T> fetch, Consumer<T> then) {
		Opening opening = OPENING.get();
		Bukkit.getAsyncScheduler().runNow(GUIForTowny.get(), task -> {
			T fetched = LanguageUtil.as(player, fetch);
			GUIForTowny.sync(player, () -> within(opening, () -> then.accept(fetched)));
		});
	}

	private static void within(@Nullable Opening opening, Runnable task) {
		Opening before = OPENING.get();
		OPENING.set(opening);
		try {
			task.run();
		} finally {
			if (before == null)
				OPENING.remove();
			else
				OPENING.set(before);
		}
	}

	/** Closes the GUI. Always close it this way (not with {@link Player#closeDialog()}), so the GUI knows it's closed. */
	public static void close(Player player) {
		closed(player);
		player.closeDialog();
	}

	/** Records that the player's GUI has gone (they died, or it was closed some other way). */
	public static void closed(Player player) {
		SCREENS.put(player.getUniqueId(), -NEXT_SCREEN.incrementAndGet());
	}

	/** Forgets a player who quit. */
	public static void forget(Player player) {
		SCREENS.remove(player.getUniqueId());
		NOTICES.remove(player.getUniqueId());
	}

	/**
	 * Only for Screen.open. Called as a screen is about to be shown: records it as the one the player is looking at.
	 *
	 * @return the lines to show at the bottom of it (may be empty), or null if it must not be shown, because the player
	 *         was shown a newer screen or closed the GUI while it was loading
	 */
	public static @Nullable List<Component> begin(Player player) {
		Opening opening = OPENING.get();
		if (opening != null && Math.abs(SCREENS.getOrDefault(player.getUniqueId(), 0L)) > opening.number())
			return null;
		SCREENS.put(player.getUniqueId(), opening != null ? opening.number() : NEXT_SCREEN.incrementAndGet());
		Notice notice = NOTICES.remove(player.getUniqueId());
		if (opening != null && !opening.notice().isEmpty())
			return opening.notice();
		return notice != null && notice.until() >= System.currentTimeMillis() ? notice.lines() : List.of();
	}

	/** Only for Screen.open. Called once the screen from {@link #begin} is showing. */
	public static void shown() {
		Opening opening = OPENING.get();
		if (opening != null)
			opening.onOpen().run();
	}
}
