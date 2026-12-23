package dev.historicaltextures.pack;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.NativeImage;
import dev.historicaltextures.GamePaths;
import dev.historicaltextures.HistoricalTextures;
import dev.historicaltextures.catalog.HistoricalCatalog;
import dev.historicaltextures.catalog.LegacyBabies;
import dev.historicaltextures.catalog.LegacyChest;
import dev.historicaltextures.catalog.LegacyModels;
import dev.historicaltextures.catalog.LegacyTextureFixes;
import dev.historicaltextures.catalog.SoundVariant;
import dev.historicaltextures.catalog.TextureVariant;
import dev.historicaltextures.config.ModConfig;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

public final class OverlayPackManager {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final int PACK_FORMAT_MAJOR = SharedConstants.RESOURCE_PACK_FORMAT_MAJOR;
	private static final int PACK_FORMAT_MINOR = SharedConstants.RESOURCE_PACK_FORMAT_MINOR;
	public static final String VILLAGER_PROFESSION_PREFIX = "textures/entity/villager/profession/";
	static final String VILLAGER_TEXTURE_PREFIX = "textures/entity/villager/";

	private OverlayPackManager() {
	}

	public static Path overlayDirectory() {
		return GamePaths.overlayDirectory();
	}

	public static boolean packExists() {
		return Files.isRegularFile(overlayDirectory().resolve("pack.mcmeta"));
	}

	public static ApplyResult applyChoices(boolean reloadResources) {
		try {
			ApplyResult result = generateOverlayPack();
			enableOverlayPack();
			if (reloadResources) {
				Minecraft minecraft = Minecraft.getInstance();
				if (minecraft != null) {
					minecraft.reloadResourcePacks()
							.exceptionally(error -> {
								HistoricalTextures.LOGGER.error("Resource reload failed after applying overlay", error);
								return null;
							});
				}
			}
			if (result.hadChoices()) {
				if (result.texturesWritten() == 0 && result.soundsWritten() == 0) {
					HistoricalTextures.LOGGER.error(
							"Overlay pack generated but no assets were written. Rebuild the mod with './gradlew :wiki-indexer:run build'."
					);
				} else {
					HistoricalTextures.LOGGER.info(
							"Applied {} texture(s) and {} sound(s); skipped {} (missing variant or asset)",
							result.texturesWritten(),
							result.soundsWritten(),
							result.skipped()
					);
				}
			}
			return result;
		} catch (IOException exception) {
			HistoricalTextures.LOGGER.error("Failed to apply overlay pack", exception);
			return ApplyResult.failed();
		}
	}

	private static void enableOverlayPack() {
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft == null) {
			return;
		}
		var repository = minecraft.getResourcePackRepository();
		var options = minecraft.options;
		repository.reload();

		List<String> enabledPacks = new ArrayList<>(options.resourcePacks);
		enabledPacks.remove(OverlayResourcePackProvider.PACK_ID);

		if (packExists()) {
			if (!repository.isAvailable(OverlayResourcePackProvider.PACK_ID)) {
				HistoricalTextures.LOGGER.error(
						"Overlay pack exists on disk at {} but is not registered. Check mixin / pack.mcmeta.",
						overlayDirectory().toAbsolutePath()
				);
				return;
			}
			var pack = repository.getPack(OverlayResourcePackProvider.PACK_ID);
			if (pack != null && !pack.getCompatibility().isCompatible()) {
				HistoricalTextures.LOGGER.error(
						"Overlay pack is incompatible ({}). Update pack.mcmeta format.",
						pack.getCompatibility()
				);
				return;
			}
			// Last in the list wins over earlier packs when Minecraft merges resources.
			enabledPacks.add(OverlayResourcePackProvider.PACK_ID);
			HistoricalTextures.LOGGER.info(
					"Overlay pack enabled at {} (compatibility={})",
					overlayDirectory().toAbsolutePath(),
					pack != null ? pack.getCompatibility() : "unknown"
			);
		}

