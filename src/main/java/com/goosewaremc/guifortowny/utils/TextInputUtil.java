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

	private TextInputUtil() {}

	/** Free text (boards, messages, titles): control characters removed, whitespace collapsed. */
	public static String text(@Nullable String raw) {
		if (raw == null)
			return "";
		return SPACES.matcher(CONTROL.matcher(raw).replaceAll("")).replaceAll(" ").trim();
	}

	/** A single word such as a player, town or nation name. Spaces become underscores. Null if invalid. */
	public static @Nullable String name(@Nullable String raw) {
		String cleaned = text(raw).replace(' ', '_');
		return NAME.matcher(cleaned).matches() ? cleaned : null;
	}

	/** A non-negative number. Null if invalid. */
	public static @Nullable Double amount(@Nullable String raw) {
		try {
			double value = Double.parseDouble(text(raw).replace(",", ""));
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
