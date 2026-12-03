package io.github.goosewaremc.guifortowny.menu;

import com.palmergames.bukkit.towny.TownyFormatter;
import com.palmergames.bukkit.towny.TownySettings;
import com.palmergames.bukkit.towny.object.PlotGroup;
import com.palmergames.bukkit.towny.object.Resident;
import com.palmergames.bukkit.towny.object.Town;
import com.palmergames.bukkit.towny.object.TownBlock;
import com.palmergames.bukkit.towny.object.TownyPermission;
import com.palmergames.bukkit.towny.object.WorldCoord;
import io.github.goosewaremc.guifortowny.action.Act;
import io.github.goosewaremc.guifortowny.ui.Args;
import io.github.goosewaremc.guifortowny.ui.Forms;
import io.github.goosewaremc.guifortowny.ui.L;
import io.github.goosewaremc.guifortowny.ui.Page;
import io.github.goosewaremc.guifortowny.ui.Pickers;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

/** The plot the player is standing on: info, buying and selling, type, rules, permissions, groups and districts. */
public final class PlotMenu {

	private static final List<String> TYPES = List.of("reset", "shop", "embassy", "arena", "wilds", "inn", "jail", "farm", "bank");

	private PlotMenu() {}

	public static void open(Player player, Runnable back) {
		TownBlock tb = WorldCoord.parseWorldCoord(player).getTownBlockOrNull();
		show(new Page(title(tb)).back(back), player, () -> open(player, back));
	}

	private static Component title(TownBlock tb) {
		return tb == null
			? L.t("plot.wild.title", "<gold>Wilderness")
			: L.t("plot.title", "<gold>Plot in <town>", "town", Tw.nameOr(tb.getTownOrNull(), "?"));
	}

	/** Fills in and opens the screen for the plot the player is standing on (a normal screen, or the main view). */
	public static void show(Page page, Player player, Runnable self) {
		Resident res = Tw.resident(player);
		if (res == null)
			return;
		WorldCoord here = WorldCoord.parseWorldCoord(player);
		TownBlock tb = here.getTownBlockOrNull();
		page.heading(title(tb));

		if (tb == null) {
			page.line(L.t("plot.wild.body", "Nobody has claimed this chunk (<x>, <z> in <world>).",
				"x", here.getX() * 16, "z", here.getZ() * 16, "world", here.getWorldName()));
			Town town = res.getTownOrNull();
			// Only when they apply: claiming for your town, or starting one if you have none.
			if (town != null && Tw.can(player, "town.claim.town"))
				page.button(L.t("plot.wild.claim", "<green>Claim for <town>", "town", town.getName()), (p, v) -> Act.of("town claim")
					.check(() -> town.hasTownBlock(here)).ok(L.t("town.claim.ok", "Chunk claimed.")).back(self).run(p));
			if (town != null && Tw.can(player, "town.claim.outpost"))
				page.button(L.t("town.claim.outpost", "<green>Claim an outpost here"), (p, v) -> Act.of("town claim outpost")
					.check(() -> town.hasTownBlock(here)).ok(L.t("town.claim.outpost.ok", "Outpost claimed.")).back(self).run(p));
			if (town == null && Tw.can(player, "town.new"))
				page.button(L.t("plot.wild.found", "<green>Create a town here"), (p, v) -> TownMenu.noTown(p, self));
			page.open(player);
			return;
		}

		Town town = tb.getTownOrNull();
		Resident owner = tb.getResidentOrNull();
		boolean mine = res.equals(owner);
		// Towny's own status screen (what /plot info shows in chat) goes at the top, as on the town page.
		StatusLinks.build(player, () -> Tw.can(player, "plot.perm")
			? TownyFormatter.getStatus(tb, player).getFormattedStatusScreen() : Tw.noPermission(), self, status -> {
			page.line(status);
			if (!page.inHub())
				page.bodyWidth(420);
			buttons(page, player, res, tb, town, owner, mine, self);
		});
	}