		options.resourcePacks.clear();
		options.resourcePacks.addAll(enabledPacks);
		options.loadSelectedResourcePacks(repository);
	}

	public static ApplyResult generateOverlayPack() throws IOException {
		Path root = overlayDirectory();
		ModConfig config = ModConfig.get();
		HistoricalCatalog catalog = HistoricalCatalog.get();

		deleteRecursive(root);
		if (config.textureChoices().isEmpty() && config.soundChoices().isEmpty()) {
			return ApplyResult.empty();
		}
		return writePack(root, config, catalog, true);
	}

	static ApplyResult writePack(Path root, ModConfig config, HistoricalCatalog catalog, boolean includeSounds) throws IOException {
		Files.createDirectories(root.resolve("assets/minecraft/textures"));
		if (includeSounds) Files.createDirectories(root.resolve("assets/minecraft/sounds"));

		int texturesWritten = 0;
		int skipped = 0;
		Map<String, String> writtenChoices = new java.util.HashMap<>();
		for (Map.Entry<String, String> entry : config.textureChoices().entrySet()) {
			String target = entry.getKey();
			String variantId = entry.getValue();
			if (normalizeTargetPath(target).isEmpty()) {
				skipped++;
				continue;
			}
			boolean written;
			if (HistoricalCatalog.CURRENT_VARIANT_ID.equals(variantId)) {
				written = copyBuiltInTexture(root, target);
			} else if (LegacyBabies.VARIANT_ID.equals(variantId)) {
				var baby = LegacyBabies.forBabyTexture(target);
				written = baby.isPresent() && LegacyBabyResolver.write(root, baby.get(), config, catalog);
			} else {
				var optionalVariant = catalog.textureVariant(variantId);
				if (optionalVariant.isEmpty()) {
					HistoricalTextures.LOGGER.warn("Unknown texture variant id {} for target {}", variantId, target);
					skipped++;
					continue;
				}
				if (!optionalVariant.get().targets().contains(target)) {
					HistoricalTextures.LOGGER.warn(
							"Variant {} no longer targets {}; skipping stale choice",
							variantId,
							target
					);
					skipped++;
					continue;
				}
				written = copyTextureVariant(root, optionalVariant.get(), target, config.hideVillagerHood(), catalog);
			}
			if (written) {
				// Keep the validated GUI texture for preset round trips. Minecraft's
				// pack browser also needs the selected icon at the pack root.
				if (target.equals("minecraft:textures/gui/pack.png")) {
					Files.copy(root.resolve("assets/minecraft/textures/gui/pack.png"), root.resolve("pack.png"));
				}
				texturesWritten++;
				writtenChoices.put(target, variantId);
			} else {
				skipped++;
			}
		}

		if (writtenChoices.keySet().containsAll(LegacyChest.TARGETS)) {
			LegacyChestPack.write(root.resolve("assets/minecraft"));
		}
		for (String relative : LegacyTextureFixes.layersToBlank(writtenChoices, catalog)) {
			Path destination = root.resolve("assets/minecraft").resolve(relative);
			Files.createDirectories(destination.getParent());
			try (NativeImage image = new NativeImage(64, 64, true)) {
				image.fillRect(0, 0, 64, 64, 0);
				image.writeToFile(destination);
			}
			if (includeSounds) texturesWritten++;
		}

		JsonObject soundsJson = includeSounds ? buildSoundsJson(root, catalog, config) : new JsonObject();
		int soundsWritten = soundsJson.size();
		if (soundsWritten > 0) {
			Path soundsPath = root.resolve("assets/minecraft/sounds.json");
			Files.createDirectories(soundsPath.getParent());
			Files.writeString(soundsPath, GSON.toJson(soundsJson));
		}

		JsonObject packMeta = new JsonObject();
		JsonObject pack = new JsonObject();
		pack.addProperty("description", "Historical Textures overlay");
		pack.addProperty("pack_format", PACK_FORMAT_MAJOR);
		pack.add("min_format", packFormat());
		pack.add("max_format", packFormat());
		packMeta.add("pack", pack);
		Files.writeString(root.resolve("pack.mcmeta"), GSON.toJson(packMeta));

		return new ApplyResult(true, texturesWritten, soundsWritten, skipped);
	}

	private static JsonArray packFormat() {
		JsonArray format = new JsonArray();
		format.add(PACK_FORMAT_MAJOR);
		format.add(PACK_FORMAT_MINOR);
		return format;
	}

	private static boolean copyTextureVariant(Path root, TextureVariant variant, String targetPath, boolean hideHood, HistoricalCatalog catalog) throws IOException {
		String relative = normalizeTargetPath(targetPath);
		if (relative.isEmpty()) {
			HistoricalTextures.LOGGER.warn("Invalid texture target path: {}", targetPath);
			return false;
		}
		Path destination = root.resolve("assets/minecraft").resolve(relative);

		try (InputStream input = catalog.openAsset(variant.assetPath())) {
			if (input == null) {
				HistoricalTextures.LOGGER.warn("Missing catalog asset {} for variant {}", variant.assetPath(), variant.id());
				return false;
			}
			copyTo(input, destination);
			try (InputStream metadata = catalog.openMetadata(variant)) {
				if (metadata != null) copyTo(metadata, destination.resolveSibling(destination.getFileName() + ".mcmeta"));
			}
			HistoricalTextures.LOGGER.debug("Wrote overlay texture {}", destination.toAbsolutePath());
			writeLegacyFiles(root, variant, targetPath);
			writeVillagerHoodMcmeta(destination, relative, hideHood);
			if (hideHood && isVillagerHoodTarget(relative)) {
				clearVillagerHoodPixels(destination);
			}
			if (LegacyTextureFixes.isCakeSideTarget(relative)) {
				shiftLegacyCakeArt(destination);
			}
			return true;
		}
	}

	private static boolean copyBuiltInTexture(Path root, String targetPath) throws IOException {
		String relative = normalizeTargetPath(targetPath);
		if (relative.isEmpty()) {
			HistoricalTextures.LOGGER.warn("Invalid texture target path: {}", targetPath);
			return false;
		}
		Identifier resourceId;
		try {
			resourceId = Identifier.parse(targetPath);
		} catch (RuntimeException exception) {
			HistoricalTextures.LOGGER.warn("Invalid built-in texture id {}", targetPath);
			return false;
		}
		var resources = Minecraft.getInstance().getVanillaPackResources().fullResources();
		var supplier = resources.getResource(PackType.CLIENT_RESOURCES, resourceId);
		if (supplier == null) {
			HistoricalTextures.LOGGER.warn("Missing built-in texture {} for target {}", resourceId, targetPath);
			return false;
		}
		Path destination = root.resolve("assets/minecraft").resolve(relative);
		try (InputStream input = supplier.get()) {
			if (input == null) {
				HistoricalTextures.LOGGER.warn("Missing built-in texture stream {} for target {}", resourceId, targetPath);
				return false;
			}
			copyTo(input, destination);
		}
		HistoricalTextures.LOGGER.debug("Wrote built-in overlay texture {}", destination.toAbsolutePath());
		Identifier mcmetaId = Identifier.fromNamespaceAndPath(
				resourceId.getNamespace(),
				resourceId.getPath() + ".mcmeta"
		);
		var mcmetaSupplier = resources.getResource(PackType.CLIENT_RESOURCES, mcmetaId);
		if (mcmetaSupplier != null) {
			try (InputStream input = mcmetaSupplier.get()) {
				if (input != null) {
					Path mcmeta = destination.resolveSibling(destination.getFileName() + ".mcmeta");
					Files.copy(input, mcmeta, StandardCopyOption.REPLACE_EXISTING);
					HistoricalTextures.LOGGER.debug("Wrote built-in overlay mcmeta {}", mcmeta.toAbsolutePath());
				}
			}
		}
		return true;
	}

	public static boolean isVillagerHoodTarget(String relative) {
		return relative != null
				&& (relative.startsWith(VILLAGER_PROFESSION_PREFIX)
						|| relative.equals("textures/entity/villager/villager.png"));
	}

	public static boolean clearVillagerHood(NativeImage image) {
		if (image.getWidth() != 64 || image.getHeight() != 64) {
			return false;
		}
		image.fillRect(32, 0, 32, 18, 0);
		image.fillRect(30, 47, 34, 17, 0);
		return true;
	}

	static void clearVillagerHoodPixels(Path png) throws IOException {
		try (InputStream input = Files.newInputStream(png);
				NativeImage image = NativeImage.read(input)) {
			if (!clearVillagerHood(image)) {
				HistoricalTextures.LOGGER.debug(
						"Skipping villager hood pixel cleanup for non-64x64 texture {}",
						png.toAbsolutePath()
				);
				return;
			}
			image.writeToFile(png);
			HistoricalTextures.LOGGER.debug("Cleared villager hood pixels {}", png.toAbsolutePath());
		}
	}

	private static void shiftLegacyCakeArt(Path png) throws IOException {
		try (InputStream input = Files.newInputStream(png);
				NativeImage image = NativeImage.read(input)) {
			int width = image.getWidth();
			int height = image.getHeight();
			int[] pixels = new int[width * height];
			for (int y = 0; y < height; y++) {
				for (int x = 0; x < width; x++) {
					pixels[y * width + x] = image.getPixel(x, y);
				}
			}
			if (!LegacyTextureFixes.shiftTopHalfDown(pixels, width, height)) {
				return;
			}
			for (int y = 0; y < height; y++) {
				for (int x = 0; x < width; x++) {
					image.setPixel(x, y, pixels[y * width + x]);
				}
			}
			image.writeToFile(png);
			HistoricalTextures.LOGGER.debug("Shifted legacy cake art {}", png.toAbsolutePath());
		}
	}

	private static void writeVillagerHoodMcmeta(Path destination, String relative, boolean hideHood) throws IOException {
		if (!hideHood || !relative.startsWith(VILLAGER_PROFESSION_PREFIX)) {
			return;
		}
		JsonObject villager = new JsonObject();
		JsonObject hat = new JsonObject();
		hat.addProperty("hat", "full");
		villager.add("villager", hat);
		Path mcmeta = destination.resolveSibling(destination.getFileName() + ".mcmeta");
		Files.writeString(mcmeta, GSON.toJson(villager));
		HistoricalTextures.LOGGER.debug("Wrote villager hood mcmeta {}", mcmeta.toAbsolutePath());
	}

	private static void writeLegacyFiles(Path root, TextureVariant variant, String targetPath) throws IOException {
		for (Map.Entry<String, String> entry : LegacyModels.filesFor(targetPath, variant.id()).entrySet()) {
			String dest = entry.getKey();
			if (!LegacyModels.isSafeDest(dest)) {
				HistoricalTextures.LOGGER.warn("Unsafe legacy model path {} for variant {}", dest, variant.id());
				continue;
			}
			Path destination = root.resolve("assets/minecraft").resolve(dest);
			try (InputStream input = LegacyModels.open(entry.getValue())) {
				if (input == null) {
					HistoricalTextures.LOGGER.warn(
							"Missing legacy model {} for variant {}",
							entry.getValue(),
							variant.id()
					);
					continue;
				}
				copyTo(input, destination);
				HistoricalTextures.LOGGER.debug("Wrote legacy model {}", destination.toAbsolutePath());
			}
		}
	}

	private static JsonObject buildSoundsJson(Path root, HistoricalCatalog catalog, ModConfig config) throws IOException {
		JsonObject soundRoot = new JsonObject();
		for (Map.Entry<String, List<String>> entry : config.soundChoices().entrySet()) {
			List<String> relativePaths = new ArrayList<>();
			for (String variantId : entry.getValue()) {
				SoundVariant variant = catalog.soundVariant(variantId).orElse(null);
				if (variant == null || !variant.soundEvent().equals(entry.getKey()) || !variantId.matches("[a-z0-9_.-]+")) {
					continue;
				}
				String relativePath = "historical_textures/" + variantId;
				try (InputStream input = catalog.openAsset(variant.assetPath())) {
					if (input == null) {
						HistoricalTextures.LOGGER.warn("Missing catalog sound asset {} for variant {}", variant.assetPath(), variant.id());
						continue;
					}
					copyTo(input, root.resolve("assets/minecraft/sounds/" + relativePath + ".ogg"));
					relativePaths.add(relativePath);
				}
			}
			if (relativePaths.isEmpty()) {
				continue;
			}

			JsonObject eventObject = new JsonObject();
			eventObject.addProperty("replace", true);
			JsonArray sounds = new JsonArray();
			relativePaths.forEach(sounds::add);
			eventObject.add("sounds", sounds);
			soundRoot.add(entry.getKey(), eventObject);
		}
		return soundRoot;
	}

	private static String normalizeTargetPath(String targetPath) {
		if (targetPath == null || targetPath.isBlank()) {
			return "";
		}
		String relative = targetPath;
		if (relative.startsWith("minecraft:")) {
			relative = relative.substring("minecraft:".length());
		}
		if (!relative.matches("textures/[a-z0-9_./-]+\\.png")) {
			return "";
		}
		for (String part : relative.split("/", -1)) {
			if (part.isEmpty() || part.equals(".") || part.equals("..")) return "";
		}
		return relative;
	}

	private static void copyTo(InputStream input, Path destination) throws IOException {
		Files.createDirectories(destination.getParent());
		Files.copy(input, destination, StandardCopyOption.REPLACE_EXISTING);
	}

	private static void deleteRecursive(Path path) throws IOException {
		if (!Files.exists(path)) {
			return;
		}
		try (var walk = Files.walk(path)) {
			walk.sorted(Comparator.reverseOrder()).forEach(p -> {
				try {
					Files.deleteIfExists(p);
				} catch (IOException exception) {
					HistoricalTextures.LOGGER.warn("Could not delete {}", p, exception);
				}
			});
		}
	}

	public record ApplyResult(boolean hadChoices, int texturesWritten, int soundsWritten, int skipped) {
		public static ApplyResult empty() {
			return new ApplyResult(false, 0, 0, 0);
		}

		public static ApplyResult failed() {
			return empty();
		}
	}
}
