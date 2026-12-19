package com.goosewaremc.guifortowny.gui.menu;

import com.palmergames.bukkit.towny.TownyAPI;
import com.goosewaremc.guifortowny.events.AllNationsScreenEvent;
import com.goosewaremc.guifortowny.events.NationScreenEvent;
import com.palmergames.bukkit.towny.TownyUniverse;
import com.palmergames.bukkit.towny.TownySettings;
import com.palmergames.bukkit.towny.invites.Invite;
import com.palmergames.bukkit.towny.TownyFormatter;
import com.palmergames.bukkit.towny.object.Nation;
import com.palmergames.bukkit.towny.object.Resident;
import com.palmergames.bukkit.towny.object.Town;
import com.goosewaremc.guifortowny.gui.actions.Action;
import com.goosewaremc.guifortowny.gui.components.PickerOptions;
import com.goosewaremc.guifortowny.gui.components.ScreenFactory;
import com.goosewaremc.guifortowny.utils.LanguageUtil;
import com.goosewaremc.guifortowny.gui.components.Screen;
import com.goosewaremc.guifortowny.utils.ResidentUtil;
import com.goosewaremc.guifortowny.utils.EconomyUtil;
import com.goosewaremc.guifortowny.utils.SpawnUtil;
import com.goosewaremc.guifortowny.utils.NationUtil;
import com.goosewaremc.guifortowny.utils.PermissionUtil;
import com.goosewaremc.guifortowny.gui.screentracker.ScreenTracker;
import com.goosewaremc.guifortowny.utils.TownUtil;
import com.goosewaremc.guifortowny.utils.TextUtil;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.stream.Collectors;

/** Everything about a nation: viewing any nation, and running your own. */
public final class NationMenu {

	private NationMenu() {}

	public static void noNation(Player player, Runnable back) {
		Resident res = ResidentUtil.resident(player);
		if (res == null)
			return;
		if (res.hasNation()) {
			open(player, res.getNationOrNull(), back);
			return;
		}
		Runnable self = () -> noNation(player, back);
		Screen page = new Screen(LanguageUtil.t("nonation.title", "<gold>Nations")).back(back);
		page.line(res.hasTown()
			? LanguageUtil.t("nonation.body", "Your town isn't part of a nation. The mayor can found one or join an open one.")
			: LanguageUtil.t("nonation.notown", "You need to be in a town before you can be in a nation."));
		foundOrJoinButtons(page, player, res, self);
		page.button(LanguageUtil.t("nonation.invites", "✉ Nation-Join Invites"), (p, v) -> InviteMenu.nationJoin(p, self));
		page.button(LanguageUtil.t("nonation.browse", "☰ Browse nations"), (p, v) -> Hub.open(p, "nations", "allnations"));
		page.open(player);
	}

	/** "Join an open nation" and "Create a nation": only for a mayor whose town has no nation; greyed out otherwise. */
	private static void foundOrJoinButtons(Screen page, Player player, Resident res, Runnable self) {
		Runnable toMyNation = () -> Hub.open(player, "nations", "mynation");
		boolean mayorWithoutNation = res.hasTown() && res.isMayor() && !res.hasNation();
		page.button(LanguageUtil.t("nonation.join", "<green>Join an open nation"), mayorWithoutNation && PermissionUtil.can(player, "nation.join"),
			(p, v) -> ScreenFactory.pick(LanguageUtil.t("nonation.join.title", "Open nations"), null,
				PickerOptions.nationOptions(Nation::isOpen), 0, null, self, (pl, name) -> Action.of("nation join " + name)
					.check(() -> TextUtil.sameName(res.getNationOrNull(), name))
					.ok(LanguageUtil.t("nonation.join.ok", "Your town joined <name>.", "name", name))
					.back(self).then(toMyNation).run(pl)).open(p));
		page.button(LanguageUtil.t("nonation.new", "<green>Create new nation"), mayorWithoutNation && PermissionUtil.can(player, "nation.new"),
			(p, v) -> ScreenFactory.name(LanguageUtil.t("nonation.new.title", "Create a nation"),
				LanguageUtil.t("nonation.new.body", "<gray>Your town becomes the capital."), LanguageUtil.t("nonation.new.label", "Nation name"), self,
				(pl, name) -> Action.of("nation new " + name)
					.confirm(EconomyUtil.eco() ? LanguageUtil.t("nation.new.confirm", "Found the nation <name>? It costs <price> from your town bank.", "name", name, "price", EconomyUtil.money(TownySettings.getNewNationPrice())) : null)
					.check(() -> TextUtil.sameName(res.getNationOrNull(), name))
					.ok(LanguageUtil.t("nonation.new.ok", "The Nation of <name> has been created.", "name", name))
					.back(self).then(toMyNation).run(pl)).open(p));
	}

