package io.github.goosewaremc.guifortowny.menu;

import com.palmergames.bukkit.towny.TownyAPI;
import com.palmergames.bukkit.towny.TownyEconomyHandler;
import com.palmergames.bukkit.towny.TownyUniverse;
import com.palmergames.bukkit.towny.object.Government;
import com.palmergames.bukkit.towny.object.Nation;
import com.palmergames.bukkit.towny.object.Resident;
import com.palmergames.bukkit.towny.object.Town;
import com.palmergames.bukkit.towny.object.TownyObject;
import com.palmergames.bukkit.util.Colors;
import io.github.goosewaremc.guifortowny.ui.L;
import io.github.goosewaremc.guifortowny.ui.Pickers;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.text.SimpleDateFormat;
import java.util.Collection;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.function.Predicate;

/** Small helpers for reading Towny data and checking Towny permission nodes. */
public final class Tw {

	private Tw() {}

	/** Whole hours until a jailed resident is released (0 if not jailed or the time is up). */
	/** The line shown in place of something Towny wouldn't let this player see. */
	/** Longest town/nation name that still fits on a spawn button beside "➜ Spawn at ". */
	private static final int SPAWN_NAME_MAX = 14;

	/** "➜ Spawn at <name>", or "➜ Spawn at town/nation" when the name is too long for the button. */
	public static Component spawnAt(com.palmergames.bukkit.towny.object.Government government) {
		boolean town = government instanceof Town;
		String name = government.getName();
		if (name.length() <= SPAWN_NAME_MAX)
			return L.t(town ? "spawnat.town" : "spawnat.nation", "➜ Spawn at <name>", "name", name);
		return town ? L.t("spawnat.town.short", "➜ Spawn at town") : L.t("spawnat.nation.short", "➜ Spawn at nation");
	}

	/**
	 * Fires a screen event so other plugins can add buttons, then adds them to the bottom of the page. A button whose
	 * code throws is logged; it doesn't break the GUI.
	 */
	public static void pluginButtons(io.github.goosewaremc.guifortowny.ui.Page page, io.github.goosewaremc.guifortowny.api.event.ScreenEvent event) {
		Bukkit.getPluginManager().callEvent(event);
		for (var button : event.getButtons())
			page.button(button.label(), (p, v) -> {
				try {
					button.onClick().accept(p);
				} catch (Throwable t) {
					io.github.goosewaremc.guifortowny.GUIForTowny.get().getLogger().log(java.util.logging.Level.WARNING,
						"A button another plugin added to " + event.getEventName() + " failed", t);
				}
			});
	}

	/**
	 * Spawning (town, nation, outpost): if Towny lets the spawn go ahead the GUI closes (Towny's warm-up message goes
	 * to chat); if Towny refuses, its error is shown in the GUI.
	 */
	public static io.github.goosewaremc.guifortowny.action.Act spawn(Player player, String command, Runnable back) {
		return io.github.goosewaremc.guifortowny.action.Act.of(command).spawn().back(back);
	}

	public static Component noPermission() {
		return L.t("ui.noperm.view", "<red>You don't have permission to see this.");
	}

	/** A screen saying the player isn't allowed to see what they clicked. */
	public static void noPermission(Player player, Runnable back) {
		new io.github.goosewaremc.guifortowny.ui.Page(L.t("ui.noperm.title", "<gold>No permission")).line(noPermission()).back(back).open(player);
	}

	public static long jailHoursLeft(Resident resident) {
		Long unjail = resident.getUnjailTime();
		return unjail == null ? 0 : Math.max(0, java.util.concurrent.TimeUnit.MILLISECONDS.toHours(unjail - System.currentTimeMillis()));
	}

	/** Turns a line of Towny text (MiniMessage, legacy &/§ colour codes or hex) into a Component. */
	public static Component text(String towny) {
		return MiniMessage.miniMessage().deserialize(Colors.translateLegacyCharacters(Colors.translateLegacyHex(towny)));
	}

	public static @Nullable Resident resident(Player player) {
		return TownyAPI.getInstance().getResident(player);
	}

