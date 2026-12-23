package dev.historicaltextures.catalog;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/** Pocket Edition blocks with no direct Java block ID. */
public final class PocketBlocks {
	private PocketBlocks() {}

	public static final String SAW = "minecraft:textures/block/stonecutter_saw.png";
	public record Sprite(String file, List<String> targets) {
		Sprite(String file, String... names) {
			this(file, java.util.Arrays.stream(names).map(name -> "minecraft:textures/block/" + name + ".png").toList());
		}

		public String id() {
			return file.replaceAll("[^a-zA-Z0-9]+", "_").toLowerCase(Locale.ROOT);
		}
	}

	public record Option(String version, String name, List<Sprite> sprites) {
		public Map<String, String> choices() {
			Map<String, String> result = new TreeMap<>();
			for (var sprite : sprites) for (String target : sprite.targets()) result.put(target, sprite.id());
			return Map.copyOf(result);
		}
	}

	public static final Option STONECUTTER = new Option("0.6.0", "Stonecutter", List.of(
			new Sprite("Stonecutter (top texture) BE1.png", "stonecutter_top"),
			new Sprite("Stonecutter (side texture) BE1.png", "stonecutter_side"),
			new Sprite("Stonecutter (bottom texture) JE1 BE1.png", "stonecutter_bottom")));
	public static final Option REACTOR = reactor("0.5.0", "BE1");
	public static final List<Option> OPTIONS = List.of(STONECUTTER, REACTOR, reactor("0.15.0", "BE2"));

	private static Option reactor(String version, String tag) {
		String file = "Nether Reactor Core (texture) " + tag + ".png";
		return new Option(version, "Nether Reactor Core", List.of(
				new Sprite(file, "respawn_anchor_bottom", "respawn_anchor_side0", "respawn_anchor_top_off"),
				new Sprite("Active " + file, "respawn_anchor_side1", "respawn_anchor_side2", "respawn_anchor_side3",
						"respawn_anchor_side4", "respawn_anchor_top")));
	}
}