	/** The main view's "All Nations": the /n list rows with paging and sorting, invites, and found or join a nation. */
	public static void allNations(Screen page, Player player, Resident res, Runnable self) {
		GovList.show(page, player, GovList.Kind.NATIONS, self,
			pg -> {
				pg.button(LanguageUtil.t("allnations.invites", "<green>Nation Join Invites"), (p, v) -> InviteMenu.nationJoin(p, self));
				foundOrJoinButtons(pg, player, res, self);
				pg.pluginButtons(new AllNationsScreenEvent(player));
			});
	}

	public static void open(Player player, Nation nation, Runnable back) {
		if (nation == null)
			return;
		show(new Screen(LanguageUtil.t("nation.title", "<gold><bold><name>", "name", nation.getName())).back(back), player, nation,
			() -> open(player, nation, back), back);
	}

	/** Fills in and opens a nation's overview on the given page (a normal screen, or the main view). */
	public static void show(Screen page, Player player, Nation nation, Runnable self, Runnable back) {
		if (nation == null)
			return;
		if (!TownyUniverse.getInstance().hasNation(nation.getUUID())) {
			back.run();
			return;
		}
		// As /nation <name>: someone else's nation needs the othernation permission.
		if (!nation.hasResident(player.getName()) && !PermissionUtil.can(player, "nation.othernation")) {
			page.line(TextUtil.noPermission());
			page.open(player);
			return;
		}
		// Towny's own status screen (what /nation shows in chat) goes at the top. Like Towny, build it off the
		// main thread, because it asks the economy plugin for the bank balance.
		ScreenTracker.load(player, () -> TownyFormatter.getStatus(nation, player).getFormattedStatusScreen(),
			status -> show(page, player, nation, self, back, status));
	}

