package io.github.goosewaremc.guifortowny.ui;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.ComponentLike;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Logger;

/**
 * Text lookup. Every piece of GUI text has a key and an English default written in MiniMessage.
 * Server owners can override any key in plugins/GUIForTowny/lang.yml.
 * Values passed in are inserted as plain text, so player-chosen names can't inject formatting.
 */
public final class L {

	private static final MiniMessage MM = MiniMessage.miniMessage();
	private static final Map<String, String> OVERRIDES = new ConcurrentHashMap<>();

	private L() {}

	public static void load(File file, Logger logger) {
		OVERRIDES.clear();
		if (!file.exists())
			return;
		YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
		for (String key : yaml.getKeys(true))
			if (yaml.isString(key))
				OVERRIDES.put(key, yaml.getString(key));
		logger.info("Loaded " + OVERRIDES.size() + " text overrides from lang.yml");
	}

	/**
	 * @param key      lookup key
	 * @param def      English default (MiniMessage)
	 * @param pairs    placeholder name/value pairs; Components are inserted as-is, anything else as plain text
	 */
	public static Component t(String key, String def, Object... pairs) {
		String template = OVERRIDES.getOrDefault(key, def);
		if (pairs.length == 0)
			return MM.deserialize(template);
		TagResolver.Builder resolvers = TagResolver.builder();
		for (int i = 0; i + 1 < pairs.length; i += 2) {
			String name = String.valueOf(pairs[i]);
			Object value = pairs[i + 1];
			if (value instanceof ComponentLike component)
				resolvers.resolver(Placeholder.component(name, component));
			else
				resolvers.resolver(Placeholder.unparsed(name, String.valueOf(value)));
		}
		return MM.deserialize(template, resolvers.build());
	}
}
