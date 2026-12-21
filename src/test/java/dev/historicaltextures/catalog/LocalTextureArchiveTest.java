package dev.historicaltextures.catalog;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.*;

class LocalTextureArchiveTest {
	@TempDir Path directory;
	private static final String ROOT = "assets/minecraft/textures/";

	@Test
	void bundledIndexesContainModernTargetsAndLegacyMappings() throws Exception {
		var reader = LocalTextureArchive.bundled();
		var result = read(reader, "1.5", Map.of("textures/blocks/stone.png", png(16, 16, 0xff123456)));
		assertTrue(result.containsKey("minecraft:textures/block/stone.png"));
		assertNotNull(getClass().getResource("/assets/historical_textures/catalog/legacy-paths.txt"));
		try (var input = getClass().getResourceAsStream("/assets/historical_textures/catalog/modern-targets.txt")) {
			String targets = new String(input.readAllBytes(), StandardCharsets.UTF_8);
			assertTrue(targets.contains("block/stone\n"));
			assertTrue(targets.contains("item/apple\n"));
			assertTrue(targets.contains("entity/creeper/creeper\n"));
			assertEquals(targets.lines().sorted().distinct().toList(), targets.lines().toList());
		}
	}

	@Test
	void java15KeepsTheOriginalMeaningOfReusedSpriteNames() throws Exception {
		var reader = LocalTextureArchive.bundled();
		var first = png(16, 16, 0xff123456);
		var second = png(16, 16, 0xff654321);
		var result = read(reader, "1.5.2", Map.of("textures/blocks/stonebrick.png", first,
				"textures/blocks/stonebricksmooth.png", second, "textures/items/map.png", first,
				"textures/items/emptyMap.png", second));
		assertEquals(4, result.size());
		assertArrayEquals(first, result.get("minecraft:textures/block/cobblestone.png").png());
		assertArrayEquals(second, result.get("minecraft:textures/block/stone_bricks.png").png());
		assertArrayEquals(first, result.get("minecraft:textures/item/filled_map.png").png());
		assertArrayEquals(second, result.get("minecraft:textures/item/map.png").png());
	}

	@Test
	void atlasPixelsFloorsMissingItemsAndSharedTiles() throws Exception {
		var reader = fixture("block/stone\nblock/birch_log_top\nblock/oak_log_top\nitem/apple\n",
				"block/stone stone 1\nblock/birch_log_top log_birch_top 21 b1.7.3\nblock/oak_log_top log_oak_top 21\nitem/apple apple 10\n");
		var atlas = new BufferedImage(256, 256, BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
			atlas.setRGB(16 + x, y, 0xff123456);
			atlas.setRGB(80 + x, 16 + y, 0xff654321);
		}
		var entries = Map.of("terrain.png", encode(atlas));
		var alpha = read(reader, "a1.2.6", entries);
		assertEquals(2, alpha.size());
		assertFalse(alpha.containsKey("minecraft:textures/block/birch_log_top.png"));
		assertEquals(0xff123456, ImageIO.read(new java.io.ByteArrayInputStream(alpha.get("minecraft:textures/block/stone.png").png())).getRGB(0, 0));
		var beta = read(reader, "b1.7.3", entries);
		assertEquals(3, beta.size());
		assertArrayEquals(beta.get("minecraft:textures/block/oak_log_top.png").png(), beta.get("minecraft:textures/block/birch_log_top.png").png());
		assertEquals(0xff654321, ImageIO.read(new java.io.ByteArrayInputStream(beta.get("minecraft:textures/block/birch_log_top.png").png())).getRGB(0, 0));
		assertEquals(java.util.Set.of("minecraft:textures/block/stone.png", "minecraft:textures/block/oak_log_top.png"), read(reader, "a1.0.1", entries).keySet());
		assertTrue(read(reader, "1.4.7", Map.of("terrain.png", png(128, 256, 0xff123456))).isEmpty());
		assertTrue(read(reader, "1.4.7", Map.of("terrain.png", png(256, 256, 0xffd67fff))).isEmpty());
		assertTrue(read(reader, "1.4.7", Map.of("terrain.png", png(256, 256, 0))).isEmpty());
	}

