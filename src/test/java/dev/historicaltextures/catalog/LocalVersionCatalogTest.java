package dev.historicaltextures.catalog;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import java.util.zip.CRC32;

import static org.junit.jupiter.api.Assertions.*;

class LocalVersionCatalogTest {
	@TempDir Path directory;
	private static final String STONE = "minecraft:textures/block/stone.png";
	private static final String ROOT = "assets/minecraft/textures/";

	@Test
	void editionArchivesDeduplicateBytesButKeepDatesAndIdentitiesSeparate() throws Exception {
		byte[] image = png(16, 16, 0xff123456);
		archive("1.8.jar", Map.of(ROOT + "block/stone.png", image));
		archive("be-1.9.zip", Map.of());
		archive("bedrock-1.9.mcpack", Map.of("textures/blocks/stone.png", image));
		archive("Bedrock 1.10.zip", Map.of("textures/blocks/stone.png", image));
		archive("TU12.zip", Map.of(ROOT + "block/stone.png", image));
		archive("1.10.mcpack", Map.of(ROOT + "block/stone.png", image));
		var local = LocalVersionCatalog.load(directory);
		assertEquals(3, local.variants().size());
		assertEquals(4, local.releaseChoices().size());
		assertEquals(1, local.variants().stream().map(TextureVariant::assetPath).distinct().count());
		String be = local.releaseChoices().get("Bedrock 1.9").get(STONE);
		assertEquals(be, local.releaseChoices().get("Bedrock 1.10").get(STONE));
		var bedrock = local.variants().stream().filter(v -> v.id().equals(be)).findFirst().orElseThrow();
		assertEquals("1.9", bedrock.bedrockVersion());
		assertEquals("", bedrock.javaVersion());
		assertEquals(java.util.List.of(CatalogEdition.BE), bedrock.editions());
		var console = local.variants().stream().filter(v -> v.displayVersion().equals("Console TU12")).findFirst().orElseThrow();
		assertEquals("", console.javaVersion());
		assertEquals("", console.bedrockVersion());
		assertNotEquals(be, console.id());
	}

	@Test
	void resourceManagerStreamReloadKeepsLocalChoicesAndAssets() throws Exception {
		Path versions = Files.createDirectories(directory.resolve("historical_textures/versions"));
		byte[] image = png(16, 16, 0xff123456);
		try (var zip = new ZipOutputStream(Files.newOutputStream(versions.resolve("1.8.jar")))) {
			zip.putNextEntry(new ZipEntry(ROOT + "block/stone.png"));
			zip.write(image);
			zip.closeEntry();
		}
		var loader = net.fabricmc.loader.api.FabricLoader.getInstance();
		var config = loader.getClass().getDeclaredField("configDir");
		config.setAccessible(true);
		var instance = HistoricalCatalog.class.getDeclaredField("instance");
		instance.setAccessible(true);
		var resources = CatalogResources.class.getDeclaredField("localVersions");
		resources.setAccessible(true);
		Object previousConfig = config.get(loader);
		Object previousCatalog = instance.get(null);
		Object previousResources = resources.get(null);
		try {
			config.set(loader, directory);
			for (int reload = 0; reload < 2; reload++) {
				HistoricalCatalog.loadFromStream(new ByteArrayInputStream("{}".getBytes(StandardCharsets.UTF_8)));
				var catalog = HistoricalCatalog.get();
				String id = catalog.releaseChoices().get("1.8").get(STONE);
				String asset = catalog.textureVariant(id).orElseThrow().assetPath();
				try (var input = catalog.openAsset(asset); var thumbnail = CatalogResources.openAsset(asset)) {
					assertArrayEquals(image, input.readAllBytes());
					assertArrayEquals(image, thumbnail.readAllBytes());
				}
			}
		} finally {
			config.set(loader, previousConfig);
			instance.set(null, previousCatalog);
			resources.set(null, previousResources);
		}
	}

