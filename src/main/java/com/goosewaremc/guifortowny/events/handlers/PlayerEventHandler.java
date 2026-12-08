package com.goosewaremc.guifortowny.events.handlers;

import com.goosewaremc.guifortowny.GUIForTowny;
import com.goosewaremc.guifortowny.utils.LanguageUtil;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

/** Handles player events. */
public final class PlayerEventHandler implements Listener {

	/** The join message is sent a little after joining, so it comes below the other join messages (Towny's town board, the server's welcome...). */
	private static final long DELAY_TICKS = 40;

	private final GUIForTowny plugin;

	public PlayerEventHandler(GUIForTowny plugin) {
		this.plugin = plugin;
	}

	/** Tells players how to open the GUI, in chat, when they join. Server owners can turn it off with an empty "join.message" in lang.yml. */
	@EventHandler(priority = EventPriority.MONITOR)
	public void onJoin(PlayerJoinEvent event) {
		Player player = event.getPlayer();
		player.getScheduler().runDelayed(plugin, task -> {
			// <key:...> shows the key the player has set for Quick Actions: G, unless they changed it.
			Component message = LanguageUtil.t(player, "join.message", """
				<gold><st>                                                  </st>
				<gold><bold>  Towny Menu</bold>
				<yellow>  Press <green><bold>[<key:key.quickActions>]</bold></green> or type <click:run_command:'/gft'><hover:show_text:'Click to open the Towny menu'><green><bold>/gft</bold></green></hover></click> to open it.
				<gold><st>                                                  </st>""");
			if (!message.equals(Component.empty()))
				player.sendMessage(message);
		}, null, DELAY_TICKS);
	}
}
