package dev.historicaltextures.catalog;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The Redstone Update used individual PNGs before the 1.6 resource pack rename.
 * Some stems changed meaning: e.g. stonebrick was cobblestone in 1.5. */
public final class Java15Sprites {
	private static final Map<String, String> PATHS = new HashMap<>();
	private static final Map<String, List<String>> TARGETS = new HashMap<>();

	static {
		try (var input = Java15Sprites.class.getResourceAsStream("/assets/historical_textures/java-1.5-sprites.txt")) {
			if (input == null) throw new IOException("Missing 1.5 sprite mappings");
			var reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8));
			for (String line : reader.lines().toList()) {
				String[] fields = line.split(" ");
				String path = path(fields[0], fields[1]);
				if (PATHS.put(fields[0], path) != null) throw new IOException("Duplicate 1.5 sprite mapping: " + line);
				TARGETS.computeIfAbsent(path, ignored -> new ArrayList<>()).add(fields[0]);
			}
			TARGETS.replaceAll((path, targets) -> List.copyOf(targets));
		} catch (IOException exception) {
			throw new ExceptionInInitializerError(exception);
		}
	}

	private Java15Sprites() {}

	private static String path(String target, String stem) {
		return "textures/" + (target.startsWith("block/") ? "blocks/" : "items/") + stem + ".png";
	}

	public static String source(String target, String fallbackStem) {
		return PATHS.getOrDefault(target, path(target, fallbackStem));
	}

	public static List<String> targets(String source) {
		return TARGETS.getOrDefault(source, List.of());
	}
}
