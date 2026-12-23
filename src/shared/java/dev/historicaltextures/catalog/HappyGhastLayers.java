package dev.historicaltextures.catalog;

import java.util.List;
import java.util.stream.Stream;

/** The adult and its worn layers share a face scale. The ghastling has its own model. */
public final class HappyGhastLayers {
	private HappyGhastLayers() {}

	public static final String HARNESS = "entity/equipment/happy_ghast_body/";
	public static final List<String> PATHS = Stream.concat(
			Stream.of("entity/ghast/happy_ghast", "entity/ghast/happy_ghast_ropes"),
			Stream.of("white", "orange", "magenta", "light_blue", "yellow", "lime", "pink", "gray",
					"light_gray", "cyan", "purple", "blue", "brown", "green", "red", "black")
					.map(color -> HARNESS + color + "_harness")).toList();
}