	private static void buttons(Page page, Player player, Resident res, TownBlock tb, Town town, Resident owner, boolean mine, Runnable self) {
		// Fixed layout, two per row: buttons the player can't use are greyed out rather than removed.
		page.button(town != null ? L.t("plot.towninfo", "⌂ <town>", "town", town.getName()) : L.t("plot.towninfo.none", "⌂ No town"),
			town != null, (p, v) -> TownMenu.open(p, town, self));
		page.button(L.t("plot.setup", "✎ Type, name & limits"), Tw.canAny(player, "plot.set.reset", "plot.set.shop", "plot.set.embassy", "plot.set.arena", "plot.set.wilds", "plot.set.inn", "plot.set.jail", "plot.set.name"), (p, v) -> setup(p, tb, self));
		page.button(L.t("plot.rules", "⚖ Plot rules"), Tw.canAny(player, "plot.toggle.pvp", "plot.toggle.fire", "plot.toggle.explosion", "plot.toggle.mobs"), (p, v) -> rules(p, tb, self));
		page.button(L.t("plot.perms", "⛏ Plot permissions"), Tw.can(player, "plot.set.perm"), (p, v) -> perms(p, tb, self));
		page.button(L.t("plot.trust", "✔ Trusted players (<n>)", "n", tb.getTrustedResidents().size()), Tw.can(player, "plot.trust"), (p, v) -> ManagedList.open(p, new ManagedList.Spec(
			L.t("plot.trust.title", "Trusted on this plot"), L.t("plot.trust.hint", "<gray>Trusted players can do anything on this plot."),
			() -> tb.getTrustedResidents().stream().map(Resident::getName).toList(),
			() -> Tw.onlinePlayerOptions(p, r -> !tb.hasTrustedResident(r)), true,
			n -> "plot trust add " + n, n -> "plot trust remove " + n,
			n -> {
				Resident r = Tw.resident(n);
				return r != null && tb.hasTrustedResident(r);
			}, null), self));
		page.button(L.t("plot.groupbtn", "▦ Plot group"), Tw.canAny(player, "plot.group.add", "plot.group.remove", "plot.group.delete", "plot.group.rename", "plot.group.set",
			"plot.group.toggle", "plot.group.forsale", "plot.group.notforsale", "plot.group.trust", "plot.group.perm"), (p, v) -> group(p, tb, self));
		page.button(L.t("plot.districtbtn", "▦ District"), Tw.canAny(player, "plot.district.add", "plot.district.remove", "plot.district.delete", "plot.district.rename"), (p, v) -> district(p, tb, self));
		page.button(L.t("plot.clear", "<red>Clear blocks"), Tw.can(player, "plot.clear"), (p, v) -> Forms.confirm(p, L.t("plot.clear", "<red>Clear blocks"),
			L.t("plot.clear.q", "Remove the blocks the town has listed for clearing from this plot?"), self,
			() -> Act.of("plot clear").back(self).run(p)));
		page.button(L.t("plot.sell", "<red>Put up for sale"), Tw.can(player, "plot.forsale"), (p, v) -> Forms.amount(p, L.t("plot.sell", "<red>Put up for sale"), null,
			L.t("town.forsale.price", "Price"), tb.isForSale() ? tb.getPlotPrice() : null, false, self, (pl, price) -> Act.of("plot forsale " + Args.num(price))
				.check(() -> tb.isForSale() && Math.abs(tb.getPlotPrice() - price) < 0.005)
				.ok(L.t("plot.sell.ok", "For sale for <price>.", "price", Tw.money(price))).back(self).run(pl)));
		// Only when they apply: buying, taking off sale, giving back, evicting, jail cells.
		if (tb.isForSale() && !mine && Tw.can(player, "plot.claim"))
			page.button(L.t("plot.buy", "<green>$ Buy this plot"), (p, v) -> Act.of("plot claim")
				.confirm(tb.hasPlotObjectGroup()
					? L.t("plot.buy.group.confirm", "Buy all <n> plots of <name> for <price>?", "n", tb.getPlotObjectGroup().getTownBlocks().size(),
						"name", tb.getPlotObjectGroup().getName(), "price", Tw.money(tb.getPlotObjectGroup().getPrice()))
					: tb.getPlotPrice() != 0 ? L.t("plot.buy.confirm", "Buy this plot for <price>?", "price", Tw.money(tb.getPlotPrice())) : null)
				.check(() -> res.equals(tb.getResidentOrNull())).ok(L.t("plot.buy.ok", "The plot is yours.")).back(self).run(p));
		if (tb.isForSale() && Tw.can(player, "plot.notforsale"))
			page.button(L.t("plot.nosell", "<green>$ Take off sale"), (p, v) -> Act.of("plot notforsale")
				.check(() -> !tb.isForSale()).ok(L.t("plot.nosell.ok", "No longer for sale.")).back(self).run(p));
		if (mine && Tw.can(player, "plot.unclaim"))
			page.button(L.t("plot.unclaim", "<red>Give the plot back"), (p, v) -> Forms.confirm(p, L.t("plot.unclaim", "<red>Give the plot back"),
				L.t("plot.unclaim.q", "Hand this plot back to the town?"), self, () -> Act.of("plot unclaim")
					.check(() -> !res.equals(tb.getResidentOrNull())).ok(L.t("plot.unclaim.ok", "The plot belongs to the town again.")).back(self).run(p)));
		if (owner != null && !mine && Tw.can(player, "plot.evict"))
			page.button(L.t("plot.evict", "<red>Evict the owner"), (p, v) -> Forms.confirm(p, L.t("plot.evict", "<red>Evict the owner"),
				L.t("plot.evict.q", "Take this plot away from <name>?", "name", owner.getName()), self, () -> Act.of("plot evict")
					.check(() -> !tb.hasResident()).ok(L.t("plot.evict.ok", "The owner was evicted.")).back(self).run(p)));
		if (tb.isJail() && Tw.can(player, "plot.jailcell"))
			page.button(L.t("plot.jailcell", "<red>Jail cells"), (p, v) -> new Page(L.t("plot.jailcell", "<red>Jail cells"))
				.line(L.t("plot.jailcell.hint", "Stand where a cell should be and add it, or stand in one to remove it."))
				.button(L.t("plot.jailcell.add", "<green>Add a cell here"), (pl, vv) -> Act.of("plot jailcell add").back(self).run(pl))
				.button(L.t("plot.jailcell.remove", "<red>Remove the cell here"), (pl, vv) -> Act.of("plot jailcell remove").back(self).run(pl))
				.back(self).open(p));
		page.open(player);
	}