	private static void show(Screen page, Player player, Nation nation, Runnable self, Runnable back, Component status) {
		Resident res = ResidentUtil.resident(player);
		if (res == null)
			return;
		if (!TownyUniverse.getInstance().hasNation(nation.getUUID())) {
			back.run();
			return;
		}
		boolean own = nation.equals(res.getNationOrNull());
		Town myTown = res.getTownOrNull();

		page.line(StatusLinks.redirect(status, player, self));
		if (!page.inHub())
			page.bodyWidth(420);

		if (own) {
			// Fixed layout, two per row: buttons the player can't use are greyed out rather than removed.
			page.button(TextUtil.spawnAt(nation), SpawnUtil.canSpawn(player, nation), (p, v) -> Action.of("nation spawn").spawn().back(self).run(p));
			page.button(LanguageUtil.t("nation.board", "✎ Change Board"), PermissionUtil.can(player, "nation.set.board"), (p, v) -> Setting.board(p, nation::getBoard, "nation set board", self));

			page.button(LanguageUtil.t("nation.invite", "<green>✉ Invite Towns"), PermissionUtil.canAny(player, "nation.invite.add", "nation.invite.sent"), (p, v) -> invites(p, nation, self));
			page.button(LanguageUtil.t("nation.bank", "$ Bank"), (p, v) -> bank(p, nation, self));

			page.button(LanguageUtil.t("nation.relbtn.own", "<green>⚔ Allies & enemies"), (p, v) -> relations(p, nation, true, self));
			page.button(LanguageUtil.t("nation.ranks", "★ Ranks"), (p, v) -> ranks(p, nation, self));

			page.button(LanguageUtil.t("nation.toggles", "⚖ Nation rules"), PermissionUtil.canAny(player, "nation.toggle.neutral", "nation.toggle.public", "nation.toggle.open",
				"nation.toggle.taxpercent"), (p, v) -> toggles(p, nation, self));
			page.button(LanguageUtil.t("nation.settings", "⚙ Settings"), PermissionUtil.canAny(player, "nation.set.name", "nation.set.tag", "nation.set.taxes", "nation.set.conqueredtax",
				"nation.set.spawncost", "nation.set.taxpercentcap", "nation.set.mapcolor", "nation.set.capital", "nation.set.spawn"), (p, v) -> settings(p, nation, self));

			page.button(LanguageUtil.t("town.outposts", "➜ Spawn at Outpost"), nation.getTowns().stream().anyMatch(town -> SpawnUtil.canSpawnAtNationOutposts(player, town)) && PermissionUtil.can(player, "nation.outpost.listall"),
				(p, v) -> outposts(p, nation, self));
			page.button(LanguageUtil.t("nation.merge", "<green>⚭ Merge other nation in"), PermissionUtil.can(player, "nation.merge"), (p, v) -> ScreenFactory.pick(LanguageUtil.t("nation.merge.title", "Merge other nation in"),
				LanguageUtil.t("nation.merge.hint", "<gray>The other nation's leader has to accept."), PickerOptions.nationOptions(n -> !n.equals(nation)), 0, null, self,
				(pl, name) -> Action.of("nation merge " + name)
					.confirm(LanguageUtil.t("nation.merge.confirm", "Merge <name> into your nation? Its leader will be asked to accept.", "name", name)).back(self).run(pl)).open(p));

			page.button(LanguageUtil.t("nation.sanctions", "<red>Sanctioned towns"), PermissionUtil.can(player, "nation.sanctiontown"), (p, v) -> ManagedList.open(p, new ManagedList.Spec(
				LanguageUtil.t("nation.sanctions.title", "Sanctioned towns"),
				LanguageUtil.t("nation.sanctions.hint", "<gray>Sanctioned towns can't join your nation and are treated as outsiders."),
				() -> nation.getSanctionedTowns().stream().map(Town::getName).toList(),
				() -> PickerOptions.townOptions(t -> !nation.hasTown(t)), true,
				n -> "nation sanctiontown add " + n, n -> "nation sanctiontown remove " + n,
				n -> {
					Town t = TownUtil.town(n);
					return t != null && nation.hasSanctionedTown(t);
				}, null), self));

			// Last: the leader can delete the nation; another town's mayor can take their town out of it.
			if (!nation.isKing(res) && myTown != null && res.isMayor() && !nation.isCapital(myTown))
				page.button(LanguageUtil.t("nation.leave", "<red>Leave the nation"), PermissionUtil.can(player, "nation.leave"), (p, v) -> Action.of("nation leave")
					.confirm(LanguageUtil.t("nation.leave.confirm", "Take your town out of <name>?", "name", nation.getName()))
					.check(() -> !myTown.hasNation()).ok(LanguageUtil.t("nation.leave.ok", "Your town left <name>.", "name", nation.getName()))
					.back(self).then(() -> Hub.open(p)).run(p));
			else
				page.button(LanguageUtil.t("nation.delete", "<red>Delete nation"), nation.isKing(res) && PermissionUtil.can(player, "nation.delete"), (p, v) -> Action.of("nation delete")
					.confirm(LanguageUtil.t("nation.delete.confirm", "<red><bold>You are about to disband your nation, <name>.</bold></red> Every town in it, yours included, will be left without a nation, and its alliances and enemies are gone.", "name", nation.getName()))
					.check(() -> !TownyUniverse.getInstance().hasNation(nation.getUUID())).ok(LanguageUtil.t("nation.delete.ok", "<name> has been disbanded.", "name", nation.getName()))
					.back(self).then(() -> Hub.open(p)).run(p));
		} else {
			page.button(TextUtil.spawnAt(nation), SpawnUtil.canSpawn(player, nation), (p, v) -> Action.of("nation spawn " + nation.getName() + " -ignore").confirm(EconomyUtil.spawnQuestion(p, nation)).spawn().back(self).run(p));
			page.button(LanguageUtil.t("bank.baltop", "$ Richest members"), EconomyUtil.eco() && PermissionUtil.can(player, "nation.baltop"),
				(p, v) -> TownMenu.baltop(p, nation.getName(), nation::getResidents, self));
			if (myTown != null && res.isMayor() && !myTown.hasNation() && nation.isOpen() && PermissionUtil.can(player, "nation.join"))
				page.button(LanguageUtil.t("nation.join", "<green>Join this nation"), (p, v) -> Action.of("nation join " + nation.getName())
					.check(() -> nation.hasTown(myTown)).ok(LanguageUtil.t("nonation.join.ok", "Your town joined <name>.", "name", nation.getName()))
					.back(self).then(() -> Hub.open(p, "nations", "mynation")).run(p));
		}
		// Buttons other plugins add always go last.
		page.pluginButtons(new NationScreenEvent(player, nation, own));
		page.open(player);
	}

