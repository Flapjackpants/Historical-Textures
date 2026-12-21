package dev.historicaltextures.catalog;

import java.util.List;
import java.util.Map;

/** The seven chest faces in terrain.png before Beta 1.8. */
public final class LegacyChest {
	private LegacyChest() {}

	public static final String PREFIX = "block/legacy_chest_";
	public static final Map<String, Integer> TILES = Map.of(
			"top", 25, "side", 26, "front", 27, "front_left", 41, "front_right", 42,
			"back_left", 57, "back_right", 58);
	public static final List<String> TARGETS = TILES.keySet().stream().sorted()
			.map(name -> "minecraft:textures/" + PREFIX + name + ".png").toList();

	public static String face(String type, String direction) {
		// ChestType is defined facing out from the chest, opposite the viewer.
		return PREFIX + switch (direction) {
			case "up", "down" -> "top";
			case "north" -> switch (type) {
				case "left" -> "front_right";
				case "right" -> "front_left";
				default -> "front";
			};
			case "south" -> type.equals("single") ? "side" : "back_" + type;
			default -> "side";
		};
	}
}
