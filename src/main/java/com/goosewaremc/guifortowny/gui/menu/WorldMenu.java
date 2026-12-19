package com.goosewaremc.guifortowny.gui.menu;

import com.goosewaremc.guifortowny.events.WorldScreenEvent;
import com.palmergames.bukkit.towny.TownyAPI;
import com.palmergames.bukkit.towny.TownyFormatter;
import com.palmergames.bukkit.towny.object.TownyWorld;
import com.palmergames.bukkit.towny.TownySettings;
import com.palmergames.bukkit.towny.object.Translator;
import com.palmergames.bukkit.towny.object.statusscreens.StatusScreen;
import com.palmergames.bukkit.towny.utils.TownyComponents;
import com.palmergames.bukkit.util.Colors;
import com.goosewaremc.guifortowny.gui.components.ScreenFactory;
import com.goosewaremc.guifortowny.utils.PermissionUtil;
import io.papermc.paper.registry.data.dialog.input.SingleOptionDialogInput;
import io.papermc.paper.registry.data.dialog.input.TextDialogInput;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import com.palmergames.bukkit.util.ItemLists;
import com.goosewaremc.guifortowny.gui.actions.Action;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import org.bukkit.Material;
import org.bukkit.entity.EntityType;
import org.jetbrains.annotations.Nullable;
import com.goosewaremc.guifortowny.utils.LanguageUtil;
import com.goosewaremc.guifortowny.gui.screentracker.ScreenTracker;
import com.goosewaremc.guifortowny.utils.TextInputUtil;
import com.goosewaremc.guifortowny.gui.components.Screen;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.function.BooleanSupplier;

/** The /townyworld command for the world the player is in. */
@SuppressWarnings("UnstableApiUsage")
public final class WorldMenu {

	private static final String[] TOGGLES = {"claimable", "usingtowny", "warallowed", "pvp", "forcepvp", "friendlyfire", "explosion",
		"forceexplosion", "fire", "forcefire", "townmobs", "worldmobs", "wildernessmobs", "revertunclaim", "revertentityexpl",
		"revertblockexpl", "plotcleardelete", "unclaimblockdelete", "unclaimentitydelete", "jailing"};

	private WorldMenu() {}

	public static void open(Player player, Runnable back) {
		show(new Screen(LanguageUtil.t("world.title", "<gold>World: <name>", "name", player.getWorld().getName())).back(back), player,
			() -> open(player, back));
	}

	/** Fills in and opens the settings for the player's current world (a normal screen, or the main view). */
	public static void show(Screen page, Player player, Runnable self) {
		show(page, player, TownyAPI.getInstance().getTownyWorld(player.getWorld()), player.getWorld().getName(), self);
	}

	/** Any world's screen, opened from the All Worlds list: the same as This World, for that world. */
	public static void open(Player player, TownyWorld world, Runnable back) {
		show(new Screen(LanguageUtil.t("world.title", "<gold>World: <name>", "name", world.getName())).back(back), player, world, world.getName(),
			() -> open(player, world, back));
	}

	private static void show(Screen page, Player player, @Nullable TownyWorld world, String name, Runnable self) {
		page.heading(LanguageUtil.t("world.title", "<gold>World: <name>", "name", name));
		if (world == null) {
			page.line(LanguageUtil.t("world.unknown", "<gray>Towny doesn't manage this world."));
			buttons(page, player, null, self);
			return;
		}
		// Towny's own status screen (what /townyworld shows in chat) goes at the top, as on the town page.
		StatusLinks.build(player, () -> status(world, player).getFormattedStatusScreen(), self, status -> {
			page.line(status);
			if (!page.inHub())
				page.bodyWidth(420);
			buttons(page, player, world, self);
		});
	}

	/**
	 * The start of a /townyworld command for this world: without a name for the world the player is in, as typed in
	 * chat, and with the name for any other. Null when Towny can't be pointed at the world by name (it's named
	 * after a /townyworld subcommand, which Towny reads first).
	 */
	private static @Nullable String base(Player player, TownyWorld world) {
		if (world.equals(TownyAPI.getInstance().getTownyWorld(player.getWorld())))
			return "townyworld";
		return List.of("list", "set", "toggle").contains(world.getName().toLowerCase(Locale.ROOT)) ? null : "townyworld " + world.getName();
	}

