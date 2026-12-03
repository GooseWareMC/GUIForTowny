package io.github.goosewaremc.guifortowny.menu;

import com.palmergames.bukkit.towny.TownyAPI;
import com.palmergames.bukkit.towny.TownyUniverse;
import com.palmergames.bukkit.towny.TownyFormatter;
import com.palmergames.bukkit.towny.TownySettings;
import com.palmergames.bukkit.towny.object.Government;
import com.palmergames.bukkit.towny.object.Resident;
import com.palmergames.bukkit.towny.object.Town;
import com.palmergames.bukkit.towny.object.TownBlock;
import com.palmergames.bukkit.towny.object.TownyWorld;
import com.palmergames.bukkit.towny.object.Translator;
import com.palmergames.bukkit.towny.object.WorldCoord;
import com.palmergames.bukkit.towny.object.jail.Jail;
import com.palmergames.bukkit.towny.permissions.TownyPerms;
import io.github.goosewaremc.guifortowny.GUIForTowny;
import io.github.goosewaremc.guifortowny.action.Act;
import io.github.goosewaremc.guifortowny.ui.Args;
import io.github.goosewaremc.guifortowny.ui.Forms;
import io.github.goosewaremc.guifortowny.ui.L;
import io.github.goosewaremc.guifortowny.ui.Page;
import io.github.goosewaremc.guifortowny.ui.Pickers;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.input.SingleOptionDialogInput;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.stream.Collectors;

/** Everything about a town: viewing any town, and managing your own. */
@SuppressWarnings("UnstableApiUsage")
public final class TownMenu {

	private TownMenu() {}

	// ------------------------------------------------------------------ no town yet

	public static void noTown(Player player, Runnable back) {
		Resident res = Tw.resident(player);
		if (res == null)
			return;
		if (res.hasTown()) {
			open(player, res.getTownOrNull(), back);
			return;
		}
		Runnable self = () -> noTown(player, back);
		Page page = new Page(L.t("notown.title", "<gold>Find a town")).back(back);
		page.line(L.t("notown.body", "You aren't part of a town. Start your own, join an open town, or accept an invite."));
		foundOrJoinButtons(page, player, res, self);
		page.button(L.t("notown.invites", "✉ Town-Join Invites"), (p, v) -> InviteMenu.townJoin(p, self));
		page.button(L.t("notown.browse", "☰ Browse towns"), (p, v) -> Hub.open(p, "towns", "alltowns"));
		page.open(player);
	}

	/** "Join an open town" and "Create a new town", greyed out when the player can't use them. */
	private static void foundOrJoinButtons(Page page, Player player, Resident res, Runnable self) {
		Runnable toMyTown = () -> Hub.open(player, "towns", "mytown");
		boolean townless = !res.hasTown();
		page.button(L.t("notown.join", "<green>Join an open town"), townless && Tw.can(player, "town.join"), (p, v) ->
			Pickers.pick(p, L.t("notown.join.title", "Open towns"), null, Tw.townOptions(Town::isOpen), 0, null, self,
				(pl, name) -> Act.of("town join " + name)
					.check(() -> Tw.sameName(res.getTownOrNull(), name))
					.ok(L.t("notown.join.ok", "You joined <name>.", "name", name))
					.back(self).then(toMyTown)
					.run(pl)));
		page.button(L.t("notown.new", "<green>Create Town"), townless && Tw.can(player, "town.new"), (p, v) ->
			Forms.name(p, L.t("notown.new.title", "Create a town"),
				L.t("notown.new.body", "Your town is created on the chunk you're standing in."),
				L.t("notown.new.label", "Town name"), self, (pl, name) ->
					Act.of("town new " + name)
						.confirm(Tw.eco() ? L.t("town.new.confirm", "Found the town <name> here? It costs <price>.", "name", name, "price", Tw.money(TownySettings.getNewTownPrice())) : null)
						.check(() -> Tw.sameName(res.getTownOrNull(), name))
						.ok(L.t("notown.new.ok", "Welcome to your new town, <name>!", "name", name))
						.back(self).then(toMyTown)
						.run(pl)));
	}

	// ------------------------------------------------------------------ all towns (main view)

	/** The main view's "All Towns": the /t list rows with paging and sorting, invites, and found or join a town. */
	public static void allTowns(Page page, Player player, Resident res, Runnable self) {
		GovList.show(page, player, GovList.Kind.TOWNS, self,
			pg -> {
				GovList.topButton(pg, player, GovList.Kind.TOWNS, self);
				pg.button(L.t("alltowns.nearby", "⌖ Nearby Towns"), Tw.can(player, "town.nearby"), (p, v) -> nearby(p, self));
				pg.button(L.t("alltowns.invites", "<green>Town Join Invites"), (p, v) -> InviteMenu.townJoin(p, self));
				foundOrJoinButtons(pg, player, res, self);
			});
	}

	/**
	 * What /t nearby lists: the 10 towns whose spawn is closest to the player, in this world, nearest first.
	 * Read from Towny's data; each opens the town's screen.
	 */
	private static void nearby(Player player, Runnable back) {
		Runnable self = () -> nearby(player, back);
		Translator translator = Translator.locale(player);
		Page page = new Page(Tw.text(translator.of("msg_nearby_towns"))).back(back);
		Location here = player.getLocation();
		TownyWorld world = TownyAPI.getInstance().getTownyWorld(here.getWorld());
		if (world == null || !world.isUsingTowny()) {
			page.line(Tw.text(translator.of("msg_err_usingtowny_disabled")));
			page.open(player);
			return;
		}
		Map<Town, Double> distances = new HashMap<>();
		for (Town town : world.getTownsInWorld()) {
			Location spawn = town.getSpawnOrNull();
			if (spawn != null && here.getWorld().equals(spawn.getWorld()))
				distances.put(town, spawn.distanceSquared(here));
		}
		if (distances.isEmpty())
			page.line(Tw.text(translator.of("msg_no_towns_nearby")));
		distances.entrySet().stream().sorted(Map.Entry.comparingByValue()).limit(10).forEach(entry -> {
			Town town = entry.getKey();
			String label = translator.of("msg_nearby_town_format", town.getName(), String.format("%.1f", Math.sqrt(entry.getValue())));
			if (town.hasNation())
				label += translator.of("msg_nearby_town_nation", town.getNationOrNull().getName());
			page.button(Tw.text(label), (p, v) -> open(p, town, self));
		});
		page.open(player);
	}

