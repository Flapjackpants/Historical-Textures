package dev.historicaltextures.client;

import com.mojang.blaze3d.platform.NativeImage;
import dev.historicaltextures.HistoricalTextures;
import dev.historicaltextures.catalog.CatalogResources;
import dev.historicaltextures.catalog.HistoricalCatalog;
import dev.historicaltextures.catalog.LegacyModels;
import dev.historicaltextures.pack.OverlayPackManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.Resource;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class CatalogThumbnailCache {
	private static final Map<String, CachedPreview> CACHE = new HashMap<>();
	private static final String DEFAULT_FACE = "resource";

	private CatalogThumbnailCache() {
	}

	public record CachedPreview(Identifier textureId, int width, int height) {
		public boolean cubeAtlas() {
			return textureId.getPath().startsWith("preview/cube/");
		}
	}

	public static Optional<CachedPreview> getCube(String block, Map<String, String> choices) {
		String base = "minecraft:textures/block/" + block;
		String side = choices.containsKey(base + "_side.png") ? base + "_side.png" : base + ".png";
		String top = base + "_top.png";
		String bottom = base + "_bottom.png";
		if (!choices.containsKey(bottom) && block.endsWith("_log")) {
			bottom = top;
		}
		if (!choices.containsKey(side) || !choices.containsKey(top) || !choices.containsKey(bottom)) {
			return Optional.empty();
		}
		String key = "cube/" + block + "/" + choices.get(side) + "/" + choices.get(top) + "/" + choices.get(bottom);
		CachedPreview cached = CACHE.get(key);
		if (cached != null) {
			return Optional.of(cached);
		}
		try (var sides = face(side, choices.get(side)); var up = face(top, choices.get(top));
				var down = face(bottom, choices.get(bottom))) {
			int size = sides.getWidth();
			if (!squareFace(sides) || !squareFace(up) || !squareFace(down)) {
				return Optional.empty();
			}
			NativeImage atlas = new NativeImage(size * 4, size * 2, true);
			for (int column = 0; column < 4; column++) {
				copyFace(sides, atlas, column * size, size, size);
			}
			copyFace(up, atlas, size, 0, size);
			copyFace(down, atlas, size * 2, 0, size);
			return Optional.of(register(key, "preview/" + sanitizeId(key), atlas));
		} catch (IOException exception) {
			HistoricalTextures.LOGGER.debug("Could not load cube faces for {}", block, exception);
			return Optional.empty();
		}
	}

	public static Optional<CachedPreview> getDefaultCube(String block, List<String> members) {
		Map<String, String> faces = new HashMap<>();
		for (String member : members) faces.put(member, DEFAULT_FACE);
		return getCube(block, faces);
	}

	private static boolean squareFace(NativeImage image) {
		return image.getWidth() > 0 && image.getWidth() <= 1024 && image.getHeight() == image.getWidth();
	}

	private static void copyFace(NativeImage source, NativeImage atlas, int left, int top, int size) {
		for (int y = 0; y < size; y++) {
			for (int x = 0; x < size; x++) {
				atlas.setPixel(left + x, top + y,
						source.getPixel(x * source.getWidth() / size, y * source.getHeight() / size));
			}
		}
	}

	private static NativeImage face(String path, String id) throws IOException {
		if (DEFAULT_FACE.equals(id)) {
			try (var stream = Minecraft.getInstance().getResourceManager().getResourceOrThrow(Identifier.parse(path)).open()) {
				return NativeImage.read(stream);
			}
		} else if (HistoricalCatalog.CURRENT_VARIANT_ID.equals(id)) {
			var supplier = Minecraft.getInstance().getVanillaPackResources().fullResources()
					.getResource(PackType.CLIENT_RESOURCES, Identifier.parse(path));
			if (supplier != null) {
				try (var stream = supplier.get()) {
					return NativeImage.read(stream);
				}
			}
		} else {
			var variant = HistoricalCatalog.get().textureVariant(id).orElseThrow(() -> new IOException(id));
			try (var stream = CatalogResources.openAsset(variant.assetPath())) {
				if (stream != null) {
					return NativeImage.read(stream);
				}
			}
		}
		throw new IOException("Missing face " + path);
	}

	public static Optional<CachedPreview> get(String variantId, String assetPath) {
		return get(variantId, assetPath, false);
	}

	public static Optional<CachedPreview> get(String variantId, String assetPath, boolean stripVillagerHood) {
		if (variantId == null || assetPath == null || assetPath.isBlank()) {
			return Optional.empty();
		}
		String cacheKey = stripVillagerHood ? "nohood:" + variantId : variantId;
		CachedPreview cached = CACHE.get(cacheKey);
		if (cached != null) {
			return Optional.of(cached);
		}
		try (InputStream stream = CatalogResources.openAsset(assetPath)) {
			if (stream == null) {
				HistoricalTextures.LOGGER.warn("Missing catalog preview asset {} for variant {}", assetPath, variantId);
				return Optional.empty();
			}
			NativeImage image = NativeImage.read(stream);
			if (stripVillagerHood) {
				OverlayPackManager.clearVillagerHood(image);
			}
			String idPrefix = stripVillagerHood ? "preview/nohood/" : "preview/";
			return Optional.of(register(cacheKey, idPrefix + sanitizeId(variantId), image));
		} catch (Exception exception) {
			HistoricalTextures.LOGGER.warn("Failed to load catalog preview for {}", variantId, exception);
			return Optional.empty();
		}
	}

	public static Optional<CachedPreview> getVanilla(String resourcePath) {
		if (resourcePath == null || resourcePath.isBlank()) {
			return Optional.empty();
		}
		String key = "vanilla:" + resourcePath;
		CachedPreview cached = CACHE.get(key);
		if (cached != null) {
			return Optional.of(cached);
		}
		try {
			Identifier resourceId = Identifier.parse(resourcePath);
			Optional<Resource> resource = Minecraft.getInstance().getResourceManager().getResource(resourceId);
			if (resource.isEmpty()) {
				HistoricalTextures.LOGGER.debug("Missing vanilla preview texture {}", resourcePath);
				return Optional.empty();
			}
			NativeImage image;
			try (InputStream stream = resource.get().open()) {
				image = NativeImage.read(stream);
			}
			return Optional.of(register(key, "preview/vanilla/" + sanitizeId(resourcePath), image));
		} catch (Exception exception) {
			HistoricalTextures.LOGGER.debug("Failed to load vanilla preview for {}", resourcePath, exception);
			return Optional.empty();
		}
	}

	public static Optional<CachedPreview> getBuiltIn(String resourcePath) {
		if (resourcePath == null || resourcePath.isBlank()) {
			return Optional.empty();
		}
		String key = "builtin:" + resourcePath;
		CachedPreview cached = CACHE.get(key);
		if (cached != null) {
			return Optional.of(cached);
		}
		try {
			Identifier resourceId = Identifier.parse(resourcePath);
			var supplier = Minecraft.getInstance().getVanillaPackResources().fullResources()
					.getResource(PackType.CLIENT_RESOURCES, resourceId);
			if (supplier == null) {
				return Optional.empty();
			}
			NativeImage image;
			try (InputStream stream = supplier.get()) {
				if (stream == null) {
					return Optional.empty();
				}
				image = NativeImage.read(stream);
			}
			return Optional.of(register(key, "preview/builtin/" + sanitizeId(resourcePath), image));
		} catch (Exception exception) {
			HistoricalTextures.LOGGER.debug("Failed to load built-in preview for {}", resourcePath, exception);
			return Optional.empty();
		}
	}

	public static boolean hasBuiltIn(String resourcePath) {
		if (resourcePath == null || resourcePath.isBlank()) {
			return false;
		}
		try {
			Identifier resourceId = Identifier.parse(resourcePath);
			return Minecraft.getInstance().getVanillaPackResources().fullResources()
					.getResource(PackType.CLIENT_RESOURCES, resourceId) != null;
		} catch (Exception exception) {
			return false;
		}
	}

	public static Optional<CachedPreview> getLegacy(String source) {
		if (source == null || source.isBlank()) {
			return Optional.empty();
		}
		String key = "legacy:" + source;
		CachedPreview cached = CACHE.get(key);
		if (cached != null) {
			return Optional.of(cached);
		}
		try (InputStream stream = LegacyModels.open(source)) {
			if (stream == null) {
				HistoricalTextures.LOGGER.debug("Missing legacy preview asset {}", source);
				return Optional.empty();
			}
			NativeImage image = NativeImage.read(stream);
			return Optional.of(register(key, "preview/legacy/" + sanitizeId(source), image));
		} catch (Exception exception) {
			HistoricalTextures.LOGGER.debug("Failed to load legacy preview for {}", source, exception);
			return Optional.empty();
		}
	}

	public static Optional<CachedPreview> getBytes(String key, byte[] png) {
		if (key == null || png == null || png.length == 0) {
			return Optional.empty();
		}
		CachedPreview cached = CACHE.get(key);
		if (cached != null) {
			return Optional.of(cached);
		}
		try {
			NativeImage image = NativeImage.read(new ByteArrayInputStream(png));
			return Optional.of(register(key, "preview/bytes/" + sanitizeId(key), image));
		} catch (Exception exception) {
			HistoricalTextures.LOGGER.warn("Failed to load byte preview for {}", key, exception);
			return Optional.empty();
		}
	}

	private static CachedPreview register(String cacheKey, String idPath, NativeImage image) {
		Identifier textureId = Identifier.fromNamespaceAndPath(HistoricalTextures.MOD_ID, idPath);
		DynamicTexture dynamicTexture = new DynamicTexture(textureId::toString, image);
		Minecraft.getInstance().getTextureManager().register(textureId, dynamicTexture);
		dynamicTexture.upload();
		CachedPreview preview = new CachedPreview(textureId, image.getWidth(), image.getHeight());
		CACHE.put(cacheKey, preview);
		return preview;
	}

	public static void preload(String variantId, String assetPath) {
		get(variantId, assetPath);
	}

	public static void clear() {
		Minecraft minecraft = Minecraft.getInstance();
		for (CachedPreview preview : CACHE.values()) {
			minecraft.getTextureManager().release(preview.textureId());
		}
		CACHE.clear();
	}

	private static String sanitizeId(String variantId) {
		return variantId.replaceAll("[^a-z0-9_./-]", "_");
	}
}