	/** Two columns, in pairs; reset sits alone below them. */
	private static void buttons(Screen page, Player player, @Nullable TownyWorld world, Runnable self) {
		String base = world == null ? null : base(player, world);
		List<ScreenFactory.Toggle> toggles = new ArrayList<>();
		if (base != null)
			for (String word : TOGGLES)
				if (PermissionUtil.can(player, "townyworld.toggle." + word))
					toggles.add(new ScreenFactory.Toggle(label(word), state(world, word), on -> base + " toggle " + word + (on ? " on" : " off")));
		boolean set = base != null && PermissionUtil.can(player, "townyworld.set");

		InfoMenu.time(page, player, self);
		page.button(LanguageUtil.t("world.setwild", "✎ Wilderness name"), set, (p, v) -> ScreenFactory.name(LanguageUtil.t("world.setwild.title", "Wilderness name"), null,
			LanguageUtil.t("world.setwild.label", "Name"), self, (pl, name) -> Action.of(base + " set wildname " + name)
				.check(() -> name.equalsIgnoreCase(world.getUnclaimedZoneName()))
				.ok(LanguageUtil.t("setting.renamed", "Renamed to <name>.", "name", name)).back(self).run(pl)).open(p));

		InfoMenu.prices(page, self);
		// The wilderness lists sit with the other lists; anyone can read them, saving needs /townyworld set.
		InfoMenu.lists(page, world, self,
			(pg, back) -> pg.button(LanguageUtil.t("world.wildignore", "▣ Wilderness ignored blocks"), (p, v) -> wildIgnore(p, world, base, set, back)),
			(pg, back) -> pg.button(LanguageUtil.t("world.wildregen", "♻ Wilderness regen. entities"), (p, v) -> wildRegen(p, world, base, set, back)));

		page.button(LanguageUtil.t("world.toggles", "⚖ World rules"), !toggles.isEmpty(), (p, v) -> ScreenFactory.toggles(LanguageUtil.t("world.toggles", "⚖ World rules"),
				LanguageUtil.t("world.toggles.hint", "<gray>These apply to <world>.", "world", world.getName()), toggles, self, null).open(p));
		page.button(LanguageUtil.t("world.wildperm", "⛏ Wilderness permissions"), set, (p, v) -> wildPerms(p, world, base, self));

		page.button(LanguageUtil.t("world.minadj", "⚙ Minimum adjacency"), set, (p, v) -> minAdjacency(p, world, base, self));
		InfoMenu.version(page, player, self);

		page.button(LanguageUtil.t("world.usedefault", "<red>Reset to config defaults"), set, (p, v) -> Action.of(base + " set usedefault")
			.confirm(LanguageUtil.t("world.usedefault", "<red>Reset to config defaults"),
				LanguageUtil.t("world.usedefault.confirm", "Restore <name>'s settings from the config?", "name", world.getName()))
			.back(self).run(p));
		// Buttons other plugins add always go last.
		if (world != null)
			page.pluginButtons(new WorldScreenEvent(player, world));
		page.open(player);
	}

	/** /townyworld set wildperm, as checkboxes: what anyone may do in the wilderness. */
	/** /townyworld set minadjacency: how many of the town's plots a new claim must touch. Towny allows -1 to 3. */
	private static void minAdjacency(Player player, TownyWorld world, String base, Runnable back) {
		int current = world.getMinAdjacentChunks();
		List<SingleOptionDialogInput.OptionEntry> options = new ArrayList<>();
		for (int n = -1; n <= 3; n++)
			options.add(SingleOptionDialogInput.OptionEntry.create(String.valueOf(n), switch (n) {
				case -1 -> LanguageUtil.t("world.minadj.off", "Off");
				case 0 -> LanguageUtil.t("world.minadj.0", "0: no adjacent plots needed");
				case 1 -> LanguageUtil.t("world.minadj.1", "1: must touch 1 of the town's plots");
				default -> LanguageUtil.t("world.minadj.n", "<n>: must touch <n> of the town's plots", "n", n);
			}, n == current));
		new Screen(LanguageUtil.t("world.minadj", "⚙ Minimum adjacency"))
			.line(LanguageUtil.t("world.minadj.hint", "<gray>How many of a town's plots a new claim must touch."))
			.input(DialogInput.singleOption("n", LanguageUtil.t("world.minadj.label", "Minimum adjacency"), options).build())
			.submitButton(LanguageUtil.t("ui.submit", "<green>Confirm"), (p, v) -> {
				String choice = v.getText("n");
				int n = choice == null ? current : Integer.parseInt(choice);
				Action.of(base + " set minadjacency " + n).check(() -> world.getMinAdjacentChunks() == n)
					.ok(LanguageUtil.t("world.minadj.ok", "Minimum adjacency is now <n>.", "n", n == -1 ? LanguageUtil.t("world.minadj.off", "Off") : Component.text(n)))
					.back(back).run(p);
			})
			.back(back)
			.open(player);
	}

