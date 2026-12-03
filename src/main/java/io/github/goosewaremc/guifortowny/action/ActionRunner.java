package io.github.goosewaremc.guifortowny.action;

import com.palmergames.bukkit.towny.TownySettings;
import com.palmergames.bukkit.towny.confirmations.ConfirmationHandler;
import com.palmergames.bukkit.towny.confirmations.event.ConfirmationSendEvent;
import com.palmergames.bukkit.towny.event.NationSpawnEvent;
import com.palmergames.bukkit.towny.event.TownSpawnEvent;
import com.palmergames.bukkit.towny.event.TownyEndOfCommandProcessingEvent;
import com.palmergames.bukkit.towny.event.TownyMessageEvent;
import com.palmergames.bukkit.towny.utils.GUIHelper;
import io.github.goosewaremc.guifortowny.GUIForTowny;
import io.github.goosewaremc.guifortowny.ui.Forms;
import io.github.goosewaremc.guifortowny.ui.L;
import io.github.goosewaremc.guifortowny.ui.Page;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Level;

/**
 * Runs GUI actions as Towny commands and reports the outcome in the GUI.
 *
 * <ol>
 *   <li>The command runs as the player. Towny's replies are shown in the GUI's result screen instead of chat
 *       (Towny's reply event is cancelled), except for actions that close the GUI and chat messages, which go to
 *       chat as if the player had typed the command.</li>
 *   <li>An action Towny asks to confirm asks first, with the GUI's own Confirm/Cancel; nothing is sent to Towny
 *       until Confirm. Then Towny's confirmation is accepted a tick later (no chat prompt, no Towny timer). If Towny
 *       asks about something the GUI didn't expect, its request is dropped unanswered and the GUI asks instead,
 *       sending the command again on Confirm.</li>
 *   <li>A player is registered with Towny as using the GUI (GUIHelper) when they first run an action, and
 *       unregistered when they quit. Towny only sends its reply and finished events for registered players.</li>
 *   <li>Towny's replies to the player are collected (TownyMessageEvent). When Towny says the command has
 *       finished (TownyEndOfCommandProcessingEvent), the action's check reads Towny's data: if it passes, success
 *       is shown; if it doesn't and Towny replied, Towny's own reply is shown as the reason it failed.</li>
 *   <li>Some commands finish their work later (claims, bank transactions, confirmed actions); those send another
 *       finished event when done. As a backstop the check is also repeated every check-interval-ticks until
 *       check-timeout-seconds have passed.</li>
 * </ol>
 */
public final class ActionRunner implements Listener {

	private enum Outcome { SUCCESS, FAILED, SENT, CANCELLED }

	private static final class Pending {
		final Act act;
		@Nullable ScheduledTask task;
		int waitedTicks;
		/** When (in waitedTicks) the check was first seen passing before Towny said it had finished; -1 if not yet. */
		int passedAt = -1;
		/** For a spawn: Towny fired its spawn event, so the spawn is going ahead. */
		volatile boolean spawnApproved;
		/** Which spinner frame the waiting screen shows. */
		int spin;
		/** Towny registered a confirmation for this action, which the GUI accepts a tick later. */
		volatile boolean confirming;
		/** The player clicked the GUI's Confirm for this action, so Towny's confirmation is accepted for them. */
		boolean asked;
		/** Towny asked about this action without the GUI asking first: the GUI's Confirm/Cancel is showing. */
		volatile boolean asking;
		/** Towny's replies to the player while this action's commands ran. */
		final List<Component> replies = new CopyOnWriteArrayList<>();
		/** Set when Towny says a command (or its later work) finished. */
		volatile boolean finished;
		/**
		 * True when Towny's data can't show whether the action worked: there's no check, or the check already
		 * passed before the command ran (e.g. claiming a chunk the town already owns). Then Towny's reply is shown.
		 */
		final boolean unknown;
		/**
		 * True when the check passed before the command ran: there was nothing for Towny to do, so whatever it says
		 * back is it refusing (e.g. unclaiming a chunk the town doesn't own).
		 */
		final boolean alreadyDone;

		Pending(Act act, boolean unknown, boolean alreadyDone) {
			this.act = act;
			this.unknown = unknown;
			this.alreadyDone = alreadyDone;
		}
	}

