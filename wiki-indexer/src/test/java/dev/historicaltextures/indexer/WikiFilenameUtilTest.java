package dev.historicaltextures.indexer;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WikiFilenameUtilTest {
	@Test
	void acceptsRealTextureFileNamesByContext() {
		assertTrue(WikiFilenameUtil.isTextureFile(
				"Grass Block (top texture) JE2.png",
				WikiFilenameUtil.CrawlContext.BLOCKS
		));
		assertTrue(WikiFilenameUtil.isTextureFile(
				"Apple JE1 BE1.png",
				WikiFilenameUtil.CrawlContext.ITEMS
		));
		assertTrue(WikiFilenameUtil.isTextureFile(
				"Barrier (held) JE1 BE1.png",
				WikiFilenameUtil.CrawlContext.ITEMS
		));
		assertTrue(WikiFilenameUtil.isTextureFile(
				"Acacia Boat (item) JE1 BE2.png",
				WikiFilenameUtil.CrawlContext.ITEMS
		));
	}

	@Test
	void rejectsFileNamesWithoutTextureMarkerOrEditionTag() {
		assertFalse(WikiFilenameUtil.isTextureFile("Blank.png", WikiFilenameUtil.CrawlContext.BLOCKS));
		assertFalse(WikiFilenameUtil.isTextureFile("Apple JE1 BE1.png", WikiFilenameUtil.CrawlContext.UNKNOWN));
		assertFalse(WikiFilenameUtil.isTextureFile("Cow say1.ogg", WikiFilenameUtil.CrawlContext.ENTITIES));
	}

	@Test
	void extractsBaseNamesAndTextureSuffixes() {
		assertEquals("Apple", WikiFilenameUtil.extractBaseName("Apple JE1 BE1.png"));
		String grass = "Grass Block (top texture) JE2.png";
		assertEquals("Grass Block", WikiFilenameUtil.extractBaseName(grass));
		assertEquals("_top", WikiFilenameUtil.textureSuffix(grass));
		assertEquals("_inner", WikiFilenameUtil.textureSuffix("Piston (top texture) JE1 BE1.png"));
		assertEquals("_inner", WikiFilenameUtil.textureSuffix("Piston_(top_texture)_JE2_BE2.png"));
	}

	@Test
	void separatesMarkedMapsFromEmptyPaper() {
		assertEquals(List.of("filled_map"), WikiFilenameUtil.textureNameCandidates("Map (item) BE2.png"));
		assertEquals(List.of("map"), WikiFilenameUtil.textureNameCandidates("Empty Map JE3 BE2.png"));
		assertEquals(List.of("minecraft:textures/item/filled_map.png"),
				WikiFilenameUtil.guessTargets("Map_(item)_JE4_BE3.png", WikiFilenameUtil.CrawlContext.ITEMS));
	}

	@Test
	void resolvesQualifiedTextureNamesToVanillaCandidates() {
		assertEquals(List.of("piston_inner"), WikiFilenameUtil.textureNameCandidates("Piston (top texture) JE2 BE2.png"));
		assertEquals(
				List.of("enderman_eyes", "eyes_enderman"),
				WikiFilenameUtil.textureNameCandidates("Enderman (eyes texture) JE1.png")
		);
		assertEquals(
				List.of("grass_block_top"),
				WikiFilenameUtil.textureNameCandidates("Grass Block (top texture) JE2.png")
		);
		assertEquals(
				List.of("spark_0"),
				WikiFilenameUtil.textureNameCandidates("Spark (texture 0) JE1 BE1.png")
		);
		assertEquals(
				List.of("farmland_moist"),
				WikiFilenameUtil.textureNameCandidates("Farmland (wet texture) JE1 BE1.png")
		);
		assertEquals(
				List.of("farmland"),
				WikiFilenameUtil.textureNameCandidates("Farmland (dry texture) JE1 BE1.png")
		);
		assertEquals(
				List.of("stone"),
				WikiFilenameUtil.textureNameCandidates("Stone_(texture)_JE1.png")
		);
		assertEquals(
				List.of("barrier"),
				WikiFilenameUtil.textureNameCandidates("Barrier (held) JE1 BE1.png")
		);
		assertEquals(
				List.of("saddle_pig", "pig_saddle"),
				WikiFilenameUtil.textureNameCandidates("Saddle (pig texture) JE1.png")
		);
	}

	@Test
	void parsesPageContexts() {
		assertEquals(
				WikiFilenameUtil.CrawlContext.ITEMS,
				WikiFilenameUtil.parsePageContext("Legacy Console Edition item texture history/Debug fourj item")
		);
		assertEquals(
				WikiFilenameUtil.CrawlContext.MAP_ICONS,
				WikiFilenameUtil.parsePageContext("Java Edition history of textures/Map icons")
		);
		assertEquals(
				WikiFilenameUtil.CrawlContext.ITEMS,
				WikiFilenameUtil.parsePageContext("List of historical item textures")
		);
		assertEquals(
				WikiFilenameUtil.CrawlContext.PARTICLES,
				WikiFilenameUtil.parsePageContext("Java Edition history of textures/Particles")
		);
		assertEquals(
				WikiFilenameUtil.CrawlContext.PAINTINGS,
				WikiFilenameUtil.parsePageContext("Bedrock Edition history of textures/Paintings")
		);
		assertEquals(
				WikiFilenameUtil.CrawlContext.EFFECTS,
				WikiFilenameUtil.parsePageContext("Java Edition history of textures/Effects")
		);
	}

	@Test
	void parsesPocketAndLegacyConsoleEditionTags() {
		assertEquals(List.of("PE1", "LCE2"), WikiFilenameUtil.parseTextureTags("Potato PE1 LCE2.png"));
		assertEquals(List.of("PE"), WikiFilenameUtil.parseEditions("Potato PE1.png"));
	}

	@Test
	void extractsFileNamesFromTemplatesAndGalleries() {
		String wikitext = "[[File:A (texture) JE1.png|32px]]\n"
				+ "<gallery>\n"
				+ "B (held) JE1 BE1.png|{{LCEV|x}}\n"
				+ "File:C JE2.png\n"
				+ "</gallery>";
		assertEquals(
				List.of("A (texture) JE1.png", "B (held) JE1 BE1.png", "C JE2.png"),
				WikiIndexer.extractFileNames(wikitext)
		);
	}
}
