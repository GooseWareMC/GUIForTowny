package com.goosewaremc.guifortowny.gui.menu;

import com.palmergames.bukkit.towny.TownySettings;
import com.palmergames.bukkit.towny.TownyUniverse;
import com.palmergames.bukkit.towny.object.Nation;
import com.palmergames.bukkit.towny.object.Resident;
import com.palmergames.bukkit.towny.object.Town;
import com.goosewaremc.guifortowny.gui.actions.Action;
import com.goosewaremc.guifortowny.gui.components.PickerOptions;
import com.goosewaremc.guifortowny.gui.components.ScreenFactory;
import com.goosewaremc.guifortowny.utils.LanguageUtil;
import com.goosewaremc.guifortowny.gui.components.Screen;
import com.goosewaremc.guifortowny.utils.ResidentUtil;
import com.goosewaremc.guifortowny.utils.NationUtil;
import com.goosewaremc.guifortowny.utils.PermissionUtil;
import com.goosewaremc.guifortowny.gui.screentracker.ScreenTracker;
import com.goosewaremc.guifortowny.utils.TownUtil;
import com.goosewaremc.guifortowny.utils.DateUtil;
import com.goosewaremc.guifortowny.utils.TextUtil;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

import static com.goosewaremc.guifortowny.gui.menu.CommandForm.Field;

/** The /townyadmin command. Every button is hidden unless the player has the matching Towny admin node. */
public final class AdminMenu {

	private AdminMenu() {}

	public static boolean canUse(Player player) {
		return PermissionUtil.can(player, "townyadmin") || player.hasPermission("towny.admin");
	}

	private static boolean can(Player player, String node) {
		return PermissionUtil.can(player, "townyadmin." + node) || player.hasPermission("towny.admin");
	}

	private static Component t(String key, String def, Object... pairs) {
		return LanguageUtil.t("admin." + key, def, pairs);
	}

	public static void open(Player player, Runnable back) {
		show(new Screen(t("title", "<red>Towny admin")).back(back), player, () -> open(player, back));
	}

	/** Fills in and opens the admin overview on the given page (a normal screen, or the main view). */
	public static void show(Screen page, Player player, Runnable self) {
		if (!canUse(player)) {
			page.line(t("notadmin", "<gray>You aren't a Towny admin, so there's nothing for you here."));
			page.line(t("notadmin2", "<gray>These tools are for server staff with the towny.admin permission."));
			page.open(player);
			return;
		}
		page.button(t("towns", "⌂ Towns"), (p, v) -> pickTown(p, self));
		page.button(t("nations", "♛ Nations"), (p, v) -> pickNation(p, self));

		page.button(t("residents", "☺ Residents"), (p, v) -> pickResident(p, self));
		page.button(t("eco", "$ Economy"), can(player, "eco.depositall") || can(player, "eco.resetbanks") || can(player, "eco.info") || can(player, "eco.convert")
			|| can(player, "toggle.townwithdraw") || can(player, "toggle.nationwithdraw"), (p, v) -> eco(p, self));

		page.button(t("plot", "▦ This Plot"), (p, v) -> plot(p, self));
		page.button(t("perms", "⛏ Ranks & Perms"), can(player, "townyperms"), (p, v) -> townyPerms(p, self));

		page.button(t("toggles", "⚙ Global settings"), can(player, "toggle.debug") || player.hasPermission("towny.chat.spy"), (p, v) -> toggles(p, self));
		page.button(t("server", "⚙ Server & data"), (p, v) -> server(p, self));

		page.button(t("tpplot", "Teleport to a plot"), can(player, "tpplot"), (p, v) -> CommandForm.open(p, t("tpplot", "Teleport to a plot"), null,
			List.of(Field.word("world", t("f.world", "World"), p.getWorld().getName()), Field.word("x", Component.text("X")), Field.word("z", Component.text("Z"))),
			m -> "townyadmin tpplot " + m.get("world") + " " + m.get("x") + " " + m.get("z"), false, self));
		page.open(player);
	}

	// ------------------------------------------------------------------ towns

	private static void pickTown(Player player, Runnable back) {
		Runnable self = () -> pickTown(player, back);
		List<PickerOptions.Option> options = new ArrayList<>(PickerOptions.townOptions(t -> true));
		ScreenFactory.pick(t("towns.title", "<red>Admin: towns"), can(player, "town.new")
				? t("towns.new.hint", "<gray>Pick a town, or use ‘Type a name’. To create a town, pick “+ New”.") : null,
			withNew(options, can(player, "town.new")), 0, t("towns.type", "Town name"), back, (p, name) -> {
				if (name.equals("+new")) {
					CommandForm.open(p, t("town.new", "New town"), t("town.new.hint", "<gray>Created at your location."),
						List.of(Field.word("name", t("f.townname", "Town name")), Field.word("mayor", t("f.mayor", "Mayor (player name)"))),
						m -> "townyadmin town new " + m.get("name") + " " + m.get("mayor"), false, self);
					return;
				}
				Town town = TownUtil.town(name);
				if (town == null)
					ScreenTracker.error(p, t("notfound", "Nothing called <name> was found.", "name", name), self);
				else
					town(p, town, self);
			}).open(player);
	}

	private static List<PickerOptions.Option> withNew(List<PickerOptions.Option> options, boolean allowNew) {
		if (allowNew)
			options.add(0, new PickerOptions.Option("+new", LanguageUtil.t("admin.new", "<green>+ New"), null));
		return options;
	}

