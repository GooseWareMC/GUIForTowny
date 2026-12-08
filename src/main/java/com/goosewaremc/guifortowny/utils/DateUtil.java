package com.goosewaremc.guifortowny.utils;

import java.text.SimpleDateFormat;
import java.util.Date;

/** Small helpers for showing dates. */
public final class DateUtil {

	private DateUtil() {}

	public static String date(long millis) {
		return millis <= 0 ? "?" : new SimpleDateFormat("d MMM yyyy").format(new Date(millis));
	}
}