	@Test
	void exactMembershipReversionsDeduplicationAndFreshStreams() throws Exception {
		byte[] first = png(16, 16, 0xff123456);
		archive("1.8.jar", Map.of(ROOT + "block/stone.png", first, ROOT + "block/dirt.png", first));
		archive("1.8.1.zip", Map.of(ROOT + "block/stone.png", png(16, 16, 0xff654321)));
		archive("1.8.9.jar", Map.of(ROOT + "block/stone.png", first));
		archive("14w32a.jar", Map.of(ROOT + "block/stone.png", first));
		var local = LocalVersionCatalog.load(directory);
		assertEquals(3, local.variants().size());
		String id = local.releaseChoices().get("1.8").get(STONE);
		assertEquals(id, local.releaseChoices().get("1.8.9").get(STONE));
		assertEquals(id, local.releaseChoices().get("14w32a").get(STONE));
		var variant = local.variants().stream().filter(v -> v.id().equals(id)).findFirst().orElseThrow();
		assertEquals("14w32a", variant.javaVersion());
		assertEquals(variant.assetPath(), local.variants().stream().filter(v -> v.targets().contains("minecraft:textures/block/dirt.png")).findFirst().orElseThrow().assetPath());
		try (var a = local.openAsset(variant.assetPath()); var b = local.openAsset(variant.assetPath())) {
			assertNotSame(a, b);
			assertArrayEquals(first, a.readAllBytes());
			assertArrayEquals(first, b.readAllBytes());
		}
		assertNull(local.openAsset("local/../1.8.jar"));
		assertSame(local, LocalVersionCatalog.load(directory));
		archive("1.8.1.zip", Map.of(ROOT + "block/stone.png", first));
		var replaced = LocalVersionCatalog.load(directory);
		assertNotSame(local, replaced);
		assertEquals(id, replaced.releaseChoices().get("1.8.1").get(STONE));
		Files.delete(directory.resolve("1.8.jar"));
		assertFalse(LocalVersionCatalog.load(directory).releaseChoices().containsKey("1.8"));
	}

	@Test
	void classicAliasesShortAtlasAndInvalidInputs() throws Exception {
		archive("c0.30_01c.jar", Map.of("terrain.png", png(256, 128, 0xff123456)));
		archive("0.0.15a (Multiplayer Test 1).zip", Map.of("terrain.png", png(256, 128, 0xff123456)));
		archive("0.26 SURVIVAL TEST.jar", Map.of("terrain.png", png(256, 128, 0xff123456)));
		Files.writeString(directory.resolve("1.8.jar"), "bad zip");
		archive("unknown.jar", Map.of(ROOT + "block/stone.png", png(16, 16, 0xff123456)));
		Files.createSymbolicLink(directory.resolve("1.9.jar"), directory.resolve("c0.30_01c.jar"));
		Files.createDirectories(directory.resolve("nested"));
		var local = LocalVersionCatalog.load(directory);
		assertEquals(3, local.releaseChoices().size());
		assertTrue(local.releaseChoices().get("0.30_01c").containsKey(STONE));
		assertTrue(local.releaseChoices().get("0.0.15a").containsKey(STONE));
		assertTrue(local.releaseChoices().containsKey("0.26"));
		Path absent = directory.resolve("absent");
		assertTrue(LocalVersionCatalog.load(absent).variants().isEmpty());
		assertFalse(Files.exists(absent));
	}

