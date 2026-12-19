package com.goosewaremc.guifortowny.gui.menu;

import com.palmergames.bukkit.towny.TownyFormatter;
import com.palmergames.bukkit.towny.TownySettings;
import com.palmergames.bukkit.towny.object.PlotGroup;
import com.palmergames.bukkit.towny.object.Resident;
import com.palmergames.bukkit.towny.object.Town;
import com.palmergames.bukkit.towny.object.TownBlock;
import com.palmergames.bukkit.towny.object.TownyPermission;
import com.palmergames.bukkit.towny.object.WorldCoord;
import com.goosewaremc.guifortowny.events.PlotScreenEvent;
import com.goosewaremc.guifortowny.gui.actions.Action;
import com.goosewaremc.guifortowny.gui.screentracker.ScreenTracker;
import com.goosewaremc.guifortowny.gui.components.PickerOptions;
import com.goosewaremc.guifortowny.gui.components.ScreenFactory;
import com.goosewaremc.guifortowny.utils.LanguageUtil;
import com.goosewaremc.guifortowny.gui.components.Screen;
import com.goosewaremc.guifortowny.utils.ResidentUtil;
import com.goosewaremc.guifortowny.utils.EconomyUtil;
import com.goosewaremc.guifortowny.utils.PermissionUtil;
import com.goosewaremc.guifortowny.utils.TextUtil;
import com.goosewaremc.guifortowny.utils.TextInputUtil;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;

/** The plot the player is standing on: info, buying and selling, type, rules, permissions, groups and districts. */
public final class PlotMenu {

	private static final List<String> TYPES = List.of("reset", "shop", "embassy", "arena", "wilds", "inn", "jail", "farm", "bank");

	private PlotMenu() {}

	public static void open(Player player, Runnable back) {
		TownBlock tb = WorldCoord.parseWorldCoord(player).getTownBlockOrNull();
		show(new Screen(title(tb)).back(back), player, () -> open(player, back));
	}

	private static Component title(TownBlock tb) {
		return tb == null
			? LanguageUtil.t("plot.wild.title", "<gold>Wilderness")
			: LanguageUtil.t("plot.title", "<gold>Plot in <town>", "town", TextUtil.nameOr(tb.getTownOrNull(), "?"));
	}

	/** Fills in and opens the screen for the plot the player is standing on (a normal screen, or the main view). */
	public static void show(Screen page, Player player, Runnable self) {
		Resident res = ResidentUtil.resident(player);
		if (res == null)
			return;
		WorldCoord here = WorldCoord.parseWorldCoord(player);
		TownBlock tb = here.getTownBlockOrNull();
		page.heading(title(tb));

		if (tb == null) {
			page.line(LanguageUtil.t("plot.wild.body", "Nobody has claimed this chunk (<x>, <z> in <world>).",
				"x", here.getX() * 16, "z", here.getZ() * 16, "world", here.getWorldName()));
			Town town = res.getTownOrNull();
			// Only when they apply: claiming for your town, or starting one if you have none.
			if (town != null && PermissionUtil.can(player, "town.claim.town"))
				page.button(LanguageUtil.t("plot.wild.claim", "<green>Claim for <town>", "town", town.getName()), (p, v) -> Action.of("town claim")
					.check(() -> town.hasTownBlock(here)).ok(LanguageUtil.t("town.claim.ok", "Chunk claimed.")).back(self).run(p));
			if (town != null && PermissionUtil.can(player, "town.claim.outpost"))
				page.button(LanguageUtil.t("town.claim.outpost", "<green>Claim an outpost here"), (p, v) -> Action.of("town claim outpost")
					.check(() -> town.hasTownBlock(here)).ok(LanguageUtil.t("town.claim.outpost.ok", "Outpost claimed.")).back(self).run(p));
			if (town == null && PermissionUtil.can(player, "town.new"))
				page.button(LanguageUtil.t("plot.wild.found", "<green>Create a town here"), (p, v) -> TownMenu.noTown(p, self));
			// Buttons other plugins add always go last.
			page.pluginButtons(new PlotScreenEvent(player, here, null));
			page.open(player);
			return;
		}

		Town town = tb.getTownOrNull();
		Resident owner = tb.getResidentOrNull();
		boolean mine = res.equals(owner);
		// Towny's own status screen (what /plot info shows in chat) goes at the top, as on the town page.
		StatusLinks.build(player, () -> PermissionUtil.can(player, "plot.perm")
			? TownyFormatter.getStatus(tb, player).getFormattedStatusScreen() : TextUtil.noPermission(), self, status -> {
			page.line(status);
			if (!page.inHub())
				page.bodyWidth(420);
			buttons(page, player, res, tb, town, owner, mine, self);
		});
	}

