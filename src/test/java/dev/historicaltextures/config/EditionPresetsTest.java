package dev.historicaltextures.config;

import dev.historicaltextures.catalog.CatalogEdition;
import dev.historicaltextures.catalog.HistoricalCatalog;
import dev.historicaltextures.catalog.HistoricalVersion;
import dev.historicaltextures.catalog.ReleaseTimeline;
import dev.historicaltextures.catalog.SoundVariant;
import dev.historicaltextures.catalog.TextureVariant;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class EditionPresetsTest {
	private static HistoricalVersion build(String text) throws Exception {
		return HistoricalVersion.parseBuild(text).orElseThrow();
	}

	@Test
	void explicitAliasesAndNumericOrderingLeaveJavaTimelineAlone() throws Exception {
		assertEquals(build("Bedrock 1.10.0"), build("be-1.10.0"));
		assertEquals(build("Console TU12"), build("console-tu12"));
		assertEquals(build("TU12"), build("Console TU12"));
		assertTrue(build("TU9").order() < build("TU12").order());
		assertTrue(build("bedrock-1.9").order() < build("bedrock-1.10").order());
		assertTrue(build("be-1.10.0.9").order() < build("be-1.10.0.10").order());
		assertEquals("1.10", build("be-1.10.0.10").family());
		assertEquals("Title Updates", build("TU12").family());
		assertFalse(build("TU12").snapshot());
		for (String invalid : List.of("Bedrock 1", "Bedrock 1.01", "Bedrock 1.2.3.4.5", "TU0", "TU999999999999999", "be-999999999999.1", "be-1.2-pre1")) {
			assertTrue(HistoricalVersion.parseEdition(invalid).isEmpty(), invalid);
		}
		assertTrue(HistoricalVersion.parse("TU12").isEmpty());
		assertEquals(-1, HistoricalVersion.orderOf("Bedrock 1.10"));
	}

	@Test
	void editionEvidenceResolvesExactPriorFutureAndReversionsWithoutLeaks() throws Exception {
		var java = texture("java", List.of(CatalogEdition.JE), "1.8", "", "", "JE1");
		var old = texture("old", List.of(CatalogEdition.JE, CatalogEdition.BE), "1.9", "1.9", "", "JE1", "BE1");
		var newer = texture("new", List.of(CatalogEdition.BE), "1.1", "1.10", "", "BE2");
		var tie = texture("tie", List.of(CatalogEdition.BE), "", "1.10", "", "BE10");
		var tuArt = texture("preview", List.of(CatalogEdition.JE), "1.14", "1.10", "TU12", "TU12");
		var catalog = fixture(List.of(java, old, newer, tie, tuArt), Map.of(
				"be-1.10", Map.of("T", "old"), "Bedrock 1.11", Map.of("T", "new"), "Bedrock 1.12", Map.of("T", "old")));
		assertEquals("old", resolve(catalog, "be-1.8"));
		assertEquals("old", resolve(catalog, "be-1.10"));
		assertEquals("new", resolve(catalog, "be-1.11"));
		assertEquals("old", resolve(catalog, "be-1.12"));
		assertTrue(BuiltInPresets.resolve(catalog, build("TU12")).textureChoices().isEmpty());
		assertTrue(BuiltInPresets.resolve(catalog, build("be-1.10")).soundChoices().isEmpty());
		assertEquals("1.9", catalog.textureVariant("old").orElseThrow().javaVersion());
		assertEquals("java", resolve(catalog, "1.8"));
		var dated = fixture(List.of(newer, tie), Map.of());
		assertEquals("tie", resolve(dated, "be-1.10"));
		assertTrue(BuiltInPresets.versions(catalog).stream().anyMatch(v -> v.id().equals("Bedrock 1.10")));
		assertTrue(BuiltInPresets.versions(catalog).stream().noneMatch(v -> v.id().startsWith("Console")));
	}

	@Test
	void consoleRequiresExplicitEditionAndNamedBuildAndGroupedPickerStaysJava() throws Exception {
		var console = texture("console", List.of(CatalogEdition.fromTag("LCE")), "1.8", "1.10", "Console TU12", "TU12");
		var catalog = fixture(List.of(console), Map.of("Console TU12", Map.of("T", "console", "U", "console")));
		assertEquals("console", resolve(catalog, "TU9"));
		assertTrue(BuiltInPresets.resolve(catalog, build("1.8")).textureChoices().isEmpty());
		var java = texture("java", List.of(CatalogEdition.JE), "1.8", "", "", "JE1");
		var groups = TextureGroups.versions(List.of("T", "U"), Map.of("T", List.of(java)), catalog.releaseChoices());
		assertEquals(1, groups.size());
		assertEquals(Map.of("T", "java"), groups.getFirst().choices());
		var contaminated = TextureGroups.versions(List.of("T", "U"), Map.of("T", List.of(java, console)),
				Map.of("1.9", Map.of("T", "console", "U", "console")));
		assertEquals(List.of(new TextureGroups.GroupVersion("1.8", ReleaseTimeline.releaseKey("1.8"), Map.of("T", "java"))), contaminated);
	}

	@Test
	void foreignBuildsDoNotSynthesizeJavaBabyModelsOrOldSounds() throws Exception {
		String baby = "minecraft:textures/entity/cow/cow_temperate_baby.png";
		var shared = new TextureVariant("shared", "shared", List.of(CatalogEdition.JE, CatalogEdition.BE), "", "shared.png",
				List.of(baby), "shared", true, List.of("JE1", "BE1"), "1.8", "1.8", "");
		var sound = new SoundVariant("old", "old", "event", "old.ogg", "", "old", List.of(), "Historical (old)", "", "");
		var json = new com.google.gson.Gson().toJson(Map.of("variants", List.of(shared), "soundVariants", List.of(sound),
				"releaseChoices", Map.of("Bedrock 1.10", Map.of(baby, "shared"))));
		var method = HistoricalCatalog.class.getDeclaredMethod("parseStream", java.io.InputStream.class, Class.forName("dev.historicaltextures.catalog.LocalVersionCatalog"));
		method.setAccessible(true);
		var catalog = (HistoricalCatalog) method.invoke(null, new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8)), null);
		var preset = BuiltInPresets.resolve(catalog, build("be-1.11"));
		assertEquals(Map.of(baby, "shared"), preset.textureChoices());
		assertTrue(preset.soundChoices().isEmpty());
		assertFalse(BuiltInPresets.resolve(catalog, build("1.8")).soundChoices().isEmpty());
	}

	@Test
	void bundledBedrockDiscoveryFollowsActualDatedMappedEvidence() {
		var catalog = HistoricalCatalog.get();
		boolean dated = catalog.textureVariants().stream().anyMatch(v -> v.mapped() && !v.targets().isEmpty()
				&& v.bedrockVersion() != null && v.bedrockVersion().matches("[0-9]+(?:\\.[0-9]+){1,3}")
				&& v.textureTags().stream().noneMatch(t -> t.startsWith("TU")));
		assertEquals(dated, BuiltInPresets.versions(catalog).stream().anyMatch(v -> v.id().startsWith("Bedrock ")));
	}

	private static String resolve(HistoricalCatalog catalog, String version) throws Exception {
		return BuiltInPresets.resolve(catalog, build(version)).textureChoices().get("T");
	}

	private static TextureVariant texture(String id, List<CatalogEdition> editions, String java, String bedrock, String display, String... tags) {
		return new TextureVariant(id, id, editions, "", id + ".png", List.of("T"), id, true, List.of(tags), java, bedrock, display);
	}

	private static HistoricalCatalog fixture(List<TextureVariant> textures, Map<String, Map<String, String>> releases) throws Exception {
		var method = HistoricalCatalog.class.getDeclaredMethod("parseStream", java.io.InputStream.class, Class.forName("dev.historicaltextures.catalog.LocalVersionCatalog"));
		method.setAccessible(true);
		return (HistoricalCatalog) method.invoke(null, new ByteArrayInputStream(new com.google.gson.Gson().toJson(
				Map.of("variants", textures, "releaseChoices", releases)).getBytes(StandardCharsets.UTF_8)), null);
	}
}
