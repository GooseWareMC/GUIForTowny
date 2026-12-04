package io.github.goosewaremc.guifortowny.ui;

import io.github.goosewaremc.guifortowny.GUIForTowny;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/** Builder for one GUI screen: a title, some text, optional inputs and a grid of buttons. */
@SuppressWarnings("UnstableApiUsage")
public final class Page {

	private final Component title;
	private final List<Component> lines = new ArrayList<>();
	private final List<DialogInput> inputs = new ArrayList<>();
	private final List<ActionButton> buttons = new ArrayList<>();
	private ActionButton exit = Ui.closeButton();
	private int columns = 2;
	private int bodyWidth = 310;
	private boolean inHub;
	private @Nullable Runnable refresh;

	public Page(Component title) {
		this.title = title;
	}

	public Page line(Component line) {
		lines.add(line);
		return this;
	}

	public Page lines(List<Component> more) {
		lines.addAll(more);
		return this;
	}

	/**
	 * The name of what this screen shows (e.g. a town's name). On a normal screen it's already the title, so
	 * nothing is added; on the main view, whose title is always "Towny", it's shown as the first line under the tabs.
	 */
	public Page heading(Component heading) {
		if (inHub)
			lines.add(heading);
		return this;
	}

	public Page input(DialogInput input) {
		inputs.add(input);
		return this;
	}

	public Page button(Component label, @Nullable Component tooltip, Ui.Click click) {
		buttons.add(Ui.button(label, tooltip, Ui.WIDTH, click));
		return this;
	}

	public Page button(Component label, Ui.Click click) {
		return button(label, null, click);
	}

	/**
	 * A button that keeps its place even when it can't be used: when disabled it's greyed out and clicking it
	 * does nothing (the screen is simply shown again, rebuilt if a refresh is set).
	 */
	public Page button(Component label, @Nullable Component tooltip, boolean enabled, Ui.Click click) {
		if (enabled)
			return button(label, tooltip, click);
		Component grey = Component.text(PlainTextComponentSerializer.plainText().serialize(label), NamedTextColor.DARK_GRAY);
		buttons.add(Ui.button(grey, L.t("ui.unavailable", "<gray>Not available"), Ui.WIDTH, (p, v) -> {
			if (refresh != null)
				refresh.run();
			else
				open(p);
		}));
		return this;
	}

	public Page button(Component label, boolean enabled, Ui.Click click) {
		return button(label, null, enabled, click);
	}

	public Page wideButton(Component label, @Nullable Component tooltip, Ui.Click click) {
		buttons.add(Ui.button(label, tooltip, Ui.WIDE, click));
		return this;
	}

	public Page columns(int columns) {
		this.columns = columns;
		return this;
	}

	public Page bodyWidth(int width) {
		this.bodyWidth = width;
		return this;
	}

	/** Sets what a greyed-out button reopens (without it, the same screen is shown again as it was). */
	public Page refresh(Runnable refresh) {
		this.refresh = refresh;
		return this;
	}

	/** Marks this page as the main view, so {@link #heading} shows, and sets what a greyed-out button reopens. */
	public Page hub(Runnable refresh) {
		this.inHub = true;
		this.refresh = refresh;
		return this;
	}

	public boolean inHub() {
		return inHub;
	}

	/** Replaces the bottom "Close" button with "Back", which runs the given navigation. */
	public Page back(@Nullable Runnable back) {
		if (back != null)
			exit = Ui.button(L.t("ui.back", "← Back"), null, Ui.WIDTH, (p, v) -> back.run());
		return this;
	}

	public boolean hasButtons() {
		return !buttons.isEmpty();
	}

	public Dialog build() {
		List<DialogBody> body = lines.isEmpty()
			? List.of()
			: List.of(DialogBody.plainMessage(Component.join(JoinConfiguration.newlines(), lines), bodyWidth));
		// Leave the dialog on screen after a click instead of closing it: closing then reopening makes the client
		// re-centre the mouse. Every click either opens another screen or closes the dialog explicitly.
		// A dialog that stays open must not pause the game (only relevant in singleplayer).
		DialogBase base = DialogBase.builder(title)
			.canCloseWithEscape(true)
			.pause(false)
			.afterAction(DialogBase.DialogAfterAction.NONE)
			.body(body)
			.inputs(inputs)
			.build();
		DialogType type = buttons.isEmpty()
			? DialogType.notice(exit)
			: DialogType.multiAction(buttons).columns(columns).exitAction(exit).build();
		return Dialog.create(f -> f.empty().base(base).type(type));
	}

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

	/** The screen each player is looking at: a number that is new every time a screen is opened. */
	private static final Map<UUID, Long> SCREENS = new ConcurrentHashMap<>();
	private static final AtomicLong NEXT_SCREEN = new AtomicLong();

	/**
	 * The screen the player is looking at now, or 0 if the GUI is closed. Every opening of a screen gets a new
	 * number, so opening the same screen again counts as a different screen. Read it on the player's own thread.
	 */
	public static long screen(Player player) {
		return SCREENS.getOrDefault(player.getUniqueId(), 0L);
	}

	/** Closes the GUI. Always close it this way (not with {@link Player#closeDialog()}), so the GUI knows it's closed. */
	public static void close(Player player) {
		closed(player);
		player.closeDialog();
	}

	/** Records that the player's GUI has gone (they quit, died, or it was closed some other way). */
	public static void closed(Player player) {
		SCREENS.remove(player.getUniqueId());
	}

	public void open(Player player) {
		SCREENS.put(player.getUniqueId(), NEXT_SCREEN.incrementAndGet());
		Notice notice = NOTICES.remove(player.getUniqueId());
		if (notice != null && notice.until() >= System.currentTimeMillis() && !notice.lines().isEmpty()) {
			int before = lines.size();
			// Clicking the result makes it go away: the same screen is shown again without it.
			ClickEvent dismiss = ClickEvent.callback(audience -> {
				if (audience instanceof Player p)
					p.getScheduler().run(GUIForTowny.get(), t -> {
						if (lines.size() > before)
							lines.subList(before, lines.size()).clear();
						p.showDialog(build());
					}, null);
			}, ClickCallback.Options.builder().uses(1).build());
			lines.add(Component.empty());
			for (Component line : notice.lines())
				lines.add(line.clickEvent(dismiss));
		}
		player.showDialog(build());
	}

	/** A bold gold heading line, matching the old screen titles. */
	public static Component headingText(Component text) {
		return text.colorIfAbsent(NamedTextColor.GOLD).decorationIfAbsent(TextDecoration.BOLD, TextDecoration.State.TRUE);
	}
}
