package com.goosewaremc.guifortowny.gui.menu;

import com.goosewaremc.guifortowny.events.ProfileScreenEvent;
import com.palmergames.bukkit.towny.TownyFormatter;
import com.palmergames.bukkit.towny.huds.HUDManager;
import com.palmergames.bukkit.towny.huds.providers.ServerHUD;
import com.palmergames.bukkit.towny.object.Nation;
import com.palmergames.bukkit.towny.object.Resident;
import com.palmergames.bukkit.towny.object.Town;
import com.palmergames.bukkit.towny.object.TownBlock;
import com.palmergames.bukkit.towny.object.Translator;
import com.palmergames.bukkit.towny.object.statusscreens.StatusScreen;
import com.goosewaremc.guifortowny.gui.actions.Action;
import com.goosewaremc.guifortowny.gui.components.PickerOptions;
import com.goosewaremc.guifortowny.gui.components.ScreenFactory;
import com.goosewaremc.guifortowny.utils.LanguageUtil;
import com.goosewaremc.guifortowny.gui.components.Screen;
import com.goosewaremc.guifortowny.utils.ResidentUtil;
import com.goosewaremc.guifortowny.utils.EconomyUtil;
import com.goosewaremc.guifortowny.utils.PermissionUtil;
import com.goosewaremc.guifortowny.utils.TextUtil;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/** A player's profile: your own settings, or another player with whatever you're allowed to do to them. */
public final class ResidentMenu {

	/** Resident modes that "resident toggle &lt;mode&gt;" switches on and off, with their permission node suffix. */
	private static final String[][] MODES = {
		{"map", "Show the map as you move"},
		{"plotborder", "Show plot borders as you move"},
		{"constantplotborder", "Always show plot borders"},
		{"townborder", "Show town borders"},
		{"townclaim", "Claim land as you walk"},
		{"townunclaim", "Unclaim land as you walk"},
		{"plotgroup", "Add plots to a group as you walk"},
		{"district", "Add plots to a district as you walk"},
		{"ignoreplots", "Hide plot messages"},
		{"ignoreinvites", "Ignore invites"},
		{"infotool", "Info tool"},
		{"bedspawn", "Respawn at your bed"},
		{"perm", "Show permissions as you move"},
	};

	private ResidentMenu() {}

	public static void open(Player player, Resident target, Runnable back) {
		Resident me = ResidentUtil.resident(player);
		if (me == null || target == null)
			return;
		if (!me.equals(target) && !PermissionUtil.can(player, "resident.otherresident")) {
			ScreenFactory.noPermission(back).open(player);
			return;
		}
		Runnable self = () -> open(player, target, back);
		if (me.equals(target)) {
			profile(new Screen(LanguageUtil.t("res.title", "<gold><bold><name>", "name", me.getName())).back(back).refresh(self), player, me, self);
			return;
		}
		StatusLinks.build(player, () -> TownyFormatter.getStatus(target, player).getFormattedStatusScreen(), self, status -> {
			Screen page = new Screen(LanguageUtil.t("res.title", "<gold><bold><name>", "name", target.getName())).back(back).bodyWidth(420);
			page.line(status);
			otherButtons(page, player, me, target, self);
			// Buttons other plugins add always go last.
			page.pluginButtons(new ProfileScreenEvent(player, target, false));
			page.open(player);
		});
	}

	// ------------------------------------------------------------------ all residents (main view)

	/** The main view's "All Residents": find another player to view their profile. */
	public static void allResidents(Screen page, Player player, Runnable self) {
		ResList.show(page, player, self);
	}

	// ------------------------------------------------------------------ your own profile

	/** The main view's "My Profile": who you are, and everything you can manage about yourself. */
	public static void profile(Screen page, Player player, Resident me, Runnable self) {
		// Towny's own status screen (what /resident shows in chat) goes at the top, as on the town page.
		StatusLinks.build(player, () -> {
			StatusScreen screen = TownyFormatter.getStatus(me, player);
			Component lastOnline = screen.getComponentOrNull("lastonline");
			if (lastOnline != null)
				screen.replaceComponent("lastonline", StatusLinks.withoutClicks(lastOnline));
			return screen.getFormattedStatusScreen();
		}, self, status -> profile(page, player, me, self, status));
	}