	private static void town(Player player, Town town, Runnable back) {
		Runnable self = () -> town(player, town, back);
		String base = "townyadmin town " + town.getName();
		Screen page = new Screen(t("town.title", "<red>Admin: <name>", "name", town.getName())).back(back);
		page.line(t("town.info", "Mayor <white><mayor></white> • <res> residents • <plots> plots • Nation <white><nation>",
			"mayor", TextUtil.nameOr(town.getMayor(), "-"), "res", town.getNumResidents(), "plots", town.getNumTownBlocks(),
			"nation", TextUtil.nameOr(town.getNationOrNull(), "-")));
		page.button(t("town.view", "Open town page"), (p, v) -> TownMenu.open(p, town, self));
		page.button(t("town.add", "Add a resident"), can(player, "town.add"), (p, v) -> CommandForm.open(p, t("town.add", "Add a resident"),
			t("town.add.hint", "<gray>A player name."),
			List.of(Field.text("names", t("f.resident", "Resident"))), m -> base + " add " + m.get("names"), false, self));
		page.button(t("town.kick", "Kick a resident"), can(player, "town.kick"), (p, v) -> ScreenFactory.pick(t("town.kick", "Kick a resident"), null,
			PickerOptions.residentOptions(town.getResidents()), 0, null, self, (pl, name) -> Action.of(base + " kick " + name)
				.check(() -> !town.hasResident(name)).ok(LanguageUtil.t("res.kick.ok", "<name> was removed from the town.", "name", name)).back(self).run(pl)).open(p));
		page.button(t("rename", "Rename"), can(player, "town.rename"), (p, v) -> ScreenFactory.name(t("rename", "Rename"), null, t("f.newname", "New name"), self,
			(pl, name) -> Action.of(base + " rename " + name).check(() -> name.equalsIgnoreCase(town.getName()))
				.ok(LanguageUtil.t("setting.renamed", "Renamed to <name>.", "name", name)).back(() -> town(pl, town, back)).run(pl)).open(p));
		page.button(t("town.set", "Set a value"), can(player, "town.set"), (p, v) -> setValue(p, base, List.of("board", "mayor", "homeblock", "spawn", "outpost", "perm",
			"taxes", "plottax", "shoptax", "embassytax", "plotprice", "shopprice", "embassyprice", "spawncost", "name", "tag", "title",
			"surname", "taxpercentcap", "foundingdate"), self));
		page.button(t("town.toggle", "Town rules"), can(player, "town.toggle"), (p, v) -> {
			List<ScreenFactory.Toggle> toggles = new ArrayList<>();
			adminToggle(toggles, base, "pvp", LanguageUtil.t("town.toggle.pvp", "PvP"), town::isPVP);
			adminToggle(toggles, base, "forcepvp", t("town.forcepvp", "Force PvP"), town::isAdminEnabledPVP);
			adminToggle(toggles, base, "public", LanguageUtil.t("town.toggle.public.short", "Public"), town::isPublic);
			adminToggle(toggles, base, "open", LanguageUtil.t("town.toggle.open.short", "Open"), town::isOpen);
			adminToggle(toggles, base, "explosion", LanguageUtil.t("town.toggle.explosion", "Explosions"), town::isExplosion);
			adminToggle(toggles, base, "fire", LanguageUtil.t("town.toggle.fire", "Fire spread"), town::isFire);
			adminToggle(toggles, base, "mobs", LanguageUtil.t("town.toggle.mobs", "Hostile mobs"), town::hasMobs);
			adminToggle(toggles, base, "taxpercent", LanguageUtil.t("town.toggle.taxpercent", "Tax is a percentage"), town::isTaxPercentage);
			ScreenFactory.toggles(t("town.toggle", "Town rules"), null, toggles, self, null).open(p);
			});
		page.button(t("rank", "Give or take a rank"), can(player, "town.rank"), (p, v) -> CommandForm.open(p, t("rank", "Give or take a rank"),
			t("rank.hint", "<gray>Action is add or remove."),
			List.of(Field.word("action", t("f.action", "add / remove"), "add"), Field.word("res", t("f.resident", "Resident")),
				Field.word("rank", t("f.rank", "Rank"))),
			m -> base + " rank " + m.get("action") + " " + m.get("res") + " " + m.get("rank"), false, self));
		page.button(t("deposit", "<green>$ Deposit"), can(player, "town.deposit"), (p, v) -> CommandForm.open(p, t("deposit", "<green>$ Deposit"), null,
			List.of(Field.word("n", LanguageUtil.t("bank.amount", "Amount"))), m -> base + " deposit " + m.get("n"), false, self));
		page.button(t("withdraw", "<red>$ Withdraw"), can(player, "town.withdraw"), (p, v) -> CommandForm.open(p, t("withdraw", "<red>$ Withdraw"), null,
			List.of(Field.word("n", LanguageUtil.t("bank.amount", "Amount"))), m -> base + " withdraw " + m.get("n"), false, self));
		page.button(LanguageUtil.t("bank.history", "$ Bank history"), can(player, "town.bankhistory"), (p, v) -> TownMenu.bankHistory(p, town, self));
		addRemove(page, player, can(player, "town.outlaw"), t("outlaw", "Outlaw add / remove"), base + " outlaw", self);
		addRemove(page, player, can(player, "town.trust"), t("trust", "Trusted player add / remove"), base + " trust", self);
		addRemove(page, player, can(player, "town.trusttown"), t("trusttown", "Trusted town add / remove"), base + " trusttown", self);
		page.button(t("town.invite", "Invite a player"), can(player, "town.invite"), (p, v) -> CommandForm.open(p, t("town.invite", "Invite a player"), null,
			List.of(Field.word("name", t("f.player", "Player"))), m -> base + " invite " + m.get("name"), false, self));
		CommandForm.button(page, TextUtil.spawnAt(town), can(player, "town.spawn"), base + " spawn", false, true, self);
		page.button(t("town.outpost", "Teleport to an outpost"), can(player, "town.outpost"), (p, v) -> CommandForm.open(p, t("town.outpost", "Teleport to an outpost"), null,
			List.of(Field.word("n", t("f.number", "Number"), "1")), m -> base + " outpost " + m.get("n"), false, self));
		meta(page, player, can(player, "town.meta"), base, self);
		page.button(t("town.level", "Set town level"), can(player, "town.settownlevel"), (p, v) -> CommandForm.open(p, t("town.level", "Set town level"),
			t("level.hint", "<gray>Use 'unset' to go back to the automatic level."),
			List.of(Field.word("n", t("f.level", "Level"))), m -> base + " settownlevel " + m.get("n"), false, self));
		page.button(t("town.bought", "Set bought plots"), can(player, "town.giveboughtblocks"), (p, v) -> CommandForm.open(p, t("town.bought", "Set bought plots"), null,
			List.of(Field.word("n", t("f.number", "Number"))), m -> base + " giveboughtblocks " + m.get("n"), false, self));
		page.button(t("town.merge", "Merge a town into this one"), can(player, "town.merge"), (p, v) -> CommandForm.open(p, t("town.merge", "Merge a town into this one"), null,
			List.of(Field.word("other", t("f.town", "Town"))), m -> base + " merge " + m.get("other"),
			m -> t("town.merge.confirm", "Merge <other> into <name>?", "other", m.get("other"), "name", town.getName()), self));
		page.button(t("town.forcemerge", "Force-merge a town into this one"), can(player, "town.forcemerge"), (p, v) -> CommandForm.open(p, t("town.forcemerge", "Force-merge a town into this one"), null,
			List.of(Field.word("other", t("f.town", "Town"))), m -> base + " forcemerge " + m.get("other"),
			m -> t("town.forcemerge.confirm", "Merge <other> into <name>, ignoring the usual rules?", "other", m.get("other"), "name", town.getName()), self));
		page.button(t("set.mayor", "Set mayor"), can(player, "set.mayor"), (p, v) -> CommandForm.open(p, t("set.mayor", "Set mayor"),
			t("set.mayor.hint", "<gray>Use 'npc' as the player to give the town a placeholder mayor."),
			List.of(Field.word("res", t("f.player", "Player"))), m -> "townyadmin set mayor " + town.getName() + " " + m.get("res"), false, self));
		page.button(t("set.founder", "Set founder"), can(player, "set.founder"), (p, v) -> CommandForm.open(p, t("set.founder", "Set founder"), null,
			List.of(Field.word("name", t("f.founder", "Founder name"))), m -> "townyadmin set founder " + town.getName() + " " + m.get("name"), false, self));
		page.button(t("set.nationzone", "Nation zone size override"), can(player, "set.nationzoneoverride"), (p, v) -> CommandForm.open(p, t("set.nationzone", "Nation zone size override"),
			t("set.nationzone.hint", "<gray>0 removes the override."),
			List.of(Field.word("size", t("f.size", "Size"), "0")), m -> "townyadmin set nationzoneoverride " + town.getName() + " " + m.get("size"), false, self));
		page.button(t("set.plot", "Give land here to this town"), can(player, "set.plot"), (p, v) -> CommandForm.open(p, t("set.plot", "Give land here to this town"),
			t("set.plot.hint", "<gray>Gives the chunk you're in to the town. Optionally add 'rect 3' or 'circle 3' to give an area."),
			List.of(new Field("area", t("f.area", "Area (optional)"), true, true, "")), m -> "townyadmin set plot " + town.getName() + " " + m.get("area"), false, self));
		page.button(t("town.forsale", "<red>$ Put up for sale"), can(player, "town.forsale"), (p, v) -> CommandForm.open(p, t("town.forsale", "<red>$ Put up for sale"), null,
			List.of(Field.word("n", LanguageUtil.t("town.forsale.price", "Price"))), m -> base + " forsale " + m.get("n"), false, self));
		CommandForm.button(page, t("town.notforsale", "<green>$ Take off sale"), can(player, "town.notforsale"), base + " notforsale", false, false, self);
		CommandForm.button(page, t("town.checkoutposts", "Check outposts"), can(player, "town.checkoutposts"), base + " checkoutposts", false, false, self);
		CommandForm.button(page, t("town.delete", "<red>Delete town"), can(player, "town.delete"), base + " delete",
			t("town.delete.confirm", "Delete <name>?", "name", town.getName()), back);
		// Only when they apply.
		if (town.isRuined() && can(player, "town.unruin"))
			CommandForm.button(page, t("town.unruin", "<green>Restore from ruin"), base + " unruin", false, false, self);
		if (town.hasNation() && can(player, "town.leavenation"))
			CommandForm.button(page, t("town.leavenation", "<red>Remove from its nation"), true, base + " leavenation",
				t("town.leavenation.confirm", "Take <name> out of <nation>?", "name", town.getName(), "nation", TextUtil.nameOr(town.getNationOrNull(), "-")), self);
		page.open(player);
	}