	// ------------------------------------------------------------------ town overview

	public static void open(Player player, Town town, Runnable back) {
		if (town == null)
			return;
		show(new Page(L.t("town.title", "<gold><bold><name>", "name", town.getName())).back(back), player, town,
			() -> open(player, town, back), back);
	}

	/** Fills in and opens a town's overview on the given page (a normal screen, or the main view). */
	public static void show(Page page, Player player, Town town, Runnable self, Runnable back) {
		if (town == null)
			return;
		if (!TownyUniverse.getInstance().hasTown(town.getUUID())) {
			back.run();
			return;
		}
		// As /town <name>: someone else's town needs the othertown permission.
		if (!town.hasResident(player.getName()) && !Tw.can(player, "town.othertown")) {
			page.line(Tw.noPermission());
			page.open(player);
			return;
		}
		// Towny's own status screen (what /town shows in chat) goes at the top. Like Towny, build it off the
		// main thread, because it asks the economy plugin for the bank balance.
		Bukkit.getAsyncScheduler().runNow(GUIForTowny.get(), task -> {
			Component status = TownyFormatter.getStatus(town, player).getFormattedStatusScreen();
			GUIForTowny.sync(player, () -> show(page, player, town, self, back, status));
		});
	}

	private static void show(Page page, Player player, Town town, Runnable self, Runnable back, Component status) {
		Resident res = Tw.resident(player);
		if (res == null)
			return;
		if (!TownyUniverse.getInstance().hasTown(town.getUUID())) {
			back.run();
			return;
		}
		boolean own = town.equals(res.getTownOrNull());
		boolean mayor = own && town.isMayor(res);

		page.line(StatusLinks.redirect(status, player, self));
		if (!page.inHub())
			page.bodyWidth(420);

		if (own) {
			// Fixed layout, two per row: buttons the player can't use are greyed out rather than removed.
			page.button(Tw.spawnAt(town), (p, v) -> Tw.spawn(p, "town spawn", self).run(p));
			page.button(L.t("town.say", "✎ Message town"), Tw.can(player, "town.say"), (p, v) -> Forms.text(p, L.t("town.say.title", "Message your town"), null,
				L.t("town.say.label", "Message"), "", 256, false, self, (pl, msg) -> {
					String text = Args.text(msg);
					if (text.isEmpty()) self.run();
					else Act.of("town say " + text).replyIsEcho().ok(L.t("town.say.sent", "Town message sent.")).back(self).run(pl);
				}));

			page.button(L.t("town.bank", "$ Bank"), (p, v) -> bank(p, town, self));
			page.button(L.t("town.board", "✎ Change Board"), Tw.can(player, "town.set.board"), (p, v) -> Setting.board(p, town::getBoard, "town set board", self));

			page.button(L.t("town.toggles", "⚖ Town rules"), Tw.canAny(player, "town.toggle.pvp", "town.toggle.public", "town.toggle.open",
				"town.toggle.explosion", "town.toggle.fire", "town.toggle.mobs", "town.toggle.taxpercent", "town.toggle.neutral", "town.toggle.nationzone"),
				(p, v) -> toggles(p, town, self));
			page.button(L.t("town.land", "<green>▦ Claims"), Tw.canAny(player, "town.claim.town", "town.claim.outpost", "town.claim.town.multiple",
				"town.claim.fill", "town.unclaim", "town.buy.bonus", "town.takeoverclaim"),
				(p, v) -> land(p, town, self));

			page.button(L.t("town.settings", "⛏ Permissions & settings"), Tw.canAny(player, "town.set.perm", "town.set.name", "town.set.tag", "town.set.taxes",
				"town.set.plottax", "town.set.shoptax", "town.set.embassytax", "town.set.plotprice", "town.set.shopprice", "town.set.embassyprice",
				"town.set.spawncost", "town.set.taxpercentcap", "town.set.mapcolor", "town.set.homeblock", "town.set.spawn", "town.set.outpost"), (p, v) -> settings(p, town, self));
			page.button(L.t("town.people", "★ Ranks, outlaws & trust"), (p, v) -> people(p, town, self));

			page.button(L.t("town.invite", "<green>✉ Invite Players"), Tw.canAny(player, "town.invite.add", "town.invite.sent"), (p, v) -> invites(p, town, self));
			page.button(L.t("town.jail", "⛓ Jail"), Tw.canAny(player, "town.jail", "town.unjail", "town.jail.list", "town.set.primaryjail"),
				(p, v) -> jail(p, town, self));

			page.button(L.t("town.outposts", "➜ Spawn at Outpost"), town.hasOutpostSpawn() && Tw.can(player, "town.outpost.list"), (p, v) -> outposts(p, town, self));
			page.button(L.t("town.merge", "<green>⚭ Merge other town in"), Tw.can(player, "town.merge"), (p, v) -> Pickers.pick(p, L.t("town.merge", "Merge other town in"),
				L.t("town.merge.hint", "<gray>The other town's mayor has to accept."), Tw.townOptions(t -> !t.equals(town)), 0, null, self,
				(pl, name) -> Act.of("town merge " + name)
					.confirm(L.t("town.merge.confirm", "Merge <name> into your town? Its mayor will be asked to accept.", "name", name)).back(self).run(pl)));

			page.button(L.t("town.purge", "<red>Remove inactive residents"), Tw.can(player, "town.purge"), (p, v) -> Forms.amount(p, L.t("town.purge", "Remove inactive residents"),
				L.t("town.purge.hint", "<gray>Residents who haven't logged in for this many days are removed."), L.t("town.purge.days", "Days"),
				30.0, true, self, (pl, days) -> Act.of("town purge " + Args.num(days))
					.confirm(L.t("town.purge.confirm", "Kick every resident who hasn't been online for <days> days?", "days", Args.num(days))).back(self).run(pl)));
			page.button(L.t("town.cede", "<red>Give plot to another town"), Tw.can(player, "town.cede.plot"), (p, v) -> Pickers.pick(p, L.t("town.cede", "Give plot to another town"),
				null, Tw.townOptions(t -> !t.equals(town)), 0, null, self, (pl, name) -> Act.of("town cede plot " + name)
					.confirm(L.t("town.cede.confirm", "Give this plot to <name>? Its mayor will be asked to accept.", "name", name)).back(self).run(pl)));

			if (town.isForSale())
				page.button(L.t("town.notforsale", "<green>$ Take town off sale"), Tw.can(player, "town.notforsale"), (p, v) -> Act.of("town notforsale")
					.check(() -> !town.isForSale()).ok(L.t("town.notforsale.ok", "Your town is no longer for sale.")).back(self).run(p));
			else
				page.button(L.t("town.forsale.btn", "<red>Put town up for sale"), Tw.can(player, "town.forsale"), (p, v) -> Forms.amount(p, L.t("town.forsale.btn", "<red>Put town up for sale"),
					null, L.t("town.forsale.price", "Price"), null, false, self, (pl, price) -> Act.of("town forsale " + Args.num(price))
						.check(() -> town.isForSale() && Math.abs(town.getForSalePrice() - price) < 0.005)
						.ok(L.t("town.forsale.ok", "Your town is for sale for <price>.", "price", Tw.money(price))).back(self).run(pl)));
			// Last: the mayor can delete the town, anyone else can leave it.
			if (mayor)
				page.button(L.t("town.delete", "<red>Delete town"), Tw.can(player, "town.delete"), (p, v) -> Act.of("town delete")
					.confirm(TownySettings.getTownRuinsEnabled()
						? (TownySettings.getTownRuinsReclaimEnabled()
							? L.t("town.delete.confirm.reclaim", "<red><bold>You are about to delete your town, <name>.</bold></red> It will lie in ruins for <max> hours, open for anyone to grief, and then be removed for good. After <min> hours a resident can reclaim it.",
								"name", town.getName(), "max", TownySettings.getTownRuinsMaxDurationHours(), "min", TownySettings.getTownRuinsMinDurationHours())
							: L.t("town.delete.confirm.ruins", "<red><bold>You are about to delete your town, <name>.</bold></red> It will lie in ruins for <max> hours, open for anyone to grief, and then be removed for good.",
								"name", town.getName(), "max", TownySettings.getTownRuinsMaxDurationHours()))
						: L.t("town.delete.confirm", "<red><bold>You are about to delete your town, <name>.</bold></red> All of its land will be unclaimed, and every resident, you included, will be left without a town.", "name", town.getName()))
					.check(() -> !TownyUniverse.getInstance().hasTown(town.getUUID()))
					.ok(L.t("town.delete.ok", "<name> has been deleted.", "name", town.getName()))
					.back(self).then(() -> Hub.open(p))
					.run(p));
			else
				page.button(L.t("town.leave", "<red>Leave town"), Tw.can(player, "town.leave"), (p, v) -> Act.of("town leave")
					.confirm(L.t("town.leave.confirm", "Leave <name>?", "name", town.getName()))
					.check(() -> !town.equals(res.getTownOrNull()))
					.ok(L.t("town.leave.ok", "You left <name>.", "name", town.getName()))
					.back(self).then(() -> Hub.open(p))
					.run(p));
			// Only for a ruined town, after everything else.
			if (town.isRuined() && Tw.can(player, "town.reclaim"))
				page.button(L.t("town.reclaim", "<green>Reclaim this ruined town"), (p, v) -> Act.of("town reclaim")
					.confirm(L.t("town.reclaim.confirm", "Reclaim <name> and become its mayor?", "name", town.getName()))
					.check(() -> !town.isRuined()).ok(L.t("town.reclaim.ok", "The town is yours again.")).back(self).run(p));
		} else {
			page.button(Tw.spawnAt(town), (p, v) -> Tw.spawn(p, "town spawn " + town.getName(), self).run(p));
			// /t baltop <town>: refused while the player's own town is ruined.
			Town myTown = res.getTownOrNull();
			page.button(L.t("bank.baltop", "$ Richest members"), Tw.eco() && (myTown == null || !myTown.isRuined()),
				(p, v) -> baltop(p, town.getName(), town::getResidents, self));
			if (!res.hasTown() && town.isOpen() && Tw.can(player, "town.join"))
				page.button(L.t("town.join", "<green>Join this town"), (p, v) -> Act.of("town join " + town.getName())
					.check(() -> town.equals(res.getTownOrNull()))
					.ok(L.t("notown.join.ok", "You joined <name>.", "name", town.getName()))
					.back(self).then(() -> Hub.open(p, "towns", "mytown"))
					.run(p));
			if (town.isForSale() && Tw.can(player, "town.buytown"))
				page.button(L.t("town.buytown", "<green>$ Buy this town (<price>)", "price", Tw.money(town.getForSalePrice())),
					(p, v) -> Act.of("town buytown " + town.getName())
						.check(() -> res.equals(town.getMayor()))
						.ok(L.t("town.buytown.ok", "You now own <name>.", "name", town.getName()))
						.back(self)
						.run(p));
		}
		// Buttons other plugins add always go last.
		Tw.pluginButtons(page, new io.github.goosewaremc.guifortowny.api.event.TownScreenEvent(player, town, own));
		page.open(player);
	}