	private static void profile(Screen page, Player player, Resident me, Runnable self, Component status) {
		page.heading(LanguageUtil.t("res.title", "<gold><bold><name>", "name", me.getName()));
		page.line(status);
		if (!page.inHub())
			page.bodyWidth(420);
		waitingInvites(page, me);

		page.button(LanguageUtil.t("res.friends", "☺ My friends (<n>)", "n", me.getFriends().size()), PermissionUtil.can(player, "resident.friend"), (p, v) -> ManagedList.open(p, new ManagedList.Spec(
			LanguageUtil.t("res.friends.title", "Friends"), LanguageUtil.t("res.friends.hint", "<gray>Friends get the 'Friends' permissions on plots you own."),
			() -> me.getFriends().stream().map(Resident::getName).toList(),
			() -> PickerOptions.onlinePlayerOptions(p, r -> !me.hasFriend(r)), true,
			n -> "resident friend add " + n, n -> "resident friend remove " + n,
			n -> {
				Resident r = ResidentUtil.resident(n);
				return r != null && me.hasFriend(r);
			},
			() -> ScreenFactory.confirm(LanguageUtil.t("res.friends.clear", "Remove all friends"), LanguageUtil.t("res.friends.clear.q", "Remove everyone from your friends list?"),
				self, () -> Action.of("resident friend clear").check(() -> me.getFriends().isEmpty())
					.ok(LanguageUtil.t("res.friends.cleared", "Your friends list is empty.")).back(self).run(p)).open(p)), self));
		if (PermissionUtil.can(player, "resident.set.about"))
			Setting.text(page, player, "resident.set.about", LanguageUtil.t("res.setabout", "✎ About me"), me::getAbout, 160, true, "resident set about", "clear", self);
		else
			page.button(LanguageUtil.t("res.setabout", "✎ About me"), false, (p, v) -> {});
		page.button(LanguageUtil.t("res.myplots", "▦ My plots"), (p, v) -> myPlots(p, me, self));
		page.button(LanguageUtil.t("res.myplots.rules", "⚖ My plot rules"),
			PermissionUtil.canAny(player, "resident.toggle.pvp", "resident.toggle.fire", "resident.toggle.explosion", "resident.toggle.mobs"), (p, v) -> {
				List<ScreenFactory.Toggle> toggles = new ArrayList<>();
				addPlotToggle(toggles, p, me, "pvp", LanguageUtil.t("res.toggle.pvp", "PvP"));
				addPlotToggle(toggles, p, me, "fire", LanguageUtil.t("res.toggle.fire", "Fire spread"));
				addPlotToggle(toggles, p, me, "explosion", LanguageUtil.t("res.toggle.explosion", "Explosions"));
				addPlotToggle(toggles, p, me, "mobs", LanguageUtil.t("res.toggle.mobs", "Hostile mobs"));
				ScreenFactory.toggles(LanguageUtil.t("res.myplots.rules.title", "Rules for plots you own"), null, toggles, self, null).open(p);
			});
		page.button(LanguageUtil.t("res.perms", "⛏ My plot permissions"), PermissionUtil.can(player, "resident.set.perm"), (p, v) -> PermGrid.open(p,
			LanguageUtil.t("res.perms.title", "Permissions for plots you own"), me::getPermissions, PermGrid.RESIDENT_WORDS, "resident set perm", self));
		page.button(LanguageUtil.t("res.settings", "⚙ Settings"), (p, v) -> settings(p, me, self));

		boolean outlawList = PermissionUtil.can(player, "resident.outlawlist");
		boolean trustList = PermissionUtil.can(player, "resident.trustlist");
		page.button(LanguageUtil.t("res.standing", "Where I'm outlawed / trusted"),
			(outlawList && !me.getTownsOutlawedIn().isEmpty()) || (trustList && !me.getTownsTrustedIn().isEmpty()), (p, v) -> {
				Screen standingPage = new Screen(LanguageUtil.t("res.standing", "Where I'm outlawed / trusted")).back(self);
				if (outlawList)
					standingPage.line(LanguageUtil.t("res.standing.outlaw", "<red>Outlawed in:</red> <list>", "list", townNames(me.getTownsOutlawedIn())));
				if (trustList)
					standingPage.line(LanguageUtil.t("res.standing.trust", "<green>Trusted in:</green> <list>", "list", townNames(me.getTownsTrustedIn())));
				standingPage.open(p);
			});
		page.button(LanguageUtil.t("res.tax", "$ Taxes I owe"), EconomyUtil.eco() && PermissionUtil.can(player, "resident.tax"), (p, v) -> taxes(p, me, self));
		page.button(LanguageUtil.t("res.paybail", "<green>$ Pay bail"), me.isJailed(), (p, v) -> Action.of("resident jail paybail")
			.confirm(EconomyUtil.eco() && me.getJailBailCost() > 0 ? LanguageUtil.t("res.paybail.confirm", "Pay <price> bail?", "price", EconomyUtil.money(me.getJailBailCost())) : null)
			.check(() -> !me.isJailed()).ok(LanguageUtil.t("res.paybail.ok", "You're free.")).back(self).run(p));
		// Buttons other plugins add always go last.
		page.pluginButtons(new ProfileScreenEvent(player, me, true));
		page.open(player);
	}