	// ------------------------------------------------------------------ nations

	private static void pickNation(Player player, Runnable back) {
		Runnable self = () -> pickNation(player, back);
		List<PickerOptions.Option> options = new ArrayList<>(PickerOptions.nationOptions(n -> true));
		ScreenFactory.pick(t("nations.title", "<red>Admin: nations"), null, withNew(options, can(player, "nation.new")), 0,
			t("nations.type", "Nation name"), back, (p, name) -> {
				if (name.equals("+new")) {
					CommandForm.open(p, t("nation.new", "New nation"), null,
						List.of(Field.word("name", t("f.nationname", "Nation name")), Field.word("capital", t("f.capital", "Capital town"))),
						m -> "townyadmin nation new " + m.get("name") + " " + m.get("capital"), false, self);
					return;
				}
				Nation nation = NationUtil.nation(name);
				if (nation == null)
					ScreenTracker.error(p, t("notfound", "Nothing called <name> was found.", "name", name), self);
				else
					nation(p, nation, self);
			}).open(player);
	}

	private static void nation(Player player, Nation nation, Runnable back) {
		Runnable self = () -> nation(player, nation, back);
		String base = "townyadmin nation " + nation.getName();
		Screen page = new Screen(t("nation.title", "<red>Admin: <name>", "name", nation.getName())).back(back);
		page.line(t("nation.info", "Leader <white><king></white> • Capital <white><capital></white> • <towns> towns",
			"king", TextUtil.nameOr(nation.getKing(), "-"), "capital", TextUtil.nameOr(nation.getCapital(), "-"), "towns", nation.getNumTowns()));
		page.button(t("nation.view", "Open nation page"), (p, v) -> NationMenu.open(p, nation, self));
		page.button(t("nation.add", "Add a town"), can(player, "nation.add"), (p, v) -> CommandForm.open(p, t("nation.add", "Add a town"),
			t("nation.add.hint", "<gray>A town name."),
			List.of(Field.text("names", t("f.town", "Town"))), m -> base + " add " + m.get("names"), false, self));
		page.button(t("nation.kick", "Remove a town"), can(player, "nation.kick"), (p, v) -> ScreenFactory.pick(t("nation.kick", "Remove a town"), null,
			PickerOptions.townOptions(nation::hasTown), 0, null, self, (pl, name) -> Action.of(base + " kick " + name)
				.check(() -> !nation.hasTown(name)).ok(LanguageUtil.t("nation.town.kick.ok", "<name> was removed from the nation.", "name", name)).back(self).run(pl)).open(p));
		page.button(t("rename", "Rename"), can(player, "nation.rename"), (p, v) -> ScreenFactory.name(t("rename", "Rename"), null, t("f.newname", "New name"), self,
			(pl, name) -> Action.of(base + " rename " + name).check(() -> name.equalsIgnoreCase(nation.getName()))
				.ok(LanguageUtil.t("setting.renamed", "Renamed to <name>.", "name", name)).back(() -> nation(pl, nation, back)).run(pl)).open(p));
		page.button(t("nation.set", "Set a value"), can(player, "nation.set"), (p, v) -> setValue(p, base, List.of("king", "leader", "capital", "board", "taxes", "name",
			"spawn", "spawncost", "title", "surname", "tag", "mapcolor", "conqueredtax", "taxpercentcap", "foundingdate"), self));
		page.button(t("nation.toggle", "Nation rules"), can(player, "nation.toggle"), (p, v) -> {
			List<ScreenFactory.Toggle> toggles = new ArrayList<>();
			adminToggle(toggles, base, "neutral", LanguageUtil.t("nation.toggle.neutral", "Peaceful"), nation::isNeutral);
			adminToggle(toggles, base, "public", LanguageUtil.t("nation.toggle.public.short", "Public"), nation::isPublic);
			adminToggle(toggles, base, "open", LanguageUtil.t("nation.toggle.open.short", "Open"), nation::isOpen);
			adminToggle(toggles, base, "taxpercent", LanguageUtil.t("nation.toggle.taxpercent", "Tax is a percentage"), nation::isTaxPercentage);
			ScreenFactory.toggles(t("nation.toggle", "Nation rules"), null, toggles, self, null).open(p);
			});
		page.button(t("rank", "Give or take a rank"), can(player, "nation.rank"), (p, v) -> CommandForm.open(p, t("rank", "Give or take a rank"),
			t("rank.hint", "<gray>Action is add or remove."),
			List.of(Field.word("action", t("f.action", "add / remove"), "add"), Field.word("res", t("f.resident", "Resident")),
				Field.word("rank", t("f.rank", "Rank"))),
			m -> base + " rank " + m.get("action") + " " + m.get("res") + " " + m.get("rank"), false, self));
		addRemove(page, player, can(player, "nation.ally"), t("nation.ally", "Ally add / remove"), base + " ally", self);
		addRemove(page, player, can(player, "nation.enemy"), t("nation.enemy", "Enemy add / remove"), base + " enemy", self);
		addRemove(page, player, can(player, "nation.sanctiontown"), t("nation.sanction", "Sanctioned town add / remove"), base + " sanctiontown", self);
		page.button(t("deposit", "<green>$ Deposit"), can(player, "nation.deposit"), (p, v) -> CommandForm.open(p, t("deposit", "<green>$ Deposit"), null,
			List.of(Field.word("n", LanguageUtil.t("bank.amount", "Amount"))), m -> base + " deposit " + m.get("n"), false, self));
		page.button(t("withdraw", "<red>$ Withdraw"), can(player, "nation.withdraw"), (p, v) -> CommandForm.open(p, t("withdraw", "<red>$ Withdraw"), null,
			List.of(Field.word("n", LanguageUtil.t("bank.amount", "Amount"))), m -> base + " withdraw " + m.get("n"), false, self));
		page.button(LanguageUtil.t("bank.history", "$ Bank history"), can(player, "nation.bankhistory"), (p, v) -> TownMenu.bankHistory(p, nation, self));
		meta(page, player, can(player, "nation.meta"), base, self);
		page.button(t("nation.level", "Set nation level"), can(player, "nation.setnationlevel"), (p, v) -> CommandForm.open(p, t("nation.level", "Set nation level"),
			t("level.hint", "<gray>Use 'unset' to go back to the automatic level."),
			List.of(Field.word("n", t("f.level", "Level"))), m -> base + " setnationlevel " + m.get("n"), false, self));
		page.button(t("nation.transfer", "Move a town into this nation"), can(player, "nation.transfer"), (p, v) -> CommandForm.open(p, t("nation.transfer", "Move a town into this nation"), null,
			List.of(Field.word("town", t("f.town", "Town"))), m -> base + " transfer " + m.get("town"),
			m -> t("nation.transfer.confirm", "Move <town> into <name>?", "town", m.get("town"), "name", nation.getName()), self));
		page.button(t("set.capital", "Set capital"), can(player, "set.capital"), (p, v) -> ScreenFactory.pick(t("set.capital", "Set capital"), null,
			PickerOptions.townOptions(nation::hasTown), 0, null, self, (pl, name) -> Action.of("townyadmin set capital " + name + " " + nation.getName())
				.check(() -> nation.getCapital() != null && nation.getCapital().getName().equalsIgnoreCase(name)).back(self).run(pl)).open(p));
		page.button(t("nation.merge", "Merge a nation into this one"), can(player, "nation.merge"), (p, v) -> CommandForm.open(p, t("nation.merge", "Merge a nation into this one"), null,
			List.of(Field.word("other", t("f.nation", "Nation"))), m -> base + " merge " + m.get("other"),
			m -> t("nation.merge.confirm", "Merge <other> into <name>?", "other", m.get("other"), "name", nation.getName()), self));
		page.button(t("nation.forcemerge", "Force-merge a nation into this one"), can(player, "nation.forcemerge"), (p, v) -> CommandForm.open(p, t("nation.forcemerge", "Force-merge a nation into this one"), null,
			List.of(Field.word("other", t("f.nation", "Nation"))), m -> base + " forcemerge " + m.get("other"),
			m -> t("nation.forcemerge.confirm", "Merge <other> into <name>, ignoring the usual rules?", "other", m.get("other"), "name", nation.getName()), self));
		CommandForm.button(page, t("nation.recheck", "Recheck towns"), can(player, "nation.recheck"), base + " recheck", false, false, self);
		CommandForm.button(page, t("nation.delete", "<red>Delete nation"), can(player, "nation.delete"), base + " delete",
			t("nation.delete.confirm", "Delete <name>?", "name", nation.getName()), back);
		page.open(player);
	}