	// ------------------------------------------------------------------ residents

	public static void residents(Player player, Town town, Runnable back) {
		if (!Tw.can(player, "town.reslist")) {
			Tw.noPermission(player, back);
			return;
		}
		Runnable self = () -> residents(player, town, back);
		List<Pickers.Option> options = town.getResidents().stream()
			.sorted((a, b) -> {
				if (town.isMayor(a)) return -1;
				if (town.isMayor(b)) return 1;
				return a.getName().compareToIgnoreCase(b.getName());
			})
			.map(r -> new Pickers.Option(r.getName(),
				Component.text(r.getName() + (town.isMayor(r) ? " ★" : ""), Tw.online(r) ? NamedTextColor.GREEN : NamedTextColor.GRAY),
				r.getTownRanks().isEmpty() ? null : Component.text(String.join(", ", r.getTownRanks()))))
			.toList();
		Pickers.pick(player, L.t("town.residents.title", "<gold><name>: residents", "name", town.getName()),
			L.t("town.residents.hint", "<gray>Green = online, ★ = mayor. Click someone to see more."), options, 0, null, back,
			(p, name) -> {
				Resident target = Tw.resident(name);
				if (target != null)
					ResidentMenu.open(p, target, self);
			});
	}

	/** Invite players to the town, or see (and withdraw) the invites already sent. */
	private static void invites(Player player, Town town, Runnable back) {
		Runnable self = () -> invites(player, town, back);
		new Page(L.t("town.invites.title", "<gold><name>: invite players", "name", town.getName()))
			.line(L.t("town.invites.count", "Invites waiting for an answer: <white><n>", "n", town.getSentInvites().size()))
			.button(L.t("town.invites.add", "<green>Invite player to town"), Tw.can(player, "town.invite.add"), (p, v) -> invite(p, town, self))
			.button(L.t("town.invites.sent", "View invites sent by town"), Tw.can(player, "town.invite.sent"), (p, v) -> InviteMenu.sentByTown(p, town, self))
			.refresh(self).back(back)
			.open(player);
	}