	private static void buttons(Screen page, Player player, Resident res, TownBlock tb, Town town, Resident owner, boolean mine, Runnable self) {
		// Fixed layout, two per row: buttons the player can't use are greyed out rather than removed.
		page.button(town != null ? LanguageUtil.t("plot.towninfo", "⌂ <town>", "town", town.getName()) : LanguageUtil.t("plot.towninfo.none", "⌂ No town"),
			town != null, (p, v) -> TownMenu.open(p, town, self));
		page.button(LanguageUtil.t("plot.setup", "✎ Type, name & limits"), PermissionUtil.canAny(player, "plot.set.reset", "plot.set.shop", "plot.set.embassy", "plot.set.arena", "plot.set.wilds", "plot.set.inn", "plot.set.jail", "plot.set.name"), (p, v) -> setup(p, tb, self));
		page.button(LanguageUtil.t("plot.rules", "⚖ Plot rules"), PermissionUtil.canAny(player, "plot.toggle.pvp", "plot.toggle.fire", "plot.toggle.explosion", "plot.toggle.mobs", "plot.asmayor"), (p, v) -> rules(p, tb, self));
		page.button(LanguageUtil.t("plot.perms", "⛏ Plot permissions"), PermissionUtil.can(player, "plot.set.perm"), (p, v) -> perms(p, tb, self));
		page.button(LanguageUtil.t("plot.trust", "✔ Trusted players (<n>)", "n", tb.getTrustedResidents().size()), PermissionUtil.can(player, "plot.trust"), (p, v) -> ManagedList.open(p, new ManagedList.Spec(
			LanguageUtil.t("plot.trust.title", "Trusted on this plot"), LanguageUtil.t("plot.trust.hint", "<gray>Trusted players can do anything on this plot."),
			() -> tb.getTrustedResidents().stream().map(Resident::getName).toList(),
			() -> PickerOptions.onlinePlayerOptions(p, r -> !tb.hasTrustedResident(r)), true,
			n -> "plot trust add " + n, n -> "plot trust remove " + n,
			n -> {
				Resident r = ResidentUtil.resident(n);
				return r != null && tb.hasTrustedResident(r);
			}, null), self));
		page.button(LanguageUtil.t("plot.groupbtn", "▦ Plot group"), PermissionUtil.canAny(player, "plot.group.add", "plot.group.remove", "plot.group.delete", "plot.group.rename", "plot.group.set",
			"plot.group.toggle", "plot.group.forsale", "plot.group.notforsale", "plot.group.trust", "plot.group.perm"), (p, v) -> group(p, tb, self));
		page.button(LanguageUtil.t("plot.districtbtn", "▦ District"), PermissionUtil.canAny(player, "plot.district.add", "plot.district.remove", "plot.district.delete", "plot.district.rename"), (p, v) -> district(p, tb, self));
		page.button(LanguageUtil.t("plot.clear", "<red>Clear blocks"), PermissionUtil.can(player, "plot.clear"), (p, v) -> ScreenFactory.confirm(LanguageUtil.t("plot.clear", "<red>Clear blocks"),
			LanguageUtil.t("plot.clear.q", "Remove the blocks the town has listed for clearing from this plot?"), self,
			() -> Action.of("plot clear").back(self).run(p)).open(p));
		page.button(LanguageUtil.t("plot.sell", "<red>Put up for sale"), PermissionUtil.can(player, "plot.forsale"), (p, v) -> ScreenFactory.amount(LanguageUtil.t("plot.sell", "<red>Put up for sale"), null,
			LanguageUtil.t("town.forsale.price", "Price"), tb.isForSale() ? tb.getPlotPrice() : null, false, self, (pl, price) -> Action.of("plot forsale " + TextInputUtil.num(price))
				.check(() -> tb.isForSale() && Math.abs(tb.getPlotPrice() - price) < 0.005)
				.ok(LanguageUtil.t("plot.sell.ok", "For sale for <price>.", "price", EconomyUtil.money(price))).back(self).run(pl)).open(p));
		// Only when they apply: buying, taking off sale, giving back, evicting, jail cells.
		boolean groupForSale = tb.hasPlotObjectGroup() && tb.getPlotObjectGroup().isForSale();
		if ((tb.isForSale() || groupForSale) && !mine && PermissionUtil.can(player, "plot.claim"))
			page.button(LanguageUtil.t("plot.buy", "<green>$ Buy this plot"), (p, v) -> Action.of("plot claim")
				.confirm(tb.hasPlotObjectGroup()
					? LanguageUtil.t("plot.buy.group.confirm", "Buy all <n> plots of <name> for <price>?", "n", tb.getPlotObjectGroup().getTownBlocks().size(),
						"name", tb.getPlotObjectGroup().getName(), "price", EconomyUtil.money(tb.getPlotObjectGroup().getPrice()))
					: tb.getPlotPrice() != 0 ? LanguageUtil.t("plot.buy.confirm", "Buy this plot for <price>?", "price", EconomyUtil.money(tb.getPlotPrice())) : null)
				.check(() -> res.equals(tb.getResidentOrNull())).ok(LanguageUtil.t("plot.buy.ok", "The plot is yours.")).back(self).run(p));
		if (tb.isForSale() && PermissionUtil.can(player, "plot.notforsale"))
			page.button(LanguageUtil.t("plot.nosell", "<green>$ Take off sale"), (p, v) -> Action.of("plot notforsale")
				.check(() -> !tb.isForSale()).ok(LanguageUtil.t("plot.nosell.ok", "No longer for sale.")).back(self).run(p));
		if (mine && PermissionUtil.can(player, "plot.unclaim"))
			page.button(LanguageUtil.t("plot.unclaim", "<red>Give the plot back"), (p, v) -> ScreenFactory.confirm(LanguageUtil.t("plot.unclaim", "<red>Give the plot back"),
				LanguageUtil.t("plot.unclaim.q", "Hand this plot back to the town?"), self, () -> Action.of("plot unclaim")
					.check(() -> !res.equals(tb.getResidentOrNull())).ok(LanguageUtil.t("plot.unclaim.ok", "The plot belongs to the town again.")).back(self).run(p)).open(p));
		if (owner != null && !mine && PermissionUtil.can(player, "plot.evict"))
			page.button(LanguageUtil.t("plot.evict", "<red>Evict the owner"), (p, v) -> ScreenFactory.confirm(LanguageUtil.t("plot.evict", "<red>Evict the owner"),
				LanguageUtil.t("plot.evict.q", "Take this plot away from <name>?", "name", owner.getName()), self, () -> Action.of("plot evict")
					.check(() -> !tb.hasResident()).ok(LanguageUtil.t("plot.evict.ok", "The owner was evicted.")).back(self).run(p)).open(p));
		if (tb.isJail() && PermissionUtil.can(player, "plot.jailcell"))
			page.button(LanguageUtil.t("plot.jailcell", "<red>Jail cells"), (p, v) -> new Screen(LanguageUtil.t("plot.jailcell", "<red>Jail cells"))
				.line(LanguageUtil.t("plot.jailcell.hint", "Stand where a cell should be and add it, or stand in one to remove it."))
				.button(LanguageUtil.t("plot.jailcell.add", "<green>Add a cell here"), (pl, vv) -> Action.of("plot jailcell add").back(self).run(pl))
				.button(LanguageUtil.t("plot.jailcell.remove", "<red>Remove the cell here"), (pl, vv) -> Action.of("plot jailcell remove").back(self).run(pl))
				.back(self).open(p));
		// Buttons other plugins add always go last.
		page.pluginButtons(new PlotScreenEvent(player, tb.getWorldCoord(), tb));
		page.open(player);
	}