	public static void towns(Player player, Nation nation, Runnable back) {
		if (!PermissionUtil.can(player, "nation.townlist")) {
			ScreenFactory.noPermission(back).open(player);
			return;
		}
		Runnable self = () -> towns(player, nation, back);
		Resident res = ResidentUtil.resident(player);
		boolean canKick = res != null && nation.equals(res.getNationOrNull()) && PermissionUtil.can(player, "nation.kick");
		List<PickerOptions.Option> options = nation.getTowns().stream()
			.sorted(java.util.Comparator.comparing((Town t) -> !nation.isCapital(t)).thenComparing(Town::getName, String.CASE_INSENSITIVE_ORDER))
			.map(t -> new PickerOptions.Option(t.getName(), Component.text(t.getName() + (nation.isCapital(t) ? " ★" : "")),
				nation.isCapital(t)
					? LanguageUtil.t("nation.towns.tip.capital", "Capital • <residents> resident(s)", "residents", t.getNumResidents())
					: LanguageUtil.t("nation.towns.tip", "<residents> resident(s)", "residents", t.getNumResidents())))
			.toList();
		ScreenFactory.pick(LanguageUtil.t("nation.towns.title", "<gold><name>: towns", "name", nation.getName()),
			canKick
				? LanguageUtil.t("nation.towns.hint.kick", "<gray><n> town(s). ★ marks the capital.<newline>Click a town to open it, or to remove it from the nation.", "n", options.size())
				: LanguageUtil.t("nation.towns.hint", "<gray><n> town(s). ★ marks the capital.<newline>Click a town to open it.", "n", options.size()),
			options, 0, null, back, (p, name) -> {
				Town town = TownUtil.town(name);
				if (town == null)
					return;
				if (canKick && !nation.isCapital(town)) {
					new Screen(LanguageUtil.t("nation.town.title", "<gold><name>", "name", name))
						.line(LanguageUtil.t("nation.town.body", "<white><name></white> has <residents> resident(s).", "name", name, "residents", town.getNumResidents()))
						.button(LanguageUtil.t("nation.town.view", "⌂ Open <name>", "name", name), (pl, v) -> TownMenu.open(pl, town, self))
						.button(LanguageUtil.t("nation.town.kick", "<red>Remove from nation"), (pl, v) -> ScreenFactory.confirm(LanguageUtil.t("nation.town.kick.title", "Remove from nation"),
							LanguageUtil.t("nation.town.kick.q", "Remove <name> from <nation>?", "name", name, "nation", nation.getName()), self,
							() -> Action.of("nation kick " + name).check(() -> !nation.hasTown(town))
								.ok(LanguageUtil.t("nation.town.kick.ok", "<name> was removed from the nation.", "name", name)).back(self).run(pl)).open(pl))
						.back(self).open(p);
				} else {
					TownMenu.open(p, town, self);
				}
			}).open(player);
	}