	private static void invite(Player player, Town town, Runnable back) {
		Pickers.pick(player, L.t("town.invite.title", "Invite a player"),
			L.t("town.invite.hint", "<gray>Online players without a town are listed."),
			Tw.onlinePlayerOptions(player, r -> !r.hasTown()), 0, null, back,
			(p, name) -> Act.of("town invite " + name)
				.check(() -> town.getSentInvites().stream().anyMatch(i -> i.getReceiver().getName().equalsIgnoreCase(name))
					|| town.hasResident(name))
				.ok(L.t("town.invite.ok", "Invite sent to <name>.", "name", name))
				.back(back)
				.run(p));
	}

	// ------------------------------------------------------------------ land

	public static void land(Player player, Town town, Runnable back) {
		Runnable self = () -> land(player, town, back);
		WorldCoord here = WorldCoord.parseWorldCoord(player);
		Page page = new Page(L.t("town.land.title", "<gold><name>: claims", "name", town.getName())).back(back);
		page.line(L.t("town.land.used", "Plots claimed: <white><used>/<max></white> • Available: <white><free>",
			"used", town.getNumTownBlocks(), "max", town.getMaxTownBlocksAsAString(),
			"free", town.hasUnlimitedClaims() ? "∞" : String.valueOf(town.availableTownBlocks())));
		page.line(L.t("town.land.bonus", "Bonus plots: <white><bonus></white> • Bought: <white><bought>",
			"bonus", town.getBonusBlocks(), "bought", town.getPurchasedBlocks()));
		if (Tw.eco())
			page.line(L.t("town.land.cost", "Next claim costs <white><cost>", "cost", Tw.money(town.getTownBlockCost())));
		page.line(here.isWilderness()
			? L.t("town.land.here.wild", "<gray>You're standing in the wilderness.")
			: L.t("town.land.here.town", "<gray>You're standing in <white><name></white>.", "name", Tw.nameOr(here.getTownOrNull(), "?")));

		int before = town.getNumTownBlocks();
		page.button(L.t("town.claim", "<green>Claim this chunk"), Tw.can(player, "town.claim.town"), (p, v) -> Act.of("town claim")
			.check(() -> town.hasTownBlock(here))
			.ok(L.t("town.claim.ok", "Chunk claimed.")).back(self).run(p));
		page.button(L.t("town.claim.outpost", "<green>Claim an outpost here"), Tw.can(player, "town.claim.outpost"), (p, v) -> Act.of("town claim outpost")
			.check(() -> town.hasTownBlock(here))
			.ok(L.t("town.claim.outpost.ok", "Outpost claimed.")).back(self).run(p));
		page.button(L.t("town.claim.area", "<green>Claim an area"), Tw.can(player, "town.claim.town.multiple"), (p, v) -> area(p, true, town, self));
		page.button(L.t("town.claim.auto", "<green>Claim as much as possible"), Tw.can(player, "town.claim.town.multiple"), (p, v) -> Act.of("town claim auto")
			.check(() -> town.getNumTownBlocks() > before)
			.ok(L.t("town.claim.area.ok", "Land claimed.")).back(self).run(p));
		page.button(L.t("town.claim.fill", "<green>Fill in gaps"), Tw.can(player, "town.claim.fill"), (p, v) -> Act.of("town claim fill")
			.check(() -> town.getNumTownBlocks() > before)
			.ok(L.t("town.claim.area.ok", "Land claimed.")).back(self).run(p));
		page.button(L.t("town.takeover", "<green>Take over this claim"), Tw.can(player, "town.takeoverclaim"), (p, v) -> Act.of("town takeoverclaim")
			.confirm(L.t("town.takeover.confirm", "Take this claim over for your town?"))
			.check(() -> town.hasTownBlock(here))
			.ok(L.t("town.claim.ok", "Chunk claimed.")).back(self).run(p));
		page.button(L.t("town.buybonus", "<green>$ Buy extra plots"), Tw.can(player, "town.buy.bonus"), (p, v) -> Forms.amount(p, L.t("town.buybonus.title", "Buy extra plots"),
			Tw.eco() ? L.t("town.buybonus.cost", "<gray>Each extra plot costs about <cost>.", "cost", Tw.money(town.getBonusBlockCost())) : null,
			L.t("town.buybonus.label", "How many?"), 1.0, true, self, (pl, n) -> {
				int bought = town.getPurchasedBlocks();
				Act.of("town buy bonus " + Args.num(n))
					.confirm(L.t("town.buybonus.confirm", "Buy <n> extra plot(s) for <price>?", "n", Args.num(n), "price", bonusCost(town, (int) Math.round(n))))
					.check(() -> town.getPurchasedBlocks() > bought)
					.ok(L.t("town.buybonus.ok", "Bought <n> extra plot(s).", "n", Args.num(n))).back(self).run(pl);
			}));
		page.button(L.t("town.unclaim", "<red>Unclaim this chunk"), Tw.can(player, "town.unclaim"), (p, v) -> Act.of("town unclaim")
			.confirm(unclaimCost(1))
			.check(() -> !town.hasTownBlock(here))
			.ok(L.t("town.unclaim.ok", "Chunk unclaimed.")).back(self).run(p));
		page.button(L.t("town.unclaim.area", "<red>Unclaim an area"), Tw.can(player, "town.unclaim"), (p, v) -> area(p, false, town, self));
		page.button(L.t("town.unclaim.all", "<red>Unclaim everything"), Tw.can(player, "town.unclaim.all"), (p, v) -> Act.of("town unclaim all")
			.confirm(L.t("town.unclaim.title", "Unclaim"), L.t("town.unclaim.all.q", "Give up <b>all</b> of your town's land except the home plot?"))
			.check(() -> town.getNumTownBlocks() < before)
			.ok(L.t("town.unclaim.area.ok", "Land unclaimed.")).back(self).run(p));
		page.open(player);
	}

