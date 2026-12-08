package com.goosewaremc.guifortowny.events;

import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;

/**
 * Fired just before the Admin Tools screen is shown to a Towny admin. It isn't fired for other players, who only see a
 * message saying they aren't an admin. Use {@link #addButton} to add buttons at the bottom of it.
 */
public class AdminToolsScreenEvent extends ScreenEvent {
	private static final HandlerList HANDLER_LIST = new HandlerList();

	public AdminToolsScreenEvent(@NotNull Player viewer) {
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
