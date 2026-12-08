package com.goosewaremc.guifortowny;

import com.goosewaremc.guifortowny.gui.actions.ActionRunner;
import com.goosewaremc.guifortowny.commands.GftCommand;
import com.goosewaremc.guifortowny.events.handlers.MessageEventHandler;
import com.goosewaremc.guifortowny.events.handlers.PlayerEventHandler;
import com.goosewaremc.guifortowny.utils.LanguageUtil;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;

public final class GUIForTowny extends JavaPlugin {

	private static GUIForTowny instance;
	private ActionRunner runner;

	@Override
	public void onEnable() {
		instance = this;
		try {
			Class.forName("com.palmergames.bukkit.towny.utils.GUIHelper");
		} catch (ClassNotFoundException e) {
			getLogger().severe("GUIForTowny needs Towny 0.103.4.0 or newer. Disabling.");
			getServer().getPluginManager().disablePlugin(this);
			return;
		}
		saveDefaultConfig();
		LanguageUtil.load(getFile().toPath(), getDataPath(), getLogger());

		runner = new ActionRunner(this);
		getServer().getPluginManager().registerEvents(runner, this);
		getServer().getPluginManager().registerEvents(new PlayerEventHandler(this), this);
		getServer().getPluginManager().registerEvents(new MessageEventHandler(this), this);

		getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, event ->
			event.registrar().register("guifortowny", "Open the GUI for Towny", List.of("gft"), new GftCommand(this)));
	}

	@Override
	public void onDisable() {
		if (runner != null)
			runner.cancelAll();
	}

	public void reload() {
		reloadConfig();
		LanguageUtil.load(getFile().toPath(), getDataPath(), getLogger());
	}

	public static GUIForTowny get() {
		return instance;
	}

	public ActionRunner runner() {
		return runner;
	}

	/** Runs a task on the thread that owns the player (main thread on Paper, region thread on Folia), in the player's language. */
	public static void sync(Player player, Runnable task) {
		player.getScheduler().run(instance, t -> LanguageUtil.as(player, task), null);
	}
}