	private static String bonusCost(Town town, int n) {
		try {
			return Tw.money(town.getBonusBlockCostN(n));
		} catch (Exception e) {
			return "?";
		}
	}

	/** When unclaiming costs money (a negative refund), Towny asks first: the question, else null. */
	private static @Nullable Component unclaimCost(int chunks) {
		if (!Tw.eco() || TownySettings.getClaimRefundPrice() >= 0)
			return null;
		double each = -TownySettings.getClaimRefundPrice();
		return chunks == 1
			? L.t("town.unclaim.cost.confirm", "Unclaiming costs <price>. Unclaim this chunk?", "price", Tw.money(each))
			: L.t("town.unclaim.costs.confirm", "Unclaiming costs <price> a chunk. Unclaim?", "price", Tw.money(each));
	}

	/** Claim or unclaim a square or circle around the player. */
	private static void area(Player player, boolean claim, Town town, Runnable back) {
		int before = town.getNumTownBlocks();
		new Page(claim ? L.t("town.area.claim", "Claim an area") : L.t("town.area.unclaim", "Unclaim an area"))
			.line(L.t("town.area.body", "Pick a shape and how far it reaches from where you're standing, in chunks."))
			.input(DialogInput.singleOption("shape", L.t("town.area.shape", "Shape"), List.of(
				SingleOptionDialogInput.OptionEntry.create("rect", L.t("town.area.rect", "Square"), true),
				SingleOptionDialogInput.OptionEntry.create("circle", L.t("town.area.circle", "Circle"), false))).build())
			.input(DialogInput.numberRange("radius", L.t("town.area.radius", "Radius"), 1, 10).step(1f).initial(2f).build())
			.button(claim ? L.t("town.area.go.claim", "<green>Claim") : L.t("town.area.go.unclaim", "<red>Unclaim"), (p, v) -> {
				String shape = "circle".equals(v.getText("shape")) ? "circle" : "rect";
				Float radius = v.getFloat("radius");
				int r = radius == null ? 1 : Math.max(1, Math.round(radius));
				Act.of("town " + (claim ? "claim " : "unclaim ") + shape + " " + r)
					.confirm(claim ? null : unclaimCost(-1))
					.check(() -> claim ? town.getNumTownBlocks() > before : town.getNumTownBlocks() < before)
					.ok(claim ? L.t("town.claim.area.ok", "Land claimed.") : L.t("town.unclaim.area.ok", "Land unclaimed."))
					.back(back).run(p);
			})
			.back(back)
			.open(player);
	}

	// ------------------------------------------------------------------ bank

	public static void bank(Player player, Town town, Runnable back) {
		Runnable self = () -> bank(player, town, back);
		Page page = new Page(L.t("town.bank.title", "<gold><name>: bank", "name", town.getName())).back(back);
		if (!Tw.eco()) {
			page.line(L.t("bank.noeco", "<gray>This server has no economy, so there's no bank."));
			page.open(player);
			return;
		}
		page.line(L.t("bank.balance", "Balance: <white><money>", "money", Tw.balance(town)));
		if (town.getBankCap() > 0)
			page.line(L.t("bank.cap", "Limit: <white><money>", "money", Tw.money(town.getBankCap())));
		if (town.isBankrupt())
			page.line(L.t("bank.bankrupt", "<red>Bankrupt: owes <money>", "money", Tw.money(town.getDebtBalance())));
		page.line(L.t("bank.upkeep", "Daily upkeep: <white><money>", "money", Tw.money(TownySettings.getTownUpkeepCost(town))));
		bankButtons(page, player, "town", town, town::getResidents, self);
		page.open(player);
	}

	/** Deposit / withdraw / history buttons shared by towns and nations. */
	static void bankButtons(Page page, Player player, String root, Government government,
							java.util.function.Supplier<List<Resident>> members, Runnable self) {
		String name = government.getName();
		java.util.function.DoubleSupplier balance = () -> Tw.holding(government);
		page.button(L.t("bank.deposit", "<green>$ Deposit"), Tw.can(player, root + ".deposit"), (p, v) -> Forms.amount(p, L.t("bank.deposit.title", "Deposit into <name>", "name", name),
			null, L.t("bank.amount", "Amount"), null, true, self, (pl, amount) -> {
				double before = balance.getAsDouble();
				Act.of(root + " deposit " + Args.num(amount))
					.check(() -> balance.getAsDouble() > before)
					.ok(L.t("bank.deposit.ok", "Deposited <money>.", "money", Tw.money(amount))).back(self).run(pl);
			}));
		page.button(L.t("bank.withdraw", "<red>Withdraw"), Tw.can(player, root + ".withdraw"), (p, v) -> Forms.amount(p, L.t("bank.withdraw.title", "Withdraw from <name>", "name", name),
			null, L.t("bank.amount", "Amount"), null, true, self, (pl, amount) -> {
				double before = balance.getAsDouble();
				Act.of(root + " withdraw " + Args.num(amount))
					.check(() -> balance.getAsDouble() < before)
					.ok(L.t("bank.withdraw.ok", "Withdrew <money>.", "money", Tw.money(amount))).back(self).run(pl);
			}));
		page.button(L.t("bank.history", "$ Bank history"), Tw.can(player, root + ".bankhistory"), (p, v) -> bankHistory(p, government, self));
		// Town baltop has no permission of its own (but not for a ruined town); nation baltop does.
		page.button(L.t("bank.baltop", "$ Richest members"), government instanceof Town t ? !t.isRuined() : Tw.can(player, root + ".baltop"),
			(p, v) -> baltop(p, name, members, self));
	}

	/** The bank's recent transactions, newest first: what Towny's bank history book shows. */
	public static void bankHistory(Player player, Government government, Runnable back) {
		Page page = new Page(L.t("bank.history.title", "<gold><name>: bank history", "name", government.getName())).back(back);
		List<String> history;
		try {
			history = government.getAccount().getAuditor().getAuditHistory();
		} catch (Exception e) {
			history = List.of();
		}
		if (history.isEmpty())
			page.line(L.t("bank.history.empty", "<gray>No transactions yet."));
		int shown = 0;
		for (int i = history.size() - 1; i >= 0; i--) {
			if (++shown > HISTORY_SHOWN) {
				page.line(L.t("bank.history.more", "<gray>…and <n> older.", "n", history.size() - HISTORY_SHOWN));
				break;
			}
			page.line(Tw.text(history.get(i)));
		}
		page.open(player);
	}