	private static void wildPerms(Player player, TownyWorld world, String base, Runnable back) {
		String[] words = {"build", "destroy", "switch", "itemuse"};
		boolean[] now = {world.getUnclaimedZoneBuild(), world.getUnclaimedZoneDestroy(), world.getUnclaimedZoneSwitch(), world.getUnclaimedZoneItemUse()};
		Screen page = new Screen(LanguageUtil.t("world.wildperm.title", "<gold>Wilderness permissions")).back(back)
			.line(LanguageUtil.t("world.wildperm.body", "<gray>Tick what anyone may do in the wilderness of <world>.", "world", world.getName()));
		for (int i = 0; i < words.length; i++)
			page.input(DialogInput.bool(words[i], LanguageUtil.t("world.wildperm." + words[i], switch (words[i]) {
				case "build" -> "Build";
				case "destroy" -> "Destroy";
				case "switch" -> "Switch (doors, levers, chests...)";
				default -> "Item use";
			})).initial(now[i]).build());
		page.button(LanguageUtil.t("ui.save", "<green>Save changes"), (p, view) -> {
			boolean[] want = new boolean[words.length];
			List<String> on = new ArrayList<>();
			boolean changed = false;
			for (int i = 0; i < words.length; i++) {
				Boolean chosen = view.getBoolean(words[i]);
				want[i] = chosen != null && chosen;
				changed |= want[i] != now[i];
				if (want[i])
					on.add(words[i]);
			}
			if (!changed) {
				back.run();
				return;
			}
			// Towny needs at least one word; one that isn't a permission turns them all off.
			Action.of(base + " set wildperm " + (on.isEmpty() ? "none" : String.join(",", on)))
				.check(() -> world.getUnclaimedZoneBuild() == want[0] && world.getUnclaimedZoneDestroy() == want[1]
					&& world.getUnclaimedZoneSwitch() == want[2] && world.getUnclaimedZoneItemUse() == want[3])
				.ok(LanguageUtil.t("result.saved", "Settings saved."))
				.back(back)
				.run(p);
		});
		page.open(player);
	}

	/** /townyworld set wildignore: the whole list, filled in with what's set now, checked before it's sent. */
	private static void wildIgnore(Player player, TownyWorld world, @Nullable String base, boolean canSave, Runnable back) {
		nameList(player, LanguageUtil.t("world.wildignore.title", "Wilderness ignored blocks"),
			LanguageUtil.t("world.wildignore.body", "<gray>Blocks anyone may break in the wilderness of <world>, separated by spaces or commas. Edit the list and save.",
				"world", world.getName()),
			LanguageUtil.t("world.list.label", "Blocks"), n -> LanguageUtil.t("world.wildignore.unknown", "Not a block: <names>", "names", n),
			names(world.getUnclaimedZoneIgnoreMaterials().stream().map(m -> m.getKey().getKey())),
			n -> ItemLists.GROUPS.contains(n.toUpperCase(Locale.ROOT)) || !TownySettings.toMaterialSet(List.of(n)).isEmpty(),
			names -> {
				Set<Material> want = new HashSet<>(TownySettings.toMaterialSet(names));
				return Action.of(base + " set wildignore " + String.join(" ", names))
					.check(() -> new HashSet<>(world.getUnclaimedZoneIgnoreMaterials()).equals(want));
			}, canSave, back, () -> wildIgnore(player, world, base, canSave, back));
	}