	// ------------------------------------------------------------------ residents

	private static void pickResident(Player player, Runnable back) {
		Runnable self = () -> pickResident(player, back);
		ScreenFactory.pick(t("residents.title", "<red>Admin: residents"), t("residents.hint", "<gray>Online players are listed; type any name for others."),
			PickerOptions.residentOptions(TownyUniverse.getInstance().getResidents().stream().filter(ResidentUtil::online).toList()), 0,
			t("residents.type", "Resident name"), back, (p, name) -> {
				Resident res = ResidentUtil.resident(name);
				if (res == null)
					ScreenTracker.error(p, t("notfound", "Nothing called <name> was found.", "name", name), self);
				else
					resident(p, res, self);
			}).open(player);
	}

	private static void resident(Player player, Resident res, Runnable back) {
		Runnable self = () -> resident(player, res, back);
		String base = "townyadmin resident " + res.getName();
		boolean wasNpc = res.isNPC();
		Screen page = new Screen(t("res.title", "<red>Admin: <name>", "name", res.getName())).back(back);
		page.button(t("res.view", "Open profile"), (p, v) -> ResidentMenu.open(p, res, self));
		CommandForm.button(page, t("res.aboutclear", "Clear their 'about'"), can(player, "resident.about"), base + " about clear", false, false, self);
		page.button(t("rename", "Rename"), can(player, "resident.rename"), (p, v) -> ScreenFactory.name(t("rename", "Rename"), null, t("f.newname", "New name"), self,
			(pl, name) -> Action.of(base + " rename " + name).back(back).run(pl)).open(p));
		boolean friend = can(player, "resident.friend");
		addRemove(page, player, friend, t("res.friend", "Friend add / remove"), base + " friend", self);
		page.button(t("res.friendlist", "Friend list (<n>)", "n", res.getFriends().size()), friend, (p, v) -> new Screen(t("res.friendlist.title", "<gold><name>'s friends", "name", res.getName()))
			.line(res.getFriends().isEmpty() ? t("res.friendlist.none", "<gray>No friends.")
				: Component.text(res.getFriends().stream().map(Resident::getName).sorted(String.CASE_INSENSITIVE_ORDER).collect(java.util.stream.Collectors.joining(", "))))
			.back(self).open(p));
		CommandForm.button(page, t("res.friendclear", "Clear friends"), friend, base + " friend clear",
			t("res.friendclear.confirm", "Clear <name>'s friend list?", "name", res.getName()), self);
		page.button(t("set.title", "Set title"), can(player, "set.title"), (p, v) -> CommandForm.open(p, t("set.title", "Set title"), null,
			List.of(new Field("text", t("f.text", "Text"), true, true, "")), m -> "townyadmin set title " + res.getName() + " " + m.get("text"), false, self));
		page.button(t("set.surname", "Set surname"), can(player, "set.surname"), (p, v) -> CommandForm.open(p, t("set.surname", "Set surname"), null,
			List.of(new Field("text", t("f.text", "Text"), true, true, "")), m -> "townyadmin set surname " + res.getName() + " " + m.get("text"), false, self));
		page.button(res.isNPC() ? t("res.npc.off", "Remove NPC status") : t("res.npc.on", "Make NPC"), can(player, "toggle.npc"),
			(p, v) -> Action.of("townyadmin toggle npc " + res.getName()).check(() -> res.isNPC() != wasNpc).back(self).run(p));
		page.button(t("res.set", "Set last-online / registered"), can(player, "resident.set"), (p, v) -> CommandForm.open(p, t("res.set", "Set last-online / registered"),
			t("res.set.hint", "<gray>Field is lastonline or registered; the value is a unix time in milliseconds."),
			List.of(Field.word("field", t("f.field", "Field"), "lastonline"), Field.word("time", t("f.time", "Timestamp"))),
			m -> base + " set " + m.get("field") + " " + m.get("time"), false, self));
		meta(page, player, can(player, "resident.meta"), base, self);
		CommandForm.button(page, t("res.delete", "<red>Delete resident"), can(player, "resident.delete"), base + " delete",
			t("res.delete.confirm", "Delete <name> from Towny?", "name", res.getName()), back);
		// Only when it applies.
		if (res.isJailed() && can(player, "resident.unjail"))
			page.button(t("res.unjail", "<green>Release from jail"), (p, v) -> Action.of(base + " unjail")
				.check(() -> !res.isJailed()).ok(LanguageUtil.t("town.jail.free.ok", "<name> was released.", "name", res.getName())).back(self).run(p));
		page.open(player);
	}

