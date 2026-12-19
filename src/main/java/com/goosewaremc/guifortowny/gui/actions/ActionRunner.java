package com.goosewaremc.guifortowny.gui.actions;

import com.palmergames.bukkit.towny.TownySettings;
import com.palmergames.bukkit.towny.confirmations.ConfirmationHandler;
import com.palmergames.bukkit.towny.confirmations.event.ConfirmationSendEvent;
import com.palmergames.bukkit.towny.event.NationSpawnEvent;
import com.palmergames.bukkit.towny.event.TownSpawnEvent;
import com.palmergames.bukkit.towny.utils.GUIUtils;
import com.goosewaremc.guifortowny.GUIForTowny;
import com.goosewaremc.guifortowny.gui.components.ScreenFactory;
import com.goosewaremc.guifortowny.utils.LanguageUtil;
import com.goosewaremc.guifortowny.gui.screentracker.ScreenTracker;
import com.goosewaremc.guifortowny.gui.components.Screen;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;

/**
 * Runs GUI actions as Towny commands and shows Towny's replies in the GUI.
 *
 * <ol>
 *   <li>The command runs as the player, and the GUI doesn't wait for anything: every reply Towny sends for it
 *       (TownyMessageEvent) is added to the screen as it arrives, success or failure, instead of going to chat.
 *       Actions that close the GUI, and replies that echo the player's own chat, go to chat as normal.</li>
 *   <li>Replies are shown only on the screen the action was started from (its back screen, opened before the
 *       command is sent). Each opening of a screen has its own number (see {@link ScreenTracker#screen}); once the player has
 *       moved to another screen or closed the GUI, replies to the action are dropped, never shown.</li>
 *   <li>An action with a "then" screen (joining a town, say) moves to it once its check passes, and later replies
 *       are shown there.</li>
 *   <li>An action Towny asks to confirm asks first, with the GUI's own Confirm/Cancel; nothing is sent to Towny
 *       until Confirm. Then Towny's confirmation is accepted a tick later (no chat prompt, no Towny timer). Only
 *       confirmations for the player's own command are taken: another player's request goes to chat as normal. If Towny
 *       asks about something the GUI didn't expect, its request is dropped unanswered and the GUI asks instead,
 *       sending that command again on Confirm, and then the rest of the action's commands.</li>
 *   <li>A player is registered with Towny as using the GUI (GUIUtils) when they first run an action, and
 *       unregistered when they quit. Towny only sends its reply events for registered players. The GUI takes
 *       Towny's replies for the player's last action until they type a command themselves.</li>
 * </ol>
 */
public final class ActionRunner implements Listener {

	private static final class Pending {
		final Action action;
		/** The screen Towny's replies are shown on (see {@link ScreenTracker#screen}); 0 if there is none. */
		long screen;
		/** Towny's replies to the player for this action, oldest first. */
		final List<Component> replies = new CopyOnWriteArrayList<>();
		/** How many of the replies have been put on the screen. Only used on the player's thread. */
		int shown;
		/** A redraw of the screen is already queued on the player's thread. */
		final AtomicBoolean redrawQueued = new AtomicBoolean();
		/** Towny registered a confirmation for this action, which the GUI accepts a tick later. */
		volatile boolean confirming;
		/** The player clicked the GUI's Confirm for this action, so Towny's confirmation is accepted for them. */
		boolean asked;
		/** That Confirm was for the first command only: if Towny asks about a later one, the player is asked again. */
		boolean confirmedFirstOnly;
		/** Towny asked about this action without the GUI asking first: the GUI's Confirm/Cancel is showing. */
		volatile boolean asking;
		/** Towny approved the action's spawn: the GUI has closed, and everything from now on goes to chat. */
		volatile boolean spawnApproved;
		/** The first of the action's commands to send; later than 0 when carrying on after Towny asked unexpectedly. */
		final int first;
		/** The next of the action's commands to send. */
		volatile int next;