	public static void relations(Player player, Nation nation, boolean own, Runnable back) {
		Runnable self = () -> relations(player, nation, own, back);
		Screen page = new Screen(LanguageUtil.t("nation.rel.title", "<gold><name>: relations", "name", nation.getName())).back(back).refresh(self);
		page.line(PermissionUtil.can(player, "nation.allylist")
			? LanguageUtil.t("nation.rel.allies", "<green>Allies:</green> <list>", "list", nationNames(nation.getAllies()))
			: LanguageUtil.t("nation.rel.allies.noperm", "<green>Allies:</green> <red>no permission"));
		page.line(PermissionUtil.can(player, "nation.enemylist")
			? LanguageUtil.t("nation.rel.enemies", "<red>Enemies:</red> <list>", "list", nationNames(nation.getEnemies()))
			: LanguageUtil.t("nation.rel.enemies.noperm", "<red>Enemies:</red> <red>no permission"));
		if (own) {
			page.button(LanguageUtil.t("nation.rel.allies.btn", "<green>Manage allies"), PermissionUtil.canAny(player, "nation.ally.add", "nation.ally.remove"), (p, v) -> ManagedList.open(p, new ManagedList.Spec(
				LanguageUtil.t("nation.rel.allies.title", "Allies"),
				LanguageUtil.t("nation.rel.allies.hint", "<gray>Adding sends an alliance request; the other leader has to accept."),
				() -> nation.getAllies().stream().map(Nation::getName).toList(),
				() -> PickerOptions.nationOptions(n -> !n.equals(nation) && !nation.hasAlly(n)), true,
				PermissionUtil.can(p, "nation.ally.add") ? n -> "nation ally add " + n : null,
				PermissionUtil.can(p, "nation.ally.remove") ? n -> "nation ally remove " + n : null,
				n -> {
					Nation other = NationUtil.nation(n);
					return other != null && (nation.hasAlly(other)
						|| nation.getSentAllyInvites().stream().anyMatch(i -> i.getReceiver().getName().equalsIgnoreCase(n)));
				}, null), self));
			page.button(LanguageUtil.t("nation.rel.enemies.btn", "<red>Manage enemies"), PermissionUtil.can(player, "nation.enemy"), (p, v) -> ManagedList.open(p, new ManagedList.Spec(
				LanguageUtil.t("nation.rel.enemies.title", "Enemies"), null,
				() -> nation.getEnemies().stream().map(Nation::getName).toList(),
				() -> PickerOptions.nationOptions(n -> !n.equals(nation) && !nation.hasEnemy(n)), true,
				n -> "nation enemy add " + n, n -> "nation enemy remove " + n,
				n -> {
					Nation other = NationUtil.nation(n);
					return other != null && nation.hasEnemy(other);
				}, null), self));
			page.button(LanguageUtil.t("nation.rel.sent", "✉ Ally requests sent (<n>)", "n", nation.getSentAllyInvites().size()),
				PermissionUtil.can(player, "nation.ally.sent"), (p, v) -> InviteMenu.allySent(p, nation, self));
			page.button(LanguageUtil.t("nation.rel.received", "✉ Ally requests received (<n>)", "n", allyRequests(nation).size()),
				PermissionUtil.canAny(player, "nation.ally.received", "nation.ally.accept", "nation.ally.deny"), (p, v) -> InviteMenu.allyReceived(p, nation, self));
		}
		page.open(player);
	}

	private static String nationNames(List<Nation> nations) {
		return nations.isEmpty() ? "-" : nations.stream().map(Nation::getName).sorted(String.CASE_INSENSITIVE_ORDER).collect(Collectors.joining(", "));
	}

	public static void bank(Player player, Nation nation, Runnable back) {
		Runnable self = () -> bank(player, nation, back);
		Screen page = new Screen(LanguageUtil.t("nation.bank.title", "<gold><name>: bank", "name", nation.getName())).back(back);
		if (!EconomyUtil.eco()) {
			page.line(LanguageUtil.t("bank.noeco", "<gray>This server has no economy, so there's no bank."));
			page.open(player);
			return;
		}
		page.line(LanguageUtil.t("bank.balance", "Balance: <white><money>", "money", EconomyUtil.balance(nation)));
		if (nation.getBankCap() > 0)
			page.line(LanguageUtil.t("bank.cap", "Limit: <white><money>", "money", EconomyUtil.money(nation.getBankCap())));
		page.line(LanguageUtil.t("bank.upkeep", "Daily upkeep: <white><money>", "money", EconomyUtil.money(TownySettings.getNationUpkeepCost(nation))));
		TownMenu.bankButtons(page, player, "nation", nation, nation::getResidents, self);
		page.open(player);
	}

