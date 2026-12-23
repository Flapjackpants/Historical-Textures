package dev.historicaltextures.gametest;

import dev.historicaltextures.GamePaths;
import dev.historicaltextures.catalog.HistoricalCatalog;
import dev.historicaltextures.catalog.HistoricalVersion;
import dev.historicaltextures.config.BuiltInPresets;
import dev.historicaltextures.config.ModConfig;
import dev.historicaltextures.config.Preset;
import dev.historicaltextures.pack.OverlayPackManager;
import dev.historicaltextures.pack.PresetPackExporter;
import dev.historicaltextures.pack.PresetPackImporter;
import com.google.gson.JsonParser;

import javax.imageio.ImageIO;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.ZipFile;

final class PresetPackExportTest {
	static void run() throws IOException {
		Preset active = ModConfig.get().snapshot("Active");
		Map<String, byte[]> overlay = snapshot(OverlayPackManager.overlayDirectory());
		Map<String, byte[]> config = snapshot(GamePaths.configFile());
		var enabled = java.util.List.copyOf(net.minecraft.client.Minecraft.getInstance().options.resourcePacks);
		Path root = Files.createTempDirectory("ht-export-test-").toRealPath();
		try {
			Preset console = BuiltInPresets.resolve(HistoricalCatalog.get(), HistoricalVersion.parseBuild("Console TU12").orElseThrow());
			require(console.textureChoices().size() == 9, "resolved Console fixture has nine targets");
			require(!console.textureChoices().equals(active.textureChoices()), "selected differs from active");
			Path packs = Files.createDirectory(root.resolve("packs"));
			String icon = "minecraft:textures/gui/pack.png";
			var historical = BuiltInPresets.resolve(HistoricalCatalog.get(), HistoricalVersion.parse("1.8.9").orElseThrow());
			var iconOnly = new Preset("Icon", Map.of(icon, historical.textureChoices().get(icon)), Map.of(), false, false);
			var iconPack = PresetPackExporter.export(iconOnly, packs);
			try (ZipFile zip = new ZipFile(iconPack.file().toFile())) {
				require(Arrays.equals(zip.getInputStream(zip.getEntry("pack.png")).readAllBytes(),
						zip.getInputStream(zip.getEntry("assets/minecraft/textures/gui/pack.png")).readAllBytes()), "pack icon");
			}
			require(PresetPackImporter.read(iconPack.file(), HistoricalCatalog.get()).textureChoices().equals(iconOnly.textureChoices()), "pack icon round trip");
			var first = PresetPackExporter.export(console, packs);
			var imported = PresetPackImporter.read(first.file(), HistoricalCatalog.get());
			require(imported.textureChoices().equals(console.textureChoices()) && imported.skipped() == 0, "nine Console choices round trip with sidecars");
			require(first.texturesWritten() == 9 && first.skipped() == 0, "Console counts");
			byte[] originalZip = Files.readAllBytes(first.file());
			try (ZipFile zip = new ZipFile(first.file().toFile())) {
				require(JsonParser.parseString(new String(zip.getInputStream(zip.getEntry("pack.mcmeta")).readAllBytes(), java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonObject("pack").get("pack_format").getAsInt() == 97, "pack metadata");
				for (int face = 0; face < 6; face++) {
					try (var input = zip.getInputStream(zip.getEntry("assets/minecraft/textures/gui/title/background/panorama_" + face + ".png"))) {
						var image = ImageIO.read(input);
						require(image.getWidth() == 16 && image.getRGB(0, 0) == 0xff48a0d0 + face * 256, "panorama pixels " + face);
					}
				}
				for (var choice : console.textureChoices().entrySet()) {
					var variant = HistoricalCatalog.get().textureVariant(choice.getValue()).orElseThrow();
					try (var metadata = HistoricalCatalog.get().openAsset(variant.assetPath() + ".mcmeta")) {
						if (metadata != null) require(Arrays.equals(metadata.readAllBytes(), zip.getInputStream(zip.getEntry("assets/minecraft/" + choice.getKey().substring(10) + ".mcmeta")).readAllBytes()), "GUI sidecar");
					}
				}
				require(zip.stream().allMatch(e -> e.getName().equals("pack.mcmeta") || e.getName().startsWith("assets/minecraft/textures/")), "texture-only root entries");
			}
			var second = PresetPackExporter.export(console, packs);
			require(!first.file().equals(second.file()) && Arrays.equals(originalZip, Files.readAllBytes(first.file())), "repeated names preserve ZIP");
			Path reserved = Files.createSymbolicLink(packs.resolve("Historical-Linked.zip"), first.file());
			var linked = PresetPackExporter.export(new Preset("Linked", console.textureChoices(), Map.of(), true, false), packs);
			require(Files.isSymbolicLink(reserved) && !linked.file().equals(reserved) && Arrays.equals(originalZip, Files.readAllBytes(first.file())), "filename link never overwritten");
			Map<String, String> choices = new HashMap<>(console.textureChoices());
			choices.put("minecraft:textures/entity/villager/villager.png", "stale");
			for (String target : java.util.List.of("/textures/block/stone.png", "minecraft:../../escape.png", "foreign:textures/block/stone.png", "minecraft:sounds/escape.png", "textures/../escape.png", "textures//escape.png", "textures\\escape.png")) choices.put(target, HistoricalCatalog.CURRENT_VARIANT_ID);
			choices.put("minecraft:textures/block/stone.png", HistoricalCatalog.CURRENT_VARIANT_ID);
			Preset custom = new Preset("../../CON: bad\\name" + "x".repeat(300), choices, Map.of("minecraft:test", java.util.List.of("stale")), !active.hideVillagerHood(), false);
			var mixed = PresetPackExporter.export(custom, packs);
			var mixedImport = PresetPackImporter.read(mixed.file(), HistoricalCatalog.get());
			require(mixedImport.textureChoices().size() == 10 && mixedImport.textureChoices().entrySet().containsAll(console.textureChoices().entrySet()) && mixedImport.skipped() == 0, "mixed Current and historical round trip");
			String currentTarget = "minecraft:textures/entity/villager/profession/farmer.png";
			var currentPack = PresetPackExporter.export(new Preset("Current", Map.of(currentTarget, HistoricalCatalog.CURRENT_VARIANT_ID), Map.of(), true, false), packs);
			var currentImport = java.util.concurrent.CompletableFuture.supplyAsync(() -> {
				try { return PresetPackImporter.read(currentPack.file(), HistoricalCatalog.get()); }
				catch (IOException exception) { throw new java.io.UncheckedIOException(exception); }
			}).join();
			require(currentImport.textureChoices().equals(Map.of(currentTarget, HistoricalCatalog.CURRENT_VARIANT_ID)) && currentImport.skipped() == 0, "verified Current with authoritative metadata off thread");
			Path foreign = Files.createDirectories(root.resolve("foreign/assets/minecraft/textures/entity/villager/profession"));
			var foreignImage = new java.awt.image.BufferedImage(64, 64, java.awt.image.BufferedImage.TYPE_INT_ARGB);
			foreignImage.setRGB(0, 0, 0xff010203);
			ImageIO.write(foreignImage, "png", foreign.resolve("farmer.png").toFile());
			var foreignImport = PresetPackImporter.read(root.resolve("foreign"), HistoricalCatalog.get());
			require(foreignImport.textureChoices().isEmpty() && foreignImport.skipped() == 1, "foreign Current-path art rejected");
			require(mixed.texturesWritten() == 10 && mixed.skipped() == 8, "valid, Current and stale counts");
			require(mixed.file().getParent().equals(packs) && mixed.file().getFileName().toString().matches("[A-Za-z0-9_-]{1,100}\\.zip"), "safe capped filename");
			try (ZipFile zip = new ZipFile(mixed.file().toFile())) {
				require(zip.getEntry("assets/minecraft/textures/block/stone.png") != null, "Current exported");
				require(zip.stream().noneMatch(e -> e.getName().contains("villager/") || e.getName().contains("..") || e.getName().contains("sounds")), "stale villager does not blank layers");
			}
			long before;
			try (var paths = Files.list(packs)) { before = paths.count(); }
			expectFailure(new Preset("Empty", Map.of(), Map.of(), true, false), packs);
			expectFailure(new Preset("Stale", Map.of("minecraft:textures/block/stone.png", "stale"), Map.of(), true, false), packs);
			try (var paths = Files.list(packs)) { require(paths.count() == before, "empty and stale cleanup"); }
			Path blocked = Files.writeString(root.resolve("blocked"), "untouched");
			expectFailure(console, blocked);
			require(Files.readString(blocked).equals("untouched"), "inaccessible destination preserved");
			Path link = Files.createSymbolicLink(root.resolve("link"), packs);
			expectFailure(console, link);
			Path ancestor = Files.createDirectory(root.resolve("ancestor"));
			Files.createSymbolicLink(ancestor.resolve("link"), packs);
			expectFailure(console, ancestor.resolve("link/child"));
			require(!Files.exists(packs.resolve("child")), "symlink ancestor rejected");
			var permissions = Files.getPosixFilePermissions(packs);
			try {
				Files.setPosixFilePermissions(packs, java.nio.file.attribute.PosixFilePermissions.fromString("r-x------"));
				expectFailure(console, packs);
			} finally {
				Files.setPosixFilePermissions(packs, permissions);
			}
			runLegacy(packs);
			require(active.equals(ModConfig.get().snapshot("Active")), "live config unchanged");
			require(equal(snapshot(OverlayPackManager.overlayDirectory()), overlay), "live overlay unchanged");
			require(equal(snapshot(GamePaths.configFile()), config), "saved config unchanged");
			require(enabled.equals(net.minecraft.client.Minecraft.getInstance().options.resourcePacks), "enabled packs unchanged");
			System.out.println("PresetPackExportTest PASS: Console=9/0, mixed=10/8; isolation and cleanup verified");
		} finally {
			try (var paths = Files.walk(root)) {
				for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) Files.delete(path);
			}
		}
	}

	private static void runLegacy(Path packs) throws IOException {
		String villager = "minecraft:textures/entity/villager/villager.png";
		String farmer = "minecraft:textures/entity/villager/profession/farmer.png";
		Path fixture = net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("historical_textures/versions/1.21.11");
		Files.createDirectory(fixture);
		try {
			for (String target : java.util.List.of(villager, farmer)) {
				Path file = fixture.resolve("textures/" + target.substring("minecraft:textures/".length()));
				Files.createDirectories(file.getParent());
				try (var output = Files.newOutputStream(file, java.nio.file.StandardOpenOption.CREATE_NEW)) {
					var image = new java.awt.image.BufferedImage(64, 64, java.awt.image.BufferedImage.TYPE_INT_ARGB);
					for (int y = 0; y < 64; y++) for (int x = 0; x < 64; x++) image.setRGB(x, y, 0xff48a0d0);
					ImageIO.write(image, "png", output);
				}
			}
			HistoricalCatalog.reload();
			var resolved = BuiltInPresets.resolve(HistoricalCatalog.get(), HistoricalVersion.parseBuild("1.21.11").orElseThrow());
			var singleLayer = BuiltInPresets.resolve(HistoricalCatalog.get(), HistoricalVersion.parseBuild("1.13.2").orElseThrow());
			var baby = dev.historicaltextures.catalog.LegacyBabies.entries().stream().filter(e -> e.adultTexture().equals(villager)).findFirst().orElseThrow();
			var currentBaby = PresetPackExporter.export(new Preset("Current baby", Map.of(baby.babyTexture(), HistoricalCatalog.CURRENT_VARIANT_ID), Map.of(), false, false), packs);
			require(PresetPackImporter.read(currentBaby.file(), HistoricalCatalog.get()).textureChoices().equals(Map.of(baby.babyTexture(), HistoricalCatalog.CURRENT_VARIANT_ID)), "Current baby candidate remains available");
			var blankBaby = dev.historicaltextures.catalog.LegacyBabies.entries().stream().filter(e -> e.adultTexture().equals("minecraft:textures/entity/villager/type/plains.png")).findFirst().orElseThrow();
			Map<String, String> choices = Map.of(villager, resolved.textureChoices().get(villager), farmer, resolved.textureChoices().get(farmer), baby.babyTexture(), dev.historicaltextures.catalog.LegacyBabies.VARIANT_ID);
			for (boolean hide : java.util.List.of(false, true)) {
				var exported = PresetPackExporter.export(new Preset("Hood", choices, Map.of(), hide, false), packs);
				var imported = PresetPackImporter.read(exported.file(), HistoricalCatalog.get());
				require(imported.textureChoices().equals(choices) && imported.hideVillagerHood() == hide && imported.skipped() == 0, "three legacy choices and hood round trip " + hide);
				require(exported.texturesWritten() == 3 && exported.skipped() == 0, "legacy selections exclude support layers");
				try (ZipFile zip = new ZipFile(exported.file().toFile())) {
					for (String target : java.util.List.of(villager, farmer, baby.babyTexture())) {
						try (var input = zip.getInputStream(zip.getEntry("assets/minecraft/" + target.substring(10)))) {
							var image = ImageIO.read(input);
							require(image.getRGB(1, 1) == 0xff48a0d0 && image.getRGB(33, 1) == (hide ? 0 : 0xff48a0d0), "chosen hood and adult pixels " + target);
						}
					}
					require((zip.getEntry("assets/minecraft/" + farmer.substring(10) + ".mcmeta") != null) == hide, "chosen hood metadata");
					require(zip.getEntry("assets/minecraft/optifine/cem/" + baby.emfModel() + ".jem") != null, "required baby model");
					require(zip.getEntry("assets/minecraft/textures/entity/villager/type/plains.png") == null, "modern villager retains biome layer");
				}
				var withBlank = new HashMap<>(choices);
				withBlank.put(villager, singleLayer.textureChoices().get(villager));
				withBlank.put(blankBaby.babyTexture(), dev.historicaltextures.catalog.LegacyBabies.VARIANT_ID);
				var blankExport = PresetPackExporter.export(new Preset("Blank baby", withBlank, Map.of(), hide, false), packs);
				try (ZipFile zip = new ZipFile(blankExport.file().toFile())) {
					require(zip.getEntry("assets/minecraft/textures/entity/villager/type/plains.png") != null, "single-layer villager blanks biome layer");
				}
				var blankImport = PresetPackImporter.read(blankExport.file(), HistoricalCatalog.get());
				require(blankImport.textureChoices().equals(withBlank) && blankImport.hideVillagerHood() == hide && blankImport.skipped() == 0, "blank legacy type baby round trip " + hide);
			}
		} finally {
			try (var paths = Files.walk(fixture)) {
				for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) Files.delete(path);
			}
			HistoricalCatalog.reload();
		}
	}

	private static void expectFailure(Preset preset, Path root) throws IOException {
		try { PresetPackExporter.export(preset, root); }
		catch (IOException expected) { require(expected.getMessage() != null && !expected.getMessage().isBlank(), "meaningful failure"); return; }
		throw new AssertionError("Expected export failure: " + preset.name());
	}

	private static Map<String, byte[]> snapshot(Path root) throws IOException {
		Map<String, byte[]> files = new HashMap<>();
		if (Files.isRegularFile(root)) files.put("file", Files.readAllBytes(root));
		else if (Files.exists(root)) try (var paths = Files.walk(root)) {
			for (Path file : paths.filter(Files::isRegularFile).toList()) files.put(root.relativize(file).toString(), Files.readAllBytes(file));
		}
		return files;
	}

	private static boolean equal(Map<String, byte[]> left, Map<String, byte[]> right) {
		return left.keySet().equals(right.keySet()) && left.keySet().stream().allMatch(key -> Arrays.equals(left.get(key), right.get(key)));
	}

	private static void require(boolean condition, String message) {
		if (!condition) throw new AssertionError("Preset export: " + message);
	}
}
