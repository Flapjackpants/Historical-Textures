package dev.historicaltextures.config;

import dev.historicaltextures.catalog.HistoricalCatalog;
import dev.historicaltextures.catalog.SoundVariant;
import dev.historicaltextures.catalog.TextureVariant;
import dev.historicaltextures.music.MusicCatalog;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BuiltInPresetsTest {
	@Test
	void musicIntroductionsRemainBrowsableWithoutTextureEvidence() throws Exception {
		var empty = fixture(List.of(), Map.of());
		assertTrue(BuiltInPresets.versions(empty).isEmpty());
		var builds = BuiltInPresets.browserVersions(empty);
		var ids = builds.stream().map(build -> build.id()).toList();
		assertEquals(BuiltInPresets.MUSIC_MILESTONES, ids);
		assertTrue(ids.containsAll(BuiltInPresets.CUTOFFS));
		for (var track : MusicCatalog.tracks(false)) assertTrue(ids.contains(track.since()), track.path());
		assertTrue(builds.stream().anyMatch(build -> build.id().equals("20w16a") && build.snapshot()));
		assertFalse(resolve(empty, "20w15a").music().paths(false).contains("records/pigstep"));
		assertTrue(resolve(empty, "20w16a").music().paths(false).contains("records/pigstep"));
	}

	@Test
	void resolvesExactRevertedAndSnapshotEvidencePerTarget() throws Exception {
		var catalog = fixture(List.of(texture("old", "T", "1.7", "JE1"),
				texture("new", "T", "14w32b", "JE2"), texture("future", "U", "1.9", "JE1"),
				texture("unknown", "V", "unknown", "JE9")),
				Map.of("14w32a", Map.of("T", "old"), "1.8.9", Map.of("T", "old"),
						"1.8", Map.of("T", "new", "wrong", "old", "missing", "dangling")));
		assertEquals("old", resolve(catalog, "14w32a").textureChoices().get("T"));
		assertEquals("new", resolve(catalog, "14w32b").textureChoices().get("T"));
		assertEquals("old", resolve(catalog, "1.8.9").textureChoices().get("T"));
		assertEquals("old", resolve(catalog, "1.9").textureChoices().get("T"));
		var choices = resolve(catalog, "Alpha v1.2.6").textureChoices();
		assertEquals(Map.of("T", "old", "U", "future"), choices);
		org.junit.jupiter.api.Assertions.assertThrows(UnsupportedOperationException.class, () -> choices.clear());
	}

	@Test
	void datedLegacyArtAndInvalidEvidenceAreHandled() throws Exception {
		var be = new TextureVariant("be", "be", List.of(dev.historicaltextures.catalog.CatalogEdition.BE), "",
				"be.png", List.of("T"), "be", true, List.of("JE9"), "1.8", "", "");
		var unmapped = new TextureVariant("unmapped", "u", List.of(), "", "u.png", List.of("U"), "u", false,
				List.of("JE1"), "1.8", "", "");
		var catalog = fixture(List.of(be, unmapped, texture("dated", "T", "20100110-1939", "JE1")),
				Map.of("1.8", Map.of("T", "be", "U", "unmapped")));
		var choices = resolve(catalog, "1.8").textureChoices();
		assertEquals("dated", choices.get("T"));
		assertFalse(choices.containsKey("U"));
	}

	@Test
	void redesignEndsTheTintedEggFallbackButRespectsNewArchiveEvidence() throws Exception {
		String target = "minecraft:textures/item/cow_spawn_egg.png";
		var catalog = fixture(List.of(texture("cow", target, "12w01a", "JE2")),
				Map.of("1.21.6", Map.of(target, "cow")));
		assertEquals("cow", resolve(catalog, "1.21.4").textureChoices().get(target));
		assertEquals("cow", resolve(catalog, "1.21.6").textureChoices().get(target));
		var classicOnly = fixture(catalog.textureVariants(), Map.of());
		assertFalse(resolve(classicOnly, "25w08a").textureChoices().containsKey(target));
		assertFalse(resolve(classicOnly, "1.21.5").textureChoices().containsKey(target));
	}

	@Test
	void legacyBabiesRespectIntroductionExactAssetsAndModernCutoff() throws Exception {
		String baby = "minecraft:textures/entity/cow/cow_temperate_baby.png";
		var catalog = fixture(List.of(texture("modern", baby, "26.1", "JE1")),
				Map.of("1.8.9", Map.of(baby, "modern")));
		assertEquals("modern", resolve(catalog, "1.8.9").textureChoices().get(baby));
		assertEquals("modern", resolve(catalog, "26.1").textureChoices().get(baby));
		var empty = fixture(List.of(), Map.of());
		assertFalse(resolve(empty, "Alpha v1.2.6").textureChoices().containsKey(baby));
		assertFalse(resolve(empty, "1.8.9").textureChoices().containsKey(baby));
		assertFalse(resolve(empty, "26.1").textureChoices().containsValue("legacy_baby"));
	}

	@Test
	void verifiedObservationsBeatDatedTiesAndPriorBeatsFuture() throws Exception {
		var catalog = fixture(List.of(texture("verified", "T", "1.7", "JE1"),
				texture("wiki", "T", "1.8", "JE9"), texture("future", "T", "1.9", "JE10"),
				texture("unknown", "U", "unknown", "JE1")), Map.of("1.8", Map.of("T", "verified")));
		assertEquals("verified", resolve(catalog, "1.8").textureChoices().get("T"));
		assertEquals("verified", resolve(catalog, "1.8.9").textureChoices().get("T"));
		assertEquals("future", resolve(catalog, "1.9").textureChoices().get("T"));
		assertFalse(resolve(catalog, "1.8").textureChoices().containsKey("U"));
	}

	private static HistoricalCatalog fixture(List<TextureVariant> textures, Map<String, Map<String, String>> releases) throws Exception {
		String json = new com.google.gson.Gson().toJson(Map.of("variants", textures, "releaseChoices", releases));
		var method = HistoricalCatalog.class.getDeclaredMethod("parseStream", java.io.InputStream.class,
				Class.forName("dev.historicaltextures.catalog.LocalVersionCatalog"));
		method.setAccessible(true);
		return (HistoricalCatalog) method.invoke(null, new java.io.ByteArrayInputStream(json.getBytes(java.nio.charset.StandardCharsets.UTF_8)), null);
	}

	private static Preset resolve(HistoricalCatalog catalog, String version) throws Exception {
		return BuiltInPresets.resolve(catalog, dev.historicaltextures.catalog.HistoricalVersion.parse(version).orElseThrow());
	}
	@Test
	void versionsCombineOnlyRealJavaEvidenceAndDeduplicateAliases() {
		var versions = BuiltInPresets.versions(List.of(
				texture("alpha", "T", "a1.2.6", "JE1"),
				texture("alias", "T", "Alpha v1.2.6", "JE2"),
				texture("wiki", "T", "14w32b", "JE1"),
				texture("be", "T", "1.9", "BE1"),
				texture("unknown", "T", "preview", "JE1")),
				Map.of("1.8.9", Map.of("T", "direct"), "14w32a", Map.of("T", "wiki"), "1.12.2", Map.of()));
		assertEquals(List.of("Alpha v1.2.6", "14w32a", "14w32b", "1.8.9"),
				versions.stream().map(dev.historicaltextures.catalog.HistoricalVersion::id).toList());
		org.junit.jupiter.api.Assertions.assertThrows(UnsupportedOperationException.class, () -> versions.clear());
	}

	@Test
	void versionsRequireMappedTargetsAndJavaEdition() {
		var be = new TextureVariant("be", "be.png", List.of(dev.historicaltextures.catalog.CatalogEdition.BE), "",
				"be.png", List.of("T"), "be", true, List.of(), "1.9", "", "");
		var unmapped = new TextureVariant("unmapped", "u.png", List.of(), "", "u.png", List.of("T"),
				"u", false, List.of("JE1"), "1.10", "", "");
		var noTargets = new TextureVariant("empty", "e.png", List.of(), "", "e.png", List.of(),
				"e", true, List.of("JE1"), "1.11", "", "");
		assertTrue(BuiltInPresets.versions(List.of(be, unmapped, noTargets), Map.of()).isEmpty());
		var catalog = HistoricalCatalog.get();
		assertEquals(BuiltInPresets.versions(catalog.textureVariants(), catalog.releaseChoices()), BuiltInPresets.versions(catalog));
	}

	private static TextureVariant texture(String id, String target, String javaVersion, String... jeTags) {
		return new TextureVariant(
				id,
				id + ".png",
				List.of(),
				"",
				"assets/test/" + id + ".png",
				List.of(target),
				id,
				true,
				List.of(jeTags),
				javaVersion,
				"",
				""
		);
	}

	private static SoundVariant sound(String id, String event, String javaVersion) {
		return new SoundVariant(
				id,
				id + ".ogg",
				event,
				"assets/test/" + id + ".ogg",
				"",
				id,
				List.of(),
				javaVersion,
				"",
				javaVersion
		);
	}

	private static Preset presetNamed(List<Preset> presets, String name) {
		return presets.stream().filter(p -> p.name().equals(name)).findFirst().orElseThrow();
	}

	@Test
	void createsOnePresetPerCutoffInOrder() {
		List<Preset> presets = BuiltInPresets.create(List.of(), List.of());
		assertEquals(BuiltInPresets.CUTOFFS.size(), presets.size());
		List<String> expectedNames = List.of(
				"Alpha 1.2.6", "Beta 1.7.3", "1.2.5", "1.4.7", "1.6.4", "1.8.9", "1.12.2", "1.13.2"
		);
		for (int i = 0; i < presets.size(); i++) {
			assertEquals(expectedNames.get(i), presets.get(i).name());
			assertTrue(presets.get(i).builtIn());
			assertTrue(presets.get(i).hideVillagerHood());
		}
		assertEquals(List.of(
				"Alpha v1.2.6", "Beta 1.7.3", "1.2.5", "1.4.7", "1.6.4", "1.8.9", "1.12.2", "1.13.2"
		), BuiltInPresets.CUTOFFS);
	}

	@Test
	void picksNewestDatableVariantPerTarget() {
		TextureVariant alpha = texture("t_alpha", "T", "v1.0.8", "JE1");
		TextureVariant snapshot = texture("t_snap", "T", "12w05a", "JE2");
		TextureVariant late = texture("t_late", "T", "18w43a", "JE3");
		TextureVariant undated = texture("t_undated", "T", "snap3", "JE9");
		List<Preset> presets = BuiltInPresets.create(List.of(alpha, snapshot, late, undated), List.of());

		assertEquals("t_alpha", presetNamed(presets, "Alpha 1.2.6").textureChoices().get("T"));
		assertEquals("t_alpha", presetNamed(presets, "Beta 1.7.3").textureChoices().get("T"));
		assertEquals("t_snap", presetNamed(presets, "1.2.5").textureChoices().get("T"));
		assertEquals("t_snap", presetNamed(presets, "1.13.2").textureChoices().get("T"));
		for (Preset preset : presets) {
			assertFalse(preset.textureChoices().containsValue("t_undated"), preset.name());
			assertFalse(preset.textureChoices().containsValue("t_late"), preset.name());
		}
	}

	@Test
	void fallbackReplaysOnlyTheFirstShippingCycle() throws Exception {
		for (String kind : List.of("block", "item", "entity", "mob_effect")) {
			String path = "minecraft:textures/" + kind + "/example.png";
			var variants = List.of(texture("later", path, "1.11", "JE3"),
					texture("second", path, "13w42a", "JE2"), texture("initial", path, "13w41a", "JE1"));
			for (var order : List.of(variants, variants.reversed())) {
				var inferred = fixture(order, Map.of());
				assertEquals("second", resolve(inferred, "Beta 1.7.3").textureChoices().get(path));
				assertEquals("initial", resolve(inferred, "13w41a").textureChoices().get(path));
				assertEquals("second", resolve(inferred, "1.7.2").textureChoices().get(path));
				assertEquals("later", resolve(inferred, "1.11").textureChoices().get(path));
				var reverted = fixture(order, Map.of("1.7.2", Map.of(path, "initial")));
				assertEquals("initial", resolve(reverted, "1.6.4").textureChoices().get(path));
			}
		}
	}

	@Test
	void futureBlockAndItemFallbackUsesFirstReleaseEvidenceIncludingReusedWikiIds() throws Exception {
		String block = "minecraft:textures/block/example.png";
		String item = "minecraft:textures/item/example.png";
		var catalog = fixture(List.of(texture("first", block, "18w43a", "JE1"),
				texture("shipped", block, "18w46a", "JE2"), texture("later", block, "1.16", "JE3"),
				texture("preview", item, "1.14-pre1", "JE1"), texture("stable", item, "1.14", "JE2")),
				Map.of("18w43b", Map.of(block, "first"), "1.14", Map.of(block, "shipped")));
		assertEquals(Map.of(block, "shipped", item, "stable"), resolve(catalog, "Beta 1.7.3").textureChoices());
		assertEquals("first", resolve(catalog, "18w43a").textureChoices().get(block));
		assertEquals("preview", resolve(catalog, "1.14-pre1").textureChoices().get(item));
		assertEquals("later", resolve(catalog, "1.16").textureChoices().get(block));
	}

	@Test
	void targetsWithoutEarlierVariantsUseFirstKnownArt() {
		TextureVariant only = texture("u_late", "U", "18w43a", "JE3");
		List<Preset> presets = BuiltInPresets.create(List.of(only), List.of());
		assertEquals("u_late", presetNamed(presets, "Beta 1.7.3").textureChoices().get("U"));
		assertEquals("u_late", presetNamed(presets, "1.12.2").textureChoices().get("U"));
		assertEquals("u_late", presetNamed(presets, "1.13.2").textureChoices().get("U"));
	}

	@Test
	void tiesPreferHigherJeTagThenId() {
		TextureVariant low = texture("t_je1", "T", "1.2.5", "JE1");
		TextureVariant high = texture("t_je3", "T", "1.2.5", "JE3");
		TextureVariant sameTag = texture("a_same", "T", "1.2.5", "JE3");
		List<Preset> presets = BuiltInPresets.create(List.of(low, high, sameTag), List.of());
		Map<String, String> choices = presetNamed(presets, "1.4.7").textureChoices();
		assertEquals("a_same", choices.get("T"));
	}

	@Test
	void soundsUseHistoricalVariantsBeforeOnePointNine() {
		SoundVariant historical = sound("cow_old", "entity.cow.ambient", "Historical (old)");
		SoundVariant ranged = sound("cow_range", "entity.cow.hurt", "0.0.14a – 1.8.9");
		List<Preset> presets = BuiltInPresets.create(List.of(), List.of(historical, ranged));

		assertEquals(List.of("cow_old"), presetNamed(presets, "Beta 1.7.3").soundChoices().get("entity.cow.ambient"));
		assertEquals(List.of("cow_old"), presetNamed(presets, "1.8.9").soundChoices().get("entity.cow.ambient"));
		assertFalse(presetNamed(presets, "1.12.2").soundChoices().containsKey("entity.cow.ambient"));
		assertFalse(presetNamed(presets, "1.13.2").soundChoices().containsKey("entity.cow.ambient"));

		assertEquals(List.of("cow_range"), presetNamed(presets, "1.6.4").soundChoices().get("entity.cow.hurt"));
		assertEquals(List.of("cow_range"), presetNamed(presets, "1.8.9").soundChoices().get("entity.cow.hurt"));
		assertEquals(List.of("cow_range"), presetNamed(presets, "1.2.5").soundChoices().get("entity.cow.hurt"));
	}

	@Test
	void rangeMatchesBeatHistoricalOnTheSameEvent() {
		SoundVariant historical = sound("a_hist", "entity.event", "Historical (old)");
		SoundVariant ranged = sound("b_range", "entity.event", "0.0.14a – 1.8.9");
		List<Preset> presets = BuiltInPresets.create(List.of(), List.of(historical, ranged));
		assertEquals(List.of("b_range"), presetNamed(presets, "1.6.4").soundChoices().get("entity.event"));
		assertEquals(List.of("b_range"), presetNamed(presets, "Alpha 1.2.6").soundChoices().get("entity.event"));
	}

	@Test
	void storesTheWholeFolderOfTheBestSound() {
		List<SoundVariant> sounds = List.of(
				sound("cow1", "entity.cow.ambient", "Historical (old)"),
				sound("cow2", "entity.cow.ambient", "Historical (old)"),
				sound("cow3", "entity.cow.ambient", "Historical (old)")
		);
		List<Preset> presets = BuiltInPresets.create(List.of(), sounds);

		assertEquals(List.of("cow1", "cow2", "cow3"), presetNamed(presets, "Beta 1.7.3").soundChoices()
				.get("entity.cow.ambient"));
	}

	@Test
	void skipsNonJavaTextureVariants() {
		TextureVariant tu = texture("t_tu", "T", "1.0.0", "TU1");
		TextureVariant je = texture("t_je", "T", "0.0.14a", "JE2");
		List<Preset> presets = BuiltInPresets.create(List.of(tu, je), List.of());

		assertEquals("t_je", presetNamed(presets, "1.2.5").textureChoices().get("T"));
		for (Preset preset : presets) {
			assertFalse(preset.textureChoices().containsValue("t_tu"), preset.name());
		}
	}

	@Test
	void neverPicksBedrockOnlyVariantsAndKeepsUntaggedEligible() {
		TextureVariant be = texture("t_be", "T", "1.2.5", "BE1");
		TextureVariant untagged = texture("t_untagged", "U", "1.0");
		List<Preset> presets = BuiltInPresets.create(List.of(be, untagged), List.of());

		for (Preset preset : presets) {
			assertFalse(preset.textureChoices().containsValue("t_be"), preset.name());
		}
		assertEquals("t_untagged", presetNamed(presets, "1.2.5").textureChoices().get("U"));
	}

	@Test
	void betaJavaVersionBeatsClassicForBetaAndLaterCutoffs() {
		TextureVariant beta = texture("t_beta", "T", "Beta 1.7", "JE3");
		TextureVariant classic = texture("t_classic", "T", "0.0.14a", "JE2");
		List<Preset> presets = BuiltInPresets.create(List.of(beta, classic), List.of());

		assertEquals("t_beta", presetNamed(presets, "1.2.5").textureChoices().get("T"));
		assertEquals("t_beta", presetNamed(presets, "Beta 1.7.3").textureChoices().get("T"));
		assertEquals("t_classic", presetNamed(presets, "Alpha 1.2.6").textureChoices().get("T"));
	}

	@Test
	void betaPresetResolvesProgrammerArtBirchLeaves() {
		var catalog = HistoricalCatalog.get();
		String id = presetNamed(BuiltInPresets.create(catalog), "Beta 1.7.3").textureChoices()
				.get("minecraft:textures/block/birch_leaves.png");
		String wikiId = "birch_leaves_texture_programmer_art_png";
		assertEquals(catalog.textureVariant(wikiId).isPresent() ? wikiId : "release_block_birch_leaves_515d6101a745cedf", id);
	}

	@Test
	void presetRecordCopiesMaps() {
		Map<String, String> mutable = new java.util.HashMap<>();
		mutable.put("T", "v1");
		Map<String, List<String>> mutableSounds = new java.util.HashMap<>();
		mutableSounds.put("e", new java.util.ArrayList<>(List.of("a")));
		Preset preset = new Preset("x", mutable, mutableSounds, true, true);
		mutable.put("U", "v2");
		mutableSounds.get("e").add("b");
		mutableSounds.put("f", List.of("c"));
		assertEquals(Map.of("T", "v1"), preset.textureChoices());
		assertEquals(Map.of("e", List.of("a")), preset.soundChoices());
	}
}