	// ------------------------------------------------------------------ plot, set, server, toggles, eco, perms

	private static void plot(Player player, Runnable back) {
		Runnable self = () -> plot(player, back);
		Screen page = new Screen(t("plot.title", "<red>Admin: this plot")).back(back);
		page.button(t("plot.info", "Plot Information"), (p, v) -> PlotMenu.open(p, self));
		page.button(t("plot.claim", "Claim for a player"), can(player, "plot.claim"), (p, v) -> CommandForm.open(p, t("plot.claim", "Claim for a player"), null,
			List.of(Field.word("name", t("f.player", "Player"))), m -> "townyadmin plot claim " + m.get("name"), false, self));
		page.button(t("plot.claimedat", "When was it claimed?"), can(player, "plot.claimedat"), (p, v) -> {
			com.palmergames.bukkit.towny.object.TownBlock tb = com.palmergames.bukkit.towny.object.WorldCoord.parseWorldCoord(p).getTownBlockOrNull();
			new Screen(t("plot.claimedat", "When was it claimed?"))
				.line(tb == null ? t("plot.claimedat.wild", "<gray>You're standing in the wilderness.")
					: tb.getClaimedAt() == 0 ? t("plot.claimedat.unknown", "<gray>Towny has no claim date for this plot.")
					: t("plot.claimedat.when", "Claimed <white><date>", "date", DateUtil.date(tb.getClaimedAt())))
				.back(self).open(p);
			});
		addRemove(page, player, can(player, "plot.trust"), t("trust", "Trusted player add / remove"), "townyadmin plot trust", self);
		meta(page, player, can(player, "plot.meta"), "townyadmin plot", self);
		page.button(t("unclaim", "<red>Unclaim land around me"), can(player, "unclaim"), (p, v) -> CommandForm.open(p, t("unclaim", "<red>Unclaim land around me"),
			t("unclaim.hint", "<gray>Radius in chunks; 0 for just this one."),
			List.of(Field.word("r", t("f.radius", "Radius"), "0")),
			m -> "townyadmin unclaim" + ("0".equals(m.get("r")) ? "" : " " + m.get("r")),
			m -> "0".equals(m.get("r")) ? t("unclaim.one.confirm", "Unclaim the chunk you're in?")
				: t("unclaim.confirm", "Unclaim all land within <r> chunks of you?", "r", m.get("r")), self));
		page.open(player);
	}