	@Test
	void classicFoundationsRespectFloorsExplicitOverridesAndShortGridBounds() throws Exception {
		var reader = fixture("block/stone\nblock/dirt\nblock/grass_block_top\nblock/bedrock\nblock/oak_log\nblock/glass\nblock/obsidian\nblock/carrots_stage0\n",
				"block/stone stone 1\nblock/dirt dirt 2\nblock/grass_block_top grass_top 0\nblock/bedrock bedrock 17\nblock/oak_log log_oak 20\nblock/glass glass 49\nblock/obsidian obsidian 37\nblock/carrots_stage0 carrots_stage_0 200\n");
		var shortAtlas = Map.of("terrain.png", png(256, 128, 0xff123456));
		assertEquals(java.util.Set.of("minecraft:textures/block/stone.png", "minecraft:textures/block/dirt.png",
				"minecraft:textures/block/grass_block_top.png", "minecraft:textures/block/bedrock.png"), read(reader, "0.0.12a", shortAtlas).keySet());
		assertEquals(5, read(reader, "0.0.14a", shortAtlas).size());
		assertEquals(6, read(reader, "0.0.19a", shortAtlas).size());
		assertEquals(7, read(reader, "0.28", shortAtlas).size());
		assertEquals(7, read(reader, "1.4.7", shortAtlas).size());
		var explicit = fixture("block/stone\n", "block/stone stone 1 b1.7.3\n");
		assertTrue(read(explicit, "0.30", shortAtlas).isEmpty());
		assertEquals(1, read(explicit, "b1.7.3", shortAtlas).size());
	}

	@Test
	void filenamesRenamesDirectPathsAndAliasPriority() throws Exception {
		var reader = fixture("block/short_grass\nblock/new_block\nitem/new_item\nentity/creeper/creeper\n",
				"block/grass tallgrass 39 b1.7.3\n");
		var entries = new LinkedHashMap<String, byte[]>();
		entries.put("textures/blocks/tallgrass.png", png(16, 16, 0xff111111));
		entries.put(ROOT + "block/short_grass.png", png(16, 16, 0xff222222));
		entries.put(ROOT + "block/new_block.png", png(16, 16, 0xff333333));
		entries.put(ROOT + "item/new_item.png", png(16, 16, 0xff333333));
		entries.put(ROOT + "entity/creeper/creeper.png", png(64, 32, 0xff333333));
		var result = read(reader, "1.21", entries);
		assertEquals(4, result.size());
		assertEquals(0xff222222, ImageIO.read(new java.io.ByteArrayInputStream(result.get("minecraft:textures/block/short_grass.png").png())).getRGB(0, 0));
		assertEquals(1, read(reader, "1.5", Map.of("textures/blocks/tallgrass.png", png(16, 16, 0xff111111))).size());
		assertEquals(1, read(reader, "b1.7.3", Map.of("mob/creeper.png", png(64, 32, 0xff111111))).size());
	}

	@Test
	void animationsKeepMetadataAndRejectInvalidFramesOrDimensions() throws Exception {
		var reader = fixture("block/stone\n", "");
		byte[] metadata = "{\"animation\":{\"frametime\":2,\"frames\":[0,{\"index\":1,\"time\":3}]}}".getBytes(StandardCharsets.UTF_8);
		var result = read(reader, "1.21", Map.of(ROOT + "block/stone.png", png(16, 32, 0xff123456), ROOT + "block/stone.png.mcmeta", metadata));
		assertArrayEquals(metadata, result.values().iterator().next().metadata());
		assertTrue(read(reader, "1.21", Map.of(ROOT + "block/stone.png", png(16, 32, 0xff123456))).isEmpty());
		for (String invalid : new String[]{"{}", "{", "{\"animation\":{\"frames\":[2]}}", "{\"animation\":{\"frametime\":0}}", "{\"animation\":{\"frames\":[]}}", "{\"animation\":{\"width\":0}}"}) {
			assertTrue(read(reader, "1.21", Map.of(ROOT + "block/stone.png", png(16, 32, 0xff123456), ROOT + "block/stone.png.mcmeta", invalid.getBytes(StandardCharsets.UTF_8))).isEmpty(), invalid);
		}
		assertTrue(read(reader, "1.21", Map.of(ROOT + "block/stone.png", png(16, 17, 0xff123456))).isEmpty());
	}

	@Test
	void corruptUnsafeUnknownAndIncompatibleEntriesAreReported() throws Exception {
		var reader = fixture("block/stone\nentity/zombie/zombie\n", "");
		Path corrupt = directory.resolve("bad.jar");
		Files.writeString(corrupt, "not a zip");
		assertThrows(IOException.class, () -> reader.read(corrupt, version("1.21"), (target, png, metadata) -> fail()));
		Path archive = archive(Map.of("../terrain.png", png(256, 256, 0xff111111), ROOT + "block/unknown.png", png(16, 16, 0xff111111), ROOT + "block/stone.png", new byte[]{1, 2}, ROOT + "entity/zombie/zombie.png", png(64, 32, 0xff111111)));
		assertEquals(new LocalTextureArchive.Report(0, 2, 2), reader.read(archive, version("1.21"), (target, png, metadata) -> fail()));
	}