	private static void setup(Player player, TownBlock tb, Runnable back) {
		Runnable self = () -> setup(player, tb, back);
		Screen page = new Screen(LanguageUtil.t("plot.setup.title", "<gold>Plot setup")).back(back);
		page.line(LanguageUtil.t("plot.setup.type", "Type: <white><type>", "type", tb.getTypeName()));
		page.button(LanguageUtil.t("plot.settype", "Change type"), (p, v) -> ScreenFactory.pick(LanguageUtil.t("plot.settype", "Change type"),
			LanguageUtil.t("plot.settype.hint", "<gray>'reset' makes it an ordinary plot again."), PickerOptions.stringOptions(TYPES), 0, null, self,
			(pl, type) -> Action.of("plot set " + type)
				.check(() -> type.equals("reset") ? tb.getTypeName().equalsIgnoreCase("default") || tb.getTypeName().equalsIgnoreCase("residential")
					: tb.getTypeName().equalsIgnoreCase(type) || tb.getTypeName().equalsIgnoreCase(type.equals("shop") ? "commercial" : type))
				.ok(LanguageUtil.t("plot.settype.ok", "Plot type changed.")).back(self).run(pl)).open(p));
		if (PermissionUtil.can(player, "plot.set.name"))
			Setting.text(page, player, "plot.set.name", LanguageUtil.t("plot.setname", "Plot name"), tb::getName, 64, false, "plot set name", "", self);
		page.button(LanguageUtil.t("plot.setoutpost", "Make this an outpost"), (p, v) -> Action.of("plot set outpost")
			.confirm(TownySettings.getOutpostCost() > 0 ? LanguageUtil.t("plot.setoutpost.confirm", "Make this an outpost for <price>?", "price", EconomyUtil.money(TownySettings.getOutpostCost())) : null)
			.check(tb::isOutpost).ok(LanguageUtil.t("plot.setoutpost.ok", "This plot is now an outpost.")).back(self).run(p));
		Component noLimit = LanguageUtil.t("plot.join.none", "none");
		page.button(LanguageUtil.t("plot.minjoin", "Min. days in town to buy: <white><n>", "n", tb.hasMinTownMembershipDays() ? tb.getMinTownMembershipDays() : noLimit),
			(p, v) -> joinDays(p, LanguageUtil.t("plot.minjoin.title", "Minimum days in town"), tb::getMinTownMembershipDays, "plot set minjoindays", self));
		page.button(LanguageUtil.t("plot.maxjoin", "Max. days in town to buy: <white><n>", "n", tb.hasMaxTownMembershipDays() ? tb.getMaxTownMembershipDays() : noLimit),
			(p, v) -> joinDays(p, LanguageUtil.t("plot.maxjoin.title", "Maximum days in town"), tb::getMaxTownMembershipDays, "plot set maxjoindays", self));
		page.open(player);
	}

