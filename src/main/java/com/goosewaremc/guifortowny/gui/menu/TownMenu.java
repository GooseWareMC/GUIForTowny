package com.goosewaremc.guifortowny.gui.menu;

import com.goosewaremc.guifortowny.events.AllTownsScreenEvent;
import com.goosewaremc.guifortowny.events.TownScreenEvent;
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
import com.goosewaremc.guifortowny.gui.actions.Action;
import com.goosewaremc.guifortowny.gui.components.PickerOptions;
import com.goosewaremc.guifortowny.gui.components.ScreenFactory;
import com.goosewaremc.guifortowny.utils.LanguageUtil;
import com.goosewaremc.guifortowny.gui.components.Screen;
import com.goosewaremc.guifortowny.utils.ResidentUtil;
import com.goosewaremc.guifortowny.utils.EconomyUtil;
import com.goosewaremc.guifortowny.utils.SpawnUtil;
import com.goosewaremc.guifortowny.utils.PermissionUtil;
import com.goosewaremc.guifortowny.gui.screentracker.ScreenTracker;
import com.goosewaremc.guifortowny.utils.TownUtil;
import com.goosewaremc.guifortowny.utils.TextUtil;
import com.goosewaremc.guifortowny.utils.TextInputUtil;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.input.SingleOptionDialogInput;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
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
		Resident res = ResidentUtil.resident(player);
		if (res == null)
			return;
		if (res.hasTown()) {
			open(player, res.getTownOrNull(), back);
			return;
		}
		Runnable self = () -> noTown(player, back);
		Screen page = new Screen(LanguageUtil.t("notown.title", "<gold>Find a town")).back(back);
		page.line(LanguageUtil.t("notown.body", "You aren't part of a town. Start your own, join an open town, or accept an invite."));
		foundOrJoinButtons(page, player, res, self);
		page.button(LanguageUtil.t("notown.invites", "✉ Town-Join Invites"), (p, v) -> InviteMenu.townJoin(p, self));
		page.button(LanguageUtil.t("notown.browse", "☰ Browse towns"), (p, v) -> Hub.open(p, "towns", "alltowns"));
		page.open(player);
	}

	/** "Join an open town" and "Create a new town", greyed out when the player can't use them. */
	private static void foundOrJoinButtons(Screen page, Player player, Resident res, Runnable self) {
		Runnable toMyTown = () -> Hub.open(player, "towns", "mytown");
		boolean townless = !res.hasTown();
		page.button(LanguageUtil.t("notown.join", "<green>Join an open town"), townless && PermissionUtil.can(player, "town.join"), (p, v) ->
			ScreenFactory.pick(LanguageUtil.t("notown.join.title", "Open towns"), null, PickerOptions.townOptions(Town::isOpen), 0, null, self,
				(pl, name) -> Action.of("town join " + name)
					.check(() -> TextUtil.sameName(res.getTownOrNull(), name))
					.ok(LanguageUtil.t("notown.join.ok", "You joined <name>.", "name", name))
					.back(self).then(toMyTown)
					.run(pl)).open(p));
		page.button(LanguageUtil.t("notown.new", "<green>Create Town"), townless && PermissionUtil.can(player, "town.new"), (p, v) ->
			ScreenFactory.name(LanguageUtil.t("notown.new.title", "Create a town"),
				LanguageUtil.t("notown.new.body", "Your town is created on the chunk you're standing in."),
				LanguageUtil.t("notown.new.label", "Town name"), self, (pl, name) ->
					Action.of("town new " + name)
						.confirm(EconomyUtil.eco() ? LanguageUtil.t("town.new.confirm", "Found the town <name> here? It costs <price>.", "name", name, "price", EconomyUtil.money(TownySettings.getNewTownPrice())) : null)
						.check(() -> TextUtil.sameName(res.getTownOrNull(), name))
						.ok(LanguageUtil.t("notown.new.ok", "Welcome to your new town, <name>!", "name", name))
						.back(self).then(toMyTown)
						.run(pl)).open(p));
	}

	// ------------------------------------------------------------------ all towns (main view)

	/** The main view's "All Towns": the /t list rows with paging and sorting, invites, and found or join a town. */
	public static void allTowns(Screen page, Player player, Resident res, Runnable self) {
		GovList.show(page, player, GovList.Kind.TOWNS, self,
			pg -> {
				pg.button(LanguageUtil.t("alltowns.nearby", "⌖ Nearby Towns"), PermissionUtil.can(player, "town.nearby"), (p, v) -> nearby(p, self));
				pg.button(LanguageUtil.t("alltowns.invites", "<green>Town Join Invites"), (p, v) -> InviteMenu.townJoin(p, self));
				foundOrJoinButtons(pg, player, res, self);
				pg.pluginButtons(new AllTownsScreenEvent(player));
			});
	}

	/**
	 * What /t nearby lists: the 10 towns whose spawn is closest to the player, in this world, nearest first.
	 * Read from Towny's data; each opens the town's screen.
	 */
	private static void nearby(Player player, Runnable back) {
		Runnable self = () -> nearby(player, back);
		Translator translator = Translator.locale(player);
		Screen page = new Screen(TextUtil.text(translator.of("msg_nearby_towns"))).back(back);
		Location here = player.getLocation();
		TownyWorld world = TownyAPI.getInstance().getTownyWorld(here.getWorld());
		if (world == null || !world.isUsingTowny()) {
			page.line(TextUtil.text(translator.of("msg_err_usingtowny_disabled")));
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
			page.line(TextUtil.text(translator.of("msg_no_towns_nearby")));
		distances.entrySet().stream().sorted(Map.Entry.comparingByValue()).limit(10).forEach(entry -> {
			Town town = entry.getKey();
			String label = translator.of("msg_nearby_town_format", town.getName(), String.format("%.1f", Math.sqrt(entry.getValue())));
			if (town.hasNation())
				label += translator.of("msg_nearby_town_nation", town.getNationOrNull().getName());
			page.button(TextUtil.text(label), (p, v) -> open(p, town, self));
		});
		page.open(player);
	}

	// ------------------------------------------------------------------ town overview

	public static void open(Player player, Town town, Runnable back) {
		if (town == null)
			return;
		show(new Screen(LanguageUtil.t("town.title", "<gold><bold><name>", "name", town.getName())).back(back), player, town,
			() -> open(player, town, back), back);
	}

	/** Fills in and opens a town's overview on the given page (a normal screen, or the main view). */
	public static void show(Screen page, Player player, Town town, Runnable self, Runnable back) {
		if (town == null)
			return;
		if (!TownyUniverse.getInstance().hasTown(town.getUUID())) {
			back.run();
			return;
		}
		// As /town <name>: someone else's town needs the othertown permission.
		if (!town.hasResident(player.getName()) && !PermissionUtil.can(player, "town.othertown")) {
			page.line(TextUtil.noPermission());
			page.open(player);
			return;
		}
		// Towny's own status screen (what /town shows in chat) goes at the top. Like Towny, build it off the
		// main thread, because it asks the economy plugin for the bank balance.
		ScreenTracker.load(player, () -> TownyFormatter.getStatus(town, player).getFormattedStatusScreen(),
			status -> show(page, player, town, self, back, status));
	}

	private static void show(Screen page, Player player, Town town, Runnable self, Runnable back, Component status) {
		Resident res = ResidentUtil.resident(player);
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
			page.buttonUnless(SpawnUtil.reasonNotToSpawn(player, town), TextUtil.spawnAt(town), null, (p, v) -> Action.of("town spawn").spawn().back(self).run(p));
			page.button(LanguageUtil.t("town.board", "✎ Change Board"), PermissionUtil.can(player, "town.set.board"), (p, v) -> Setting.board(p, town::getBoard, "town set board", self));

			page.button(LanguageUtil.t("town.invite", "<green>✉ Invite Players"), PermissionUtil.canAny(player, "town.invite.add", "town.invite.sent"), (p, v) -> invites(p, town, self));
			page.button(LanguageUtil.t("town.bank", "$ Bank"), (p, v) -> bank(p, town, self));

			page.button(LanguageUtil.t("town.land", "<green>▦ Claims"), PermissionUtil.canAny(player, "town.claim.town", "town.claim.outpost", "town.claim.town.multiple",
				"town.claim.fill", "town.unclaim", "town.buy.bonus", "town.takeoverclaim"),
				(p, v) -> land(p, town, self));
			page.button(LanguageUtil.t("town.people", "★ Ranks, outlaws & trust"), (p, v) -> people(p, town, self));

			page.button(LanguageUtil.t("town.toggles", "⚖ Town rules"), PermissionUtil.canAny(player, "town.toggle.pvp", "town.toggle.public", "town.toggle.open",
				"town.toggle.explosion", "town.toggle.fire", "town.toggle.mobs", "town.toggle.taxpercent", "town.toggle.neutral", "town.toggle.nationzone"),
				(p, v) -> toggles(p, town, self));
			page.button(LanguageUtil.t("town.settings", "⛏ Permissions & settings"), PermissionUtil.canAny(player, "town.set.perm", "town.set.name", "town.set.tag", "town.set.taxes",
				"town.set.plottax", "town.set.shoptax", "town.set.embassytax", "town.set.plotprice", "town.set.shopprice", "town.set.embassyprice",
				"town.set.spawncost", "town.set.taxpercentcap", "town.set.mapcolor", "town.set.homeblock", "town.set.spawn", "town.set.outpost"), (p, v) -> settings(p, town, self));

			Component outpostsLabel = LanguageUtil.t("town.outposts", "➜ Spawn at Outpost");
			if (town.hasOutpostSpawn() && PermissionUtil.can(player, "town.outpost.list"))
				page.buttonUnless(SpawnUtil.reasonNotToSpawnAtOutposts(player, town), outpostsLabel, null, (p, v) -> outposts(p, town, self));
			else
				page.button(outpostsLabel, false, (p, v) -> {});
			page.button(LanguageUtil.t("town.jail", "⛓ Jail"), PermissionUtil.canAny(player, "town.jail", "town.unjail", "town.jail.list", "town.set.primaryjail"),
				(p, v) -> jail(p, town, self));

			page.button(LanguageUtil.t("town.merge", "<green>⚭ Merge other town in"), PermissionUtil.can(player, "town.merge"), (p, v) -> ScreenFactory.pick(LanguageUtil.t("town.merge.title", "Merge other town in"),
				LanguageUtil.t("town.merge.hint", "<gray>The other town's mayor has to accept."), PickerOptions.townOptions(t -> !t.equals(town)), 0, null, self,
				(pl, name) -> Action.of("town merge " + name)
					.confirm(LanguageUtil.t("town.merge.confirm", "Merge <name> into your town? Its mayor will be asked to accept.", "name", name)).back(self).run(pl)).open(p));
			page.button(LanguageUtil.t("town.purge", "<red>Remove inactive residents"), PermissionUtil.can(player, "town.purge"), (p, v) -> ScreenFactory.amount(LanguageUtil.t("town.purge.title", "Remove inactive residents"),
				LanguageUtil.t("town.purge.hint", "<gray>Residents who haven't logged in for this many days are removed."), LanguageUtil.t("town.purge.days", "Days"),
				30.0, true, self, (pl, days) -> Action.of("town purge " + TextInputUtil.num(days))
					.confirm(LanguageUtil.t("town.purge.confirm", "Kick every resident who hasn't been online for <days> days?", "days", TextInputUtil.num(days))).back(self).run(pl)).open(p));

			page.button(LanguageUtil.t("town.cede", "<red>Give plot to another town"), PermissionUtil.can(player, "town.cede.plot"), (p, v) -> ScreenFactory.pick(LanguageUtil.t("town.cede.title", "Give plot to another town"),
				null, PickerOptions.townOptions(t -> !t.equals(town)), 0, null, self, (pl, name) -> Action.of("town cede plot " + name)
					.confirm(LanguageUtil.t("town.cede.confirm", "Give this plot to <name>? Its mayor will be asked to accept.", "name", name)).back(self).run(pl)).open(p));

			if (town.isForSale())
				page.button(LanguageUtil.t("town.notforsale", "<green>$ Take town off sale"), PermissionUtil.can(player, "town.notforsale"), (p, v) -> Action.of("town notforsale")
					.check(() -> !town.isForSale()).ok(LanguageUtil.t("town.notforsale.ok", "Your town is no longer for sale.")).back(self).run(p));
			else
				page.button(LanguageUtil.t("town.forsale.btn", "<red>Put town up for sale"), PermissionUtil.can(player, "town.forsale"), (p, v) -> ScreenFactory.amount(LanguageUtil.t("town.forsale.btn", "<red>Put town up for sale"),
					null, LanguageUtil.t("town.forsale.price", "Price"), null, false, self, (pl, price) -> Action.of("town forsale " + TextInputUtil.num(price))
						.check(() -> town.isForSale() && Math.abs(town.getForSalePrice() - price) < 0.005)
						.ok(LanguageUtil.t("town.forsale.ok", "Your town is for sale for <price>.", "price", EconomyUtil.money(price))).back(self).run(pl)).open(p));
			// Last: the mayor can delete the town, anyone else can leave it.
			if (mayor)
				page.button(LanguageUtil.t("town.delete", "<red>Delete town"), PermissionUtil.can(player, "town.delete"), (p, v) -> Action.of("town delete")
					.confirm(TownySettings.getTownRuinsEnabled()
						? (TownySettings.getTownRuinsReclaimEnabled()
							? LanguageUtil.t("town.delete.confirm.reclaim", "<red><bold>You are about to delete your town, <name>.</bold></red> It will lie in ruins for <max> hours, open for anyone to grief, and then be removed for good. After <min> hours a resident can reclaim it.",
								"name", town.getName(), "max", TownySettings.getTownRuinsMaxDurationHours(), "min", TownySettings.getTownRuinsMinDurationHours())
							: LanguageUtil.t("town.delete.confirm.ruins", "<red><bold>You are about to delete your town, <name>.</bold></red> It will lie in ruins for <max> hours, open for anyone to grief, and then be removed for good.",
								"name", town.getName(), "max", TownySettings.getTownRuinsMaxDurationHours()))
						: LanguageUtil.t("town.delete.confirm", "<red><bold>You are about to delete your town, <name>.</bold></red> All of its land will be unclaimed, and every resident, you included, will be left without a town.", "name", town.getName()))
					.check(() -> !TownyUniverse.getInstance().hasTown(town.getUUID()))
					.ok(LanguageUtil.t("town.delete.ok", "<name> has been deleted.", "name", town.getName()))
					.back(self).then(() -> Hub.open(p))
					.run(p));
			else
				page.button(LanguageUtil.t("town.leave", "<red>Leave town"), PermissionUtil.can(player, "town.leave"), (p, v) -> Action.of("town leave")
					.confirm(LanguageUtil.t("town.leave.confirm", "Leave <name>?", "name", town.getName()))
					.check(() -> !town.equals(res.getTownOrNull()))
					.ok(LanguageUtil.t("town.leave.ok", "You left <name>.", "name", town.getName()))
					.back(self).then(() -> Hub.open(p))
					.run(p));
			// Only for a ruined town, after everything else.
			if (town.isRuined() && PermissionUtil.can(player, "town.reclaim"))
				page.button(LanguageUtil.t("town.reclaim", "<green>Reclaim this ruined town"), (p, v) -> Action.of("town reclaim")
					.confirm(LanguageUtil.t("town.reclaim.confirm", "Reclaim <name> and become its mayor?", "name", town.getName()))
					.check(() -> !town.isRuined()).ok(LanguageUtil.t("town.reclaim.ok", "The town is yours again.")).back(self).run(p));
		} else {
			page.buttonUnless(SpawnUtil.reasonNotToSpawn(player, town), TextUtil.spawnAt(town), null, (p, v) -> Action.of("town spawn " + town.getName() + " -ignore").confirm(EconomyUtil.spawnQuestion(p, town)).spawn().back(self).run(p));
			// /t baltop <town>: refused while the player's own town is ruined.
			Town myTown = res.getTownOrNull();
			page.button(LanguageUtil.t("bank.baltop", "$ Richest members"), EconomyUtil.eco() && (myTown == null || !myTown.isRuined()),
				(p, v) -> baltop(p, town.getName(), town::getResidents, self));
			if (!res.hasTown() && town.isOpen() && PermissionUtil.can(player, "town.join"))
				page.button(LanguageUtil.t("town.join", "<green>Join this town"), (p, v) -> Action.of("town join " + town.getName())
					.check(() -> town.equals(res.getTownOrNull()))
					.ok(LanguageUtil.t("notown.join.ok", "You joined <name>.", "name", town.getName()))
					.back(self).then(() -> Hub.open(p, "towns", "mytown"))
					.run(p));
			if (town.isForSale() && PermissionUtil.can(player, "town.buytown"))
				page.button(LanguageUtil.t("town.buytown", "<green>$ Buy this town (<price>)", "price", EconomyUtil.money(town.getForSalePrice())),
					(p, v) -> Action.of("town buytown " + town.getName())
						.check(() -> res.equals(town.getMayor()))
						.ok(LanguageUtil.t("town.buytown.ok", "You now own <name>.", "name", town.getName()))
						.back(self)
						.run(p));
		}
		// Buttons other plugins add always go last.
		page.pluginButtons(new TownScreenEvent(player, town, own));
		page.open(player);
	}

	// ------------------------------------------------------------------ residents

	public static void residents(Player player, Town town, Runnable back) {
		if (!PermissionUtil.can(player, "town.reslist")) {
			ScreenFactory.noPermission(back).open(player);
			return;
		}
		Runnable self = () -> residents(player, town, back);
		List<PickerOptions.Option> options = town.getResidents().stream()
			.sorted((a, b) -> {
				if (town.isMayor(a)) return -1;
				if (town.isMayor(b)) return 1;
				return a.getName().compareToIgnoreCase(b.getName());
			})
			.map(r -> new PickerOptions.Option(r.getName(),
				Component.text(r.getName() + (town.isMayor(r) ? " ★" : ""), ResidentUtil.online(r) ? NamedTextColor.GREEN : NamedTextColor.GRAY),
				r.getTownRanks().isEmpty() ? null : Component.text(String.join(", ", r.getTownRanks()))))
			.toList();
		ScreenFactory.pick(LanguageUtil.t("town.residents.title", "<gold><name>: residents", "name", town.getName()),
			LanguageUtil.t("town.residents.hint", "<gray>Green = online, ★ = mayor. Click someone to see more."), options, 0, null, back,
			(p, name) -> {
				Resident target = ResidentUtil.resident(name);
				if (target != null)
					ResidentMenu.open(p, target, self);
			}).open(player);
	}

	/** Invite players to the town, or see (and withdraw) the invites already sent. */
	private static void invites(Player player, Town town, Runnable back) {
		Runnable self = () -> invites(player, town, back);
		new Screen(LanguageUtil.t("town.invites.title", "<gold><name>: invite players", "name", town.getName()))
			.line(LanguageUtil.t("town.invites.count", "Invites waiting for an answer: <white><n>", "n", town.getSentInvites().size()))
			.button(LanguageUtil.t("town.invites.add", "<green>Invite player to town"), PermissionUtil.can(player, "town.invite.add"), (p, v) -> invite(p, town, self))
			.button(LanguageUtil.t("town.invites.sent", "View invites sent by town"), PermissionUtil.can(player, "town.invite.sent"), (p, v) -> InviteMenu.sentByTown(p, town, self))
			.refresh(self).back(back)
			.open(player);
	}

	private static void invite(Player player, Town town, Runnable back) {
		ScreenFactory.pick(LanguageUtil.t("town.invite.title", "Invite a player"),
			LanguageUtil.t("town.invite.hint", "<gray>Online players without a town are listed."),
			PickerOptions.onlinePlayerOptions(player, r -> !r.hasTown()), 0, null, back,
			(p, name) -> Action.of("town invite " + name)
				.check(() -> town.getSentInvites().stream().anyMatch(i -> i.getReceiver().getName().equalsIgnoreCase(name))
					|| town.hasResident(name))
				.ok(LanguageUtil.t("town.invite.ok", "Invite sent to <name>.", "name", name))
				.back(back)
				.run(p)).open(player);
	}

	// ------------------------------------------------------------------ land

	public static void land(Player player, Town town, Runnable back) {
		Runnable self = () -> land(player, town, back);
		WorldCoord here = WorldCoord.parseWorldCoord(player);
		Screen page = new Screen(LanguageUtil.t("town.land.title", "<gold><name>: claims", "name", town.getName())).back(back);
		page.line(LanguageUtil.t("town.land.used", "Plots claimed: <white><used>/<max></white> • Available: <white><free>",
			"used", town.getNumTownBlocks(), "max", town.getMaxTownBlocksAsAString(),
			"free", town.hasUnlimitedClaims() ? "∞" : String.valueOf(town.availableTownBlocks())));
		page.line(LanguageUtil.t("town.land.bonus", "Bonus plots: <white><bonus></white> • Bought: <white><bought>",
			"bonus", town.getBonusBlocks(), "bought", town.getPurchasedBlocks()));
		if (EconomyUtil.eco())
			page.line(LanguageUtil.t("town.land.cost", "Next claim costs <white><cost>", "cost", EconomyUtil.money(town.getTownBlockCost())));
		page.line(here.isWilderness()
			? LanguageUtil.t("town.land.here.wild", "<gray>You're standing in the wilderness.")
			: LanguageUtil.t("town.land.here.town", "<gray>You're standing in <white><name></white>.", "name", TextUtil.nameOr(here.getTownOrNull(), "?")));

		int before = town.getNumTownBlocks();
		page.button(LanguageUtil.t("town.claim", "<green>Claim this chunk"), PermissionUtil.can(player, "town.claim.town"), (p, v) -> Action.of("town claim")
			.check(() -> town.hasTownBlock(here))
			.ok(LanguageUtil.t("town.claim.ok", "Chunk claimed.")).back(self).run(p));
		page.button(LanguageUtil.t("town.claim.outpost", "<green>Claim an outpost here"), PermissionUtil.can(player, "town.claim.outpost"), (p, v) -> Action.of("town claim outpost")
			.check(() -> town.hasTownBlock(here))
			.ok(LanguageUtil.t("town.claim.outpost.ok", "Outpost claimed.")).back(self).run(p));
		page.button(LanguageUtil.t("town.claim.area", "<green>Claim an area"), PermissionUtil.can(player, "town.claim.town.multiple"), (p, v) -> area(p, true, town, self));
		page.button(LanguageUtil.t("town.claim.auto", "<green>Claim as much as possible"), PermissionUtil.can(player, "town.claim.town.multiple"), (p, v) -> Action.of("town claim auto")
			.check(() -> town.getNumTownBlocks() > before)
			.ok(LanguageUtil.t("town.claim.area.ok", "Land claimed.")).back(self).run(p));
		page.button(LanguageUtil.t("town.claim.fill", "<green>Fill in gaps"), PermissionUtil.can(player, "town.claim.fill"), (p, v) -> Action.of("town claim fill")
			.check(() -> town.getNumTownBlocks() > before)
			.ok(LanguageUtil.t("town.claim.area.ok", "Land claimed.")).back(self).run(p));
		page.button(LanguageUtil.t("town.takeover", "<green>Take over this claim"), PermissionUtil.can(player, "town.takeoverclaim"), (p, v) -> Action.of("town takeoverclaim")
			.confirm(LanguageUtil.t("town.takeover.confirm", "Take this claim over for your town?"))
			.check(() -> town.hasTownBlock(here))
			.ok(LanguageUtil.t("town.claim.ok", "Chunk claimed.")).back(self).run(p));
		page.button(LanguageUtil.t("town.buybonus", "<green>$ Buy extra plots"), PermissionUtil.can(player, "town.buy.bonus"), (p, v) -> ScreenFactory.amount(LanguageUtil.t("town.buybonus.title", "Buy extra plots"),
			EconomyUtil.eco() ? LanguageUtil.t("town.buybonus.cost", "<gray>Each extra plot costs about <cost>.", "cost", EconomyUtil.money(town.getBonusBlockCost())) : null,
			LanguageUtil.t("town.buybonus.label", "How many?"), 1.0, true, self, (pl, n) -> {
				int bought = town.getPurchasedBlocks();
				Action.of("town buy bonus " + TextInputUtil.num(n))
					.confirm(LanguageUtil.t("town.buybonus.confirm", "Buy <n> extra plot(s) for <price>?", "n", TextInputUtil.num(n), "price", bonusCost(town, (int) Math.round(n))))
					.check(() -> town.getPurchasedBlocks() > bought)
					.ok(LanguageUtil.t("town.buybonus.ok", "Bought <n> extra plot(s).", "n", TextInputUtil.num(n))).back(self).run(pl);
			}).open(p));
		page.button(LanguageUtil.t("town.unclaim", "<red>Unclaim this chunk"), PermissionUtil.can(player, "town.unclaim"), (p, v) -> Action.of("town unclaim")
			.confirm(unclaimCost(1))
			.check(() -> !town.hasTownBlock(here))
			.ok(LanguageUtil.t("town.unclaim.ok", "Chunk unclaimed.")).back(self).run(p));
		page.button(LanguageUtil.t("town.unclaim.area", "<red>Unclaim an area"), PermissionUtil.can(player, "town.unclaim"), (p, v) -> area(p, false, town, self));
		page.button(LanguageUtil.t("town.unclaim.all", "<red>Unclaim everything"), PermissionUtil.can(player, "town.unclaim.all"), (p, v) -> Action.of("town unclaim all")
			.confirm(LanguageUtil.t("town.unclaim.title", "Unclaim"), LanguageUtil.t("town.unclaim.all.q", "Give up <b>all</b> of your town's land except the home plot?"))
			.check(() -> town.getNumTownBlocks() < before)
			.ok(LanguageUtil.t("town.unclaim.area.ok", "Land unclaimed.")).back(self).run(p));
		page.open(player);
	}

	private static String bonusCost(Town town, int n) {
		try {
			return EconomyUtil.money(town.getBonusBlockCostN(n));
		} catch (Exception e) {
			return "?";
		}
	}

	/** When unclaiming costs money (a negative refund), Towny asks first: the question, else null. */
	private static @Nullable Component unclaimCost(int chunks) {
		if (!EconomyUtil.eco() || TownySettings.getClaimRefundPrice() >= 0)
			return null;
		double each = -TownySettings.getClaimRefundPrice();
		return chunks == 1
			? LanguageUtil.t("town.unclaim.cost.confirm", "Unclaiming costs <price>. Unclaim this chunk?", "price", EconomyUtil.money(each))
			: LanguageUtil.t("town.unclaim.costs.confirm", "Unclaiming costs <price> a chunk. Unclaim?", "price", EconomyUtil.money(each));
	}

	/** Claim or unclaim a square or circle around the player. */
	private static void area(Player player, boolean claim, Town town, Runnable back) {
		int before = town.getNumTownBlocks();
		new Screen(claim ? LanguageUtil.t("town.area.claim", "Claim an area") : LanguageUtil.t("town.area.unclaim", "Unclaim an area"))
			.line(LanguageUtil.t("town.area.body", "Pick a shape and how far it reaches from where you're standing, in chunks."))
			.input(DialogInput.singleOption("shape", LanguageUtil.t("town.area.shape", "Shape"), List.of(
				SingleOptionDialogInput.OptionEntry.create("rect", LanguageUtil.t("town.area.rect", "Square"), true),
				SingleOptionDialogInput.OptionEntry.create("circle", LanguageUtil.t("town.area.circle", "Circle"), false))).build())
			.input(DialogInput.numberRange("radius", LanguageUtil.t("town.area.radius", "Radius"), 1, 10).step(1f).initial(2f).build())
			.submitButton(claim ? LanguageUtil.t("town.area.go.claim", "<green>Claim") : LanguageUtil.t("town.area.go.unclaim", "<red>Unclaim"), (p, v) -> {
				String shape = "circle".equals(v.getText("shape")) ? "circle" : "rect";
				Float radius = v.getFloat("radius");
				int r = radius == null ? 1 : Math.max(1, Math.round(radius));
				Action.of("town " + (claim ? "claim " : "unclaim ") + shape + " " + r)
					.confirm(claim ? null : unclaimCost(-1))
					.check(() -> claim ? town.getNumTownBlocks() > before : town.getNumTownBlocks() < before)
					.ok(claim ? LanguageUtil.t("town.claim.area.ok", "Land claimed.") : LanguageUtil.t("town.unclaim.area.ok", "Land unclaimed."))
					.back(back).run(p);
			})
			.back(back)
			.open(player);
	}

	// ------------------------------------------------------------------ bank

	public static void bank(Player player, Town town, Runnable back) {
		Runnable self = () -> bank(player, town, back);
		Screen page = new Screen(LanguageUtil.t("town.bank.title", "<gold><name>: bank", "name", town.getName())).back(back);
		if (!EconomyUtil.eco()) {
			page.line(LanguageUtil.t("bank.noeco", "<gray>This server has no economy, so there's no bank."));
			page.open(player);
			return;
		}
		page.line(LanguageUtil.t("bank.balance", "Balance: <white><money>", "money", EconomyUtil.balance(town)));
		if (town.getBankCap() > 0)
			page.line(LanguageUtil.t("bank.cap", "Limit: <white><money>", "money", EconomyUtil.money(town.getBankCap())));
		if (town.isBankrupt())
			page.line(LanguageUtil.t("bank.bankrupt", "<red>Bankrupt: owes <money>", "money", EconomyUtil.money(town.getDebtBalance())));
		page.line(LanguageUtil.t("bank.upkeep", "Daily upkeep: <white><money>", "money", EconomyUtil.money(TownySettings.getTownUpkeepCost(town))));
		bankButtons(page, player, "town", town, town::getResidents, self);
		page.open(player);
	}

	/** Deposit / withdraw / history buttons shared by towns and nations. */
	static void bankButtons(Screen page, Player player, String root, Government government,
							java.util.function.Supplier<List<Resident>> members, Runnable self) {
		String name = government.getName();
		java.util.function.DoubleSupplier balance = () -> EconomyUtil.holding(government);
		page.button(LanguageUtil.t("bank.deposit", "<green>$ Deposit"), PermissionUtil.can(player, root + ".deposit"), (p, v) -> ScreenFactory.amount(LanguageUtil.t("bank.deposit.title", "Deposit into <name>", "name", name),
			null, LanguageUtil.t("bank.amount", "Amount"), null, true, self, (pl, amount) -> {
				double before = balance.getAsDouble();
				Action.of(root + " deposit " + TextInputUtil.num(amount))
					.check(() -> balance.getAsDouble() > before)
					.ok(LanguageUtil.t("bank.deposit.ok", "Deposited <money>.", "money", EconomyUtil.money(amount))).back(self).run(pl);
			}).open(p));
		page.button(LanguageUtil.t("bank.withdraw", "<red>Withdraw"), PermissionUtil.can(player, root + ".withdraw"), (p, v) -> ScreenFactory.amount(LanguageUtil.t("bank.withdraw.title", "Withdraw from <name>", "name", name),
			null, LanguageUtil.t("bank.amount", "Amount"), null, true, self, (pl, amount) -> {
				double before = balance.getAsDouble();
				Action.of(root + " withdraw " + TextInputUtil.num(amount))
					.check(() -> balance.getAsDouble() < before)
					.ok(LanguageUtil.t("bank.withdraw.ok", "Withdrew <money>.", "money", EconomyUtil.money(amount))).back(self).run(pl);
			}).open(p));
		page.button(LanguageUtil.t("bank.history", "$ Bank history"), PermissionUtil.can(player, root + ".bankhistory"), (p, v) -> bankHistory(p, government, self));
		// Town baltop has no permission of its own (but not for a ruined town); nation baltop does.
		page.button(LanguageUtil.t("bank.baltop", "$ Richest members"), government instanceof Town t ? !t.isRuined() : PermissionUtil.can(player, root + ".baltop"),
			(p, v) -> baltop(p, name, members, self));
	}

	/** The bank's recent transactions, newest first: what Towny's bank history book shows. */
	public static void bankHistory(Player player, Government government, Runnable back) {
		Screen page = new Screen(LanguageUtil.t("bank.history.title", "<gold><name>: bank history", "name", government.getName())).back(back);
		List<String> history;
		try {
			history = government.getAccount().getAuditor().getAuditHistory();
		} catch (Exception e) {
			history = List.of();
		}
		if (history.isEmpty())
			page.line(LanguageUtil.t("bank.history.empty", "<gray>No transactions yet."));
		int shown = 0;
		for (int i = history.size() - 1; i >= 0; i--) {
			if (++shown > HISTORY_SHOWN) {
				page.line(LanguageUtil.t("bank.history.more", "<gray>…and <n> older.", "n", history.size() - HISTORY_SHOWN));
				break;
			}
			page.line(TextUtil.text(history.get(i)));
		}
		page.open(player);
	}

	private static final int HISTORY_SHOWN = 30;

	/** The members sorted by how much money they have, like Towny's baltop book. */
	static void baltop(Player player, String name, java.util.function.Supplier<List<Resident>> members, Runnable back) {
		List<Resident> list = new ArrayList<>(members.get());
		// Balances can come from the economy plugin, so read them off the main thread, like Towny does.
		ScreenTracker.load(player, () -> {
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
			return money;
		}, money -> {
			Screen page = new Screen(LanguageUtil.t("bank.baltop.title", "<gold><name>: richest members", "name", name)).back(back);
			int rank = 0;
			for (Resident r : list)
				page.line(LanguageUtil.t("info.top.line", "<gray><rank>.</gray> <white><name></white> <gray>— <value>",
					"rank", ++rank, "name", r.getName(), "value", EconomyUtil.money(money.get(r))));
			if (list.isEmpty())
				page.line(LanguageUtil.t("info.top.empty", "<gray>(none)"));
			page.open(player);
		});
	}

	// ------------------------------------------------------------------ settings & rules

	public static void settings(Player player, Town town, Runnable back) {
		Runnable self = () -> settings(player, town, back);
		Screen page = new Screen(LanguageUtil.t("town.settings.title", "<gold><name>: permissions & settings", "name", town.getName())).back(back);
		page.button(LanguageUtil.t("town.perms.edit", "⛏ Edit default perms"), PermissionUtil.can(player, "town.set.perm"), (p, v) -> PermGrid.open(p,
			LanguageUtil.t("town.perms.title", "<gold><name>: permissions", "name", town.getName()),
			town::getPermissions, PermGrid.TOWN_WORDS, "town set perm", self));
		page.button(LanguageUtil.t("town.perms.reset", "<yellow>⛏ Apply perms to all plots"), PermissionUtil.can(player, "town.set.perm"), (p, v) -> ScreenFactory.confirm(LanguageUtil.t("town.perms.reset.title", "Apply perms to all plots"),
			LanguageUtil.t("town.perms.reset.q", "Reset every town-owned plot to the town's default permissions?"), self,
			() -> Action.of("town set perm reset").back(self).run(p)).open(p));
		Setting.name(page, player, "town.set.name", LanguageUtil.t("town.set.name", "⚙ Town name"), town::getName, "town set name", self);
		Setting.text(page, player, "town.set.tag", LanguageUtil.t("town.set.tag", "⚙ Tag (up to <n> letters)", "n", TownySettings.getMaxTagLength()), town::getTag, Math.max(1, TownySettings.getMaxTagLength()), false, "town set tag", "clear", self);
		Setting.number(page, player, "town.set.taxes", LanguageUtil.t("town.set.taxes", "⚙ Resident tax"), town::getTaxes, false, "town set taxes", self);
		Setting.number(page, player, "town.set.plottax", LanguageUtil.t("town.set.plottax", "⚙ Plot tax"), town::getPlotTax, false, "town set plottax", self);
		Setting.number(page, player, "town.set.shoptax", LanguageUtil.t("town.set.shoptax", "⚙ Shop tax"), town::getCommercialPlotTax, false, "town set shoptax", self);
		Setting.number(page, player, "town.set.embassytax", LanguageUtil.t("town.set.embassytax", "⚙ Embassy tax"), town::getEmbassyPlotTax, false, "town set embassytax", self);
		Setting.number(page, player, "town.set.plotprice", LanguageUtil.t("town.set.plotprice", "⚙ Plot price"), town::getPlotPrice, false, "town set plotprice", self);
		Setting.number(page, player, "town.set.shopprice", LanguageUtil.t("town.set.shopprice", "⚙ Shop price"), town::getCommercialPlotPrice, false, "town set shopprice", self);
		Setting.number(page, player, "town.set.embassyprice", LanguageUtil.t("town.set.embassyprice", "⚙ Embassy price"), town::getEmbassyPlotPrice, false, "town set embassyprice", self);
		Setting.number(page, player, "town.set.spawncost", LanguageUtil.t("town.set.spawncost", "⚙ Spawn cost"), town::getSpawnCost, false, "town set spawncost", self);
		Setting.number(page, player, "town.set.taxpercentcap", LanguageUtil.t("town.set.taxcap", "⚙ Max % tax"), town::getMaxPercentTaxAmount, false, "town set taxpercentcap", self);
		Map<String, String> colours = TownySettings.getTownColorsMap();
		page.button(LanguageUtil.t("town.set.mapcolor", "⚙ Map colour"), PermissionUtil.can(player, "town.set.mapcolor"), (p, v) -> ScreenFactory.pick(LanguageUtil.t("town.set.mapcolor.title", "Map colour"), null,
			PickerOptions.stringOptions(new TreeMap<>(colours).keySet()), 0, null, self, (pl, colour) -> Action.of("town set mapcolor " + colour)
				.check(() -> Objects.equals(town.getMapColorHexCode(), colours.get(colour)))
				.ok(LanguageUtil.t("setting.updated", "<label> updated.", "label", LanguageUtil.t("town.set.mapcolor.title", "Map colour"))).back(self).run(pl)).open(p));
		WorldCoord here = WorldCoord.parseWorldCoord(player);
		page.button(LanguageUtil.t("town.sethome", "⚙ Make this the home plot"), PermissionUtil.can(player, "town.set.homeblock"), (p, v) -> Action.of("town set homeblock")
			.check(() -> {
				TownBlock home = town.getHomeBlockOrNull();
				return home != null && home.getWorldCoord().equals(here);
			})
			.ok(LanguageUtil.t("town.sethome.ok", "Home plot moved here.")).back(self).run(p));
		Location at = player.getLocation();
		page.button(LanguageUtil.t("town.setspawn", "⚙ Set town spawn here"), PermissionUtil.can(player, "town.set.spawn"), (p, v) -> Action.of("town set spawn")
			.check(() -> {
				Location spawn = town.getSpawnOrNull();
				return spawn != null && spawn.getWorld().equals(at.getWorld()) && spawn.distanceSquared(at) < 2;
			})
			.ok(LanguageUtil.t("town.setspawn.ok", "Town spawn set.")).back(self).run(p));
		page.button(LanguageUtil.t("town.setoutpost", "⚙ Set outpost spawn here"), PermissionUtil.can(player, "town.set.outpost"), (p, v) -> Action.of("town set outpost").back(self).run(p));
		page.open(player);
	}

	public static void toggles(Player player, Town town, Runnable back) {
		List<ScreenFactory.Toggle> toggles = new ArrayList<>();
		toggle(toggles, player, "pvp", LanguageUtil.t("town.toggle.pvp", "PvP"), town::isPVP);
		toggle(toggles, player, "public", LanguageUtil.t("town.toggle.public", "Public (others can see spawn & teleport)"), town::isPublic);
		toggle(toggles, player, "open", LanguageUtil.t("town.toggle.open", "Open (anyone can join)"), town::isOpen);
		toggle(toggles, player, "explosion", LanguageUtil.t("town.toggle.explosion", "Explosions"), town::isExplosion);
		toggle(toggles, player, "fire", LanguageUtil.t("town.toggle.fire", "Fire spread"), town::isFire);
		toggle(toggles, player, "mobs", LanguageUtil.t("town.toggle.mobs", "Hostile mobs"), town::hasMobs);
		toggle(toggles, player, "taxpercent", LanguageUtil.t("town.toggle.taxpercent", "Tax is a percentage"), town::isTaxPercentage);
		toggle(toggles, player, "neutral", LanguageUtil.t("town.toggle.neutral", "Peaceful"), town::isNeutral);
		// As /town toggle nationzone: only for a town that has a nation zone.
		if (town.getNationZoneSize() >= 1)
			toggle(toggles, player, "nationzone", LanguageUtil.t("town.toggle.nationzone", "Nation zone"), town::isNationZoneEnabled);
		ScreenFactory.toggles(LanguageUtil.t("town.toggles.title", "<gold><name>: rules", "name", town.getName()),
			LanguageUtil.t("town.toggles.hint", "<gray>Tick what should be on, then save. Some changes cost money or have a cooldown."), toggles, back, null).open(player);
	}

	private static void toggle(List<ScreenFactory.Toggle> list, Player player, String word, Component label, java.util.function.BooleanSupplier state) {
		if (PermissionUtil.can(player, "town.toggle." + word))
			list.add(new ScreenFactory.Toggle(label, state, on -> "town toggle " + word + (on ? " on" : " off")));
	}

	public static void perms(Player player, Town town, Runnable back) {
		Runnable self = () -> perms(player, town, back);
		new Screen(LanguageUtil.t("town.perms.title", "<gold><name>: permissions", "name", town.getName()))
			.line(LanguageUtil.t("town.perms.body", "These are the default permissions for your town's land. Individual plots can override them."))
			.button(LanguageUtil.t("town.perms.editall", "Edit default permissions"), (p, v) -> PermGrid.open(p,
				LanguageUtil.t("town.perms.title", "<gold><name>: permissions", "name", town.getName()),
				town::getPermissions, PermGrid.TOWN_WORDS, "town set perm", self))
			.button(LanguageUtil.t("town.perms.apply", "<yellow>Apply to all town plots"), (p, v) -> ScreenFactory.confirm(LanguageUtil.t("town.perms.apply.title", "Apply to all town plots"),
				LanguageUtil.t("town.perms.reset.q", "Reset every town-owned plot to the town's default permissions?"), self,
				() -> Action.of("town set perm reset").back(self).run(p)).open(p))
			.back(back)
			.open(player);
	}

	// ------------------------------------------------------------------ people: ranks, outlaws, trust

	public static void people(Player player, Town town, Runnable back) {
		Runnable self = () -> people(player, town, back);
		Screen page = new Screen(LanguageUtil.t("town.people.title", "<gold><name>: people", "name", town.getName())).back(back);

		List<String> ranks = TownyPerms.getTownRanks(town);
		boolean rankList = PermissionUtil.can(player, "town.ranklist");
		if (ranks.isEmpty())
			page.line(LanguageUtil.t("town.ranks.none", "<gray>This server has no town ranks."));
		for (String rank : rankList ? ranks : List.<String>of()) {
			String members = town.getRank(rank).stream().map(Resident::getName).sorted(String.CASE_INSENSITIVE_ORDER).collect(Collectors.joining(", "));
			page.line(LanguageUtil.t("town.ranks.line", "<yellow><rank>:</yellow> <members>", "rank", rank,
				"members", members.isEmpty() ? "-" : members));
		}
		if (!ranks.isEmpty())
			page.line(LanguageUtil.t("town.ranks.hint", "<gray>Click a rank to see who holds it, and to give or take it away."));
		for (String rank : ranks)
			ManagedList.rankButton(page, player, "town", rank, town::getResidents, Resident::hasTownRank, self);

		page.button(LanguageUtil.t("town.outlaws", "☠ Outlaws (<n>)", "n", town.getOutlaws().size()), (p, v) -> ManagedList.open(p, new ManagedList.Spec(
			LanguageUtil.t("town.outlaws.title", "Outlaws"), LanguageUtil.t("town.outlaws.hint", "<gray>Outlaws can be kept out of, or teleported out of, your town."),
			() -> town.getOutlaws().stream().map(Resident::getName).toList(),
			() -> PickerOptions.onlinePlayerOptions(p, r -> !town.hasResident(r)), true,
			PermissionUtil.can(p, "town.outlaw") ? n -> "town outlaw add " + n : null,
			PermissionUtil.can(p, "town.outlaw") ? n -> "town outlaw remove " + n : null,
			town::hasOutlaw, null), self));
		page.button(LanguageUtil.t("town.trusted", "✔ Trusted players (<n>)", "n", town.getTrustedResidents().size()), (p, v) -> ManagedList.open(p, new ManagedList.Spec(
			LanguageUtil.t("town.trusted.title", "Trusted players"), LanguageUtil.t("town.trusted.hint", "<gray>Trusted players can build anywhere in town, like residents."),
			() -> town.getTrustedResidents().stream().map(Resident::getName).toList(),
			() -> PickerOptions.onlinePlayerOptions(p, r -> !town.hasResident(r)), true,
			PermissionUtil.can(p, "town.trust") ? n -> "town trust add " + n : null,
			PermissionUtil.can(p, "town.trust") ? n -> "town trust remove " + n : null,
			n -> {
				Resident r = ResidentUtil.resident(n);
				return r != null && town.hasTrustedResident(r);
			}, null), self));
		page.button(LanguageUtil.t("town.trustedtowns", "✔ Trusted towns (<n>)", "n", town.getTrustedTowns().size()), (p, v) -> ManagedList.open(p, new ManagedList.Spec(
			LanguageUtil.t("town.trustedtowns.title", "Trusted towns"), LanguageUtil.t("town.trustedtowns.hint", "<gray>Every resident of a trusted town is treated as trusted."),
			() -> town.getTrustedTowns().stream().map(Town::getName).toList(),
			() -> PickerOptions.townOptions(t -> !t.equals(town)), true,
			PermissionUtil.can(p, "town.trusttown") ? n -> "town trusttown add " + n : null,
			PermissionUtil.can(p, "town.trusttown") ? n -> "town trusttown remove " + n : null,
			n -> {
				Town t = TownUtil.town(n);
				return t != null && town.hasTrustedTown(t);
			}, null), self));
		page.open(player);
	}


	// ------------------------------------------------------------------ jail

	public static void jail(Player player, Town town, Runnable back) {
		Runnable self = () -> jail(player, town, back);
		Screen page = new Screen(LanguageUtil.t("town.jail.title", "<gold><name>: jail", "name", town.getName())).back(back);
		boolean jailList = PermissionUtil.can(player, "town.jail.list");
		if (jailList)
			page.line(LanguageUtil.t("town.jail.count", "Jails: <white><jails></white> • Prisoners: <white><n>", "jails", town.getJails().size(), "n", town.getJailedPlayerCount()));
		else
			page.line(TextUtil.noPermission());
		int n = 0;
		for (Jail jail : jailList ? town.getJails() : List.<Jail>of()) {
			n++;
			WorldCoord wc = jail.getTownBlock().getWorldCoord();
			page.line(LanguageUtil.t("town.jail.jailline", "<gray>• <white><name></white> at <world> <x>, <z> (<cells> cell(s))",
				"name", jail.hasName() ? jail.getName() : "#" + n, "world", wc.getWorldName(),
				"x", wc.getX() * 16, "z", wc.getZ() * 16, "cells", jail.getJailCellCount()));
		}
		if (jailList && town.getJailedPlayerCount() > 0)
			page.line(LanguageUtil.t("town.jail.prisoners", "<yellow>Prisoners:"));
		for (Resident prisoner : jailList ? town.getJailedResidents() : List.<Resident>of())
			page.line(LanguageUtil.t("town.jail.line", "<gray>• <white><name></white> (<hours>h left)", "name", prisoner.getName(), "hours", ResidentUtil.jailHoursLeft(prisoner)));

		page.button(LanguageUtil.t("town.jail.put", "<red>Jail a resident"), PermissionUtil.can(player, "town.jail") && town.hasJails(), (p, v) -> ScreenFactory.pick(LanguageUtil.t("town.jail.put.title", "Jail a resident"), null,
				PickerOptions.residentOptions(town.getResidents().stream().filter(r -> !r.isJailed() && !town.isMayor(r)).toList()), 0, null, self,
				(pl, name) -> jailForm(pl, name, self)).open(p));
		page.button(LanguageUtil.t("town.jail.free", "<green>Release a prisoner"), PermissionUtil.can(player, "town.unjail") && town.getJailedPlayerCount() > 0, (p, v) -> ScreenFactory.pick(LanguageUtil.t("town.jail.free.title", "Release a prisoner"), null,
				PickerOptions.residentOptions(town.getJailedResidents()), 0, null, self, (pl, name) -> Action.of("town unjail " + name)
					.check(() -> {
						Resident r = ResidentUtil.resident(name);
						return r != null && !r.isJailed();
					})
					.ok(LanguageUtil.t("town.jail.free.ok", "<name> was released.", "name", name)).back(self).run(pl)).open(p));
		page.button(LanguageUtil.t("town.jail.primary", "Make this the main jail"), PermissionUtil.can(player, "town.set.primaryjail"), (p, v) -> Action.of("town set primaryjail").back(self).run(p));
		if (!town.hasJails())
			page.line(LanguageUtil.t("town.jail.nojail", "<gray>Your town has no jail plots. Set a plot's type to Jail first."));
		page.open(player);
	}

	static void jailForm(Player player, String name, Runnable back) {
		ScreenFactory.amount(LanguageUtil.t("town.jail.form", "Jail <name>", "name", name), null, LanguageUtil.t("town.jail.hours", "Hours"), 1.0, true, back,
			// Towny reads a plain number as seconds.
			(p, hours) -> Action.of("town jail " + name + " " + Math.round(hours * 3600))
				.check(() -> {
					Resident r = ResidentUtil.resident(name);
					return r != null && r.isJailed();
				})
				.ok(LanguageUtil.t("town.jail.ok", "<name> has been jailed.", "name", name)).back(back).run(p)).open(player);
	}

	// ------------------------------------------------------------------ plots overview & outposts

	public static void plots(Player player, Town town, Runnable back) {
		if (!PermissionUtil.can(player, "town.plots")) {
			ScreenFactory.noPermission(back).open(player);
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
		Screen page = new Screen(LanguageUtil.t("town.plots.title", "<gold><name>: plots", "name", town.getName())).back(back);
		page.line(LanguageUtil.t("town.plots.summary", "Total <white><total></white> • Owned by residents <white><owned></white> • For sale <white><sale>",
			"total", town.getNumTownBlocks(), "owned", owned, "sale", forSale));
		byType.forEach((type, n) -> page.line(LanguageUtil.t("town.plots.type", "<gray>• <type>: <white><n>", "type", type, "n", n)));
		if (town.hasPlotGroups())
			page.line(LanguageUtil.t("town.plots.groups", "Plot groups: <white><list>", "list",
				town.getPlotGroups().stream().map(g -> g.getName()).sorted(String.CASE_INSENSITIVE_ORDER).collect(Collectors.joining(", "))));
		if (town.hasDistricts())
			page.line(LanguageUtil.t("town.plots.districts", "Districts: <white><list>", "list",
				town.getDistricts().stream().map(d -> d.getName()).sorted(String.CASE_INSENSITIVE_ORDER).collect(Collectors.joining(", "))));
		page.button(LanguageUtil.t("town.plots.here", "▦ The plot I'm on"), (p, v) -> PlotMenu.open(p, self));
		page.open(player);
	}

	private static void outposts(Player player, Town town, Runnable back) {
		List<PickerOptions.Option> options = new ArrayList<>();
		TownUtil.outposts(town).forEach((number, label) -> options.add(new PickerOptions.Option(String.valueOf(number), Component.text(label), null,
			SpawnUtil.reasonNotToSpawnAtOutpost(player, town, number))));
		ScreenFactory.pick(LanguageUtil.t("town.outposts.title", "Spawn at Outpost"), LanguageUtil.t("town.outposts.hint", "<gray>Click one to spawn there."),
			options, 0, null, back, (p, number) -> Action.of("town outpost -ignore " + number).confirm(EconomyUtil.spawnQuestion(p, town)).spawn().back(back).run(p)).open(player);
	}
}
