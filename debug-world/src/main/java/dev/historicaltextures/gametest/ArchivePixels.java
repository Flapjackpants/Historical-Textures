package dev.historicaltextures.gametest;

import com.mojang.blaze3d.platform.NativeImage;
import dev.historicaltextures.catalog.HistoricalCatalog;
import dev.historicaltextures.catalog.HistoricalVersion;
import dev.historicaltextures.config.Preset;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

/** Frozen client PNG observations, independent of the catalog generator, variant IDs and preset order. */
final class ArchivePixels {
	private final HistoricalCatalog catalog;

	ArchivePixels(HistoricalCatalog catalog) {
		this.catalog = catalog;
	}

	int check(HistoricalVersion version, Preset preset, List<String> issues) throws IOException {
		var expected = new HashMap<String, String>();
		boolean found = false;
		try (var reader = new BufferedReader(new InputStreamReader(
				ArchivePixels.class.getResourceAsStream("/historical-pixels.txt"), StandardCharsets.UTF_8))) {
			for (String line; (line = reader.readLine()) != null;) {
				if (line.isBlank() || line.startsWith("#")) continue;
				if (line.startsWith("@")) {
					if (found) break;
					found = HistoricalVersion.parse(line.substring(1)).orElseThrow().id().equals(version.id());
				} else {
					String[] fields = line.split(" ");
					String target = "minecraft:textures/" + fields[1] + ".png";
					if (fields[0].equals("-")) expected.remove(target);
					else expected.put(target, fields[0]);
				}
			}
		}
		if (!found) return 0; // No direct client observation for a wiki-only build.
		// The experimental bundle was present in archives before it became
		// obtainable. Presets use the 24w33a sprite retained through 1.21.2.
		if (version.order() < HistoricalVersion.orderOf("1.21.2")) {
			expected.put("minecraft:textures/item/bundle.png", "8e1fc6f3d81e2e31");
		}
		if (version.order() < HistoricalVersion.orderOf("1.21.6")) {
			expected.put("minecraft:textures/entity/ghast/happy_ghast.png", "7011ba2a9c00a351");
			expected.put("minecraft:textures/entity/ghast/happy_ghast_ropes.png", "8fd1765b2be08b27");
			expected.put("minecraft:textures/entity/equipment/happy_ghast_body/lime_harness.png", "b45caf0aa59864a2");
		}
		if (version.order() < HistoricalVersion.orderOf("1.14")) {
			String rock = "minecraft:textures/block/netherrack.png";
			boolean alpha = catalog.releaseChoices().get("Alpha v1.2.6").get(rock).equals(preset.textureChoices().get(rock));
			expected.put("minecraft:textures/block/crimson_nylium_side.png", alpha ? "91492e7e864aa7c2" : "bd40c70ec8df2872");
			expected.put("minecraft:textures/block/warped_nylium_side.png", alpha ? "d9fcc5e9fb5c0805" : "89d040ce8638efd6");
		}
		// Optional Pocket Edition artwork replaces Java's future block fallback.
		if (version.order() < HistoricalVersion.orderOf("1.14") && catalog.textureVariant("stonecutter_top_texture_be1_png").isPresent()
				&& catalog.textureVariant("stonecutter_side_texture_be1_png").isPresent() && catalog.textureVariant("stonecutter_bottom_texture_je1_be1_png").isPresent()) {
			expected.put("minecraft:textures/block/stonecutter_top.png", "5674c46017a168d1");
			expected.put("minecraft:textures/block/stonecutter_side.png", "b8d37ab8f06a0648");
			expected.put("minecraft:textures/block/stonecutter_bottom.png", "92013d0b1e3509c9");
			expected.remove("minecraft:textures/block/stonecutter_saw.png");
		}
		if (version.order() < HistoricalVersion.orderOf("1.16") && catalog.textureVariant("nether_reactor_core_texture_be1_png").isPresent()
				&& catalog.textureVariant("active_nether_reactor_core_texture_be1_png").isPresent()) {
			for (String face : List.of("top_off", "bottom", "side0")) expected.put("minecraft:textures/block/respawn_anchor_" + face + ".png", "8bed3e5397d15b75");
			for (String face : List.of("top", "side1", "side2", "side3", "side4")) expected.put("minecraft:textures/block/respawn_anchor_" + face + ".png", "decac3f5764d1fad");
		}
		for (var entry : expected.entrySet()) {
			String id = preset.textureChoices().get(entry.getKey());
			try {
				String fingerprint = id == null ? null : fingerprint(id);
				if (!entry.getValue().equals(fingerprint)) {
					issues.add("Archive pixels " + entry.getKey() + " expected " + entry.getValue() + ", got " + id + " " + fingerprint);
				}
			} catch (IOException error) {
				issues.add(entry.getKey() + ": " + error);
			}
		}
		return expected.size();
	}

	// Compare the original artwork. AuditTextures independently checks any model/layout repairs in the loaded pack.
	private String fingerprint(String id) throws IOException {
		var variant = catalog.textureVariant(id).orElseThrow(() -> new IOException("Missing variant " + id));
		// Use the client's decoder, including tRNS transparency in 1-bit grayscale sprites.
		try (var stream = catalog.openAsset(variant.assetPath()); var image = NativeImage.read(stream)) {
			int w = image.getWidth(), h = image.getHeight();
			int scale = w >= 160 && h >= 160 && w % 10 == 0 && h % 10 == 0 ? 10 : 1;
			// Some wiki exports are exact nearest-neighbor enlargements. Check all subpixels before collapsing.
			for (int y = 0; scale > 1 && y < h; y++) {
				for (int x = 0; x < w; x++) {
					if (image.getPixel(x, y) != image.getPixel(x - x % scale, y - y % scale)) {
						scale = 1;
						break;
					}
				}
			}
			var data = ByteBuffer.allocate(8 + (w / scale) * (h / scale) * 4).putInt(w / scale).putInt(h / scale);
			for (int y = 0; y < h; y += scale) {
				for (int x = 0; x < w; x += scale) {
					int argb = image.getPixel(x, y);
					data.putInt((argb >>> 24) == 0 ? 0 : Integer.rotateLeft(argb, 8));
				}
			}
			return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data.array()), 0, 8);
		} catch (NoSuchAlgorithmException impossible) {
			throw new AssertionError(impossible);
		}
	}
}
