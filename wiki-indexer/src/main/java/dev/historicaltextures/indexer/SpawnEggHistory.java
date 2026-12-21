package dev.historicaltextures.indexer;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.awt.image.BufferedImage;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

final class SpawnEggHistory {
	record Egg(String path, String javaTag) {}
	record Tint(String since, int base, int overlay) {
		BufferedImage render(BufferedImage shell, BufferedImage spots) {
			BufferedImage image = new BufferedImage(shell.getWidth(), shell.getHeight(), BufferedImage.TYPE_INT_ARGB);
			for (int y = 0; y < image.getHeight(); y++) {
				for (int x = 0; x < image.getWidth(); x++) {
					// Both vanilla layers are grayscale with binary alpha.
					int spot = spots.getRGB(x, y);
					boolean marked = (spot >>> 24) != 0;
					int pixel = marked ? spot : shell.getRGB(x, y);
					if ((pixel >>> 24) == 0) continue;
					int shade = pixel & 255;
					int color = marked ? overlay : base;
					image.setRGB(x, y, 0xff000000 | multiply(shade, color >> 16) << 16
							| multiply(shade, color >> 8) << 8 | multiply(shade, color));
				}
			}
			return image;
		}

		private static int multiply(int shade, int channel) {
			return (shade * (channel & 255) + 127) / 255;
		}
	}

	private static final Map<Egg, Tint> TINTS = readTints();

	private SpawnEggHistory() {
	}

	private static Map<Egg, Tint> readTints() {
		Map<Egg, Tint> tints = new LinkedHashMap<>();
		try (var reader = new BufferedReader(new InputStreamReader(
				SpawnEggHistory.class.getResourceAsStream("/spawn-eggs.txt"), StandardCharsets.UTF_8))) {
			for (String line : reader.lines().toList()) {
				if (line.isBlank() || line.startsWith("#")) continue;
				String[] fields = line.split(" ");
				Egg egg = new Egg("item/" + fields[0] + "_spawn_egg", fields[1]);
				Tint tint = new Tint(fields[2], Integer.parseInt(fields[3], 16), Integer.parseInt(fields[4], 16));
				if (tints.put(egg, tint) != null) throw new IOException("Duplicate spawn egg: " + line);
			}
		} catch (IOException exception) {
			throw new UncheckedIOException(exception);
		}
		return Collections.unmodifiableMap(tints);
	}

	// The Java item texture history only dates the two layers. Individual eggs often
	// appear on the Bedrock page, with a JE revision but no corresponding Java date.
	static void fillJavaVersions(JsonArray variants) {
		Map<Egg, String> dates = new HashMap<>();
		TINTS.forEach((egg, tint) -> dates.put(egg, tint.since()));
		// Wiki aliases can retain the same JE revision across a BE filename change.
		for (var element : variants) {
			JsonObject variant = element.getAsJsonObject();
			Egg egg = egg(variant);
			if (egg != null && variant.has("javaVersion") && !variant.get("javaVersion").getAsString().isBlank()) {
				dates.putIfAbsent(egg, variant.get("javaVersion").getAsString());
			}
		}
		for (var element : variants) {
			JsonObject variant = element.getAsJsonObject();
			if (variant.has("javaVersion") && !variant.get("javaVersion").getAsString().isBlank()) continue;
			String java = dates.get(egg(variant));
			if (java == null) continue;
			String bedrock = variant.has("bedrockVersion") ? variant.get("bedrockVersion").getAsString() : "";
			variant.addProperty("javaVersion", java);
			variant.addProperty("displayVersion", WikiTableParser.buildDisplay(java, bedrock));
		}
	}

	static Map<Egg, Tint> missingTints(JsonArray variants) {
		Map<Egg, Tint> missing = new LinkedHashMap<>(TINTS);
		for (var element : variants) missing.remove(egg(element.getAsJsonObject()));
		return missing;
	}

	private static Egg egg(JsonObject variant) {
		if (!variant.has("targets") || variant.getAsJsonArray("targets").size() != 1
				|| !variant.has("textureTags") || variant.has("mapped") && !variant.get("mapped").getAsBoolean()) return null;
		String target = variant.getAsJsonArray("targets").get(0).getAsString();
		if (!target.startsWith("minecraft:textures/item/") || !target.endsWith("_spawn_egg.png")) return null;
		if (variant.has("editions") && variant.getAsJsonArray("editions").asList().stream()
				.noneMatch(edition -> edition.getAsString().equals("JE"))) return null;
		for (var tag : variant.getAsJsonArray("textureTags")) {
			if (tag.getAsString().matches("JE[0-9]+")) {
				return new Egg(target.substring("minecraft:textures/".length(), target.length() - 4), tag.getAsString());
			}
		}
		return null;
	}
}
