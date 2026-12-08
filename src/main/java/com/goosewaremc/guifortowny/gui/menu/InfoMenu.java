package com.goosewaremc.guifortowny.gui.menu;

import com.palmergames.bukkit.towny.object.TownBlockData;
import com.palmergames.bukkit.towny.object.TownBlockType;
import com.palmergames.bukkit.towny.object.TownBlockTypeHandler;
import com.palmergames.bukkit.towny.object.TownyWorld;
import com.goosewaremc.guifortowny.gui.actions.Action;
import com.goosewaremc.guifortowny.utils.LanguageUtil;
import com.goosewaremc.guifortowny.gui.components.Screen;
import com.goosewaremc.guifortowny.utils.PermissionUtil;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.stream.Collectors;

/** The /towny command's buttons (prices, time, version, block lists) for the world screen, and chat spy for the admin screen. */
public final class InfoMenu {

	private InfoMenu() {}

	public static void time(Screen page, Player player, Runnable self) {
		page.button(LanguageUtil.t("info.time", "⌚ Time until new day"), PermissionUtil.can(player, "towny.time"), (p, v) -> Action.of("towny time").back(self).run(p));
	}

	public static void prices(Screen page, Runnable self) {
		page.button(LanguageUtil.t("info.prices", "$ Prices"), (p, v) -> Action.of("towny prices").back(self).run(p));
	}

	public static void version(Screen page, Player player, Runnable self) {
		page.button(LanguageUtil.t("info.version", "ⓘ Towny version"), PermissionUtil.can(player, "towny.version"), (p, v) -> Action.of("towny version").back(self).run(p));
	}

	/**
	 * The blocks, entities and items lists for a world; as with /towny switches and so on, Towny has to be on there.
	 * The world's screen adds its wilderness lists: {@code wilds} takes the place of /towny wildsblocks, {@code more}
	 * goes last. Each is given the lists page and a way back to it.
	 */
	public static void lists(Screen page, @Nullable TownyWorld world, Runnable self, BiConsumer<Screen, Runnable> wilds, BiConsumer<Screen, Runnable> more) {
		page.button(LanguageUtil.t("info.lists", "☰ Blocks/Entities/Items"), world != null && world.isUsingTowny(), (p, v) -> lists(p, world, self, wilds, more));
	}

	// ------------------------------------------------------------------ block & item lists, as text

	private static void lists(Player player, TownyWorld world, Runnable back, BiConsumer<Screen, Runnable> wilds, BiConsumer<Screen, Runnable> more) {
		Runnable self = () -> lists(player, world, back, wilds, more);
		if (!world.isUsingTowny()) {
			back.run();
			return;
		}
		Screen page = new Screen(LanguageUtil.t("info.lists.title", "<gold>Blocks/Entities/Items"))
			.line(LanguageUtil.t("info.lists.body", "<gray>What Towny's settings allow in <world>.", "world", world.getName()))
			.button(LanguageUtil.t("info.switches", "Switch blocks"), (p, v) -> byType(p, LanguageUtil.t("info.switches", "Switch blocks"),
				LanguageUtil.t("info.switches.body", "<gray>Blocks that need the switch permission, by plot type."), TownBlockData::getSwitchIds, false, self))
			.button(LanguageUtil.t("info.itemuse", "Item-use items"), (p, v) -> byType(p, LanguageUtil.t("info.itemuse", "Item-use items"),
				LanguageUtil.t("info.itemuse.body", "<gray>Items that need the item-use permission, by plot type."), TownBlockData::getItemUseIds, false, self))
			.button(LanguageUtil.t("info.allowed", "Allowed blocks"), (p, v) -> byType(p, LanguageUtil.t("info.allowed", "Allowed blocks"),
				LanguageUtil.t("info.allowed.body", "<gray>Blocks that may be placed or broken, by plot type."), TownBlockData::getAllowedBlocks, true, self))
			.back(back);
		wilds.accept(page, self);
		page.button(LanguageUtil.t("info.plotclear", "Plot-clear blocks"), (p, v) -> plain(p, LanguageUtil.t("info.plotclear", "Plot-clear blocks"),
			LanguageUtil.t("info.plotclear.body", "<gray>Blocks removed when a plot is cleared in <world>.", "world", world.getName()),
			world.getPlotManagementMayorDelete(), self));
		more.accept(page, self);
		page.open(player);
	}

	/** One list per plot type; plot types with the same list share a line. */
	private static void byType(Player player, Component title, Component intro, Function<TownBlockData, Set<Material>> list,
							   boolean emptyMeansAny, Runnable back) {
		Map<Set<Material>, List<String>> groups = new LinkedHashMap<>();
		for (TownBlockType type : TownBlockTypeHandler.getTypes().values())
			groups.computeIfAbsent(new HashSet<>(list.apply(type.getData())), k -> new ArrayList<>()).add(type.getFormattedName());
		Screen page = new Screen(title).back(back).bodyWidth(420).line(intro);
		groups.forEach((materials, types) -> {
			page.line(Component.empty());
			page.line(LanguageUtil.t("info.list.types", "<gold><types>:", "types", String.join(", ", types)));
			page.line(materials.isEmpty() && emptyMeansAny ? LanguageUtil.t("info.list.any", "<gray>Any block.") : names(materials));
		});
		page.open(player);
	}

	private static void plain(Player player, Component title, Component intro, Collection<Material> materials, Runnable back) {
		new Screen(title).back(back).bodyWidth(420).line(intro).line(Component.empty()).line(names(materials)).open(player);
	}

	private static Component names(Collection<Material> materials) {
		if (materials.isEmpty())
			return LanguageUtil.t("list.empty", "<gray>(none)");
		return Component.text(materials.stream().map(m -> m.getKey().getKey()).sorted().collect(Collectors.joining(", ")));
	}
}