	/** A line for each kind of invite waiting for this player's answer, saying where to answer it. */
	private static void waitingInvites(Screen page, Resident me) {
		int toMe = me.getReceivedInvites().size();
		if (toMe > 0)
			page.line(LanguageUtil.t("res.waiting.town", "<aqua>✉ <n> town invite(s) waiting: see All Towns.", "n", toMe));
		Town town = me.getTownOrNull();
		if (town != null && me.isMayor() && !town.getReceivedInvites().isEmpty())
			page.line(LanguageUtil.t("res.waiting.nation", "<aqua>✉ <n> nation invite(s) for your town waiting: see All Nations.", "n", town.getReceivedInvites().size()));
		Nation nation = me.getNationOrNull();
		if (nation != null && me.isKing() && !NationMenu.allyRequests(nation).isEmpty())
			page.line(LanguageUtil.t("res.waiting.ally", "<aqua>✉ <n> alliance request(s) waiting: see My Nation › Allies & enemies.", "n", NationMenu.allyRequests(nation).size()));
	}

	/** What the player pays in taxes: the same breakdown /resident tax prints. */
	private static void taxes(Player player, Resident me, Runnable back) {
		Screen page = new Screen(LanguageUtil.t("res.tax.title", "<gold>Taxes I owe")).back(back);
		for (String line : TownyFormatter.getTaxStatus(me, Translator.locale(player)))
			page.line(TextUtil.text(line));
		page.open(player);
	}

	private static void addPlotToggle(List<ScreenFactory.Toggle> toggles, Player player, Resident me, String word, Component label) {
		if (!PermissionUtil.can(player, "resident.toggle." + word))
			return;
		toggles.add(new ScreenFactory.Toggle(label, () -> switch (word) {
			case "pvp" -> me.getPermissions().pvp;
			case "fire" -> me.getPermissions().fire;
			case "explosion" -> me.getPermissions().explosion;
			default -> me.getPermissions().mobs;
		}, on -> "resident toggle " + word + (on ? " on" : " off")));
	}

	private static void settings(Player player, Resident me, Runnable back) {
		List<ScreenFactory.Toggle> toggles = new ArrayList<>();
		if (PermissionUtil.can(player, "resident.toggle.bordertitles"))
			toggles.add(new ScreenFactory.Toggle(LanguageUtil.t("res.mode.bordertitles", "Show titles when crossing borders"), me::isSeeingBorderTitles,
				on -> "resident toggle bordertitles " + (on ? "on" : "off")));
		if (PermissionUtil.can(player, "plot.perm.hud"))
			toggles.add(new ScreenFactory.Toggle(LanguageUtil.t("res.mode.permhud", "Permission HUD"), () -> {
				ServerHUD permHud = HUDManager.getHUD("permHUD");
				return permHud != null && permHud.isActive(player);
			}, on -> "plot perm hud"));
		for (String[] mode : MODES) {
			String word = mode[0];
			if (PermissionUtil.can(player, "resident.toggle." + word))
				toggles.add(new ScreenFactory.Toggle(LanguageUtil.t("res.mode." + word, mode[1]), () -> me.hasMode(word), on -> "resident toggle " + word));
		}
		ScreenFactory.toggles(LanguageUtil.t("res.settings.title", "Settings"),
			LanguageUtil.t("res.modes.hint", "<gray>Helpers that follow you around, like the moving map or auto-claiming."), toggles, back, null).open(player);
	}

