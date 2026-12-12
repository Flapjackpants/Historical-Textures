package dev.historicaltextures.pack;

import dev.historicaltextures.catalog.HistoricalCatalog;
import dev.historicaltextures.catalog.PresetPackReader;
import dev.historicaltextures.catalog.LegacyBabies;
import dev.historicaltextures.config.ModConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;

import javax.imageio.ImageIO;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class PresetPackImporter {
	private PresetPackImporter() {}

	public static PresetPackReader.Result read(Path pack, HistoricalCatalog catalog) throws IOException {
		var resources = Minecraft.getInstance().getVanillaPackResources().fullResources();
		Map<String, Optional<PresetPackReader.Reference>> current = new HashMap<>();
		return PresetPackReader.read(pack, catalog, new PresetPackReader.SpecialTextures() {
			@Override
			public Optional<PresetPackReader.Reference> find(String target, Map<String, String> choices, boolean hide) {
				return current.computeIfAbsent(target, key -> {
					try {
						var png = bytes(key, 16 * 1024 * 1024);
						return png == null ? Optional.empty() : Optional.of(new PresetPackReader.Reference(
								HistoricalCatalog.CURRENT_VARIANT_ID, png, bytes(key + ".mcmeta", 16 * 1024)));
					} catch (IOException | RuntimeException exception) { return Optional.empty(); }
				});
			}

			private byte[] bytes(String target, int limit) throws IOException {
				var supplier = resources.getResource(PackType.CLIENT_RESOURCES, Identifier.parse(target));
				if (supplier == null) return null;
				try (var input = supplier.get()) {
					if (input == null) throw new IOException("Unavailable built-in reference");
					byte[] bytes = input.readNBytes(limit + 1);
					if (bytes.length > limit) throw new IOException("Built-in reference size limit");
					return bytes;
				}
			}

			@Override
			public List<PresetPackReader.Reference> candidates(String target, Map<String, String> choices, boolean hide) {
				var result = new ArrayList<PresetPackReader.Reference>();
				LegacyBabies.forBabyTexture(target).ifPresent(entry -> {
					try {
						var config = new ModConfig(null);
						choices.forEach(config::setTextureChoice);
						config.setHideVillagerHood(hide);
						var png = LegacyBabyResolver.adultTextureBytes(entry, config, catalog);
						if (png.isEmpty()) return;
						byte[] bytes = png.get();
						String adultChoice = choices.get(entry.adultTexture());
						if (hide && adultChoice != null && catalog.textureVariant(adultChoice).filter(variant -> variant.targets().contains(entry.adultTexture())).isPresent()
								&& OverlayPackManager.isVillagerHoodTarget(entry.adultTexture().substring("minecraft:".length()))) {
							java.awt.image.BufferedImage image;
							try (var stream = new javax.imageio.stream.MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))) {
								var readers = ImageIO.getImageReaders(stream);
								if (!readers.hasNext()) return;
								var reader = readers.next();
								try {
									reader.setInput(stream, true, true);
									if (reader.getWidth(0) != 64 || reader.getHeight(0) != 64) {
										result.add(new PresetPackReader.Reference(LegacyBabies.VARIANT_ID, bytes, null));
										return;
									}
									image = reader.read(0);
								} finally { reader.dispose(); }
							}
							if (image == null) return;
							if (image.getWidth() == 64 && image.getHeight() == 64) {
								for (int y = 0; y < 64; y++) for (int x = 0; x < 64; x++) if (x >= 32 && y < 18 || x >= 30 && y >= 47) image.setRGB(x, y, 0);
								var output = new ByteArrayOutputStream();
								try (var stream = new javax.imageio.stream.MemoryCacheImageOutputStream(output)) {
									ImageIO.write(image, "png", stream);
								}
								bytes = output.toByteArray();
							}
						}
						result.add(new PresetPackReader.Reference(LegacyBabies.VARIANT_ID, bytes, null));
					} catch (IOException | RuntimeException ignored) {}
				});
				find(target, choices, hide).ifPresent(result::add);
				return List.copyOf(result);
			}
		});
	}
}
