package com.goosewaremc.guifortowny.gui.menu;

import com.palmergames.bukkit.towny.invites.Invite;
import com.palmergames.bukkit.towny.object.Nation;
import com.palmergames.bukkit.towny.object.Resident;
import com.palmergames.bukkit.towny.object.Town;
import com.goosewaremc.guifortowny.gui.actions.Action;
import com.goosewaremc.guifortowny.utils.LanguageUtil;
import com.goosewaremc.guifortowny.gui.components.Screen;
import com.goosewaremc.guifortowny.utils.ResidentUtil;
import com.goosewaremc.guifortowny.utils.NationUtil;
import com.goosewaremc.guifortowny.utils.PermissionUtil;
import com.goosewaremc.guifortowny.utils.TextUtil;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;

import java.util.Collection;
import java.util.List;

/** Screens for each kind of pending invite: to you, to your town, alliance requests, and ones you've sent. */
public final class InviteMenu {

	private InviteMenu() {}

	// ------------------------------------------------------------------ one kind at a time

	/** Towns that have invited the player to join them. */
	public static void townJoin(Player player, Runnable back) {
		Resident res = ResidentUtil.resident(player);
		if (res == null)
			return;
		Runnable self = () -> townJoin(player, back);
		Screen page = new Screen(LanguageUtil.t("invites.townjoin.title", "<gold>Town-Join Invites")).back(back);
		if (!townJoinRows(page, res, self))
			page.line(LanguageUtil.t("invites.townjoin.none", "<gray>No town has invited you to join."));
		page.open(player);
	}

	/** Nations that have invited the player's town to join them. Only the mayor (with permission) can answer. */
	public static void nationJoin(Player player, Runnable back) {
		Resident res = ResidentUtil.resident(player);
		if (res == null)
			return;
		Runnable self = () -> nationJoin(player, back);
		Town town = res.getTownOrNull();
		Screen page = new Screen(LanguageUtil.t("invites.nationjoin.title", "<gold>Nation-Join Invites")).back(back);
		if (town == null)
			page.line(LanguageUtil.t("nonation.notown", "You need to be in a town before you can be in a nation."));
		else if (!nationJoinRows(page, player, town, res.isMayor(), self))
			page.line(LanguageUtil.t("invites.nationjoin.none", "<gray>No nation has invited your town to join."));
		else if (!res.isMayor())
			page.line(LanguageUtil.t("invites.nationjoin.mayor", "<gray>Only the mayor can answer these."));
		page.open(player);
	}

	public static void sentByTown(Player player, Town town, Runnable back) {
		sent(player, LanguageUtil.t("invites.sentbytown.title", "<gold>Invites sent by <name>", "name", town.getName()),
			town.getSentInvites(), "town invite -", back);
	}

	public static void sentByNation(Player player, Nation nation, Runnable back) {
		sent(player, LanguageUtil.t("invites.sentbynation.title", "<gold>Invites sent by <name>", "name", nation.getName()),
			nation.getSentInvites(), "nation invite -", back);
	}

	/** Alliance requests other nations have sent to this nation, with Ally / Decline. */
	public static void allyReceived(Player player, Nation nation, Runnable back) {
		Runnable self = () -> allyReceived(player, nation, back);
		Screen page = new Screen(LanguageUtil.t("invites.allyreceived.title", "<gold>Alliance Requests Received")).back(back);
		if (!allyRows(page, player, nation, self))
			page.line(LanguageUtil.t("invites.allyreceived.none", "<gray>No nation has asked to be your ally."));
		page.open(player);
	}

	/** Alliance requests this nation has sent, each with a button to withdraw it. */
	public static void allySent(Player player, Nation nation, Runnable back) {
		sent(player, LanguageUtil.t("invites.allysent.title", "<gold>Alliance Requests Sent"), nation.getSentAllyInvites(), "nation ally add -", back);
	}

	/** Lists invites that were sent, each with a button to take it back. */
	private static void sent(Player player, Component title, Collection<Invite> invites, String revokePrefix, Runnable back) {
		Screen page = new Screen(title).back(back);
		if (invites.isEmpty()) {
			page.line(LanguageUtil.t("invites.sent.none", "<gray>No invites are waiting for an answer."));
			page.open(player);
			return;
		}
		page.line(LanguageUtil.t("invites.sent.hint", "<gray>Click a name to withdraw that invite."));
		for (Invite invite : List.copyOf(invites)) {
			String to = invite.getReceiver().getName();
			page.button(LanguageUtil.t("invites.revoke", "✘ <name>", "name", to), (p, v) -> Action.of(revokePrefix + to)
				.check(() -> invites.stream().noneMatch(i -> i.getReceiver().getName().equalsIgnoreCase(to)))
				.ok(LanguageUtil.t("invites.revoked", "Invite to <name> withdrawn.", "name", to)).back(back).run(p));
		}
		page.open(player);
	}

