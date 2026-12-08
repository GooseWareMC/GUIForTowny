package io.github.goosewaremc.guifortowny.ui;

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
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.stream.Stream;

/** Reads language files. Doesn't touch Towny, so it can also be used before plugins are enabled. */
public final class LangFiles {

	private LangFiles() {}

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
