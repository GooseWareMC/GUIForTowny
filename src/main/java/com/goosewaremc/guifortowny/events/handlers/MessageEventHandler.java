package com.goosewaremc.guifortowny.events.handlers;

import com.palmergames.bukkit.towny.event.TownyMessageEvent;
import com.goosewaremc.guifortowny.GUIForTowny;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

/** Handles the messages Towny sends to players. */
public final class MessageEventHandler implements Listener {

	private final GUIForTowny plugin;

	public MessageEventHandler(GUIForTowny plugin) {
		this.plugin = plugin;
	}

	/** Towny's replies to a GUI action are shown in the GUI instead of chat. */
	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	public void onTownyMessageEvent(TownyMessageEvent event) {
		if (plugin.runner().takeReply(event.getRecipient(), event.getMessage()))
			event.setCancelled(true);
	}
}
