package com.goosewaremc.guifortowny.events;

import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;

/**
 * Fired just before the All Residents screen is shown, including each time the player changes its page, sorting or filter.
 * Use {@link #addButton} to add buttons at the bottom of it.
 */
public class AllResidentsScreenEvent extends ScreenEvent {
	private static final HandlerList HANDLER_LIST = new HandlerList();

	public AllResidentsScreenEvent(@NotNull Player viewer) {
		super(viewer);
	}

	@Override
	public @NotNull HandlerList getHandlers() {
		return HANDLER_LIST;
	}

	public static HandlerList getHandlerList() {
		return HANDLER_LIST;
	}
}
