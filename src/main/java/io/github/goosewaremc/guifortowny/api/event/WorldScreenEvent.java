package io.github.goosewaremc.guifortowny.api.event;

import com.palmergames.bukkit.towny.object.TownyWorld;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;

/** Fired just before the World screen (the Towny world the viewer is standing in) is shown. Use {@link #addButton} to add buttons at the bottom of it. */
public class WorldScreenEvent extends ScreenEvent {
	private static final HandlerList HANDLER_LIST = new HandlerList();
	private final TownyWorld world;

	public WorldScreenEvent(@NotNull Player viewer, @NotNull TownyWorld world) {
		super(viewer);
		this.world = world;
	}

	/** The Towny world the screen is about. */
	public @NotNull TownyWorld getWorld() {
		return world;
	}

	@Override
	public @NotNull HandlerList getHandlers() {
		return HANDLER_LIST;
	}

	public static HandlerList getHandlerList() {
		return HANDLER_LIST;
	}
}
