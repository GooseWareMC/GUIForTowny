package io.github.goosewaremc.guifortowny;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.plugin.bootstrap.BootstrapContext;
import io.papermc.paper.plugin.bootstrap.PluginBootstrap;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import io.papermc.paper.registry.RegistryKey;
import io.papermc.paper.registry.TypedKey;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import io.papermc.paper.registry.event.RegistryEvents;
import io.papermc.paper.registry.keys.DialogKeys;
import io.papermc.paper.registry.keys.tags.DialogTagKeys;
import io.papermc.paper.tag.TagEntry;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * Registers a static dialog in the vanilla "quick actions" tag. Clients open the quick actions
 * dialog with the Quick Actions key (G by default), so pressing G opens this menu: the main view's
 * section names, each of which opens that section of the (per-player) main view.
 * Registry dialogs are the same for every player, so its buttons run /gft subcommands,
 * which then open the player's own (dynamic) dialogs.
 */
@SuppressWarnings("UnstableApiUsage")
public final class GUIForTownyBootstrap implements PluginBootstrap {

	public static final TypedKey<Dialog> QUICK_MENU = DialogKeys.create(Key.key("guifortowny", "menu"));

	@Override
	public void bootstrap(@NotNull BootstrapContext context) {
		context.getLifecycleManager().registerEventHandler(RegistryEvents.DIALOG.compose().newHandler(event ->
			event.registry().register(QUICK_MENU, builder -> builder
				.base(DialogBase.builder(Component.text("Towny", NamedTextColor.GOLD, TextDecoration.BOLD))
					.externalTitle(Component.text("Towny"))
					.canCloseWithEscape(true)
					.body(List.of(DialogBody.plainMessage(Component.text()
						.append(tab("Towns", "/gft town"), tab("Nations", "/gft nation"), tab("Residents", "/gft me"),
							tab("Plots", "/gft plot"), tab("World", "/gft world"), tab("Admin", "/gft admin"))
						.append(Component.newline())
						.append(Component.newline())
						.append(Component.text("Click a section to open it.", NamedTextColor.GRAY))
						.build(), 420)))
					.build())
				.type(DialogType.notice(ActionButton.builder(Component.text("Close")).width(150).build())))));

		context.getLifecycleManager().registerEventHandler(LifecycleEvents.TAGS.preFlatten(RegistryKey.DIALOG).newHandler(event ->
			event.registrar().addToTag(DialogTagKeys.QUICK_ACTIONS, List.of(TagEntry.valueEntry(QUICK_MENU)))));
	}

	/** One clickable section name, styled like the main view's tabs. */
	private static Component tab(String label, String command) {
		return Component.text("  " + label + "  ", NamedTextColor.AQUA)
			.hoverEvent(HoverEvent.showText(Component.text("Open " + label)))
			.clickEvent(ClickEvent.runCommand(command))
			.append(Component.space());
	}
}
