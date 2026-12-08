package com.goosewaremc.guifortowny;

import com.goosewaremc.guifortowny.utils.LanguageUtil;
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
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.jetbrains.annotations.NotNull;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Registers a static dialog in the vanilla "quick actions" tag. Clients open the quick actions
 * dialog with the Quick Actions key (G by default), so pressing G opens this menu: the main view's
 * section names, each of which opens that section of the (per-player) main view.
 * Registry dialogs are the same for every player, so its buttons run /gft subcommands,
 * which then open the player's own (dynamic) dialogs.
 */
@SuppressWarnings("UnstableApiUsage")
public final class QuickMenuBootstrap implements PluginBootstrap {

	public static final TypedKey<Dialog> QUICK_MENU = DialogKeys.create(Key.key("guifortowny", "menu"));

	@Override
	public void bootstrap(@NotNull BootstrapContext context) {
		Map<String, String> text = serverLanguage(context);
		context.getLifecycleManager().registerEventHandler(RegistryEvents.DIALOG.compose().newHandler(event ->
			event.registry().register(QUICK_MENU, builder -> builder
				.base(DialogBase.builder(Component.text("Towny", NamedTextColor.GOLD, TextDecoration.BOLD))
					.externalTitle(Component.text("Towny"))
					.canCloseWithEscape(true)
					.body(List.of(DialogBody.plainMessage(Component.text()
						.append(tab(text.getOrDefault("hub.towns", "Towns"), "/gft town"), tab(text.getOrDefault("hub.nations", "Nations"), "/gft nation"),
							tab(text.getOrDefault("hub.residents", "Residents"), "/gft me"), tab(text.getOrDefault("hub.plots", "Plots"), "/gft plot"),
							tab(text.getOrDefault("hub.world", "World"), "/gft world"), tab(text.getOrDefault("hub.admin", "Admin"), "/gft admin"))
						.append(Component.newline())
						.append(Component.newline())
						.append(Component.text(text.getOrDefault("quick.hint", "Click a section to open it."), NamedTextColor.GRAY))
						.build(), 420)))
					.build())
				.type(DialogType.notice(ActionButton.builder(Component.translatable("gui.close")).width(150).build())))));

		context.getLifecycleManager().registerEventHandler(LifecycleEvents.TAGS.preFlatten(RegistryKey.DIALOG).newHandler(event ->
			event.registrar().addToTag(DialogTagKeys.QUICK_ACTIONS, List.of(TagEntry.valueEntry(QUICK_MENU)))));
	}

	/**
	 * This menu is sent to every player alike, so it can't follow each player's language like the rest of the GUI.
	 * It uses the server's language from Towny's config, read from the file because Towny isn't loaded yet.
	 * (Its Close button is Minecraft's own text, which each player's client does translate.)
	 */
	private static Map<String, String> serverLanguage(BootstrapContext context) {
		Path data = context.getDataDirectory();
		Map<String, Map<String, String>> languages = LanguageUtil.readAll(context.getPluginSource(), data.resolve("lang"),
			(file, e) -> context.getLogger().warn("Couldn't read language file {}", file, e));
		String language = "en-US.yml";
		Map<String, String> text = new HashMap<>();
		try {
			Path townyConfig = data.resolveSibling("Towny").resolve("settings").resolve("config.yml");
			if (Files.exists(townyConfig))
				language = LanguageUtil.read(townyConfig).getOrDefault("language.language", language);
			text.putAll(languages.getOrDefault(LanguageUtil.locale(language), Map.of()));
			Path overrides = data.resolve("lang.yml");
			if (Files.exists(overrides))
				text.putAll(LanguageUtil.read(overrides));
		} catch (Exception e) {
			context.getLogger().warn("Couldn't work out the server's language for the quick menu", e);
		}
		return text;
	}

	/** One clickable section name, styled like the main view's tabs. */
	private static Component tab(String label, String command) {
		return Component.text("  " + label + "  ", NamedTextColor.AQUA)
			.clickEvent(ClickEvent.runCommand(command))
			.append(Component.space());
	}
}