	@Test
	void corruptArchiveDoesNotLeaveEarlierImportedTargets() throws Exception {
		byte[] png = png(16, 16, 0xff123456);
		Path file = directory.resolve("1.8.jar");
		String second = ROOT + "block/stone.png";
		try (var zip = new ZipOutputStream(Files.newOutputStream(file))) {
			for (String name : new String[]{ROOT + "block/dirt.png", second}) {
				var crc = new CRC32();
				crc.update(png);
				var entry = new ZipEntry(name);
				entry.setMethod(ZipEntry.STORED);
				entry.setSize(png.length);
				entry.setCrc(crc.getValue());
				zip.putNextEntry(entry);
				zip.write(png);
				zip.closeEntry();
			}
		}
		byte[] bytes = Files.readAllBytes(file);
		int secondOffset = 30 + (ROOT + "block/dirt.png").length() + png.length;
		bytes[secondOffset + 30 + second.length() + 10] ^= 1;
		Files.write(file, bytes);
		var local = LocalVersionCatalog.load(directory);
		assertTrue(local.variants().isEmpty());
		assertTrue(local.releaseChoices().isEmpty());
	}

	@Test
	void metadataChangesIdentityAndInvalidAssetPathsStayInMemory() throws Exception {
		byte[] png = png(16, 32, 0xff123456);
		archive("1.8.jar", Map.of(ROOT + "block/stone.png", png, ROOT + "block/stone.png.mcmeta", "{\"animation\":{}}".getBytes(StandardCharsets.UTF_8)));
		archive("1.8.1.jar", Map.of(ROOT + "block/stone.png", png, ROOT + "block/stone.png.mcmeta", "{\"animation\":{\"frametime\":2}}".getBytes(StandardCharsets.UTF_8)));
		var local = LocalVersionCatalog.load(directory);
		assertEquals(2, local.variants().size());
		assertNull(local.openAsset(null));
		assertNotEquals(local.releaseChoices().get("1.8").get(STONE), local.releaseChoices().get("1.8.1").get(STONE));
		for (String path : new String[]{"local/../1.8.jar", "/local/test.png", "local\\test.png", "local/test.png.mcmeta", directory.resolve("1.8.jar").toString()}) {
			assertNull(local.openAsset(path));
		}
	}

	@Test
	void animationAndMergeKeepBundledChoicesIndependent() throws Exception {
		byte[] metadata = "{\"animation\":{}}".getBytes(StandardCharsets.UTF_8);
		archive("1.8.jar", Map.of(ROOT + "block/stone.png", png(16, 32, 0xff123456), ROOT + "block/stone.png.mcmeta", metadata));
		archive("1.8.zip", Map.of(ROOT + "block/stone.png", png(16, 16, 0xff654321)));
		var local = LocalVersionCatalog.load(directory);
		var variant = local.variants().getFirst();
		try (var input = local.openAsset(variant.assetPath() + ".mcmeta")) {
			assertArrayEquals(metadata, input.readAllBytes());
		}
		String json = "{\"releaseChoices\":{\"1.8\":{\"minecraft:textures/block/stone.png\":\"pinned\",\"other\":\"retained\"}}}";
		var merged = HistoricalCatalog.parseStream(new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8)), local);
		assertEquals(variant.id(), merged.releaseChoices().get("1.8").get(STONE));
		assertEquals("retained", merged.releaseChoices().get("1.8").get("other"));
		try (var input = merged.openAsset(variant.assetPath())) { assertNotNull(input); }
		var bundled = HistoricalCatalog.parseStream(new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8)), LocalVersionCatalog.load(directory.resolve("missing")));
		assertEquals("pinned", bundled.releaseChoices().get("1.8").get(STONE));
		assertTrue(bundled.textureVariants().isEmpty());
	}

	private void archive(String name, Map<String, byte[]> entries) throws Exception {
		try (var zip = new ZipOutputStream(Files.newOutputStream(directory.resolve(name)))) {
			for (var entry : entries.entrySet()) {
				zip.putNextEntry(new ZipEntry(entry.getKey()));
				zip.write(entry.getValue());
				zip.closeEntry();
			}
		}
	}

	private byte[] png(int width, int height, int color) throws Exception {
		var image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) image.setRGB(x, y, color);
		var output = new ByteArrayOutputStream();
		ImageIO.write(image, "png", output);
		return output.toByteArray();
	}
}
