package io.github.goosewaremc.guifortowny.api.event;

import com.palmergames.bukkit.towny.object.Resident;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;

/**
 * Fired just before a player's profile screen is shown: the viewer's own (My Profile) or another player's.
 * Use {@link #addButton} to add buttons at the bottom of it.
 */
public class ProfileScreenEvent extends ScreenEvent {
	private static final HandlerList HANDLER_LIST = new HandlerList();
	private final Resident resident;
	private final boolean ownProfile;

	public ProfileScreenEvent(@NotNull Player viewer, @NotNull Resident resident, boolean ownProfile) {
		super(viewer);
		this.resident = resident;
		this.ownProfile = ownProfile;
	}

	/** The resident whose profile is shown. */
	public @NotNull Resident getResident() {
		return resident;
	}

	/** Whether this is the viewer's own profile (My Profile). */
	public boolean isOwnProfile() {
		return ownProfile;
	}

	@Override
	public @NotNull HandlerList getHandlers() {
		return HANDLER_LIST;
	}

	public static HandlerList getHandlerList() {
		return HANDLER_LIST;
	}
}