	public static void settings(Player player, Nation nation, Runnable back) {
		Runnable self = () -> settings(player, nation, back);
		Screen page = new Screen(LanguageUtil.t("nation.settings.title", "<gold><name>: settings", "name", nation.getName())).back(back);
		Setting.name(page, player, "nation.set.name", LanguageUtil.t("nation.set.name", "Nation name"), nation::getName, "nation set name", self);
		Setting.text(page, player, "nation.set.tag", LanguageUtil.t("nation.set.tag", "Tag (up to <n> letters)", "n", TownySettings.getMaxTagLength()), nation::getTag, Math.max(1, TownySettings.getMaxTagLength()), false, "nation set tag", "clear", self);
		Setting.number(page, player, "nation.set.taxes", LanguageUtil.t("nation.set.taxes", "Town tax"), nation::getTaxes, false, "nation set taxes", self);
		Setting.number(page, player, "nation.set.conqueredtax", LanguageUtil.t("nation.set.conqueredtax", "Conquered town tax"), nation::getConqueredTax, false, "nation set conqueredtax", self);
		Setting.number(page, player, "nation.set.spawncost", LanguageUtil.t("nation.set.spawncost", "Spawn cost"), nation::getSpawnCost, false, "nation set spawncost", self);
		Setting.number(page, player, "nation.set.taxpercentcap", LanguageUtil.t("nation.set.taxcap", "Max % tax"), nation::getMaxPercentTaxAmount, false, "nation set taxpercentcap", self);
		page.button(LanguageUtil.t("nation.set.capital", "Change capital"), PermissionUtil.can(player, "nation.set.capital"), (p, v) -> ScreenFactory.pick(LanguageUtil.t("nation.set.capital", "Change capital"), null,
			PickerOptions.townOptions(t -> nation.hasTown(t) && !nation.isCapital(t)), 0, null, self, (pl, name) -> Action.of("nation set capital " + name)
				.confirm(LanguageUtil.t("nation.capital.confirm", "Make <name> the capital? Its mayor will lead the nation.", "name", name))
				.check(() -> TextUtil.sameName(nation.getCapital(), name))
				.ok(LanguageUtil.t("nation.set.capital.ok", "<name> is now the capital.", "name", name)).back(self).run(pl)).open(p));
		page.button(LanguageUtil.t("nation.set.spawn", "Set nation spawn here"), PermissionUtil.can(player, "nation.set.spawn"), (p, v) -> Action.of("nation set spawn").back(self).run(p));
		Map<String, String> colours = TownySettings.getNationColorsMap();
		page.button(LanguageUtil.t("nation.set.mapcolor", "Map colour"), PermissionUtil.can(player, "nation.set.mapcolor"), (p, v) -> ScreenFactory.pick(LanguageUtil.t("nation.set.mapcolor", "Map colour"), null,
			PickerOptions.stringOptions(new TreeMap<>(colours).keySet()), 0, null, self, (pl, colour) -> Action.of("nation set mapcolor " + colour)
				.check(() -> Objects.equals(nation.getMapColorHexCode(), colours.get(colour)))
				.ok(LanguageUtil.t("setting.updated", "<label> updated.", "label", LanguageUtil.t("nation.set.mapcolor", "Map colour"))).back(self).run(pl)).open(p));
		page.open(player);
	}

	public static void toggles(Player player, Nation nation, Runnable back) {
		List<ScreenFactory.Toggle> toggles = new ArrayList<>();
		if (PermissionUtil.can(player, "nation.toggle.neutral"))
			toggles.add(new ScreenFactory.Toggle(LanguageUtil.t("nation.toggle.neutral", "Peaceful"), nation::isNeutral, on -> "nation toggle neutral " + (on ? "on" : "off")));
		if (PermissionUtil.can(player, "nation.toggle.public"))
			toggles.add(new ScreenFactory.Toggle(LanguageUtil.t("nation.toggle.public", "Public (others can see spawn & teleport)"), nation::isPublic, on -> "nation toggle public " + (on ? "on" : "off")));
		if (PermissionUtil.can(player, "nation.toggle.open"))
			toggles.add(new ScreenFactory.Toggle(LanguageUtil.t("nation.toggle.open", "Open (any town can join)"), nation::isOpen, on -> "nation toggle open " + (on ? "on" : "off")));
		if (PermissionUtil.can(player, "nation.toggle.taxpercent"))
			toggles.add(new ScreenFactory.Toggle(LanguageUtil.t("nation.toggle.taxpercent", "Tax is a percentage"), nation::isTaxPercentage, on -> "nation toggle taxpercent " + (on ? "on" : "off")));
		ScreenFactory.toggles(LanguageUtil.t("nation.toggles.title", "<gold><name>: rules", "name", nation.getName()), null, toggles, back, null).open(player);
	}