	private static final int HISTORY_SHOWN = 30;

	/** The members sorted by how much money they have, like Towny's baltop book. */
	static void baltop(Player player, String name, java.util.function.Supplier<List<Resident>> members, Runnable back) {
		List<Resident> list = new ArrayList<>(members.get());
		// Balances can come from the economy plugin, so read them off the main thread, like Towny does.
		Bukkit.getAsyncScheduler().runNow(GUIForTowny.get(), task -> {
			Map<Resident, Double> money = new java.util.HashMap<>();
			for (Resident r : list) {
				double v;
				try {
					v = r.getAccount().getCachedBalance();
				} catch (Exception e) {
					v = 0;
				}
				money.put(r, v);
			}
			list.sort(java.util.Comparator.comparingDouble((Resident r) -> money.get(r)).reversed());
			GUIForTowny.sync(player, () -> {
				Page page = new Page(L.t("bank.baltop.title", "<gold><name>: richest members", "name", name)).back(back);
				int rank = 0;
				for (Resident r : list)
					page.line(L.t("info.top.line", "<gray><rank>.</gray> <white><name></white> <gray>— <value>",
						"rank", ++rank, "name", r.getName(), "value", Tw.money(money.get(r))));
				if (list.isEmpty())
					page.line(L.t("info.top.empty", "<gray>(none)"));
				page.open(player);
			});
		});
	}

	// ------------------------------------------------------------------ settings & rules

	public static void settings(Player player, Town town, Runnable back) {
		Runnable self = () -> settings(player, town, back);
		Page page = new Page(L.t("town.settings.title", "<gold><name>: permissions & settings", "name", town.getName())).back(back);
		page.button(L.t("town.perms.edit", "⛏ Edit default perms"), Tw.can(player, "town.set.perm"), (p, v) -> PermGrid.open(p,
			L.t("town.perms.title", "<gold><name>: permissions", "name", town.getName()),
			town::getPermissions, PermGrid.TOWN_WORDS, "town set perm", self));
		page.button(L.t("town.perms.reset", "<yellow>⛏ Apply perms to all plots"), Tw.can(player, "town.set.perm"), (p, v) -> Forms.confirm(p, L.t("town.perms.reset", "Apply perms to all plots"),
			L.t("town.perms.reset.q", "Reset every town-owned plot to the town's default permissions?"), self,
			() -> Act.of("town set perm reset").back(self).run(p)));
		Setting.name(page, player, "town.set.name", L.t("town.set.name", "⚙ Town name"), town::getName, "town set name", self);
		Setting.text(page, player, "town.set.tag", L.t("town.set.tag", "⚙ Tag (up to 4 letters)"), town::getTag, 4, false, "town set tag", "clear", self);
		Setting.number(page, player, "town.set.taxes", L.t("town.set.taxes", "⚙ Resident tax"), town::getTaxes, false, "town set taxes", self);
		Setting.number(page, player, "town.set.plottax", L.t("town.set.plottax", "⚙ Plot tax"), town::getPlotTax, false, "town set plottax", self);
		Setting.number(page, player, "town.set.shoptax", L.t("town.set.shoptax", "⚙ Shop tax"), town::getCommercialPlotTax, false, "town set shoptax", self);
		Setting.number(page, player, "town.set.embassytax", L.t("town.set.embassytax", "⚙ Embassy tax"), town::getEmbassyPlotTax, false, "town set embassytax", self);
		Setting.number(page, player, "town.set.plotprice", L.t("town.set.plotprice", "⚙ Plot price"), town::getPlotPrice, false, "town set plotprice", self);
		Setting.number(page, player, "town.set.shopprice", L.t("town.set.shopprice", "⚙ Shop price"), town::getCommercialPlotPrice, false, "town set shopprice", self);
		Setting.number(page, player, "town.set.embassyprice", L.t("town.set.embassyprice", "⚙ Embassy price"), town::getEmbassyPlotPrice, false, "town set embassyprice", self);
		Setting.number(page, player, "town.set.spawncost", L.t("town.set.spawncost", "⚙ Spawn cost"), town::getSpawnCost, false, "town set spawncost", self);
		Setting.number(page, player, "town.set.taxpercentcap", L.t("town.set.taxcap", "⚙ Max % tax"), town::getMaxPercentTaxAmount, false, "town set taxpercentcap", self);
		Map<String, String> colours = TownySettings.getTownColorsMap();
		page.button(L.t("town.set.mapcolor", "⚙ Map colour"), Tw.can(player, "town.set.mapcolor"), (p, v) -> Pickers.pick(p, L.t("town.set.mapcolor", "Map colour"), null,
			Tw.stringOptions(new TreeMap<>(colours).keySet()), 0, null, self, (pl, colour) -> Act.of("town set mapcolor " + colour)
				.check(() -> Objects.equals(town.getMapColorHexCode(), colours.get(colour)))
				.ok(L.t("setting.updated", "<label> updated.", "label", L.t("town.set.mapcolor", "Map colour"))).back(self).run(pl)));
		WorldCoord here = WorldCoord.parseWorldCoord(player);
		page.button(L.t("town.sethome", "⚙ Make this the home plot"), Tw.can(player, "town.set.homeblock"), (p, v) -> Act.of("town set homeblock")
			.check(() -> {
				TownBlock home = town.getHomeBlockOrNull();
				return home != null && home.getWorldCoord().equals(here);
			})
			.ok(L.t("town.sethome.ok", "Home plot moved here.")).back(self).run(p));
		Location at = player.getLocation();
		page.button(L.t("town.setspawn", "⚙ Set town spawn here"), Tw.can(player, "town.set.spawn"), (p, v) -> Act.of("town set spawn")
			.check(() -> {
				Location spawn = town.getSpawnOrNull();
				return spawn != null && spawn.getWorld().equals(at.getWorld()) && spawn.distanceSquared(at) < 2;
			})
			.ok(L.t("town.setspawn.ok", "Town spawn set.")).back(self).run(p));
		page.button(L.t("town.setoutpost", "⚙ Set outpost spawn here"), Tw.can(player, "town.set.outpost"), (p, v) -> Act.of("town set outpost").back(self).run(p));
		page.open(player);
	}