	private static void myPlots(Player player, Resident me, Runnable back) {
		Screen page = new Screen(LanguageUtil.t("res.myplots", "▦ My plots")).back(back);
		if (me.getTownBlocks().isEmpty())
			page.line(LanguageUtil.t("res.myplots.none", "<gray>You don't own any plots."));
		int shown = 0;
		for (TownBlock tb : me.getTownBlocks()) {
			if (++shown > 40) {
				page.line(LanguageUtil.t("res.myplots.more", "<gray>…and <n> more.", "n", me.getTownBlocks().size() - 40));
				break;
			}
			page.line(LanguageUtil.t("res.myplots.line", "<gray>• <white><town></white> <world> (<x>, <z>) <type><sale>",
				"town", TextUtil.nameOr(tb.getTownOrNull(), "?"), "world", tb.getWorld().getName(),
				"x", tb.getX() * 16, "z", tb.getZ() * 16, "type", tb.getTypeName(),
				"sale", tb.isForSale() ? LanguageUtil.t("res.myplots.sale", " <green>for sale") : Component.empty()));
		}
		page.open(player);
	}

	private static String townNames(List<Town> towns) {
		return towns.isEmpty() ? "-" : towns.stream().map(Town::getName).collect(Collectors.joining(", "));
	}

	// ------------------------------------------------------------------ another player

