package io.github.goosewaremc.guifortowny.api.event;

import com.palmergames.bukkit.towny.object.Town;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;

/** Fired just before a town's screen is shown. Use {@link #addButton} to add buttons at the bottom of it. */
public class TownScreenEvent extends ScreenEvent {
	private static final HandlerList HANDLER_LIST = new HandlerList();
	private final Town town;
	private final boolean ownTown;

	public TownScreenEvent(@NotNull Player viewer, @NotNull Town town, boolean ownTown) {
		super(viewer);
		this.town = town;
		this.ownTown = ownTown;
	}

	/** The town the screen is about. */
	public @NotNull Town getTown() {
		return town;
	}

	/** Whether the viewer is a resident of this town. */
	public boolean isOwnTown() {
		return ownTown;
	}

	@Override
	public @NotNull HandlerList getHandlers() {
		return HANDLER_LIST;
	}

	public static HandlerList getHandlerList() {
		return HANDLER_LIST;
	}
}