	@Test
	void laterAtlasSlotsAreNotAssumedPresentInEarlierBuilds() throws Exception {
		var reader = fixture("block/carrots_stage0\n", "block/carrots_stage0 carrots_stage_0 200\n");
		var entries = Map.of("terrain.png", png(256, 256, 0xff123456));
		assertTrue(read(reader, "a1.2.6", entries).isEmpty());
		assertTrue(read(reader, "b1.7.3", entries).isEmpty());
		assertEquals(1, read(reader, "1.4.7", entries).size());
	}

	@Test
	void entryImageAndMetadataLimitsAndUnsafeSidecars() throws Exception {
		var reader = fixture("block/stone\n", "");
		assertTrue(read(reader, "1.21", Map.of(ROOT + "block/stone.png", new byte[16 * 1024 * 1024 + 1])).isEmpty());
		assertTrue(read(reader, "1.21", Map.of(ROOT + "block/stone.png", png(4097, 1, 0xff123456))).isEmpty());
		for (byte[] metadata : new byte[][]{
				new byte[16 * 1024 + 1], {(byte) 0xc3, (byte) 0x28},
				"{\"animation\":{},\"texture\":{\"blur\":true}}".getBytes(StandardCharsets.UTF_8),
				"{\"animation\":{\"frames\":[0],\"frames\":[1]}}".getBytes(StandardCharsets.UTF_8),
				"{\"animation\":{}}{}".getBytes(StandardCharsets.UTF_8),
				("[".repeat(32) + "0" + "]".repeat(32)).getBytes(StandardCharsets.UTF_8)}) {
			assertTrue(read(reader, "1.21", Map.of(ROOT + "block/stone.png", png(16, 32, 0xff123456), ROOT + "block/stone.png.mcmeta", metadata)).isEmpty());
		}
		assertThrows(IOException.class, () -> reader.read(archive(Map.of(ROOT + "block/stone.png", png(16, 16, 0xff123456))), version("1.21"), (target, png, metadata) -> { throw new IOException("sink failure"); }));
	}

	@Test
	void corruptZipPayloadThrowsInsteadOfSilentlySkipping() throws Exception {
		var reader = fixture("block/stone\n", "");
		String name = ROOT + "block/stone.png";
		byte[] png = png(16, 16, 0xff123456);
		Path file = directory.resolve("corrupt-payload.zip");
		try (var zip = new ZipOutputStream(Files.newOutputStream(file))) {
			var entry = new ZipEntry(name);
			var crc = new CRC32();
			crc.update(png);
			entry.setMethod(ZipEntry.STORED);
			entry.setSize(png.length);
			entry.setCrc(crc.getValue());
			zip.putNextEntry(entry);
			zip.write(png);
			zip.closeEntry();
		}
		byte[] bytes = Files.readAllBytes(file);
		bytes[30 + name.length() + 10] ^= 1;
		Files.write(file, bytes);
		assertThrows(IOException.class, () -> reader.read(file, version("1.21"), (target, data, metadata) -> fail()));
	}

	private LocalTextureArchive fixture(String targets, String legacy) throws IOException {
		return new LocalTextureArchive(targets.lines().toList(), legacy.lines().toList());
	}

	private Map<String, Texture> read(LocalTextureArchive reader, String version, Map<String, byte[]> entries) throws IOException {
		Map<String, Texture> result = new LinkedHashMap<>();
		var report = reader.read(archive(entries), version(version), (target, png, metadata) -> {
			assertNull(result.put(target, new Texture(png, metadata)));
		});
		assertEquals(result.size(), report.matched());
		return result;
	}

	private HistoricalVersion version(String value) { return HistoricalVersion.parse(value).orElseThrow(); }
	private record Texture(byte[] png, byte[] metadata) {}

	private Path archive(Map<String, byte[]> entries) throws IOException {
		Path file = Files.createTempFile(directory, "synthetic", ".jar");
		try (var zip = new ZipOutputStream(Files.newOutputStream(file))) {
			for (var entry : entries.entrySet()) {
				zip.putNextEntry(new ZipEntry(entry.getKey()));
				zip.write(entry.getValue());
				zip.closeEntry();
			}
		}
		return file;
	}

	private byte[] png(int width, int height, int color) throws IOException {
		var image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) image.setRGB(x, y, color);
		return encode(image);
	}

	private byte[] encode(BufferedImage image) throws IOException {
		var output = new ByteArrayOutputStream();
		ImageIO.write(image, "png", output);
		return output.toByteArray();
	}
}
