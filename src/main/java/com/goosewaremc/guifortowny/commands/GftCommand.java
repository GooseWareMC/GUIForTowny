package com.goosewaremc.guifortowny.commands;

import com.palmergames.bukkit.towny.object.Resident;
import com.goosewaremc.guifortowny.GUIForTowny;
import com.goosewaremc.guifortowny.gui.menu.Hub;
import com.goosewaremc.guifortowny.utils.LanguageUtil;
import com.goosewaremc.guifortowny.utils.ResidentUtil;
import io.papermc.paper.command.brigadier.BasicCommand;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.Collection;
import java.util.List;
import java.util.Locale;

/** /guifortowny (alias /gft): opens the GUI, optionally straight to a section. */
public final class GftCommand implements BasicCommand {

	private static final List<String> SECTIONS = List.of("me", "town", "towns", "nation", "nations", "residents", "plot", "map", "world", "worlds", "info", "admin", "reload");

	private final GUIForTowny plugin;

	public GftCommand(GUIForTowny plugin) {
		this.plugin = plugin;
	}

	@Override
	public void execute(@NotNull CommandSourceStack source, String @NotNull [] args) {
		String section = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);

		if (section.equals("reload")) {
			if (!source.getSender().hasPermission("guifortowny.reload")) {
				source.getSender().sendMessage(LanguageUtil.t(source.getSender(), "cmd.noperm", "<red>You don't have permission to do that."));
				return;
			}
			plugin.reload();
			source.getSender().sendMessage(LanguageUtil.t(source.getSender(), "cmd.reloaded", "<green>GUIForTowny reloaded."));
			return;
		}

		if (!(source.getExecutor() instanceof Player player)) {
			source.getSender().sendMessage(LanguageUtil.t(source.getSender(), "cmd.players", "The Towny GUI can only be opened by players."));
			return;
		}

		Resident resident = ResidentUtil.resident(player);
		if (resident == null) {
			player.sendMessage(LanguageUtil.t(player, "cmd.noresident", "<red>Towny doesn't know you yet. Try again in a moment."));
			return;
		}

		GUIForTowny.sync(player, () -> open(player, resident, section));
	}

	private static void open(Player player, Resident resident, String section) {
		switch (section) {
			case "me", "profile", "resident", "res" -> Hub.open(player, "residents", "profile");
			case "residents" -> Hub.open(player, "residents", "allresidents");
			case "town", "t" -> Hub.open(player, "towns", "mytown");
			case "towns", "browse", "list" -> Hub.open(player, "towns", "alltowns");
			case "nation", "n" -> Hub.open(player, "nations", "mynation");
			case "nations" -> Hub.open(player, "nations", "allnations");
			case "plot", "p" -> Hub.open(player, "plots", "thisplot");
			case "map" -> Hub.open(player, "plots", "map");
			case "world" -> Hub.open(player, "world", "thisworld");
			case "info", "towny" -> Hub.open(player, "world", "thisworld");
			case "worlds" -> Hub.open(player, "world", "allworlds");
			case "admin" -> Hub.open(player, "admin", "admin");
			default -> Hub.open(player);
		}
	}

	@Override
	public @NotNull Collection<String> suggest(@NotNull CommandSourceStack source, String @NotNull [] args) {
		if (args.length <= 1) {
			String start = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
			return SECTIONS.stream().filter(s -> s.startsWith(start)).toList();
		}
		return List.of();
	}
}
