package com.goosewaremc.guifortowny.utils;

import com.palmergames.bukkit.towny.TownyEconomyHandler;
import com.palmergames.bukkit.towny.object.Government;

/** Small helpers for Towny's economy: formatting money and reading town and nation banks. */
public final class EconomyUtil {

	private EconomyUtil() {}

	public static boolean eco() {
		return TownyEconomyHandler.isActive();
	}

	public static String money(double amount) {
		return eco() ? TownyEconomyHandler.getFormattedBalance(amount) : String.valueOf(amount);
	}

	public static String balance(Government government) {
		try {
			return money(government.getAccount().getHoldingBalance());
		} catch (Exception e) {
			return "?";
		}
	}

	public static double holding(Government government) {
		try {
			return government.getAccount().getHoldingBalance();
		} catch (Exception e) {
			return Double.NaN;
		}
	}
}