	public static void toggles(Player player, Town town, Runnable back) {
		List<Forms.Toggle> toggles = new ArrayList<>();
		toggle(toggles, player, "pvp", L.t("town.toggle.pvp", "PvP"), town::isPVP);
		toggle(toggles, player, "public", L.t("town.toggle.public", "Public (others can see spawn & teleport)"), town::isPublic);
		toggle(toggles, player, "open", L.t("town.toggle.open", "Open (anyone can join)"), town::isOpen);
		toggle(toggles, player, "explosion", L.t("town.toggle.explosion", "Explosions"), town::isExplosion);
		toggle(toggles, player, "fire", L.t("town.toggle.fire", "Fire spread"), town::isFire);
		toggle(toggles, player, "mobs", L.t("town.toggle.mobs", "Hostile mobs"), town::hasMobs);
		toggle(toggles, player, "taxpercent", L.t("town.toggle.taxpercent", "Tax is a percentage"), town::isTaxPercentage);
		toggle(toggles, player, "neutral", L.t("town.toggle.neutral", "Peaceful"), town::isNeutral);
		toggle(toggles, player, "nationzone", L.t("town.toggle.nationzone", "Nation zone"), town::isNationZoneEnabled);
		Forms.toggles(player, L.t("town.toggles.title", "<gold><name>: rules", "name", town.getName()),
			L.t("town.toggles.hint", "<gray>Tick what should be on, then save. Some changes cost money or have a cooldown."), toggles, back, null);
	}

	private static void toggle(List<Forms.Toggle> list, Player player, String word, Component label, java.util.function.BooleanSupplier state) {
		if (Tw.can(player, "town.toggle." + word))
			list.add(new Forms.Toggle(label, state, on -> "town toggle " + word + (on ? " on" : " off")));
	}

	public static void perms(Player player, Town town, Runnable back) {
		Runnable self = () -> perms(player, town, back);
		new Page(L.t("town.perms.title", "<gold><name>: permissions", "name", town.getName()))
			.line(L.t("town.perms.body", "These are the default permissions for your town's land. Individual plots can override them."))
			.button(L.t("town.perms.edit", "Edit default permissions"), (p, v) -> PermGrid.open(p,
				L.t("town.perms.title", "<gold><name>: permissions", "name", town.getName()),
				town::getPermissions, PermGrid.TOWN_WORDS, "town set perm", self))
			.button(L.t("town.perms.reset", "<yellow>Apply to all town plots"), (p, v) -> Forms.confirm(p, L.t("town.perms.reset", "Apply to all town plots"),
				L.t("town.perms.reset.q", "Reset every town-owned plot to the town's default permissions?"), self,
				() -> Act.of("town set perm reset").back(self).run(p)))
			.back(back)
			.open(player);
	}

	// ------------------------------------------------------------------ people: ranks, outlaws, trust

	public static void people(Player player, Town town, Runnable back) {
		Runnable self = () -> people(player, town, back);
		Page page = new Page(L.t("town.people.title", "<gold><name>: people", "name", town.getName())).back(back);

		List<String> ranks = TownyPerms.getTownRanks(town);
		boolean rankList = Tw.can(player, "town.ranklist");
		if (ranks.isEmpty())
			page.line(L.t("town.ranks.none", "<gray>This server has no town ranks."));
		for (String rank : rankList ? ranks : List.<String>of()) {
			String members = town.getRank(rank).stream().map(Resident::getName).sorted(String.CASE_INSENSITIVE_ORDER).collect(Collectors.joining(", "));
			page.line(L.t("town.ranks.line", "<yellow><rank>:</yellow> <members>", "rank", rank,
				"members", members.isEmpty() ? "-" : members));
		}
		if (!ranks.isEmpty())
			page.line(L.t("town.ranks.hint", "<gray>Click a rank to see who holds it, and to give or take it away."));
		for (String rank : ranks)
			ManagedList.rankButton(page, player, "town", rank, town::getResidents, Resident::hasTownRank, self);

		page.button(L.t("town.outlaws", "☠ Outlaws (<n>)", "n", town.getOutlaws().size()), (p, v) -> ManagedList.open(p, new ManagedList.Spec(
			L.t("town.outlaws.title", "Outlaws"), L.t("town.outlaws.hint", "<gray>Outlaws can be kept out of, or teleported out of, your town."),
			() -> town.getOutlaws().stream().map(Resident::getName).toList(),
			() -> Tw.onlinePlayerOptions(p, r -> !town.hasResident(r)), true,
			Tw.can(p, "town.outlaw") ? n -> "town outlaw add " + n : null,
			Tw.can(p, "town.outlaw") ? n -> "town outlaw remove " + n : null,
			town::hasOutlaw, null), self));
		page.button(L.t("town.trusted", "✔ Trusted players (<n>)", "n", town.getTrustedResidents().size()), (p, v) -> ManagedList.open(p, new ManagedList.Spec(
			L.t("town.trusted.title", "Trusted players"), L.t("town.trusted.hint", "<gray>Trusted players can build anywhere in town, like residents."),
			() -> town.getTrustedResidents().stream().map(Resident::getName).toList(),
			() -> Tw.onlinePlayerOptions(p, r -> !town.hasResident(r)), true,
			Tw.can(p, "town.trust") ? n -> "town trust add " + n : null,
			Tw.can(p, "town.trust") ? n -> "town trust remove " + n : null,
			n -> {
				Resident r = Tw.resident(n);
				return r != null && town.hasTrustedResident(r);
			}, null), self));
		page.button(L.t("town.trustedtowns", "✔ Trusted towns (<n>)", "n", town.getTrustedTowns().size()), (p, v) -> ManagedList.open(p, new ManagedList.Spec(
			L.t("town.trustedtowns.title", "Trusted towns"), L.t("town.trustedtowns.hint", "<gray>Every resident of a trusted town is treated as trusted."),
			() -> town.getTrustedTowns().stream().map(Town::getName).toList(),
			() -> Tw.townOptions(t -> !t.equals(town)), true,
			Tw.can(p, "town.trusttown") ? n -> "town trusttown add " + n : null,
			Tw.can(p, "town.trusttown") ? n -> "town trusttown remove " + n : null,
			n -> {
				Town t = Tw.town(n);
				return t != null && town.hasTrustedTown(t);
			}, null), self));
		page.open(player);
	}