		Pending(Action action, int first) {
			this.action = action;
			this.first = first;
			this.next = first;
		}
	}

	private final GUIForTowny plugin;
	private final Map<UUID, Pending> pending = new ConcurrentHashMap<>();
	/** Players whose click on a GUI Confirm is being run right now (see {@link #confirmed}). */
	private final Set<UUID> confirmedNow = ConcurrentHashMap.newKeySet();

	public ActionRunner(GUIForTowny plugin) {
		this.plugin = plugin;
	}

	void run(Player player, Action action) {
		if (action.confirmText != null) {
			// Ask first; nothing is sent to Towny unless the player confirms.
			ScreenFactory.confirm(action.confirmTitle != null ? action.confirmTitle : LanguageUtil.t("confirm.title", "<gold>Please confirm"),
				action.confirmText, backOrClose(player, action), () -> send(player, action, 0, false)).open(player);
			return;
		}
		send(player, action, 0, false);
	}

	/** Runs what the player confirmed in the GUI; an action it sends has Towny's confirmation accepted for them. */
	public void confirmed(Player player, Runnable yes) {
		confirmedNow.add(player.getUniqueId());
		try {
			yes.run();
		} finally {
			confirmedNow.remove(player.getUniqueId());
		}
	}

	private static Runnable backOrClose(Player player, Action action) {
		return action.back != null ? action.back : () -> ScreenTracker.close(player);
	}

	/**
	 * Sends the action's commands to Towny, starting from the given one.
	 *
	 * @param confirmedFirstOnly the player's Confirm was for the first of these commands, not for the whole action
	 */
	private void send(Player player, Action action, int first, boolean confirmedFirstOnly) {
		UUID uuid = player.getUniqueId();
		Pending pd = new Pending(action, first);
		pd.confirmedFirstOnly = confirmedFirstOnly;
		pd.asked = confirmedNow.contains(uuid);
		// Towny only reports replies for players using a GUI.
		GUIUtils.registerPlayerUsingGUI(player);

		// Replies are shown on the back screen: open it now. It may take a few ticks to load; replies that come
		// before it shows are added once it does.
		if (!action.closeGui && action.back != null)
			openScreen(player, pd, List.of(), action.back);
		else
			pd.screen = ScreenTracker.screen(player);
		pending.put(uuid, pd);

		sendCommands(player, pd);
		if (pd.asking)
			return; // Towny asked unexpectedly: the GUI's Confirm/Cancel is about to show; see onConfirmationSent

		if (action.closeGui) {
			ScreenTracker.close(player);
			if (!pd.confirming)
				pending.remove(uuid, pd);
		}
	}

	/** Sends the action's remaining commands, stopping at one Towny asks to confirm: the rest wait for the answer. */
	private void sendCommands(Player player, Pending pd) {
		List<String> commands = pd.action.commands();
		while (pd.next < commands.size() && !pd.asking && !pd.confirming) {
			if (pd.confirmedFirstOnly && pd.next > pd.first)
				pd.asked = false;
			String command = commands.get(pd.next++);
			player.performCommand(command.startsWith("towny:") ? command : "towny:" + command);
		}
	}

	/**
	 * Takes a message Towny is about to send a player, if it's a reply to their GUI action.
	 *
	 * @return true if the GUI has taken the message, so it must not go to chat
	 */
	public boolean takeReply(Player player, Component message) {
		Pending pd = pending.get(player.getUniqueId());
		if (pd == null || pd.action.closeGui || pd.spawnApproved)
			return false; // not from a GUI action, or an action whose replies go to chat
		if (pd.action.replyIsEcho) {
			// The reply is the player's own chat message: it goes to chat; the GUI shows the ok message once.
			if (pd.replies.isEmpty()) {
				pd.replies.add(Component.text("✔ ").append(pd.action.ok != null ? pd.action.ok : LanguageUtil.t(player, "result.ok", "Done.")));
				queueRedraw(player, pd);
			}
			return false;
		}
		// Shown in the GUI if the player is still on the action's screen, otherwise dropped: never sent to chat.
		pd.replies.add(message);
		if (!pd.asking)
			queueRedraw(player, pd);
		return true;
	}

