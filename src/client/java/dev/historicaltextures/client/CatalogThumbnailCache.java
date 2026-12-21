package dev.historicaltextures.client;

import com.mojang.blaze3d.platform.NativeImage;
import dev.historicaltextures.HistoricalTextures;
import dev.historicaltextures.catalog.CatalogResources;
import dev.historicaltextures.catalog.HistoricalCatalog;
import dev.historicaltextures.catalog.LegacyModels;
import dev.historicaltextures.catalog.TextureTarget;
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
import java.util.Map;
import java.util.Optional;

public final class CatalogThumbnailCache {
	private static final Map<String, CachedPreview> CACHE = new HashMap<>();
	private record BlockKey(TextureTarget target, Map<String, String> choices) {}
	private static final Map<BlockKey, Optional<CachedPreview>> BLOCKS = new HashMap<>();
	private static int nextBlockId;

	private CatalogThumbnailCache() {
	}

	public record CachedPreview(Identifier textureId, int width, int height, BlockPreview block) {}

	public static Optional<CachedPreview> getBlock(TextureTarget target, Map<String, String> choices) {
		if (target.registryId() == null) return Optional.empty();
		var key = new BlockKey(target, Map.copyOf(choices));
		var existing = BLOCKS.get(key);
		if (existing != null && existing.isPresent() && existing.get().block().sharedFacesChanged(target)) {
			var id = existing.get().textureId();
			Minecraft.getInstance().getTextureManager().release(id);
			CACHE.remove(id.getPath());
			BLOCKS.remove(key);
		}
		return BLOCKS.computeIfAbsent(key, ignored -> {
			try {
				var built = BlockPreview.build(target, choices);
				if (built == null) return Optional.empty();
				String id = "preview/block/" + nextBlockId++;
				return Optional.of(register(id, id, built.image(), built.model()));
			} catch (IOException | RuntimeException exception) {
				HistoricalTextures.LOGGER.debug("Could not preview block {}", target.registryId(), exception);
				return Optional.empty();
			}
		});
	}

	static NativeImage face(String path, String id) throws IOException {
		if (id == null) {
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
			if (!variant.targets().contains(path)) throw new IOException("Wrong sprite for " + path);
			try (var stream = HistoricalCatalog.get().openAsset(variant.assetPath())) {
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
		return register(cacheKey, idPath, image, null);
	}

	private static CachedPreview register(String cacheKey, String idPath, NativeImage image, BlockPreview block) {
		Identifier textureId = Identifier.fromNamespaceAndPath(HistoricalTextures.MOD_ID, idPath);
		DynamicTexture dynamicTexture = new DynamicTexture(textureId::toString, image);
		Minecraft.getInstance().getTextureManager().register(textureId, dynamicTexture);
		dynamicTexture.upload();
		CachedPreview preview = new CachedPreview(textureId, image.getWidth(), image.getHeight(), block);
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
		BLOCKS.clear();
	}

	private static String sanitizeId(String variantId) {
		return variantId.replaceAll("[^a-z0-9_./-]", "_");
	}
}
