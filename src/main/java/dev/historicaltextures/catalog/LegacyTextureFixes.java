package dev.historicaltextures.catalog;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Repairs legacy texture layouts that predate model changes, applied to files
 * written into the overlay pack. Pure Java: no Minecraft imports.
 */
public final class LegacyTextureFixes {
	public static final List<String> VILLAGER_TYPES = List.of(
			"desert", "jungle", "plains", "savanna", "snow", "swamp", "taiga"
	);

	private LegacyTextureFixes() {
	}

	/**
	 * Pre-1.14 villagers rendered a single villager.png with no biome overlay.
	 * When the user picks a historical villager texture, the modern per-biome
	 * type layers must be blanked or they would draw on top of it.
	 */
	public static List<String> villagerTypeTexturesToBlank(Map<String, String> textureChoices) {
		String choice = textureChoices == null
				? null
				: textureChoices.get("minecraft:textures/entity/villager/villager.png");
		if (choice == null || HistoricalCatalog.CURRENT_VARIANT_ID.equals(choice)) {
			return List.of();
		}
		List<String> paths = new ArrayList<>(VILLAGER_TYPES.size());
		for (String type : VILLAGER_TYPES) {
			paths.add("textures/entity/villager/type/" + type + ".png");
		}
		return paths;
	}

	public static List<String> layersToBlank(Map<String, String> choices, HistoricalCatalog catalog) {
		List<String> paths = new ArrayList<>();
		if (usesEarlierModel(choices, catalog, "villager/villager", "18w50a")) {
			paths.addAll(villagerTypeTexturesToBlank(choices));
		}
		String sheep = "textures/entity/sheep/sheep_wool_undercoat.png";
		if (usesEarlierModel(choices, catalog, "sheep/sheep", "1.21.5")
				&& !choices.containsKey("minecraft:" + sheep)) paths.add(sheep);
		if (usesEarlierModel(choices, catalog, "zombie_villager/zombie_villager", "18w50a")) {
			String base = "textures/entity/zombie_villager/";
			for (String type : VILLAGER_TYPES) paths.add(base + "type/" + type + ".png");
			for (String profession : List.of("armorer", "butcher", "cartographer", "cleric", "farmer",
					"fisherman", "fletcher", "leatherworker", "librarian", "mason", "nitwit", "shepherd",
					"toolsmith", "weaponsmith")) paths.add(base + "profession/" + profession + ".png");
			for (String level : List.of("stone", "iron", "gold", "emerald", "diamond")) {
				paths.add(base + "profession_level/" + level + ".png");
			}
		}
		paths.removeIf(path -> choices.containsKey("minecraft:" + path));
		return paths;
	}

	private static boolean usesEarlierModel(Map<String, String> choices, HistoricalCatalog catalog, String entity, String end) {
		String target = "minecraft:textures/entity/" + entity + ".png";
		var variant = catalog.textureVariant(choices.get(target)).orElse(null);
		if (variant == null || !variant.targets().contains(target)) return false;
		long order = HistoricalVersion.orderOf(variant.javaVersion());
		return order >= 0 && order < HistoricalVersion.orderOf(end);
	}

	public static boolean isCakeSideTarget(String relativePath) {
		return "textures/block/cake_side.png".equals(relativePath)
				|| "textures/block/cake_inner.png".equals(relativePath);
	}

	/**
	 * Some legacy cake side/inner art was authored in the top half of the
	 * texture while rows height/2..height-1 are fully transparent; the 26.3
	 * cake model samples the bottom half. Moves the art down when the bottom
	 * half is empty.
	 */
	public static boolean shiftTopHalfDown(int[] argb, int width, int height) {
		if (argb == null || argb.length != width * height) {
			throw new IllegalArgumentException(
					"argb length " + (argb == null ? "null" : argb.length) + " != " + width + "x" + height
			);
		}
		if (height < 2 || height % 2 != 0 || width <= 0) {
			return false;
		}
		int half = height / 2;
		boolean topHasPixel = false;
		for (int y = 0; y < half && !topHasPixel; y++) {
			for (int x = 0; x < width; x++) {
				if ((argb[y * width + x] >>> 24) != 0) {
					topHasPixel = true;
					break;
				}
			}
		}
		if (!topHasPixel) {
			return false;
		}
		for (int y = half; y < height; y++) {
			for (int x = 0; x < width; x++) {
				if ((argb[y * width + x] >>> 24) != 0) {
					return false;
				}
			}
		}
		for (int y = half - 1; y >= 0; y--) {
			System.arraycopy(argb, y * width, argb, (y + half) * width, width);
		}
		for (int i = 0; i < half * width; i++) {
			argb[i] = 0;
		}
		return true;
	}
}