	/** Opens a screen as the one the action's replies are shown on. Replies it doesn't show yet are added once it's open. */
	private void openScreen(Player player, Pending pd, List<Component> lines, Runnable screen) {
		pd.screen = ScreenTracker.reserveScreen(player);
		ScreenTracker.openAs(pd.screen, lines, screen, () -> {
			if (pd.replies.size() > pd.shown)
				queueRedraw(player, pd);
		});
	}

	/** Redraws the action's screen with its replies, on the player's thread; replies in the same tick are drawn once. */
	private void queueRedraw(Player player, Pending pd) {
		if (!pd.redrawQueued.compareAndSet(false, true))
			return;
		GUIForTowny.sync(player, () -> {
			pd.redrawQueued.set(false);
			redraw(player, pd);
		});
	}

	/**
	 * Shows the action's replies at the bottom of its screen. Done only while the player is still on that screen:
	 * screens open and redraw on the player's thread, one at a time, so the check can't be overtaken.
	 */
	private void redraw(Player player, Pending pd) {
		if (pending.get(player.getUniqueId()) != pd || pd.confirming || pd.asking || pd.spawnApproved)
			return; // a newer action, or Towny's confirmation is being answered
		if (pd.screen == 0 || ScreenTracker.screen(player) != pd.screen || ScreenTracker.hasMovedOn(player, pd.screen))
			return; // still loading (openScreen redraws it once it's open), or the player has moved on or closed the GUI
		List<Component> lines = pd.replies.stream().map(ActionRunner::brighten).toList();
		pd.shown = lines.size();
		Runnable target = pd.action.then != null && passes(pd.action) ? pd.action.then : pd.action.back;
		if (target != null) {
			openScreen(player, pd, lines, target);
		} else {
			new Screen(LanguageUtil.t("result.title", "<gold>Towny")).lines(lines).open(player);
			pd.screen = ScreenTracker.screen(player);
		}
	}