	private static void server(Player player, Runnable back) {
		Runnable self = () -> server(player, back);
		Screen page = new Screen(t("server.title", "<red>Admin: server & data")).back(back);
		page.button(t("reload", "Reload…"), can(player, "reload"), (p, v) -> ScreenFactory.pick(t("reload", "Reload…"), null,
			PickerOptions.stringOptions(List.of("all", "config", "database", "lang", "perms", "townyperms")), 0, null, self,
			(pl, what) -> Action.of("townyadmin reload " + what).back(self).run(pl)).open(p));
		// A backup can take a while; Towny says in chat when it's done.
		page.button(t("backup", "Back up Towny data"), can(player, "backup"), (p, v) -> Action.of("townyadmin backup")
			.ok(t("backup.ok", "Towny data backup requested. A success message will appear in chat when it is complete.")).back(self).run(p));
		boolean db = can(player, "database");
		CommandForm.button(page, t("db.save", "Save database"), db, "townyadmin database save", false, false, self);
		CommandForm.button(page, t("db.load", "<red>Reload database from disk"), db, "townyadmin database load",
			t("db.load.confirm", "Reload all of Towny's data from the database?"), self);
		CommandForm.button(page, t("db.titles", "<red>Remove all titles & surnames"), db, "townyadmin database remove titles",
			t("db.titles.confirm", "Remove every resident's title and surname?"), self);
		CommandForm.button(page, t("mysqldump", "Copy MySQL data to flatfile"), can(player, "mysqldump"), "townyadmin mysqldump",
			t("mysqldump.confirm", "Copy all of Towny's MySQL data into flatfile?"), self);
		CommandForm.button(page, t("newday", "<yellow>Run a new day now"), can(player, "newday"), "townyadmin newday",
			t("newday.confirm", "Run the new day now? Taxes and upkeep are collected."), self);
		CommandForm.button(page, t("newhour", "Run a new hour now"), can(player, "newhour"), "townyadmin newhour",
			t("newhour.confirm", "Run the new hour now?"), self);
		page.button(t("purge", "<red>Purge inactive residents"), can(player, "purge"), (p, v) -> CommandForm.open(p, t("purge", "<red>Purge inactive residents"),
			t("purge.hint", "<gray>Optionally limit to 'townless' or a town name."),
			List.of(Field.word("days", t("f.days", "Days inactive"), "60"), Field.optional("filter", t("f.filter", "townless / town (optional)"))),
			m -> "townyadmin purge " + m.get("days") + " " + m.get("filter"),
			m -> m.get("filter").isEmpty() ? t("purge.confirm", "Delete every resident who hasn't logged in for <days> days?", "days", m.get("days"))
				: m.get("filter").equalsIgnoreCase("townless") ? t("purge.townless.confirm", "Delete every townless resident who hasn't logged in for <days> days?", "days", m.get("days"))
				: t("purge.town.confirm", "Delete every resident of <town> who hasn't logged in for <days> days?", "town", m.get("filter"), "days", m.get("days")), self));
		page.button(t("givebonus", "Give bonus plots"), can(player, "givebonus"), (p, v) -> CommandForm.open(p, t("givebonus", "Give bonus plots"),
			t("givebonus.hint", "<gray>To a town, or to a player's town."),
			List.of(Field.word("who", t("f.townorplayer", "Town or player")), Field.word("n", t("f.number", "Number"))),
			m -> "townyadmin givebonus " + m.get("who") + " " + m.get("n"), false, self));
		page.button(t("checkperm", "Check a player's permission"), can(player, "checkperm"), (p, v) -> CommandForm.open(p, t("checkperm", "Check a player's permission"), null,
			List.of(Field.word("name", t("f.player", "Player")), Field.word("node", t("f.node", "Permission node"))),
			m -> "townyadmin checkperm " + m.get("name") + " " + m.get("node"), false, self));
		CommandForm.button(page, t("checkoutposts", "Check all outposts"), can(player, "checkoutposts"), "townyadmin checkoutposts", false, false, self);
		CommandForm.button(page, t("reset", "<red>Reset Towny config"), can(player, "reset"), "townyadmin reset",
			t("reset.confirm", "Replace config.yml with Towny's default config? All changes made to it are lost."), self);
		page.open(player);
	}