	// ------------------------------------------------------------------ rows shared by the screens above

	/** Towns inviting the player, with Join / Decline. */
	private static boolean townJoinRows(Screen page, Resident res, Runnable self) {
		boolean any = false;
		for (Invite invite : List.copyOf(res.getReceivedInvites())) {
			any = true;
			String from = invite.getSender().getName();
			page.line(LanguageUtil.t("invites.toyou", "<aqua><town></aqua> invited you to join.", "town", from));
			page.button(LanguageUtil.t("invites.accept", "<green>✔ Join <name>", "name", from), (p, v) -> Action.of("invite accept " + from)
				.check(() -> TextUtil.sameName(res.getTownOrNull(), from))
				.ok(LanguageUtil.t("notown.join.ok", "You joined <name>.", "name", from))
				.back(self).then(() -> {
					if (res.hasTown()) Hub.open(p, "towns", "mytown");
					else self.run();
				}).run(p));
			page.button(LanguageUtil.t("invites.deny", "<red>✘ Decline <name>", "name", from), (p, v) -> Action.of("invite deny " + from)
				.check(() -> res.getReceivedInvites().stream().noneMatch(i -> i.getSender().getName().equalsIgnoreCase(from)))
				.ok(LanguageUtil.t("invites.denied", "Invite declined.")).back(self).run(p));
		}
		return any;
	}

	/** Nations inviting the town; Join / Decline buttons only if the player may answer. */
	private static boolean nationJoinRows(Screen page, Player player, Town town, boolean canAnswer, Runnable self) {
		boolean any = false;
		for (Invite invite : List.copyOf(town.getReceivedInvites())) {
			any = true;
			String from = invite.getSender().getName();
			page.line(LanguageUtil.t("invites.totown", "<aqua><nation></aqua> invited your town to join their nation.", "nation", from));
			page.button(LanguageUtil.t("invites.accept", "<green>✔ Join <name>", "name", from), canAnswer && PermissionUtil.can(player, "town.invite.accept"), (p, v) -> Action.of("town invite accept " + from)
					.check(() -> TextUtil.sameName(town.getNationOrNull(), from))
					.ok(LanguageUtil.t("nonation.join.ok", "Your town joined <name>.", "name", from))
					.back(self).then(() -> {
						if (town.hasNation()) Hub.open(p, "nations", "mynation");
						else self.run();
					}).run(p));
			page.button(LanguageUtil.t("invites.deny", "<red>✘ Decline <name>", "name", from), canAnswer && PermissionUtil.can(player, "town.invite.deny"), (p, v) -> Action.of("town invite deny " + from)
					.check(() -> town.getReceivedInvites().stream().noneMatch(i -> i.getSender().getName().equalsIgnoreCase(from)))
					.ok(LanguageUtil.t("invites.denied", "Invite declined.")).back(self).run(p));
		}
		return any;
	}

	/** Alliance requests to the nation, with Ally / Decline. */
	private static boolean allyRows(Screen page, Player player, Nation nation, Runnable self) {
		boolean any = false;
		for (Invite invite : NationMenu.allyRequests(nation)) {
			any = true;
			String from = invite.getSender().getName();
			page.line(LanguageUtil.t("invites.ally", "<aqua><nation></aqua> wants to be your ally.", "nation", from));
			page.button(LanguageUtil.t("invites.ally.accept", "<green>✔ Ally with <name>", "name", from), PermissionUtil.can(player, "nation.ally.accept"), (p, v) -> Action.of("nation ally accept " + from)
					.check(() -> {
						Nation other = NationUtil.nation(from);
						return other != null && nation.hasAlly(other);
					})
					.ok(LanguageUtil.t("invites.ally.ok", "You are now allied with <name>.", "name", from)).back(self).run(p));
			page.button(LanguageUtil.t("invites.deny", "<red>✘ Decline <name>", "name", from), PermissionUtil.can(player, "nation.ally.deny"), (p, v) -> Action.of("nation ally deny " + from)
					.check(() -> NationMenu.allyRequests(nation).stream().noneMatch(i -> i.getSender().getName().equalsIgnoreCase(from)))
					.ok(LanguageUtil.t("invites.denied", "Invite declined.")).back(self).run(p));
		}
		return any;
	}
}