	/** Towny fires its spawn events only once every check has passed; MONITOR, so no other plugin can still cancel it. */
	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onTownSpawn(TownSpawnEvent event) {
		spawnApproved(event.getPlayer());
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onNationSpawn(NationSpawnEvent event) {
		spawnApproved(event.getPlayer());
	}

	/**
	 * The spawn is going ahead: the GUI gets out of the way, so the player can stand still for any warm-up. Replies
	 * so far, and from now on, go to chat. The action is kept, as Towny may still ask about the cost, which the player
	 * has already confirmed in the GUI. Towny may fire this off the player's thread (while finding a safe spot).
	 */
	private void spawnApproved(Player player) {
		Pending pd = pending.get(player.getUniqueId());
		if (pd == null || !pd.action.spawn || pd.spawnApproved)
			return;
		pd.spawnApproved = true;
		for (Component reply : pd.replies)
			player.sendMessage(reply);
		GUIForTowny.sync(player, () -> {
			if (!ScreenTracker.hasMovedOn(player, pd.screen)) // not a newer screen; the action's own may still be loading
				ScreenTracker.close(player);
		});
	}

	private boolean passes(Action action) {
		try {
			return action.check != null && action.check.getAsBoolean();
		} catch (Exception e) {
			plugin.getLogger().log(Level.FINE, "Result check threw", e);
			return false;
		}
	}

	/**
	 * Towny asked to confirm an action the GUI started. If the player already confirmed it in the GUI, Towny's chat
	 * prompt is skipped and its confirmation accepted a tick later, once Towny has registered it. If not (a case the
	 * GUI didn't expect Towny to ask about), Towny's request is dropped before it's registered, so nothing waits in
	 * Towny, and the GUI asks with Towny's question; Confirm sends that command again, then the rest. HIGHEST, as it changes the event.
	 */
	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	public void onConfirmationSent(ConfirmationSendEvent event) {
		if (!(event.getSender() instanceof Player player))
			return;
		Pending pd = pending.get(player.getUniqueId());
		if (pd == null)
			return;
		if (pd.spawnApproved) {
			if (!pd.asked)
				return; // the GUI has closed, so Towny asks in chat
		} else if (GUIUtils.getGUIUserWithCommandBeingExecutedByThisThread(player) == null) {
			return; // not from the player's own command: it's another player's request, which they answer in chat
		}
		if (!pd.asked) {
			event.setCancelled(true);
			event.setCancelMessage("");
			pd.asking = true;
			Component question;
			try {
				question = event.getConfirmation().getTitle().component(player.locale());
			} catch (Exception e) {
				question = LanguageUtil.t(player, "confirm.default", "Towny wants you to confirm this action.");
			}
			Component finalQuestion = question;
			Action action = pd.action;
			int askedAbout = Math.max(pd.first, pd.next - 1);
			GUIForTowny.sync(player, () -> {
				if (pending.get(player.getUniqueId()) != pd)
					return;
				// Towny's warnings before it asked are shown with its question.
				List<Component> lines = new ArrayList<>();
				for (Component warning : pd.replies)
					lines.add(brighten(warning));
				lines.add(finalQuestion);
				ScreenFactory.confirm(LanguageUtil.t("confirm.title", "<gold>Please confirm"), lines, () -> {
					pending.remove(player.getUniqueId(), pd);
					backOrClose(player, action).run();
				}, () -> send(player, action, askedAbout, true)).open(player);
			});
			return;
		}
		event.setSendMessage(false);
		pd.confirming = true;
		player.getScheduler().runDelayed(plugin, t -> accept(player, pd), null, 1);
	}

	/** Sends Towny's /confirm for the action; its replies are then shown like any other. */
	private void accept(Player player, Pending pd) {
		if (pending.get(player.getUniqueId()) != pd)
			return;
		pd.confirming = false;
		if (ConfirmationHandler.hasConfirmation(player))
			player.performCommand("towny:" + TownySettings.getConfirmCommand());
		sendCommands(player, pd);
		if (pd.asking || pd.confirming)
			return; // Towny asked about the next command too
		if (pd.action.closeGui || pd.spawnApproved)
			pending.remove(player.getUniqueId(), pd);
		else if (!pd.replies.isEmpty())
			queueRedraw(player, pd); // replies that came while the confirmation was waiting
	}

	/** Towny's dark red (its error colour) is hard to read on the GUI's dark background, so it's shown in bright red. */
	private static Component brighten(Component reply) {
		Component c = NamedTextColor.DARK_RED.equals(reply.color()) ? reply.color(NamedTextColor.RED) : reply;
		return c.children().isEmpty() ? c : c.children(c.children().stream().map(ActionRunner::brighten).toList());
	}

	public void cancelAll() {
		pending.clear();
		for (Player player : plugin.getServer().getOnlinePlayers())
			GUIUtils.unregisterPlayerUsingGUI(player);
	}

	/**
	 * The player typed a command (or clicked one in chat): Towny's replies to it go to chat as normal. Commands the
	 * GUI sends with performCommand don't fire this event.
	 */
	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onTypedCommand(PlayerCommandPreprocessEvent event) {
		pending.remove(event.getPlayer().getUniqueId());
	}

	@EventHandler
	public void onDeath(PlayerDeathEvent event) {
		ScreenTracker.closed(event.getEntity());
	}

	@EventHandler
	public void onQuit(PlayerQuitEvent event) {
		pending.remove(event.getPlayer().getUniqueId());
		ScreenTracker.forget(event.getPlayer());
		GUIUtils.unregisterPlayerUsingGUI(event.getPlayer());
	}
}