	/** True if the player has the Towny command node "towny.command.&lt;node&gt;". */
	public static boolean can(Player player, String node) {
		return player.hasPermission("towny.command." + node);
	}

	/** True if the player has any of the given command nodes. */
	public static boolean canAny(Player player, String... nodes) {
		for (String node : nodes)
			if (can(player, node))
				return true;
		return false;
	}

	public static boolean eco() {
		return TownyEconomyHandler.isActive();
	}

	public static String money(double amount) {
		return eco() ? TownyEconomyHandler.getFormattedBalance(amount) : String.valueOf(amount);
	}

	public static String balance(Government government) {
		try {
			return money(government.getAccount().getHoldingBalance());
		} catch (Exception e) {
			return "?";
		}
	}

	public static String balance(Resident resident) {
		try {
			return money(resident.getAccount().getHoldingBalance());
		} catch (Exception e) {
			return "?";
		}
	}

	public static double holding(Government government) {
		try {
			return government.getAccount().getHoldingBalance();
		} catch (Exception e) {
			return Double.NaN;
		}
	}

	public static String date(long millis) {
		return millis <= 0 ? "?" : new SimpleDateFormat("d MMM yyyy").format(new Date(millis));
	}

	public static Component yesNo(boolean value) {
		return value
			? L.t("ui.on", "<green>On")
			: L.t("ui.off", "<red>Off");
	}

	public static Component name(@Nullable TownyObject object) {
		return object == null ? L.t("ui.none", "<gray>none") : Component.text(object.getName(), NamedTextColor.WHITE);
	}

	public static String nameOr(@Nullable TownyObject object, String fallback) {
		return object == null ? fallback : object.getName();
	}

	public static boolean online(Resident resident) {
		Player player = resident.getPlayer();
		return player != null && player.isOnline();
	}

	public static @Nullable Town town(String name) {
		return TownyUniverse.getInstance().getTown(name);
	}

	public static @Nullable Nation nation(String name) {
		return TownyUniverse.getInstance().getNation(name);
	}

	public static @Nullable Resident resident(String name) {
		return TownyUniverse.getInstance().getResident(name);
	}

	// ---- Picker option lists ----

	public static List<Pickers.Option> residentOptions(Collection<Resident> residents) {
		return residents.stream()
			.sorted(Comparator.comparing((Resident r) -> !online(r)).thenComparing(Resident::getName, String.CASE_INSENSITIVE_ORDER))
			.map(r -> new Pickers.Option(r.getName(),
				Component.text(r.getName(), online(r) ? NamedTextColor.GREEN : NamedTextColor.GRAY), null))
			.toList();
	}

	public static List<Pickers.Option> onlinePlayerOptions(Player viewer, Predicate<Resident> filter) {
		return Bukkit.getOnlinePlayers().stream()
			.filter(p -> !p.equals(viewer) && viewer.canSee(p))
			.map(p -> TownyAPI.getInstance().getResident(p))
			.filter(r -> r != null && filter.test(r))
			.sorted(Comparator.comparing(Resident::getName, String.CASE_INSENSITIVE_ORDER))
			.map(r -> Pickers.Option.of(r.getName()))
			.toList();
	}

	public static List<Pickers.Option> townOptions(Predicate<Town> filter) {
		return TownyUniverse.getInstance().getTowns().stream()
			.filter(filter)
			.sorted(Comparator.comparing(Town::getName, String.CASE_INSENSITIVE_ORDER))
			.map(t -> Pickers.Option.of(t.getName()))
			.toList();
	}

	public static List<Pickers.Option> nationOptions(Predicate<Nation> filter) {
		return TownyUniverse.getInstance().getNations().stream()
			.filter(filter)
			.sorted(Comparator.comparing(Nation::getName, String.CASE_INSENSITIVE_ORDER))
			.map(n -> Pickers.Option.of(n.getName()))
			.toList();
	}

	public static List<Pickers.Option> stringOptions(Collection<String> values) {
		return values.stream().map(Pickers.Option::of).toList();
	}

	public static boolean sameName(@Nullable TownyObject object, String name) {
		return object != null && object.getName().equalsIgnoreCase(name);
	}
}