	// ------------------------------------------------------------------ jail

	public static void jail(Player player, Town town, Runnable back) {
		Runnable self = () -> jail(player, town, back);
		Page page = new Page(L.t("town.jail.title", "<gold><name>: jail", "name", town.getName())).back(back);
		boolean jailList = Tw.can(player, "town.jail.list");
		if (jailList)
			page.line(L.t("town.jail.count", "Jails: <white><jails></white> • Prisoners: <white><n>", "jails", town.getJails().size(), "n", town.getJailedPlayerCount()));
		else
			page.line(Tw.noPermission());
		int n = 0;
		for (Jail jail : jailList ? town.getJails() : List.<Jail>of()) {
			n++;
			WorldCoord wc = jail.getTownBlock().getWorldCoord();
			page.line(L.t("town.jail.jailline", "<gray>• <white><name></white> at <world> <x>, <z> (<cells> cell(s))",
				"name", jail.hasName() ? jail.getName() : "#" + n, "world", wc.getWorldName(),
				"x", wc.getX() * 16, "z", wc.getZ() * 16, "cells", jail.getJailCellCount()));
		}
		if (jailList && town.getJailedPlayerCount() > 0)
			page.line(L.t("town.jail.prisoners", "<yellow>Prisoners:"));
		for (Resident prisoner : jailList ? town.getJailedResidents() : List.<Resident>of())
			page.line(L.t("town.jail.line", "<gray>• <white><name></white> (<hours>h left)", "name", prisoner.getName(), "hours", Tw.jailHoursLeft(prisoner)));

		page.button(L.t("town.jail.put", "<red>Jail a resident"), Tw.can(player, "town.jail") && town.hasJails(), (p, v) -> Pickers.pick(p, L.t("town.jail.put", "Jail a resident"), null,
				Tw.residentOptions(town.getResidents().stream().filter(r -> !r.isJailed() && !town.isMayor(r)).toList()), 0, null, self,
				(pl, name) -> jailForm(pl, name, self)));
		page.button(L.t("town.jail.free", "<green>Release a prisoner"), Tw.can(player, "town.unjail") && town.getJailedPlayerCount() > 0, (p, v) -> Pickers.pick(p, L.t("town.jail.free", "Release a prisoner"), null,
				Tw.residentOptions(town.getJailedResidents()), 0, null, self, (pl, name) -> Act.of("town unjail " + name)
					.check(() -> {
						Resident r = Tw.resident(name);
						return r != null && !r.isJailed();
					})
					.ok(L.t("town.jail.free.ok", "<name> was released.", "name", name)).back(self).run(pl)));
		page.button(L.t("town.jail.primary", "Make this the main jail"), Tw.can(player, "town.set.primaryjail"), (p, v) -> Act.of("town set primaryjail").back(self).run(p));
		if (!town.hasJails())
			page.line(L.t("town.jail.nojail", "<gray>Your town has no jail plots. Set a plot's type to Jail first."));
		page.open(player);
	}

	static void jailForm(Player player, String name, Runnable back) {
		Forms.amount(player, L.t("town.jail.form", "Jail <name>", "name", name), null, L.t("town.jail.hours", "Hours"), 1.0, true, back,
			(p, hours) -> Act.of("town jail " + name + " " + Args.num(hours))
				.check(() -> {
					Resident r = Tw.resident(name);
					return r != null && r.isJailed();
				})
				.ok(L.t("town.jail.ok", "<name> has been jailed.", "name", name)).back(back).run(p));
	}

	// ------------------------------------------------------------------ plots overview & outposts

	public static void plots(Player player, Town town, Runnable back) {
		if (!Tw.can(player, "town.plots")) {
			Tw.noPermission(player, back);
			return;
		}
		Runnable self = () -> plots(player, town, back);
		Map<String, Integer> byType = new TreeMap<>();
		int forSale = 0;
		int owned = 0;
		for (TownBlock tb : town.getTownBlocks()) {
			byType.merge(tb.getTypeName(), 1, Integer::sum);
			if (tb.isForSale()) forSale++;
			if (tb.hasResident()) owned++;
		}
		Page page = new Page(L.t("town.plots.title", "<gold><name>: plots", "name", town.getName())).back(back);
		page.line(L.t("town.plots.summary", "Total <white><total></white> • Owned by residents <white><owned></white> • For sale <white><sale>",
			"total", town.getNumTownBlocks(), "owned", owned, "sale", forSale));
		byType.forEach((type, n) -> page.line(L.t("town.plots.type", "<gray>• <type>: <white><n>", "type", type, "n", n)));
		if (town.hasPlotGroups())
			page.line(L.t("town.plots.groups", "Plot groups: <white><list>", "list",
				town.getPlotGroups().stream().map(g -> g.getName()).sorted(String.CASE_INSENSITIVE_ORDER).collect(Collectors.joining(", "))));
		if (town.hasDistricts())
			page.line(L.t("town.plots.districts", "Districts: <white><list>", "list",
				town.getDistricts().stream().map(d -> d.getName()).sorted(String.CASE_INSENSITIVE_ORDER).collect(Collectors.joining(", "))));
		page.button(L.t("town.plots.here", "▦ The plot I'm on"), (p, v) -> PlotMenu.open(p, self));
		page.open(player);
	}

	private static void outposts(Player player, Town town, Runnable back) {
		List<Location> spawns = town.getAllOutpostSpawns();
		List<String> names = town.getOutpostNames();
		List<Pickers.Option> options = new ArrayList<>();
		for (int i = 0; i < spawns.size(); i++) {
			Location l = spawns.get(i);
			String label = (i < names.size() && names.get(i) != null && !names.get(i).isBlank()) ? names.get(i)
				: "#" + (i + 1) + " " + l.getWorld().getName() + " " + l.getBlockX() + ", " + l.getBlockZ();
			options.add(new Pickers.Option(String.valueOf(i + 1), Component.text(label), null));
		}
		Pickers.pick(player, L.t("town.outposts.title", "Spawn at Outpost"), L.t("town.outposts.hint", "<gray>Click one to spawn there."),
			options, 0, null, back, (p, number) -> Tw.spawn(p, "town outpost " + number, back).run(p));
	}
}
