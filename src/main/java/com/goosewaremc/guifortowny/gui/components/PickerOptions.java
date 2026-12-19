package com.goosewaremc.guifortowny.gui.components;

import com.palmergames.bukkit.towny.TownyAPI;
import com.palmergames.bukkit.towny.TownyUniverse;
import com.palmergames.bukkit.towny.object.Nation;
import com.palmergames.bukkit.towny.object.Resident;
import com.palmergames.bukkit.towny.object.Town;
import com.goosewaremc.guifortowny.utils.ResidentUtil;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;

/** The choices shown by {@link ScreenFactory#pick}, and ready-made lists of them. */
public final class PickerOptions {

	/** One choice. If there's a reason it can't be picked, it's greyed out with that as its tooltip. */
	public record Option(String id, Component label, @Nullable Component tooltip, @Nullable Component reasonNotToPick) {
		public Option(String id, Component label, @Nullable Component tooltip) {
			this(id, label, tooltip, null);
		}

		public static Option of(String id) {
			return new Option(id, Component.text(id), null);
		}
	}

	private PickerOptions() {}

	public static List<Option> residentOptions(Collection<Resident> residents) {
		return residents.stream()
			.sorted(Comparator.comparing((Resident r) -> !ResidentUtil.online(r)).thenComparing(Resident::getName, String.CASE_INSENSITIVE_ORDER))
			.map(r -> new Option(r.getName(),
				Component.text(r.getName(), ResidentUtil.online(r) ? NamedTextColor.GREEN : NamedTextColor.GRAY), null))
			.toList();
	}

	public static List<Option> onlinePlayerOptions(Player viewer, Predicate<Resident> filter) {
		return Bukkit.getOnlinePlayers().stream()
			.filter(p -> !p.equals(viewer) && viewer.canSee(p))
			.map(p -> TownyAPI.getInstance().getResident(p))
			.filter(r -> r != null && filter.test(r))
			.sorted(Comparator.comparing(Resident::getName, String.CASE_INSENSITIVE_ORDER))
			.map(r -> Option.of(r.getName()))
			.toList();
	}

	public static List<Option> townOptions(Predicate<Town> filter) {
		return TownyUniverse.getInstance().getTowns().stream()
			.filter(filter)
			.sorted(Comparator.comparing(Town::getName, String.CASE_INSENSITIVE_ORDER))
			.map(t -> Option.of(t.getName()))
			.toList();
	}

	public static List<Option> nationOptions(Predicate<Nation> filter) {
		return TownyUniverse.getInstance().getNations().stream()
			.filter(filter)
			.sorted(Comparator.comparing(Nation::getName, String.CASE_INSENSITIVE_ORDER))
			.map(n -> Option.of(n.getName()))
			.toList();
	}

	public static List<Option> stringOptions(Collection<String> values) {
		return values.stream().map(Option::of).toList();
	}
}