	private static void otherButtons(Screen page, Player player, Resident me, Resident target, Runnable self) {
		String name = target.getName();
		Town myTown = me.getTownOrNull();
		Town theirTown = target.getTownOrNull();
		Nation myNation = me.getNationOrNull();

		boolean canFriend = PermissionUtil.can(player, "resident.friend");
		if (me.hasFriend(target))
			page.button(LanguageUtil.t("res.unfriend", "<red>Remove friend"), canFriend, (p, v) -> Action.of("resident friend remove " + name)
				.check(() -> !me.hasFriend(target)).ok(LanguageUtil.t("list.removed", "Removed <name>.", "name", name)).back(self).run(p));
		else
			page.button(LanguageUtil.t("res.friend", "<green>Add friend"), canFriend, (p, v) -> Action.of("resident friend add " + name)
				.check(() -> me.hasFriend(target)).ok(LanguageUtil.t("list.added", "Added <name>.", "name", name)).back(self).run(p));

		// Everything below only applies to some players (same town, same nation...), so it comes after the standard buttons.

		if (myTown != null && myTown.equals(theirTown)) {
			Town town = myTown;
			if (PermissionUtil.can(player, "town.set.title"))
				Setting.text(page, player, "town.set.title", LanguageUtil.t("res.settitle", "<green>Set title"), target::getTitle, 32, false, "town set title " + name, null, self);
			if (PermissionUtil.can(player, "town.set.surname"))
				Setting.text(page, player, "town.set.surname", LanguageUtil.t("res.setsurname", "<green>Set surname"), target::getSurname, 32, false, "town set surname " + name, null, self);
			if (PermissionUtil.can(player, "town.trust"))
				page.button(town.hasTrustedResident(target) ? LanguageUtil.t("res.untrust", "<red>Stop trusting") : LanguageUtil.t("res.trust", "<green>Trust in town"),
					(p, v) -> {
						boolean trusted = town.hasTrustedResident(target);
						Action.of("town trust " + (trusted ? "remove " : "add ") + name)
							.check(() -> town.hasTrustedResident(target) != trusted).ok(LanguageUtil.t("setting.done", "Done.")).back(self).run(p);
					});
			if (PermissionUtil.can(player, "town.jail") && !target.isJailed() && town.hasJails())
				page.button(LanguageUtil.t("res.jail", "<red>Jail"), (p, v) -> TownMenu.jailForm(p, name, self));
			if (PermissionUtil.can(player, "town.unjail") && target.isJailed())
				page.button(LanguageUtil.t("res.unjail", "<green>Release from jail"), (p, v) -> Action.of("town unjail " + name)
					.check(() -> !target.isJailed()).ok(LanguageUtil.t("town.jail.free.ok", "<name> was released.", "name", name)).back(self).run(p));
			if (PermissionUtil.can(player, "town.set.mayor") && town.isMayor(me))
				page.button(LanguageUtil.t("res.makemayor", "<red>Make mayor"), (p, v) -> ScreenFactory.confirm(LanguageUtil.t("res.makemayor", "<red>Make mayor"),
					LanguageUtil.t("res.makemayor.q", "Hand your town over to <name>? You will no longer be mayor.", "name", name), self,
					() -> Action.of("town set mayor " + name).check(() -> town.isMayor(target))
						.ok(LanguageUtil.t("res.makemayor.ok", "<name> is now the mayor.", "name", name)).back(self).run(p)).open(p));
			if (PermissionUtil.can(player, "town.kick") && !town.isMayor(target))
				page.button(LanguageUtil.t("res.kick", "<red>Kick from town"), (p, v) -> ScreenFactory.confirm(LanguageUtil.t("res.kick", "<red>Kick from town"),
					LanguageUtil.t("res.kick.q", "Remove <name> from <town>?", "name", name, "town", town.getName()), self,
					() -> Action.of("town kick " + name).check(() -> !town.hasResident(target))
						.ok(LanguageUtil.t("res.kick.ok", "<name> was removed from the town.", "name", name)).back(self).run(p)).open(p));
		} else if (myTown != null && PermissionUtil.can(player, "town.outlaw")) {
			Town town = myTown;
			page.button(town.hasOutlaw(target) ? LanguageUtil.t("res.unoutlaw", "<green>Pardon (remove outlaw)") : LanguageUtil.t("res.outlaw", "<red>Declare outlaw"),
				(p, v) -> {
					boolean outlaw = town.hasOutlaw(target);
					Action.of("town outlaw " + (outlaw ? "remove " : "add ") + name)
						.check(() -> town.hasOutlaw(target) != outlaw).ok(LanguageUtil.t("setting.done", "Done.")).back(self).run(p);
				});
		}
		if (myTown != null && PermissionUtil.can(player, "town.invite.add") && !target.hasTown())
			page.button(LanguageUtil.t("res.invite", "<green>Invite to my town"), (p, v) -> Action.of("town invite " + name)
				.check(() -> myTown.getSentInvites().stream().anyMatch(i -> i.getReceiver().getName().equalsIgnoreCase(name)) || myTown.hasResident(target))
				.ok(LanguageUtil.t("town.invite.ok", "Invite sent to <name>.", "name", name)).back(self).run(p));

		if (myNation != null && myNation.hasResident(target)) {
			Nation nation = myNation;
			if (PermissionUtil.can(player, "nation.set.title"))
				Setting.text(page, player, "nation.set.title", LanguageUtil.t("res.nsettitle", "<green>Set nation title"), target::getTitle, 32, false, "nation set title " + name, null, self);
			if (PermissionUtil.can(player, "nation.set.surname"))
				Setting.text(page, player, "nation.set.surname", LanguageUtil.t("res.nsetsurname", "<green>Set nation surname"), target::getSurname, 32, false, "nation set surname " + name, null, self);
			if (PermissionUtil.can(player, "nation.set.king") && nation.isKing(me))
				page.button(LanguageUtil.t("res.makeking", "<red>Make nation leader"), (p, v) -> ScreenFactory.confirm(LanguageUtil.t("res.makeking", "<red>Make nation leader"),
					LanguageUtil.t("res.makeking.q", "Hand your nation over to <name>?", "name", name), self,
					() -> Action.of("nation set king " + name).check(() -> nation.isKing(target))
						.ok(LanguageUtil.t("res.makeking.ok", "<name> now leads the nation.", "name", name)).back(self).run(p)).open(p));
		}
	}
}