	private static void setup(Player player, TownBlock tb, Runnable back) {
		Runnable self = () -> setup(player, tb, back);
		Page page = new Page(L.t("plot.setup.title", "<gold>Plot setup")).back(back);
		page.line(L.t("plot.setup.type", "Type: <white><type>", "type", tb.getTypeName()));
		page.button(L.t("plot.settype", "Change type"), (p, v) -> Pickers.pick(p, L.t("plot.settype", "Change type"),
			L.t("plot.settype.hint", "<gray>'reset' makes it an ordinary plot again."), Tw.stringOptions(TYPES), 0, null, self,
			(pl, type) -> Act.of("plot set " + type)
				.check(() -> type.equals("reset") ? tb.getTypeName().equalsIgnoreCase("default") || tb.getTypeName().equalsIgnoreCase("residential")
					: tb.getTypeName().equalsIgnoreCase(type) || tb.getTypeName().equalsIgnoreCase(type.equals("shop") ? "commercial" : type))
				.ok(L.t("plot.settype.ok", "Plot type changed.")).back(self).run(pl)));
		if (Tw.can(player, "plot.set.name"))
			Setting.text(page, player, "plot.set.name", L.t("plot.setname", "Plot name"), tb::getName, 64, false, "plot set name", "", self);
		page.button(L.t("plot.setoutpost", "Make this an outpost"), (p, v) -> Act.of("plot set outpost")
			.confirm(TownySettings.getOutpostCost() > 0 ? L.t("plot.setoutpost.confirm", "Make this an outpost for <price>?", "price", Tw.money(TownySettings.getOutpostCost())) : null)
			.check(tb::isOutpost).ok(L.t("plot.setoutpost.ok", "This plot is now an outpost.")).back(self).run(p));
		page.button(L.t("plot.minjoin", "Min. days in town to buy: <white><n>", "n", tb.getMinTownMembershipDays()), (p, v) -> Forms.amount(p,
			L.t("plot.minjoin.title", "Minimum days in town"), L.t("plot.join.hint", "<gray>0 means no limit."), L.t("plot.days", "Days"),
			(double) Math.max(0, tb.getMinTownMembershipDays()), true, self, (pl, n) -> Act.of("plot set minjoindays " + Args.num(n))
				.check(() -> tb.getMinTownMembershipDays() == n.intValue() || (n == 0 && !tb.hasMinTownMembershipDays()))
				.ok(L.t("setting.done", "Done.")).back(self).run(pl)));
		page.button(L.t("plot.maxjoin", "Max. days in town to buy: <white><n>", "n", tb.getMaxTownMembershipDays()), (p, v) -> Forms.amount(p,
			L.t("plot.maxjoin.title", "Maximum days in town"), L.t("plot.join.hint", "<gray>0 means no limit."), L.t("plot.days", "Days"),
			(double) Math.max(0, tb.getMaxTownMembershipDays()), true, self, (pl, n) -> Act.of("plot set maxjoindays " + Args.num(n))
				.check(() -> tb.getMaxTownMembershipDays() == n.intValue() || (n == 0 && !tb.hasMaxTownMembershipDays()))
				.ok(L.t("setting.done", "Done.")).back(self).run(pl)));
		page.open(player);
	}

