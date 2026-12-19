package com.goosewaremc.guifortowny.utils;

import com.palmergames.bukkit.towny.object.Government;
import com.palmergames.bukkit.towny.object.Town;
import com.palmergames.bukkit.towny.object.TownyObject;
import com.palmergames.bukkit.util.Colors;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.jetbrains.annotations.Nullable;

/** Small helpers for Towny's text and names, and text used on several screens. */
public final class TextUtil {

	private TextUtil() {}

	/** Turns a line of Towny text (MiniMessage, legacy &/§ colour codes or hex) into a Component. */
	public static Component text(String towny) {
		return MiniMessage.miniMessage().deserialize(Colors.translateLegacyCharacters(Colors.translateLegacyHex(towny)));
	}

	/** The same text in the grey of things that can't be used, without its clicks and hover text. */
	public static Component grey(Component text) {
		return Component.text(PlainTextComponentSerializer.plainText().serialize(text), NamedTextColor.DARK_GRAY);
	}

	public static String nameOr(@Nullable TownyObject object, String fallback) {
		return object == null ? fallback : object.getName();
	}

	public static boolean sameName(@Nullable TownyObject object, String name) {
		return object != null && object.getName().equalsIgnoreCase(name);
	}

	/** Longest town/nation name that still fits on a spawn button beside "➜ Spawn at ". */
	private static final int SPAWN_NAME_MAX = 14;

	/** "➜ Spawn at <name>", or "➜ Spawn at town/nation" when the name is too long for the button. */
	public static Component spawnAt(Government government) {
		boolean town = government instanceof Town;
		String name = government.getName();
		if (name.length() <= SPAWN_NAME_MAX)
			return LanguageUtil.t(town ? "spawnat.town" : "spawnat.nation", "➜ Spawn at <name>", "name", name);
		return town ? LanguageUtil.t("spawnat.town.short", "➜ Spawn at town") : LanguageUtil.t("spawnat.nation.short", "➜ Spawn at nation");
	}

	/** The line shown in place of something Towny wouldn't let this player see. */
	public static Component noPermission() {
		return LanguageUtil.t("ui.noperm.view", "<red>You don't have permission to see this.");
	}
}
