package com.goosewaremc.guifortowny.events;

import com.palmergames.bukkit.towny.object.TownBlock;
import com.palmergames.bukkit.towny.object.WorldCoord;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Fired just before the This Plot screen (the plot the viewer is standing on, or the wilderness) is shown.
 * Use {@link #addButton} to add buttons at the bottom of it.
 */
public class PlotScreenEvent extends ScreenEvent {
	private static final HandlerList HANDLER_LIST = new HandlerList();
	private final WorldCoord worldCoord;
	private final TownBlock townBlock;

	public PlotScreenEvent(@NotNull Player viewer, @NotNull WorldCoord worldCoord, @Nullable TownBlock townBlock) {
		super(viewer);
		this.worldCoord = worldCoord;
		this.townBlock = townBlock;
	}

	/** Where the plot the screen is about is. */
	public @NotNull WorldCoord getWorldCoord() {
		return worldCoord;
	}

	/** The plot the screen is about, or null if it's wilderness. */
	public @Nullable TownBlock getTownBlock() {
		return townBlock;
	}

	@Override
	public @NotNull HandlerList getHandlers() {
		return HANDLER_LIST;
	}

	public static HandlerList getHandlerList() {
		return HANDLER_LIST;
	}
}