	private static void rules(Player player, TownBlock tb, Runnable back) {
		List<Forms.Toggle> toggles = new ArrayList<>();
		rule(toggles, player, "pvp", L.t("plot.rule.pvp", "PvP"), () -> tb.getPermissions().pvp);
		rule(toggles, player, "fire", L.t("plot.rule.fire", "Fire spread"), () -> tb.getPermissions().fire);
		rule(toggles, player, "explosion", L.t("plot.rule.explosion", "Explosions"), () -> tb.getPermissions().explosion);
		rule(toggles, player, "mobs", L.t("plot.rule.mobs", "Hostile mobs"), () -> tb.getPermissions().mobs);
		toggles.add(new Forms.Toggle(L.t("plot.rule.taxed", "Taxed"), tb::isTaxed, on -> "plot toggle taxed " + (on ? "on" : "off")));
		Forms.toggles(player, L.t("plot.rules.title", "<gold>Plot rules"), null, toggles, back, null);
	}

	private static void rule(List<Forms.Toggle> toggles, Player player, String word, Component label, BooleanSupplier state) {
		if (Tw.can(player, "plot.toggle." + word))
			toggles.add(new Forms.Toggle(label, state, on -> "plot toggle " + word + (on ? " on" : " off")));
	}

	private static void perms(Player player, TownBlock tb, Runnable back) {
		Runnable self = () -> perms(player, tb, back);
		String[] words = tb.hasResident() ? PermGrid.RESIDENT_WORDS : PermGrid.TOWN_WORDS;
		Page page = new Page(L.t("plot.perms.title", "<gold>Plot permissions")).back(back);
		page.line(L.t("plot.perms.body", "Who may build, break and use things on this plot."));
		page.button(L.t("plot.perms.edit", "Edit permissions"), (p, v) -> PermGrid.open(p, L.t("plot.perms.title", "<gold>Plot permissions"),
			tb::getPermissions, words, "plot set perm", self));
		page.button(L.t("plot.perms.reset", "<yellow>Reset to defaults"), (p, v) -> Act.of("plot set perm reset").back(self).run(p));
		page.button(L.t("plot.perms.players", "Per-player overrides (<n>)", "n", tb.getPermissionOverrides().size()), Tw.canAny(player, "plot.perm.add", "plot.perm.remove"), (p, v) -> ManagedList.open(p, new ManagedList.Spec(
			L.t("plot.perms.players.title", "Per-player overrides"),
			L.t("plot.perms.players.hint", "<gray>Players listed here get their own permissions on this plot. Use Towny's editor to fine-tune them."),
			() -> tb.getPermissionOverrides().keySet().stream().map(Resident::getName).toList(),
			() -> Tw.onlinePlayerOptions(p, r -> tb.getPermissionOverride(r) == null), true,
			Tw.can(p, "plot.perm.add") ? n -> "plot perm add " + n : null,
			Tw.can(p, "plot.perm.remove") ? n -> "plot perm remove " + n : null,
			n -> {
				Resident r = Tw.resident(n);
				return r != null && tb.getPermissionOverride(r) != null;
			}, null), self));
		page.button(L.t("plot.perms.gui", "Towny's override editor"), Tw.can(player, "plot.perm.gui"), (p, v) -> Act.of("plot perm gui").closeGui().run(p));
		page.open(player);
	}