	public static void ranks(Player player, Nation nation, Runnable back) {
		Runnable self = () -> ranks(player, nation, back);
		Screen page = new Screen(LanguageUtil.t("nation.ranks.title", "<gold><name>: ranks", "name", nation.getName())).back(back);
		List<String> ranks = com.palmergames.bukkit.towny.permissions.TownyPerms.getNationRanks(nation);
		boolean rankList = PermissionUtil.can(player, "nation.ranklist");
		if (ranks.isEmpty())
			page.line(LanguageUtil.t("nation.ranks.none", "<gray>This server has no nation ranks."));
		for (String rank : rankList ? ranks : List.<String>of()) {
			String members = nation.getRank(rank).stream().map(Resident::getName).sorted(String.CASE_INSENSITIVE_ORDER).collect(Collectors.joining(", "));
			page.line(LanguageUtil.t("town.ranks.line", "<yellow><rank>:</yellow> <members>", "rank", rank, "members", members.isEmpty() ? "-" : members));
		}
		if (!ranks.isEmpty())
			page.line(LanguageUtil.t("nation.ranks.hint", "<gray>Click a rank to see who holds it, and to give or take it away."));
		for (String rank : ranks)
			ManagedList.rankButton(page, player, "nation", rank, nation::getResidents, Resident::hasNationRank, self);
		page.open(player);
	}

	static List<Invite> allyRequests(Nation nation) {
		List<Invite> list = new ArrayList<>();
		for (Invite invite : nation.getReceivedInvites())
			if (invite.getSender() instanceof Nation)
				list.add(invite);
		return list;
	}

	/** Invite towns to the nation, or see (and withdraw) the invites already sent. */
	private static void invites(Player player, Nation nation, Runnable back) {
		Runnable self = () -> invites(player, nation, back);
		new Screen(LanguageUtil.t("nation.invites.title", "<gold><name>: invite towns", "name", nation.getName()))
			.line(LanguageUtil.t("nation.invites.count", "Invites waiting for an answer: <white><n>", "n", nation.getSentInvites().size()))
			.button(LanguageUtil.t("nation.invites.add", "<green>Invite towns to nation"), PermissionUtil.can(player, "nation.invite.add"), (p, v) -> ScreenFactory.pick(LanguageUtil.t("nation.invite.title", "Invite a town"), LanguageUtil.t("nation.invite.hint", "<gray>Towns without a nation are listed."),
				PickerOptions.townOptions(t -> !t.hasNation()), 0, LanguageUtil.t("nation.invite.type", "Town name"), self, (pl, name) -> Action.of("nation invite " + name)
					.check(() -> nation.getSentInvites().stream().anyMatch(i -> i.getReceiver().getName().equalsIgnoreCase(name)) || nation.hasTown(name))
					.ok(LanguageUtil.t("nation.invite.ok", "Invite sent to <name>.", "name", name)).back(self).run(pl)).open(p))
			.button(LanguageUtil.t("nation.invites.sent", "View invites sent by nation"), PermissionUtil.can(player, "nation.invite.sent"), (p, v) -> InviteMenu.sentByNation(p, nation, self))
			.refresh(self).back(back)
			.open(player);
	}

	/** The question about what it costs to travel to an outpost, given as "town number"; null if it's free. */
	private static @Nullable Component spawnQuestion(Player player, String outpost) {
		Town town = TownyAPI.getInstance().getTown(outpost.split(" ")[0]);
		return town == null ? null : EconomyUtil.spawnQuestion(player, town);
	}

	/** Every outpost in the nation the player can spawn at; click one to travel there. */
	private static void outposts(Player player, Nation nation, Runnable back) {
		if (!PermissionUtil.can(player, "nation.outpost.listall")) {
			ScreenFactory.noPermission(back).open(player);
			return;
		}
		List<PickerOptions.Option> options = new ArrayList<>();
		for (Town town : nation.getTowns().stream().sorted(java.util.Comparator.comparing(Town::getName, String.CASE_INSENSITIVE_ORDER))
			.filter(town -> SpawnUtil.canSpawnAtNationOutposts(player, town)).toList())
			TownUtil.outposts(town).forEach((number, label) -> options.add(new PickerOptions.Option(town.getName() + " " + number,
				LanguageUtil.t("nation.outposts.line", "<town>: <outpost>", "town", town.getName(), "outpost", label), null)));
		ScreenFactory.pick(LanguageUtil.t("nation.outposts.title", "<gold><name>: town outposts", "name", nation.getName()),
			options.isEmpty() ? LanguageUtil.t("nation.outposts.none", "<gray>No town in the nation has an outpost.")
				: LanguageUtil.t("nation.outposts.hint", "<gray>Click one to travel there."),
			options, 0, null, back, (p, outpost) -> Action.of("nation townoutposts " + outpost)
				.confirm(spawnQuestion(p, outpost)).spawn().back(back).run(p)).open(player);
	}
}
