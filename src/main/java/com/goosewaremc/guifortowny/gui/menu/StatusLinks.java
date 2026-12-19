package com.goosewaremc.guifortowny.gui.menu;

import com.palmergames.bukkit.towny.object.Government;
import com.palmergames.bukkit.towny.object.Nation;
import com.palmergames.bukkit.towny.object.Resident;
import com.palmergames.bukkit.towny.object.Town;
import com.goosewaremc.guifortowny.GUIForTowny;
import com.goosewaremc.guifortowny.gui.actions.Action;
import com.goosewaremc.guifortowny.utils.EconomyUtil;
import com.goosewaremc.guifortowny.utils.SpawnUtil;
import com.goosewaremc.guifortowny.utils.LanguageUtil;
import com.goosewaremc.guifortowny.utils.ResidentUtil;
import com.goosewaremc.guifortowny.utils.NationUtil;
import com.goosewaremc.guifortowny.gui.screentracker.ScreenTracker;
import com.goosewaremc.guifortowny.utils.TextUtil;
import com.goosewaremc.guifortowny.utils.TownUtil;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Towny's status screens (the text /town and /resident print) have clickable words that run Towny commands,
 * whose output goes to chat. When that text is shown in the GUI, the commands that have a GUI screen are
 * swapped for clicks that open that screen instead. Anything else (e.g. a web map link) is left alone.
 */
public final class StatusLinks {

	private static final ClickCallback.Options OPTIONS = ClickCallback.Options.builder()
		.uses(ClickCallback.UNLIMITED_USES)
		.lifetime(Duration.ofMinutes(30))
		.build();

	private StatusLinks() {}

	/**
	 * Builds one of Towny's status screens off the main thread (as Towny does, because some ask the economy
	 * plugin for balances), redirects its links to GUI screens, and hands it back on the player's thread.
	 */
	public static void build(Player player, java.util.function.Supplier<Component> status, Runnable back,
							 java.util.function.Consumer<Component> then) {
		ScreenTracker.load(player, status, built -> then.accept(redirect(built, player, back)));
	}

	/** The same text with every click removed (hover text is kept). */
	public static Component withoutClicks(Component component) {
		Component result = component.clickEvent(null);
		if (!result.children().isEmpty())
			result = result.children(result.children().stream().map(StatusLinks::withoutClicks).toList());
		return result;
	}

	public static Component redirect(Component component, Player player, Runnable back) {
		Component result = component;
		ClickEvent click = component.clickEvent();
		// A command click's text starts with "/". Checked this way rather than by the click's action, whose
		// definition differs between the Adventure versions bundled with different Paper releases.
		if (click != null && click.payload() instanceof ClickEvent.Payload.Text text && text.value().startsWith("/")) {
			Runnable target = target(text.value(), player, back);
			if (target != null)
				result = result.clickEvent(ClickEvent.callback(audience -> GUIForTowny.sync(player, target), OPTIONS));
		}
		if (result.children().isEmpty())
			return result;
		if (result.children().stream().noneMatch(child -> reasonNotToSpawn(child, player) != null))
			return result.children(result.children().stream().map(child -> redirect(child, player, back)).toList());

		// Text takes on the click of the text it's inside, and in Towny's lists the whole row opens the town or nation. So that
		// a greyed-out spawn does nothing when clicked, the parts are put side by side, the others keeping the row's style.
		List<Component> parts = new ArrayList<>();
		parts.add(result.children(List.of()));
		for (Component child : result.children()) {
			Component refused = reasonNotToSpawn(child, player);
			parts.add(refused != null ? TextUtil.grey(child).hoverEvent(HoverEvent.showText(refused))
				: redirect(child, player, back).applyFallbackStyle(result.style()));
		}
		return Component.empty().children(parts);
	}

	/** If the part is a [Spawn] link Towny would refuse this player: why. Otherwise null. */
	private static @Nullable Component reasonNotToSpawn(Component part, Player player) {
		ClickEvent click = part.clickEvent();
		if (click == null || !(click.payload() instanceof ClickEvent.Payload.Text text))
			return null;
		String[] args = text.value().split(" ");
		if (args.length < 3 || !args[1].equals("spawn"))
			return null;
		Government place = switch (args[0]) {
			case "/towny:town" -> TownUtil.town(args[2]);
			case "/towny:nation" -> NationUtil.nation(args[2]);
			default -> null;
		};
		return place == null ? null : SpawnUtil.reasonNotToSpawn(player, place);
	}

	/** The GUI screen matching a Towny command, or null to leave the command as it is. */
	private static @Nullable Runnable target(String command, Player player, Runnable back) {
		String cmd = command.startsWith("/") ? command.substring(1) : command;
		if (cmd.startsWith("towny:"))
			cmd = cmd.substring("towny:".length());
		// Match without the "-ignore" (pay without asking) that Towny's list rows spawn with; it's added back below.
		if (cmd.endsWith(" -ignore"))
			cmd = cmd.substring(0, cmd.length() - " -ignore".length());
		String[] args = cmd.split(" ");
		String root = args[0].toLowerCase(Locale.ROOT);

		if ((root.equals("resident") || root.equals("res")) && args.length == 2) {
			Resident res = ResidentUtil.resident(args[1]);
			return res == null ? null : () -> ResidentMenu.open(player, res, back);
		}
		if ((root.equals("town") || root.equals("t")) && args.length == 2) {
			Town town = TownUtil.town(args[1]);
			return town == null ? null : () -> TownMenu.open(player, town, back);
		}
		if ((root.equals("town") || root.equals("t")) && args.length == 3) {
			Town town = TownUtil.town(args[2]);
			if (town == null)
				return null;
			return switch (args[1].toLowerCase(Locale.ROOT)) {
				case "reslist" -> () -> TownMenu.residents(player, town, back);
				case "plots" -> () -> TownMenu.plots(player, town, back);
				case "spawn" -> () -> Action.of("town spawn " + town.getName() + " -ignore").confirm(EconomyUtil.spawnQuestion(player, town)).spawn().back(back).run(player);
				case "join" -> () -> {
					Resident me = ResidentUtil.resident(player);
					if (me == null)
						return;
					Action.of("town join " + town.getName())
						.check(() -> town.equals(me.getTownOrNull()))
						.ok(LanguageUtil.t("notown.join.ok", "You joined <name>.", "name", town.getName()))
						.back(back).then(() -> Hub.open(player, "towns", "mytown"))
						.run(player);
				};
				default -> null;
			};
		}
		if ((root.equals("nation") || root.equals("n")) && args.length == 2) {
			Nation nation = NationUtil.nation(args[1]);
			return nation == null ? null : () -> NationMenu.open(player, nation, back);
		}
		if ((root.equals("nation") || root.equals("n")) && args.length == 3) {
			Nation nation = NationUtil.nation(args[2]);
			if (nation == null)
				return null;
			Resident me = ResidentUtil.resident(player);
			boolean own = me != null && nation.equals(me.getNationOrNull());
			return switch (args[1].toLowerCase(Locale.ROOT)) {
				case "townlist" -> () -> NationMenu.towns(player, nation, back);
				case "allylist", "enemylist" -> () -> NationMenu.relations(player, nation, own, back);
				case "spawn" -> () -> Action.of("nation spawn " + nation.getName() + " -ignore").confirm(EconomyUtil.spawnQuestion(player, nation)).spawn().back(back).run(player);
				default -> null;
			};
		}
		return null;
	}
}
