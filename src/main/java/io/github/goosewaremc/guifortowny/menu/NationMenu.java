package io.github.goosewaremc.guifortowny.menu;

import com.palmergames.bukkit.towny.TownyUniverse;
import com.palmergames.bukkit.towny.TownySettings;
import com.palmergames.bukkit.towny.invites.Invite;
import com.palmergames.bukkit.towny.TownyFormatter;
import com.palmergames.bukkit.towny.object.Nation;
import com.palmergames.bukkit.towny.object.Resident;
import com.palmergames.bukkit.towny.object.Town;
import io.github.goosewaremc.guifortowny.GUIForTowny;
import io.github.goosewaremc.guifortowny.action.Act;
import io.github.goosewaremc.guifortowny.ui.Args;
import io.github.goosewaremc.guifortowny.ui.Forms;
import io.github.goosewaremc.guifortowny.ui.L;
import io.github.goosewaremc.guifortowny.ui.Page;
import io.github.goosewaremc.guifortowny.ui.Pickers;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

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
		Resident res = Tw.resident(player);
		if (res == null)
			return;
		if (res.hasNation()) {
			open(player, res.getNationOrNull(), back);
			return;
		}
		Runnable self = () -> noNation(player, back);
		Page page = new Page(L.t("nonation.title", "<gold>Nations")).back(back);
		page.line(res.hasTown()
			? L.t("nonation.body", "Your town isn't part of a nation. The mayor can found one or join an open one.")
			: L.t("nonation.notown", "You need to be in a town before you can be in a nation."));
		foundOrJoinButtons(page, player, res, self);
		page.button(L.t("nonation.invites", "✉ Nation-Join Invites"), (p, v) -> InviteMenu.nationJoin(p, self));
		page.button(L.t("nonation.browse", "☰ Browse nations"), (p, v) -> Hub.open(p, "nations", "allnations"));
		page.open(player);
	}

	/** "Join an open nation" and "Create a nation": only for a mayor whose town has no nation; greyed out otherwise. */
	private static void foundOrJoinButtons(Page page, Player player, Resident res, Runnable self) {
		Runnable toMyNation = () -> Hub.open(player, "nations", "mynation");
		boolean mayorWithoutNation = res.hasTown() && res.isMayor() && !res.hasNation();
		page.button(L.t("nonation.join", "<green>Join an open nation"), mayorWithoutNation && Tw.can(player, "nation.join"),
			(p, v) -> Pickers.pick(p, L.t("nonation.join.title", "Open nations"), null,
				Tw.nationOptions(Nation::isOpen), 0, null, self, (pl, name) -> Act.of("nation join " + name)
					.check(() -> Tw.sameName(res.getNationOrNull(), name))
					.ok(L.t("nonation.join.ok", "Your town joined <name>.", "name", name))
					.back(self).then(toMyNation).run(pl)));
		page.button(L.t("nonation.new", "<green>Create new nation"), mayorWithoutNation && Tw.can(player, "nation.new"),
			(p, v) -> Forms.name(p, L.t("nonation.new.title", "Create a nation"),
				L.t("nonation.new.body", "<gray>Your town becomes the capital."), L.t("nonation.new.label", "Nation name"), self,
				(pl, name) -> Act.of("nation new " + name)
					.confirm(Tw.eco() ? L.t("nation.new.confirm", "Found the nation <name>? It costs <price>.", "name", name, "price", Tw.money(TownySettings.getNewNationPrice())) : null)
					.check(() -> Tw.sameName(res.getNationOrNull(), name))
					.ok(L.t("nonation.new.ok", "The Nation of <name> has been created.", "name", name))
					.back(self).then(toMyNation).run(pl)));
	}

	/** The main view's "All Nations": the /n list rows with paging and sorting, invites, and found or join a nation. */
	public static void allNations(Page page, Player player, Resident res, Runnable self) {
		GovList.show(page, player, GovList.Kind.NATIONS, self,
			pg -> {
				pg.button(L.t("allnations.invites", "<green>Nation Join Invites"), (p, v) -> InviteMenu.nationJoin(p, self));
				foundOrJoinButtons(pg, player, res, self);
			});
	}

	public static void open(Player player, Nation nation, Runnable back) {
		if (nation == null)
			return;
		show(new Page(L.t("nation.title", "<gold><bold><name>", "name", nation.getName())).back(back), player, nation,
			() -> open(player, nation, back), back);
	}

	/** Fills in and opens a nation's overview on the given page (a normal screen, or the main view). */
	public static void show(Page page, Player player, Nation nation, Runnable self, Runnable back) {
		if (nation == null)
			return;
		if (!TownyUniverse.getInstance().hasNation(nation.getUUID())) {
			back.run();
			return;
		}
		// As /nation <name>: someone else's nation needs the othernation permission.
		if (!nation.hasResident(player.getName()) && !Tw.can(player, "nation.othernation")) {
			page.line(Tw.noPermission());
			page.open(player);
			return;
		}
		// Towny's own status screen (what /nation shows in chat) goes at the top. Like Towny, build it off the
		// main thread, because it asks the economy plugin for the bank balance.
		Bukkit.getAsyncScheduler().runNow(GUIForTowny.get(), task -> {
			Component status = TownyFormatter.getStatus(nation, player).getFormattedStatusScreen();
			GUIForTowny.sync(player, () -> show(page, player, nation, self, back, status));
		});
	}

	private static void show(Page page, Player player, Nation nation, Runnable self, Runnable back, Component status) {
		Resident res = Tw.resident(player);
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
			page.button(Tw.spawnAt(nation), (p, v) -> Tw.spawn(p, "nation spawn", self).run(p));
			page.button(L.t("nation.say", "✎ Message nation"), Tw.can(player, "nation.say"), (p, v) -> Forms.text(p, L.t("nation.say.title", "Message your nation"), null,
				L.t("town.say.label", "Message"), "", 256, false, self, (pl, msg) -> {
					String text = Args.text(msg);
					if (text.isEmpty()) self.run();
					else Act.of("nation say " + text).replyIsEcho().ok(L.t("nation.say.sent", "Nation message sent.")).back(self).run(pl);
				}));

			page.button(L.t("nation.bank", "$ Bank"), (p, v) -> bank(p, nation, self));
			page.button(L.t("nation.board", "✎ Change Board"), Tw.can(player, "nation.set.board"), (p, v) -> Setting.board(p, nation::getBoard, "nation set board", self));

			page.button(L.t("nation.toggles", "⚖ Nation rules"), Tw.canAny(player, "nation.toggle.neutral", "nation.toggle.public", "nation.toggle.open",
				"nation.toggle.taxpercent"), (p, v) -> toggles(p, nation, self));
			page.button(L.t("nation.relbtn.own", "<green>⚔ Allies & enemies"), (p, v) -> relations(p, nation, true, self));

			page.button(L.t("nation.ranks", "★ Ranks"), (p, v) -> ranks(p, nation, self));
			page.button(L.t("nation.settings", "⚙ Settings"), Tw.canAny(player, "nation.set.name", "nation.set.tag", "nation.set.taxes", "nation.set.conqueredtax",
				"nation.set.spawncost", "nation.set.taxpercentcap", "nation.set.mapcolor", "nation.set.capital", "nation.set.spawn"), (p, v) -> settings(p, nation, self));

			page.button(L.t("nation.invite", "<green>✉ Invite Towns"), Tw.canAny(player, "nation.invite.add", "nation.invite.sent"), (p, v) -> invites(p, nation, self));
			page.button(L.t("nation.sanctions", "<red>Sanctioned towns"), Tw.can(player, "nation.sanctiontown"), (p, v) -> ManagedList.open(p, new ManagedList.Spec(
				L.t("nation.sanctions.title", "Sanctioned towns"),
				L.t("nation.sanctions.hint", "<gray>Sanctioned towns can't join your nation and are treated as outsiders."),
				() -> nation.getSanctionedTowns().stream().map(Town::getName).toList(),
				() -> Tw.townOptions(t -> !nation.hasTown(t)), true,
				n -> "nation sanctiontown add " + n, n -> "nation sanctiontown remove " + n,
				n -> {
					Town t = Tw.town(n);
					return t != null && nation.hasSanctionedTown(t);
				}, null), self));

			page.button(L.t("nation.merge", "<green>⚭ Merge other nation in"), Tw.can(player, "nation.merge"), (p, v) -> Pickers.pick(p, L.t("nation.merge", "Merge other nation in"),
				L.t("nation.merge.hint", "<gray>The other nation's leader has to accept."), Tw.nationOptions(n -> !n.equals(nation)), 0, null, self,
				(pl, name) -> Act.of("nation merge " + name)
					.confirm(L.t("nation.merge.confirm", "Merge <name> into your nation? Its leader will be asked to accept.", "name", name)).back(self).run(pl)));
			// Last: the leader can delete the nation; another town's mayor can take their town out of it.
			if (!nation.isKing(res) && myTown != null && res.isMayor() && !nation.isCapital(myTown))
				page.button(L.t("nation.leave", "<red>Leave the nation"), Tw.can(player, "nation.leave"), (p, v) -> Act.of("nation leave")
					.confirm(L.t("nation.leave.confirm", "Take your town out of <name>?", "name", nation.getName()))
					.check(() -> !myTown.hasNation()).ok(L.t("nation.leave.ok", "Your town left <name>.", "name", nation.getName()))
					.back(self).then(() -> Hub.open(p)).run(p));
			else
				page.button(L.t("nation.delete", "<red>Delete nation"), nation.isKing(res) && Tw.can(player, "nation.delete"), (p, v) -> Act.of("nation delete")
					.confirm(L.t("nation.delete.confirm", "<red><bold>You are about to disband your nation, <name>.</bold></red> Every town in it, yours included, will be left without a nation, and its alliances and enemies are gone.", "name", nation.getName()))
					.check(() -> !TownyUniverse.getInstance().hasNation(nation.getUUID())).ok(L.t("nation.delete.ok", "<name> has been disbanded.", "name", nation.getName()))
					.back(self).then(() -> Hub.open(p)).run(p));
		} else {
			page.button(Tw.spawnAt(nation), (p, v) -> Tw.spawn(p, "nation spawn " + nation.getName(), self).run(p));
			page.button(L.t("bank.baltop", "$ Richest members"), Tw.eco() && Tw.can(player, "nation.baltop"),
				(p, v) -> TownMenu.baltop(p, nation.getName(), nation::getResidents, self));
			if (myTown != null && res.isMayor() && !myTown.hasNation() && nation.isOpen() && Tw.can(player, "nation.join"))
				page.button(L.t("nation.join", "<green>Join this nation"), (p, v) -> Act.of("nation join " + nation.getName())
					.check(() -> nation.hasTown(myTown)).ok(L.t("nonation.join.ok", "Your town joined <name>.", "name", nation.getName()))
					.back(self).then(() -> Hub.open(p, "nations", "mynation")).run(p));
		}
		// Buttons other plugins add always go last.
		Tw.pluginButtons(page, new io.github.goosewaremc.guifortowny.api.event.NationScreenEvent(player, nation, own));
		page.open(player);
	}

	public static void towns(Player player, Nation nation, Runnable back) {
		if (!Tw.can(player, "nation.townlist")) {
			Tw.noPermission(player, back);
			return;
		}
		Runnable self = () -> towns(player, nation, back);
		Resident res = Tw.resident(player);
		boolean canKick = res != null && nation.equals(res.getNationOrNull()) && Tw.can(player, "nation.kick");
		List<Pickers.Option> options = nation.getTowns().stream()
			.sorted(java.util.Comparator.comparing((Town t) -> !nation.isCapital(t)).thenComparing(Town::getName, String.CASE_INSENSITIVE_ORDER))
			.map(t -> new Pickers.Option(t.getName(), Component.text(t.getName() + (nation.isCapital(t) ? " ★" : "")),
				nation.isCapital(t)
					? L.t("nation.towns.tip.capital", "Capital • <residents> resident(s)", "residents", t.getNumResidents())
					: L.t("nation.towns.tip", "<residents> resident(s)", "residents", t.getNumResidents())))
			.toList();
		Pickers.pick(player, L.t("nation.towns.title", "<gold><name>: towns", "name", nation.getName()),
			canKick
				? L.t("nation.towns.hint.kick", "<gray><n> town(s). ★ marks the capital.<newline>Click a town to open it, or to remove it from the nation.", "n", options.size())
				: L.t("nation.towns.hint", "<gray><n> town(s). ★ marks the capital.<newline>Click a town to open it.", "n", options.size()),
			options, 0, null, back, (p, name) -> {
				Town town = Tw.town(name);
				if (town == null)
					return;
				if (canKick && !nation.isCapital(town)) {
					new Page(L.t("nation.town.title", "<gold><name>", "name", name))
						.line(L.t("nation.town.body", "<white><name></white> has <residents> resident(s).", "name", name, "residents", town.getNumResidents()))
						.button(L.t("nation.town.view", "⌂ Open <name>", "name", name), (pl, v) -> TownMenu.open(pl, town, self))
						.button(L.t("nation.town.kick", "<red>Remove from nation"), (pl, v) -> Forms.confirm(pl, L.t("nation.town.kick.title", "Remove from nation"),
							L.t("nation.town.kick.q", "Remove <name> from <nation>?", "name", name, "nation", nation.getName()), self,
							() -> Act.of("nation kick " + name).check(() -> !nation.hasTown(town))
								.ok(L.t("nation.town.kick.ok", "<name> was removed from the nation.", "name", name)).back(self).run(pl)))
						.back(self).open(p);
				} else {
					TownMenu.open(p, town, self);
				}
			});
	}

	public static void relations(Player player, Nation nation, boolean own, Runnable back) {
		Runnable self = () -> relations(player, nation, own, back);
		Page page = new Page(L.t("nation.rel.title", "<gold><name>: relations", "name", nation.getName())).back(back).refresh(self);
		page.line(Tw.can(player, "nation.allylist")
			? L.t("nation.rel.allies", "<green>Allies:</green> <list>", "list", nationNames(nation.getAllies()))
			: L.t("nation.rel.allies.noperm", "<green>Allies:</green> <red>no permission"));
		page.line(Tw.can(player, "nation.enemylist")
			? L.t("nation.rel.enemies", "<red>Enemies:</red> <list>", "list", nationNames(nation.getEnemies()))
			: L.t("nation.rel.enemies.noperm", "<red>Enemies:</red> <red>no permission"));
		if (own) {
			page.button(L.t("nation.rel.allies.btn", "<green>Manage allies"), Tw.canAny(player, "nation.ally.add", "nation.ally.remove"), (p, v) -> ManagedList.open(p, new ManagedList.Spec(
				L.t("nation.rel.allies.title", "Allies"),
				L.t("nation.rel.allies.hint", "<gray>Adding sends an alliance request; the other leader has to accept."),
				() -> nation.getAllies().stream().map(Nation::getName).toList(),
				() -> Tw.nationOptions(n -> !n.equals(nation) && !nation.hasAlly(n)), true,
				Tw.can(p, "nation.ally.add") ? n -> "nation ally add " + n : null,
				Tw.can(p, "nation.ally.remove") ? n -> "nation ally remove " + n : null,
				n -> {
					Nation other = Tw.nation(n);
					return other != null && (nation.hasAlly(other)
						|| nation.getSentAllyInvites().stream().anyMatch(i -> i.getReceiver().getName().equalsIgnoreCase(n)));
				}, null), self));
			page.button(L.t("nation.rel.enemies.btn", "<red>Manage enemies"), Tw.can(player, "nation.enemy"), (p, v) -> ManagedList.open(p, new ManagedList.Spec(
				L.t("nation.rel.enemies.title", "Enemies"), null,
				() -> nation.getEnemies().stream().map(Nation::getName).toList(),
				() -> Tw.nationOptions(n -> !n.equals(nation) && !nation.hasEnemy(n)), true,
				n -> "nation enemy add " + n, n -> "nation enemy remove " + n,
				n -> {
					Nation other = Tw.nation(n);
					return other != null && nation.hasEnemy(other);
				}, null), self));
			page.button(L.t("nation.rel.sent", "✉ Alliance Requests Sent (<n>)", "n", nation.getSentAllyInvites().size()),
				Tw.can(player, "nation.ally.sent"), (p, v) -> InviteMenu.allySent(p, nation, self));
			page.button(L.t("nation.rel.received", "✉ Alliance Requests Received (<n>)", "n", allyRequests(nation).size()),
				Tw.canAny(player, "nation.ally.received", "nation.ally.accept", "nation.ally.deny"), (p, v) -> InviteMenu.allyReceived(p, nation, self));
		}
		page.open(player);
	}

	private static String nationNames(List<Nation> nations) {
		return nations.isEmpty() ? "-" : nations.stream().map(Nation::getName).sorted(String.CASE_INSENSITIVE_ORDER).collect(Collectors.joining(", "));
	}

	public static void bank(Player player, Nation nation, Runnable back) {
		Runnable self = () -> bank(player, nation, back);
		Page page = new Page(L.t("nation.bank.title", "<gold><name>: bank", "name", nation.getName())).back(back);
		if (!Tw.eco()) {
			page.line(L.t("bank.noeco", "<gray>This server has no economy, so there's no bank."));
			page.open(player);
			return;
		}
		page.line(L.t("bank.balance", "Balance: <white><money>", "money", Tw.balance(nation)));
		if (nation.getBankCap() > 0)
			page.line(L.t("bank.cap", "Limit: <white><money>", "money", Tw.money(nation.getBankCap())));
		page.line(L.t("bank.upkeep", "Daily upkeep: <white><money>", "money", Tw.money(TownySettings.getNationUpkeepCost(nation))));
		TownMenu.bankButtons(page, player, "nation", nation, nation::getResidents, self);
		page.open(player);
	}

	public static void settings(Player player, Nation nation, Runnable back) {
		Runnable self = () -> settings(player, nation, back);
		Page page = new Page(L.t("nation.settings.title", "<gold><name>: settings", "name", nation.getName())).back(back);
		Setting.name(page, player, "nation.set.name", L.t("nation.set.name", "Nation name"), nation::getName, "nation set name", self);
		Setting.text(page, player, "nation.set.tag", L.t("nation.set.tag", "Tag (up to 4 letters)"), nation::getTag, 4, false, "nation set tag", "clear", self);
		Setting.number(page, player, "nation.set.taxes", L.t("nation.set.taxes", "Town tax"), nation::getTaxes, false, "nation set taxes", self);
		Setting.number(page, player, "nation.set.conqueredtax", L.t("nation.set.conqueredtax", "Conquered town tax"), nation::getConqueredTax, false, "nation set conqueredtax", self);
		Setting.number(page, player, "nation.set.spawncost", L.t("nation.set.spawncost", "Spawn cost"), nation::getSpawnCost, false, "nation set spawncost", self);
		Setting.number(page, player, "nation.set.taxpercentcap", L.t("nation.set.taxcap", "Max % tax"), nation::getMaxPercentTaxAmount, false, "nation set taxpercentcap", self);
		page.button(L.t("nation.set.capital", "Change capital"), Tw.can(player, "nation.set.capital"), (p, v) -> Pickers.pick(p, L.t("nation.set.capital", "Change capital"), null,
			Tw.townOptions(t -> nation.hasTown(t) && !nation.isCapital(t)), 0, null, self, (pl, name) -> Act.of("nation set capital " + name)
				.confirm(L.t("nation.capital.confirm", "Make <name> the capital? Its mayor will lead the nation.", "name", name))
				.check(() -> Tw.sameName(nation.getCapital(), name))
				.ok(L.t("nation.set.capital.ok", "<name> is now the capital.", "name", name)).back(self).run(pl)));
		page.button(L.t("nation.set.spawn", "Set nation spawn here"), Tw.can(player, "nation.set.spawn"), (p, v) -> Act.of("nation set spawn").back(self).run(p));
		Map<String, String> colours = TownySettings.getNationColorsMap();
		page.button(L.t("nation.set.mapcolor", "Map colour"), Tw.can(player, "nation.set.mapcolor"), (p, v) -> Pickers.pick(p, L.t("nation.set.mapcolor", "Map colour"), null,
			Tw.stringOptions(new TreeMap<>(colours).keySet()), 0, null, self, (pl, colour) -> Act.of("nation set mapcolor " + colour)
				.check(() -> Objects.equals(nation.getMapColorHexCode(), colours.get(colour)))
				.ok(L.t("setting.updated", "<label> updated.", "label", L.t("nation.set.mapcolor", "Map colour"))).back(self).run(pl)));
		page.open(player);
	}

	public static void toggles(Player player, Nation nation, Runnable back) {
		List<Forms.Toggle> toggles = new ArrayList<>();
		if (Tw.can(player, "nation.toggle.neutral"))
			toggles.add(new Forms.Toggle(L.t("nation.toggle.neutral", "Peaceful"), nation::isNeutral, on -> "nation toggle neutral " + (on ? "on" : "off")));
		if (Tw.can(player, "nation.toggle.public"))
			toggles.add(new Forms.Toggle(L.t("nation.toggle.public", "Public (others can see spawn & teleport)"), nation::isPublic, on -> "nation toggle public " + (on ? "on" : "off")));
		if (Tw.can(player, "nation.toggle.open"))
			toggles.add(new Forms.Toggle(L.t("nation.toggle.open", "Open (any town can join)"), nation::isOpen, on -> "nation toggle open " + (on ? "on" : "off")));
		if (Tw.can(player, "nation.toggle.taxpercent"))
			toggles.add(new Forms.Toggle(L.t("nation.toggle.taxpercent", "Tax is a percentage"), nation::isTaxPercentage, on -> "nation toggle taxpercent " + (on ? "on" : "off")));
		Forms.toggles(player, L.t("nation.toggles.title", "<gold><name>: rules", "name", nation.getName()), null, toggles, back, null);
	}

	public static void ranks(Player player, Nation nation, Runnable back) {
		Runnable self = () -> ranks(player, nation, back);
		Page page = new Page(L.t("nation.ranks.title", "<gold><name>: ranks", "name", nation.getName())).back(back);
		List<String> ranks = com.palmergames.bukkit.towny.permissions.TownyPerms.getNationRanks(nation);
		boolean rankList = Tw.can(player, "nation.ranklist");
		if (ranks.isEmpty())
			page.line(L.t("nation.ranks.none", "<gray>This server has no nation ranks."));
		for (String rank : rankList ? ranks : List.<String>of()) {
			String members = nation.getRank(rank).stream().map(Resident::getName).sorted(String.CASE_INSENSITIVE_ORDER).collect(Collectors.joining(", "));
			page.line(L.t("town.ranks.line", "<yellow><rank>:</yellow> <members>", "rank", rank, "members", members.isEmpty() ? "-" : members));
		}
		if (!ranks.isEmpty())
			page.line(L.t("nation.ranks.hint", "<gray>Click a rank to see who holds it, and to give or take it away."));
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
		new Page(L.t("nation.invites.title", "<gold><name>: invite towns", "name", nation.getName()))
			.line(L.t("nation.invites.count", "Invites waiting for an answer: <white><n>", "n", nation.getSentInvites().size()))
			.button(L.t("nation.invites.add", "<green>Invite towns to nation"), Tw.can(player, "nation.invite.add"), (p, v) -> Pickers.pick(p,
				L.t("nation.invite.title", "Invite a town"), L.t("nation.invite.hint", "<gray>Towns without a nation are listed."),
				Tw.townOptions(t -> !t.hasNation()), 0, L.t("nation.invite.type", "Town name"), self, (pl, name) -> Act.of("nation invite " + name)
					.check(() -> nation.getSentInvites().stream().anyMatch(i -> i.getReceiver().getName().equalsIgnoreCase(name)) || nation.hasTown(name))
					.ok(L.t("nation.invite.ok", "Invite sent to <name>.", "name", name)).back(self).run(pl)))
			.button(L.t("nation.invites.sent", "View invites sent by nation"), Tw.can(player, "nation.invite.sent"), (p, v) -> InviteMenu.sentByNation(p, nation, self))
			.refresh(self).back(back)
			.open(player);
	}

	/** Every outpost of every town in the nation; click one to travel there. */
	private static void outposts(Player player, Nation nation, Runnable back) {
		if (!Tw.can(player, "nation.outpost.listall")) {
			Tw.noPermission(player, back);
			return;
		}
		Page page = new Page(L.t("nation.outposts.title", "<gold><name>: town outposts", "name", nation.getName())).back(back);
		boolean any = false;
		for (Town town : nation.getTowns().stream().sorted(java.util.Comparator.comparing(Town::getName, String.CASE_INSENSITIVE_ORDER)).toList()) {
			List<org.bukkit.Location> spawns = town.getAllOutpostSpawns();
			List<String> names = town.getOutpostNames();
			for (int i = 0; i < spawns.size(); i++) {
				any = true;
				org.bukkit.Location l = spawns.get(i);
				String label = (i < names.size() && names.get(i) != null && !names.get(i).isBlank()) ? names.get(i)
					: "#" + (i + 1) + " " + l.getWorld().getName() + " " + l.getBlockX() + ", " + l.getBlockZ();
				String command = "nation townoutposts " + town.getName() + " " + (i + 1);
				page.button(L.t("nation.outposts.line", "<town>: <outpost>", "town", town.getName(), "outpost", label),
					(p, v) -> Act.of(command).closeGui().run(p));
			}
		}
		page.line(any ? L.t("nation.outposts.hint", "<gray>Click one to travel there.")
			: L.t("nation.outposts.none", "<gray>No town in the nation has an outpost."));
		page.open(player);
	}
}