	private final GUIForTowny plugin;
	private final Map<UUID, Pending> pending = new ConcurrentHashMap<>();
	/** Players whose click on a GUI Confirm is being run right now (see {@link #confirmed}). */
	private final Set<UUID> confirmedNow = ConcurrentHashMap.newKeySet();

	public ActionRunner(GUIForTowny plugin) {
		this.plugin = plugin;
	}

	void run(Player player, Act act) {
		if (act.confirmText != null) {
			// Ask first; nothing is sent to Towny unless the player confirms.
			Forms.confirm(player, act.confirmTitle != null ? act.confirmTitle : L.t("confirm.title", "<gold>Please confirm"),
				act.confirmText, backOrClose(player, act), () -> send(player, act));
			return;
		}
		send(player, act);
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

	private Runnable backOrClose(Player player, Act act) {
		return act.back != null ? act.back : player::closeDialog;
	}

	private void send(Player player, Act act) {
		cancel(player.getUniqueId());
		boolean alreadyDone = !act.spawn && act.check != null && passes(act);
		Pending pd = new Pending(act, !act.spawn && (act.check == null || alreadyDone), alreadyDone);
		pd.asked = confirmedNow.contains(player.getUniqueId());
		pending.put(player.getUniqueId(), pd);
		// Towny only reports replies and the end of command processing for players using a GUI.
		GUIHelper.registerPlayerUsingGUI(player);

		for (String command : act.commands())
			player.performCommand(command.startsWith("towny:") ? command : "towny:" + command);

		if (pd.asking)
			return; // Towny asked unexpectedly: the GUI's Confirm/Cancel is showing; see onConfirmationSent

		if (act.closeGui) {
			player.closeDialog();
			if (!pd.confirming)
				pending.remove(player.getUniqueId(), pd);
			return;
		}

		if (pd.confirming)
			return; // Towny's confirmation is accepted a tick from now; see accept

		afterCommand(player, pd);
	}

	/** Runs once the command has been sent and any Towny confirmation has been accepted. */
	private void afterCommand(Player player, Pending pd) {
		if (pd.act.closeGui) {
			pending.remove(player.getUniqueId(), pd);
			player.closeDialog();
			return;
		}
		// Done only if Towny has said so: work it handed to another thread (a bank transaction, say) may still be
		// running, and its reply still to come.
		if (decide(player, pd, false, pd.finished))
			return;
		showWaiting(player, pd);
		if (pd.task == null) {
			int interval = plugin.checkIntervalTicks();
			pd.task = player.getScheduler().runAtFixedRate(plugin, t -> tick(player, pd, interval), null, interval, interval);
		}
	}

	private void tick(Player player, Pending pd, int interval) {
		if (pending.get(player.getUniqueId()) != pd || !player.isOnline()) {
			stop(pd);
			return;
		}
		if (ConfirmationHandler.hasConfirmation(player))
			return; // the player is still deciding; don't count this time
		if (pd.confirming)
			pd.confirming = false; // answered in chat with /confirm, or timed out
		pd.waitedTicks += interval;
		// Give up at the timeout, or sooner for an action Towny finished without saying anything about.
		boolean giveUp = pd.waitedTicks >= plugin.checkTimeoutTicks()
			|| (pd.unknown && pd.finished && pd.replies.isEmpty() && pd.waitedTicks >= QUIET_TICKS);
		if (!decide(player, pd, giveUp, false) && !pd.confirming && !ConfirmationHandler.hasConfirmation(player)) {
			pd.spin++;
			showWaiting(player, pd);
		}
	}

	/** How long to wait for Towny's reply after it says a no-check action finished, before reporting "Done". */
	private static final int QUIET_TICKS = 40;

	/**
	 * Shows the result if it's known. Success: the check passes (and didn't already pass beforehand). Otherwise,
	 * once Towny has finished and replied, its reply is shown: as a failure, or as-is if the check can't tell.
	 *
	 * <p>Some work (claims, bank transactions...) changes Towny's data a moment before Towny says it's done. So unless
	 * Towny has just said it finished, a passing check waits (spinner showing) for Towny to finish and reply, so that
	 * Towny's own success message can be shown; after {@link #QUIET_TICKS} success is shown anyway.
	 *
	 * @param townyDone true when called because Towny's command (or its later work) has just finished
	 * @return true if a result was shown
	 */
	private boolean decide(Player player, Pending pd, boolean giveUp, boolean townyDone) {
		if (pd.confirming || ConfirmationHandler.hasConfirmation(player))
			return false;
		if (pd.act.spawn ? pd.spawnApproved : !pd.unknown && passes(pd.act)) {
			if (pd.passedAt < 0)
				pd.passedAt = pd.waitedTicks;
			if (pd.act.spawn || townyDone || giveUp || pd.waitedTicks - pd.passedAt >= QUIET_TICKS) {
				finish(player, pd, Outcome.SUCCESS);
				return true;
			}
			return false;
		}
		if ((pd.finished && !pd.replies.isEmpty()) || giveUp) {
			// No check: Towny's reply is shown as it is. Already done: Towny had nothing to do, so it's a refusal.
			finish(player, pd, pd.unknown && !pd.alreadyDone ? Outcome.SENT : Outcome.FAILED);
			return true;
		}
		return false;
	}

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	public void onTownyReply(TownyMessageEvent event) {
		Pending pd = pending.get(event.getRecipient().getUniqueId());
		if (pd == null)
			return;
		if (pd.asking) {
			// Towny's warnings before it asked: shown in the GUI's Confirm/Cancel, not in chat.
			pd.replies.add(event.getMessage());
			event.setCancelled(true);
			return;
		}
		if (pd.confirming) {
			// Between Towny asking and the GUI accepting: keep Towny's replies out of chat.
			if (!pd.act.closeGui)
				event.setCancelled(true);
			return;
		}
		pd.replies.add(event.getMessage());
		// The result screen shows this reply, so don't also send it to chat.
		if (!pd.act.closeGui && !pd.act.replyIsEcho)
			event.setCancelled(true);
	}

	@EventHandler(priority = EventPriority.MONITOR)
	public void onTownyFinished(TownyEndOfCommandProcessingEvent event) {
		Player player = event.getRecipient();
		Pending pd = pending.get(player.getUniqueId());
		if (pd == null)
			return;
		pd.finished = true;
		// May arrive from Towny's async work; decide on the player's own thread, once the command call has returned.
		player.getScheduler().run(plugin, t -> {
			if (pending.get(player.getUniqueId()) != pd || pd.task == null)
				return; // already decided, or still inside run() (which decides itself)
			decide(player, pd, false, true);
		}, null);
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

	private void spawnApproved(Player player) {
		Pending pd = pending.get(player.getUniqueId());
		if (pd == null || !pd.act.spawn)
			return;
		pd.spawnApproved = true;
		// Towny may fire this off the player's thread (while finding a safe spot). If the command call has already
		// returned, decide now; otherwise run() decides itself. A spawn with a cost waits for its Confirm instead.
		player.getScheduler().run(plugin, t -> {
			if (pending.get(player.getUniqueId()) != pd || pd.task == null)
				return;
			decide(player, pd, false, true);
		}, null);
	}

	private boolean passes(Act act) {
		try {
			return act.check != null && act.check.getAsBoolean();
		} catch (Exception e) {
			plugin.getLogger().log(Level.FINE, "Result check threw", e);
			return false;
		}
	}

	/**
	 * Towny asked to confirm an action the GUI started. If the player already confirmed it in the GUI, Towny's chat
	 * prompt is skipped and its confirmation accepted a tick later, once Towny has registered it. If not (a case the
	 * GUI didn't expect Towny to ask about), Towny's request is dropped before it's registered, so nothing waits in
	 * Towny, and the GUI asks with Towny's question; Confirm sends the command again. HIGHEST, as it changes the event.
	 */
	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	public void onConfirmationSent(ConfirmationSendEvent event) {
		if (!(event.getSender() instanceof Player player))
			return;
		Pending pd = pending.get(player.getUniqueId());
		if (pd == null)
			return;
		if (!pd.asked) {
			event.setCancelled(true);
			event.setCancelMessage("");
			pd.asking = true;
			Component question;
			try {
				question = event.getConfirmation().getTitle().component(player.locale());
			} catch (Exception e) {
				question = L.t("confirm.default", "Towny wants you to confirm this action.");
			}
			List<Component> lines = new ArrayList<>();
			for (Component warning : pd.replies)
				lines.add(brighten(warning));
			lines.add(question);
			Act act = pd.act;
			player.getScheduler().run(plugin, t -> {
				if (pending.get(player.getUniqueId()) != pd)
					return;
				Forms.confirm(player, L.t("confirm.title", "<gold>Please confirm"), lines, () -> {
					pending.remove(player.getUniqueId(), pd);
					stop(pd);
					backOrClose(player, act).run();
				}, () -> send(player, act));
			}, null);
			return;
		}
		event.setSendMessage(false);
		pd.confirming = true;
		player.getScheduler().runDelayed(plugin, t -> accept(player, pd), null, 1);
	}

	/** Sends Towny's /confirm for the action, then waits for the result. */
	private void accept(Player player, Pending pd) {
		if (pending.get(player.getUniqueId()) != pd)
			return;
		pd.confirming = false;
		pd.finished = false;
		if (ConfirmationHandler.hasConfirmation(player))
			player.performCommand("towny:" + TownySettings.getConfirmCommand());
		afterCommand(player, pd);
	}

	private static final String[] SPINNER = {"◐", "◓", "◑", "◒"};

	private void showWaiting(Player player, Pending pd) {
		new Page(L.t("wait.title", "<gold>Working…"))
			.line(Component.text(SPINNER[pd.spin % SPINNER.length] + " ").append(L.t("wait.body", "Processing...")))
			.button(L.t("wait.stop", "Stop waiting"), (p, v) -> {
				if (pending.get(p.getUniqueId()) == pd) {
					pending.remove(p.getUniqueId(), pd);
					stop(pd);
				}
				if (pd.act.back != null)
					pd.act.back.run();
			})
			.open(player);
	}

	/**
	 * Shows the result at the bottom of the next screen: Towny's own reply (or "Done" if it said nothing). That screen
	 * is the one the player came from, or for an action whose success moves the player on (joining or leaving a town,
	 * say), the screen it moves them to. A result screen of its own is shown only when there is nowhere to go.
	 */
	private void finish(Player player, Pending pd, Outcome outcome) {
		pending.remove(player.getUniqueId(), pd);
		stop(pd);
		Act act = pd.act;
		if (outcome == Outcome.SUCCESS && act.spawn) {
			// The spawn is going ahead: get out of the way, and let Towny's messages (e.g. the warm-up) be seen in chat.
			player.closeDialog();
			for (Component reply : pd.replies)
				player.sendMessage(reply);
			return;
		}
		List<Component> lines = new ArrayList<>();
		switch (outcome) {
			case CANCELLED -> lines.add(L.t("result.cancelled", "Cancelled. Nothing was changed."));
			case FAILED -> {
				if (act.fail != null)
					lines.add(Component.text("✘ ").append(act.fail));
				pd.replies.forEach(r -> lines.add(brighten(r)));
				if (lines.isEmpty())
					lines.add(L.t("result.fail.noreply", "✘ Towny didn't make the change, and didn't say why."));
			}
			default -> {
				if (act.replyIsEcho || pd.replies.isEmpty())
					lines.add(Component.text("✔ ").append(act.ok != null ? act.ok : L.t("result.ok", "Done.")));
				else
					pd.replies.forEach(r -> lines.add(brighten(r)));
			}
		}
		Runnable next = outcome == Outcome.SUCCESS && act.then != null ? act.then : act.back;
		if (next != null) {
			Page.notice(player, lines);
			next.run();
			return;
		}
		new Page(L.t("result.title", "<gold>Towny")).lines(lines).open(player);
	}

	/** Towny's dark red (its error colour) is hard to read on the GUI's dark background, so it's shown in bright red. */
	private static Component brighten(Component reply) {
		Component c = NamedTextColor.DARK_RED.equals(reply.color()) ? reply.color(NamedTextColor.RED) : reply;
		return c.children().isEmpty() ? c : c.children(c.children().stream().map(ActionRunner::brighten).toList());
	}

	private static void stop(Pending pd) {
		if (pd.task != null) {
			pd.task.cancel();
			pd.task = null;
		}
	}

	private void cancel(UUID uuid) {
		Pending old = pending.remove(uuid);
		if (old != null)
			stop(old);
	}

	public void cancelAll() {
		pending.values().forEach(ActionRunner::stop);
		pending.clear();
		for (Player player : plugin.getServer().getOnlinePlayers())
			GUIHelper.unregisterPlayerUsingGUI(player);
	}

	@EventHandler
	public void onQuit(PlayerQuitEvent event) {
		cancel(event.getPlayer().getUniqueId());
		GUIHelper.unregisterPlayerUsingGUI(event.getPlayer());
	}
}