	/** Asks for a number of days, or "clear", which Towny takes to remove the limit. Towny's value is -1 without a limit. */
	private static void joinDays(Player player, Component title, IntSupplier current, String command, Runnable back) {
		int now = current.getAsInt();
		ScreenFactory.text(title, LanguageUtil.t("plot.join.hint", "<gray>Enter a number of days, or \"clear\" to remove the limit."),
			LanguageUtil.t("plot.days", "Days"), now > 0 ? String.valueOf(now) : "", 20, back, (p, raw) -> {
				boolean clear = TextInputUtil.text(raw).equalsIgnoreCase("clear");
				Integer days = clear ? null : TextInputUtil.whole(raw);
				if (!clear && days == null)
					ScreenTracker.error(p, LanguageUtil.t("error.whole", "Please enter a whole number, like 5."), () -> joinDays(p, title, current, command, back));
				else
					Action.of(command + " " + (clear ? "clear" : days)).back(back).run(p);
			}).open(player);
	}

	private static void rules(Player player, TownBlock tb, Runnable back) {
		List<ScreenFactory.Toggle> toggles = new ArrayList<>();
		rule(toggles, player, "plot toggle ", "pvp", LanguageUtil.t("plot.rule.pvp", "PvP"), () -> tb.getPermissions().pvp);
		rule(toggles, player, "plot toggle ", "fire", LanguageUtil.t("plot.rule.fire", "Fire spread"), () -> tb.getPermissions().fire);
		rule(toggles, player, "plot toggle ", "explosion", LanguageUtil.t("plot.rule.explosion", "Explosions"), () -> tb.getPermissions().explosion);
		rule(toggles, player, "plot toggle ", "mobs", LanguageUtil.t("plot.rule.mobs", "Hostile mobs"), () -> tb.getPermissions().mobs);
		if (PermissionUtil.can(player, "plot.asmayor"))
			toggles.add(new ScreenFactory.Toggle(LanguageUtil.t("plot.rule.taxed", "Taxed"), tb::isTaxed, on -> "plot toggle taxed " + (on ? "on" : "off")));
		ScreenFactory.toggles(LanguageUtil.t("plot.rules.title", "<gold>Plot rules"), null, toggles, back, null).open(player);
	}