	/** /townyworld set wildregen: which exploding entities have their wilderness damage repaired. */
	private static void wildRegen(Player player, TownyWorld world, @Nullable String base, boolean canSave, Runnable back) {
		nameList(player, LanguageUtil.t("world.wildregen.title", "Wilderness regen. entities"),
			LanguageUtil.t("world.wildregen.body", "<gray>When one of these explodes in the wilderness of <world>, Towny rebuilds the damage (if Repair wild mob explosions is on in World rules). Separate names with spaces or commas.",
				"world", world.getName()),
			LanguageUtil.t("world.list.label2", "Entities"), n -> LanguageUtil.t("world.wildregen.unknown", "Not an entity: <names>", "names", n),
			names(world.getPlotManagementWildRevertEntities().stream().map(e -> e.getKey().getKey())),
			n -> !TownySettings.toEntityTypeSet(List.of(n)).isEmpty(),
			names -> {
				Set<EntityType> want = new HashSet<>(TownySettings.toEntityTypeSet(names));
				return Action.of(base + " set wildregen " + String.join(",", names))
					.check(() -> new HashSet<>(world.getPlotManagementWildRevertEntities()).equals(want));
			}, canSave, back, () -> wildRegen(player, world, base, canSave, back));
	}

	private static String names(java.util.stream.Stream<String> names) {
		return names.sorted().collect(Collectors.joining(" "));
	}

	/**
	 * A form holding a whole list of names, filled in with the current list. Names Towny wouldn't recognise are
	 * shown back to the player before anything is sent; then the command runs and its result is read back.
	 */
	private static void nameList(Player player, Component title, Component body, Component label, Function<String, Component> unknownMessage, String current,
								 Predicate<String> known, Function<List<String>, Action> command, boolean canSave, Runnable back, Runnable again) {
		Screen page = new Screen(title).back(back).line(body).input(DialogInput.text("value", label).width(Screen.WIDE).maxLength(Math.max(8192, current.length()))
			.initial(current).multiline(TextDialogInput.MultilineOptions.create(6, 100)).build());
		page.button(LanguageUtil.t("ui.save", "<green>Save changes"), canSave, (p, view) -> {
			String raw = view.getText("value");
			// Split on spaces, commas and new lines before cleaning, so lines don't run together.
			List<String> names = Arrays.stream((raw == null ? "" : raw).split("[\\s,]+"))
				.map(TextInputUtil::text).filter(n -> !n.isEmpty()).toList();
			if (names.isEmpty()) {
				ScreenTracker.error(p, LanguageUtil.t("world.namelist.empty", "Enter at least one name. To go back to the config's list, use Reset to config defaults."), again);
				return;
			}
			List<String> unknown = names.stream().filter(known.negate()).toList();
			if (!unknown.isEmpty()) {
				ScreenTracker.error(p, unknownMessage.apply(String.join(", ", unknown)), again);
				return;
			}
			command.apply(names).ok(LanguageUtil.t("result.saved", "Settings saved.")).back(back).run(p);
		});
		page.open(player);
	}

	/**
	 * Towny's status screen for the world, tidied for the GUI: the pointers to chat commands go (the lists are a
	 * button here), and the world rules Towny's screen leaves out are added, so every rule and wilderness
	 * permission can be read.
	 */
	private static StatusScreen status(TownyWorld world, Player player) {
		StatusScreen screen = TownyFormatter.getStatus(world, player);
		if (!world.isUsingTowny())
			return screen;
		Translator tr = Translator.locale(player);
		screen.replaceComponent("plot_clear", TownyComponents.miniMessage(TownyFormatter.colourKeyValue(tr.of("status_plot_clear_deletion"),
			world.isUsingPlotManagementMayorDelete() ? tr.of("status_on") : tr.of("status_off"))));
		screen.removeStatusComponent("perms2");
		// Label the wilderness lines like the rest: "Wilderness Name: X" and "Wilderness Permissions: X".
		screen.replaceComponent("wilderness", TownyComponents.miniMessage("\n" + TownyFormatter.colourKeyValue(
			plain(LanguageUtil.t("world.status.wildname", "Wilderness Name")), Colors.GREEN + world.getFormattedUnclaimedZoneName())));
		screen.replaceComponent("perms1", TownyComponents.miniMessage(TownyFormatter.colourKeyValue(
			plain(LanguageUtil.t("world.status.wildperms", "Wilderness Permissions")),
			perm(world.getUnclaimedZoneBuild(), tr.of("build")) + Colors.DARK_GRAY + ", " + perm(world.getUnclaimedZoneDestroy(), tr.of("destroy"))
				+ Colors.DARK_GRAY + ", " + perm(world.getUnclaimedZoneSwitch(), tr.of("switch")) + Colors.DARK_GRAY + ", "
				+ perm(world.getUnclaimedZoneItemUse(), tr.of("item_use")))));
		// Rebuild in order, adding the missing rules next to their neighbours.
		java.util.Map<String, Component> parts = new java.util.LinkedHashMap<>();
		for (String key : screen.getComponentKeys())
			parts.put(key, screen.getComponentOrNull(key));
		for (String key : parts.keySet())
			screen.removeStatusComponent(key);
		parts.forEach((key, part) -> {
			if (key.equals("pvp"))
				screen.addComponentOf("gft_pvp", rule(tr, "world.status.pvp", "PvP", world.isPVP()));
			screen.addComponentOf(key, part);
			if (key.equals("plot_clear"))
				screen.addComponentOf("gft_unclaim_delete", rule(tr, "world.status.unclaimblocks", "Unclaim Block Delete", world.isUsingPlotManagementDelete())
					+ tr.of("status_splitter") + rule(tr, "world.status.unclaimentities", "Unclaim Entity Delete", world.isDeletingEntitiesOnUnclaim()));
		});
		return screen;
	}

