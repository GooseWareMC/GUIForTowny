package io.github.goosewaremc.guifortowny.menu;

import com.palmergames.bukkit.towny.object.TownBlockData;
import com.palmergames.bukkit.towny.object.TownBlockType;
import com.palmergames.bukkit.towny.object.TownBlockTypeHandler;
import com.palmergames.bukkit.towny.object.TownyWorld;
import io.github.goosewaremc.guifortowny.action.Act;
import io.github.goosewaremc.guifortowny.ui.L;
import io.github.goosewaremc.guifortowny.ui.Page;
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
import java.util.function.Function;
import java.util.stream.Collectors;

/** The /towny command's buttons (prices, time, version, block lists, chat spy), shown on the This World screen. */
public final class InfoMenu {

	private InfoMenu() {}

	public static void time(Page page, Player player, Runnable self) {
		page.button(L.t("info.time", "⌚ Time until new day"), Tw.can(player, "towny.time"), (p, v) -> Act.of("towny time").back(self).run(p));
	}

	public static void prices(Page page, Runnable self) {
		page.button(L.t("info.prices", "$ Prices"), (p, v) -> Act.of("towny prices").back(self).run(p));
	}

	public static void version(Page page, Player player, Runnable self) {
		page.button(L.t("info.version", "ⓘ Towny version"), Tw.can(player, "towny.version"), (p, v) -> Act.of("towny version").back(self).run(p));
	}

	/** The block and item lists for a world; as with /towny switches and so on, Towny has to be on there. */
	public static void lists(Page page, @Nullable TownyWorld world, Runnable self) {
		page.button(L.t("info.lists", "☰ Block & item lists"), world != null && world.isUsingTowny(), (p, v) -> lists(p, world, self));
	}

	public static void spy(Page page, Player player, Runnable self) {
		page.button(L.t("info.spy", "◉ Chat spy on/off"), player.hasPermission("towny.chat.spy"), (p, v) -> Act.of("towny spy").back(self).run(p));
	}

	// ------------------------------------------------------------------ block & item lists, as text

	private static void lists(Player player, TownyWorld world, Runnable back) {
		Runnable self = () -> lists(player, world, back);
		if (!world.isUsingTowny()) {
			back.run();
			return;
		}
		new Page(L.t("info.lists.title", "<gold>Block & item lists"))
			.line(L.t("info.lists.body", "<gray>What Towny's settings allow in <world>.", "world", world.getName()))
			.button(L.t("info.switches", "Switch blocks"), (p, v) -> byType(p, L.t("info.switches", "Switch blocks"),
				L.t("info.switches.body", "<gray>Blocks that need the switch permission, by plot type."), TownBlockData::getSwitchIds, false, self))
			.button(L.t("info.itemuse", "Item-use items"), (p, v) -> byType(p, L.t("info.itemuse", "Item-use items"),
				L.t("info.itemuse.body", "<gray>Items that need the item-use permission, by plot type."), TownBlockData::getItemUseIds, false, self))
			.button(L.t("info.allowed", "Allowed blocks"), (p, v) -> byType(p, L.t("info.allowed", "Allowed blocks"),
				L.t("info.allowed.body", "<gray>Blocks that may be placed or broken, by plot type."), TownBlockData::getAllowedBlocks, true, self))
			.button(L.t("info.wilds", "Wilds blocks"), (p, v) -> plain(p, L.t("info.wilds", "Wilds blocks"),
				L.t("info.wilds.body", "<gray>Blocks anyone may break in the wilderness of <world>.", "world", world.getName()),
				world.getUnclaimedZoneIgnoreMaterials(), self))
			.button(L.t("info.plotclear", "Plot-clear blocks"), (p, v) -> plain(p, L.t("info.plotclear", "Plot-clear blocks"),
				L.t("info.plotclear.body", "<gray>Blocks removed when a plot is cleared in <world>.", "world", world.getName()),
				world.getPlotManagementMayorDelete(), self))
			.back(back)
			.open(player);
	}

	/** One list per plot type; plot types with the same list share a line. */
	private static void byType(Player player, Component title, Component intro, Function<TownBlockData, Set<Material>> list,
							   boolean emptyMeansAny, Runnable back) {
		Map<Set<Material>, List<String>> groups = new LinkedHashMap<>();
		for (TownBlockType type : TownBlockTypeHandler.getTypes().values())
			groups.computeIfAbsent(new HashSet<>(list.apply(type.getData())), k -> new ArrayList<>()).add(type.getFormattedName());
		Page page = new Page(title).back(back).bodyWidth(420).line(intro);
		groups.forEach((materials, types) -> {
			page.line(Component.empty());
			page.line(L.t("info.list.types", "<gold><types>:", "types", String.join(", ", types)));
			page.line(materials.isEmpty() && emptyMeansAny ? L.t("info.list.any", "<gray>Any block.") : names(materials));
		});
		page.open(player);
	}

	private static void plain(Player player, Component title, Component intro, Collection<Material> materials, Runnable back) {
		new Page(title).back(back).bodyWidth(420).line(intro).line(Component.empty()).line(names(materials)).open(player);
	}

	private static Component names(Collection<Material> materials) {
		if (materials.isEmpty())
			return L.t("list.empty", "<gray>(none)");
		return Component.text(materials.stream().map(m -> m.getKey().getKey()).sorted().collect(Collectors.joining(", ")));
	}
}