	/** Adds a rule if the player may change it. Towny checks the same node for one plot and for a whole group. */
	private static void rule(List<ScreenFactory.Toggle> toggles, Player player, String command, String word, Component label, BooleanSupplier state) {
		if (PermissionUtil.can(player, "plot.toggle." + word))
			toggles.add(new ScreenFactory.Toggle(label, state, on -> command + word + (on ? " on" : " off")));
	}

	private static void perms(Player player, TownBlock tb, Runnable back) {
		Runnable self = () -> perms(player, tb, back);
		String[] words = tb.hasResident() ? PermGrid.RESIDENT_WORDS : PermGrid.TOWN_WORDS;
		Screen page = new Screen(LanguageUtil.t("plot.perms.title", "<gold>Plot permissions")).back(back);
		page.line(LanguageUtil.t("plot.perms.body", "Who may build, break and use things on this plot."));
		page.button(LanguageUtil.t("plot.perms.edit", "Edit permissions"), (p, v) -> PermGrid.open(p, LanguageUtil.t("plot.perms.title", "<gold>Plot permissions"),
			tb::getPermissions, words, "plot set perm", self));
		page.button(LanguageUtil.t("plot.perms.reset", "<yellow>Reset to defaults"), (p, v) -> Action.of("plot set perm reset").back(self).run(p));
		page.button(LanguageUtil.t("plot.perms.players", "Per-player overrides (<n>)", "n", tb.getPermissionOverrides().size()), PermissionUtil.canAny(player, "plot.perm.add", "plot.perm.remove"), (p, v) -> ManagedList.open(p, new ManagedList.Spec(
			LanguageUtil.t("plot.perms.players.title", "Per-player overrides"),
			LanguageUtil.t("plot.perms.players.hint", "<gray>Players listed here get their own permissions on this plot. Use Towny's editor to fine-tune them."),
			() -> tb.getPermissionOverrides().keySet().stream().map(Resident::getName).toList(),
			() -> PickerOptions.onlinePlayerOptions(p, r -> tb.getPermissionOverride(r) == null), true,
			PermissionUtil.can(p, "plot.perm.add") ? n -> "plot perm add " + n : null,
			PermissionUtil.can(p, "plot.perm.remove") ? n -> "plot perm remove " + n : null,
			n -> {
				Resident r = ResidentUtil.resident(n);
				return r != null && tb.getPermissionOverride(r) != null;
			}, null), self));
		page.button(LanguageUtil.t("plot.perms.gui", "Towny's override editor"), PermissionUtil.can(player, "plot.perm.gui"), (p, v) -> Action.of("plot perm gui").closeGui().run(p));
		page.open(player);
	}