	private static void group(Player player, TownBlock tb, Runnable back) {
		Runnable self = () -> group(player, tb, back);
		Town town = tb.getTownOrNull();
		PlotGroup group = tb.hasPlotObjectGroup() ? tb.getPlotObjectGroup() : null;
		Page page = new Page(L.t("plot.group.title", "<gold>Plot group")).back(back);
		page.line(L.t("plot.group.body", "<gray>Plot groups let you sell, price and set up several plots as one."));
		if (group == null) {
			page.line(L.t("plot.group.none", "This plot isn't in a group."));
			page.button(L.t("plot.group.add", "<green>Add to a group"), Tw.can(player, "plot.group.add") && town != null, (p, v) -> Pickers.pick(p, L.t("plot.group.add", "<green>Add to a group"),
					L.t("plot.group.add.hint", "<gray>Pick an existing group, or type a new name."),
					Tw.stringOptions(town.getPlotGroups().stream().map(PlotGroup::getName).sorted(String.CASE_INSENSITIVE_ORDER).toList()), 0,
					L.t("plot.group.name", "Group name"), self, (pl, name) -> Act.of("plot group add " + name)
						.check(() -> tb.hasPlotObjectGroup() && tb.getPlotObjectGroup().getName().equalsIgnoreCase(name))
						.ok(L.t("plot.group.add.ok", "Plot added to <name>.", "name", name)).back(self).run(pl)));
			page.open(player);
			return;
		}
		page.line(L.t("plot.group.info", "Group: <white><name></white> • Plots: <white><n></white><sale>", "name", group.getName(),
			"n", group.getTownBlocks().size(), "sale", group.isForSale() ? L.t("plot.group.sale", " • <green>for sale <price>", "price", Tw.money(group.getPrice())) : Component.empty()));
		page.button(L.t("plot.group.remove", "Take this plot out"), Tw.can(player, "plot.group.remove"), (p, v) -> Act.of("plot group remove")
			.check(() -> !tb.hasPlotObjectGroup()).ok(L.t("plot.group.remove.ok", "Plot removed from the group.")).back(self).run(p));
		Setting.name(page, player, "plot.group.rename", L.t("plot.group.rename", "Rename group"), group::getName, "plot group rename", self);
		page.button(L.t("plot.group.settype", "Change type of all"), Tw.can(player, "plot.group.set"), (p, v) -> Pickers.pick(p, L.t("plot.group.settype", "Change type of all"), null,
			Tw.stringOptions(TYPES), 0, null, self, (pl, type) -> Act.of("plot group set " + type).back(self).run(pl)));
		page.button(L.t("plot.group.rules", "⚙ Rules for all"), Tw.can(player, "plot.group.toggle"), (p, v) -> {
			List<Forms.Toggle> toggles = new ArrayList<>();
			TownyPermission gp = group.getPermissions();
			toggles.add(new Forms.Toggle(L.t("plot.rule.pvp", "PvP"), () -> gp.pvp, on -> "plot group toggle pvp " + (on ? "on" : "off")));
			toggles.add(new Forms.Toggle(L.t("plot.rule.fire", "Fire spread"), () -> gp.fire, on -> "plot group toggle fire " + (on ? "on" : "off")));
			toggles.add(new Forms.Toggle(L.t("plot.rule.explosion", "Explosions"), () -> gp.explosion, on -> "plot group toggle explosion " + (on ? "on" : "off")));
			toggles.add(new Forms.Toggle(L.t("plot.rule.mobs", "Hostile mobs"), () -> gp.mobs, on -> "plot group toggle mobs " + (on ? "on" : "off")));
			Forms.toggles(p, L.t("plot.group.rules", "⚙ Rules for all"), null, toggles, self, null);
			});
		page.button(L.t("plot.group.sell", "<red>Sell the whole group"), Tw.can(player, "plot.group.forsale"), (p, v) -> Forms.amount(p, L.t("plot.group.sell", "<red>Sell the whole group"), null,
			L.t("town.forsale.price", "Price"), group.isForSale() ? group.getPrice() : null, false, self,
			(pl, price) -> Act.of("plot group forsale " + Args.num(price))
				.check(() -> group.isForSale() && Math.abs(group.getPrice() - price) < 0.005)
				.ok(L.t("plot.sell.ok", "For sale for <price>.", "price", Tw.money(price))).back(self).run(pl)));
		page.button(L.t("plot.group.trust", "✔ Trusted players"), Tw.can(player, "plot.group.trust"), (p, v) -> ManagedList.open(p, new ManagedList.Spec(
			L.t("plot.group.trust", "✔ Trusted players"), null,
			() -> group.getTrustedResidents().stream().map(Resident::getName).toList(),
			() -> Tw.onlinePlayerOptions(p, r -> !group.hasTrustedResident(r)), true,
			n -> "plot group trust add " + n, n -> "plot group trust remove " + n,
			n -> {
				Resident r = Tw.resident(n);
				return r != null && group.hasTrustedResident(r);
			}, null), self));
		page.button(L.t("plot.group.perms", "Per-player overrides"), Tw.can(player, "plot.group.perm"), (p, v) -> ManagedList.open(p, new ManagedList.Spec(
				L.t("plot.perms.players.title", "Per-player overrides"), null,
				() -> group.getPermissionOverrides().keySet().stream().map(Resident::getName).toList(),
				() -> Tw.onlinePlayerOptions(p, r -> !group.getPermissionOverrides().containsKey(r)), true,
				n -> "plot group perm add " + n, n -> "plot group perm remove " + n,
				n -> {
					Resident r = Tw.resident(n);
					return r != null && group.getPermissionOverrides().containsKey(r);
				}, null), self));
		page.button(L.t("plot.perms.gui", "Towny's override editor"), Tw.can(player, "plot.group.perm"), (p, v) -> Act.of("plot group perm gui").closeGui().run(p));
		page.button(L.t("plot.group.delete", "<red>Delete group"), Tw.can(player, "plot.group.delete"), (p, v) -> Forms.confirm(p, L.t("plot.group.delete", "<red>Delete group"),
			L.t("plot.group.delete.q", "Delete the group <name>? The plots stay, they just aren't grouped.", "name", group.getName()), self,
			() -> Act.of("plot group delete").check(() -> !tb.hasPlotObjectGroup())
				.ok(L.t("plot.group.delete.ok", "Group deleted.")).back(self).run(p)));
		// Only when it applies.
		if (group.isForSale() && Tw.can(player, "plot.group.notforsale"))
			page.button(L.t("plot.group.nosell", "<green>$ Take group off sale"), (p, v) -> Act.of("plot group notforsale")
				.check(() -> !group.isForSale()).ok(L.t("plot.nosell.ok", "No longer for sale.")).back(self).run(p));
		page.open(player);
	}