	private static void toggles(Player player, Runnable back) {
		List<ScreenFactory.Toggle> toggles = new ArrayList<>();
		if (can(player, "toggle.debug"))
			toggles.add(new ScreenFactory.Toggle(t("toggle.debug", "Debug"), TownySettings::getDebug, on -> "townyadmin toggle debug " + (on ? "on" : "off")));
		if (player.hasPermission("towny.chat.spy"))
			toggles.add(new ScreenFactory.Toggle(t("toggle.spy", "Chat spy"), () -> {
				Resident me = ResidentUtil.resident(player.getName());
				return me != null && me.hasMode("spy");
			}, on -> "towny spy"));
		ScreenFactory.toggles(t("toggles", "⚙ Global settings"), null, toggles, back, null).open(player);
	}

	private static void eco(Player player, Runnable back) {
		Runnable self = () -> eco(player, back);
		Screen page = new Screen(t("eco.title", "<red>Admin: economy")).back(back);
		for (String what : List.of("depositall", "depositalltowns", "depositallnations"))
			page.button(t("eco." + what, switch (what) {
				case "depositall" -> "$ Pay every town & nation";
				case "depositalltowns" -> "$ Pay every town";
				default -> "$ Pay every nation";
			}), can(player, "eco." + what), (p, v) -> CommandForm.open(p, t("eco." + what, what), null,
				List.of(Field.word("n", LanguageUtil.t("bank.amount", "Amount"))), m -> "townyadmin eco " + what + " " + m.get("n"),
				m -> t("eco." + what + ".confirm", switch (what) {
					case "depositall" -> "Pay <n> into every town and nation bank?";
					case "depositalltowns" -> "Pay <n> into every town bank?";
					default -> "Pay <n> into every nation bank?";
				}, "n", m.get("n")), self));
		page.button(t("eco.resetbanks", "<red>Reset all banks"), can(player, "eco.resetbanks"), (p, v) -> CommandForm.open(p, t("eco.resetbanks", "<red>Reset all banks"),
			t("eco.resetbanks.hint", "<gray>Optionally the amount to reset them to."),
			List.of(Field.optional("n", t("f.amountopt", "Amount (optional)"))), m -> "townyadmin eco resetbanks " + m.get("n"),
			m -> t("eco.resetbanks.confirm", "Set every town and nation bank to <n>?", "n", m.get("n").isEmpty() ? "0" : m.get("n")), self));
		page.button(t("eco.info", "Account info"), can(player, "eco.info"), (p, v) -> CommandForm.open(p, t("eco.info", "Account info"),
			t("eco.info.hint", "<gray>Type is town, nation, resident or serveraccount."),
			List.of(Field.word("type", t("f.type", "Type"), "town"), Field.optional("name", t("f.nameopt", "Name (optional)"))),
			m -> "townyadmin eco info " + m.get("type") + " " + m.get("name"), false, self));
		page.button(t("eco.convert", "Convert economy"), can(player, "eco.convert"), (p, v) -> CommandForm.open(p, t("eco.convert", "Convert economy"),
			t("eco.convert.hint", "<gray>'modern', or the name of the economy plugin to move to."),
			List.of(Field.word("to", t("f.target", "Target"), "modern")), m -> "townyadmin eco convert " + m.get("to"),
			m -> t("eco.convert.confirm", "Convert Towny's economy accounts to <to>?", "to", m.get("to")), self));
		List<ScreenFactory.Toggle> withdrawals = new ArrayList<>();
		if (can(player, "toggle.townwithdraw"))
			withdrawals.add(new ScreenFactory.Toggle(t("toggle.townwithdraw", "Town bank withdrawals"), TownySettings::getTownBankAllowWithdrawls, on -> "townyadmin toggle townwithdraw " + (on ? "on" : "off")));
		if (can(player, "toggle.nationwithdraw"))
			withdrawals.add(new ScreenFactory.Toggle(t("toggle.nationwithdraw", "Nation bank withdrawals"), TownySettings::getNationBankAllowWithdrawls, on -> "townyadmin toggle nationwithdraw " + (on ? "on" : "off")));
		page.button(t("withdrawals", "Withdrawals"), !withdrawals.isEmpty(), (p, v) -> ScreenFactory.toggles(t("withdrawals", "Withdrawals"), null, withdrawals, self, null).open(p));
		page.open(player);
	}