	private static void group(Player player, TownBlock tb, Runnable back) {
		Runnable self = () -> group(player, tb, back);
		Town town = tb.getTownOrNull();
		PlotGroup group = tb.hasPlotObjectGroup() ? tb.getPlotObjectGroup() : null;
		Screen page = new Screen(LanguageUtil.t("plot.group.title", "<gold>Plot group")).back(back);
		page.line(LanguageUtil.t("plot.group.body", "<gray>Plot groups let you sell, price and set up several plots as one."));
		if (group == null) {
			page.line(LanguageUtil.t("plot.group.none", "This plot isn't in a group."));
			page.button(LanguageUtil.t("plot.group.add", "<green>Add to a group"), PermissionUtil.can(player, "plot.group.add") && town != null, (p, v) -> ScreenFactory.pick(LanguageUtil.t("plot.group.add", "<green>Add to a group"),
					LanguageUtil.t("plot.group.add.hint", "<gray>Pick an existing group, or type a new name."),
					PickerOptions.stringOptions(town.getPlotGroups().stream().map(PlotGroup::getName).sorted(String.CASE_INSENSITIVE_ORDER).toList()), 0,
					LanguageUtil.t("plot.group.name", "Group name"), self, (pl, name) -> Action.of("plot group add " + name)
						.check(() -> tb.hasPlotObjectGroup() && tb.getPlotObjectGroup().getName().equalsIgnoreCase(name))
						.ok(LanguageUtil.t("plot.group.add.ok", "Plot added to <name>.", "name", name)).back(self).run(pl)).open(p));
			page.open(player);
			return;
		}
		page.line(LanguageUtil.t("plot.group.info", "Group: <white><name></white> • Plots: <white><n></white><sale>", "name", group.getName(),
			"n", group.getTownBlocks().size(), "sale", group.isForSale() ? LanguageUtil.t("plot.group.sale", " • <green>for sale <price>", "price", EconomyUtil.money(group.getPrice())) : Component.empty()));
		page.button(LanguageUtil.t("plot.group.remove", "Take this plot out"), PermissionUtil.can(player, "plot.group.remove"), (p, v) -> Action.of("plot group remove")
			.check(() -> !tb.hasPlotObjectGroup()).ok(LanguageUtil.t("plot.group.remove.ok", "Plot removed from the group.")).back(self).run(p));
		Setting.name(page, player, "plot.group.rename", LanguageUtil.t("plot.group.rename", "Rename group"), group::getName, "plot group rename", self);
		page.button(LanguageUtil.t("plot.group.settype", "Change type of all"), PermissionUtil.can(player, "plot.group.set"), (p, v) -> ScreenFactory.pick(LanguageUtil.t("plot.group.settype", "Change type of all"), null,
			PickerOptions.stringOptions(TYPES), 0, null, self, (pl, type) -> Action.of("plot group set " + type).back(self).run(pl)).open(p));
		page.button(LanguageUtil.t("plot.group.rules", "⚙ Rules for all"), PermissionUtil.can(player, "plot.group.toggle")
				&& PermissionUtil.canAny(player, "plot.toggle.pvp", "plot.toggle.fire", "plot.toggle.explosion", "plot.toggle.mobs"), (p, v) -> {
			List<ScreenFactory.Toggle> toggles = new ArrayList<>();
			TownyPermission gp = group.getPermissions();
			rule(toggles, p, "plot group toggle ", "pvp", LanguageUtil.t("plot.rule.pvp", "PvP"), () -> gp.pvp);
			rule(toggles, p, "plot group toggle ", "fire", LanguageUtil.t("plot.rule.fire", "Fire spread"), () -> gp.fire);
			rule(toggles, p, "plot group toggle ", "explosion", LanguageUtil.t("plot.rule.explosion", "Explosions"), () -> gp.explosion);
			rule(toggles, p, "plot group toggle ", "mobs", LanguageUtil.t("plot.rule.mobs", "Hostile mobs"), () -> gp.mobs);
			ScreenFactory.toggles(LanguageUtil.t("plot.group.rules", "⚙ Rules for all"), null, toggles, self, null).open(p);
			});
		page.button(LanguageUtil.t("plot.group.sell", "<red>Sell the whole group"), PermissionUtil.can(player, "plot.group.forsale"), (p, v) -> ScreenFactory.amount(LanguageUtil.t("plot.group.sell", "<red>Sell the whole group"), null,
			LanguageUtil.t("town.forsale.price", "Price"), group.isForSale() ? group.getPrice() : null, false, self,
			(pl, price) -> Action.of("plot group forsale " + TextInputUtil.num(price))
				.check(() -> group.isForSale() && Math.abs(group.getPrice() - price) < 0.005)
				.ok(LanguageUtil.t("plot.sell.ok", "For sale for <price>.", "price", EconomyUtil.money(price))).back(self).run(pl)).open(p));
		page.button(LanguageUtil.t("plot.group.trust", "✔ Trusted players"), PermissionUtil.can(player, "plot.group.trust"), (p, v) -> ManagedList.open(p, new ManagedList.Spec(
			LanguageUtil.t("plot.group.trust", "✔ Trusted players"), null,
			() -> group.getTrustedResidents().stream().map(Resident::getName).toList(),
			() -> PickerOptions.onlinePlayerOptions(p, r -> !group.hasTrustedResident(r)), true,
			n -> "plot group trust add " + n, n -> "plot group trust remove " + n,
			n -> {
				Resident r = ResidentUtil.resident(n);
				return r != null && group.hasTrustedResident(r);
			}, null), self));
		page.button(LanguageUtil.t("plot.group.perms", "Per-player overrides"), PermissionUtil.can(player, "plot.group.perm"), (p, v) -> ManagedList.open(p, new ManagedList.Spec(
				LanguageUtil.t("plot.perms.players.title", "Per-player overrides"), null,
				() -> group.getPermissionOverrides().keySet().stream().map(Resident::getName).toList(),
				() -> PickerOptions.onlinePlayerOptions(p, r -> !group.getPermissionOverrides().containsKey(r)), true,
				n -> "plot group perm add " + n, n -> "plot group perm remove " + n,
				n -> {
					Resident r = ResidentUtil.resident(n);
					return r != null && group.getPermissionOverrides().containsKey(r);
				}, null), self));
		page.button(LanguageUtil.t("plot.perms.gui", "Towny's override editor"), PermissionUtil.can(player, "plot.group.perm"), (p, v) -> Action.of("plot group perm gui").closeGui().run(p));
		page.button(LanguageUtil.t("plot.group.delete", "<red>Delete group"), PermissionUtil.can(player, "plot.group.delete"), (p, v) -> ScreenFactory.confirm(LanguageUtil.t("plot.group.delete", "<red>Delete group"),
			LanguageUtil.t("plot.group.delete.q", "Delete the group <name>? The plots stay, they just aren't grouped.", "name", group.getName()), self,
			() -> Action.of("plot group delete").check(() -> !tb.hasPlotObjectGroup())
				.ok(LanguageUtil.t("plot.group.delete.ok", "Group deleted.")).back(self).run(p)).open(p));
		// Only when it applies.
		if (group.isForSale() && PermissionUtil.can(player, "plot.group.notforsale"))
			page.button(LanguageUtil.t("plot.group.nosell", "<green>$ Take group off sale"), (p, v) -> Action.of("plot group notforsale")
				.check(() -> !group.isForSale()).ok(LanguageUtil.t("plot.nosell.ok", "No longer for sale.")).back(self).run(p));
		page.open(player);
	}

