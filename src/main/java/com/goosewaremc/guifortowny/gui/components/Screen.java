package com.goosewaremc.guifortowny.gui.components;

import com.goosewaremc.guifortowny.GUIForTowny;
import com.goosewaremc.guifortowny.events.ScreenEvent;
import com.goosewaremc.guifortowny.utils.LanguageUtil;
import com.goosewaremc.guifortowny.utils.TextUtil;
import com.goosewaremc.guifortowny.gui.screentracker.ScreenTracker;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.dialog.DialogResponseView;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.event.ClickEvent;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;

/**
 * One GUI screen: a title, some text, optional inputs and a grid of buttons. Everything the GUI shows is a Screen:
 * make one here, or get a ready-made one from {@link ScreenFactory}, then show it with {@link #open}.
 */
@SuppressWarnings("UnstableApiUsage")
public final class Screen {

	/** Something that happens when a player clicks a button. The view holds the dialog's input values. */
	@FunctionalInterface
	public interface Click {
		void click(Player player, DialogResponseView view);
	}

	/** The width of a normal button. */
	public static final int WIDTH = 150;
	/** The width of a wide button or text box. */
	public static final int WIDE = 310;

	private final Component title;
	private final List<Component> lines = new ArrayList<>();
	private final List<DialogInput> inputs = new ArrayList<>();
	private final List<ActionButton> buttons = new ArrayList<>();
	private ActionButton exit = ButtonFactory.closeButton();
	private int columns = 2;
	private int bodyWidth = 310;
	private boolean inHub;
	private @Nullable Runnable refresh;

	public Screen(Component title) {
		this.title = title;
	}

	public Screen line(Component line) {
		lines.add(line);
		return this;
	}

	public Screen lines(List<Component> more) {
		lines.addAll(more);
		return this;
	}

	/**
	 * The name of what this screen shows (e.g. a town's name). On a normal screen it's already the title, so
	 * nothing is added; on the main view, whose title is always "Towny", it's shown as the first line under the tabs.
	 */
	public Screen heading(Component heading) {
		if (inHub)
			lines.add(heading);
		return this;
	}

	public Screen input(DialogInput input) {
		inputs.add(input);
		return this;
	}

	public Screen button(Component label, @Nullable Component tooltip, Click click) {
		buttons.add(ButtonFactory.button(label, tooltip, WIDTH, click));
		return this;
	}

	/**
	 * A button that sends what the player confirmed or filled in. It works once, so a double click can't send it twice;
	 * the click must always lead to a screen made anew.
	 */
	public Screen submitButton(Component label, Click click) {
		buttons.add(ButtonFactory.buttonOnce(label, WIDTH, click));
		return this;
	}

	public Screen button(Component label, Click click) {
		return button(label, null, click);
	}

	/**
	 * A button that keeps its place even when it can't be used: when disabled it's greyed out and clicking it
	 * does nothing (the screen is simply shown again, rebuilt if a refresh is set).
	 */
	public Screen button(Component label, @Nullable Component tooltip, boolean enabled, Click click) {
		if (enabled)
			return button(label, tooltip, click);
		return greyButton(label, LanguageUtil.t("ui.unavailable", "<gray>Not available"));
	}

	/** A button that's greyed out if there's a reason it can't be used, with the reason as its tooltip. */
	public Screen buttonUnless(@Nullable Component reason, Component label, @Nullable Component tooltip, Click click) {
		return reason == null ? button(label, tooltip, click) : greyButton(label, reason);
	}

	private Screen greyButton(Component label, Component tooltip) {
		buttons.add(ButtonFactory.button(TextUtil.grey(label), tooltip, WIDTH, (p, v) -> {
			if (refresh != null)
				refresh.run();
			else
				open(p);
		}));
		return this;
	}

	public Screen button(Component label, boolean enabled, Click click) {
		return button(label, null, enabled, click);
	}

	public Screen wideButton(Component label, @Nullable Component tooltip, Click click) {
		buttons.add(ButtonFactory.button(label, tooltip, WIDE, click));
		return this;
	}

	/**
	 * Fires a screen event so other plugins can add buttons, then adds them to the bottom of the page. A button whose
	 * code throws is logged; it doesn't break the GUI.
	 */
	public Screen pluginButtons(ScreenEvent event) {
		Bukkit.getPluginManager().callEvent(event);
		for (var button : event.getButtons())
			button(button.label(), (p, v) -> {
				try {
					button.onClick().accept(p);
				} catch (Throwable t) {
					GUIForTowny.get().getLogger().log(Level.WARNING, "A button another plugin added to " + event.getEventName() + " failed", t);
				}
			});
		return this;
	}

	public Screen columns(int columns) {
		this.columns = columns;
		return this;
	}

	public Screen bodyWidth(int width) {
		this.bodyWidth = width;
		return this;
	}

	/** Sets what a greyed-out button reopens (without it, the same screen is shown again as it was). */
	public Screen refresh(Runnable refresh) {
		this.refresh = refresh;
		return this;
	}

	/** Marks this page as the main view, so {@link #heading} shows, and sets what a greyed-out button reopens. */
	public Screen hub(Runnable refresh) {
		this.inHub = true;
		this.refresh = refresh;
		return this;
	}

	public boolean inHub() {
		return inHub;
	}

	/** Replaces the bottom "Close" button with "Back", which runs the given navigation. */
	public Screen back(@Nullable Runnable back) {
		if (back != null)
			exit = ButtonFactory.button(LanguageUtil.t("ui.back", "← Back"), null, WIDTH, (p, v) -> back.run());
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

	/** Shows this screen to the player, unless they've gone to a newer one or closed the GUI while it was loading. */
	public void open(Player player) {
		List<Component> notice = ScreenTracker.begin(player);
		if (notice == null)
			return;
		if (!notice.isEmpty()) {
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
			for (Component line : notice)
				lines.add(line.clickEvent(dismiss));
		}
		player.showDialog(build());
		ScreenTracker.shown();
	}
}
