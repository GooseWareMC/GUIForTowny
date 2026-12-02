package io.github.goosewaremc.guifortowny.api.event;

import com.palmergames.bukkit.towny.object.Nation;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;

/** Fired just before a nation's screen is shown. Use {@link #addButton} to add buttons at the bottom of it. */
public class NationScreenEvent extends ScreenEvent {
	private static final HandlerList HANDLER_LIST = new HandlerList();
	private final Nation nation;
	private final boolean ownNation;

	public NationScreenEvent(@NotNull Player viewer, @NotNull Nation nation, boolean ownNation) {
		super(viewer);
		this.nation = nation;
		this.ownNation = ownNation;
	}

	/** The nation the screen is about. */
	public @NotNull Nation getNation() {
		return nation;
	}

	/** Whether the viewer is in this nation. */
	public boolean isOwnNation() {
		return ownNation;
	}

	@Override
	public @NotNull HandlerList getHandlers() {
		return HANDLER_LIST;
	}

	public static HandlerList getHandlerList() {
		return HANDLER_LIST;
	}
}