	private static void district(Player player, TownBlock tb, Runnable back) {
		Runnable self = () -> district(player, tb, back);
		Town town = tb.getTownOrNull();
		Page page = new Page(L.t("plot.district.title", "<gold>District")).back(back);
		page.line(L.t("plot.district.body", "<gray>Districts are named areas of your town."));
		if (!tb.hasDistrict()) {
			page.line(L.t("plot.district.none", "This plot isn't in a district."));
			page.button(L.t("plot.district.add", "<green>Add to a district"), Tw.can(player, "plot.district.add") && town != null, (p, v) -> Pickers.pick(p, L.t("plot.district.add", "<green>Add to a district"),
					L.t("plot.district.add.hint", "<gray>Pick an existing district, or type a new name."),
					Tw.stringOptions(town.getDistricts().stream().map(d -> d.getName()).sorted(String.CASE_INSENSITIVE_ORDER).toList()), 0,
					L.t("plot.district.name", "District name"), self, (pl, name) -> Act.of("plot district add " + name)
						.check(() -> tb.hasDistrict() && tb.getDistrict().getName().equalsIgnoreCase(name))
						.ok(L.t("plot.district.add.ok", "Plot added to <name>.", "name", name)).back(self).run(pl)));
			page.open(player);
			return;
		}
		var district = tb.getDistrict();
		page.line(L.t("plot.district.info", "District: <white><name></white> • Plots: <white><n>", "name", district.getName(), "n", district.getTownBlocks().size()));
		page.button(L.t("plot.district.remove", "Take this plot out"), Tw.can(player, "plot.district.remove"), (p, v) -> Act.of("plot district remove")
			.check(() -> !tb.hasDistrict()).ok(L.t("plot.district.remove.ok", "Plot removed from the district.")).back(self).run(p));
		Setting.name(page, player, "plot.district.rename", L.t("plot.district.rename", "Rename district"), district::getName, "plot district rename", self);
		page.button(L.t("plot.district.delete", "<red>Delete district"), Tw.can(player, "plot.district.delete"), (p, v) -> Forms.confirm(p, L.t("plot.district.delete", "<red>Delete district"),
			L.t("plot.district.delete.q", "Delete the district <name>?", "name", district.getName()), self,
			() -> Act.of("plot district delete").check(() -> !tb.hasDistrict())
				.ok(L.t("plot.district.delete.ok", "District deleted.")).back(self).run(p)));
		page.open(player);
	}
}