	private static void district(Player player, TownBlock tb, Runnable back) {
		Runnable self = () -> district(player, tb, back);
		Town town = tb.getTownOrNull();
		Screen page = new Screen(LanguageUtil.t("plot.district.title", "<gold>District")).back(back);
		page.line(LanguageUtil.t("plot.district.body", "<gray>Districts are named areas of your town."));
		if (!tb.hasDistrict()) {
			page.line(LanguageUtil.t("plot.district.none", "This plot isn't in a district."));
			page.button(LanguageUtil.t("plot.district.add", "<green>Add to a district"), PermissionUtil.can(player, "plot.district.add") && town != null, (p, v) -> ScreenFactory.pick(LanguageUtil.t("plot.district.add", "<green>Add to a district"),
					LanguageUtil.t("plot.district.add.hint", "<gray>Pick an existing district, or type a new name."),
					PickerOptions.stringOptions(town.getDistricts().stream().map(d -> d.getName()).sorted(String.CASE_INSENSITIVE_ORDER).toList()), 0,
					LanguageUtil.t("plot.district.name", "District name"), self, (pl, name) -> Action.of("plot district add " + name)
						.check(() -> tb.hasDistrict() && tb.getDistrict().getName().equalsIgnoreCase(name))
						.ok(LanguageUtil.t("plot.district.add.ok", "Plot added to <name>.", "name", name)).back(self).run(pl)).open(p));
			page.open(player);
			return;
		}
		var district = tb.getDistrict();
		page.line(LanguageUtil.t("plot.district.info", "District: <white><name></white> • Plots: <white><n>", "name", district.getName(), "n", district.getTownBlocks().size()));
		page.button(LanguageUtil.t("plot.district.remove", "Take this plot out"), PermissionUtil.can(player, "plot.district.remove"), (p, v) -> Action.of("plot district remove")
			.check(() -> !tb.hasDistrict()).ok(LanguageUtil.t("plot.district.remove.ok", "Plot removed from the district.")).back(self).run(p));
		Setting.name(page, player, "plot.district.rename", LanguageUtil.t("plot.district.rename", "Rename district"), district::getName, "plot district rename", self);
		page.button(LanguageUtil.t("plot.district.delete", "<red>Delete district"), PermissionUtil.can(player, "plot.district.delete"), (p, v) -> ScreenFactory.confirm(LanguageUtil.t("plot.district.delete", "<red>Delete district"),
			LanguageUtil.t("plot.district.delete.q", "Delete the district <name>?", "name", district.getName()), self,
			() -> Action.of("plot district delete").check(() -> !tb.hasDistrict())
				.ok(LanguageUtil.t("plot.district.delete.ok", "District deleted.")).back(self).run(p)).open(p));
		page.open(player);
	}
}
