package com.goosewaremc.guifortowny.utils;

import com.palmergames.bukkit.towny.TownySettings;
import com.palmergames.bukkit.towny.object.Translation;
import com.goosewaremc.guifortowny.GUIForTowny;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.ComponentLike;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.command.CommandSender;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Supplier;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Stream;

/**
 * Text lookup. Every piece of GUI text has a key and an English default written in MiniMessage, and is shown in the
 * language of the player's client, from the files in resources/lang (one for each language Towny has).
 * Server owners can change any text for one language in plugins/GUIForTowny/lang/de-DE.yml (and so on), or for
 * every language in plugins/GUIForTowny/lang.yml.
 * Values passed in are inserted as plain text, so player-chosen names can't inject formatting.
 *
 * The bootstrapper reads language files with this class before Towny is loaded, so {@link #readAll}, {@link #read} and
 * {@link #locale(String)}, and this class's static fields, must not use Towny.
 */
public final class LanguageUtil {

	private static final MiniMessage MM = MiniMessage.miniMessage();
	private static final String ENGLISH = "en_US";

	/** lang.yml: used for every player, whatever their language. */
	private static volatile Map<String, String> overrides = Map.of();
	/** The text of each language, by locale (de_DE). */
	private static volatile Map<String, Map<String, String>> languages = Map.of();
	/** The locale of the player whose screen is being built on this thread. */
	private static final ThreadLocal<String> LOCALE = new ThreadLocal<>();

	private LanguageUtil() {}

	public static void load(Path jar, Path dataFolder, Logger logger) {
		languages = readAll(jar, dataFolder.resolve("lang"),
			(file, e) -> logger.log(Level.WARNING, "Couldn't read language file " + file, e));
		Map<String, String> everyone = Map.of();
		Path file = dataFolder.resolve("lang.yml");
		if (Files.exists(file)) {
			try {
				everyone = read(file);
				logger.info("Loaded " + everyone.size() + " text overrides from lang.yml");
			} catch (Exception e) {
				logger.log(Level.WARNING, "Couldn't read lang.yml", e);
			}
		}
		overrides = everyone;
		logger.info("Loaded " + languages.size() + " languages");
	}

	/** Runs a task with {@link #t} giving text in this player's (or the console's) language. */
	public static void as(CommandSender viewer, Runnable task) {
		as(viewer, () -> {
			task.run();
			return null;
		});
	}

	public static <T> T as(CommandSender viewer, Supplier<T> task) {
		String before = LOCALE.get();
		LOCALE.set(locale(viewer));
		try {
			return task.get();
		} finally {
			if (before == null)
				LOCALE.remove();
			else
				LOCALE.set(before);
		}
	}

	/** Chosen like Towny does: the language of the player's client, or the server's if that isn't available or enabled. */
	private static String locale(CommandSender viewer) {
		String locale = Translation.getLocale(viewer).toString();
		return languages.containsKey(locale) && TownySettings.isLanguageEnabled(locale) ? locale : Translation.getDefaultLocale().toString();
	}

	/** The text for a key, trying the player's language, then the server's, then English. */
	private static String template(String key, String def) {
		String text = overrides.get(key);
		if (text == null && LOCALE.get() != null)
			text = languages.getOrDefault(LOCALE.get(), Map.of()).get(key);
		if (text == null)
			text = languages.getOrDefault(Translation.getDefaultLocale().toString(), Map.of()).get(key);
		if (text == null)
			text = languages.getOrDefault(ENGLISH, Map.of()).get(key);
		return text == null ? def : text;
	}

	/** Text in the language of this player (or the console), for code that isn't run by {@link GUIForTowny#sync}. */
	public static Component t(CommandSender viewer, String key, String def, Object... pairs) {
		return as(viewer, () -> t(key, def, pairs));
	}

	/**
	 * Text in the language of the player whose screen is being built.
	 *
	 * @param key      lookup key
	 * @param def      English default (MiniMessage)
	 * @param pairs    placeholder name/value pairs; Components are inserted as-is, anything else as plain text
	 */
	public static Component t(String key, String def, Object... pairs) {
		String template = template(key, def);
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

	// Reading language files

	/**
	 * Every language's text, keyed by locale the way {@link java.util.Locale#toString()} writes it (de_DE): the files
	 * in the plugin's jar, with the server owner's own files in {@code folder} (if it exists) on top.
	 *
	 * @param problem given the name of each file that can't be read, and why; the other files are still used
	 */
	public static Map<String, Map<String, String>> readAll(Path jarPath, Path folder, BiConsumer<String, Exception> problem) {
		Map<String, Map<String, String>> languages = new HashMap<>();
		try (JarFile jar = new JarFile(jarPath.toFile())) {
			for (JarEntry entry : jar.stream().filter(e -> e.getName().startsWith("lang/") && e.getName().endsWith(".yml")).toList()) {
				try (InputStream in = jar.getInputStream(entry)) {
					add(languages, entry.getName().substring("lang/".length()), read(in));
				} catch (Exception e) {
					problem.accept(entry.getName(), e);
				}
			}
		} catch (IOException e) {
			problem.accept(jarPath.toString(), e);
		}
		if (!Files.isDirectory(folder))
			return languages;
		List<Path> files = List.of();
		try (Stream<Path> listed = Files.list(folder)) {
			files = listed.filter(f -> f.getFileName().toString().endsWith(".yml")).toList();
		} catch (IOException e) {
			problem.accept(folder.toString(), e);
		}
		for (Path file : files) {
			try {
				add(languages, file.getFileName().toString(), read(file));
			} catch (Exception e) {
				problem.accept(file.toString(), e);
			}
		}
		return languages;
	}

	private static void add(Map<String, Map<String, String>> languages, String fileName, Map<String, String> texts) {
		languages.computeIfAbsent(locale(fileName), l -> new HashMap<>()).putAll(texts);
	}

	/** The locale a language file is for: "de-DE.yml" gives "de_DE". */
	public static String locale(String fileName) {
		return fileName.replaceFirst("\\.yml$", "").replace('-', '_');
	}

	public static Map<String, String> read(Path file) throws IOException {
		try (InputStream in = Files.newInputStream(file)) {
			return read(in);
		}
	}

	/**
	 * Keys contain dots, and one key can be the start of another (town.jail and town.jail.title), which Bukkit's
	 * YamlConfiguration can't hold. Both "town.jail: x" and nested sections are accepted.
	 */
	private static Map<String, String> read(InputStream in) throws IOException {
		try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
			Map<String, String> texts = new HashMap<>();
			if (new Yaml(new SafeConstructor(new LoaderOptions())).load(reader) instanceof Map<?, ?> root)
				flatten("", root, texts);
			return texts;
		}
	}

	private static void flatten(String prefix, Map<?, ?> section, Map<String, String> into) {
		section.forEach((key, value) -> {
			if (value instanceof Map<?, ?> inner)
				flatten(prefix + key + ".", inner, into);
			else if (value != null)
				into.put(prefix + key, value.toString());
		});
	}
}
