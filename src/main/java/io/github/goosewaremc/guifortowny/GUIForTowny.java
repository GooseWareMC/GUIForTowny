package io.github.goosewaremc.guifortowny;

import io.github.goosewaremc.guifortowny.action.ActionRunner;
import io.github.goosewaremc.guifortowny.ui.L;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.List;

public final class GUIForTowny extends JavaPlugin {

	private static GUIForTowny instance;
	private ActionRunner runner;

	@Override
	public void onEnable() {
		instance = this;
		try {
			Class.forName("com.palmergames.bukkit.towny.event.TownyCommandResponseEvent");
		} catch (ClassNotFoundException e) {
			getLogger().severe("GUIForTowny needs Towny 0.103.4.0 or newer. Disabling.");
			getServer().getPluginManager().disablePlugin(this);
			return;
		}
		saveDefaultConfig();
		L.load(new File(getDataFolder(), "lang.yml"), getLogger());

		runner = new ActionRunner(this);
		getServer().getPluginManager().registerEvents(runner, this);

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
		L.load(new File(getDataFolder(), "lang.yml"), getLogger());
	}

	public static GUIForTowny get() {
		return instance;
	}

	public ActionRunner runner() {
		return runner;
	}

	public int checkIntervalTicks() {
		return Math.max(1, getConfig().getInt("check-interval-ticks", 10));
	}

	public int checkTimeoutTicks() {
		return Math.max(1, getConfig().getInt("check-timeout-seconds", 10)) * 20;
	}

	/** Runs a task on the thread that owns the player (main thread on Paper, region thread on Folia). */
	public static void sync(Player player, Runnable task) {
		player.getScheduler().run(instance, t -> task.run(), null);
	}
}
