package com.goosewaremc.guifortowny.utils;

import org.jetbrains.annotations.Nullable;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Cleans text that players type into GUI forms before it becomes part of a Towny command.
 * Commands always run as the player themselves, so this is about avoiding broken commands
 * (stray newlines, colour codes, extra arguments) rather than privilege.
 */
public final class TextInputUtil {

	private static final Pattern CONTROL = Pattern.compile("[\\p{Cntrl}§]");
	private static final Pattern SPACES = Pattern.compile("\\s+");
	private static final Pattern NAME = Pattern.compile("[\\p{L}\\p{N}_.\\-]{1,64}");
	private static final Pattern NODE = Pattern.compile("[\\p{L}\\p{N}_.\\-*]{1,256}");
	/** Commas between thousands, like 1,000 or 12,345.50. */
	private static final Pattern THOUSANDS = Pattern.compile("\\d{1,3}(,\\d{3})+(\\.\\d+)?");
	/** A comma as the decimal point, like 2,5. */
	private static final Pattern DECIMAL_COMMA = Pattern.compile("\\d+,\\d{1,2}");

	private TextInputUtil() {}

	/** Free text (boards, messages, titles): control characters removed, whitespace collapsed. */
	public static String text(@Nullable String raw) {
		if (raw == null)
			return "";
		return SPACES.matcher(CONTROL.matcher(raw).replaceAll("")).replaceAll(" ").trim();
	}

	/** Whether the text has characters Minecraft doesn't allow in a typed command: line breaks, other control characters and §. */
	public static boolean hasForbiddenCharacters(String raw) {
		return CONTROL.matcher(raw).find();
	}

	/** A single word such as a player, town or nation name. Spaces become underscores. Null if invalid. */
	public static @Nullable String name(@Nullable String raw) {
		String cleaned = text(raw).replace(' ', '_');
		return NAME.matcher(cleaned).matches() ? cleaned : null;
	}

	/** A permission node, which may have wildcards (towny.command.town.*). Null if invalid. */
	public static @Nullable String node(@Nullable String raw) {
		String cleaned = text(raw);
		return NODE.matcher(cleaned).matches() ? cleaned : null;
	}

	/** A non-negative number, which may be written like 1,000 or 2,5. Null if invalid. */
	public static @Nullable Double amount(@Nullable String raw) {
		String typed = text(raw);
		if (THOUSANDS.matcher(typed).matches())
			typed = typed.replace(",", "");
		else if (DECIMAL_COMMA.matcher(typed).matches())
			typed = typed.replace(',', '.');
		try {
			double value = Double.parseDouble(typed);
			return Double.isFinite(value) && value >= 0 ? value : null;
		} catch (NumberFormatException e) {
			return null;
		}
	}

	/** A whole non-negative number. Null if invalid. */
	public static @Nullable Integer whole(@Nullable String raw) {
		Double value = amount(raw);
		return value == null || value != Math.floor(value) || value > Integer.MAX_VALUE ? null : value.intValue();
	}

	/** Formats a number the way it should be typed into a command: no trailing ".0". */
	public static String num(double value) {
		return value == Math.floor(value) && !Double.isInfinite(value)
			? String.valueOf((long) value)
			: String.format(Locale.ROOT, "%.2f", value);
	}
}