	private static String rule(Translator tr, String key, String label, boolean on) {
		return TownyFormatter.colourKeyValue(plain(LanguageUtil.t(key, label)), on ? tr.of("status_on") : tr.of("status_off"));
	}

	/** A wilderness permission, green when allowed and red when not. */
	private static String perm(boolean allowed, String name) {
		return (allowed ? Colors.GREEN : Colors.RED) + name;
	}

	private static String plain(Component text) {
		return PlainTextComponentSerializer.plainText().serialize(text);
	}

	/** Fills in and opens the list of every world (a normal screen, or the main view's All Worlds tab). */
	public static void allWorlds(Screen page, Player player, Runnable self) {
		WorldList.show(page, player, self);
	}

	private static Component label(String word) {
		return LanguageUtil.t("world.toggle." + word, switch (word) {
			case "claimable" -> "Land can be claimed";
			case "usingtowny" -> "Towny is active";
			case "warallowed" -> "War allowed";
			case "pvp" -> "PvP";
			case "forcepvp" -> "Force PvP everywhere";
			case "friendlyfire" -> "Friendly fire";
			case "explosion" -> "Explosions";
			case "forceexplosion" -> "Force explosions everywhere";
			case "fire" -> "Fire spread";
			case "forcefire" -> "Force fire everywhere";
			case "townmobs" -> "Force hostile mobs in towns";
			case "worldmobs" -> "Hostile mobs in the world";
			case "wildernessmobs" -> "Hostile mobs in the wilderness";
			case "revertunclaim" -> "Restore land when unclaimed";
			case "revertentityexpl" -> "Repair wild mob explosions";
			case "revertblockexpl" -> "Repair wild block explosions";
			case "plotcleardelete" -> "Allow plot clearing";
			case "unclaimblockdelete" -> "Delete listed blocks on unclaim";
			case "unclaimentitydelete" -> "Delete listed entities on unclaim";
			default -> "Jailing";
		});
	}

	private static BooleanSupplier state(TownyWorld w, String word) {
		return switch (word) {
			case "claimable" -> w::isClaimable;
			case "usingtowny" -> w::isUsingTowny;
			case "warallowed" -> w::isWarAllowed;
			case "pvp" -> w::isPVP;
			case "forcepvp" -> w::isForcePVP;
			case "friendlyfire" -> w::isFriendlyFireEnabled;
			case "explosion" -> w::isExpl;
			case "forceexplosion" -> w::isForceExpl;
			case "fire" -> w::isFire;
			case "forcefire" -> w::isForceFire;
			case "townmobs" -> w::isForceTownMobs;
			case "worldmobs" -> w::hasWorldMobs;
			case "wildernessmobs" -> w::hasWildernessMobs;
			case "revertunclaim" -> w::isUsingPlotManagementRevert;
			case "revertentityexpl" -> w::isUsingPlotManagementWildEntityRevert;
			case "revertblockexpl" -> w::isUsingPlotManagementWildBlockRevert;
			case "plotcleardelete" -> w::isUsingPlotManagementMayorDelete;
			case "unclaimblockdelete" -> w::isUsingPlotManagementDelete;
			case "unclaimentitydelete" -> w::isDeletingEntitiesOnUnclaim;
			default -> w::isJailingEnabled;
		};
	}
}