	private static void townyPerms(Player player, Runnable back) {
		Runnable self = () -> townyPerms(player, back);
		Screen page = new Screen(t("tp.title", "<red>Admin: ranks & perms")).back(back);
		page.button(t("tp.groups", "Perm groups"), (p, v) -> ScreenFactory.pick(t("tp.groups", "Perm groups"),
			t("tp.groups.hint", "<gray>Click a group to see its permission nodes."),
			PickerOptions.stringOptions(com.palmergames.bukkit.towny.permissions.TownyPerms.getGroupList().stream().sorted().toList()), 0, null, self,
			(pl, group) -> {
				List<String> nodes = com.palmergames.bukkit.towny.permissions.TownyPerms.getPermsOfGroup(group);
				Screen nodesPage = new Screen(t("tp.group.title", "<gold>Group: <name>", "name", group)).back(self);
				if (nodes == null || nodes.isEmpty())
					nodesPage.line(t("tp.group.none", "<gray>This group has no nodes."));
				else
					nodes.forEach(n -> nodesPage.line(Component.text("• " + n)));
				nodesPage.open(pl);
			}).open(p));
		page.button(t("tp.node", "Perm nodes"), (p, v) -> CommandForm.open(p, t("tp.node.title", "Add / remove a node in a group"),
			t("tp.node.hint", "<gray>Action is addperm or removeperm."),
			List.of(Field.word("g", t("f.group", "Group")), Field.word("action", t("f.action2", "addperm / removeperm"), "addperm"),
				Field.word("node", t("f.node", "Permission node"))),
			m -> "townyadmin townyperms group " + m.get("g") + " " + m.get("action") + " " + m.get("node"), false, self));
		for (String kind : List.of("townrank", "nationrank"))
			page.button(t("tp." + kind, kind.equals("townrank") ? "Town ranks" : "Nation ranks"),
				(p, v) -> CommandForm.open(p, t("tp." + kind + ".title", kind.equals("townrank") ? "Town ranks: add / remove / rename" : "Nation ranks: add / remove / rename"),
					t("tp.rank.hint", "<gray>Action is addrank, removerank or renamerank (renamerank needs the new name too)."),
					List.of(Field.word("action", t("f.action3", "addrank / removerank / renamerank"), "addrank"), Field.word("rank", t("f.rank", "Rank")),
						Field.optional("newname", t("f.newnameopt", "New name (renamerank only)"))),
					m -> "townyadmin townyperms " + kind + " " + m.get("action") + " " + m.get("rank") + " " + m.get("newname"), false, self));
		page.open(player);
	}

	// ------------------------------------------------------------------ shared bits

	private static void adminToggle(List<ScreenFactory.Toggle> list, String base, String word, Component label, BooleanSupplier state) {
		list.add(new ScreenFactory.Toggle(label, state, on -> base + " toggle " + word + (on ? " on" : " off")));
	}

	private static void setValue(Player player, String base, List<String> keys, Runnable back) {
		ScreenFactory.pick(t("setvalue", "Set a value"), t("setvalue.hint", "<gray>Pick what to change."), PickerOptions.stringOptions(keys), 0, null, back,
			(p, key) -> CommandForm.open(p, t("setvalue.title", "Set <key>", "key", key),
				t("setvalue.body", "<gray>Leave empty for settings that use where you're standing (spawn, homeblock…)."),
				List.of(new Field("value", t("f.value", "Value"), true, true, "")),
				m -> base + " set " + key + " " + m.get("value"), false, back)).open(player);
	}

	private static void addRemove(Screen page, Player player, boolean enabled, Component label, String base, Runnable back) {
		page.button(label, enabled, (p, v) -> CommandForm.open(p, label, t("addremove.hint", "<gray>Action is add or remove."),
			List.of(Field.word("action", t("f.action", "add / remove"), "add"), Field.word("name", t("f.name", "Name"))),
			m -> base + " " + m.get("action") + " " + m.get("name"), false, back));
	}

	private static void meta(Screen page, Player player, boolean enabled, String base, Runnable back) {
		page.button(t("meta", "Metadata"), enabled, (p, v) -> {
			Screen meta = new Screen(t("meta", "Metadata")).back(back);
			CommandForm.button(meta, t("meta.show", "Show metadata"), base + " meta", false, false, back);
			meta.button(t("meta.set", "Set a value"), (pl, vv) -> CommandForm.open(pl, t("meta.set", "Set a value"), null,
				List.of(Field.word("key", t("f.key", "Key")), Field.text("value", t("f.value", "Value"))),
				m -> base + " meta set " + m.get("key") + " " + m.get("value"), false, back));
			meta.button(t("meta.addremove", "Add / remove a key"), (pl, vv) -> CommandForm.open(pl, t("meta.addremove", "Add / remove a key"),
				t("addremove.hint", "<gray>Action is add or remove."),
				List.of(Field.word("action", t("f.action", "add / remove"), "add"), Field.word("key", t("f.key", "Key"))),
				m -> base + " meta " + m.get("action") + " " + m.get("key"), false, back));
			meta.open(p);
		});
	}
}
